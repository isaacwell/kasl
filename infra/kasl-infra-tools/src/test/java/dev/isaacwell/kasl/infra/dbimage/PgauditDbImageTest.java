package dev.isaacwell.kasl.infra.dbimage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FileOps;
import dev.isaacwell.kasl.devtools.core.SiteCode;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.release.ReleaseCommand;
import dev.isaacwell.kasl.devtools.release.ReleaseExtension;
import dev.isaacwell.kasl.devtools.release.ReleaseStore;
import dev.isaacwell.kasl.devtools.release.Sboms;
import dev.isaacwell.kasl.devtools.release.ReleaseResources;

/** pgaudit DB 이미지 확장: 프레임워크의 release에 붙였을 때의 기록 줄, 거부 규칙, 알림. podman 대신 가짜를 쓴다. */
class PgauditDbImageTest {

    private static final String APP_ID = "a".repeat(64);
    private static final String DB_ID = "b".repeat(64);

    /** 출력을 모으는 Context. 출력은 println이라 OS의 줄바꿈(Windows는 CRLF)으로 끝나므로 비교하기 전에 {@code \n}으로 맞춘다. */
    private record Run(Context context, ByteArrayOutputStream out) {

        String stdout() {
            return out.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n");
        }
    }

    private static Run createRun(Path root, Map<String, String> env) {
        // 보관소(release load)는 테스트 폴더 안에 둔다
        Map<String, String> withStore = new HashMap<>(env);
        withStore.putIfAbsent(ReleaseStore.ENV, root.resolve("store")
                .toString());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Context context = new Context(new Workspace(root, Workspace.Kind.SITE), root, withStore,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                new Cleanups());
        return new Run(context, out);
    }

    private static ReleaseCommand createCommand(FakeContainers containers) {
        List<ReleaseExtension> extensions = List.of(new PgauditDbImage());
        return new ReleaseCommand(containers, extensions);
    }

    private static FakeContainers createContainers() {
        FakeContainers containers = new FakeContainers();
        containers.ids.put("localhost/demo:1.4.0", APP_ID);
        containers.ids.put("localhost/demo-db:1.4.0", DB_ID);
        return containers;
    }

    private static Map<String, String> createTestBuildEnv() {
        Map<String, String> env = new HashMap<>();
        env.put("KASL_RELEASE_SKIP_BUILD", "1");
        env.put("KASL_RELEASE_ALLOW_DIRTY", "1");
        env.put("KASL_RELEASE_SKIP_IMAGE_SBOM", "1");
        return env;
    }

    /** 사이트의 기본 구조: 업그레이드를 마친 gradle.properties, application.yaml, 프론트 산출물이 든 실행 jar. */
    private static Path createSite(Path root) throws IOException {
        Files.writeString(root.resolve("gradle.properties"),
                "kaslVersion=0.1.0\nkaslUpgradedVersion=0.1.0\nkaslCi=github\n");
        Path yaml = root.resolve(SiteCode.APPLICATION_YAML);
        Files.createDirectories(yaml.getParent());
        Files.writeString(yaml, "kasl:\n  site:\n    code: demo\n");
        Path libs = Files.createDirectories(root.resolve("backend/build/libs"));
        try (OutputStream file = Files.newOutputStream(libs.resolve("demo-0.0.1.jar"));
                ZipOutputStream zip = new ZipOutputStream(file)) {
            zip.putNextEntry(new ZipEntry("BOOT-INF/classes/kasl-frontend/kasl-manifest.json"));
            zip.putNextEntry(new ZipEntry("BOOT-INF/classes/kasl-frontend/client/index.html"));
            zip.putNextEntry(new ZipEntry(Sboms.JAR_BACKEND));
            zip.write("{\"components\":[]}".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry(Sboms.JAR_FRONTEND));
            zip.write("{\"components\":[]}".getBytes(StandardCharsets.UTF_8));
        }
        return root;
    }

    /** 앱 이미지 파일, DB 이미지 파일, 기록을 손으로 만든다. */
    private static Path createRelease(Path dir, Map<String, String> overrides) throws IOException {
        Path archive = dir.resolve("demo-1.4.0.tar");
        Path dbArchive = dir.resolve("demo-db-1.4.0.tar");
        Files.writeString(archive, "app");
        Files.writeString(dbArchive, "db");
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
        values.put("DB_IMAGE", "localhost/demo-db:1.4.0");
        values.put("DB_IMAGE_ID", DB_ID);
        values.put("DB_PLATFORM", "linux/amd64");
        values.put("DB_ARCHIVE", "demo-db-1.4.0.tar");
        values.put("DB_ARCHIVE_SHA256", FileOps.sha256(dbArchive));
        // SBOM: 앱 이미지의 셋과 DB 이미지의 것
        values.put("SKIP_IMAGE_SBOM", "0");
        for (String kind : List.of("BACKEND", "FRONTEND", "IMAGE", "DB_IMAGE")) {
            Path sbom = dir.resolve(Sboms.fileName("demo", "1.4.0", kind));
            Files.writeString(sbom, "{\"components\":[]}");
            values.put("SBOM_" + kind, sbom.getFileName()
                    .toString());
            values.put("SBOM_" + kind + "_SHA256", FileOps.sha256(sbom));
        }
        values.putAll(overrides);
        List<String> lines = new ArrayList<>();
        lines.add("# 기록");
        values.forEach((key, value) -> lines.add(key + "=" + value));
        Files.write(dir.resolve("demo-1.4.0.tar.release"), lines);
        return archive;
    }

    /** KASL 저장소의 루트(권장 인프라의 이미지 목록이 있는 곳). 테스트는 infra/kasl-infra-tools에서 돈다. */
    private static Path repoRoot() {
        for (Path dir = Path.of("")
                .toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.isRegularFile(dir.resolve(ImagesEnv.REPO_PATH))) {
                return dir;
            }
        }
        throw new IllegalStateException("KASL 저장소의 " + ImagesEnv.REPO_PATH + "를 찾지 못했습니다");
    }

    @Nested
    @DisplayName("build 테스트")
    class BuildTest {

        @Test
        @DisplayName("기록 끝에 DB 이미지의 이름·id·CPU 종류·파일·체크섬을 더한다")
        void build_testBuild_appendsDbLines(@TempDir Path root) throws Exception {
            // Given
            createSite(root);
            Run run = createRun(root, createTestBuildEnv());

            // When
            int code = createCommand(createContainers()).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            List<String> lines = Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"));
            assertThat(code).isZero();
            assertThat(lines.subList(lines.size() - 7, lines.size())).containsExactly(
                    "DB_IMAGE=localhost/demo-db:1.4.0", "DB_IMAGE_ID=" + DB_ID, "DB_PLATFORM=linux/amd64",
                    "DB_ARCHIVE=demo-db-1.4.0.tar",
                    "DB_ARCHIVE_SHA256=" + FileOps.sha256(root.resolve("release/demo-db-1.4.0.tar")),
                    // 이미지 SBOM을 건너뛴 테스트(KASL_RELEASE_SKIP_IMAGE_SBOM=1)이라 DB 이미지의 SBOM은 비어 있다
                    "SBOM_DB_IMAGE=", "SBOM_DB_IMAGE_SHA256=");
            assertThat(run.stdout()).contains("DB 이미지 파일을 만들었습니다 (", "  이미지 파일   release/demo-db-1.4.0.tar\n");
        }

        @Test
        @DisplayName("DB 이미지 빌드가 실패하면 같은 종료 코드로 멈추고, 저장소에서 pgaudit 버전이 내려갔을 때 할 일을 알린다")
        void build_dbImageFails_tellsWhatToDo(@TempDir Path root) throws Exception {
            // Given
            createSite(root);
            FakeContainers containers = createContainers();
            containers.dbBuildExitCode = 100;
            Run run = createRun(root, createTestBuildEnv());

            // When & Then
            assertThatThrownBy(() -> createCommand(containers).run(run.context(), List.of("build", "v1.4.0")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(100))
                    .hasMessageContaining("postgresql-18-pgaudit")
                    .hasMessageContaining("새 pgaudit 버전으로 변경한 KASL 버전");
        }

        @Test
        @DisplayName("DB 이미지의 SBOM도 앱 이미지와 같은 고정 trivy 컨테이너로 DB 이미지 파일을 읽어 만든다")
        void build_imageSbom_runsTrivyOnDbArchive(@TempDir Path root) throws Exception {
            // Given
            createSite(root);
            FakeContainers containers = createContainers();
            Map<String, String> env = createTestBuildEnv();
            env.remove("KASL_RELEASE_SKIP_IMAGE_SBOM");
            Run run = createRun(root, env);

            // When
            createCommand(containers).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            Path sbom = root.resolve("release/demo-1.4.0.sbom-db-image.cdx.json");
            assertThat(containers.runs).hasSize(2);
            assertThat(containers.runs.get(1)).contains("--network=none",
                    root.resolve("release/demo-db-1.4.0.tar") + ":/input/image.tar:ro,z");
            assertThat(Files.readAllLines(root.resolve("release/demo-1.4.0.tar.release"))).contains(
                    "SBOM_DB_IMAGE=demo-1.4.0.sbom-db-image.cdx.json", "SBOM_DB_IMAGE_SHA256=" + FileOps.sha256(sbom));
        }

        @Test
        @DisplayName("DB 이미지는 앱 이미지 다음에 캐시 없이 리소스의 Containerfile로 빌드한다(KASL_RELEASE_DB_PLATFORM이 CPU를 바꾼다)")
        void build_testBuild_buildsDbImage(@TempDir Path root) throws Exception {
            // Given
            createSite(root);
            FakeContainers containers = createContainers();
            Map<String, String> env = createTestBuildEnv();
            env.put("KASL_RELEASE_DB_PLATFORM", "linux/arm64");
            Run run = createRun(root, env);

            // When
            createCommand(containers).run(run.context(), List.of("build", "v1.4.0"));

            // Then
            assertThat(containers.builds).hasSize(2);
            assertThat(containers.builds.get(1)).isEqualTo(new FakeContainers.Build("linux/arm64", true, null,
                    "localhost/demo-db:1.4.0", PgauditDbImage.containerfile(), List.of("Containerfile")));
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("두 파일의 체크섬이 맞으면 줄마다 '체크섬 확인'을 찍는다")
        void verify_matching_printsBoth(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Run run = createRun(dir, Map.of());

            // When
            int code = createCommand(createContainers()).run(run.context(), List.of("verify", "demo-1.4.0.tar"));

            // Then
            assertThat(code).isZero();
            assertThat(run.stdout()).isEqualTo("""
                    체크섬 확인: demo-1.4.0.tar
                    체크섬 확인: ./demo-1.4.0.sbom-backend.cdx.json
                    체크섬 확인: ./demo-1.4.0.sbom-frontend.cdx.json
                    체크섬 확인: ./demo-1.4.0.sbom-image.cdx.json
                    체크섬 확인: ./demo-1.4.0.sbom-db-image.cdx.json
                    체크섬 확인: ./demo-db-1.4.0.tar
                    """);
        }

        @Test
        @DisplayName("깨진 DB 이미지 파일은 그 파일 이름으로 거부한다")
        void verify_brokenDb_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            Files.writeString(dir.resolve("demo-db-1.4.0.tar"), "broken");
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> createCommand(createContainers()).run(run.context(),
                    List.of("verify", "demo-1.4.0.tar")))
                    .hasMessage("오류: 파일의 체크섬이 기록과 다릅니다(복사하는 중에 손상되었거나 다른 파일입니다): ./demo-db-1.4.0.tar");
        }

        @Test
        @DisplayName("DB 이미지 파일 이름에 폴더가 섞이면 거부한다")
        void verify_badDbArchive_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of("DB_ARCHIVE", "../demo-db-1.4.0.tar"));
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> createCommand(createContainers()).run(run.context(),
                    List.of("verify", "demo-1.4.0.tar"))).hasMessage(
                            "오류: 기록 파일에 DB 이미지 파일의 이름이 없거나 모양이 틀렸습니다: demo-1.4.0.tar.release");
        }
    }

    @Nested
    @DisplayName("load 테스트")
    class LoadTest {

        @Test
        @DisplayName("깨끗한 릴리스는 두 이미지를 올리고 id를 확인한 뒤 deploy 명령을 알린다")
        void load_cleanRelease_loadsBoth(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            FakeContainers containers = createContainers();
            Run run = createRun(dir, Map.of());

            // When
            int code = createCommand(containers).run(run.context(), List.of("load", "demo-1.4.0.tar"));

            // Then
            assertThat(code).isZero();
            assertThat(containers.loads).containsExactly(dir.resolve("demo-1.4.0.tar"), dir.resolve(
                    "demo-db-1.4.0.tar"));
            assertThat(run.stdout()).contains(
                    "이미지를 불러왔습니다.\n  이미지   localhost/demo:1.4.0\n  id       " + APP_ID
                            + "\n  태그     v1.4.0\n  커밋     c0ffee\n",
                    "DB 이미지를 불러왔습니다.\n  이미지   localhost/demo-db:1.4.0\n  id       " + DB_ID + "\n",
                    "서버가 같은 id인지 다시 확인합니다.\n    ./kasl ops deploy <서버 별칭> localhost/demo:1.4.0\n",
                    "    ./kasl ops deploy <서버 별칭> localhost/demo:1.4.0 --db-image localhost/demo-db:1.4.0\n");
        }

        @Test
        @DisplayName("DB 이미지의 CPU 종류가 앱과 다르면 검사용 릴리스로 거부한다")
        void load_dbPlatform_refuses(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of("DB_PLATFORM", "linux/arm64"));
            FakeContainers containers = createContainers();
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> createCommand(containers).run(run.context(), List.of("load", "demo-1.4.0.tar")))
                    .hasMessage("오류: 검사용으로 만든 릴리스입니다(DB 이미지의 CPU 종류가 앱과 다릅니다). 태그한 커밋에서 건너뛰기 없이 다시 빌드하세요:"
                            + " demo-1.4.0.tar.release");
            assertThat(containers.loads).isEmpty();
        }

        @Test
        @DisplayName("기록의 DB 이미지 이름이 틀리면 아무것도 올리지 않고 멈춘다")
        void load_badDbImage_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of("DB_IMAGE", "docker.io/x/y:1"));
            FakeContainers containers = createContainers();
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> createCommand(containers).run(run.context(), List.of("load", "demo-1.4.0.tar")))
                    .hasMessage("오류: 기록 파일의 DB 이미지 이름이나 id를 읽을 수 없습니다: demo-1.4.0.tar.release");
            assertThat(containers.loads).isEmpty();
        }

        @Test
        @DisplayName("올린 DB 이미지의 id가 기록과 다르면 멈춘다")
        void load_dbIdMismatch_fails(@TempDir Path dir) throws Exception {
            // Given
            createRelease(dir, Map.of());
            FakeContainers containers = createContainers();
            containers.ids.put("localhost/demo-db:1.4.0", "c".repeat(64));
            Run run = createRun(dir, Map.of());

            // When, Then
            assertThatThrownBy(() -> createCommand(containers).run(run.context(), List.of("load", "demo-1.4.0.tar")))
                    .hasMessage("오류: 불러온 DB 이미지의 id가 릴리스 빌드의 기록과 다릅니다: localhost/demo-db:1.4.0 ("
                            + "c".repeat(64) + ", 기록 " + DB_ID + ")");
        }
    }

    @Nested
    @DisplayName("containerfile 테스트")
    class ContainerfileTest {

        @Test
        @DisplayName("pgaudit DB 이미지의 기반은 권장 인프라 images.env의 IMAGE_DB와 같은 다이제스트다")
        void containerfile_base_matchesImagesEnv() {
            // Given
            String listed = ImagesEnv.readRepo(repoRoot())
                    .get("IMAGE_DB");

            // When
            String base = ReleaseResources.baseImage(PgauditDbImage.containerfile());

            // Then
            assertThat(base).isNotNull()
                    .contains("@sha256:")
                    .isEqualTo(listed);
        }

        @Test
        @DisplayName("기반 이미지의 패키지를 모두 묶어 두고 pgaudit만 버전을 적어 더한다(빌드한 날의 PGDG가 PostgreSQL을 말없이 올리지 못한다)")
        void containerfile_install_holdsBaseAndPinsPgaudit() {
            // When
            String containerfile = PgauditDbImage.containerfile();

            // Then
            assertThat(containerfile).contains("dpkg-query -W -f '${Package}\\n' >/tmp/base-packages",
                    "xargs -a /tmp/base-packages apt-mark hold")
                    .containsPattern(
                            "apt-get install -y --no-install-recommends postgresql-18-pgaudit=[0-9][^ ]*-[^ ]+ ")
                    .doesNotContain("hadolint ignore=DL3008")
                    .doesNotContain("--allow-change-held-packages");
        }

        @Test
        @DisplayName("gosu를 지우고 마지막에 postgres(999)로 바꾼다(쓰지 않는 사용자 바꾸기 도구가 릴리스 취약점 검사에 걸리지 않고 root로 시작하지 않는다)")
        void containerfile_gosu_removedAndRunsAs999() {
            // When
            String containerfile = PgauditDbImage.containerfile();
            List<String> instructions = containerfile.lines()
                    .filter(line -> !line.isBlank() && !line.startsWith("#") && !line.startsWith(" "))
                    .toList();

            // Then
            assertThat(containerfile).contains("&& rm -f /usr/local/bin/gosu\n");
            assertThat(instructions).last()
                    .isEqualTo("USER 999:999");
            assertThat(instructions).filteredOn(line -> line.startsWith("USER "))
                    .containsExactly("USER 999:999");
        }
    }
}
