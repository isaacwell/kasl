package dev.isaacwell.kasl.devtools.site.rundev;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.Signals;
import dev.isaacwell.kasl.devtools.core.Sink;
import dev.isaacwell.kasl.devtools.site.services.ServicesCommand;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;

/**
 * {@link RunDevHost}의 실제 구현. 프로세스는 {@link Proc}로 띄워 정리 목록({@code Cleanups})에 올린다: Ctrl+C·TERM·HUP이면 종료 훅이 하위 프로세스까지 끈다.
 */
final class SystemRunDevHost implements RunDevHost {

    /** 앱이 정상 종료(요청 마무리, DB 연결 닫기)를 마칠 때까지 기다리는 시간. */
    static final Duration STOP_GRACE = Duration.ofSeconds(30);

    private final Context context;
    private final Function<Context, ServicesSettings> services;
    /**
     * HTTP/1.1로만 묻는다. 기본(HTTP/2)이면 첫 요청에 {@code Upgrade: h2c}를 붙이는데, Vite 개발 서버는 그것을 웹소켓 연결로 받아 답하지 않는다.
     */
    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    SystemRunDevHost(Context context, Function<Context, ServicesSettings> services) {
        this.context = context;
        this.services = services;
    }

    @Override
    public int run(List<String> command, Path dir, Map<String, String> env, @Nullable Path log) {
        Proc proc = proc(command, dir, env);
        if (log != null) {
            proc.stdout(Sink.file(log))
                    .mergeStderr();
        }
        return proc.run()
                .exitCode();
    }

    @Override
    public @Nullable String capture(List<String> command, Path dir, Map<String, String> env, Path errLog) {
        ProcResult result = proc(command, dir, env).capture()
                .stderr(Sink.file(errLog))
                .run();
        return result.ok() ? result.stdout() : null;
    }

    @Override
    public Child start(List<String> command, Path dir, Map<String, String> env, @Nullable Path log) {
        Proc proc = proc(command, dir, env);
        if (log != null) {
            proc.stdout(Sink.file(log))
                    .mergeStderr();
        }
        RunningProc running = proc.start();
        return new Child() {

            @Override
            public long pid() {
                return running.pid();
            }

            @Override
            public boolean alive() {
                return running.isAlive();
            }

            @Override
            public void stop() {
                running.stop(STOP_GRACE);
            }

            @Override
            public void recordPid(Path pidFile) {
                OwnedProcess.record(pidFile, running.handle());
            }
        };
    }

    /** 실행 스크립트의 값({@code KASL_DEV_ROOT}, {@code KASL_DEV_LAUNCHED})은 앱과 Vite에 넘기지 않는다. */
    private static Proc proc(List<String> command, Path dir, Map<String, String> env) {
        return Proc.of(command)
                .dir(dir)
                .envRemove("KASL_DEV_ROOT")
                .envRemove("KASL_DEV_LAUNCHED")
                .env(env);
    }

    @Override
    public boolean responds(URI uri) {
        // 화면 요청으로 묻는다: Vite 플러그인은 HTML을 받는 요청에만 진입 HTML을 준다
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(5))
                .header("Accept", "text/html,*/*;q=0.8")
                .GET()
                .build();
        try {
            return client.send(request, HttpResponse.BodyHandlers.discarding())
                    .statusCode() < 400;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw DevToolException.fail("기다리는 중에 중단되었습니다");
        }
    }

    @Override
    public void services(List<String> args) {
        ServicesCommand.run(context, args, services);
    }

    @Override
    public int freePort(int base) {
        return Ports.listenableFrom(base);
    }

    @Override
    public boolean listening(int port) {
        return !Ports.isListenable(port);
    }

    @Override
    public boolean claimPort(int port) {
        return Ports.claim(port);
    }

    @Override
    public boolean lock(String name) {
        return HostLocks.holdUntilExit(name);
    }

    @Override
    public long pid() {
        return ProcessHandle.current()
                .pid();
    }

    @Override
    public OwnedProcess.Lookup stopLeftover(Path pidFile, String marker) {
        return OwnedProcess.stop(pidFile, marker, STOP_GRACE);
    }

    @Override
    public boolean interrupted() {
        return Signals.received()
                .isPresent();
    }

    @Override
    public void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread()
                    .interrupt();
            throw DevToolException.fail("기다리는 중에 중단되었습니다");
        }
    }
}
