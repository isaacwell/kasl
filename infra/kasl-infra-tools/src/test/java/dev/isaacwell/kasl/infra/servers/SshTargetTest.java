package dev.isaacwell.kasl.infra.servers;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Os;

/** SSH 명령줄과 연결 재사용(ControlMaster): OS별 옵션, 소켓 자리, 닫기. ssh는 부르지 않는다. */
class SshTargetTest {

    private static PrintStream createErr(ByteArrayOutputStream bytes) {
        return new PrintStream(bytes, true, StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("command 테스트")
    class CommandTest {

        @Test
        @DisplayName("연결을 다시 쓰지 않으면 ssh -p <포트> -l <사용자> <주소> <명령>이고 호스트 키 확인 옵션을 건드리지 않는다")
        void command_direct_plainSsh() {
            // Given
            SshTarget target = SshTarget.direct("10.88.3.1", "kim", 2222);

            // When
            List<String> command = target.command("sudo -u kasl -H /opt/kasl/tools/kasl-deploy info demo");
            List<String> interactive = target.interactive("sudo x");

            // Then
            assertThat(command).containsExactly("ssh", "-p", "2222", "-l", "kim", "10.88.3.1",
                    "sudo -u kasl -H /opt/kasl/tools/kasl-deploy info demo");
            assertThat(interactive).containsExactly("ssh", "-t", "-p", "2222", "-l", "kim", "10.88.3.1", "sudo x");
            assertThat(String.join(" ", command)).doesNotContain("StrictHostKeyChecking");
            assertThat(target.display()).isEqualTo("kim@10.88.3.1:2222");
        }

        @Test
        @DisplayName("Windows에서는 연결을 다시 쓰지 않고 접속마다 터치한다고 한 줄 알린다")
        void open_windows_noReuse(@TempDir Path home) {
            // Given
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            SshTarget target = SshTarget.open("10.88.3.1", "kim", 22, Os.WINDOWS, home, createErr(err));

            // Then
            assertThat(target.reusing()).isFalse();
            assertThat(target.command("x")).doesNotContain("-o");
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("보안 키는 접속마다 터치하고, OTP는 5분이 지나면 다시 입력합니다");
            assertThat(home.resolve(".kasl")).doesNotExist();
        }

        @Test
        @DisplayName("홈 폴더 경로에 %가 있으면(ssh가 토큰으로 푼다) 다시 쓰지 않는다")
        void open_percentHome_noReuse(@TempDir Path dir) {
            // Given
            Path home = dir.resolve("a%hb");
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            SshTarget target = SshTarget.open("10.88.3.1", "kim", 22, Os.LINUX, home, createErr(err));

            // Then
            assertThat(target.reusing()).isFalse();
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("%가 있어");
        }

        @Test
        @DisplayName("홈 폴더 경로가 길어 소켓 경로가 90바이트를 넘으면 다시 쓰지 않는다")
        void open_longHome_noReuse(@TempDir Path dir) {
            // Given
            Path home = dir.resolve("h".repeat(100));
            ByteArrayOutputStream err = new ByteArrayOutputStream();

            // When
            SshTarget target = SshTarget.open("10.88.3.1", "kim", 22, Os.LINUX, home, createErr(err));

            // Then
            assertThat(target.reusing()).isFalse();
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("홈 폴더의 경로가 길어");
        }
    }

    @Nested
    @DisplayName("open 테스트")
    @DisabledOnOs(OS.WINDOWS)
    class OpenTest {

        @Test
        @DisplayName("리눅스·macOS: 이 실행만의 0700 폴더에 소켓을 두고 ControlMaster=auto·ControlPersist를 명령줄 -o로 준다")
        void open_posix_reusesConnection(@TempDir Path dir) throws IOException {
            // Given: 소켓 경로 한도(90바이트) 안에 들도록 작업 폴더에서 본 상대 경로
            Path home = Path.of("")
                    .toAbsolutePath()
                    .relativize(dir);

            // When
            try (SshTarget target = SshTarget.open("10.88.3.1", "kim", 22, Os.LINUX, home,
                    createErr(new ByteArrayOutputStream()))) {
                List<String> command = target.command("x");
                Path socket = Path.of(command.get(command.indexOf("-o") + 3)
                        .substring("ControlPath=".length()));

                // Then
                assertThat(target.reusing()).isTrue();
                assertThat(command.subList(0, 7)).containsExactly("ssh", "-o", "ControlMaster=auto", "-o",
                        "ControlPath=" + socket, "-o", "ControlPersist=60");
                Path socketDir = Objects.requireNonNull(socket.getParent());
                assertThat(socketDir.getParent()).isEqualTo(home.resolve(".kasl/run"));
                assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(socketDir)))
                        .isEqualTo("rwx------");
            }
        }

        @Test
        @DisplayName("닫으면 소켓이 있을 때 ssh -O exit를 부르고 폴더를 지운다. 두 번 닫아도 한 번만 한다")
        void close_socketExists_exitsAndCleans(@TempDir Path home) throws IOException {
            // Given
            List<List<String>> ran = new ArrayList<>();
            Path socket = home.resolve("run1/s");
            Files.createDirectories(socket.getParent());
            Files.writeString(socket, "");
            SshTarget target = new SshTarget("10.88.3.1", "kim", 22, socket, ran::add);

            // When
            target.close();
            target.close();

            // Then
            assertThat(ran)
                    .containsExactly(List.of("ssh", "-o", "ControlPath=" + socket, "-O", "exit", "-p", "22", "-l",
                            "kim", "10.88.3.1"));
            assertThat(socket.getParent()).doesNotExist();
        }
    }

    @Nested
    @DisplayName("close 테스트")
    @DisabledOnOs(OS.WINDOWS)
    class CloseTest {

        @Test
        @DisplayName("소켓 폴더를 지우지 못해도 명령을 실패로 만들지 않고 한 줄 알린다")
        void close_deleteFails_noticeOnly(@TempDir Path home) throws IOException {
            // Given
            Path socket = home.resolve("run1/s");
            Files.createDirectories(socket.getParent());
            Files.writeString(socket.resolveSibling("other"), "");
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            SshTarget target = new SshTarget("10.88.3.1", "kim", 22, socket, command -> {
            }, createErr(err));

            // When
            target.close();

            // Then
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("알림: SSH 연결 재사용 폴더를 삭제하지 못했습니다");
        }
    }

    @Nested
    @DisplayName("removeStale 테스트")
    class RemoveStaleTest {

        @Test
        @DisplayName("하루 넘은 빈 폴더만 지우고, 새 폴더와 비어 있지 않은 폴더는 둔다")
        void removeStale_oldEmpty_removed(@TempDir Path run) throws IOException {
            // Given
            Instant now = Instant.parse("2026-12-17T00:00:00Z");
            Path oldEmpty = Files.createDirectory(run.resolve("aaaa0001"));
            Path oldBusy = Files.createDirectory(run.resolve("aaaa0002"));
            Files.writeString(oldBusy.resolve("s"), "");
            Path fresh = Files.createDirectory(run.resolve("aaaa0003"));
            for (Path dir : List.of(oldEmpty, oldBusy)) {
                Files.setLastModifiedTime(dir, FileTime.from(now.minus(Duration.ofDays(2))));
            }
            Files.setLastModifiedTime(fresh, FileTime.from(now.minus(Duration.ofHours(1))));

            // When
            SshTarget.removeStale(run, now.minus(SshTarget.STALE));

            // Then
            assertThat(oldEmpty).doesNotExist();
            assertThat(oldBusy).exists();
            assertThat(fresh).exists();
        }
    }
}
