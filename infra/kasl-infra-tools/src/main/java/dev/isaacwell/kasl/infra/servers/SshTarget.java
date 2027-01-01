package dev.isaacwell.kasl.infra.servers;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * 서버 하나에 SSH로 닿는 명령줄({@code ssh -p <포트> -l <사용자> <주소> …}). 시스템의 {@code ssh}를 그대로 부르므로 {@code ~/.ssh/config}와 보안 키 터치가
 * 그대로 적용된다. 호스트 키 확인({@code StrictHostKeyChecking})은 건드리지 않는다: 처음 접속이면 ssh가 지문을 묻는다(가짜 서버로 비밀 값이 가지 않게 하는 것은 호스트 키뿐이다).
 *
 * <p>
 * 연결 재사용: 리눅스·macOS에서는 OpenSSH의 연결 다중화({@code ControlMaster=auto})로 한 명령 안의 여러 접속이 처음 연결 하나를 함께 쓴다. 하드웨어 보안 키를 한 번만
 * 터치하고 OTP를 한 번만 입력한다. 소켓은 이 실행만의 0700 폴더({@code ~/.kasl/run/<난수>/s})에 두고, 끝나면(실패해도, 종료 훅에서도) {@code ssh -O exit}로 닫는다.
 * {@code ControlPersist}는 짧게 둔다(프로세스가 죽어 닫지 못해도 곧 닫힌다). 명령줄의 {@code -o}가 {@code ~/.ssh/config}의 같은 설정보다 앞선다. 남는 위험: 연결이
 * 사는 동안 같은 사용자의 다른 프로세스가 터치 없이 그 연결로 kasl 사용자의 도구를 부를 수 있다(root 작업은 sudo 비밀번호가 막는다). Windows의 OpenSSH는 연결 다중화를 지원하지 않아
 * 접속마다 터치한다. OTP는 서버가 5분 동안 같은 PC에 다시 묻지 않는다(서버의 PAM 설정 {@code grace_period}). 소켓 경로가 OS 한도(약 104바이트)를 넘을 만큼 홈 폴더가 길어도
 * 재사용하지 않는다.
 */
public final class SshTarget implements AutoCloseable {

    /** 연결 재사용 소켓 경로의 상한(바이트). 유닉스 소켓 경로의 한도(macOS 104, 리눅스 108)보다 넉넉히 짧게. */
    static final int CONTROL_PATH_MAX = 90;

    /** 연결을 재사용하지 못할 때 사람이 할 일. */
    private static final String EACH = "보안 키는 접속마다 터치하고, OTP는 5분이 지나면 다시 입력합니다";

    /** 마지막 접속 뒤 연결을 살려 두는 시간(초). */
    static final int CONTROL_PERSIST_SECONDS = 60;

    private final String host;
    private final String user;
    private final int port;
    private final @Nullable Path controlPath;
    private final Consumer<List<String>> runner;
    private final PrintStream err;
    private Cleanups.@Nullable Registration hook;
    private boolean closed;

    SshTarget(String host, String user, int port, @Nullable Path controlPath, Consumer<List<String>> runner) {
        this(host, user, port, controlPath, runner, System.err);
    }

    SshTarget(String host, String user, int port, @Nullable Path controlPath, Consumer<List<String>> runner,
            PrintStream err) {
        this.host = host;
        this.user = user;
        this.port = port;
        this.controlPath = controlPath;
        this.runner = runner;
        this.err = err;
        if (controlPath != null) {
            this.hook = Cleanups.global()
                    .register("SSH 연결 닫기", this::close);
        }
    }

    /**
     * 서버 파일의 접속 정보로 연다.
     *
     * @param home
     *            소켓 폴더를 만들 홈 폴더({@code ~/.kasl/run/})
     * @param err
     *            재사용하지 못할 때 한 줄 알릴 곳
     */
    public static SshTarget open(ServersConf.Server server, Os os, Path home, PrintStream err) {
        return open(server.sshHost(), server.sshUser(), server.sshPort(), os, home, err);
    }

    /** 주소·사용자·포트로 연다({@code ops add server --from-server}). */
    public static SshTarget open(String host, String user, int port, Os os, Path home, PrintStream err) {
        return new SshTarget(host, user, port, controlPath(os, home, err), SshTarget::runQuietly, err);
    }

    /** 연결을 다시 쓰지 않는 대상(접속마다 따로 연다). 테스트가 명령줄을 볼 때 쓴다. */
    public static SshTarget direct(String host, String user, int port) {
        return new SshTarget(host, user, port, null, SshTarget::runQuietly);
    }

    /** 연결 재사용 소켓의 자리. 쓰지 않으면 null(알림을 한 줄 찍는다). */
    static @Nullable Path controlPath(Os os, Path home, PrintStream err) {
        if (os == Os.WINDOWS) {
            err.println("알림: 이 OS의 ssh는 연결을 재사용하지 못합니다. " + EACH);
            return null;
        }
        if (home.toString()
                .contains("%")) {
            // ssh가 ControlPath의 %를 토큰(%h, %p …)으로 풀어 다른 자리를 가리킨다
            err.println(GuideText.fold("알림: 홈 폴더의 경로에 %가 있어 SSH 연결을 재사용하지 않습니다. " + EACH));
            return null;
        }
        Path run = home.resolve(".kasl")
                .resolve("run");
        removeStale(run, Instant.now()
                .minus(STALE));
        byte[] random = new byte[4];
        new SecureRandom().nextBytes(random);
        Path dir = run.resolve(HexFormat.of()
                .formatHex(random));
        Path socket = dir.resolve("s");
        if (socket.toString()
                .getBytes(StandardCharsets.UTF_8).length > CONTROL_PATH_MAX) {
            err.println(GuideText.fold("알림: 홈 폴더의 경로가 길어 SSH 연결을 재사용하지 않습니다: " + socket + ". " + EACH));
            return null;
        }
        try {
            Files.createDirectories(run);
            Files.createDirectory(dir,
                    PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        } catch (IOException | UnsupportedOperationException e) {
            err.println(GuideText.fold("알림: SSH 연결을 재사용할 폴더를 만들지 못했습니다: " + dir + ". " + EACH));
            return null;
        }
        return socket;
    }

    /** 화면에 보이는 대상({@code kim@10.88.3.1}). */
    public String display() {
        return user + "@" + host + (port == 22 ? "" : ":" + port);
    }

    /** 연결을 다시 쓰는가. */
    public boolean reusing() {
        return controlPath != null;
    }

    /** 서버 명령 한 줄을 실행하는 명령줄({@code ssh … <주소> <명령>}). */
    public List<String> command(String remote) {
        List<String> command = base(false);
        command.add(remote);
        return command;
    }

    /** 사람이 답하는 서버 명령(sudo 비밀번호 등)의 명령줄({@code ssh -t …}). 연결 재사용 중이면 같은 연결로 터미널을 연다. */
    public List<String> interactive(String remote) {
        List<String> command = base(true);
        command.add(remote);
        return command;
    }

    private List<String> base(boolean terminal) {
        List<String> command = new ArrayList<>();
        command.add("ssh");
        if (terminal) {
            command.add("-t");
        }
        command.addAll(controlOptions());
        command.addAll(List.of("-p", Integer.toString(port), "-l", user, host));
        return command;
    }

    private List<String> controlOptions() {
        if (controlPath == null) {
            return List.of();
        }
        return List.of("-o", "ControlMaster=auto", "-o", "ControlPath=" + controlPath, "-o",
                "ControlPersist=" + CONTROL_PERSIST_SECONDS);
    }

    /** 연결 재사용을 닫는 명령줄({@code ssh -O exit}). 재사용하지 않으면 null. */
    @Nullable
    List<String> exitCommand() {
        if (controlPath == null) {
            return null;
        }
        return List.of("ssh", "-o", "ControlPath=" + controlPath, "-O", "exit", "-p", Integer.toString(port), "-l",
                user,
                host);
    }

    /** 연결을 닫고 소켓 폴더를 지운다. 두 번째 부름부터는 아무것도 하지 않는다. */
    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        List<String> exit = exitCommand();
        if (exit == null || controlPath == null) {
            return;
        }
        Path socket = controlPath;
        try {
            if (Files.exists(socket)) {
                runner.accept(exit);
            }
            Files.deleteIfExists(socket);
            Path dir = socket.getParent();
            if (dir != null) {
                Files.deleteIfExists(dir);
            }
        } catch (IOException e) {
            // 명령은 이미 끝났다: 실패로 바꾸지 않고 알린다(남은 빈 폴더는 다음 실행이 하루 뒤에 지운다)
            err.println("알림: SSH 연결 재사용 폴더를 삭제하지 못했습니다: " + socket.getParent());
        } finally {
            Cleanups.Registration registration = hook;
            if (registration != null) {
                registration.close();
            }
        }
    }

    /** 남은 소켓 폴더가 이보다 오래되면 지운다(프로세스가 죽어 닫지 못한 것). */
    static final Duration STALE = Duration.ofDays(1);

    /**
     * {@code run} 아래에서 {@code before}보다 오래된 빈 폴더를 지운다. 비어 있지 않은 폴더(다른 실행이 쓰는 중일 수 있다)와 지우지 못한 것은 그대로 둔다.
     */
    static void removeStale(Path run, Instant before) {
        if (!Files.isDirectory(run)) {
            return;
        }
        try (Stream<Path> dirs = Files.list(run)) {
            dirs.filter(Files::isDirectory)
                    .forEach(dir -> {
                        try {
                            if (Files.getLastModifiedTime(dir)
                                    .toInstant()
                                    .isBefore(before)) {
                                Files.delete(dir);
                            }
                        } catch (IOException e) {
                            // 비어 있지 않거나 지울 수 없다: 그대로 둔다
                        }
                    });
        } catch (IOException e) {
            // 목록을 읽지 못하면 넘어간다
        }
    }

    /** 연결이 이미 끝났으면 ssh가 실패한다. 결과는 보지 않는다(ControlPersist가 지나면 스스로 닫힌다). */
    private static void runQuietly(List<String> command) {
        Proc.of(command)
                .quiet()
                .run();
    }
}
