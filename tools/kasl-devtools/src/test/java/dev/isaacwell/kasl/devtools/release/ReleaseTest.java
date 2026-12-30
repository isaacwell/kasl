package dev.isaacwell.kasl.devtools.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.SiteCode;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeGate;
import dev.isaacwell.kasl.devtools.core.upgrade.UpgradeNotes;

/** release·image: 기록 파일의 줄, 거부 규칙, 알림, 빌드 문맥. podman 대신 가짜를 쓴다. */
class ReleaseTest {

    private static final String APP_ID = "a".repeat(64);

    /** 테스트용 백엔드 SBOM(CycloneDX). */
    static final String BACKEND_SBOM = "{\"bomFormat\":\"CycloneDX\",\"components\":[{\"group\":\"org.apache.logging.log4j\","
            + "\"name\":\"log4j-core\",\"version\":\"2.17.1\",\"purl\":\"pkg:maven/org.apache.logging.log4j/log4j-core@2.17.1\","
            + "\"licenses\":[{\"license\":{\"id\":\"Apache-2.0\"}}]}]}";

    /** 테스트용 프론트 SBOM. */
    static final String FRONTEND_SBOM = "{\"bomFormat\":\"CycloneDX\",\"components\":[{\"name\":\"react\",\"version\":\"19.3.1\","
            + "\"purl\":\"pkg:npm/react@19.3.1\",\"licenses\":[{\"expression\":\"MIT\"}]}]}";

    /** 테스트용 이미지 SBOM(trivy의 OS 패키지). */
    static final String IMAGE_SBOM = "{\"bomFormat\":\"CycloneDX\",\"components\":[{\"name\":\"openssl\",\"version\":\"3.0.13-0ubuntu3\","
            + "\"purl\":\"pkg:deb/ubuntu/openssl@3.0.13-0ubuntu3\"}]}";

    /** trivy의 JSON 결과: 알아본 npm 패키지 하나와 주어진 취약점들. */
    static String scanResult(String vulnerabilities) {
        return "{\"Results\":[{\"Target\":\"Node.js\",\"Class\":\"lang-pkgs\",\"Packages\":[{\"Name\":\"react\"}],"
                + "\"Vulnerabilities\":[" + vulnerabilities + "]}]}";
    }

    /** trivy의 JSON 결과의 취약점 하나. */
    static String vulnerability(String id, String name, String installed, String fixed) {
        return "{\"VulnerabilityID\":\"" + id + "\",\"Severity\":\"HIGH\",\"PkgName\":\"" + name
                + "\",\"InstalledVersion\":\"" + installed + "\",\"FixedVersion\":\"" + fixed + "\"}";
    }

    /** 출력을 모으는 Context. 출력은 println이라 OS의 줄바꿈(Windows는 CRLF)으로 끝나므로 비교하기 전에 {@code \n}으로 맞춘다. */
    private record Run(Context context, ByteArrayOutputStream out, ByteArrayOutputStream err) {

        String stdout() {
            return out.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n");
        }

        String stderr() {
            return err.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n");
        }
    }

    private static Run createRun(Path root, Map<String, String> env) {
        // 보관소(release load)는 늘 테스트 폴더 안에 둔다(홈 폴더에 쓰지 않는다)
        Map<String, String> withStore = new HashMap<>(env);
        withStore.putIfAbsent(ReleaseStore.ENV, root.resolve("store")
                .toString());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        Context context = new Context(new Workspace(root, Workspace.Kind.SITE), root, withStore,
                new PrintStream(out, true, StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8),
                new Cleanups());
        return new Run(context, out, err);
    }

    /** 업그레이드 안내를 모두 마친 사이트의 gradle.properties(릴리스 빌드가 남은 필수 항목을 본다). */
    static final String PROPERTIES = "kaslVersion=0.1.0\nkaslUpgradedVersion=0.1.0\nkaslCi=github\n";

    /** 사이트의 application.yaml(사이트 코드 kasl.site.code). */
    static void writeSiteCode(Path root, String code) throws IOException {
        Path yaml = root.resolve(SiteCode.APPLICATION_YAML);
        Files.createDirectories(yaml.getParent());
        Files.writeString(yaml, "kasl:\n  site:\n    # 사이트 코드\n    code: \"" + code + "\"\n");
    }

    /** 사이트 템플릿: gradle.properties, application.yaml, 실행 jar(프론트 산출물 포함 여부를 고른다)와 -plain.jar. 배포 템플릿(deploy/)은 없다. */
    private static Path createSite(Path root, boolean frontend) throws IOException {
        Files.writeString(root.resolve("gradle.properties"), PROPERTIES);
        writeSiteCode(root, "demo");
        Path libs = Files.createDirectories(root.resolve("backend/build/libs"));
        try (OutputStream file = Files.newOutputStream(libs.resolve("demo-0.0.1.jar"));
                ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry("BOOT-INF/classes/application.yaml"));
            zip.putNextEntry(new ZipEntry(Sboms.JAR_BACKEND));
            zip.write(BACKEND_SBOM.getBytes(StandardCharsets.UTF_8));
            if (frontend) {
                zip.putNextEntry(new ZipEntry("BOOT-INF/classes/kasl-frontend/kasl-manifest.json"));
                zip.putNextEntry(new ZipEntry("BOOT-INF/classes/kasl-frontend/client/index.html"));
                zip.putNextEntry(new ZipEntry(Sboms.JAR_FRONTEND));
                zip.write(FRONTEND_SBOM.getBytes(StandardCharsets.UTF_8));
            }
        }
        Files.writeString(libs.resolve("demo-0.0.1-plain.jar"), "plain");
        return root;
    }

    private static FakeContainers createContainers() {
        FakeContainers containers = new FakeContainers();
        containers.ids.put("localhost/demo:1.4.0", APP_ID);
        return containers;
    }

    private static Map<String, String> createTestBuildEnv() {
        Map<String, String> env = new HashMap<>();
        env.put("KASL_RELEASE_SKIP_BUILD", "1");
        env.put("KASL_RELEASE_ALLOW_DIRTY", "1");
        env.put("KASL_RELEASE_SKIP_IMAGE_SBOM", "1");
        return env;
    }

    private static List<String> recordKeys(Path record) throws IOException {
        List<String> keys = new ArrayList<>();
        for (String line : Files.readAllLines(record)) {
            keys.add(line.startsWith("#") ? "#" : line.substring(0, line.indexOf('=')));
        }
        return keys;
    }

    /** 앱 이미지 파일, 실행 jar, 기록을 손으로 만든다. */
    private static Path createRelease(Path dir, Map<String, String> overrides) throws IOException {
        Path archive = dir.resolve("demo-1.4.0.tar");
        Path jar = dir.resolve("demo-1.4.0.jar");
        Files.writeString(archive, "app");
        Files.writeString(jar, "jar");
        Map<String, String> values = new LinkedHashMap<>();
        values.put("SITE", "demo");
        values.put("TAG", "v1.4.0");
        values.put("COMMIT", "c0ffee");
        values.put("IMAGE", "localhost/demo:1.4.0");
        values.put("IMAGE_ID", APP_ID);
        values.put("PLATFORM", "linux/amd64");
        values.put("DIRTY", "0");
        values.put("SKIP_BUILD", "0");
        values.put("FRONTEND_CLEAN", "1");
        values.put("ARCHIVE_SHA256", FileOps.sha256(archive));
        values.put("JAR", "demo-1.4.0.jar");
        values.put("JAR_SHA256", FileOps.sha256(jar));
        values.put("SKIP_IMAGE_SBOM", "0");
        Map<String, String> sboms = new LinkedHashMap<>();
        sboms.put("BACKEND", BACKEND_SBOM);
        sboms.put("FRONTEND", FRONTEND_SBOM);
        sboms.put("IMAGE", IMAGE_SBOM);
        for (Map.Entry<String, String> sbom : sboms.entrySet()) {
            Path file = dir.resolve(Sboms.fileName("demo", "1.4.0", sbom.getKey()));
            Files.writeString(file, sbom.getValue());
            values.put("SBOM_" + sbom.getKey(), file.getFileName()
                    .toString());
            values.put("SBOM_" + sbom.getKey() + "_SHA256", FileOps.sha256(file));
        }
        values.putAll(overrides);
        List<String> lines = new ArrayList<>();
        lines.add("# 기록");
        values.forEach((key, value) -> {
            if (value != null) {
                lines.add(key + "=" + value);
            }
        });
        Files.write(dir.resolve("demo-1.4.0.tar.release"), lines);
        return archive;
    }

    /** 부른 것을 찍는 확장. 기록에 EXTRA_TEST=1이 있으면 검사용 릴리스로 본다. */
    private static final class RecordingExtension implements ReleaseExtension {

        @Override
        public String name() {
            return "테스트 확장";
        }

        @Override
        public List<String> build(ReleaseBuild build) {
            return List.of("EXTRA=" + build.site() + " " + build.version() + " " + build.outDirName());
        }

        @Override
        public void verify(ReleaseRecord record, PrintStream out) {
            out.println("확장 확인: " + record.recordDisplay());
        }

        @Override
        public List<Path> scanArchives(ReleaseRecord record) {
            return List.of();
        }

        @Override
        public @Nullable String testBuildReason(ReleaseRecord record) {
            return record.value("EXTRA_TEST")
                    .equals("1") ? "확장의 까닭" : null;
        }

        @Override
        public void checkBeforeLoad(ReleaseRecord record) {
        }

        @Override
        public void load(ReleaseRecord record, Containers containers, PrintStream out) {
            out.println("확장 이미지를 불러왔습니다");
        }

        @Override
        public List<String> nextSteps(ReleaseRecord record) {
            return List.of("다음: 확장의 다음 할 일");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("인자가 둘이 아니거나 모르는 동작이면 사용법과 종료 코드 2")
        void run_badArgs_usage(@TempDir Path root) {
            // Given
            ReleaseCommand command = new ReleaseCommand(createContainers(), List.of());
            Run run = createRun(root, Map.of());

            // When, Then
            assertThatThrownBy(() -> command.run(run.context(), List.of("build")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2))
                    .hasMessage(ReleaseCommand.USAGE);
            assertThatThrownBy(() -> command.run(run.context(), List.of("build", "v1.4.0", "v1.4.1")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2));
            assertThatThrownBy(() -> command.run(run.context(), List.of("build", "--checks-passed",
                    "--checks-passed", "v1.4.0")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2));
            assertThatThrownBy(() -> command.run(run.context(), List.of("push", "x")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2));
        }
    }

    @Nested
    @DisplayName("build 테스트")
    class BuildTest {

        @Test
        @DisplayName("태그 모양이 틀리면 맞는 예를 알리고 종료 코드 1로 멈춘다")
        void build_badTag_fails(@TempDir Path root) {
            // Given
            ReleaseCommand command = new ReleaseCommand(createContainers(), List.of());
            Run run = createRun(root, Map.of());

            // When, Then
            assertThatThrownBy(() -> command.run(run.context(), List.of("build", "1.4.0")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                    .hasMessage("오류: 태그의 모양이 틀렸습니다(예: v1.4.0): 1.4.0");
        }

        @Test
        @DisplayName("기록 파일에 정해진 키를 정해진 차례로 쓰고 실행 jar와 Containerfile의 출처도 적는다")
        void build_testBuild_writesRecord(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            FakeContainers containers = createContainers();
            Run run = createRun(root, createTestBuildEnv());

            // When
            int code = new ReleaseCommand(containers, List.of()).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            Path record = root.resolve("release/demo-1.4.0.tar.release");
            assertThat(code).isZero();
            assertThat(recordKeys(record)).containsExactly("#", "SITE", "TAG", "COMMIT", "IMAGE", "IMAGE_ID",
                    "PLATFORM", "BUILT_AT", "DIRTY", "SKIP_BUILD", "FRONTEND_CLEAN", "CI", "ARCHIVE_SHA256", "JAR",
                    "JAR_SHA256",
                    "CONTAINERFILE", "SKIP_IMAGE_SBOM", "SBOM_BACKEND", "SBOM_BACKEND_SHA256", "SBOM_FRONTEND",
                    "SBOM_FRONTEND_SHA256", "SBOM_IMAGE", "SBOM_IMAGE_SHA256");
            assertThat(Files.readAllLines(record)).contains("SITE=demo", "TAG=v1.4.0", "IMAGE=localhost/demo:1.4.0",
                    "IMAGE_ID=" + APP_ID, "PLATFORM=linux/amd64", "DIRTY=1", "SKIP_BUILD=1", "FRONTEND_CLEAN=0",
                    "CI=github",
                    "ARCHIVE_SHA256=" + FileOps.sha256(root.resolve("release/demo-1.4.0.tar")), "JAR=demo-1.4.0.jar",
                    "JAR_SHA256=" + FileOps.sha256(root.resolve("backend/build/libs/demo-0.0.1.jar")),
                    "CONTAINERFILE=kasl", "SKIP_IMAGE_SBOM=1", "SBOM_BACKEND=demo-1.4.0.sbom-backend.cdx.json",
                    "SBOM_FRONTEND=demo-1.4.0.sbom-frontend.cdx.json", "SBOM_IMAGE=", "SBOM_IMAGE_SHA256=");
            assertThat(root.resolve("release/demo-1.4.0.sbom-backend.cdx.json")).hasContent(BACKEND_SBOM);
            assertThat(root.resolve("release/demo-1.4.0.sbom-frontend.cdx.json")).hasContent(FRONTEND_SBOM);
            assertThat(root.resolve("release/demo-1.4.0.jar")).hasSameBinaryContentAs(
                    root.resolve("backend/build/libs/demo-0.0.1.jar"));
            assertThat(Files.readAllLines(record)).anyMatch(
                    line -> line.matches("BUILT_AT=\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\dZ"));
            assertThat(run.stdout()).contains("릴리스 이미지 파일을 만들었습니다 (",
                    "  이미지 파일   release/demo-1.4.0.tar\n", "  jar           release/demo-1.4.0.jar\n",
                    "  기록          release/demo-1.4.0.tar.release\n",
                    "    ./kasl release scan release/demo-1.4.0.tar\n", "컨테이너 없이 배포하면 jar도 복사합니다.",
                    "    ./kasl release load demo-1.4.0.tar\n");
        }

        @Test
        @DisplayName("이미지 SBOM은 고정한 trivy 컨테이너가 네트워크 없이 이미지 파일을 읽기 전용으로 받아 만들고 기록에 이름과 체크섬을 남긴다")
        void build_imageSbom_runsPinnedTrivyOffline(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            FakeContainers containers = createContainers();
            Map<String, String> env = createTestBuildEnv();
            env.remove("KASL_RELEASE_SKIP_IMAGE_SBOM");
            Run run = createRun(root, env);

            // When
            int code = new ReleaseCommand(containers, List.of()).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            Path sbom = root.resolve("release/demo-1.4.0.sbom-image.cdx.json");
            assertThat(code).isZero();
            assertThat(containers.runs).singleElement()
                    .isEqualTo(Trivy.sbomArgs(root.resolve("release/demo-1.4.0.tar")));
            assertThat(Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"))).contains(
                    "SKIP_IMAGE_SBOM=0", "SBOM_IMAGE=demo-1.4.0.sbom-image.cdx.json",
                    "SBOM_IMAGE_SHA256=" + FileOps.sha256(sbom));
        }

        @Test
        @DisplayName("trivy 컨테이너가 실패하면 그 종료 코드로 멈추고 기록을 쓰지 않는다")
        void build_trivyFails_stopsWithItsCode(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            FakeContainers containers = createContainers();
            containers.runExitCode = 3;
            Map<String, String> env = createTestBuildEnv();
            env.remove("KASL_RELEASE_SKIP_IMAGE_SBOM");
            Run run = createRun(root, env);

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(containers, List.of()).run(run.context(),
                    List.of("build", "v1.4.0"))).isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(3));
            assertThat(root.resolve("release/demo-1.4.0.tar.release")).doesNotExist();
        }

        @Test
        @DisplayName("확장이 없으면 앱 이미지 하나만 jar 하나만 든 문맥과 KASL Containerfile로 빌드한다")
        void build_noExtension_buildsAppImageOnly(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            FakeContainers containers = createContainers();
            Run run = createRun(root, createTestBuildEnv());

            // When
            new ReleaseCommand(containers, List.of()).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            assertThat(containers.builds).containsExactly(new FakeContainers.Build("linux/amd64", false,
                    "demo-0.0.1.jar", "localhost/demo:1.4.0", ReleaseResources.text(ReleaseResources.APP_CONTAINERFILE),
                    List.of("demo-0.0.1.jar")));
        }

        @Test
        @DisplayName("확장이 돌려준 줄을 기록 끝에 더하고 확장에 사이트 코드·버전·폴더를 건넨다")
        void build_extension_appendsLines(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            RecordingExtension extension = new RecordingExtension();
            Run run = createRun(root, createTestBuildEnv());

            // When
            new ReleaseCommand(createContainers(), List.of(extension)).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            List<String> lines = Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"));
            assertThat(lines.getLast()).isEqualTo("EXTRA=demo 1.4.0 release");
            assertThat(lines.get(lines.size() - 2)).isEqualTo("SBOM_IMAGE_SHA256=");
        }

        @Test
        @DisplayName("사이트 루트의 Containerfile이 있으면 그것을 쓰고 경고하며 기록에 CONTAINERFILE=site로 남긴다")
        void build_siteContainerfile_overrides(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Files.writeString(root.resolve("Containerfile"), "FROM scratch\n");
            FakeContainers containers = createContainers();
            Run run = createRun(root, createTestBuildEnv());

            // When
            new ReleaseCommand(containers, List.of()).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            assertThat(containers.builds.getFirst()
                    .containerfile()).isEqualTo("FROM scratch\n");
            assertThat(Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"))).contains(
                    "CONTAINERFILE=site");
            assertThat(run.stderr()).contains("경고: 사이트의 Containerfile을 사용합니다(KASL 기본값 대신)");
        }

        @Test
        @DisplayName("실행 jar에 프론트 산출물이 없으면 확인할 것을 알리고 멈춘다")
        void build_noFrontend_fails(@TempDir Path root) throws Exception {
            // Given
            createSite(root, false);
            Run run = createRun(root, createTestBuildEnv());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("build", "v1.4.0"))).hasMessage(
                            "오류: 실행 jar에 프론트 산출물이 없습니다: BOOT-INF/classes/kasl-frontend/kasl-manifest.json"
                                    + " (프론트 빌드를 건너뛰지 않았는지 확인하세요)");
        }

        @Test
        @DisplayName("kaslCi=none이면 빌드 전에 검사 통과를 묻고, 통과했다고 답하면 기록에 CI=none과 CHECKS_CONFIRMED=1을 남긴다")
        void build_noCi_asksAndRecordsConfirmation(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Files.writeString(root.resolve("gradle.properties"), PROPERTIES.replace("kaslCi=github", "kaslCi=none"));
            FakeContainers containers = createContainers();
            Run run = createRun(root, createTestBuildEnv());
            List<String> asked = new ArrayList<>();

            // When
            int code = new ReleaseCommand(containers, List.of(), UpgradeGate::bundled, context -> asked.add("물음"))
                    .run(run.context(), List.of("build", "v1.4.0"));

            // Then
            assertThat(code).isZero();
            assertThat(asked).containsExactly("물음");
            List<String> lines = Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"));
            assertThat(lines).contains("CI=none", "CHECKS_CONFIRMED=1");
            assertThat(recordKeys(root.resolve("release/demo-1.4.0.tar.release"))).containsSubsequence(
                    "FRONTEND_CLEAN", "CI", "CHECKS_CONFIRMED", "ARCHIVE_SHA256");
        }

        @Test
        @DisplayName("kaslCi=none에서 검사 통과를 답하지 않으면 이미지를 만들기 전에 멈춘다")
        void build_noCiDeclined_stopsBeforeBuild(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Files.writeString(root.resolve("gradle.properties"), PROPERTIES.replace("kaslCi=github", "kaslCi=none"));
            FakeContainers containers = createContainers();
            Run run = createRun(root, createTestBuildEnv());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(containers, List.of(), UpgradeGate::bundled, context -> {
                throw ReleaseRecord.die("그만둡니다");
            }).run(run.context(), List.of("build", "v1.4.0"))).hasMessage("오류: 그만둡니다");
            assertThat(containers.builds).isEmpty();
            assertThat(root.resolve("release")).doesNotExist();
        }

        @Test
        @DisplayName("kaslCi=none에서 --checks-passed를 주면 묻지 않고 CHECKS_CONFIRMED=1을 남긴다(옵션은 태그 앞뒤 어디에나)")
        void build_noCiChecksPassed_noQuestion(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Files.writeString(root.resolve("gradle.properties"), PROPERTIES.replace("kaslCi=github", "kaslCi=none"));
            Run run = createRun(root, createTestBuildEnv());

            // When
            int code = new ReleaseCommand(createContainers(), List.of(), UpgradeGate::bundled, context -> {
                throw new AssertionError("묻지 않아야 하는데 물었습니다");
            }).run(run.context(), List.of("build", "--checks-passed", "v1.4.0"));

            // Then
            assertThat(code).isZero();
            assertThat(Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"))).contains("CI=none",
                    "CHECKS_CONFIRMED=1");
            assertThat(run.stdout()).contains("--checks-passed: 이 커밋에서 검사가 통과했다고 답했습니다");
        }

        @Test
        @DisplayName("github·forgejo 사이트는 묻지 않고 기록에 CI=<값>만 남긴다(CHECKS_CONFIRMED 없음)")
        void build_withCi_noQuestionNoConfirmation(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Files.writeString(root.resolve("gradle.properties"), PROPERTIES.replace("kaslCi=github", "kaslCi=forgejo"));
            Run run = createRun(root, createTestBuildEnv());

            // When
            int code = new ReleaseCommand(createContainers(), List.of(), UpgradeGate::bundled, context -> {
                throw new AssertionError("묻지 않아야 하는데 물었습니다");
            }).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            assertThat(code).isZero();
            List<String> lines = Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"));
            assertThat(lines).contains("CI=forgejo");
            assertThat(recordKeys(root.resolve("release/demo-1.4.0.tar.release"))).doesNotContain("CHECKS_CONFIRMED");
        }

        @Test
        @DisplayName("kaslCi가 없으면 빌드하지 않고 세 값을 안내하는 사용법 오류(2)")
        void build_missingCi_usage(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Files.writeString(root.resolve("gradle.properties"), PROPERTIES.replace("kaslCi=github\n", ""));
            FakeContainers containers = createContainers();
            Run run = createRun(root, createTestBuildEnv());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(containers, List.of()).run(run.context(),
                    List.of("build", "v1.4.0"))).isInstanceOfSatisfying(DevToolException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(2);
                        assertThat(e.getMessage()).contains("kaslCi", "none(KASL이 CI 파일을 만들지 않음)");
                    });
            assertThat(containers.builds).isEmpty();
        }

        @Test
        @DisplayName("업그레이드 안내의 필수 항목이 남으면 그 항목을 찍고 빌드하지 않는다")
        void build_pendingUpgrade_refuses(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Files.writeString(root.resolve("gradle.properties"), "kaslVersion=0.1.0\n");
            Files.writeString(root.resolve(".copier-answers.yml"), "site_code: demo\n");
            Run run = createRun(root, createTestBuildEnv());
            // 이 도구에 든 안내에는 아직 필수 항목이 없어 항목이 있는 안내를 준다
            List<UpgradeNotes> notes = List.of(UpgradeNotes.parse("0.1.0", """
                    == required copier 답변 파일을 지운다
                    ? absent .copier-answers.yml
                    """));

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(createContainers(), List.of(), () -> notes).run(run.context(),
                    List.of("build", "v1.4.0")))
                    .hasMessage("오류: 업그레이드 안내의 필수 항목이 남았습니다: ./kasl upgrade");
            assertThat(run.err()
                    .toString(StandardCharsets.UTF_8)).contains("KASL 0.1.0: copier 답변 파일을 지운다");
        }

        @Test
        @DisplayName("실행 jar가 없으면 '없음'으로 알린다")
        void build_noJar_fails(@TempDir Path root) throws Exception {
            // Given
            Files.writeString(root.resolve("gradle.properties"), PROPERTIES);
            writeSiteCode(root, "demo");
            Run run = createRun(root, createTestBuildEnv());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("build", "v1.4.0"))).hasMessage("오류: 실행 jar가 하나가 아닙니다: 없음");
        }

        @Test
        @DisplayName("application.yaml의 kasl.site.code가 없거나 모양이 틀리면 멈춘다(배포 템플릿의 site.conf는 보지 않는다)")
        void build_noSite_fails(@TempDir Path root) throws IOException {
            // Given
            Files.createDirectories(root.resolve("deploy"));
            Files.writeString(root.resolve("deploy/site.conf"), "SITE=demo\n");
            Run run = createRun(root, createTestBuildEnv());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("build", "v1.4.0"))).hasMessage(
                            "오류: backend/src/main/resources/application.yaml의 kasl.site.code를 읽을 수 없습니다");
            writeSiteCode(root, "Demo");
            assertThatThrownBy(() -> new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("build", "v1.4.0"))).hasMessage(
                            "오류: backend/src/main/resources/application.yaml의 kasl.site.code를 읽을 수 없습니다");
        }

        @Test
        @DisplayName("podman이 없으면 '오류: 도구가 없습니다: podman'")
        void build_noPodman_fails(@TempDir Path root) {
            // Given
            FakeContainers containers = createContainers();
            containers.available = false;
            Run run = createRun(root, createTestBuildEnv());

            // When, Then
            assertThatThrownBy(
                    () -> new ReleaseCommand(containers, List.of()).run(run.context(), List.of("build", "v1.4.0")))
                    .hasMessage("오류: 도구가 없습니다: podman");
        }

        @Test
        @DisplayName("건너뛰기 없이 git 저장소가 아닌 곳에서 빌드하면 태그와 다르다고 멈춘다")
        void build_notGitRepo_fails(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            Run run = createRun(root, Map.of("KASL_RELEASE_SKIP_BUILD", "1"));

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("build", "v1.4.0"))).hasMessageStartingWith("오류: ");
        }
    }

    @Nested
    @DisplayName("requireGeneratedCommitted 테스트")
    class GeneratedCommittedTest {

        private void git(Path root, String... args) throws IOException, InterruptedException {
            List<String> command = new ArrayList<>(List.of("git"));
            command.addAll(List.of(args));
            Process process = new ProcessBuilder(command).directory(root.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start();
            assertThat(process.waitFor()).isZero();
        }

        private Path createRepo(Path root) throws IOException, InterruptedException {
            Files.createDirectories(root.resolve("frontend/src/generated"));
            Files.writeString(root.resolve("frontend/src/generated/build-settings.ts"), "committed");
            Files.writeString(root.resolve("other.txt"), "committed");
            git(root, "init", "-q");
            // 커밋 대신 색인에 올린다(이 PC의 서명 설정과 무관하게). 확인은 작업 트리 쪽 상태만 본다
            git(root, "add", ".");
            return root;
        }

        private Context createContext(Path root, ByteArrayOutputStream out) {
            PrintStream print = new PrintStream(out, true, StandardCharsets.UTF_8);
            return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), print, print, new Cleanups());
        }

        @Test
        @DisplayName("빌드가 생성 폴더의 파일을 다시 썼으면 그 목록과 함께 멈춘다(다른 파일의 변경은 보지 않는다)")
        void requireGeneratedCommitted_rewritten_dies(@TempDir Path dir) throws IOException, InterruptedException {
            // Given
            Path root = createRepo(dir);
            Files.writeString(root.resolve("frontend/src/generated/build-settings.ts"), "regenerated");
            Files.writeString(root.resolve("other.txt"), "changed");
            Context context = createContext(root, new ByteArrayOutputStream());

            // When, Then
            assertThatThrownBy(() -> ReleaseCommand.requireGeneratedCommitted(context, root, false))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("커밋된 생성 파일이 다시 만든 것과 다릅니다: frontend/src/generated/build-settings.ts")
                    .hasMessageNotContaining("other.txt");
        }

        @Test
        @DisplayName("생성 폴더가 그대로면 통과한다")
        void requireGeneratedCommitted_clean_passes(@TempDir Path dir) throws IOException, InterruptedException {
            // Given
            Path root = createRepo(dir);
            Files.writeString(root.resolve("other.txt"), "changed");

            // When, Then
            ReleaseCommand.requireGeneratedCommitted(createContext(root, new ByteArrayOutputStream()), root, false);
        }

        @Test
        @DisplayName("KASL_RELEASE_ALLOW_DIRTY면 확인하지 않고 그렇다고 알린다")
        void requireGeneratedCommitted_allowDirty_skipsWithNotice(@TempDir Path dir) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            ReleaseCommand.requireGeneratedCommitted(createContext(dir, out), dir, true);

            // Then
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("확인하지 않았습니다");
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("이미지 파일과 jar의 체크섬이 맞으면 줄마다 '체크섬 확인'을 찍는다")
        void verify_matching_printsBoth(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Run run = createRun(dir, Map.of());

            // When
            int code = new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("verify", "demo-1.4.0.tar"));

            // Then
            assertThat(code).isZero();
            assertThat(run.stdout()).isEqualTo("""
                    체크섬 확인: demo-1.4.0.tar
                    체크섬 확인: ./demo-1.4.0.jar
                    체크섬 확인: ./demo-1.4.0.sbom-backend.cdx.json
                    체크섬 확인: ./demo-1.4.0.sbom-frontend.cdx.json
                    체크섬 확인: ./demo-1.4.0.sbom-image.cdx.json
                    """);
        }

        @Test
        @DisplayName("jar를 옮기지 않았으면(이미지만) 이미지 파일만 확인하고 통과한다")
        void verify_noJar_checksImageOnly(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Files.delete(dir.resolve("demo-1.4.0.jar"));
            Run run = createRun(dir, Map.of());

            // When
            int code = new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("verify", "demo-1.4.0.tar"));

            // Then
            assertThat(code).isZero();
            assertThat(run.stdout()).isEqualTo(
                    "체크섬 확인: demo-1.4.0.tar\n체크섬 확인: ./demo-1.4.0.sbom-backend.cdx.json\n체크섬 확인: ./demo-1.4.0.sbom-frontend.cdx.json\n체크섬 확인: ./demo-1.4.0.sbom-image.cdx.json\n");
        }

        @Test
        @DisplayName("깨진 jar는 그 파일 이름으로 거부한다")
        void verify_brokenJar_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Files.writeString(dir.resolve("demo-1.4.0.jar"), "broken");
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(createContainers(), List.of()).run(run.context(),
                    List.of("verify", "demo-1.4.0.tar")))
                    .hasMessage("오류: 파일의 체크섬이 기록과 다릅니다(복사하는 중에 손상되었거나 다른 파일입니다): ./demo-1.4.0.jar");
        }

        @Test
        @DisplayName("기록 파일이 없거나 jar 이름에 폴더가 섞이면 거부한다")
        void verify_badRecord_fails(@TempDir Path dir) throws Exception {
            // Given
            Path archive = createRelease(dir, Map.of("JAR", "../demo-1.4.0.jar"));
            Run run = createRun(dir, Map.of());
            ReleaseCommand command = new ReleaseCommand(createContainers(), List.of());

            // When, Then
            assertThatThrownBy(() -> command.run(run.context(), List.of("verify", "demo-1.4.0.tar"))).hasMessage(
                    "오류: 기록 파일에 실행 jar의 이름이 없거나 모양이 틀렸습니다: demo-1.4.0.tar.release");
            Files.delete(dir.resolve(archive.getFileName() + ".release"));
            assertThatThrownBy(() -> command.run(run.context(), List.of("verify", "demo-1.4.0.tar"))).hasMessage(
                    "오류: 기록 파일이 없습니다: demo-1.4.0.tar.release (이미지 파일과 함께 복사하세요)");
        }

        @Test
        @DisplayName("확장의 verify를 앱 이미지 다음에 부른다")
        void verify_extension_called(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            RecordingExtension extension = new RecordingExtension();
            Run run = createRun(dir, Map.of());

            // When
            new ReleaseCommand(createContainers(), List.of(extension)).run(run.context(),
                    List.of("verify", "demo-1.4.0.tar"));

            // Then
            assertThat(run.stdout())
                    .endsWith("체크섬 확인: ./demo-1.4.0.sbom-image.cdx.json\n확장 확인: demo-1.4.0.tar.release\n");
        }
    }

    @Nested
    @DisplayName("load 테스트")
    class LoadTest {

        @Test
        @DisplayName("깨끗한 릴리스는 앱 이미지를 올리고 id를 확인한다. 확장이 없으면 다음 할 일은 알리지 않는다")
        void load_cleanRelease_loadsApp(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            FakeContainers containers = createContainers();
            Run run = createRun(dir, Map.of());

            // When
            int code = new ReleaseCommand(containers, List.of()).run(run.context(), List.of("load", "demo-1.4.0.tar"));

            // Then
            assertThat(code).isZero();
            assertThat(containers.loads).containsExactly(dir.resolve("demo-1.4.0.tar"));
            assertThat(run.stdout()).contains("이미지를 불러왔습니다.\n  이미지   localhost/demo:1.4.0\n  id       " + APP_ID
                    + "\n  태그     v1.4.0\n  커밋     c0ffee\n"
                    + "기록과 SBOM을 보관했습니다.\n  SBOM   backend, frontend, image\n  폴더   "
                    + dir.resolve("store/demo/releases/1.4.0"));
        }

        @Test
        @DisplayName("확장이 있으면 앱 이미지 다음에 확장의 load를 부르고 확장의 다음 할 일을 알린다")
        void load_extension_loadsAndPrintsNextSteps(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Run run = createRun(dir, Map.of());

            // When
            new ReleaseCommand(createContainers(), List.of(new RecordingExtension())).run(run.context(),
                    List.of("load", "demo-1.4.0.tar"));

            // Then
            assertThat(run.stdout()).contains("확장 이미지를 불러왔습니다\n기록과 SBOM을 보관했습니다.\n")
                    .endsWith("다음: 확장의 다음 할 일\n");
        }

        @Test
        @DisplayName("DIRTY·SKIP_BUILD·FRONTEND_CLEAN·SKIP_IMAGE_SBOM 중 하나라도 검사용이거나 SBOM이 빠지면 거부한다(줄이 없어도)")
        void load_testBuild_refuses(@TempDir Path dir) throws Exception {
            // Given
            List<Map<String, String>> cases = new ArrayList<>(List.of(Map.of("DIRTY", "1"), Map.of("SKIP_BUILD", "1"),
                    Map.of("FRONTEND_CLEAN", "0"), Map.of("SKIP_IMAGE_SBOM", "1"), Map.of("SBOM_IMAGE", "")));
            Map<String, String> noClean = new HashMap<>();
            noClean.put("FRONTEND_CLEAN", null);
            cases.add(noClean);

            for (Map<String, String> overrides : cases) {
                createRelease(dir, overrides);
                FakeContainers containers = createContainers();
                Run run = createRun(dir, Map.of());

                // When, Then
                assertThatThrownBy(() -> new ReleaseCommand(containers, List.of()).run(run.context(),
                        List.of("load", "demo-1.4.0.tar"))).as(overrides.toString())
                        .hasMessage("오류: 검사용으로 만든 릴리스입니다(DIRTY·SKIP_BUILD·SKIP_IMAGE_SBOM이 0이 아니거나,"
                                + " FRONTEND_CLEAN이 1이 아니거나, SBOM이 누락되었습니다)."
                                + " 태그한 커밋에서 건너뛰기 없이 다시 빌드하세요: demo-1.4.0.tar.release");
                assertThat(containers.loads).isEmpty();
            }
        }

        @Test
        @DisplayName("확장이 검사용 릴리스로 보는 까닭이 있으면 그 까닭을 더해 거부한다")
        void load_extensionTestBuild_refuses(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of("EXTRA_TEST", "1"));
            FakeContainers containers = createContainers();
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(containers, List.of(new RecordingExtension())).run(run
                    .context(), List.of("load", "demo-1.4.0.tar")))
                    .hasMessage("오류: 검사용으로 만든 릴리스입니다(확장의 까닭). 태그한 커밋에서 건너뛰기 없이 다시 빌드하세요: demo-1.4.0.tar.release");
            assertThat(containers.loads).isEmpty();
        }

        @Test
        @DisplayName("KASL_RELEASE_ALLOW_TEST_BUILD=1이면 검사용 릴리스도 올린다")
        void load_allowTestBuild_loads(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of("DIRTY", "1"));
            FakeContainers containers = createContainers();
            Run run = createRun(dir, Map.of("KASL_RELEASE_ALLOW_TEST_BUILD", "1"));

            // When
            int code = new ReleaseCommand(containers, List.of()).run(run.context(), List.of("load", "demo-1.4.0.tar"));

            // Then
            assertThat(code).isZero();
        }

        @Test
        @DisplayName("올린 이미지의 id가 기록과 다르면 멈춘다")
        void load_idMismatch_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            FakeContainers containers = createContainers();
            containers.ids.put("localhost/demo:1.4.0", "c".repeat(64));
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(containers, List.of()).run(run.context(),
                    List.of("load", "demo-1.4.0.tar"))).hasMessage("오류: 불러온 이미지의 id가 릴리스 빌드의 기록과 다릅니다:"
                            + " localhost/demo:1.4.0 (" + "c".repeat(64) + ", 기록 " + APP_ID + ")");
        }
    }

    @Nested
    @DisplayName("sbom 테스트")
    class SbomTest {

        private Run createLoadedSite(Path dir) throws Exception {
            writeSiteCode(dir, "demo");
            createRelease(dir, Map.of());
            Run run = createRun(dir, Map.of());
            new ReleaseCommand(createContainers(), List.of()).run(run.context(), List.of("load", "demo-1.4.0.tar"));
            return createRun(dir, Map.of());
        }

        @Test
        @DisplayName("load가 보관한 버전에서 백엔드·프론트·이미지 SBOM을 모두 찾고, 버전은 같거나 그 버전으로 시작하는 것만 맞는다")
        void find_loadedRelease_findsAcrossSboms(@TempDir Path dir) throws Exception {
            // Given
            Run run = createLoadedSite(dir);

            // When
            int code = new SbomCommand().run(run.context(), List.of("find", "log4j", "2.17"));
            int openssl = new SbomCommand().run(run.context(), List.of("find", "OpenSSL"));

            // Then
            assertThat(code + " " + openssl).isEqualTo("0 0");
            assertThat(run.stdout()).contains("# demo 1.4.0 (불러온 릴리스(운영 서버 배포 기록 없음), SBOM backend, frontend, image)",
                    "backend\torg.apache.logging.log4j:log4j-core\t2.17.1\tApache-2.0",
                    "image\topenssl\t3.0.13-0ubuntu3\t");
        }

        @Test
        @DisplayName("배포 기록이 있으면 운영 서버에 마지막으로 배포한 버전을 보고(개발 서버 배포는 건너뜀), 없는 패키지나 맞지 않는 버전이면 1로 끝난다")
        void find_deployedVersionWithoutMatch_returnsOne(@TempDir Path dir) throws Exception {
            // Given
            Run run = createLoadedSite(dir);
            ReleaseStore store = ReleaseStore.of(run.context());
            store.recordDeployment("demo", "prod", "kim@10.88.3.1", true, "localhost/demo:1.4.0", APP_ID, "1.4.0");
            store.recordDeployment("demo", "dev", "kim@10.88.4.1", false, "localhost/demo:1.5.0", APP_ID, "1.5.0");

            // When
            int code = new SbomCommand().run(run.context(), List.of("find", "log4j-core", "2.1"));

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(run.stdout()).contains("# demo 1.4.0 (이 PC의 운영 서버 배포 기록.", "찾지 못했습니다: log4j-core 2.1");
        }

        @Test
        @DisplayName("보관한 릴리스가 없으면 release load를 안내하고, 인자가 틀리면 사용법")
        void find_noStore_fails(@TempDir Path dir) throws Exception {
            // Given
            writeSiteCode(dir, "demo");
            Run run = createRun(dir, Map.of());
            SbomCommand command = new SbomCommand();

            // When, Then
            assertThatThrownBy(() -> command.run(run.context(), List.of("find", "log4j")))
                    .hasMessageStartingWith("오류: demo의 배포 기록도 불러온 릴리스도 없습니다: ")
                    .hasMessageEndingWith("(./kasl release load가 기록과 SBOM을 보관합니다)");
            assertThatThrownBy(() -> command.run(run.context(), List.of("find")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2));
            assertThatThrownBy(() -> command.run(run.context(), List.of("scan")))
                    .hasMessageStartingWith("오류: demo의 배포 기록도 불러온 릴리스도 없습니다: ");
            assertThatThrownBy(() -> command.run(run.context(), List.of("scan", "log4j")))
                    .hasMessage(SbomCommand.SCAN_USAGE);
        }

        private Path kept(Path dir, String file) {
            return dir.resolve("store/demo/releases/1.4.0")
                    .resolve(file);
        }

        /** 언어 패키지와 운영체제 패키지를 하나씩 알아본 trivy의 결과. */
        private String bothResult(String metadata, String vulnerabilities) {
            return "{\"Metadata\":{\"OS\":{" + metadata + "}},\"Results\":[{\"Class\":\"lang-pkgs\",\"Packages\":[{}]},"
                    + "{\"Class\":\"os-pkgs\",\"Packages\":[{}],\"Vulnerabilities\":[" + vulnerabilities + "]}]}";
        }

        @Test
        @DisplayName("scan은 운영 서버에 마지막으로 배포한 버전의 SBOM을 이미지 파일 없이 모두 검사하고, 없으면 통과한다")
        void scan_deployedVersion_scansEverySbom(@TempDir Path dir) throws Exception {
            // Given
            Run run = createLoadedSite(dir);
            ReleaseStore.of(run.context())
                    .recordDeployment("demo", "prod", "kim@10.88.3.1", true, "localhost/demo:1.4.0", APP_ID, "1.4.0");
            FakeContainers containers = createContainers();
            containers.sbomScanResult = bothResult("", "");

            // When
            int code = new SbomCommand(containers).run(run.context(), List.of("scan"));

            // Then
            assertThat(code).isZero();
            assertThat(containers.runs).containsExactly(Trivy.quietSbomScanArgs(kept(dir, "backend.cdx.json")),
                    Trivy.sbomScanArgs(kept(dir, "frontend.cdx.json")),
                    Trivy.sbomScanArgs(kept(dir, "image.cdx.json")));
            assertThat(run.stdout()).contains("  버전     1.4.0\n", "이 PC의 운영 서버 배포 기록",
                    "  서버 라이브러리   통과\n  화면 패키지       통과\n  앱 이미지         통과\n",
                    "Java 실행 환경(JRE)의 취약점은 이 검사로 찾지 못합니다.");
        }

        @Test
        @DisplayName("scan은 --release의 버전에서 취약점을 찾으면 1로 끝나고 패키지와 수정 방법을 알린다")
        void scan_vulnerable_fails(@TempDir Path dir) throws Exception {
            // Given
            Run run = createLoadedSite(dir);
            FakeContainers containers = createContainers();
            containers.sbomScanResult = bothResult("", vulnerability("CVE-1", "openssl", "3.0.13", "3.0.14"));

            // When
            int code = new SbomCommand(containers).run(run.context(), List.of("scan", "--release", "v1.4.0"));

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(run.stdout()).contains("  근거     --release\n",
                    "openssl 3.0.13\n  CVE-1   HIGH   수정된 버전 3.0.14\n",
                    "  앱 이미지         실패 (종료 코드 1)\n", "이미지와 서버 라이브러리의 취약점을 수정하는 방법",
                    "새로 릴리스해 배포해야");
        }

        @Test
        @DisplayName("scan은 SBOM이 하나라도 없으면(기록에 줄이 있는 DB 이미지 포함) 검사하지 않고 멈춘다")
        void scan_missingSbom_fails(@TempDir Path dir) throws Exception {
            // Given
            Run run = createLoadedSite(dir);
            FakeContainers containers = createContainers();
            Files.writeString(kept(dir, "release"), "SBOM_DB_IMAGE=\nSBOM_DB_IMAGE_SHA256=\n",
                    StandardOpenOption.APPEND);
            Files.delete(kept(dir, "image.cdx.json"));

            // When, Then
            assertThatThrownBy(() -> new SbomCommand(containers).run(run.context(), List.of("scan")))
                    .hasMessageContaining("없는 것이 있어 검사할 수 없습니다: image, db-image");
            assertThat(containers.runs).isEmpty();
        }

        @Test
        @DisplayName("scan은 SBOM이 비었거나 읽을 수 없으면 종류를 알리며 멈춘다")
        void scan_emptySbom_fails(@TempDir Path dir) throws Exception {
            // Given
            Run run = createLoadedSite(dir);
            FakeContainers containers = createContainers();

            // When, Then
            Files.writeString(kept(dir, "image.cdx.json"), "{\"components\":[]}");
            assertThatThrownBy(() -> new SbomCommand(containers).run(run.context(), List.of("scan")))
                    .hasMessageContaining("앱 이미지의 목록(SBOM)에 운영체제 패키지가 없습니다");
            Files.writeString(kept(dir, "backend.cdx.json"), "x");
            assertThatThrownBy(() -> new SbomCommand(containers).run(run.context(), List.of("scan")))
                    .hasMessageContaining("서버 라이브러리의 목록(SBOM)을 읽지 못했습니다");
            assertThat(containers.runs).isEmpty();
        }

        @Test
        @DisplayName("scan은 trivy가 운영체제 패키지를 알아보지 못했거나 배포판의 지원이 끝나 취약점 정보가 없으면 통과로 치지 않는다")
        void scan_osNotCovered_fails(@TempDir Path dir) throws Exception {
            // Given
            Run blind = createLoadedSite(dir);
            Run ended = createRun(dir, Map.of());
            FakeContainers containers = createContainers();

            // When
            containers.sbomScanResult = scanResult("");
            int blindCode = new SbomCommand(containers).run(blind.context(), List.of("scan"));
            containers.sbomScanResult = bothResult("\"EOSL\":true", "");
            int endedCode = new SbomCommand(containers).run(ended.context(), List.of("scan"));

            // Then
            assertThat(blindCode + " " + endedCode).isEqualTo("1 1");
            assertThat(blind.stdout()).contains("패키지를 알아보지 못해", "  화면 패키지       통과\n  앱 이미지         실패");
            assertThat(ended.stdout()).contains("지원이 끝나 새 취약점 정보가 없습니다", "  화면 패키지       통과\n  앱 이미지         실패");
        }
    }

    @Nested
    @DisplayName("scan 테스트")
    class ScanTest {

        private int scan(FakeContainers containers, Run run) throws Exception {
            return new ReleaseCommand(containers, List.of()).run(run.context(), List.of("scan", "demo-1.4.0.tar"));
        }

        @Test
        @DisplayName("체크섬을 확인한 뒤 고정한 trivy 컨테이너로 이미지 파일과 화면 패키지를 검사하고, 이미지가 실패해도 화면 패키지까지 본 뒤 그 종료 코드를 돌려준다")
        void scan_release_runsPinnedTrivy(@TempDir Path dir) throws Exception {
            // Given
            Path archive = createRelease(dir, Map.of());
            FakeContainers containers = createContainers();
            containers.runExitCode = 1;
            Run run = createRun(dir, Map.of());

            // When
            int code = scan(containers, run);

            // Then
            assertThat(code).isEqualTo(1);
            assertThat(containers.runs).containsExactly(Trivy.scanArgs(archive),
                    Trivy.sbomScanArgs(dir.resolve("demo-1.4.0.sbom-frontend.cdx.json")));
            assertThat(run.stdout()).contains("  앱 이미지     실패 (종료 코드 1)\n  화면 패키지   통과\n",
                    "이미지와 서버 라이브러리의 취약점을 수정하는 방법");
        }

        @Test
        @DisplayName("이미지와 화면 패키지에 취약점이 없으면 통과하고 무엇을 검사했는지 알린다")
        void scan_clean_passes(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Run run = createRun(dir, Map.of());

            // When
            int code = scan(createContainers(), run);

            // Then
            assertThat(code).isZero();
            assertThat(run.stdout()).contains("== 앱 이미지의 취약점\n  파일   demo-1.4.0.tar\n", """
                    == 화면 패키지의 취약점
                      파일         demo-1.4.0.sbom-frontend.cdx.json
                      npm 패키지   1개
                      수정할 수 있는 HIGH 이상의 취약점이 없습니다.
                    """, "  앱 이미지     통과\n  화면 패키지   통과\n")
                    .doesNotContain("수정하는 방법");
        }

        @Test
        @DisplayName("화면 패키지에 취약점이 있으면 이미지가 통과해도 실패하고, 가져온 곳에 따라 수정 방법을 알린다")
        void scan_vulnerableFrontend_failsWithAdvice(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Path lock = dir.resolve("frontend/package-lock.json");
            Files.createDirectories(lock.getParent());
            Files.writeString(lock, """
                    {"packages":{
                      "":{"dependencies":{"react-router":"8.5.5","@isaacwell/kasl":"0.1.0","site-chart":"1.0.0"}},
                      "node_modules/react-router":{"version":"8.5.5"},
                      "node_modules/@isaacwell/kasl":{"version":"0.1.0","dependencies":{"postcss":"8.0.0"}},
                      "node_modules/postcss":{"version":"8.0.0"},
                      "node_modules/site-chart":{"version":"1.0.0","dependencies":{"postcss":"7.0.0"},
                        "peerDependencies":{"react-router":"8"}},
                      "node_modules/site-chart/node_modules/postcss":{"version":"7.0.0"}}}
                    """);
            FakeContainers containers = createContainers();
            containers.sbomScanResult = scanResult(String.join(",",
                    vulnerability("CVE-1", "react-router", "8.5.5", "8.5.6"),
                    vulnerability("CVE-2", "react-router", "8.5.5", "8.5.7"),
                    vulnerability("CVE-3", "postcss", "8.0.0", "8.0.1"),
                    vulnerability("CVE-4", "postcss", "7.0.0", "7.0.1"),
                    vulnerability("CVE-5", "site-chart", "1.0.0", "1.0.1"),
                    vulnerability("CVE-6", "unknown", "1.0.0", "1.0.1")));
            Run run = createRun(dir, Map.of());

            // When
            int code = scan(containers, run);

            // Then
            assertThat(code).isEqualTo(1);
            String kasl = """
                      kaslVersion과 frontend/package.json의 KASL 버전을 변경한 뒤 실행합니다.
                        ./kasl upgrade
                    """;
            assertThat(run.stdout()).contains("""
                    react-router 8.5.5
                      CVE-1   HIGH   수정된 버전 8.5.6
                      CVE-2   HIGH   수정된 버전 8.5.7
                      수정 방법: 수정된 버전이 포함된 KASL 버전으로 변경합니다.
                      KASL이 버전을 정하는 패키지에서 왔습니다: react-router
                    """ + kasl, """
                    postcss 8.0.0
                      CVE-3   HIGH   수정된 버전 8.0.1
                      수정 방법: 수정된 버전이 포함된 KASL 버전으로 변경합니다.
                      KASL이 버전을 정하는 패키지에서 왔습니다: @isaacwell/kasl
                    """ + kasl, """
                    postcss 7.0.0
                      CVE-4   HIGH   수정된 버전 7.0.1
                      수정 방법: 이 패키지를 가져온 사이트의 의존성을 새 버전으로 변경합니다.
                      사이트의 의존성: site-chart
                    """, """
                    site-chart 1.0.0
                      CVE-5   HIGH   수정된 버전 1.0.1
                      수정 방법: frontend/package.json에서 이 패키지를 수정된 버전으로 변경합니다.
                      frontend/package.json을 수정한 뒤 잠금 파일을 다시 만듭니다.
                        ./kasl update dependency-locks
                    """, "    npm --prefix frontend explain unknown\n",
                    "  앱 이미지     통과\n  화면 패키지   실패 (종료 코드 1)\n");
        }

        @Test
        @DisplayName("기록에 화면 패키지의 목록이 없거나 파일이 없으면 통과로 치지 않고 멈춘다")
        void scan_missingFrontendSbom_fails(@TempDir Path dir) throws Exception {
            // Given
            FakeContainers containers = createContainers();
            createRelease(dir, Map.of("SBOM_FRONTEND", ""));

            // When, Then
            assertThatThrownBy(() -> scan(containers, createRun(dir, Map.of())))
                    .hasMessageContaining("화면 패키지의 목록(SBOM_FRONTEND)이 없어");
            createRelease(dir, Map.of());
            Files.delete(dir.resolve("demo-1.4.0.sbom-frontend.cdx.json"));
            assertThatThrownBy(() -> scan(containers, createRun(dir, Map.of()))).hasMessageContaining("파일이 없습니다");
            assertThat(containers.runs).isEmpty();
        }

        @Test
        @DisplayName("화면 패키지의 목록을 읽지 못하거나 npm 패키지가 없으면(trivy는 빈 목록을 통과시킨다) 멈춘다")
        void scan_unreadableFrontendSbom_fails(@TempDir Path dir) throws Exception {
            // Given
            Path sbom = dir.resolve("demo-1.4.0.sbom-frontend.cdx.json");
            Map<String, String> broken = new LinkedHashMap<>();
            broken.put("not json", "읽지 못했습니다");
            broken.put("{\"bomFormat\":\"CycloneDX\",\"components\":[]}", "npm 패키지가 없습니다");

            // When, Then
            for (Map.Entry<String, String> entry : broken.entrySet()) {
                Files.writeString(sbom, entry.getKey());
                String sha256 = FileOps.sha256(sbom);
                createRelease(dir, Map.of("SBOM_FRONTEND_SHA256", sha256));
                Files.writeString(sbom, entry.getKey());
                FakeContainers containers = createContainers();
                assertThatThrownBy(() -> scan(containers, createRun(dir, Map.of())))
                        .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1))
                        .hasMessageContaining(entry.getValue());
            }
        }

        @Test
        @DisplayName("trivy가 실패하거나 패키지를 하나도 알아보지 못하면 화면 패키지를 통과로 치지 않는다")
        void scan_trivyDidNotScanFrontend_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            FakeContainers failing = createContainers();
            failing.sbomScanExitCode = 125;
            FakeContainers blind = createContainers();
            blind.sbomScanResult = "{\"Results\":[]}";

            // When, Then
            assertThat(scan(failing, createRun(dir, Map.of()))).isEqualTo(125);
            assertThat(scan(blind, createRun(dir, Map.of()))).isEqualTo(1);
        }

        @Test
        @DisplayName("podman이 없으면 PATH의 trivy로 바꾸지 않고 멈춘다")
        void scan_noPodman_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            FakeContainers containers = createContainers();
            containers.available = false;
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> new ReleaseCommand(containers, List.of()).run(run.context(),
                    List.of("scan", "demo-1.4.0.tar"))).hasMessageContaining("도구가 없습니다: podman");
        }
    }

    @Nested
    @DisplayName("Trivy 테스트")
    class TrivyTest {

        @Test
        @DisplayName("trivy 이미지는 공식 저장소의 버전 태그와 다이제스트로 고정돼 있다")
        void image_resource_isPinned() {
            // When
            String image = Trivy.image();

            // Then
            assertThat(image).matches("ghcr\\.io/aquasecurity/trivy:\\d+\\.\\d+\\.\\d+@sha256:[0-9a-f]{64}");
        }

        @Test
        @DisplayName("SBOM 실행은 네트워크가 없고, 이미지 파일만 읽기 전용으로 받으며, 소켓·환경 변수를 넘기지 않고 다이제스트로 고른다")
        void sbomArgs_archive_offlineReadOnly(@TempDir Path dir) {
            // When
            List<String> args = Trivy.sbomArgs(dir.resolve("a.tar"));

            // Then
            assertThat(args).contains("--network=none", "--read-only", "--cap-drop=all", "--scanners", "license",
                    "--volume", dir.resolve("a.tar") + ":/input/image.tar:ro,z", "ghcr.io/aquasecurity/trivy@"
                            + Trivy.image()
                                    .substring(Trivy.image()
                                            .indexOf("@") + 1));
            assertThat(args).noneMatch(arg -> arg.contains(".sock") || arg.equals("--env") || arg.equals("-e"));
            assertThat(args).filteredOn(arg -> arg.equals("--volume"))
                    .hasSize(1);
        }

        @Test
        @DisplayName("취약점 검사는 DB를 받으려고 네트워크가 있고 DB 캐시 볼륨만 더 받는다")
        void scanArgs_archive_networkWithCacheVolume(@TempDir Path dir) {
            // When
            List<String> args = Trivy.scanArgs(dir.resolve("a.tar"));

            // Then
            assertThat(args).doesNotContain("--network=none")
                    .contains("--volume", Trivy.CACHE_VOLUME + ":/cache", "--exit-code", "1", "--ignore-unfixed");
            assertThat(args).noneMatch(arg -> arg.contains(".sock"));
        }

        @Test
        @DisplayName("SBOM의 취약점 검사는 이미지 검사와 기준이 같고 SBOM 파일만 읽기 전용으로 받아 JSON으로 낸다")
        void sbomScanArgs_file_sameCriteria(@TempDir Path dir) {
            // When
            List<String> args = Trivy.sbomScanArgs(dir.resolve("a.cdx.json"));

            // Then
            assertThat(args).contains("--read-only", "--cap-drop=all", "--ignore-unfixed")
                    .containsSequence("--volume", dir.resolve("a.cdx.json") + ":" + Trivy.SBOM_INPUT + ":ro,z")
                    .containsSequence("--severity", "HIGH,CRITICAL")
                    .containsSequence("--timeout", Trivy.TIMEOUT)
                    .containsSequence("--format", "json")
                    .endsWith(Trivy.SBOM_INPUT);
            assertThat(args).noneMatch(arg -> arg.contains(".sock"));
        }

        @Test
        @DisplayName("레지스트리 이미지 검사는 이미지 파일·소켓 없이 DB 캐시 볼륨만 받고, linux/amd64의 고칠 수 있는 HIGH 이상을 JSON으로 낸다")
        void remoteScanArgs_reference_noArchiveNoSocket() {
            // Given
            String reference = "docker.io/library/caddy@sha256:" + "a".repeat(64);

            // When
            List<String> args = Trivy.remoteScanArgs(reference);

            // Then
            assertThat(args).contains("--read-only", "--cap-drop=all", "--image-src", "remote", "--ignore-unfixed")
                    .containsSequence("--volume", Trivy.CACHE_VOLUME + ":/cache")
                    .containsSequence("--platform", "linux/amd64")
                    .containsSequence("--severity", "HIGH,CRITICAL")
                    .containsSequence("--format", "json")
                    .containsSequence("--timeout", Trivy.TIMEOUT)
                    .endsWith(reference);
            assertThat(args).noneMatch(arg -> arg.contains(".sock") || arg.contains(Trivy.INPUT));
        }

        @Test
        @DisplayName("SBOM과 취약점 검사 모두 trivy의 기본 5분이 아니라 정한 시간 상한을 준다(느린 PC의 릴리스 빌드가 5분에 멈추지 않는다)")
        void args_archive_setExplicitTimeout(@TempDir Path dir) {
            // When
            List<List<String>> runs = List.of(Trivy.sbomArgs(dir.resolve("a.tar")), Trivy.scanArgs(dir.resolve(
                    "a.tar")));

            // Then
            assertThat(Trivy.TIMEOUT).isEqualTo("30m");
            assertThat(runs).allSatisfy(args -> assertThat(args.subList(args.indexOf("image"), args.size()))
                    .containsSequence("--timeout", Trivy.TIMEOUT));
        }
    }

    @Nested
    @DisplayName("dirname 테스트")
    class DirnameTest {

        @Test
        @DisplayName("셸의 dirname과 같은 글을 돌려준다")
        void dirname_paths_matchShell() {
            // When, Then
            assertThat(ReleaseRecord.dirname("demo-1.4.0.tar")).isEqualTo(".");
            assertThat(ReleaseRecord.dirname("release/demo-1.4.0.tar")).isEqualTo("release");
            assertThat(ReleaseRecord.dirname("/srv/release//demo.tar")).isEqualTo("/srv/release");
            assertThat(ReleaseRecord.dirname("/demo.tar")).isEqualTo("/");
        }
    }

    @Nested
    @DisplayName("image 테스트")
    class ImageTest {

        @Test
        @DisplayName("인자가 틀리면 사용법과 종료 코드 2")
        void run_badArgs_usage(@TempDir Path root) {
            // Given
            Run run = createRun(root, Map.of());

            // When, Then
            assertThatThrownBy(() -> new ImageCommand(createContainers()).run(run.context(), List.of("push", "x")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(2))
                    .hasMessage(ImageCommand.USAGE);
        }

        @Test
        @DisplayName("build는 사이트 루트에 대해 이미지 파일을 쓰고 KASL_IMAGE_TAG·KASL_IMAGE_PLATFORM을 쓴다")
        void run_build_savesArchive(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            FakeContainers containers = createContainers();
            Run run = createRun(root, Map.of("KASL_IMAGE_SKIP_BUILD", "1", "KASL_IMAGE_TAG", "localhost/x:scan",
                    "KASL_IMAGE_PLATFORM", "linux/arm64"));

            // When
            int code = new ImageCommand(containers).run(run.context(), List.of("build", "build/image.tar"));

            // Then
            assertThat(code).isZero();
            assertThat(root.resolve("build/image.tar")).hasContent("image localhost/x:scan");
            assertThat(containers.builds).extracting(FakeContainers.Build::platform, FakeContainers.Build::tag,
                    FakeContainers.Build::contextFiles)
                    .containsExactly(tuple("linux/arm64", "localhost/x:scan", List.of(
                            "demo-0.0.1.jar")));
        }

        @Test
        @DisplayName("build는 화면 패키지의 목록을 이미지 파일 곁에 두고 check가 이미지와 함께 검사한다")
        void run_buildThenScan_scansFrontend(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            FakeContainers containers = createContainers();
            ImageCommand image = new ImageCommand(containers);
            Run run = createRun(root, Map.of("KASL_IMAGE_SKIP_BUILD", "1"));
            Path sbom = root.resolve("build/image.tar.sbom-frontend.cdx.json");

            // When
            image.run(run.context(), List.of("build", "build/image.tar"));
            int clean = image.run(run.context(), List.of("scan", "build/image.tar"));
            containers.sbomScanResult = scanResult(vulnerability("CVE-1", "react", "19.3.1", "19.3.2"));
            int vulnerable = image.run(run.context(), List.of("scan", "build/image.tar"));

            // Then
            assertThat(sbom).hasContent(FRONTEND_SBOM);
            assertThat(clean).isZero();
            assertThat(vulnerable).isEqualTo(1);
            assertThat(containers.runs).contains(Trivy.sbomScanArgs(sbom));
            Files.delete(sbom);
            assertThatThrownBy(() -> image.run(run.context(), List.of("scan", "build/image.tar")))
                    .hasMessageContaining("화면 패키지의 목록(SBOM)이 없어");
        }

        @Test
        @DisplayName("실행 jar에 화면 패키지의 목록이 없으면 build가 이미지를 만들지 않고 멈춘다")
        void run_buildWithoutFrontendSbom_fails(@TempDir Path root) throws Exception {
            // Given
            createSite(root, false);
            FakeContainers containers = createContainers();
            Run run = createRun(root, Map.of("KASL_IMAGE_SKIP_BUILD", "1"));

            // When, Then
            assertThatThrownBy(() -> new ImageCommand(containers).run(run.context(), List.of("build", "x.tar")))
                    .hasMessageContaining("화면 패키지의 목록(SBOM)이 없습니다");
            assertThat(containers.builds).isEmpty();
        }

        @Test
        @DisplayName("다른 CPU의 이미지를 만들다 실패하면 podman의 종료 코드를 그대로 내고 에뮬레이션과 KASL_IMAGE_PLATFORM을 안내한다")
        void run_buildForeignPlatformFails_explains(@TempDir Path root) throws Exception {
            // Given
            createSite(root, true);
            FakeContainers containers = createContainers();
            containers.buildExitCode = 125;
            Run run = createRun(root, Map.of("KASL_IMAGE_SKIP_BUILD", "1", "KASL_IMAGE_PLATFORM", "linux/other"));

            // When, Then
            assertThatThrownBy(() -> new ImageCommand(containers).run(run.context(), List.of("build", "x.tar")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(125))
                    .hasMessageContaining("linux/other 에뮬레이션이 없는 것입니다")
                    .hasMessageContaining("KASL_IMAGE_PLATFORM=linux/" + Os.containerArch());
        }

        @Test
        @DisplayName("이 PC와 같은 CPU의 이미지를 만들다 실패하면 에뮬레이션 안내를 덧붙이지 않는다")
        void hint_samePlatform_null() {
            // When, Then
            assertThat(ForeignPlatform.hint("linux/arm64", "arm64")).isNull();
        }

        @Test
        @DisplayName("고정 버전 점검이 쓰는 JSON 검사는 사이트의 취약점 검사와 기준이 같고 종료 코드만 0이다")
        void scanJsonArgs_sameCriteria(@TempDir Path dir) {
            // Given
            Path archive = dir.resolve("a.tar");

            // When
            List<String> args = Trivy.scanJsonArgs(archive);

            // Then
            List<String> expected = new ArrayList<>(Trivy.scanArgs(archive));
            expected.set(expected.indexOf("--exit-code") + 1, "0");
            expected.addAll(List.of("--format", "json"));
            assertThat(args).isEqualTo(expected);
        }

        @Test
        @DisplayName("build에서 podman이 없으면 '오류:' 없이 '도구가 없습니다: podman'으로 멈춘다")
        void run_buildNoPodman_fails(@TempDir Path root) {
            // Given
            FakeContainers containers = createContainers();
            containers.available = false;
            Run run = createRun(root, Map.of());

            // When, Then
            assertThatThrownBy(() -> new ImageCommand(containers).run(run.context(), List.of("build", "x.tar")))
                    .hasMessage("도구가 없습니다: podman");
        }
    }
}
