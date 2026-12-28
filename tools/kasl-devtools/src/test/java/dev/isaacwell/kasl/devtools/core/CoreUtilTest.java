package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assumptions.assumeThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 공통 부품 중 하위 프로세스를 띄우지 않는 것. */
class CoreUtilTest {

    @Nested
    @DisplayName("Skips.collect 테스트")
    class SkipsCollectTest {

        @Test
        @DisplayName("SKIPPED: 줄만 골라 머리를 떼고 중복 없이 정렬한다")
        void collect_mixedLog_returnsSortedUniqueReasons() {
            // Given
            List<String> log = List.of("== 시작", "SKIPPED: squawk: 없다", "SKIPPED: gitleaks: 없다\r",
                    "  SKIPPED: 앞에 빈칸: 무시", "SKIPPED: squawk: 없다");

            // When
            List<String> skips = Skips.collect(log);

            // Then
            assertThat(skips).containsExactly("gitleaks: 없다", "squawk: 없다");
        }

        @Test
        @DisplayName("줄 형식은 'SKIPPED: <검사>: <이유>'다")
        void line_checkAndReason_joinsWithPrefix() {
            // Given
            String check = "Quadlet dry-run";

            // When
            String line = Skips.line(check, "생성기 없음");

            // Then
            assertThat(line).isEqualTo("SKIPPED: Quadlet dry-run: 생성기 없음");
        }
    }

    @Nested
    @DisplayName("EnvFile.parse 테스트")
    class EnvFileParseTest {

        @Test
        @DisplayName("같은 키가 여럿이면 첫 값을 따옴표·빈칸 그대로 읽고 주석과 CR을 무시한다")
        void parse_variousLines_readsLikeSed() {
            // Given
            String text = "# 주석\nSITE=demo\r\nEMPTY=\nQUOTED=\"a b\" \nSITE=second\n=bad\nno-equals\n";

            // When
            EnvFile file = EnvFile.parse(Path.of("x.env"), text);

            // Then
            assertThat(file.asMap()).containsExactly(Map.entry("SITE", "demo"), Map.entry("EMPTY", ""),
                    Map.entry("QUOTED", "\"a b\" "));
        }

        @Test
        @DisplayName("require는 없거나 빈 키면 파일과 키를 알리고 멈춘다")
        void require_emptyValue_failsWithPathAndKey() {
            // Given
            EnvFile file = EnvFile.parse(Path.of("images.env"), "IMAGE_DB=\n");

            // When, Then
            assertThatThrownBy(() -> file.require("IMAGE_DB")).isInstanceOf(DevToolException.class)
                    .hasMessage("images.env에 값이 없습니다: IMAGE_DB");
        }
    }

    @Nested
    @DisplayName("EnvFile.writePrivate 테스트")
    class EnvFileWritePrivateTest {

        @Test
        @DisplayName("줄마다 줄바꿈을 붙여 쓰고 POSIX에서는 권한을 600으로 만들며 임시 파일을 남기지 않는다")
        void writePrivate_lines_writesOwnerOnlyFile(@TempDir Path dir) throws IOException {
            // Given
            Path state = dir.resolve("state/demo.env");

            // When
            EnvFile.writePrivate(state, List.of("# 머리말", "KEY=value"));

            // Then
            assertThat(Files.readString(state)).isEqualTo("# 머리말\nKEY=value\n");
            assertThat(dir.resolve("state/demo.env.tmp")).doesNotExist();
            if (Os.isPosix()) {
                assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(state))).isEqualTo("rw-------");
            }
        }
    }

    @Nested
    @DisplayName("EnvFile.text 테스트")
    class EnvFileTextTest {

        @Test
        @DisplayName("줄마다 OS와 관계없이 LF를 붙인다(Windows의 줄바꿈 CRLF를 쓰지 않는다)")
        void text_lines_endWithLfOnly() {
            // When
            String text = EnvFile.text(List.of("A=1", "", "B=2"));

            // Then
            assertThat(text).isEqualTo("A=1\n\nB=2\n");
        }
    }

    @Nested
    @DisplayName("Ports 테스트")
    class PortsTest {

        @Test
        @DisplayName("다른 소켓이 루프백에서 듣고 있는 포트는 비어 있지 않다고 보고 건너뛴다")
        void freeFrom_loopbackListener_skipsPort() throws IOException {
            // Given
            try (ServerSocket taken = new ServerSocket()) {
                taken.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
                int port = taken.getLocalPort();
                assumeThat(port).isLessThan(Ports.MAX - 1);

                // When
                int chosen = Ports.freeFrom(port);

                // Then
                assertThat(Ports.isFree(port)).isFalse();
                assertThat(chosen).isGreaterThan(port);
            }
        }

        @Test
        @DisplayName("와일드카드 주소에서 듣고 있는 포트도 비어 있지 않다고 본다")
        void isFree_wildcardListener_returnsFalse() throws IOException {
            // Given
            try (ServerSocket taken = new ServerSocket()) {
                taken.bind(new InetSocketAddress(0));

                // When
                boolean free = Ports.isFree(taken.getLocalPort());

                // Then
                assertThat(free).isFalse();
            }
        }

        @Test
        @DisplayName("주소 재사용을 켠 서버(Tomcat, Vite)가 루프백에서 듣고 있는 포트는 열 수 있다고 보지 않는다")
        void isListenable_reusingLoopbackListener_returnsFalse() throws IOException {
            // Given
            try (ServerSocket taken = new ServerSocket()) {
                taken.setReuseAddress(true);
                taken.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));

                // When
                boolean listenable = Ports.isListenable(taken.getLocalPort());

                // Then
                assertThat(listenable).isFalse();
            }
        }

        @Test
        @DisplayName("주소 재사용을 켠 서버가 와일드카드 주소에서 듣고 있는 포트도 열 수 있다고 보지 않는다")
        void isListenable_reusingWildcardListener_returnsFalse() throws IOException {
            // Given
            try (ServerSocket taken = new ServerSocket()) {
                taken.setReuseAddress(true);
                taken.bind(new InetSocketAddress(0));

                // When
                boolean listenable = Ports.isListenable(taken.getLocalPort());

                // Then
                assertThat(listenable).isFalse();
            }
        }

        @Test
        @DisplayName("상한 근처에서 빈 포트가 없으면 안내와 함께 멈춘다")
        void freeFrom_atMax_fails() {
            // Given
            int base = Ports.MAX;

            // When, Then
            assertThatThrownBy(() -> Ports.freeFrom(base)).isInstanceOf(DevToolException.class)
                    .hasMessage("빈 포트를 찾지 못했습니다");
        }

        @Test
        @DisplayName("한 번 고른 포트는 예약돼 아직 아무도 듣지 않아도 다음 고르기에서 건너뛴다")
        void freeFrom_calledTwice_returnsDifferentPorts(@TempDir Path reservations) {
            // Given
            int first = Ports.freeFrom(20000, reservations);

            // When
            int second = Ports.freeFrom(first, reservations);

            // Then
            assertThat(second).isGreaterThan(first);
        }

        @Test
        @DisplayName("다른 프로세스가 예약한 포트는 비어 있어도 고르지 않는다")
        void freeFrom_reservedByOtherProcess_skipsPort(@TempDir Path dir) throws Exception {
            // Given
            Path reservations = dir.resolve("ports");
            int port = Ports.freeFrom(21000, dir.resolve("probe"));
            Process holder = holdLock(dir, reservations.resolve("port-" + port + ".lock"));
            try {
                // When
                int chosen = Ports.freeFrom(port, reservations);

                // Then
                assertThat(chosen).isGreaterThan(port);
            } finally {
                holder.getOutputStream()
                        .close();
                holder.waitFor();
            }
        }

        /** 다른 JVM이 잠금 파일을 잡게 하고 잡았다고 알릴 때까지 기다린다. 표준 입력을 닫으면 끝난다. */
        private Process holdLock(Path dir, Path lockFile) throws IOException {
            Path source = dir.resolve("Hold.java");
            Files.writeString(source, """
                    import java.nio.channels.FileChannel;
                    import java.nio.channels.FileLock;
                    import java.nio.file.*;
                    public class Hold {
                        public static void main(String[] args) throws Exception {
                            Path file = Path.of(args[0]);
                            Files.createDirectories(file.getParent());
                            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE,
                                    StandardOpenOption.WRITE); FileLock lock = channel.lock()) {
                                System.out.println("locked");
                                System.out.flush();
                                System.in.read();
                            }
                        }
                    }
                    """);
            String java = ProcessHandle.current()
                    .info()
                    .command()
                    .orElse("java");
            Process process = new ProcessBuilder(java, source.toString(), lockFile.toString())
                    .redirectErrorStream(true)
                    .start();
            String line = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))
                    .readLine();
            assertThat(line).isEqualTo("locked");
            return process;
        }
    }

    @Nested
    @DisplayName("RunId 테스트")
    class RunIdTest {

        @Test
        @DisplayName("PID의 36진수 5글자와 끝 글자 하나로 만들고 이름에서 PID를 다시 읽는다")
        void create_pidAndLast_roundTripsPid() {
            // When
            String id = RunId.create(1234567, 35);

            // Then
            assertThat(id).isEqualTo("0qgljz");
            assertThat(RunId.pid(id)).hasValue(1234567);
        }

        @Test
        @DisplayName("이 프로세스의 id는 살아 있는 실행이고 모양이 아닌 이름은 끝났다고 보지 않는다")
        void isStale_currentOrMalformed_returnsFalse() {
            // When, Then
            assertThat(RunId.current()).matches("[0-9a-z]{6}");
            assertThat(RunId.isStale(RunId.current())).isFalse();
            assertThat(RunId.isStale("tpl")).isFalse();
            assertThat(RunId.pid("ABCDEF")).isEmpty();
        }

        @Test
        @DisplayName("있을 수 없는 PID(36진수 zzzzz, 리눅스·macOS의 PID 상한보다 크다)의 id는 끝난 실행이다")
        void isStale_impossiblePid_returnsTrue() {
            // Given
            String id = RunId.create(60466175, 0);

            // When
            boolean stale = RunId.isStale(id);

            // Then
            assertThat(id).isEqualTo("zzzzz0");
            assertThat(stale).isTrue();
        }
    }

    @Nested
    @DisplayName("Tools.find 테스트")
    class ToolsFindTest {

        @Test
        @DisplayName("PATH의 폴더에서 실행 파일을 찾고 없으면 비어 있다")
        void find_posixPath_findsExecutable(@TempDir Path dir) throws IOException {
            // Given
            assumeThat(Os.isPosix()).isTrue();
            Path tool = Files.writeString(dir.resolve("fake-tool"), "#!/bin/sh\n");
            FileOps.makeExecutable(tool);
            Map<String, String> env = Map.of("PATH", "/없는/폴더:" + dir);

            // When
            Optional<Path> found = Tools.find("fake-tool", env, Os.LINUX);

            // Then
            assertThat(found).contains(tool);
            assertThat(Tools.find("other-tool", env, Os.LINUX)).isEmpty();
        }

        @Test
        @DisplayName("Windows에서는 PATHEXT의 확장자를 붙여 npm을 npm.cmd로 찾는다")
        void find_windowsPathext_findsCmd(@TempDir Path dir) throws IOException {
            // Given
            Path npm = Files.writeString(dir.resolve("npm.cmd"), "@echo off\n");
            Map<String, String> env = Map.of("Path", dir.toString(), "PATHEXT", ".EXE;.CMD");

            // When
            Optional<Path> found = Tools.find("npm", env, Os.WINDOWS);

            // Then
            assertThat(found).contains(npm);
        }
    }

    @Nested
    @DisplayName("Os.detect 테스트")
    class OsDetectTest {

        @Test
        @DisplayName("os.name 값으로 OS를 고른다")
        void detect_osNames_mapsToOs() {
            // Given
            List<String> names = List.of("Linux", "Mac OS X", "Windows 11", "FreeBSD");

            // When
            List<Os> detected = names.stream()
                    .map(Os::detect)
                    .toList();

            // Then
            assertThat(detected).containsExactly(Os.LINUX, Os.MAC, Os.WINDOWS, Os.OTHER);
        }
    }

    @Nested
    @DisplayName("Os.containerArch 테스트")
    class OsContainerArchTest {

        @Test
        @DisplayName("os.arch 값을 컨테이너 이미지의 CPU 종류 이름으로 바꾸고 모르는 값은 그대로 둔다")
        void containerArch_osArch_mapsToImageArch() {
            // Given
            List<String> arches = List.of("aarch64", "arm64", "amd64", "x86_64", "s390x");

            // When
            List<String> mapped = arches.stream()
                    .map(Os::containerArch)
                    .toList();

            // Then
            assertThat(mapped).containsExactly("arm64", "arm64", "amd64", "amd64", "s390x");
        }
    }

    @Nested
    @DisplayName("FileOps 테스트")
    class FileOpsTest {

        @Test
        @DisplayName("sha256은 sha256sum과 같은 소문자 16진수다")
        void sha256_file_matchesSha256sum(@TempDir Path dir) throws IOException {
            // Given
            Path file = Files.writeString(dir.resolve("a.txt"), "abc");

            // When
            String hash = FileOps.sha256(file);

            // Then
            assertThat(hash).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        }

        @Test
        @DisplayName("deleteRecursively는 폴더를 통째로 지우고 없는 경로는 그냥 넘어간다")
        void deleteRecursively_tree_removesAll(@TempDir Path dir) throws IOException {
            // Given
            Path tree = dir.resolve("work");
            Files.createDirectories(tree.resolve("a/b"));
            Files.writeString(tree.resolve("a/b/c.txt"), "x");

            // When
            FileOps.deleteRecursively(tree);
            FileOps.deleteRecursively(dir.resolve("없음"));

            // Then
            assertThat(tree).doesNotExist();
        }
    }

    @Nested
    @DisplayName("Podman.imageByDigest 테스트")
    class ImageByDigestTest {

        @Test
        @DisplayName("태그를 떼고 다이제스트로만 고른다")
        void imageByDigest_tagAndDigest_dropsTag() {
            // Given
            String reference = "docker.io/library/postgres:18@sha256:e3d2";

            // When
            String image = Podman.imageByDigest(reference);

            // Then
            assertThat(image).isEqualTo("docker.io/library/postgres@sha256:e3d2");
        }

        @Test
        @DisplayName("다이제스트가 없으면 그대로 둔다")
        void imageByDigest_noDigest_unchanged() {
            // Given
            String reference = "localhost/demo:0.0.1";

            // When
            String image = Podman.imageByDigest(reference);

            // Then
            assertThat(image).isEqualTo(reference);
        }
    }
}
