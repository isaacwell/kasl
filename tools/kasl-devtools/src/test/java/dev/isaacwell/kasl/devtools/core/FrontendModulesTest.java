package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 프론트 의존성 자동 설치({@link FrontendModules}). 실제 npm 대신 받은 명령을 기록한다.
 */
class FrontendModulesTest {

    /** 받은 명령을 "폴더: 명령" 형식으로 적고 정한 종료 코드를 낸다. */
    private static final class Recorder implements FrontendModules.Installer {

        private final Path root;
        private final int exitCode;
        private final List<String> lines = new ArrayList<>();

        Recorder(Path root, int exitCode) {
            this.root = root;
            this.exitCode = exitCode;
        }

        @Override
        public int run(List<String> command, Path dir) {
            lines.add(root.relativize(dir)
                    .toString()
                    .replace('\\', '/') + ": " + String.join(" ", command));
            return exitCode;
        }
    }

    @Nested
    @DisplayName("ensure 테스트")
    class EnsureTest {

        @Test
        @DisplayName("node_modules가 없으면 한 줄로 알리고 그 폴더에서 npm ci --ignore-scripts를 실행한다")
        void ensure_missing_installs(@TempDir Path root) throws IOException {
            // Given
            Path frontend = Files.createDirectories(root.resolve("frontend"));
            Recorder recorder = new Recorder(root, Exit.OK);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();

            // When
            int exit = FrontendModules.ensure(root, frontend, new PrintStream(bytes, true, StandardCharsets.UTF_8),
                    "npm.cmd", recorder);

            // Then
            assertThat(exit).isEqualTo(Exit.OK);
            assertThat(recorder.lines).containsExactly("frontend: npm.cmd ci --ignore-scripts");
            assertThat(bytes.toString(StandardCharsets.UTF_8)).contains(
                    "frontend/node_modules가 없어 npm ci를 먼저 실행합니다");
        }

        @Test
        @DisplayName("node_modules가 있으면 설치를 부르지 않고 아무것도 알리지 않는다")
        void ensure_present_skips(@TempDir Path root) throws IOException {
            // Given
            Path frontend = root.resolve("frontend");
            Files.createDirectories(frontend.resolve("node_modules"));
            Recorder recorder = new Recorder(root, Exit.OK);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();

            // When
            int exit = FrontendModules.ensure(root, frontend, new PrintStream(bytes, true, StandardCharsets.UTF_8),
                    "npm", recorder);

            // Then
            assertThat(exit).isEqualTo(Exit.OK);
            assertThat(recorder.lines).isEmpty();
            assertThat(bytes.size()).isZero();
        }

        @Test
        @DisplayName("패키지가 늘어난 잠금 파일을 받으면 알리고 한 번만 다시 설치한다")
        void ensure_lockChanged_reinstallsOnce(@TempDir Path root) throws IOException {
            // Given
            Path frontend = Files.createDirectories(root.resolve("frontend"));
            Files.writeString(frontend.resolve("package-lock.json"), "{\"packages\":{}}");
            List<String> installs = new ArrayList<>();
            FrontendModules.Installer npm = (command, dir) -> {
                installs.add(String.join(" ", command));
                try {
                    Files.createDirectories(dir.resolve("node_modules"));
                    Files.copy(dir.resolve("package-lock.json"), dir.resolve("node_modules/.package-lock.json"),
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                return Exit.OK;
            };
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
            FrontendModules.ensure(root, frontend, out, "npm", npm);
            Files.writeString(frontend.resolve("package-lock.json"),
                    "{\"packages\":{\"node_modules/lucide-react\":{\"version\":\"1.0.0\"}}}");
            bytes.reset();

            // When
            FrontendModules.ensure(root, frontend, out, "npm", npm);
            FrontendModules.ensure(root, frontend, out, "npm", npm);

            // Then
            assertThat(installs).hasSize(2);
            assertThat(bytes.toString(StandardCharsets.UTF_8)).containsOnlyOnce(
                    "frontend/node_modules가 package-lock.json과 달라 npm ci로 다시 설치합니다");
        }

        @Test
        @DisplayName("설치가 실패하면 그 종료 코드를 돌려준다")
        void ensure_installFails_returnsCode(@TempDir Path root) throws IOException {
            // Given
            Path frontend = Files.createDirectories(root.resolve("frontend"));
            Recorder recorder = new Recorder(root, 3);

            // When
            int exit = FrontendModules.ensure(root, frontend, new PrintStream(new ByteArrayOutputStream(), true,
                    StandardCharsets.UTF_8), "npm", recorder);

            // Then
            assertThat(exit).isEqualTo(3);
        }
    }

    @Nested
    @DisplayName("notice 테스트")
    class NoticeTest {

        @Test
        @DisplayName("루트에서 본 상대 경로를 /로 적는다")
        void notice_relativePath(@TempDir Path root) {
            // When
            String notice = FrontendModules.notice(root, root.resolve("examples/demo-site/frontend"),
                    InstalledModules.State.MISSING);

            // Then
            assertThat(notice).isEqualTo("examples/demo-site/frontend/node_modules가 없어 npm ci를 먼저 실행합니다");
        }
    }
}
