package dev.isaacwell.kasl.devtools.site.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.GradleProperties;
import dev.isaacwell.kasl.devtools.core.KaslVersion;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.site.SiteFixture;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class SyncCommandTest {

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("새로 만든 사이트는 --check를 통과한다(0)")
        void run_freshSite_checkPasses(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new SyncCommand().run(SiteFixture.createContext(root, out), List.of("--check"));

            // Then
            assertThat(code).as(out.toString(StandardCharsets.UTF_8))
                    .isZero();
        }

        @Test
        @DisplayName("KASL이 관리하는 파일이 다르거나 없거나 npm 버전이 다르면 --check가 1과 upgrade 안내를 내고, upgrade가 고친 뒤에는 통과한다")
        void run_drift_checkFailsThenSyncFixes(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Files.writeString(root.resolve(".forgejo/workflows/ci.yml"), "# 고친 CI\n");
            Files.delete(root.resolve(".claude/kasl/KASL.md"));
            Path packageJson = root.resolve("frontend/package.json");
            Files.writeString(packageJson, Files.readString(packageJson)
                    .replace("\"vite\": \"", "\"vite\": \"0.0.1-old-")
                    .replace("\"react\": \"", "\"react\": \"0.0.1-old-"));
            ByteArrayOutputStream checkOut = new ByteArrayOutputStream();
            ByteArrayOutputStream syncOut = new ByteArrayOutputStream();
            ByteArrayOutputStream againOut = new ByteArrayOutputStream();

            // When
            int check = new SyncCommand().run(SiteFixture.createContext(root, checkOut), List.of("--check"));
            int sync = new SyncCommand().run(SiteFixture.createContext(root, syncOut), List.of());
            int again = new SyncCommand().run(SiteFixture.createContext(root, againOut), List.of("--check"));

            // Then
            assertThat(check).isEqualTo(1);
            assertThat(checkOut.toString(StandardCharsets.UTF_8)).contains(".forgejo/workflows/ci.yml",
                    ".claude/kasl/KASL.md", "devDependencies.vite", "dependencies.react", "./kasl upgrade");
            assertThat(sync).isZero();
            assertThat(again).as(againOut.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(root.resolve(".forgejo/workflows/ci.yml"))).startsWith("# kasl-managed ");
        }

        @Test
        @DisplayName("KASL 문서 사본(.claude/kasl/docs/)이 원본과 다르거나 원본에 없는 파일이 있으면 --check가 1로 알리고, upgrade가 원본으로 맞추고 남은 파일을 지운다")
        void run_managedDocsDrift_checkFailsThenSyncFixes(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path post = root.resolve(".claude/kasl/docs/recipes/post.md");
            Files.writeString(post, "# 고친 레시피\n");
            Path stale = root.resolve(".claude/kasl/docs/recipes/removed.md");
            Files.writeString(stale, "# 옛 버전에만 있던 문서\n");
            Path staleFolder = root.resolve(".claude/kasl/docs/old-section/deep");
            Files.createDirectories(staleFolder);
            Files.writeString(staleFolder.resolve("a.md"), "# 옛 절\n");
            ByteArrayOutputStream checkOut = new ByteArrayOutputStream();
            ByteArrayOutputStream syncOut = new ByteArrayOutputStream();
            ByteArrayOutputStream againOut = new ByteArrayOutputStream();

            // When
            int check = new SyncCommand().run(SiteFixture.createContext(root, checkOut), List.of("--check"));
            int sync = new SyncCommand().run(SiteFixture.createContext(root, syncOut), List.of());
            int again = new SyncCommand().run(SiteFixture.createContext(root, againOut), List.of("--check"));

            // Then
            assertThat(check).isEqualTo(1);
            assertThat(checkOut.toString(StandardCharsets.UTF_8)).contains(".claude/kasl/docs/recipes/post.md",
                    ".claude/kasl/docs/recipes/removed.md (이 버전의 원본에 없는 파일)");
            assertThat(sync).isZero();
            assertThat(syncOut.toString(StandardCharsets.UTF_8)).contains(
                    "이 버전의 원본에 없는 KASL 문서의 사본을 삭제했습니다: .claude/kasl/docs/recipes/removed.md");
            assertThat(again).as(againOut.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(stale).doesNotExist();
            assertThat(root.resolve(".claude/kasl/docs/old-section")).doesNotExist();
            assertThat(root.resolve(".claude/kasl/docs/recipes")).isDirectory();
            assertThat(Files.readString(post)).startsWith("<!-- kasl-managed ");
        }

        @Test
        @DisplayName("POSIX에서 실행 스크립트(kasl)의 실행 비트가 빠지면 --check가 1로 알리고, sync가 실행 비트를 되돌린다")
        void run_missingExecutableBit_checkFailsThenSyncFixes(@TempDir Path dir) throws Exception {
            // Given
            assumeTrue(Os.isPosix(), "실행 비트는 POSIX 파일 시스템에만 있습니다");
            Path root = SiteFixture.createSite(dir);
            Path kasl = root.resolve("kasl");
            Files.setPosixFilePermissions(kasl, PosixFilePermissions.fromString("rw-r--r--"));
            ByteArrayOutputStream checkOut = new ByteArrayOutputStream();
            ByteArrayOutputStream syncOut = new ByteArrayOutputStream();

            // When
            int check = new SyncCommand().run(SiteFixture.createContext(root, checkOut), List.of("--check"));
            int sync = new SyncCommand().run(SiteFixture.createContext(root, syncOut), List.of());

            // Then
            assertThat(check).isEqualTo(1);
            assertThat(checkOut.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n")).contains("  kasl\n");
            assertThat(sync).isZero();
            assertThat(Files.getPosixFilePermissions(kasl)).contains(PosixFilePermission.OWNER_EXECUTE,
                    PosixFilePermission.OWNER_READ);
        }

        @Test
        @DisplayName("고친 실행 스크립트(kasl, kasl.cmd)를 원본으로 바꾸고, kasl.cmd는 CRLF이며 임시 파일과 권한 변화가 남지 않는다")
        void run_editedLaunchers_replacedAtomically(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Files.writeString(root.resolve("kasl"), "#!/bin/sh\necho 고친 것\n");
            Files.writeString(root.resolve("kasl.cmd"), "@echo off\r\necho edited\r\n");
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new SyncCommand().run(SiteFixture.createContext(root, out), List.of());

            // Then
            assertThat(code).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n")).contains("KASL이 관리하는 파일을 덮어썼습니다: kasl\n",
                            "KASL이 관리하는 파일을 덮어썼습니다: kasl.cmd\n");
            assertThat(Files.readString(root.resolve("kasl"))).contains("exec \"$root/build/kasl-dev/bin/kasl-dev\"");
            String cmd = Files.readString(root.resolve("kasl.cmd"));
            assertThat(cmd).contains(
                    "call \"%KASL_DEV_ROOT%\\build\\kasl-dev\\bin\\kasl-dev.bat\" %* & call exit /b %%ERRORLEVEL%%\r\n")
                    .doesNotContain("\r\r")
                    .doesNotContainPattern("[^\r]\n");
            try (Stream<Path> files = Files.list(root)) {
                assertThat(files.map(path -> path.getFileName()
                        .toString())).noneMatch(name -> name.endsWith(".tmp"));
            }
            if (Os.isPosix()) {
                assertThat(Files.getPosixFilePermissions(root.resolve("kasl.cmd"))).contains(
                        PosixFilePermission.GROUP_READ, PosixFilePermission.OTHERS_READ);
                assertThat(Files.getPosixFilePermissions(root.resolve("kasl"))).contains(
                        PosixFilePermission.OWNER_EXECUTE);
            }
        }

        @Test
        @DisplayName("CRLF로 받은 KASL이 관리하는 파일도 같게 본다")
        void run_crlfCopy_same(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir);
            Path renovate = root.resolve("renovate.json");
            Files.writeString(renovate, Files.readString(renovate)
                    .replace("\n", "\r\n"));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            int code = new SyncCommand().run(SiteFixture.createContext(root, out), List.of("--check"));

            // Then
            assertThat(code).isZero();
        }

        @Test
        @DisplayName("사이트 저장소가 아니면(kaslVersion 없음) 1, 모르는 인자는 사용법 오류(2)이고 '모르는 명령'이라 찍지 않는다")
        void run_errors(@TempDir Path dir) {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When, Then
            assertThatThrownBy(() -> new SyncCommand().run(SiteFixture.createContext(dir, out), List.of("--check")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(1));
            assertThatThrownBy(() -> new SyncCommand().run(SiteFixture.createContext(dir, out), List.of("--bogus")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(2);
                        assertThat(e.getMessage()).doesNotContain("모르는 명령");
                    });
        }
    }

    @Nested
    @DisplayName("kaslCi 테스트")
    class CiTest {

        private static int run(Path root, ByteArrayOutputStream out, List<String> args) throws Exception {
            return new SyncCommand().run(SiteFixture.createContext(root, out), args);
        }

        @Test
        @DisplayName("kaslCi를 github에서 forgejo로 바꾸면 --check가 1로 알리고, upgrade가 forgejo 파일을 만들고 github 파일과 빈 폴더를 지운다")
        void run_githubToForgejo_switchesFiles(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir, "kr.or.church", "github");
            GradleProperties.set(root.resolve("gradle.properties"), "kaslCi", "forgejo");
            ByteArrayOutputStream checkOut = new ByteArrayOutputStream();
            ByteArrayOutputStream syncOut = new ByteArrayOutputStream();
            ByteArrayOutputStream againOut = new ByteArrayOutputStream();

            // When
            int check = run(root, checkOut, List.of("--check"));
            int sync = run(root, syncOut, List.of());
            int again = run(root, againOut, List.of("--check"));

            // Then
            assertThat(check).isEqualTo(1);
            assertThat(checkOut.toString(StandardCharsets.UTF_8)).contains(".forgejo/workflows/ci.yml",
                    ".forgejo/actionlint.yaml",
                    ".github/workflows/ci.yml (kaslCi=forgejo과 맞지 않는 KASL CI 파일)", "./kasl upgrade");
            assertThat(sync).isZero();
            assertThat(syncOut.toString(StandardCharsets.UTF_8)).contains(
                    "kaslCi=forgejo과 맞지 않는 KASL CI 파일을 삭제했습니다: .github/workflows/ci.yml");
            assertThat(again).as(againOut.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(root.resolve(".github")).doesNotExist();
            assertThat(Files.readString(root.resolve(".forgejo/workflows/ci.yml"))).startsWith("# kasl-managed ");
            assertThat(Files.readString(root.resolve(".forgejo/actionlint.yaml"))).startsWith("# kasl-managed ");
        }

        @Test
        @DisplayName("none으로 바꾸면 KASL CI 파일만 지우고 사이트가 같은 폴더에 둔 파일과 그 폴더는 남긴다")
        void run_forgejoToNone_keepsSiteFiles(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir, "kr.or.church", "forgejo");
            Path own = root.resolve(".forgejo/workflows/nightly.yml");
            Files.writeString(own, "name: nightly\n");
            GradleProperties.set(root.resolve("gradle.properties"), "kaslCi", "none");
            ByteArrayOutputStream syncOut = new ByteArrayOutputStream();
            ByteArrayOutputStream againOut = new ByteArrayOutputStream();

            // When
            int sync = run(root, syncOut, List.of());
            int again = run(root, againOut, List.of("--check"));

            // Then
            assertThat(sync).as(syncOut.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(again).as(againOut.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(root.resolve(".forgejo/workflows/ci.yml")).doesNotExist();
            assertThat(root.resolve(".forgejo/actionlint.yaml")).doesNotExist();
            assertThat(Files.readString(own)).isEqualTo("name: nightly\n");
        }

        @Test
        @DisplayName("표시가 없는 같은 이름의 파일은 사이트가 직접 쓴 것이라 --check가 통과하고 upgrade가 지우지 않는다")
        void run_noneWithOwnWorkflow_keepsUnmarkedFile(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir, "kr.or.church", "none");
            Path own = root.resolve(".github/workflows/ci.yml");
            Files.createDirectories(own.getParent());
            Files.writeString(own, "name: 우리 CI\r\n");
            ByteArrayOutputStream checkOut = new ByteArrayOutputStream();
            ByteArrayOutputStream syncOut = new ByteArrayOutputStream();

            // When
            int check = run(root, checkOut, List.of("--check"));
            int sync = run(root, syncOut, List.of());

            // Then
            assertThat(check).as(checkOut.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(sync).isZero();
            assertThat(Files.readString(own)).isEqualTo("name: 우리 CI\r\n");
            assertThat(root.resolve(".forgejo")).doesNotExist();
        }

        @Test
        @DisplayName("kaslCi가 없거나 모르는 값이면 세 값을 안내하는 사용법 오류(2)로 멈추고 아무것도 바꾸지 않는다")
        void run_missingOrUnknownCi_usage(@TempDir Path dir) throws Exception {
            // Given
            Path root = SiteFixture.createSite(dir, "kr.or.church", "github");
            Path properties = root.resolve("gradle.properties");
            String original = Files.readString(properties);
            Files.writeString(properties, original.replace("kaslCi=github", ""));
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When, Then
            assertThatThrownBy(() -> run(root, out, List.of("--check")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(2);
                        assertThat(e.getMessage()).contains("gradle.properties에 kaslCi가 없습니다", "github(GitHub Actions)",
                                "forgejo(Forgejo Actions)", "none(KASL이 CI 파일을 만들지 않음)");
                    });
            Files.writeString(properties, original.replace("kaslCi=github", "kaslCi=gitlab"));
            assertThatThrownBy(() -> run(root, out, List.of()))
                    .isInstanceOfSatisfying(DevToolException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(2);
                        assertThat(e.getMessage()).contains("kaslCi=gitlab는 모르는 값입니다");
                    });
            assertThat(root.resolve(".github/workflows/ci.yml")).exists();
        }
    }

    @Nested
    @DisplayName("ManagedNpmVersions.apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("KASL 패키지 파일(file:)이면 파일 이름의 버전만 바꾸고, 사이트가 더한 항목은 그대로 둔다")
        void apply_filePackagesAndSiteAdditions() throws IOException {
            // Given
            String version = KaslVersion.current();
            ObjectNode site = (ObjectNode) JsonMapper.builder()
                    .build()
                    .readTree(
                            """
                                    {"name":"x","dependencies":{"@isaacwell/kasl":"file:C:/npm/isaacwell-kasl-0.0.1-rc.1.tgz",
                                    "left-pad":"1.0.0"},"devDependencies":{"@isaacwell/kasl-config":"file:/n/isaacwell-kasl-config-0.0.1.tgz"}}
                                    """);

            // When
            List<String> changes = ManagedNpmVersions.apply(site, ManagedNpmVersions.template(version), version);

            // Then
            assertThat(changes).isNotEmpty();
            assertThat(site.get("dependencies")
                    .get("@isaacwell/kasl")
                    .asString()).isEqualTo("file:C:/npm/isaacwell-kasl-" + version + ".tgz");
            assertThat(site.get("devDependencies")
                    .get("@isaacwell/kasl-config")
                    .asString()).isEqualTo("file:/n/isaacwell-kasl-config-" + version + ".tgz");
            assertThat(site.get("dependencies")
                    .get("left-pad")
                    .asString()).isEqualTo("1.0.0");
            assertThat(site.get("dependencies")
                    .has("react")).isTrue();
            assertThat(site.get("name")
                    .asString()).isEqualTo("x");
        }

        @Test
        @DisplayName("고친 package.json은 JSON.stringify(값, null, 2) 모양이다")
        void write_jsonStringifyShape() {
            // Given
            ObjectNode node = (ObjectNode) JsonMapper.builder()
                    .build()
                    .readTree("{\"a\":{},\"b\":[],\"c\":[1,\"x\"],\"d\":{\"e\":\"줄\\n\\\"따옴\\\"\"},\"f\":true}");

            // When
            String text = JsonText.write(node);

            // Then
            assertThat(text).isEqualTo("""
                    {
                      "a": {},
                      "b": [],
                      "c": [
                        1,
                        "x"
                      ],
                      "d": {
                        "e": "줄\\n\\"따옴\\""
                      },
                      "f": true
                    }
                    """);
        }
    }
}
