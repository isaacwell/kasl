package dev.isaacwell.kasl.devtools.site.rundev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.site.SiteFixture;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;
import dev.isaacwell.kasl.newsite.text.GuideText;

class DevAppTest {

    private static final String COMMANDS = "./kasl";

    private static DevApp.State createState(long devPid, long appPid, int containers) {
        return new DevApp.State(devPid > 0, devPid, appPid, containers, DevApp.DEFAULT_CONFIG, "http://localhost:8080",
                "");
    }

    @Nested
    @DisplayName("decideStart 테스트")
    class DecideStartTest {

        @Test
        @DisplayName("pid 기록의 번호가 살아 있는데 start가 띄운 앱임을 보이지 못하면 1로 거부하고 그 알림을 보인다(기록을 덮어쓰지 않는다)")
        void decideStart_unproven_fails() {
            // Given
            DevApp.State state = new DevApp.State(false, 0, 0, 0, DevApp.DEFAULT_CONFIG, "", "기록과 시작 시각이 다른 프로세스");

            // When
            DevApp.Verdict verdict = DevApp.decideStart(state, false, null, COMMANDS);

            // Then
            assertThat(List.of(verdict.proceed(), verdict.exit(), verdict.message())).containsExactly(false, Exit.FAIL,
                    "기록과 시작 시각이 다른 프로세스");
        }

        @Test
        @DisplayName("dev가 실행 중이면 1로 거부하고 dev를 실행한 터미널에서 Ctrl+C로 끝내라고 알린다")
        void decideStart_devRunning_fails() {
            // When
            DevApp.Verdict verdict = DevApp.decideStart(createState(42, 0, 3), false, null, COMMANDS);

            // Then
            assertThat(verdict.proceed()).isFalse();
            assertThat(verdict.exit()).isEqualTo(Exit.FAIL);
            assertThat(verdict.message()).contains("pid 42", "Ctrl+C");
        }

        @Test
        @DisplayName("앱이 실행 중인데 --no-app이면 0으로 끝내고 stop 뒤 start --no-app을 알린다")
        void decideStart_appRunningWithNoApp_okWithHint() {
            // When
            DevApp.Verdict verdict = DevApp.decideStart(createState(0, 7, 3), true, null, COMMANDS);

            // Then
            assertThat(verdict.proceed()).isFalse();
            assertThat(verdict.exit()).isEqualTo(Exit.OK);
            assertThat(verdict.message()).containsSubsequence("    ./kasl stop\n", "    ./kasl start --no-app");
        }

        @Test
        @DisplayName("앱이 다른 구성으로 실행 중이면 1로 거부하고 restart --config를 알린다")
        void decideStart_otherConfig_failsWithRestartHint() {
            // When
            DevApp.Verdict verdict = DevApp.decideStart(createState(0, 7, 3), false, "ai-invite", "./kasl-repo demo");

            // Then
            assertThat(verdict.exit()).isEqualTo(Exit.FAIL);
            assertThat(verdict.message()).contains("./kasl-repo demo restart --config ai-invite");
        }

        @Test
        @DisplayName("컨테이너만 실행 중이면 계속한다(컨테이너는 두고 앱만 실행한다)")
        void decideStart_containersOnly_proceeds() {
            // When
            DevApp.Verdict verdict = DevApp.decideStart(createState(0, 0, 3), false, null, COMMANDS);

            // Then
            assertThat(verdict.proceed()).isTrue();
        }

        @Test
        @DisplayName("같은 구성으로 이미 실행 중이면 0으로 끝내고 구성 이름과 주소를 알린다")
        void decideStart_sameConfigRunning_ok() {
            // When
            DevApp.Verdict verdict = DevApp.decideStart(createState(0, 7, 3), false, null, COMMANDS);

            // Then
            assertThat(verdict.proceed()).isFalse();
            assertThat(verdict.exit()).isEqualTo(Exit.OK);
            assertThat(verdict.message()).contains("이미 실행 중입니다 (구성: default", "http://localhost:8080/\n",
                    "./kasl restart\n");
        }
    }

    @Nested
    @DisplayName("decideStop 테스트")
    class DecideStopTest {

        @Test
        @DisplayName("dev가 실행 중이면 1로 거부하고 그 터미널에서 Ctrl+C를 알린다")
        void decideStop_devRunning_fails() {
            // When
            DevApp.Verdict verdict = DevApp.decideStop(createState(42, 0, 3), COMMANDS);

            // Then
            assertThat(verdict.exit()).isEqualTo(Exit.FAIL);
            assertThat(verdict.message()).contains("dev를 실행한 터미널에서 Ctrl+C", "./kasl stop");
        }

        @Test
        @DisplayName("실행 중인 것이 없으면 0과 실행 중인 것이 없다는 알림")
        void decideStop_nothing_ok() {
            // When
            DevApp.Verdict verdict = DevApp.decideStop(createState(0, 0, 0), COMMANDS);

            // Then
            assertThat(verdict.proceed()).isFalse();
            assertThat(verdict.exit()).isEqualTo(Exit.OK);
            assertThat(verdict.message()).isEqualTo("실행 중인 것이 없습니다.");
        }

        @Test
        @DisplayName("컨테이너만 실행 중이면 계속한다")
        void decideStop_containersOnly_proceeds() {
            // When
            DevApp.Verdict verdict = DevApp.decideStop(createState(0, 0, 2), COMMANDS);

            // Then
            assertThat(verdict.proceed()).isTrue();
        }
    }

    @Nested
    @DisplayName("decideRestart 테스트")
    class DecideRestartTest {

        @Test
        @DisplayName("앱이 없으면 1로 거부하고 start를 알린다")
        void decideRestart_noApp_fails() {
            // When
            DevApp.Verdict verdict = DevApp.decideRestart(createState(0, 0, 3), COMMANDS);

            // Then
            assertThat(verdict.exit()).isEqualTo(Exit.FAIL);
            assertThat(verdict.message()).endsWith("   ./kasl start");
        }

        @Test
        @DisplayName("dev가 실행 중이면 1로 거부한다")
        void decideRestart_devRunning_fails() {
            // When
            DevApp.Verdict verdict = DevApp.decideRestart(createState(42, 0, 3), COMMANDS);

            // Then
            assertThat(verdict.exit()).isEqualTo(Exit.FAIL);
        }
    }

    @Nested
    @DisplayName("restart의 포트 테스트")
    class RestartPortTest {

        @Test
        @DisplayName("실행 기록의 주소에서 포트를 읽고, 주소가 없거나 모르는 모양이면 0이다")
        void portOf_savedUrl_portOrZero() {
            // When / Then
            assertThat(DevApp.portOf("http://localhost:8123")).isEqualTo(8123);
            assertThat(DevApp.portOf("")).isZero();
            assertThat(DevApp.portOf("http://localhost")).isZero();
        }

        @Test
        @DisplayName("앞선 실행의 포트를 예약해 그대로 쓴다")
        void keepPort_free_keepsPrevious() {
            // Given
            List<Integer> claimed = new ArrayList<>();
            List<String> notices = new ArrayList<>();

            // When
            int port = DevApp.keepPort(8123, claimed::add, notices::add);

            // Then
            assertThat(port).isEqualTo(8123);
            assertThat(claimed).containsExactly(8123);
            assertThat(notices).isEmpty();
        }

        @Test
        @DisplayName("그 포트를 다른 프로그램이 가져갔으면 알리고 빈 포트를 고르게 한다(0)")
        void keepPort_taken_noticeAndZero() {
            // Given
            List<String> notices = new ArrayList<>();

            // When
            int port = DevApp.keepPort(8123, candidate -> false, notices::add);

            // Then
            assertThat(port).isZero();
            assertThat(notices).singleElement()
                    .asString()
                    .contains("8123", "빈 포트");
        }

        @Test
        @DisplayName("앞선 포트를 모르면 예약도 알림도 하지 않는다")
        void keepPort_unknown_zeroSilently() {
            // Given
            List<Integer> claimed = new ArrayList<>();
            List<String> notices = new ArrayList<>();

            // When
            int port = DevApp.keepPort(0, claimed::add, notices::add);

            // Then
            assertThat(port).isZero();
            assertThat(claimed).isEmpty();
            assertThat(notices).isEmpty();
        }
    }

    @Nested
    @DisplayName("decideReset 테스트")
    class DecideResetTest {

        @Test
        @DisplayName("pid 기록의 번호가 살아 있는데 자기 것임을 보이지 못하면 데이터를 지우지 않고(기록 포함) 1로 거부한다")
        void decideReset_unproven_fails() {
            // Given
            DevApp.State state = new DevApp.State(false, 0, 0, 0, DevApp.DEFAULT_CONFIG, "", "기록과 시작 시각이 다른 프로세스");

            // When
            DevApp.Verdict verdict = DevApp.decideReset(state, COMMANDS);

            // Then
            assertThat(List.of(verdict.proceed(), verdict.exit())).containsExactly(false, Exit.FAIL);
        }

        @Test
        @DisplayName("앱과 컨테이너가 실행 중이면 실행 중인 것을 나열하고 먼저 stop을 알린다")
        void decideReset_running_failsWithList() {
            // When
            DevApp.Verdict verdict = DevApp.decideReset(createState(0, 7, 3), COMMANDS);

            // Then
            assertThat(verdict.exit()).isEqualTo(Exit.FAIL);
            assertThat(verdict.message()).isEqualTo(
                    """
                            실행 중이라 데이터를 삭제할 수 없습니다.

                              앱(백엔드)        실행 중 (pid 7)
                              개발용 컨테이너   3개 실행 중

                              아래 명령을 차례로 실행합니다.
                                ./kasl stop
                                ./kasl reset""");
        }

        @Test
        @DisplayName("실행 중인 것이 없으면 계속한다(확인을 묻지 않는다)")
        void decideReset_nothing_proceeds() {
            // When
            DevApp.Verdict verdict = DevApp.decideReset(createState(0, 0, 0), COMMANDS);

            // Then
            assertThat(verdict.proceed()).isTrue();
        }
    }

    private static RunDevSettings createDev(Path root) {
        return new RunDevSettings(root, root.resolve("build/run-dev"), "run-dev-test",
                ServicesSettings::forSite, List.of(), () -> null, root, root, "P", "B", 5173, "dev-owner",
                List.of("--kasl.media.base-url="), COMMANDS);
    }

    private static DevApp createApp(Path root) {
        return new DevApp(SiteFixture.createContext(root, new ByteArrayOutputStream()), new DevAppSettings(createDev(
                root), List.of(), Map.of(DevApp.DEFAULT_CONFIG, List.of()), ""));
    }

    @Nested
    @DisplayName("builtConfig 테스트")
    class BuiltConfigTest {

        @Test
        @DisplayName("빌드한 구성을 기록하고, 그 뒤에 다른 명령이 jar를 다시 만들었으면 기본 구성으로 판단한다")
        void builtConfig_rebuiltByOtherCommand_isDefault(@TempDir Path root) throws IOException {
            // Given
            RunDevSettings dev = createDev(root);
            DevApp app = new DevApp(SiteFixture.createContext(root, new ByteArrayOutputStream()), new DevAppSettings(
                    dev, List.of(), Map.of(DevApp.DEFAULT_CONFIG, List.of(), "selling", List.of()), ""));
            Path jar = Files.writeString(root.resolve("app.jar"), "jar");
            Files.createDirectories(dev.stateDir());

            // When
            String before = app.builtConfig(jar);
            app.recordBuild(jar, "selling");
            String recorded = app.builtConfig(jar);
            Files.setLastModifiedTime(jar, FileTime.fromMillis(1_000));
            String rebuilt = app.builtConfig(jar);

            // Then
            assertThat(List.of(before, recorded, rebuilt)).containsExactly("default", "selling", "default");
        }
    }

    @Nested
    @DisplayName("writeIdeEnv 테스트")
    class WriteIdeEnvTest {

        @Test
        @DisplayName("접속 정보에 사이트 값 넷과 주소·포트를 더해 앱에 필요한 값을 한 파일에 담고, 도구만 쓰는 값은 넣지 않는다")
        void writeIdeEnv_state_containsAllValuesAppNeeds(@TempDir Path root) throws IOException {
            // Given
            Path yaml = root.resolve("backend/src/main/resources/application.yaml");
            Files.createDirectories(yaml.getParent());
            Files.writeString(yaml, "kasl:\n  site:\n    code: sample\n");
            Path state = ServicesSettings.forSite(SiteFixture.createContext(root, new ByteArrayOutputStream()))
                    .stateFile();
            Files.createDirectories(state.getParent());
            Files.writeString(state, "SPRING_DATASOURCE_PASSWORD=pw\nKASL_DEV_DB_PORT=15432\n");

            // When
            createApp(root).writeIdeEnv(8081);

            // Then
            assertThat(Files.readAllLines(root.resolve("build/run-dev/ide.env")))
                    .contains("SPRING_DATASOURCE_PASSWORD=pw", "KASL_SITE_CODE=sample",
                            "KASL_FILES_DIR=" + root.resolve("build/dev-uploads"), "KASL_ADMIN_PATH=/admin",
                            "KASL_ADMIN_BOOTSTRAPUSERNAME=dev-owner",
                            "SPRING_APPLICATION_JSON={\"server.address\":\"127.0.0.1\",\"server.port\":\"8081\","
                                    + "\"kasl.site.base-url\":\"http://localhost:8081\",\"kasl.media.base-url\":\"\"}")
                    .noneMatch(line -> line.startsWith("KASL_DEV_"));
        }
    }

    @Nested
    @DisplayName("startGuide 테스트")
    class StartGuideTest {

        @Test
        @DisplayName("주소와 명령을 한 줄에 하나씩 줄 끝에 두고, 줄마다 80칸을 넘지 않으며, 링크 값은 보이지 않는다")
        void startGuide_withMail_oneThingPerLine(@TempDir Path root) throws IOException {
            // Given
            Path link = root.resolve("build/run-dev/setup-link");
            Files.createDirectories(link.getParent());
            Files.writeString(link, "http://localhost:8080/admin/setup#token123\n");

            // When
            String guide = createApp(root).startGuide("http://localhost:8080", "default", "http://localhost:18025/",
                    true);

            // Then
            assertThat(guide.lines()).contains("사이트를 실행했습니다 (구성: default)",
                    "  사이트        http://localhost:8080/",
                    "  관리자 화면   http://localhost:8080/admin",
                    "  이메일 보기   http://localhost:18025/",
                    "  중지                    ./kasl stop")
                    .allSatisfy(line -> assertThat(GuideText.columns(line)).isLessThanOrEqualTo(GuideText.WIDTH));
            assertThat(guide).doesNotContain("token123", "--setup-link");
        }

        @Test
        @DisplayName("이메일 수신이 실행 중이 아니면 이메일 줄이 없고, 링크의 주소가 다르면 다시 받는 명령을 알린다")
        void startGuide_otherLinkAddress_tellsReissue(@TempDir Path root) throws IOException {
            // Given
            Path link = root.resolve("build/run-dev/setup-link");
            Files.createDirectories(link.getParent());
            Files.writeString(link, "http://localhost:5173/admin/setup#token123\n");

            // When
            String guide = createApp(root).startGuide("http://localhost:8080", "default", null, true);

            // Then
            assertThat(guide.lines()).contains("    http://localhost:5173", "    ./kasl restart --setup-link")
                    .noneMatch(line -> line.contains("이메일"));
        }

        @Test
        @DisplayName("첫 관리자가 이미 패스키를 등록했으면 처음 로그인하는 안내를 보이지 않는다")
        void startGuide_adminReady_omitsFirstLogin(@TempDir Path root) throws IOException {
            // Given
            Path link = root.resolve("build/run-dev/setup-link");
            Files.createDirectories(link.getParent());
            Files.writeString(link, "http://localhost:8080/admin/setup#token123\n");

            // When
            String guide = createApp(root).startGuide("http://localhost:8080", "default", null, false);

            // Then
            assertThat(guide).contains("관리자 화면")
                    .doesNotContain("처음 로그인할 때", "setup-link");
        }
    }

    @Nested
    @DisplayName("linkBase 테스트")
    class LinkBaseTest {

        @Test
        @DisplayName("링크에서 scheme://host:port만 꺼낸다")
        void linkBase_link_returnsOrigin() {
            // When
            String base = DevApp.linkBase("http://localhost:8081/admin/setup#token");

            // Then
            assertThat(base).isEqualTo("http://localhost:8081");
        }
    }

    @Nested
    @DisplayName("hasFrontend 테스트")
    class HasFrontendTest {

        @Test
        @DisplayName("jar에 화면의 매니페스트가 있으면 참, 없으면 거짓")
        void hasFrontend_manifestEntry_detected(@TempDir Path dir) throws IOException {
            // Given
            Path with = createJar(dir.resolve("with.jar"), DevApp.FRONTEND_ENTRY);
            Path without = createJar(dir.resolve("without.jar"), "BOOT-INF/classes/application.yaml");

            // When, Then
            assertThat(DevApp.hasFrontend(with)).isTrue();
            assertThat(DevApp.hasFrontend(without)).isFalse();
        }

        private Path createJar(Path jar, String entry) throws IOException {
            try (OutputStream file = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(file)) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write(new byte[]{'{', '}'});
                zip.closeEntry();
            }
            return jar;
        }
    }

    @Nested
    @DisplayName("runSteps 테스트")
    class RunStepsTest {

        private static RunDevSettings.Step step(String name, Path dir) {
            return new RunDevSettings.Step(List.of(name), dir);
        }

        @Test
        @DisplayName("모두 성공하면 준 차례대로 모두 돌리고 null")
        void runSteps_allOk_runsInOrder(@TempDir Path dir) {
            // Given
            List<String> ran = new ArrayList<>();

            // When
            DevApp.FailedStep failed = DevApp.runSteps(List.of(step("a", dir), step("b", dir), step("c", dir)), s -> {
                ran.add(s.command()
                        .getFirst());
                return Exit.OK;
            });

            // Then
            assertThat(failed).isNull();
            assertThat(ran).containsExactly("a", "b", "c");
        }

        @Test
        @DisplayName("한 단계가 실패하면 뒤 단계는 돌리지 않고 그 단계와 종료 코드를 돌려준다")
        void runSteps_stepFails_stopsThere(@TempDir Path dir) {
            // Given
            List<String> ran = new ArrayList<>();
            RunDevSettings.Step b = step("b", dir);

            // When
            DevApp.FailedStep failed = DevApp.runSteps(List.of(step("a", dir), b, step("c", dir)), s -> {
                ran.add(s.command()
                        .getFirst());
                return s.equals(b) ? 7 : Exit.OK;
            });

            // Then
            assertThat(ran).containsExactly("a", "b");
            assertThat(failed).isEqualTo(new DevApp.FailedStep(b, 7));
        }
    }

    @Nested
    @DisplayName("startedAppPid 테스트")
    class StartedAppPidTest {

        @Test
        @DisplayName("살아 있는 번호의 시작 시각이 기록과 크게 다르고 명령줄로도 보이지 못하면 0이고, 판정은 UNPROVEN이다(pid 파일을 지우지 않게)")
        void startedAppPid_startDiffers_unproven(@TempDir Path dir) throws IOException {
            // Given: 이 테스트를 돌리는 JVM을 한 시간 앞에 시작한 것으로 적는다(jar 기록 없음)
            Files.writeString(dir.resolve("start-app.pid"), "PID=" + ProcessHandle.current()
                    .pid() + "\nSTARTED="
                    + Instant.now()
                            .minus(Duration.ofHours(1))
                    + "\n");

            // When
            long pid = DevApp.startedAppPid(dir);
            OwnedProcess.Match match = DevApp.lookupStartedApp(dir)
                    .match();

            // Then
            assertThat(List.of(pid, match)).containsExactly(0L, OwnedProcess.Match.UNPROVEN);
        }

        @Test
        @DisplayName("pid 파일이 없거나 숫자가 아니면 0")
        void startedAppPid_missingOrBad_zero(@TempDir Path dir) throws IOException {
            // Given
            Path bad = Files.createDirectories(dir.resolve("bad"));
            Files.writeString(bad.resolve("start-app.pid"), "abc\n");

            // When, Then
            assertThat(DevApp.startedAppPid(dir.resolve("none"))).isZero();
            assertThat(DevApp.startedAppPid(bad)).isZero();
        }

        @Test
        @DisplayName("번호만 적힌 pid 파일은 살아 있는 프로세스를 가리켜도 0이다(시작 시각이 없어 자기 것임을 보일 수 없다)")
        void startedAppPid_oldFormat_zero(@TempDir Path dir) throws IOException {
            // Given: 이 테스트를 돌리는 JVM의 pid를 적는다
            Files.writeString(dir.resolve("start-app.pid"), ProcessHandle.current()
                    .pid() + "\n");

            // When, Then
            assertThat(DevApp.startedAppPid(dir)).isZero();
        }

        @Test
        @DisplayName("pid 파일에 적힌 시작 시각이 그 프로세스의 것과 같으면 그 번호다(명령줄은 요구하지 않는다)")
        void startedAppPid_recordedStart_pid(@TempDir Path dir) {
            // Given: 이 테스트를 돌리는 JVM을 start가 띄운 앱처럼 적는다(jar 기록 없음)
            OwnedProcess.record(dir.resolve("start-app.pid"), ProcessHandle.current());

            // When, Then
            assertThat(DevApp.startedAppPid(dir)).isEqualTo(ProcessHandle.current()
                    .pid());
        }

        @Test
        @DisplayName("명령줄을 아는 OS에서 상태 파일의 jar가 명령줄에 없으면 시작 시각이 같아도 0이다")
        void startedAppPid_jarNotInCommandLine_zero(@TempDir Path dir) throws IOException {
            assumeTrue(ProcessHandle.current()
                    .info()
                    .commandLine() // process-info-allowed: 테스트가 명령줄을 아는 OS인지 본다
                    .isPresent(), "이 OS의 JDK는 명령줄을 주지 않습니다");
            // Given
            OwnedProcess.record(dir.resolve("start-app.pid"), ProcessHandle.current());
            Files.writeString(dir.resolve("start-app.env"), "JAR=" + dir.resolve("app.jar") + "\n");

            // When, Then
            assertThat(DevApp.startedAppPid(dir)).isZero();
        }
    }

    @Nested
    @DisplayName("busyMessage 테스트")
    class BusyMessageTest {

        @Test
        @DisplayName("잠금을 잡지 못하면 dev나 다른 명령이 실행 중이라고 알리고, dev의 pid를 알면 함께 적는다")
        void busyMessage_pid_included() {
            // When, Then
            assertThat(DevApp.busyMessage(42)).contains("다른 개발용 실행 명령이", "start·stop·restart·reset이라면", "dev pid 42",
                    "Ctrl+C");
            assertThat(DevApp.busyMessage(0)).doesNotContain("pid");
        }
    }
}
