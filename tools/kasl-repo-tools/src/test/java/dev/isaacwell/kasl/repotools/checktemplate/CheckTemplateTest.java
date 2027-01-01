package dev.isaacwell.kasl.repotools.checktemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.RunId;
import dev.isaacwell.kasl.infra.InfraCommands;
import dev.isaacwell.kasl.newsite.NewSiteException;
import dev.isaacwell.kasl.newsite.SiteQuestions;
import dev.isaacwell.kasl.newsite.SiteRequest;

class CheckTemplateTest {

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    /** 저장소의 파일 몇 개를 임시 폴더로 옮긴다(고쳐 보는 테스트용). */
    private static Path createRepoCopy(Path dir, String... files) throws IOException {
        for (String file : files) {
            Path target = dir.resolve(file);
            Files.createDirectories(target.getParent());
            Files.copy(repoRoot().resolve(file), target);
        }
        return dir;
    }

    @Nested
    @DisplayName("TemplateChecks.staleRunNames 테스트")
    class StaleRunNamesTest {

        @Test
        @DisplayName("접두어와 실행 id로 시작하고 그 실행이 끝난 이름만 고르고 살아 있는 실행·다른 이름·모양이 아닌 id는 넘긴다")
        void staleRunNames_mixedNames_returnsOnlyFinishedRuns() {
            // Given
            List<String> names = List.of("tplchk00001a-dev-db", "tplchk00001ae2e-dev-db", "tplchk00002b-dev-db",
                    "tplcheck-dev-db", "tplchkABCDEF-dev-db", "tplchk", "demo-dev-db");

            // When
            List<String> stale = TemplateChecks.staleRunNames(names, "tplchk", id -> id.equals("00001a"));

            // Then
            assertThat(stale).containsExactly("tplchk00001a-dev-db", "tplchk00001ae2e-dev-db");
        }

        @Test
        @DisplayName("견본 사이트 코드는 접두어와 이 실행의 id이고 생성기가 받는 모양(16글자까지)이며 e2e 코드(앞 13글자)에도 id가 모두 남는다")
        void code_currentRun_fitsSiteCodeRules() {
            // When
            String code = CheckTemplateCommand.CODE;

            // Then
            assertThat(code).matches("[a-z][a-z0-9]{1,15}")
                    .startsWith(CheckTemplateCommand.CODE_PREFIX)
                    .endsWith(RunId.current());
            assertThat(code.length()).isLessThanOrEqualTo(13);
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("앞의 -- 옵션을 읽고 그 뒤의 첫 인자를 작업 폴더로 쓴다")
        void parse_optionsAndWorkDir_areRead() {
            // When
            CheckTemplateCommand.Options options = CheckTemplateCommand.parse(List.of("--image", "--with-demo", "w"));

            // Then
            assertThat(options).isEqualTo(new CheckTemplateCommand.Options(false, true, true, false, "w"));
        }

        @Test
        @DisplayName("모르는 옵션은 '모르는 옵션: …'과 종료 코드 2다")
        void parse_unknownOption_exitsTwo() {
            // When / Then
            assertThatThrownBy(() -> CheckTemplateCommand.parse(List.of("--bogus")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessage("모르는 옵션: --bogus")
                    .extracting(e -> ((DevToolException) e).exitCode())
                    .isEqualTo(2);
        }

        @Test
        @DisplayName("--check-generated를 읽고, --write-generated는 모르는 옵션이다")
        void parse_checkGenerated_readAndWriteGeneratedRejected() {
            // When
            CheckTemplateCommand.Options options = CheckTemplateCommand.parse(List.of("--check-generated"));

            // Then
            assertThat(options.checkGenerated()).isTrue();
            assertThatThrownBy(() -> CheckTemplateCommand.parse(List.of("--write-generated")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessage("모르는 옵션: --write-generated");
        }
    }

    @Nested
    @DisplayName("differingGenerated 테스트")
    class DifferingGeneratedTest {

        @Test
        @DisplayName("내용이 다르거나 한쪽에만 있는 생성 파일을 경로 차례로 내고, 같은 것과 폴더 밖은 내지 않는다")
        void differingGenerated_mixed_listsDifferences(@TempDir Path dir) throws IOException {
            // Given
            Path made = dir.resolve("site");
            Path template = dir.resolve("template");
            for (Path base : List.of(made, template)) {
                Files.createDirectories(base.resolve("frontend/src/generated"));
                Files.writeString(base.resolve("frontend/src/generated/same.ts"), "same");
                Files.writeString(base.resolve("frontend/other.ts"), base.toString());
            }
            Files.writeString(made.resolve("frontend/src/generated/site-api.ts"), "new");
            Files.writeString(template.resolve("frontend/src/generated/site-api.ts"), "old");
            Files.writeString(made.resolve("frontend/src/generated/added.ts"), "added");

            // When
            List<String> differ = TemplateChecks.differingGenerated(made, template, "frontend/src/generated");

            // Then
            assertThat(differ).containsExactly("frontend/src/generated/added.ts", "frontend/src/generated/site-api.ts");
        }
    }

    @Nested
    @DisplayName("BadValues.all 테스트")
    class BadValuesTest {

        @Test
        @DisplayName("test new-site ③-2의 나쁜 값은 모두 생성기의 값 검증(SiteQuestions.resolve, 도메인에서 패키지 만들기 포함)에 기대한 오류 문구와 종료 코드 4로 걸린다")
        void all_eachBadValue_isRejectedWithMessage() {
            // Given
            List<String> problems = new ArrayList<>();

            // When
            for (BadValues.BadValue value : BadValues.all()) {
                int eq = value.pair()
                        .indexOf('=');
                Map<String, String> given = new LinkedHashMap<>(SiteRequest.SAMPLE_CHOICES);
                given.put(SiteQuestions.SITE_CODE, "okcode");
                given.put(SiteQuestions.SITE_DOMAIN, "sample.example.org");
                given.put(SiteQuestions.LEGAL_ORGANIZATION_TYPE, "commercial");
                given.put(SiteQuestions.LEGAL_PROCESSOR_NAME, "주식회사 견본");
                given.put(value.pair()
                        .substring(0, eq),
                        value.pair()
                                .substring(eq + 1));
                try {
                    SiteQuestions.resolve(given, null);
                    problems.add(BadValues.display(value.pair()) + ": 거부하지 않음");
                } catch (NewSiteException e) {
                    String message = String.valueOf(e.getMessage());
                    if (e.exitCode() != NewSiteException.INVALID || !message.contains(value.message())) {
                        problems.add(BadValues.display(value.pair()) + ": " + e.exitCode() + " " + message);
                    }
                }
            }

            // Then
            assertThat(BadValues.all()).hasSize(105);
            assertThat(problems).isEmpty();
        }
    }

    @Nested
    @DisplayName("KaslVersions.check 테스트")
    class KaslVersionsTest {

        private static final String[] FILES = {"gradle.properties", "frontend/package.json",
                "frontend/package-lock.json", "frontend/packages/kasl/package.json",
                "frontend/packages/kasl-config/package.json", "examples/demo-site/frontend/package.json"};

        @Test
        @DisplayName("저장소의 KASL 버전 번호는 모든 곳에서 같다")
        void check_repository_isConsistent() {
            // When
            KaslVersions.Result result = KaslVersions.check(repoRoot());

            // Then
            assertThat(result.problems()).isEmpty();
            assertThat(result.found()).hasSizeGreaterThanOrEqualTo(10);
        }

        @Test
        @DisplayName("한 곳만 버전을 올리면 그 자리를 문제로 알린다")
        void check_oneMismatch_isReported(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepoCopy(dir, FILES);
            Path config = root.resolve("frontend/packages/kasl-config/package.json");
            String version = KaslVersions.gradleVersion(root.resolve("gradle.properties"));
            Files.writeString(config, Files.readString(config)
                    .replace("\"version\": \"" + version + "\"", "\"version\": \"9.9.9\""));

            // When
            KaslVersions.Result result = KaslVersions.check(root);

            // Then
            assertThat(result.problems()).containsExactly(
                    "frontend/packages/kasl-config/package.json의 version: 9.9.9 (gradle.properties의 version은 " + version
                            + ")");
        }

        @Test
        @DisplayName("버전 번호가 SemVer 모양이 아니면(예: 0.1) 알린다")
        void check_badFormat_isReported(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepoCopy(dir, FILES);
            Files.writeString(root.resolve("gradle.properties"), "version=0.1\n");

            // When
            KaslVersions.Result result = KaslVersions.check(root);

            // Then
            assertThat(result.problems()).anyMatch(problem -> problem.contains("버전 번호 모양"));
        }
    }

    @Nested
    @DisplayName("TemplateChecks.WRITABLE_PROBE_SCRIPT 테스트")
    @EnabledOnOs({OS.LINUX, OS.MAC})
    class WritableProbeTest {

        private List<String> probe(Path mountInfo) throws IOException, InterruptedException {
            Process process = new ProcessBuilder("bash", "-s", "--", mountInfo.toString()).redirectErrorStream(true)
                    .start();
            process.getOutputStream()
                    .write(TemplateChecks.WRITABLE_PROBE_SCRIPT.getBytes(StandardCharsets.UTF_8));
            process.getOutputStream()
                    .close();
            String out = new String(process.getInputStream()
                    .readAllBytes(), StandardCharsets.UTF_8);
            assertThat(process.waitFor()).as(out)
                    .isZero();
            return out.lines()
                    .toList();
        }

        private static String mountLine(int id, Path mountPoint, String fsType) {
            return id + " 1 0:" + id + " / " + mountPoint + " rw,nosuid,nodev,noexec,relatime - " + fsType + " "
                    + fsType + " rw\n";
        }

        @Test
        @DisplayName("파일을 담는 마운트는 폴더마다 실제로 써 보고, 커널 인터페이스(proc·sysfs·cgroup·mqueue)만 종류로 뺀다")
        void probe_mounts_reportsWritableAndSkipsKernelInterfaces(@TempDir Path dir)
                throws IOException, InterruptedException {
            // Given
            Path tmpfs = dir.resolve("tmpfs");
            Files.createDirectories(tmpfs.resolve("sub"));
            Path readOnly = Files.createDirectories(dir.resolve("tmpfs/locked"));
            // mqueue는 tmpfs 안의 마운트 지점이다(/dev 안의 /dev/mqueue처럼): 바깥 마운트를 훑을 때도 나온다
            Path mqueue = Files.createDirectories(tmpfs.resolve("mqueue"));
            Path proc = Files.createDirectories(dir.resolve("proc"));
            Path missing = dir.resolve("missing");
            Path mountInfo = dir.resolve("mountinfo");
            Files.writeString(mountInfo, mountLine(1, tmpfs, "tmpfs") + mountLine(2, mqueue, "mqueue") + mountLine(3,
                    proc, "proc") + mountLine(4, missing, "tmpfs"));
            Files.setPosixFilePermissions(readOnly, PosixFilePermissions.fromString("r-xr-xr-x"));

            try {
                // When
                List<String> lines = probe(mountInfo);

                // Then
                assertThat(lines).contains("MOUNT " + tmpfs, "WRITABLE " + tmpfs, "WRITABLE " + tmpfs.resolve("sub"));
                assertThat(lines).doesNotContain("WRITABLE " + readOnly, "MOUNT " + missing);
                assertThat(lines).noneMatch(line -> line.contains(mqueue.toString()) || line.contains(proc.toString()));
                assertThat(tmpfs.resolve(".kasl-probe")).doesNotExist();
            } finally {
                Files.setPosixFilePermissions(readOnly, PosixFilePermissions.fromString("rwxr-xr-x"));
            }
        }
    }

    @Nested
    @DisplayName("TemplateChecks.unitFlags 테스트")
    class UnitFlagsTest {

        @Test
        @DisplayName("템플릿 원본의 운영 유닛에서 podman run 제한을 뽑는다")
        void unitFlags_templateUnit_extractsFlags() {
            // When
            List<String> flags = TemplateChecks
                    .unitFlags(repoRoot()
                            .resolve("infra/server/deploy/quadlet/app.container.in"));

            // Then
            assertThat(flags).contains("--read-only", "--read-only-tmpfs=false", "--cap-drop", "--security-opt",
                    "no-new-privileges", "--user");
            assertThat(flags).anyMatch(flag -> flag.startsWith("@PROBE_SECRET@,") && flag.contains(
                    "target=/run/kasl/secrets/tplcheck.probe"));
            assertThat(flags).anyMatch(flag -> flag.startsWith("@RUN_DIR@:/run/"));
        }

        @Test
        @DisplayName("꼭 있어야 하는 줄이 빠지면 MISSING 한 줄이다")
        void unitFlags_missingLines_reportsMissing(@TempDir Path dir) throws IOException {
            // Given
            Path unit = dir.resolve("app.container.in");
            Files.writeString(unit, "ReadOnly=true\n# ReadOnlyTmpfs=false\n");

            // When
            List<String> flags = TemplateChecks.unitFlags(unit);

            // Then
            assertThat(flags).hasSize(1);
            assertThat(flags.getFirst()).startsWith("MISSING ReadOnlyTmpfs ReadOnlyTmpfs=false Tmpfs");
        }
    }

    @Nested
    @DisplayName("TemplateChecks.frontendSame 테스트")
    class FrontendSameTest {

        @Test
        @DisplayName("저장소의 데모와 템플릿 원본은 함께 쓰는 프론트 파일이 같다")
        void frontendSame_repository_isSame() {
            // When
            TemplateChecks.Report report = TemplateChecks.frontendSame(
                    repoRoot().resolve("examples/demo-site/frontend"),
                    repoRoot().resolve("tools/kasl-new-site/src/main/site-template/frontend"));

            // Then
            assertThat(report.ok()).isTrue();
            assertThat(report.lines()).containsExactly("데모 사이트와 같아야 하는 프론트 파일 5개: 같음");
        }

        @Test
        @DisplayName("한쪽 파일이 다르면 문제와 어긋남을 찍는다")
        void frontendSame_changedFile_reportsProblem(@TempDir Path dir) throws IOException {
            // Given
            Path demo = dir.resolve("demo");
            Path template = dir.resolve("template");
            copySameFiles(repoRoot().resolve("examples/demo-site/frontend"), demo);
            copySameFiles(repoRoot().resolve("tools/kasl-new-site/src/main/site-template/frontend"), template);
            Files.writeString(template.resolve("vitest.config.ts"), "// 바뀜\n", StandardCharsets.UTF_8);

            // When
            TemplateChecks.Report report = TemplateChecks.frontendSame(demo, template);

            // Then
            assertThat(report.ok()).isFalse();
            assertThat(report.lines()).containsExactly("문제: vitest.config.ts: 내용이 다릅니다",
                    "데모 사이트와 같아야 하는 프론트 파일 5개: 어긋남");
        }

        /**
         * 비교하는 파일만 복사한다. 폴더 전체를 걸으면 같은 빌드에서 동시에 도는 프론트 빌드·테스트가 쓰고 지우는 생성물({@code build}, {@code dist},
         * {@code test-results})을 만나 불안정해진다.
         */
        private static void copySameFiles(Path source, Path target) throws IOException {
            for (String name : TemplateChecks.SAME_FRONTEND_FILES) {
                Path to = target.resolve(name);
                Files.createDirectories(to.getParent());
                Files.copy(source.resolve(name), to);
            }
        }
    }

    @Nested
    @DisplayName("TemplateChecks.retentionFloors 테스트")
    class RetentionFloorsTest {

        private static final String DEFAULTS = "backend/kasl-core/src/main/java/dev/isaacwell/kasl/compliance/ComplianceDefaults.java";

        private static final String CHOICES = "backend/kasl-core/src/main/java/dev/isaacwell/kasl/legal/RetentionChoices.java";

        @Test
        @DisplayName("저장소의 생성기와 앱은 불법촬영물등 신고·정기 권한 점검 하한과 서류 상한이 같다")
        void retentionFloors_repository_isSame() {
            // When
            TemplateChecks.Report report = TemplateChecks.retentionFloors(repoRoot());

            // Then
            assertThat(report.ok()).isTrue();
            assertThat(report.lines()).containsExactly("불법촬영물등 신고 3년, 정기 권한 점검 3년, 기관 요청 서류 상한 120개월이 같습니다");
        }

        @Test
        @DisplayName("앱의 정기 권한 점검 하한이 바뀌면 어긋남을 찍는다")
        void retentionFloors_appChanged_reportsProblem(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepoCopy(dir, DEFAULTS, CHOICES);
            Path defaults = root.resolve(DEFAULTS);
            Files.writeString(defaults, Files.readString(defaults)
                    .replace("ACCESS_RIGHTS_RECORD_RETENTION = Period.ofYears(3);",
                            "ACCESS_RIGHTS_RECORD_RETENTION = Period.ofYears(5);"),
                    StandardCharsets.UTF_8);

            // When
            TemplateChecks.Report report = TemplateChecks.retentionFloors(root);

            // Then
            assertThat(report.ok()).isFalse();
            assertThat(report.lines()).containsExactly("정기 권한 점검 하한: 생성기 3년, 앱 5년");
        }
    }

    @Nested
    @DisplayName("TemplateChecks.daemonSettingsSame 테스트")
    class DaemonSettingsSameTest {

        private static final String TEMPLATE = "tools/kasl-new-site/src/main/site-template";

        @Test
        @DisplayName("저장소와 템플릿 원본은 org.gradle.jvmargs 줄과 gradle-daemon-jvm.properties가 같다")
        void daemonSettingsSame_repository_isSame() {
            // When
            TemplateChecks.Report report = TemplateChecks.daemonSettingsSame(repoRoot(),
                    repoRoot().resolve(TEMPLATE));

            // Then
            assertThat(report.ok()).isTrue();
            assertThat(report.lines()).containsExactly(
                    "Gradle 데몬 설정(org.gradle.jvmargs, gradle/gradle-daemon-jvm.properties): 같음");
        }

        @Test
        @DisplayName("jvmargs 줄이 한 글자라도 다르거나 데몬 JVM 파일이 다르면 어긋남을 찍는다")
        void daemonSettingsSame_changed_reportsProblems(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepoCopy(dir, "gradle.properties", TemplateChecks.DAEMON_JVM_FILE,
                    TEMPLATE + "/gradle.properties.tmpl", TEMPLATE + "/" + TemplateChecks.DAEMON_JVM_FILE);
            Path template = root.resolve(TEMPLATE);
            Path properties = template.resolve("gradle.properties.tmpl");
            Files.writeString(properties, Files.readString(properties)
                    .replace("-Dfile.encoding=UTF-8", "-Dfile.encoding=UTF-8 "), StandardCharsets.UTF_8);
            Files.writeString(template.resolve(TemplateChecks.DAEMON_JVM_FILE), "toolchainVersion=21\n",
                    StandardCharsets.UTF_8);

            // When
            TemplateChecks.Report report = TemplateChecks.daemonSettingsSame(root, template);

            // Then
            assertThat(report.ok()).isFalse();
            assertThat(report.lines()).containsExactly(
                    "문제: org.gradle.jvmargs: 줄이 다릅니다 (gradle.properties와 gradle.properties.tmpl)",
                    "문제: gradle/gradle-daemon-jvm.properties: 내용이 다릅니다",
                    "Gradle 데몬 설정(org.gradle.jvmargs, gradle/gradle-daemon-jvm.properties): 어긋남");
        }

        @Test
        @DisplayName("이 버전의 업그레이드 안내가 알리는 jvmargs 줄이 템플릿과 다르면 어긋남을 찍는다")
        void daemonSettingsSame_upgradeNotesDiffer_reportsProblem(@TempDir Path dir) throws IOException {
            // Given
            String notes = TemplateChecks.UPGRADE_NOTES_DIR + "/" + version() + ".txt";
            Path root = createRepoCopy(dir, "gradle.properties", TemplateChecks.DAEMON_JVM_FILE,
                    TEMPLATE + "/gradle.properties.tmpl", TEMPLATE + "/" + TemplateChecks.DAEMON_JVM_FILE, notes);
            // 지금 버전의 안내에는 jvmargs 줄이 없다(첫 공개 버전): 템플릿의 줄을 한 글자 바꿔 적은 안내를 둔다
            String templateLine = Files.readAllLines(root.resolve(TEMPLATE + "/gradle.properties.tmpl"),
                    StandardCharsets.UTF_8)
                    .stream()
                    .filter(line -> line.startsWith("org.gradle.jvmargs="))
                    .findFirst()
                    .orElseThrow();
            assertThat(templateLine).contains("-Xmx3g ");
            Files.writeString(root.resolve(notes), "Gradle 데몬 인자를 맞춘다.\n\n== required 데몬 인자\n"
                    + templateLine.replace("-Xmx3g ", "-Xmx2g ") + "\n? contains gradle.properties -Xmx2g\n",
                    StandardCharsets.UTF_8);

            // When
            TemplateChecks.Report report = TemplateChecks.daemonSettingsSame(root, root.resolve(TEMPLATE));

            // Then
            assertThat(report.ok()).isFalse();
            assertThat(report.lines()).containsExactly(
                    "문제: org.gradle.jvmargs: 업그레이드 안내(" + notes + ")의 줄이 템플릿과 다릅니다",
                    "Gradle 데몬 설정(org.gradle.jvmargs, gradle/gradle-daemon-jvm.properties): 어긋남");
        }

        /** 저장소 gradle.properties의 version. */
        private static String version() throws IOException {
            return Files.readAllLines(repoRoot().resolve("gradle.properties"), StandardCharsets.UTF_8)
                    .stream()
                    .filter(line -> line.startsWith("version="))
                    .findFirst()
                    .orElseThrow()
                    .substring("version=".length())
                    .strip();
        }
    }

    @Nested
    @DisplayName("TemplateChecks.renovateAutomerge 테스트")
    class RenovateAutomergeTest {

        @Test
        @DisplayName("규칙 안에서 automerge를 켜면 그 자리를 알린다")
        void renovateAutomerge_ruleEnables_isReported(@TempDir Path dir) throws IOException {
            // Given
            Path file = dir.resolve("renovate.json");
            Files.writeString(file, "{\"automerge\": false, \"packageRules\": [{\"automerge\": true}]}");

            // When
            TemplateChecks.Report report = TemplateChecks.renovateAutomerge(file);

            // Then
            assertThat(report.ok()).isFalse();
            assertThat(report.lines()).containsExactly("자동 병합: renovate.packageRules[0].automerge=True");
        }

        @Test
        @DisplayName("템플릿 원본의 renovate.json은 자동 병합을 켜지 않는다")
        void renovateAutomerge_template_isOk() {
            // When
            TemplateChecks.Report report = TemplateChecks
                    .renovateAutomerge(repoRoot().resolve("tools/kasl-new-site/src/main/site-template/renovate.json"));

            // Then
            assertThat(report.ok()).isTrue();
        }
    }

    @Nested
    @DisplayName("Skeleton.compare 테스트")
    class SkeletonCompareTest {

        @Test
        @DisplayName("릴리스한 버전이 없으면 지금 지문을 보이고 건너뛴다")
        void compare_noRelease_skips(@TempDir Path dir) {
            // When
            Skeleton.Result result = Skeleton.compare(List.of(), "abc", "0.1.0", dir);

            // Then
            assertThat(result.ok()).isTrue();
            assertThat(result.skipped()).isTrue();
            assertThat(result.lines()).contains("템플릿 지문: abc");
        }

        @Test
        @DisplayName("템플릿이 바뀌었는데 이 버전의 업그레이드 안내가 없으면 실패하고, 있으면 통과한다")
        void compare_changedSkeleton_needsNotes(@TempDir Path dir) throws IOException {
            // Given
            List<Skeleton.Released> released = List.of(new Skeleton.Released("0.1.0", "old"));

            // When
            Skeleton.Result without = Skeleton.compare(released, "new", "0.2.0", dir);
            Files.writeString(dir.resolve("0.2.0.txt"), "안내\n");
            Skeleton.Result with = Skeleton.compare(released, "new", "0.2.0", dir);

            // Then
            assertThat(without.ok()).isFalse();
            assertThat(with.ok()).isTrue();
        }

        @Test
        @DisplayName("릴리스한 버전과 버전 번호가 같은데 템플릿이 바뀌면 실패하고, 같으면 통과한다")
        void compare_sameVersion_failsOnChange(@TempDir Path dir) {
            // Given
            List<Skeleton.Released> released = List.of(new Skeleton.Released("0.1.0", "old"));

            // When / Then
            assertThat(Skeleton.compare(released, "new", "0.1.0", dir)
                    .ok()).isFalse();
            assertThat(Skeleton.compare(released, "old", "0.2.0", dir)
                    .ok()).isTrue();
        }

        @Test
        @DisplayName("릴리스 목록은 주석과 빈 줄을 버리고 버전과 지문을 읽는다")
        void released_file_isParsed(@TempDir Path dir) throws IOException {
            // Given
            Path file = dir.resolve("skeleton-released.txt");
            Files.writeString(file, "# 머리\n\n0.1.0 abc\n");

            // When
            List<Skeleton.Released> released = Skeleton.released(file);

            // Then
            assertThat(released).containsExactly(new Skeleton.Released("0.1.0", "abc"));
        }
    }

    @Nested
    @DisplayName("Skeleton.record 테스트")
    class SkeletonRecordTest {

        @Test
        @DisplayName("같은 버전의 줄을 바꾸고 줄 끝은 OS와 관계없이 LF로 쓴다(Windows에서 CRLF로 쓰지 않는다)")
        void record_existingVersion_replacesLineWithLf(@TempDir Path dir) throws IOException {
            // Given
            Path file = dir.resolve("skeleton-released.txt");
            Files.writeString(file, "# 머리\r\n0.1.0 old\r\n0.0.9 abc\n");

            // When
            Skeleton.record(file, "0.1.0", "new");

            // Then
            assertThat(Files.readString(file)).isEqualTo("# 머리\n0.0.9 abc\n0.1.0 new\n");
        }
    }

    @Nested
    @DisplayName("leakScan 테스트")
    class LeakScanTest {

        @Test
        @DisplayName("로그 누출 검사의 결과 줄을 옮기고, 검사하지 않은 것은 SKIPPED 줄로 낸다")
        void leakScan_resultLines_areCopied() {
            // Given
            List<String> log = List.of("> Task :backend:test", "  [kasl] 로그 누출 검사(test): 줄 120개, 누출 없음",
                    "로그 누출 검사(e2e): 표시 값이 없어 검사하지 않았습니다");

            // When
            List<String> lines = CheckTemplateCommand.leakScan(log, "빈 사이트");

            // Then
            assertThat(lines).containsExactly("빈 사이트: 로그 누출 검사(test): 줄 120개, 누출 없음",
                    "SKIPPED: 빈 사이트의 로그 누출 검사(e2e): 표시 값이 없어 검사하지 않았습니다");
        }
    }

    @Nested
    @DisplayName("Logs.grepContext 테스트")
    class GrepContextTest {

        @Test
        @DisplayName("grep -n -A처럼 번호와 뒤 줄, 떨어진 묶음 사이의 --를 찍는다")
        void grepContext_matches_printLikeGrep(@TempDir Path dir) throws IOException {
            // Given
            Path log = dir.resolve("a.log");
            Files.writeString(log, "a\nFAILED x\nb\nc\nd\nFAILED y\ne\n");

            // When
            List<String> lines = Logs.grepContext(log, "FAILED", 1, 80);

            // Then
            assertThat(lines).containsExactly("2:FAILED x", "3-b", "--", "6:FAILED y", "7-e");
        }
    }

    @Nested
    @DisplayName("TemplateChecks.crlfOnly 테스트")
    class CrlfOnlyTest {

        @Test
        @DisplayName("모든 줄바꿈이 CRLF일 때만 참이고, 파일이 없으면 거짓이다")
        void crlfOnly_lineEndings_areChecked(@TempDir Path dir) throws IOException {
            // Given
            Path crlf = dir.resolve("a.cmd");
            Path mixed = dir.resolve("b.cmd");
            Files.writeString(crlf, "@echo off\r\nexit /b 0");
            Files.writeString(mixed, "@echo off\r\nexit /b 0\n");

            // When / Then
            assertThat(TemplateChecks.crlfOnly(crlf)).isTrue();
            assertThat(TemplateChecks.crlfOnly(mixed)).isFalse();
            assertThat(TemplateChecks.crlfOnly(dir.resolve("none.cmd"))).isFalse();
        }
    }

    @Nested
    @DisplayName("TemplateChecks.differingFiles 테스트")
    class DifferingFilesTest {

        @Test
        @DisplayName("한쪽에만 있거나 내용이 다른 파일을 이름 순으로 돌려주고 .git은 보지 않는다")
        void differingFiles_changedAndMissing_listed(@TempDir Path dir) throws IOException {
            // Given
            Path a = dir.resolve("a");
            Path b = dir.resolve("b");
            for (Path site : List.of(a, b)) {
                Files.createDirectories(site.resolve("sub"));
                Files.writeString(site.resolve("same.txt"), "같다");
                Files.writeString(site.resolve("sub/changed.txt"), site.getFileName()
                        .toString());
            }
            Files.writeString(a.resolve("only-a.txt"), "a");
            Files.createDirectories(a.resolve(".git"));
            Files.writeString(a.resolve(".git/HEAD"), "ref");

            // When
            List<String> differ = TemplateChecks.differingFiles(a, b);

            // Then
            assertThat(differ).containsExactly("only-a.txt", "sub/changed.txt");
        }
    }

    @Nested
    @DisplayName("TemplateChecks.listedCommands 테스트")
    class ListedCommandsTest {

        @Test
        @DisplayName("--list 출력의 줄마다 빈칸 2개 이상 앞의 경로(여러 낱말)를 명령 경로로 읽고 빈 줄은 건너뛴다")
        void listedCommands_listOutput_pathsBeforeTwoSpaces() {
            // When
            List<String> names = TemplateChecks.listedCommands(List.of("  start --no-app           개발용 컨테이너를 다룹니다", "",
                    "  release build  운영용 릴리스를 만듭니다", "  ops install server-tools  서버 도구 (사이트 프로젝트에서)"));

            // Then
            assertThat(names).containsExactly("start --no-app", "release build", "ops install server-tools");
        }

        @Test
        @DisplayName("INFRA_COMMANDS는 권장 인프라의 명령 제공자(InfraCommands)의 명령 이름과 같다")
        void infraCommands_sameAsInfraProvider() {
            // When
            List<String> names = new InfraCommands().commands()
                    .stream()
                    .map(Command::name)
                    .sorted()
                    .toList();

            // Then
            assertThat(TemplateChecks.INFRA_COMMANDS).containsExactlyInAnyOrderElementsOf(names);
        }
    }

    @Nested
    @DisplayName("Logs.lines 테스트")
    class LogsLinesTest {

        @Test
        @DisplayName("Windows에서 만든 사이트의 kasl.cmd가 파이프로 낸 MS949 줄도 UTF-8 줄과 함께 읽어 기대 문구를 찾는다")
        void lines_ms949ChildOutput_decodedPerLine() {
            // Given
            Charset ms949 = Charset.forName("MS949");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            bytes.writeBytes("> Task :backend:installKaslDev UP-TO-DATE\n".getBytes(StandardCharsets.UTF_8));
            bytes.writeBytes("생성기가 채운 사이트입니다. 채울 자리가 없습니다\r\n".getBytes(ms949));
            bytes.writeBytes("서버 별칭 \"nope\"가 없습니다. 등록된 별칭: dev\r\n".getBytes(ms949));

            // When
            List<String> lines = Logs.lines(bytes.toByteArray(), ms949);

            // Then
            assertThat(lines).containsExactly("> Task :backend:installKaslDev UP-TO-DATE",
                    "생성기가 채운 사이트입니다. 채울 자리가 없습니다", "서버 별칭 \"nope\"가 없습니다. 등록된 별칭: dev");
        }
        @Test
        @DisplayName("Windows의 vitest가 파이프에도 넣는 글자 색 코드를 떼어 요약 줄을 찾는다")
        void lines_ansiColor_stripped() {
            // Given
            byte[] bytes = "\u001B[2m      Tests \u001B[22m \u001B[1m\u001B[32m21 passed\u001B[39m\u001B[22m (21)\r\n"
                    .getBytes(StandardCharsets.UTF_8);

            // When
            List<String> lines = Logs.lines(bytes, null);

            // Then
            assertThat(lines).containsExactly("      Tests  21 passed (21)");
        }
    }

    @Nested
    @DisplayName("GeneratorArgs.split 테스트")
    class GeneratorArgsSplitTest {

        @Test
        @DisplayName("큰따옴표·ASCII 밖의 글자가 든 --set 값은 답변 파일 줄로 옮기고, ASCII 값·줄바꿈이 든 값·다른 인자는 차례 그대로 명령줄에 둔다")
        void split_unsafeSetValues_movedToAnswers() {
            // Given
            List<String> args = List.of("--set", "site_code=okcode", "--set", "site_name=데모 \"재단\": #1 O'Brien & 친구들",
                    "--set", "admin_path=/mgr-\"x\"", "--set", "site_name=줄\n바꿈", "--set",
                    "legal_processor_name=주식회사 데모상사", "--yes", "--no-git");

            // When
            GeneratorArgs.Split split = GeneratorArgs.split(args);

            // Then
            assertThat(split.onCommandLine()).containsExactly("--set", "site_code=okcode", "--set", "site_name=줄\n바꿈",
                    "--yes", "--no-git");
            assertThat(split.answerLines()).containsExactly("site_name=데모 \"재단\": #1 O'Brien & 친구들",
                    "admin_path=/mgr-\"x\"", "legal_processor_name=주식회사 데모상사");
        }

        @Test
        @DisplayName("ASCII 값만이면 답변 파일 줄이 없다")
        void split_asciiOnly_noAnswers() {
            // When
            GeneratorArgs.Split split = GeneratorArgs.split(List.of("--set", "site_code=okcode", "--set",
                    "legal_organization_type=commercial", "--yes"));

            // Then
            assertThat(split.answerLines()).isEmpty();
            assertThat(split.onCommandLine()).hasSize(5);
        }
    }
}
