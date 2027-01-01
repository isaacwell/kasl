package dev.isaacwell.kasl.repotools.checkall;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.HostResources;
import dev.isaacwell.kasl.repotools.taskqueue.Budget;
import dev.isaacwell.kasl.repotools.taskqueue.Costs;
import dev.isaacwell.kasl.repotools.taskqueue.Scheduler;
import dev.isaacwell.kasl.repotools.taskqueue.TaskSpec;

class StagesTest {

    private static final long GB = 1024L * 1024 * 1024;

    @Nested
    @DisplayName("단계 이름 테스트")
    class NamesTest {

        @Test
        @DisplayName("앞 단계 넷 뒤에 대기열 작업 열넷이 온다")
        void all_frontThenQueue() {
            // Then
            assertThat(Stages.ALL).containsExactly("leaks", "manual-operator", "backend", "frontend",
                    "ui-core-chromium", "ui-core-firefox", "ui-core-webkit", "ui-demo-chromium", "ui-demo-firefox",
                    "ui-demo-webkit", "e2e", "new-site", "upgrade", "deploy", "code", "schema-sql",
                    "public-api", "dependency-locks");
        }

        @Test
        @DisplayName("앞 단계의 차례는 manual-operator → backend·leaks(함께) → frontend이고 앞 단계를 하나씩 다 담는다")
        void frontGroups_coverFrontOnce() {
            // Then
            assertThat(Stages.FRONT_GROUPS).containsExactly(List.of("manual-operator"), List.of("backend", "leaks"),
                    List.of("frontend"));
            assertThat(Stages.FRONT_GROUPS.stream()
                    .flatMap(List::stream)
                    .toList()).containsExactlyInAnyOrderElementsOf(Stages.FRONT);
        }

        @Test
        @DisplayName("묶음 이름 ui·ui-core·ui-demo는 그 화면 E2E 작업들로 풀린다")
        void expand_groups_resolveToTasks() {
            // When, Then
            assertThat(Stages.expand("ui")).containsExactly("ui-core-chromium", "ui-core-firefox", "ui-core-webkit",
                    "ui-demo-chromium", "ui-demo-firefox", "ui-demo-webkit");
            assertThat(Stages.expand("ui-core,deploy")).containsExactly("ui-core-chromium", "ui-core-firefox",
                    "ui-core-webkit", "deploy");
            assertThat(Stages.expand(" ui-demo , ")).containsExactly("ui-demo-chromium", "ui-demo-firefox",
                    "ui-demo-webkit");
        }

        @Test
        @DisplayName("화면 E2E 작업은 묶음과 엔진으로 나뉘고 그 밖은 null이다")
        void ui_splitsSuiteAndEngine() {
            // When, Then
            assertThat(Stages.ui("ui-demo-webkit")).isEqualTo(new Stages.UiTask("demo", "webkit"));
            assertThat(Stages.ui("ui-core-chromium")).isEqualTo(new Stages.UiTask("core", "chromium"));
            assertThat(Stages.ui("e2e")).isNull();
            assertThat(Stages.ui("dependency-locks")).isNull();
        }
    }

    @Nested
    @DisplayName("spec 테스트")
    class SpecTest {

        @Test
        @DisplayName("모든 대기열 작업에 예상 시간과 비용이 있고 화면 E2E만 일꾼을 쓴다")
        void spec_everyQueueTask_hasEstimateAndCost() {
            // When
            List<TaskSpec> specs = Stages.specs(Stages.QUEUE, true);

            // Then
            assertThat(Stages.ESTIMATE).containsOnlyKeys(Stages.QUEUE);
            assertThat(specs).extracting(TaskSpec::name)
                    .containsExactlyElementsOf(Stages.QUEUE);
            assertThat(specs).filteredOn(TaskSpec::usesWorkers)
                    .extracting(TaskSpec::name)
                    .containsExactly("ui-core-chromium", "ui-core-firefox", "ui-core-webkit", "ui-demo-chromium",
                            "ui-demo-firefox", "ui-demo-webkit");
        }

        @Test
        @DisplayName("예산이 CPU 11, 메모리 27GB이면 Chromium·Firefox 일꾼 3, WebKit 2이고 긴 작업부터 선다")
        void plan_referencePc_workersAndOrder() {
            // When
            Scheduler.Plan plan = Scheduler.plan(Budget.shared(11, 27), Stages.specs(Stages.QUEUE, true), null);

            // Then
            assertThat(plan.get("ui-core-chromium")
                    .workers()).isEqualTo(3);
            assertThat(plan.get("ui-demo-firefox")
                    .workers()).isEqualTo(3);
            assertThat(plan.get("ui-core-webkit")
                    .workers()).isEqualTo(2);
            assertThat(plan.get("e2e")
                    .workers()).isZero();
            assertThat(plan.order()).extracting(Scheduler.Planned::name)
                    .startsWith("e2e", "ui-core-webkit", "ui-core-firefox", "ui-core-chromium", "new-site");
        }

        @Test
        @DisplayName("엔진 하나로 도는 e2e는 세 엔진보다 비용이 적고 짧게 센다. 다른 작업은 엔진 범위와 관계없이 같다")
        void spec_singleEngine_e2eIsSmaller() {
            // When
            TaskSpec single = Stages.spec("e2e", false);
            TaskSpec every = Stages.spec("e2e", true);

            // Then
            assertThat(single.expectedSeconds()).isLessThan(every.expectedSeconds());
            assertThat(Costs.E2E_SINGLE_ENGINE.cpu()).isLessThan(Costs.E2E.cpu());
            assertThat(Costs.E2E_SINGLE_ENGINE.totalGb()).isLessThan(Costs.E2E.totalGb());
            for (String step : Stages.QUEUE) {
                if (!step.equals("e2e")) {
                    assertThat(Stages.spec(step, false)).as(step)
                            .isEqualTo(Stages.spec(step, true));
                }
            }
        }

        @Test
        @DisplayName("대기열 작업이 아닌 이름은 거부한다")
        void spec_frontStage_isRejected() {
            // When, Then
            assertThatThrownBy(() -> Stages.spec("backend", true)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("measure 테스트")
    class MeasureTest {

        private final HostResources.Memory memory = new HostResources.Memory(24 * GB, "vm_stat");

        @Test
        @DisplayName("컨테이너가 이 PC에서 돌면(리눅스) 이 PC만 보고 예산은 CPU − 1, 메모리 − 2GB다")
        void measure_containersOnHost_usesHostOnly() {
            // Given
            HostResources.Memory linux = new HostResources.Memory(16 * GB, "MemAvailable");

            // When
            Stages.Measured measured = Stages.measure(10, linux, true,
                    Optional.of(new HostResources.Vm(2, 2 * GB)), Stages.MachineKind.OTHER);

            // Then
            assertThat(measured.budget()).isEqualTo(Budget.shared(9, 14));
            assertThat(measured.lines()).containsExactly("== 자원 (CPU 10, 쓸 수 있는 메모리 16.0GB(MemAvailable))");
        }

        @Test
        @DisplayName("머신이 이 PC보다 작으면 예산이 줄었다고 알리고 줄지 않을 머신 크기의 명령을 알린다")
        void measure_smallMachine_showsResizeCommand() {
            // Given
            HostResources.Vm vm = new HostResources.Vm(7, 6 * GB);

            // When
            Stages.Measured measured = Stages.measure(14, memory, false, Optional.of(vm), Stages.MachineKind.OTHER);

            // Then
            assertThat(measured.budget()).isEqualTo(Budget.machine(6, 22, 4));
            assertThat(measured.lines()).containsExactly(
                    "== 자원 (CPU 14, 쓸 수 있는 메모리 24.0GB(vm_stat), podman machine CPU 7·메모리 6.0GB)",
                    "   예산이 작아 동시 작업이 줄었습니다: podman machine이 이 PC보다 작습니다(줄지 않으려면 머신 CPU 14개·메모리 12GB).",
                    "   늘리려면 차례로 실행하세요: podman machine stop / podman machine set --cpus 14 --memory 12288 / podman machine start");
        }

        @Test
        @DisplayName("이 PC가 더 작으면 머신을 키우는 명령은 알리지 않고, 메모리 예산이 이 PC 기준이라 머신을 키워도 늘지 않는다고 알린다")
        void measure_hostSmallerThanMachine_noResizeHint() {
            // Given
            HostResources.Memory little = new HostResources.Memory(8 * GB, "vm_stat");
            HostResources.Vm vm = new HostResources.Vm(10, 12 * GB);

            // When
            Stages.Measured measured = Stages.measure(8, little, false, Optional.of(vm), Stages.MachineKind.OTHER);

            // Then
            assertThat(measured.lines()).containsExactly(
                    "== 자원 (CPU 8, 쓸 수 있는 메모리 8.0GB(vm_stat), podman machine CPU 10·메모리 12.0GB)",
                    "   메모리 예산은 이 PC의 쓸 수 있는 메모리로 정했습니다(8.0GB − 남길 몫 2GB): 머신이 쓰는 메모리도 이 PC에서 나가므로 머신을 키워도 늘지 않습니다. 늘리려면 이 PC에서 다른 프로그램을 닫으세요.");
            assertThat(measured.budget()).isEqualTo(Budget.machine(7, 6, 10));
        }

        @Test
        @DisplayName("Hyper-V 머신이면 podman machine set 안내 앞에 관리자 PowerShell에서 하라고 적는다")
        void measure_hypervMachine_adminPowerShell() {
            // Given
            HostResources.Vm vm = new HostResources.Vm(7, 6 * GB);

            // When
            Stages.Measured measured = Stages.measure(14, memory, false, Optional.of(vm), Stages.MachineKind.HYPERV);

            // Then
            assertThat(measured.lines()).last()
                    .isEqualTo(
                            "   늘리려면 관리자 PowerShell에서(Hyper-V 머신은 관리자 권한이 있어야 크기를 바꿀 수 있습니다) 차례로 실행하세요: podman machine stop / podman machine set --cpus 14 --memory 12288 / podman machine start");
        }

        @Test
        @DisplayName("WSL 머신이면 podman machine set 대신 .wslconfig를 GB 정수로 안내한다")
        void measure_wslMachine_showsWslconfig() {
            // Given: Windows에서 .wslconfig memory=3GB(머신 안에서 약 2.84GiB)
            HostResources.Vm vm = new HostResources.Vm(16, 3_049_132_032L);

            // When
            Stages.Measured measured = Stages.measure(16, memory, false, Optional.of(vm), Stages.MachineKind.WSL);

            // Then
            assertThat(measured.lines()).last()
                    .isEqualTo(
                            "   늘리려면 %USERPROFILE%\\.wslconfig의 [wsl2]에 memory=13GB, processors=16 두 줄을 적고 wsl --shutdown 뒤 podman machine start를 실행하세요(WSL 머신은 podman machine set으로 크기를 바꾸지 못합니다. .wslconfig는 WSL의 다른 배포판에도 걸립니다).");
        }

        @Test
        @DisplayName("머신 종류를 모르면 두 방법을 모두 적고 문서를 가리킨다")
        void measure_unknownMachineKind_showsBothWays() {
            // Given
            HostResources.Vm vm = new HostResources.Vm(7, 6 * GB);

            // When
            Stages.Measured measured = Stages.measure(14, memory, false, Optional.of(vm), Stages.MachineKind.UNKNOWN);

            // Then
            assertThat(measured.lines()).last()
                    .isEqualTo(
                            "   늘리려면 머신 종류를 읽지 못해 두 방법을 모두 적습니다(docs/dev-setup/windows.md 4절). WSL 머신이 아니면: podman machine stop / podman machine set --cpus 14 --memory 12288 / podman machine start. WSL 머신이면: %USERPROFILE%\\.wslconfig의 [wsl2]에 memory=12GB, processors=14 두 줄을 적고 wsl --shutdown 뒤 podman machine start");
        }

        @Test
        @DisplayName("머신이 넉넉하면 종류와 관계없이 안내하지 않는다")
        void measure_machineLargeEnough_noHint() {
            // Given
            HostResources.Vm vm = new HostResources.Vm(14, 12 * GB);

            // When
            Stages.Measured measured = Stages.measure(14, memory, false, Optional.of(vm), Stages.MachineKind.WSL);

            // Then
            assertThat(measured.lines()).hasSize(1);
        }

        @Test
        @DisplayName("Windows 수치(CPU 16, 사용 가능 6.8GB, WSL 머신 CPU 16·7.8GB): 메모리 예산은 이 PC 기준이고 머신을 키워도 늘지 않는다고 알린다")
        void measure_windowsHostMemoryBinds_saysSo() {
            // Given
            HostResources.Memory windows = new HostResources.Memory(6_800 * GB / 1000, "GlobalMemoryStatusEx");
            HostResources.Vm vm = new HostResources.Vm(16, 7_800 * GB / 1000);

            // When
            Stages.Measured measured = Stages.measure(16, windows, false, Optional.of(vm), Stages.MachineKind.WSL);

            // Then
            assertThat(measured.budget()
                    .memoryGb()).isCloseTo(4.8, within(1e-6));
            assertThat(measured.budget()
                    .containerGb()).isCloseTo(5.8, within(1e-6));
            assertThat(measured.lines()).containsExactly(
                    "== 자원 (CPU 16, 쓸 수 있는 메모리 6.8GB(GlobalMemoryStatusEx), podman machine CPU 16·메모리 7.8GB)",
                    "   메모리 예산은 이 PC의 쓸 수 있는 메모리로 정했습니다(6.8GB − 남길 몫 2GB): 머신이 쓰는 메모리도 이 PC에서 나가므로 머신을 키워도 늘지 않습니다. 늘리려면 이 PC에서 다른 프로그램을 닫으세요.");
        }

        @Test
        @DisplayName("머신을 읽지 못하면 이 PC 기준만 쓰고 그렇다고 적는다")
        void measure_machineUnreadable_usesHostAndSaysSo() {
            // When
            Stages.Measured measured = Stages.measure(14, memory, false, Optional.empty(), Stages.MachineKind.OTHER);

            // Then
            assertThat(measured.budget()).isEqualTo(Budget.shared(13, 22));
            assertThat(measured.lines()).containsExactly(
                    "== 자원 (CPU 14, 쓸 수 있는 메모리 24.0GB(vm_stat), podman machine의 크기를 읽지 못해(podman info) 이 PC 기준만)");
        }
    }

    @Nested
    @DisplayName("prepareParts 테스트")
    class PreparePartsTest {

        @Test
        @DisplayName("e2e는 코어·데모 dist와 실행 jar가 필요하다")
        void prepareParts_e2eReal_needsAll() {
            // Given
            List<String> steps = List.of("e2e");

            // When
            Stages.PrepareParts parts = Stages.prepareParts(steps, false);

            // Then
            assertThat(parts.describe()).isEqualTo("코어 프론트 빌드, 데모 프론트 빌드, 데모의 개발용 실행 jar, 판매하는 데모의 실행 jar");
        }

        @Test
        @DisplayName("upgrade는 배포하는 실행 jar를 읽으므로 개발용이 아니라 배포용 jar를 만든다")
        void prepareParts_upgrade_needsReleaseJar() {
            // Given
            List<String> steps = List.of("upgrade");

            // When
            Stages.PrepareParts parts = Stages.prepareParts(steps, true);

            // Then
            assertThat(parts.describe()).isEqualTo("데모 프론트 빌드, 데모의 배포용 실행 jar");
        }

        @Test
        @DisplayName("e2e와 upgrade를 함께 실행하면 개발용 jar와 배포용 jar를 모두 만든다")
        void prepareParts_e2eAndUpgrade_needsBothJars() {
            // Given
            List<String> steps = List.of("e2e", "upgrade");

            // When
            Stages.PrepareParts parts = Stages.prepareParts(steps, true);

            // Then
            assertThat(parts.devJar()).isTrue();
            assertThat(parts.releaseJar()).isTrue();
        }

        @Test
        @DisplayName("ui-demo-*는 데모 dist를 준비에서 받는다(단계가 다시 빌드하지 않는다)")
        void prepareParts_e2eDemo_needsDemoDist() {
            // Given
            List<String> steps = List.of("ui-demo-firefox");

            // When
            Stages.PrepareParts parts = Stages.prepareParts(steps, true);

            // Then
            assertThat(parts.describe()).isEqualTo("데모 프론트 빌드");
        }

        @Test
        @DisplayName("frontend가 통과했으면 코어 dist는 다시 만들지 않는다(스타일 가이드 번들은 frontend가 만들지 않으므로 만든다)")
        void prepareParts_frontendPassed_skipsCoreBuild() {
            // Given
            List<String> steps = List.of("ui-core-chromium");

            // When
            Stages.PrepareParts parts = Stages.prepareParts(steps, true);

            // Then
            assertThat(parts.core()).isFalse();
            assertThat(parts.describe()).isEqualTo("스타일 가이드 E2E 번들");
        }

        @Test
        @DisplayName("코어 화면 E2E를 도는 작업(ui-core-*)만 스타일 가이드 번들을 받는다")
        void prepareParts_styleguide_onlyForCoreScreens() {
            // Given
            List<String> withCore = List.of("ui-core-webkit");
            List<String> withoutCore = List.of("ui-demo-webkit", "new-site", "e2e", "upgrade");

            // When
            Stages.PrepareParts coreParts = Stages.prepareParts(withCore, true);
            Stages.PrepareParts otherParts = Stages.prepareParts(withoutCore, false);

            // Then
            assertThat(coreParts.styleguide()).isTrue();
            assertThat(otherParts.styleguide()).isFalse();
        }

        @Test
        @DisplayName("고른 단계가 준비할 것이 없으면 frontend가 만든 코어 dist를 쓴다고 알린다")
        void prepareParts_nothing_describesFrontendDist() {
            // Given
            List<String> steps = List.of("new-site");

            // When
            Stages.PrepareParts parts = Stages.prepareParts(steps, true);

            // Then
            assertThat(parts.describe()).isEqualTo("frontend가 만든 코어 dist를 씁니다");
        }
    }

    @Nested
    @DisplayName("Options.parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("모르는 단계 이름은 사용법과 함께 거부한다")
        void parse_unknownStep_isRejected() {
            // Given
            List<String> args = List.of("--only", "nosuchstep");

            // When, Then
            assertThatThrownBy(() -> Options.parse(args)).isInstanceOf(Options.UsageException.class)
                    .hasMessage("모르는 단계: nosuchstep");
        }

        @Test
        @DisplayName("selftest는 모르는 단계다(명령의 자기 검사는 backend의 JUnit 테스트가 한다)")
        void parse_selftest_isRejected() {
            // Given
            List<String> args = List.of("--skip", "selftest");

            // When, Then
            assertThatThrownBy(() -> Options.parse(args)).hasMessage("모르는 단계: selftest");
        }

        @Test
        @DisplayName("--clean-clone과 --public-tree는 함께 쓰지 않는다")
        void parse_cleanCloneAndPublicTree_isRejected() {
            // Given
            List<String> args = List.of("--clean-clone", "--public-tree");

            // When, Then
            assertThatThrownBy(() -> Options.parse(args)).hasMessage("--clean-clone과 --public-tree는 함께 쓰지 않습니다");
        }

        @Test
        @DisplayName("--public-tree는 공개 트리에 넘기는 옵션에 들어가지 않는다(다시 꺼내지 않게)")
        void parse_publicTree_notPassedThrough() throws Options.UsageException {
            // Given
            List<String> args = List.of("--public-tree", "--only", "leaks");

            // When
            Options options = Options.parse(args);

            // Then
            assertThat(options.publicTree()).isTrue();
            assertThat(options.passthrough()).containsExactly("--only", "leaks");
        }

        @Test
        @DisplayName("--jobs 값이 1 이상의 정수가 아니면 거부한다")
        void parse_jobsZero_isRejected() {
            // Given
            List<String> args = List.of("--jobs", "0");

            // When, Then
            assertThatThrownBy(() -> Options.parse(args)).hasMessage("--jobs에는 1 이상의 정수를 주세요: 0");
        }

        @Test
        @DisplayName("--clean-clone이 복제본에 넘기는 옵션에는 --clean-clone과 --selftest-fake가 없다")
        void parse_cleanClone_passesOtherOptions() throws Exception {
            // Given
            List<String> args = List.of("--clean-clone", "--strict", "--only", "backend", "--jobs", "2",
                    "--trace-first-run");

            // When
            Options options = Options.parse(args);

            // Then
            assertThat(options.passthrough()).containsExactly("--strict", "--only", "backend", "--jobs", "2",
                    "--trace-first-run");
            assertThat(options.traceFirstRun()).isTrue();
        }

        @Test
        @DisplayName("첫 실패의 자료는 CI가 올리는 기록 폴더에 남기고 앞선 실행의 것은 지운다")
        void e2eEnv_evidenceBesideLog(@TempDir Path dir) throws Exception {
            // Given
            Path old = Files.createDirectories(dir.resolve("e2e-first-failures"));
            Files.writeString(old.resolve("old.md"), "x");

            // When
            Map<String, String> env = RealStages.e2eEnv(dir.resolve("e2e.log"));

            // Then
            assertThat(env).containsEntry("KASL_E2E_SKIP_BUILD", "1")
                    .containsEntry("KASL_E2E_EVIDENCE_DIR", old.toAbsolutePath()
                            .toString());
            assertThat(old).doesNotExist();
        }

        @Test
        @DisplayName("기본은 화면 E2E·실제 서버 E2E에 --trace-on-rerun을 넘기고, --trace-first-run이면 넘기지 않는다")
        void recordingArgs_defaultRerunsFailedWithTrace() throws Exception {
            // When, Then
            assertThat(RealStages.recordingArgs(Options.parse(List.of()))).containsExactly("--trace-on-rerun");
            assertThat(RealStages.recordingArgs(Options.parse(List.of("--trace-first-run")))).isEmpty();
        }

        @Test
        @DisplayName("--trace-on-rerun은 check all의 옵션으로 받지 않는다(test ui·test e2e demo의 옵션이다)")
        void parse_traceOnRerun_isRejected() {
            // When, Then
            assertThatThrownBy(() -> Options.parse(List.of("--trace-on-rerun")))
                    .isInstanceOf(Options.UsageException.class);
        }

        @Test
        @DisplayName("--jobs 1이면 frontend 단계의 npm run check도 하나씩 돌게 KASL_CHECK_JOBS=1을 준다")
        void frontendEnv_jobsOne_serialChecks() throws Exception {
            // When, Then
            assertThat(RealStages.frontendEnv(Options.parse(List.of("--jobs", "1"))))
                    .containsExactly(Map.entry("KASL_CHECK_JOBS", "1"));
            assertThat(RealStages.frontendEnv(Options.parse(List.of("--jobs", "2")))).isEmpty();
            assertThat(RealStages.frontendEnv(Options.parse(List.of()))).isEmpty();
        }

        @Test
        @DisplayName("--only와 --skip으로 고른 단계를 가린다")
        void parse_onlyAndSkip_selectSteps() throws Exception {
            // Given
            List<String> args = List.of("--only", "backend,frontend", "--skip", "frontend");

            // When
            Options options = Options.parse(args);

            // Then
            assertThat(Stages.ALL.stream()
                    .filter(options::selected)).containsExactly("backend");
        }

        @Test
        @DisplayName("--only와 --skip은 묶음 이름을 받아 그 작업들로 푼다")
        void parse_groupNames_selectTasks() throws Exception {
            // Given
            List<String> args = List.of("--only", "ui,deploy", "--skip", "ui-demo");

            // When
            Options options = Options.parse(args);

            // Then
            assertThat(Stages.ALL.stream()
                    .filter(options::selected)).containsExactly("ui-core-chromium", "deploy");
        }

        @Test
        @DisplayName("기본은 Firefox·WebKit의 화면 E2E만 빼고, --all-engines나 --strict면 모든 단계를 고른다")
        void selected_engineScope_defaultIsChromium() throws Exception {
            // When, Then
            assertThat(selected()).containsExactly("leaks", "manual-operator", "backend", "frontend",
                    "ui-core-chromium", "ui-demo-chromium", "e2e", "new-site", "upgrade", "deploy", "code",
                    "schema-sql", "public-api", "dependency-locks");
            assertThat(selected("--all-engines")).containsExactlyElementsOf(Stages.ALL);
            assertThat(selected("--strict")).containsExactlyElementsOf(Stages.ALL);
        }

        @Test
        @DisplayName("--only에 단계 이름을 적으면 그 엔진이 돌고, 묶음 이름은 기본이면 Chromium만 고른다")
        void selected_onlyStepName_runsThatEngine() throws Exception {
            // When, Then
            assertThat(selected("--only", "ui-core-webkit")).containsExactly("ui-core-webkit");
            assertThat(selected("--only", "ui-demo,ui-core-webkit")).containsExactly("ui-core-webkit",
                    "ui-demo-chromium");
            assertThat(selected("--only", "ui")).containsExactly("ui-core-chromium", "ui-demo-chromium");
            assertThat(selected("--only", "ui-demo", "--all-engines")).containsExactly("ui-demo-chromium",
                    "ui-demo-firefox", "ui-demo-webkit");
        }

        @Test
        @DisplayName("--all-engines는 --clean-clone·--public-tree가 안쪽 실행에 넘긴다")
        void parse_allEngines_passedThrough() throws Exception {
            // When, Then
            assertThat(Options.parse(List.of("--public-tree", "--all-engines"))
                    .passthrough()).containsExactly("--all-engines");
            assertThat(Options.parse(List.of("--clean-clone", "--all-engines", "--only", "e2e"))
                    .passthrough()).containsExactly("--all-engines", "--only", "e2e");
        }

        @Test
        @DisplayName("e2e 단계는 기본이면 --project=chromium을, --all-engines나 --strict면 --all-engines를 넘긴다")
        void realEngineArgs_followScope() throws Exception {
            // When, Then
            assertThat(RealStages.realEngineArg(Options.parse(List.of()))).isEqualTo("--project=chromium");
            assertThat(RealStages.realEngineArg(Options.parse(List.of("--all-engines")))).isEqualTo("--all-engines");
            assertThat(RealStages.realEngineArg(Options.parse(List.of("--strict")))).isEqualTo("--all-engines");
        }

        private static List<String> selected(String... args) throws Exception {
            Options options = Options.parse(List.of(args));
            return Stages.ALL.stream()
                    .filter(options::selected)
                    .toList();
        }

        @Test
        @DisplayName("단계 표에 없는 이름(gitleaks, public, manual, 엔진 없는 화면 E2E, e2e-real, verification)은 모르는 단계다")
        void parse_oldStageNames_areRejected() {
            // e2e-로 시작하는 이름은 LegacyCommandNamesTest가 저장소의 글에서 찾아 막으므로 이어 붙여 만든다
            for (String old : List.of("gitleaks", "public", "manual", "e2e" + "-core", "e2e" + "-demo",
                    "e2e" + "-webkit",
                    "e2e-real", "verification")) {
                assertThatThrownBy(() -> Options.parse(List.of("--only", old))).hasMessage("모르는 단계: " + old);
            }
        }
    }

    @Nested
    @DisplayName("usesBrowsers 테스트")
    class UsesBrowsersTest {

        @Test
        @DisplayName("브라우저를 띄우는 단계(세 엔진 모두 컨테이너)만 브라우저 점검을 거친다(manual-operator는 원고만 본다)")
        void usesBrowsers_browserStagesOnly() {
            // When
            List<String> steps = Stages.ALL.stream()
                    .filter(Stages::usesBrowsers)
                    .toList();

            // Then
            assertThat(steps).containsExactly("ui-core-chromium", "ui-core-firefox", "ui-core-webkit",
                    "ui-demo-chromium",
                    "ui-demo-firefox", "ui-demo-webkit", "e2e", "new-site");
        }
    }

    @Nested
    @DisplayName("machineKind 테스트")
    class MachineKindTest {

        @Test
        @DisplayName("기본 머신의 VMType이 wsl이면 WSL이다")
        void machineKind_defaultWsl_isWsl() {
            // Given: Windows의 Podman 6.2가 낸 출력
            String json = """
                    [{"Name":"podman-machine-default","Default":true,"Running":true,"VMType":"wsl","CPUs":8,"Memory":"2147483648"}]
                    """;

            // When
            Stages.MachineKind kind = Stages.machineKind(json);

            // Then
            assertThat(kind).isEqualTo(Stages.MachineKind.WSL);
        }

        @Test
        @DisplayName("기본 머신을 고른다: 다른 머신이 WSL이어도 기본이 hyperv면 Hyper-V다")
        void machineKind_picksDefaultMachine() {
            // Given
            String json = """
                    [{"Name":"old","Default":false,"VMType":"wsl"},{"Name":"hv","Default":true,"VMType":"hyperv"}]
                    """;

            // When
            Stages.MachineKind kind = Stages.machineKind(json);

            // Then
            assertThat(kind).isEqualTo(Stages.MachineKind.HYPERV);
        }

        @Test
        @DisplayName("기본 표시가 없어도 머신이 하나면 그것의 종류다")
        void machineKind_singleMachineWithoutDefault_usesIt() {
            // Given
            String json = """
                    [{"Name":"podman-machine-default","Default":false,"VMType":"WSL"}]
                    """;

            // When
            Stages.MachineKind kind = Stages.machineKind(json);

            // Then
            assertThat(kind).isEqualTo(Stages.MachineKind.WSL);
        }

        @Test
        @DisplayName("libkrun·applehv는 그 밖이다")
        void machineKind_libkrun_isOther() {
            // Given
            String json = """
                    [{"Name":"podman-machine-default","Default":true,"VMType":"libkrun"}]
                    """;

            // When
            Stages.MachineKind kind = Stages.machineKind(json);

            // Then
            assertThat(kind).isEqualTo(Stages.MachineKind.OTHER);
        }

        @Test
        @DisplayName("기본 머신을 고를 수 없거나 읽지 못하면 모른다")
        void machineKind_ambiguousOrBroken_isUnknown() {
            // Given
            String twoWithoutDefault = """
                    [{"Name":"a","Default":false,"VMType":"wsl"},{"Name":"b","Default":false,"VMType":"hyperv"}]
                    """;

            // When, Then
            assertThat(Stages.machineKind(twoWithoutDefault)).isEqualTo(Stages.MachineKind.UNKNOWN);
            assertThat(Stages.machineKind("[]")).isEqualTo(Stages.MachineKind.UNKNOWN);
            assertThat(Stages.machineKind("")).isEqualTo(Stages.MachineKind.UNKNOWN);
            assertThat(Stages.machineKind("Error: cannot connect")).isEqualTo(Stages.MachineKind.UNKNOWN);
            assertThat(Stages.machineKind("[{\"Name\":\"x\",\"Default\":true}]")).isEqualTo(Stages.MachineKind.UNKNOWN);
        }
    }
}
