package dev.isaacwell.kasl.repotools.styleguide;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.HostLocks;
import dev.isaacwell.kasl.devtools.core.Ports;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.RunningProc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.CheckoutId;

/**
 * KASL 저장소의 {@code styleguide dev [--port N]}: 관리자 화면 부품의 스타일 가이드({@code frontend/packages/kasl/styleguide})를 가짜 API로
 * 실행한다. 백엔드와 Podman은 쓰지 않는다.
 *
 * <ul>
 * <li>{@code frontend/node_modules}가 없거나 잠금 파일과 다르면 {@code npm ci}를 먼저 한다({@link FrontendModules}).
 * <li>포트: {@code --port N}이면 그 포트(쓰이고 있으면 실패), 없으면 {@value #PORT_BASE}부터 빈 포트를 PC 전체에 예약한다.
 * <li>{@code frontend/packages/kasl}에서
 * {@code node <frontend>/node_modules/vite/bin/vite.js --config styleguide/vite.config.ts --strictPort}, 환경
 * {@code KASL_STYLEGUIDE_PORT}. npm을 거치지 않는다: Windows에서 {@code npm.cmd}를 거치면 Ctrl+C마다 "일괄 작업을 끝내시겠습니까"를 묻는다.
 * <li>작업 트리마다 하나다(잠금 {@code styleguide-<작업 트리 id>}). 이미 돌고 있으면 그 주소를 알리고 1로 끝난다. 주소는 {@value #PORT_FILE}에 적어 둔다.
 * <li>Ctrl+C로 끝낸다(정리 목록이 Vite를 끈다).
 * </ul>
 */
public final class StyleguideCommand implements Command {

    static final int PORT_BASE = 5330;

    static final int VITE_TRIES = 60;

    static final String PORT_FILE = "build/styleguide/port";

    static final String USAGE = """
            사용법: ./kasl-repo styleguide dev [--port N]
              관리자 화면 부품의 스타일 가이드를 가짜 API로 실행합니다. 백엔드와 Podman은 필요 없습니다. Ctrl+C로 끝냅니다.
              --port N   포트를 정합니다(쓰이고 있으면 실패합니다). 없으면 5330부터 빈 포트를 고릅니다""";

    /** 이 PC에 하는 일. 테스트는 가짜를 넣는다. */
    interface Host {

        /** 이 도구가 끝날 때까지 쥐는 잠금. 다른 프로세스가 쥐고 있으면 거짓. */
        boolean lock(String name);

        /** 프론트 의존성이 없으면 설치한다. 종료 코드. */
        int ensureModules(Path root, Path frontend, PrintStream out);

        int freePort(int base);

        boolean claimPort(int port);

        Vite start(List<String> command, Path dir, Map<String, String> env);

        boolean responds(URI uri);

        void sleep(Duration duration);
    }

    /** 띄운 Vite. */
    interface Vite {

        boolean alive();

        /** 끝날 때까지 기다려 종료 코드를 받는다. */
        int waitFor();
    }

    private final Host host;

    public StyleguideCommand() {
        this(new SystemHost());
    }

    StyleguideCommand(Host host) {
        this.host = host;
    }

    @Override
    public String name() {
        return "styleguide dev";
    }

    @Override
    public String summary() {
        return "관리자 화면 부품의 스타일 가이드를 가짜 API로 실행합니다(Ctrl+C로 끝냅니다)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.RUN;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        @Nullable
        Integer fixed = parse(args);
        Path root = context.root();
        PrintStream out = context.out();
        Path portFile = root.resolve(PORT_FILE);
        if (!host.lock("styleguide-" + CheckoutId.of(root))) {
            String running = readTrimmed(portFile);
            context.err()
                    .println(busyNotice(running.isEmpty() ? null : address(Integer.parseInt(running))));
            return Exit.FAIL;
        }
        Path frontend = root.resolve("frontend");
        int installed = host.ensureModules(root, frontend, out);
        if (installed != Exit.OK) {
            return installed;
        }
        Path vite = frontend.resolve("node_modules/vite/bin/vite.js");
        if (!Files.isRegularFile(vite)) {
            throw DevToolException.fail("Vite가 없습니다: " + vite + ". " + FrontendModules.reinstallAdvice("frontend"));
        }
        int port;
        if (fixed == null) {
            port = host.freePort(PORT_BASE);
        } else {
            if (!host.claimPort(fixed)) {
                throw DevToolException.fail("포트 " + fixed + ": 다른 프로그램이 쓰고 있습니다. --port를 빼면 빈 포트를 고릅니다");
            }
            port = fixed;
        }
        writePort(portFile, port);
        List<String> command = List.of("node", vite.toString(), "--config", "styleguide/vite.config.ts",
                "--strictPort");
        out.println("== KASL_STYLEGUIDE_PORT=" + port + " " + String.join(" ", command));
        out.flush();
        Vite child = host.start(command, frontend.resolve("packages/kasl"), Map.of("KASL_STYLEGUIDE_PORT", Integer
                .toString(port)));
        URI uri = URI.create(address(port));
        int tried = 0;
        while (!host.responds(uri)) {
            if (!child.alive()) {
                context.err()
                        .println("스타일 가이드가 시작하지 못했습니다(위의 출력을 보세요)");
                return Exit.FAIL;
            }
            if (++tried >= VITE_TRIES) {
                context.err()
                        .println("스타일 가이드가 " + VITE_TRIES + "초 안에 답하지 않았습니다(위의 출력을 보세요)");
                return Exit.FAIL;
            }
            host.sleep(Duration.ofSeconds(1));
        }
        out.println(new GuideText().blank()
                .line("스타일 가이드를 실행했습니다. Ctrl+C로 끝냅니다.")
                .blank()
                .item("관리자 화면 부품", address(port))
                .item("본문 에디터", address(port) + "editor")
                .blank()
                .text("가짜 API로 실행합니다. 백엔드와 Podman은 필요 없습니다."));
        out.flush();
        int code = child.waitFor();
        return code == Exit.OK ? Exit.OK : Exit.FAIL;
    }

    private static String busyNotice(@Nullable String address) {
        GuideText guide = new GuideText().line("이 작업 트리에서 스타일 가이드가 이미 실행 중입니다.")
                .blank();
        if (address != null) {
            guide.item("주소", address)
                    .blank();
        }
        return guide.text("실행한 터미널에서 Ctrl+C로 끝낸 뒤 다시 실행하세요.")
                .toString();
    }

    static String address(int port) {
        return "http://127.0.0.1:" + port + "/";
    }

    /** {@code --port N}(또는 {@code --port=N})만 받는다. 없으면 null. */
    static @Nullable Integer parse(List<String> args) {
        @Nullable
        Integer port = null;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            String value;
            if (arg.equals("--port")) {
                if (i + 1 >= args.size()) {
                    throw DevToolException.usage("--port 뒤에 포트 번호를 적으세요\n" + USAGE);
                }
                value = args.get(++i);
            } else if (arg.startsWith("--port=")) {
                value = arg.substring("--port=".length());
            } else {
                throw DevToolException.usage("모르는 인자입니다: " + arg + "\n" + USAGE);
            }
            try {
                port = Integer.parseInt(value);
            } catch (NumberFormatException e) {
                throw DevToolException.usage("--port의 값이 포트 번호가 아닙니다: " + value + "\n" + USAGE);
            }
            if (port < 1024 || port >= Ports.MAX) {
                throw DevToolException.usage("--port의 값은 1024~" + (Ports.MAX - 1) + "여야 합니다: " + value + "\n" + USAGE);
            }
        }
        return port;
    }

    private static void writePort(Path file, int port) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, port + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String readTrimmed(Path file) {
        try {
            String text = Files.isReadable(file)
                    ? Files.readString(file, StandardCharsets.UTF_8)
                            .strip()
                    : "";
            return text.matches("\\d+") ? text : "";
        } catch (IOException e) {
            return "";
        }
    }

    /** 실제 PC. */
    private static final class SystemHost implements Host {

        // HTTP/2 업그레이드를 묻지 않는다: Vite(Node)가 그 요청에 답하지 않아 기다리기만 한다
        private final HttpClient client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build();

        @Override
        public boolean lock(String name) {
            return HostLocks.holdUntilExit(name);
        }

        @Override
        public int ensureModules(Path root, Path frontend, PrintStream out) {
            return FrontendModules.ensure(root, frontend, out, Tools.npm(), (command, dir) -> Proc.of(command)
                    .dir(dir)
                    .run()
                    .exitCode());
        }

        @Override
        public int freePort(int base) {
            return Ports.listenableFrom(base);
        }

        @Override
        public boolean claimPort(int port) {
            return Ports.claim(port);
        }

        @Override
        public Vite start(List<String> command, Path dir, Map<String, String> env) {
            Tools.require("node");
            RunningProc running = Proc.of(command)
                    .dir(dir)
                    .envRemove("KASL_DEV_ROOT")
                    .envRemove("KASL_DEV_LAUNCHED")
                    .env(env)
                    .start();
            return new Vite() {

                @Override
                public boolean alive() {
                    return running.isAlive();
                }

                @Override
                public int waitFor() {
                    return running.waitFor()
                            .exitCode();
                }
            };
        }

        @Override
        public boolean responds(URI uri) {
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
}
