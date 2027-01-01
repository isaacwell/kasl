package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BrowserContainerTest {

    private static Path createFrontend(Path root, String version) throws IOException {
        Path core = root.resolve("frontend/node_modules/playwright-core");
        Files.createDirectories(core);
        Files.writeString(core.resolve("package.json"),
                "{\"name\": \"playwright-core\", \"version\": \"" + version + "\"}",
                StandardCharsets.UTF_8);
        return root.resolve("frontend");
    }

    private static Context createContext(Map<String, String> env) {
        PrintStream sink = new PrintStream(PrintStream.nullOutputStream());
        return new Context(new Workspace(Path.of("."), Workspace.Kind.UNKNOWN), Path.of("."), env, sink, sink,
                new Cleanups());
    }

    @Nested
    @DisplayName("image(Context) 테스트")
    class ImageWithContextTest {

        @Test
        @DisplayName("이미지를 바꾸는 환경 변수가 없으면 개발 이미지 목록의 고정 이미지를 띄운다(화면 E2E)")
        void image_noOverride_pinnedImage() {
            // When
            String image = BrowserContainer.image(createContext(Map.of()));

            // Then
            assertThat(image).isEqualTo(BrowserContainer.image());
        }

        @Test
        @DisplayName("KASL_BROWSERS_IMAGE가 있으면 그 이미지를 띄운다(설명서 PDF의 한글 파생 이미지)")
        void image_override_overrideImage() {
            // When
            String image = BrowserContainer
                    .image(createContext(Map.of("KASL_BROWSERS_IMAGE", "localhost/kasl-dev-manual-browsers:abc")));

            // Then
            assertThat(image).isEqualTo("localhost/kasl-dev-manual-browsers:abc");
        }
    }

    @Nested
    @DisplayName("runArgs 테스트")
    class RunArgsTest {

        @Test
        @DisplayName("서버 포트 하나만 이 PC의 127.0.0.1에 게시하고, 설치된 playwright-core 폴더만 읽기 전용으로 연결한다(node_modules 전체를 보지 않는다)")
        void runArgs_server_publishesLoopbackAndMountsCoreOnly() {
            // Given: podman은 Windows 경로(C:\...)도 그대로 받으므로 이 OS의 경로 문자열을 넘긴다
            Path core = Path.of("/r/frontend/node_modules/playwright-core");

            // When
            List<String> args = BrowserContainer.runArgs("kasl-dev-browsers-1-1", "example.invalid/pw:v1.2.3-noble",
                    core);

            // Then
            assertThat(args).containsExactly("run", "--detach", "--rm", "--name", "kasl-dev-browsers-1-1", "--init",
                    "--ipc=host", "--security-opt", "label=disable", "--user", "pwuser", "--publish", "127.0.0.1::3000",
                    "--env", "WEBKIT_SKIA_ENABLE_CPU_RENDERING=1", "--volume", core + ":/playwright-core:ro",
                    "example.invalid/pw:v1.2.3-noble", "node", "/playwright-core/cli.js", "run-server",
                    "--port",
                    "3000", "--host", "0.0.0.0", "--unsafe");
        }

        @Test
        @DisplayName("run-server에 --unsafe를 준다: 없으면 설정 파일의 firefoxUserPrefs(입력 기록 자동 완성 끄기)가 오류 없이 브라우저에 닿지 않는다")
        void runArgs_server_unsafeSoFirefoxPrefsReachBrowser() {
            // When
            List<String> args = BrowserContainer.runArgs("kasl-dev-browsers-1-1", "example.invalid/pw:v1.2.3-noble",
                    Path.of("/r/frontend/node_modules/playwright-core"));

            // Then
            assertThat(args.subList(args.indexOf("run-server"), args.size())).contains("--unsafe");
        }
        @Test
        @DisplayName("CPU 상한을 주면 --cpus를 소수 둘째 자리로 더하고 나머지 인자는 그대로다")
        void runArgs_cpuLimit_addsCpus() {
            // Given
            Path core = Path.of("/r/frontend/node_modules/playwright-core");

            // When
            List<String> limited = BrowserContainer.runArgs("kasl-dev-browsers-1-1", "example.invalid/pw:v1.2.3-noble",
                    core, 3.6);
            List<String> plain = BrowserContainer.runArgs("kasl-dev-browsers-1-1", "example.invalid/pw:v1.2.3-noble",
                    core);

            // Then
            assertThat(limited).contains("--cpus=3.60");
            assertThat(limited.stream()
                    .filter(arg -> !arg.equals("--cpus=3.60"))
                    .toList()).isEqualTo(plain);
            assertThat(limited.indexOf("--cpus=3.60")).isLessThan(limited.indexOf("example.invalid/pw:v1.2.3-noble"));
            assertThat(plain).noneMatch(arg -> arg.startsWith("--cpus"));
        }
    }

    @Nested
    @DisplayName("webkitCheckArgs 테스트")
    class WebkitCheckArgsTest {

        @Test
        @DisplayName("컨테이너 안 WPE WebKit 라이브러리에서 CPU 그리기 환경 변수의 이름을 찾는다(이름이 바뀌면 효과만 조용히 사라지므로)")
        void webkitCheckArgs_container_grepsWebkitLibraryForEnvName() {
            // When
            List<String> args = BrowserContainer.webkitCheckArgs("kasl-dev-browsers-1-1");

            // Then
            assertThat(args).containsExactly("exec", "kasl-dev-browsers-1-1", "sh", "-c",
                    "grep -qaF WEBKIT_SKIA_ENABLE_CPU_RENDERING /ms-playwright/webkit-*/minibrowser-wpe/lib/libWPEWebKit-*.so*");
        }
    }

    @Nested
    @DisplayName("webkitCheckProblem 테스트")
    class WebkitCheckProblemTest {

        @Test
        @DisplayName("종료 코드 0이면 라이브러리에 이름이 있어 문제가 없다")
        void webkitCheckProblem_found_null() {
            // When / Then
            assertThat(BrowserContainer.webkitCheckProblem(0, "")).isNull();
        }

        @Test
        @DisplayName("grep이 1로 끝나면 라이브러리에 변수 이름이 없다고 알리고 고칠 곳을 가리킨다")
        void webkitCheckProblem_grepNoMatch_nameMissing() {
            // When
            String problem = BrowserContainer.webkitCheckProblem(1, "");

            // Then
            assertThat(problem).contains("WEBKIT_SKIA_ENABLE_CPU_RENDERING의 이름이 없습니다", "BrowserContainer를 수정하세요")
                    .doesNotContain("확인하지 못했습니다");
        }

        @Test
        @DisplayName("grep이 2로 끝나면(라이브러리 경로가 바뀌어 파일이 없음) 이름이 없다고 하지 않고 확인하지 못했다고 종료 코드·출력과 함께 알린다")
        void webkitCheckProblem_grepError_unchecked() {
            // When
            String problem = BrowserContainer.webkitCheckProblem(2,
                    "grep: /ms-playwright/webkit-*/minibrowser-wpe/lib/libWPEWebKit-*.so*: No such file or directory\n");

            // Then
            assertThat(problem).contains("확인하지 못했습니다(종료 코드 2)", "No such file or directory")
                    .doesNotContain("이름이 없습니다");
        }

        @Test
        @DisplayName("podman exec가 125·126·127로 끝나면(컨테이너가 멈췄거나 실행 오류) 확인하지 못했다고 종료 코드와 함께 알린다")
        void webkitCheckProblem_execError_unchecked() {
            // When / Then
            for (int code : new int[]{125, 126, 127}) {
                assertThat(BrowserContainer.webkitCheckProblem(code, "Error: no container with name or ID"))
                        .contains("확인하지 못했습니다(종료 코드 " + code + ")", "no container with name or ID");
            }
        }

        @Test
        @DisplayName("출력이 비어 있으면 끝에 출력을 붙이지 않는다")
        void webkitCheckProblem_blankOutput_noTrailingDetail() {
            // When
            String problem = BrowserContainer.webkitCheckProblem(125, "  \n");

            // Then
            assertThat(problem).endsWith("\"브라우저 컨테이너\")");
        }
    }

    @Nested
    @DisplayName("imageVersion 테스트")
    class ImageVersionTest {

        @Test
        @DisplayName("태그의 v<버전>-에서 Playwright 버전을 읽고, 없으면 null이다")
        void imageVersion_tags_versionOrNull() {
            // When / Then
            assertThat(BrowserContainer.imageVersion("mcr.microsoft.com/playwright:v1.65.1-noble@sha256:ab"))
                    .isEqualTo("1.65.1");
            assertThat(BrowserContainer.imageVersion("mcr.microsoft.com/playwright:latest")).isNull();
        }

        @Test
        @DisplayName("개발 이미지 목록의 브라우저 이미지는 다이제스트로 고정돼 있고 버전을 읽을 수 있다")
        void version_bundled_readable() {
            // When / Then
            assertThat(BrowserContainer.image()).contains("@sha256:");
            assertThat(BrowserContainer.version()).matches("[0-9]+\\.[0-9]+\\.[0-9]+");
        }
    }

    @Nested
    @DisplayName("versionProblem 테스트")
    class VersionProblemTest {

        @Test
        @DisplayName("설치된 Playwright가 이미지의 버전과 같으면 문제가 없다")
        void versionProblem_sameVersion_null(@TempDir Path root) throws IOException {
            // Given
            Path frontend = createFrontend(root, BrowserContainer.version());

            // When / Then
            assertThat(BrowserContainer.versionProblem(frontend, "frontend")).isNull();
        }

        @Test
        @DisplayName("버전이 다르면 두 버전과 맞추는 법을 알린다")
        void versionProblem_otherVersion_bothVersions(@TempDir Path root) throws IOException {
            // Given
            Path frontend = createFrontend(root, "0.0.1");

            // When
            String problem = BrowserContainer.versionProblem(frontend, "frontend");

            // Then
            assertThat(problem).contains("(0.0.1)", "(" + BrowserContainer.version() + ")");
        }

        @Test
        @DisplayName("Playwright가 설치되지 않았으면 node_modules를 지우고 다시 실행하라고 알리고, npm 명령을 직접 치라고 안내하지 않는다")
        void versionProblem_notInstalled_reinstallAdvice(@TempDir Path root) {
            // When
            String problem = BrowserContainer.versionProblem(root.resolve("frontend"), "frontend");

            // Then
            assertThat(problem).contains("frontend/node_modules 폴더를 삭제한 뒤")
                    .doesNotContain("npm ci");
        }
    }

    @Nested
    @DisplayName("removeOrphans 테스트")
    class RemoveOrphansTest {

        private static final Instant CREATED = Instant.ofEpochSecond(1_797_411_940L);

        private final List<List<String>> calls = new ArrayList<>();
        private final Map<Long, BrowserContainer.LiveProcess> table = new HashMap<>();
        private final ByteArrayOutputStream outBytes = new ByteArrayOutputStream();
        private final ByteArrayOutputStream errBytes = new ByteArrayOutputStream();

        private List<String> sweep(ProcResult listed, int removeExit) {
            PrintStream out = new PrintStream(outBytes, true, StandardCharsets.UTF_8);
            PrintStream err = new PrintStream(errBytes, true, StandardCharsets.UTF_8);
            return BrowserContainer.removeOrphans(args -> {
                calls.add(args);
                if (args.getFirst()
                        .equals("ps")) {
                    return listed;
                }
                return new ProcResult("podman rm", removeExit, "", removeExit == 0 ? "" : "Error: boom", false);
            }, table::get, out, err);
        }

        private static ProcResult listing(String stdout) {
            return new ProcResult("podman ps", 0, stdout, "", false);
        }

        private List<String> removedNames() {
            return calls.stream()
                    .filter(args -> args.getFirst()
                            .equals("rm"))
                    .map(List::getLast)
                    .toList();
        }

        @Test
        @DisplayName("목록은 접두어로 거르고 이름과 만든 시각(유닉스 초)을 읽는다")
        void listArgs_prefixFilterAndCreated() {
            assertThat(BrowserContainer.listArgs()).containsExactly("ps", "--all", "--filter",
                    "name=^kasl-dev-browsers-", "--format", "{{.Names}} {{.Created.Unix}}");
        }

        @Test
        @DisplayName("주인 프로세스가 살아 있으면 지우지 않는다")
        void removeOrphans_alivePid_kept() {
            // Given
            table.put(101L, new BrowserContainer.LiveProcess(CREATED.minusSeconds(5)));

            // When
            List<String> removed = sweep(listing("kasl-dev-browsers-101-1 " + CREATED.getEpochSecond()), 0);

            // Then
            assertThat(removed).isEmpty();
            assertThat(removedNames()).isEmpty();
        }

        @Test
        @DisplayName("주인 프로세스가 없으면 그 이름 그대로 지우고 한 줄을 찍는다")
        void removeOrphans_deadPid_removed() {
            // Given
            table.put(101L, new BrowserContainer.LiveProcess(CREATED.minusSeconds(5)));

            // When
            List<String> removed = sweep(listing("kasl-dev-browsers-101-1 " + CREATED.getEpochSecond()
                    + "\nkasl-dev-browsers-202-3 " + CREATED.getEpochSecond() + "\n"), 0);

            // Then
            assertThat(removed).containsExactly("kasl-dev-browsers-202-3");
            assertThat(calls).contains(List.of("rm", "--force", "--ignore", "kasl-dev-browsers-202-3"));
            assertThat(outBytes.toString(StandardCharsets.UTF_8)
                    .replace(System.lineSeparator(), "\n"))
                    .isEqualTo("주인 프로세스(pid 202)가 없어 남은 브라우저 컨테이너를 삭제했습니다: kasl-dev-browsers-202-3\n");
        }

        @Test
        @DisplayName("살아 있는 pid라도 컨테이너를 만든 뒤에 시작한 프로세스면(pid 재사용) 지운다")
        void removeOrphans_pidReused_removed() {
            // Given
            table.put(303L, new BrowserContainer.LiveProcess(CREATED.plus(Duration.ofHours(2))));

            // When
            List<String> removed = sweep(listing("kasl-dev-browsers-303-1 " + CREATED.getEpochSecond()), 0);

            // Then
            assertThat(removed).containsExactly("kasl-dev-browsers-303-1");
        }

        @Test
        @DisplayName("시작 시각이 만든 시각과 여유(초 단위 잘림, podman machine의 시계) 안이면 주인으로 보고 지우지 않는다")
        void removeOrphans_startedWithinMargin_kept() {
            // Given
            table.put(303L, new BrowserContainer.LiveProcess(CREATED.plusSeconds(30)));

            // When
            List<String> removed = sweep(listing("kasl-dev-browsers-303-1 " + CREATED.getEpochSecond()), 0);

            // Then
            assertThat(removed).isEmpty();
        }

        @Test
        @DisplayName("시작 시각이나 만든 시각을 모르면 살아 있는 프로세스의 것으로 보고 지우지 않는다")
        void removeOrphans_unknownTimes_kept() {
            // Given
            table.put(404L, new BrowserContainer.LiveProcess(null));
            table.put(505L, new BrowserContainer.LiveProcess(CREATED.plus(Duration.ofHours(2))));

            // When
            List<String> removed = sweep(listing("kasl-dev-browsers-404-1 " + CREATED.getEpochSecond()
                    + "\nkasl-dev-browsers-505-1 <no value>\nkasl-dev-browsers-505-2"), 0);

            // Then
            assertThat(removed).isEmpty();
        }

        @Test
        @DisplayName("모양이 다른 이름은 주인이 없어 보여도 건드리지 않는다")
        void removeOrphans_malformedNames_ignored() {
            // When
            List<String> removed = sweep(listing("""
                    kasl-dev-browsers-x-1 1
                    kasl-dev-browsers-12 1
                    kasl-dev-browsers-12-1-extra 1
                    kasl-dev-browsers--1 1
                    kasl-dev-browsers-99999999999999999999-1 1
                    demoe2e-abc-db 1
                    my-kasl-dev-browsers-12-1 1

                    """), 0);

            // Then
            assertThat(removed).isEmpty();
            assertThat(removedNames()).isEmpty();
        }

        @Test
        @DisplayName("목록을 읽지 못하면 알리고 아무것도 지우지 않는다(멈추지 않는다)")
        void removeOrphans_listFails_warnsAndContinues() {
            // When
            List<String> removed = sweep(new ProcResult("podman ps", 125, "", "Error: cannot connect\n", false), 0);

            // Then
            assertThat(removed).isEmpty();
            assertThat(errBytes.toString(StandardCharsets.UTF_8)).contains("목록을 읽지 못해", "cannot connect");
        }

        @Test
        @DisplayName("컨테이너 도구를 돌리지 못해도(예외) 알리고 이어 간다")
        void removeOrphans_toolThrows_warnsAndContinues() {
            // When
            List<String> removed = BrowserContainer.removeOrphans(args -> {
                throw new IllegalStateException("podman 없음");
            }, pid -> null, new PrintStream(outBytes, true, StandardCharsets.UTF_8),
                    new PrintStream(errBytes, true, StandardCharsets.UTF_8));

            // Then
            assertThat(removed).isEmpty();
            assertThat(errBytes.toString(StandardCharsets.UTF_8)).contains("podman 없음");
        }

        @Test
        @DisplayName("하나를 지우지 못해도 알리고 나머지를 이어 지운다")
        void removeOrphans_removeFails_continues() {
            // When
            List<String> removed = sweep(listing("kasl-dev-browsers-1-1 1\nkasl-dev-browsers-2-1 1"), 1);

            // Then
            assertThat(removed).isEmpty();
            assertThat(removedNames()).containsExactly("kasl-dev-browsers-1-1", "kasl-dev-browsers-2-1");
            assertThat(errBytes.toString(StandardCharsets.UTF_8)).contains("kasl-dev-browsers-1-1",
                    "kasl-dev-browsers-2-1",
                    "boom");
        }
    }
}
