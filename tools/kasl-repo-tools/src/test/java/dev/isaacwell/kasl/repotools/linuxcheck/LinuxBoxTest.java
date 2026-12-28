package dev.isaacwell.kasl.repotools.linuxcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.io.UncheckedIOException;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.RunId;

/**
 * 리눅스 검사 컨테이너의 이미지 이름, {@code podman exec} 명령, 컨테이너 안의 경로와 그것을 막는 장치, 컨테이너 안에서 명령을 실행하는 {@code box-exec}, 파일을 넣고 꺼내는
 * 통로({@code box-fs}). 이 테스트는 리눅스에서도 돌므로 Windows의 경로는 문자열로 흉내 낸다.
 */
class LinuxBoxTest {

    private static final Path ROOT = Path.of("").toAbsolutePath();

    private static Path repoRoot() {
        Path dir = ROOT;
        while (dir != null && !Files.isRegularFile(dir.resolve(LinuxBox.CONTAINERFILE))) {
            dir = dir.getParent();
        }
        if (dir == null) {
            throw new AssertionError("저장소 루트를 찾지 못했습니다: " + ROOT);
        }
        return dir;
    }

    /** Windows PC의 저장소와 작업 폴더 경로. */
    private static final List<String> WINDOWS_HOST = List.of("C:\\Users\\me\\kasl",
            "C:\\Users\\me\\kasl\\build\\deploy-check");

    private static final List<String> POSIX_HOST = List.of("/home/me/kasl", "/home/me/kasl/build/deploy-check");

    /** {@code box-exec}가 푸는 낱말을 되돌린다({@code a} 뒤의 base64). */
    private static String decode(String word) {
        assertThat(word).startsWith("a");
        return new String(Base64.getDecoder()
                .decode(word.substring(1)), StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("imageTag 테스트")
    class ImageTagTest {

        @Test
        @DisplayName("Containerfile을 Windows에서 CRLF로 받아도 리눅스·macOS와 같은 태그가 된다")
        void imageTag_crlfAndLf_areSame() {
            // Given
            String lf = "FROM x\nRUN true\n";
            String crlf = "FROM x\r\nRUN true\r\n";

            // When
            String fromLf = LinuxBox.imageTag(lf);
            String fromCrlf = LinuxBox.imageTag(crlf);

            // Then
            assertThat(fromLf).hasSize(16)
                    .matches("[0-9a-f]{16}")
                    .isEqualTo(fromCrlf);
        }

        @Test
        @DisplayName("Containerfile의 내용이 바뀌면 태그가 바뀌어 다시 빌드한다")
        void imageTag_changedContent_changesTag() {
            // Given
            String before = "FROM x\nRUN apt-get install bash\n";
            String after = "FROM x\nRUN apt-get install bash nftables\n";

            // When
            String first = LinuxBox.imageTag(before);
            String second = LinuxBox.imageTag(after);

            // Then
            assertThat(first).isNotEqualTo(second);
        }
    }

    @Nested
    @DisplayName("Containerfile 테스트")
    class ContainerfileTest {

        @Test
        @DisplayName("기반 이미지는 Ubuntu LTS의 날짜 태그와 목록(manifest list) 다이제스트로 고정한다")
        void containerfile_from_isPinnedUbuntuByDigest() throws IOException {
            // Given
            String text = Files.readString(repoRoot().resolve(LinuxBox.CONTAINERFILE), StandardCharsets.UTF_8);

            // When
            List<String> froms = text.lines()
                    .filter(line -> line.startsWith("FROM "))
                    .toList();

            // Then
            assertThat(froms).singleElement()
                    .asString()
                    .matches("FROM docker\\.io/library/ubuntu:[a-z]+-[0-9]{8}@sha256:[0-9a-f]{64}");
        }

        @Test
        @DisplayName("apt 패키지는 Ubuntu 스냅숏의 한 시각으로 고정해 받는다")
        void containerfile_apt_usesSnapshot() throws IOException {
            // Given
            String text = Files.readString(repoRoot().resolve(LinuxBox.CONTAINERFILE), StandardCharsets.UTF_8);

            // When
            Matcher snapshot = Pattern.compile("(?m)^ARG UBUNTU_SNAPSHOT=([0-9]{8}T[0-9]{6}Z)$")
                    .matcher(text);

            // Then
            assertThat(snapshot.find()).isTrue();
            assertThat(Pattern.compile("apt-get install[^\\n]*--snapshot")
                    .matcher(text)
                    .results()
                    .count()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("execCommand 테스트")
    class ExecCommandTest {

        @Test
        @DisplayName("설정·환경 변수·명령의 낱말을 base64로 싸서 넘기고, podman의 명령줄에는 Windows에서 깨지는 글자(따옴표·공백·역슬래시)가 없다")
        void execCommand_quotedScript_encodesEveryWord() {
            // Given
            BoxIo io = BoxIo.NONE.in(BoxPath.of("/kasl/work/up"))
                    .bothTo(BoxPath.of("/kasl/work/out"));
            Map<String, String> env = new LinkedHashMap<>();
            env.put("PATH", "/kasl/work/bin:" + LinuxBox.PATH);
            env.put("KASL_SITE", "demo");
            List<String> command = List.of("sh", "-c", "mkdir -p \"$(dirname \"$1\")\" && cat >\"$1\"", "_",
                    "/kasl/work/a b/c");

            // When
            List<String> exec = LinuxBox.execCommand("podman", "kasl-dev-linuxbox-abc", POSIX_HOST, io, command, null,
                    env);

            // Then
            assertThat(exec.subList(0, 5)).containsExactly("podman", "exec", "--interactive", "kasl-dev-linuxbox-abc",
                    LinuxBox.EXEC);
            List<String> words = exec.subList(5, exec.size());
            assertThat(words).allMatch(word -> word.matches("a[A-Za-z0-9+/=]*"));
            assertThat(words.stream()
                    .map(LinuxBoxTest::decode)
                    .toList()).containsExactly("cd=/kasl/work/up", "both=/kasl/work/out",
                            "env=PATH=/kasl/work/bin:" + LinuxBox.PATH, "env=KASL_SITE=demo", "--", "sh", "-c",
                            "mkdir -p \"$(dirname \"$1\")\" && cat >\"$1\"", "_", "/kasl/work/a b/c");
        }

        @Test
        @DisplayName("Windows의 저장소 경로가 명령의 낱말에 들어가면 컨테이너에 넘기기 전에 멈춘다(대소문자를 가리지 않는다)")
        void execCommand_windowsHostPathInArgument_isRejected() {
            // Given
            List<String> command = List.of("sh", "-c", "mkdir -p \"$(dirname \"$1\")\" && cat >\"$1\"", "_",
                    "c:\\users\\me\\kasl\\build\\deploy-check\\nopasswd\\passwd");

            // When, Then
            assertThatThrownBy(() -> LinuxBox.execCommand("podman", "box", WINDOWS_HOST, BoxIo.NONE, command, null,
                    Map.of())).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("이 PC의 경로");
        }

        @Test
        @DisplayName("환경 변수 값에 든 Windows 경로(저장소 밖의 드라이브도)도 멈춘다")
        void execCommand_windowsPathInEnvironment_isRejected() {
            // Given
            Map<String, String> env = Map.of("KASL_CONF_ROOT", "D:\\other\\site");

            // When, Then
            assertThatThrownBy(() -> LinuxBox.execCommand("podman", "box", WINDOWS_HOST, BoxIo.NONE, List.of("true"),
                    null, env)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Windows 경로");
        }

        @Test
        @DisplayName("리눅스·macOS에서도 이 PC의 저장소 경로를 넘기면 멈춘다(컨테이너에는 이 PC의 폴더를 붙이지 않는다)")
        void execCommand_posixHostPath_isRejected() {
            // Given
            List<String> command = List.of("/home/me/kasl/infra/server/tools/kasl-render", "demo");

            // When, Then
            assertThatThrownBy(() -> LinuxBox.execCommand("podman", "box", POSIX_HOST, BoxIo.NONE, command, null,
                    Map.of())).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("이 PC의 작업 폴더(Proc.dir)는 받지 않는다")
        void execCommand_hostDirectory_isRejected() {
            // Given
            Path dir = Path.of("build");

            // When, Then
            assertThatThrownBy(() -> LinuxBox.execCommand("podman", "box", POSIX_HOST, BoxIo.NONE, List.of("true"), dir,
                    Map.of())).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("컨테이너 안의 경로와 URL·PATH 같은 글은 지나간다")
        void requireBoxArgument_boxValues_pass() {
            // Given
            List<String> values = List.of("/kasl/src/infra/server/tools/kasl-render", "http://127.0.0.1:10080/",
                    "/kasl/work/bin:" + LinuxBox.PATH, "printf '%s\\n' x", "a=b:/c");

            // When, Then
            for (String value : values) {
                LinuxBox.requireBoxArgument(value, WINDOWS_HOST);
                LinuxBox.requireBoxArgument(value, POSIX_HOST);
            }
        }
    }

    @Nested
    @DisplayName("box-exec 테스트")
    @EnabledOnOs(OS.LINUX)
    class BoxExecTest {

        @Test
        @DisplayName("싼 낱말을 그대로 풀어(따옴표, 줄바꿈, 끝의 줄바꿈, 빈 낱말) 작업 폴더·출력 파일·환경 변수를 정해 실행한다")
        void boxExec_encodedWords_runsExactCommand(@TempDir Path dir) throws IOException, InterruptedException {
            // Given
            Path out = dir.resolve("sub/out.txt");
            List<String> words = new ArrayList<>(List.of("cd=" + dir, "both=" + out, "env=KASL_X=say \"hi\"", "--",
                    "sh", "-c", "printf '[%s]' \"$PWD\" \"$KASL_X\" \"$1\" \"$2\"; echo err >&2", "_",
                    "line1\nline2\n", ""));
            List<String> command = new ArrayList<>(List.of("bash", repoRoot().resolve(LinuxBox.EXEC_SOURCE)
                    .toString()));
            words.forEach(word -> command.add(LinuxBox.encode(word)));

            // When
            Process process = new ProcessBuilder(command).start();
            int code = process.waitFor();

            // Then
            assertThat(code).isZero();
            assertThat(Files.readString(out, StandardCharsets.UTF_8))
                    .isEqualTo("[" + dir + "][say \"hi\"][line1\nline2\n][]err\n");
        }
    }

    @Nested
    @DisplayName("box-fs 테스트")
    @EnabledOnOs(OS.LINUX)
    class BoxFsChannelTest {

        @Test
        @DisplayName("파일 통로로 쓰고 읽고 권한을 바꾸고 옮기고 지운다(이 PC의 python3로 돌려 본다)")
        void channel_fileOperations_roundTrip(@TempDir Path dir) throws IOException {
            // Given
            Assumptions.assumeTrue(Files.isExecutable(Path.of("/usr/bin/python3")), "python3가 없습니다");
            ChannelFs fs = ChannelFs.start(List.of("/usr/bin/python3", repoRoot().resolve(LinuxBox.FS_SOURCE)
                    .toString(), dir.toString()), Cleanups.global(), dir.resolve("fs.err"));
            BoxPath base = BoxPath.of(dir.toString());
            BoxPath file = base.resolve("a/b.txt");
            byte[] bytes = "줄 \"하나\"\n\0끝".getBytes(StandardCharsets.UTF_8);

            try {
                // When
                fs.writeBytes(file, bytes, false);
                fs.writeBytes(file, "+".getBytes(StandardCharsets.UTF_8), true);
                fs.chmod(file, "600");
                fs.put(base.resolve("bin/x"), "#!/bin/sh\n".getBytes(StandardCharsets.UTF_8), "755");
                fs.move(file, base.resolve("c/d.txt"));
                fs.mkdirs(base.resolve("locked"));
                fs.chmod(base.resolve("locked"), "000");

                // Then
                assertThat(fs.kind(file, true)).isEqualTo(BoxFs.Kind.NONE);
                assertThat(fs.readBytes(base.resolve("c/d.txt"))).endsWith('+')
                        .startsWith(bytes);
                assertThat(fs.mode(base.resolve("c/d.txt"))).isEqualTo("600");
                assertThat(fs.mode(base.resolve("bin/x"))).isEqualTo("755");
                assertThat(fs.list(base)).contains("a", "bin", "c", "locked");
                assertThat(fs.walk(base)).contains("bin/x", "c/d.txt");
                assertThatThrownBy(() -> fs.readBytes(base.resolve("none"))).isInstanceOf(UncheckedIOException.class);
                fs.delete(base.resolve("locked"));
                assertThat(fs.kind(base.resolve("locked"), false)).isEqualTo(BoxFs.Kind.NONE);
            } finally {
                fs.close();
            }
        }
        @Test
        @DisplayName("여러 파일을 한 요청으로 넣어도 권한과 특수 문자 이름을 지키고, 루트 폴더 밖은 거부한다")
        void channel_putAll_keepsModesAndNames(@TempDir Path dir) throws IOException {
            // Given
            Assumptions.assumeTrue(Files.isExecutable(Path.of("/usr/bin/python3")), "python3가 없습니다");
            Path rootDir = Files.createDirectories(dir.resolve("root"));
            ChannelFs fs = ChannelFs.start(List.of("/usr/bin/python3", repoRoot().resolve(LinuxBox.FS_SOURCE)
                    .toString(), rootDir.toString()), Cleanups.global(), dir.resolve("fs.err"));
            BoxPath base = BoxPath.of(rootDir.toString());
            byte[] large = new byte[ChannelFs.PUT_BATCH_BYTES];
            List<BoxFs.Upload> uploads = List.of(
                    new BoxFs.Upload(base.resolve("bin/run x"), "#!/bin/sh\n".getBytes(StandardCharsets.UTF_8), "755"),
                    new BoxFs.Upload(base.resolve("etc/kasl\\x2ddemo 한글 (1).conf"),
                            "a=b\n".getBytes(StandardCharsets.UTF_8), "640"),
                    new BoxFs.Upload(base.resolve("big"), large, "600"));

            try {
                // When
                fs.putAll(uploads);

                // Then
                assertThat(fs.mode(base.resolve("bin/run x"))).isEqualTo("755");
                assertThat(fs.mode(base.resolve("etc/kasl\\x2ddemo 한글 (1).conf"))).isEqualTo("640");
                assertThat(fs.readBytes(base.resolve("etc/kasl\\x2ddemo 한글 (1).conf")))
                        .isEqualTo("a=b\n".getBytes(StandardCharsets.UTF_8));
                assertThat(fs.size(base.resolve("big"))).isEqualTo(large.length);
                assertThatThrownBy(() -> fs.putAll(List.of(new BoxFs.Upload(BoxPath.of(dir.resolve("outside")
                        .toString()), new byte[]{1}, "644")))).isInstanceOf(UncheckedIOException.class);
                assertThat(dir.resolve("outside")).doesNotExist();
            } finally {
                fs.close();
            }
        }
    }

    @Nested
    @DisplayName("BoxPath 테스트")
    class BoxPathTest {

        @Test
        @DisplayName("리눅스 경로로만 잇고 나눈다")
        void resolve_relativeParts_joinsWithSlash() {
            // Given
            BoxPath work = BoxPath.of(LinuxBox.WORK);

            // When
            BoxPath file = work.resolve("site/demo/deploy/site.conf");

            // Then
            assertThat(file.toString()).isEqualTo("/kasl/work/site/demo/deploy/site.conf");
            assertThat(file.name()).isEqualTo("site.conf");
            assertThat(file.parent()
                    .toString()).isEqualTo("/kasl/work/site/demo/deploy");
            assertThat(file.relativeTo(work)).isEqualTo("site/demo/deploy/site.conf");
        }

        @Test
        @DisplayName("systemd가 이름에 쓰는 \\xHH는 컨테이너 안의 경로로 받는다")
        void of_systemdEscape_isAccepted() {
            // When
            BoxPath unit = BoxPath.of("/kasl/work/out/kasl\\x2ddemo.service");

            // Then
            assertThat(unit.name()).isEqualTo("kasl\\x2ddemo.service");
        }

        @Test
        @DisplayName("Windows 경로·역슬래시·상대 경로·..는 컨테이너 안의 경로가 아니다")
        void of_windowsOrRelative_isRejected() {
            // Given
            List<String> bad = List.of("C:\\Users\\me\\kasl", "/kasl/work\\x", "kasl/work", "/kasl/../etc",
                    "/kasl//work");

            // When, Then
            for (String path : bad) {
                assertThatThrownBy(() -> BoxPath.of(path)).as(path)
                        .isInstanceOf(IllegalArgumentException.class);
            }
        }
    }

    @Nested
    @DisplayName("mountArgs 테스트")
    class MountArgsTest {

        @Test
        @DisplayName("다른 컨테이너에는 이 PC의 폴더가 아니라 볼륨의 하위 폴더를 붙인다")
        void volumeMountArgs_workFolder_mountsSubpath() {
            // Given
            BoxPath folder = BoxPath.of("/kasl/work/maintenance-lab/caddy");

            // When
            List<String> args = LinuxBox.volumeMountArgs("kasl-dev-linuxbox-abc", folder, "/etc/caddy", true);

            // Then
            assertThat(args).containsExactly("--mount",
                    "type=volume,source=kasl-dev-linuxbox-abc,target=/etc/caddy,subpath=work/maintenance-lab/caddy,readonly");
        }

        @Test
        @DisplayName("볼륨 밖의 폴더는 붙이지 않는다")
        void volumeMountArgs_outsideVolume_isRejected() {
            // Given
            BoxPath folder = BoxPath.of("/etc");

            // When, Then
            assertThatThrownBy(() -> LinuxBox.volumeMountArgs("v", folder, "/x", true))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("upload 테스트")
    class UploadTest {

        @Test
        @DisplayName("Windows는 실행 권한을 내용(첫 줄의 #!, 예외 목록)으로 가린다(서버 도구 번들과 같은 규칙)")
        void upload_windows_usesContent(@TempDir Path dir) throws IOException {
            // Given
            Path root = dir.resolve("repo");
            Files.createDirectories(root.resolve("infra/server/tools"));
            Files.writeString(root.resolve("infra/server/tools/new-tool"), "#!/bin/bash\necho\n");
            Files.writeString(root.resolve("infra/server/tools/data.conf"), "a=b\n");
            Files.createDirectories(root.resolve("infra/server/host/etc"));
            Files.writeString(root.resolve("infra/server/host/etc/nftables.conf.in"), "#!/usr/sbin/nft -f\n");

            // When: 권한은 파일 통로에 넘기는 값으로 본다(이 PC의 폴더로 흉내 낸 LocalBoxFs는 Windows에서 권한을 다루지 않는다)
            Map<String, String> modes = new LinkedHashMap<>();
            for (BoxFs.Upload upload : LinuxBox.uploads(root, List.of("infra/server"), true)) {
                modes.put(upload.file()
                        .toString(), upload.mode());
            }

            // Then
            assertThat(modes).containsExactly(
                    Map.entry(LinuxBox.SRC + "/infra/server/host/etc/nftables.conf.in", "644"),
                    Map.entry(LinuxBox.SRC + "/infra/server/tools/data.conf", "644"),
                    Map.entry(LinuxBox.SRC + "/infra/server/tools/new-tool", "755"));
        }

        @Test
        @DisplayName("저장소의 파일을 같은 상대 경로로 넣고, 리눅스·macOS는 이 PC의 권한을 그대로 쓴다")
        @DisabledOnOs(OS.WINDOWS)
        void upload_posix_keepsRelativePathAndMode(@TempDir Path dir) throws IOException {
            // Given
            Path root = dir.resolve("repo");
            Path script = root.resolve("infra/server/tools/x");
            Files.createDirectories(script.getParent());
            Files.writeString(script, "#!/bin/sh\n");
            Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwxr-xr-x"));
            Files.writeString(root.resolve("infra/server/a.conf"), "a\n");
            Files.setPosixFilePermissions(root.resolve("infra/server/a.conf"),
                    PosixFilePermissions.fromString("rw-r--r--"));
            LocalBoxFs fs = new LocalBoxFs(dir.resolve("box"));

            // When
            LinuxBox.upload(fs, root, List.of("infra/server"), false);

            // Then
            assertThat(fs.mode(BoxPath.of(LinuxBox.SRC)
                    .resolve("infra/server/tools/x"))).isEqualTo("755");
            assertThat(fs.mode(BoxPath.of(LinuxBox.SRC)
                    .resolve("infra/server/a.conf"))).isEqualTo("644");
        }
    }

    @Nested
    @DisplayName("box-fs 가두기 테스트")
    @EnabledOnOs(OS.LINUX)
    class BoxFsConfineTest {

        @Test
        @DisplayName("루트 폴더 밖의 경로, 밖으로 나가는 링크, 밖을 가리키는 링크 만들기를 거부한다")
        void channel_outsideRoot_isRejected(@TempDir Path dir) throws IOException {
            // Given
            Assumptions.assumeTrue(Files.isExecutable(Path.of("/usr/bin/python3")), "python3가 없습니다");
            Path root = dir.resolve("box");
            Path outside = dir.resolve("outside");
            Files.createDirectories(root);
            Files.createDirectories(outside);
            Files.writeString(outside.resolve("secret"), "x");
            Files.createSymbolicLink(root.resolve("escape"), outside);
            ChannelFs fs = ChannelFs.start(List.of("/usr/bin/python3", repoRoot().resolve(LinuxBox.FS_SOURCE)
                    .toString(), root.toString()), Cleanups.global(), dir.resolve("fs.err"));
            BoxPath base = BoxPath.of(root.toString());

            try {
                // When, Then
                assertThatThrownBy(() -> fs.readBytes(BoxPath.of(outside.resolve("secret")
                        .toString()))).isInstanceOf(UncheckedIOException.class)
                        .hasMessageContaining("밖의 경로");
                assertThatThrownBy(() -> fs.readBytes(base.resolve("escape/secret")))
                        .isInstanceOf(UncheckedIOException.class)
                        .hasMessageContaining("밖의 경로");
                assertThatThrownBy(() -> fs.writeBytes(base.resolve("escape/new"), new byte[]{1}, false))
                        .isInstanceOf(UncheckedIOException.class);
                assertThatThrownBy(() -> fs.symlink(base.resolve("link"), "../outside/secret"))
                        .isInstanceOf(UncheckedIOException.class);
                assertThatThrownBy(() -> fs.symlink(base.resolve("link"), "/etc/passwd"))
                        .isInstanceOf(UncheckedIOException.class);
                fs.symlink(base.resolve("inner"), "escape-free");
                fs.delete(base.resolve("escape"));
                assertThat(Files.exists(outside.resolve("secret"))).isTrue();
                assertThat(Files.exists(root.resolve("escape"), LinkOption.NOFOLLOW_LINKS)).isFalse();
            } finally {
                fs.close();
            }
        }
    }

    @Nested
    @DisplayName("box-exec 환경 변수 테스트")
    @EnabledOnOs(OS.LINUX)
    class BoxExecEnvTest {

        @Test
        @DisplayName("환경 변수를 정하지 못하면(틀린 이름) 명령을 실행하지 않고 126으로 끝난다")
        void boxExec_invalidEnvironmentName_fails(@TempDir Path dir) throws IOException, InterruptedException {
            // Given
            Path marker = dir.resolve("ran");
            List<String> command = new ArrayList<>(List.of("bash", repoRoot().resolve(LinuxBox.EXEC_SOURCE)
                    .toString()));
            for (String word : List.of("env=A-B=x", "--", "touch", marker.toString())) {
                command.add(LinuxBox.encode(word));
            }

            // When
            Process process = new ProcessBuilder(command).redirectErrorStream(true)
                    .start();
            process.getInputStream()
                    .readAllBytes();
            int code = process.waitFor();

            // Then
            assertThat(code).isEqualTo(126);
            assertThat(marker).doesNotExist();
        }
    }

    @Nested
    @DisplayName("막는 장치의 경계 테스트")
    class GuardBoundaryTest {

        @Test
        @DisplayName("이 PC의 경로는 경로의 경계에서만 잡는다(이름이 이어지는 다른 폴더, 다른 경로의 끝은 잡지 않는다)")
        void containsPath_boundaries_matchWholeSegments() {
            // Given
            String host = "/home/me/kasl";

            // When, Then
            assertThat(LinuxBox.containsPath("/home/me/kasl", host)).isTrue();
            assertThat(LinuxBox.containsPath("/home/me/kasl/infra/x", host)).isTrue();
            assertThat(LinuxBox.containsPath("--volume=/home/me/kasl:/mnt", host)).isTrue();
            assertThat(LinuxBox.containsPath("source \"/home/me/kasl/lib\"", host)).isTrue();
            assertThat(LinuxBox.containsPath("/home/me/kasl2/x", host)).isFalse();
            assertThat(LinuxBox.containsPath("/home/me/kasl-old", host)).isFalse();
            assertThat(LinuxBox.containsPath("/srv/home/me/kasl", host)).isFalse();
        }

        @Test
        @DisplayName("Windows 경로는 대소문자를 가리지 않고, 리눅스 경로는 가린다")
        void containsPath_case_onlyIgnoredForWindows() {
            // When, Then
            assertThat(LinuxBox.containsPath("c:\\users\\me\\kasl\\x", "C:\\Users\\me\\kasl")).isTrue();
            assertThat(LinuxBox.containsPath("/srv/Repo/kasl/x", "/srv/repo/kasl")).isFalse();
        }

        @Test
        @DisplayName("이 PC의 저장소가 /kasl과 겹치거나 /tmp처럼 짧으면 그 경로로는 막지 않고 컨테이너 안의 경로를 지나게 한다")
        void requireBoxArgument_overlappingHostRoot_allowsBoxPaths() {
            // Given
            List<String> overlapping = List.of("/kasl", "/tmp");
            List<String> under = List.of("/kasl/repo", "/kasl/repo/build/deploy-check");

            // When, Then
            LinuxBox.requireBoxArgument("/kasl/work/out", overlapping);
            LinuxBox.requireBoxArgument("/tmp/kasl-box/box-exec", overlapping);
            LinuxBox.requireBoxArgument("/kasl/src/infra/server/tools/kasl-render", under);
            assertThat(LinuxBox.ambiguousHostPath("/kasl")).isTrue();
            assertThat(LinuxBox.ambiguousHostPath("/kasl/repo")).isTrue();
            assertThat(LinuxBox.ambiguousHostPath("/tmp")).isTrue();
            assertThat(LinuxBox.ambiguousHostPath("/")).isTrue();
            assertThat(LinuxBox.ambiguousHostPath("/home/me/kasl")).isFalse();
            assertThat(LinuxBox.ambiguousHostPath("C:\\kasl")).isFalse();
            assertThatThrownBy(() -> LinuxBox.requireBoxArgument("C:\\kasl\\x", List.of("C:\\kasl")))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("podmanVersionProblem 테스트")
    class PodmanVersionTest {

        @Test
        @DisplayName("Podman 5 이상이면 통과하고, 4 이하는 이유와 지금 버전을 알린다")
        void podmanVersionProblem_versions_checksMajor() {
            // When, Then
            assertThat(LinuxBox.podmanVersionProblem("6.1.3/6.1.3\n")).isNull();
            assertThat(LinuxBox.podmanVersionProblem("5.0.0/")).isNull();
            assertThat(LinuxBox.podmanVersionProblem("4.9.4/4.9.4")).contains("Podman 5 이상 필요(볼륨 subpath), 지금 4.9.4");
            assertThat(LinuxBox.podmanVersionProblem("")).contains("읽지 못했습니다");
        }

        @Test
        @DisplayName("podman machine(서버)이 있으면 클라이언트가 아니라 서버의 버전을 본다")
        void podmanVersionProblem_remoteServer_usesServer() {
            // When, Then
            assertThat(LinuxBox.podmanVersionProblem("5.2.0/4.9.3")).contains("지금 4.9.3");
            assertThat(LinuxBox.podmanVersionProblem("4.9.3/5.2.0")).isNull();
            assertThat(LinuxBox.podmanVersionProblem("5.2.0/<no value>")).isNull();
        }
    }

    @Nested
    @DisplayName("남은 컨테이너·볼륨 고르기 테스트")
    class StaleNamesTest {

        @Test
        @DisplayName("끝난 실행의 kasl-dev-linuxbox-만 고르고, 살아 있는 실행·다른 이름·모양이 아닌 것은 고르지 않는다")
        void staleNames_mixed_picksOnlyDeadRuns() {
            // Given
            List<String> names = List.of(LinuxBox.CONTAINER_PREFIX + "00abc1", LinuxBox.CONTAINER_PREFIX + "00def2",
                    LinuxBox.CONTAINER_PREFIX + "x", "kasl-dev-chk-caddy", "kasl-dev-db-data");

            // When
            List<String> stale = RunId.staleNames(names, LinuxBox.CONTAINER_PREFIX, id -> id.equals("00abc1"));

            // Then
            assertThat(stale).containsExactly(LinuxBox.CONTAINER_PREFIX + "00abc1");
        }
    }
}
