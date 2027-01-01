package dev.isaacwell.kasl.repotools.e2ereal;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;

/**
 * {@code test e2e demo}. 데모 사이트를 실제로 실행해(PostgreSQL 18, imgproxy, 실제 프론트 빌드 산출물을 넣은 백엔드 jar) 브라우저로 끝까지 확인한다.
 *
 * <pre>
 *   ./kasl-repo test e2e demo [--project=X …] [-- &lt;playwright 인자&gt;]  엔진별 스택을 실행하고 → 확인하고(스택마다 기본 구성, 점검 구성, 둘째 구성, 셋째 구성, 넷째 구성) → 중지한다(실패해도 중지한다)
 * </pre>
 *
 * <p>
 * 하는 일: ① 개발용 컨테이너({@code dev-services}, 사이트 코드 demoe2e, 빈 포트) ② 프론트 빌드(코어 패키지 → 데모 사이트) ③ 프론트 산출물을 넣은 실행
 * jar({@code :demo-site:bootDevJar}. 넷째 구성은 {@code build:selling}으로 만든 것을 따로 넣는다. 버전은 {@code gradle.properties}의
 * {@code version}) ④ {@code --kasl.mode=migrate} ⑤ 앱 기동(개발 환경, {@code http://localhost:<빈 포트>}) ⑥ 서버 명령
 * issue-reset-link로 첫 관리자의 설정 링크 발급(파일로만 넘긴다) ⑦ Playwright
 * ({@code examples/demo-site/frontend/playwright.real.config.ts}) ⑧ 정리.
 *
 * <ul>
 * <li>인증을 우회하지 않는다. 첫 관리자는 설정 링크와 Playwright의 가상 인증기로 패스키를 등록해 로그인한다.
 * <li>메일은 밖으로 나가지 않는다. 앱이 SMTP로 보낸 것을 개발용 컨테이너의 mailpit이 받고 테스트가 그 API(stack.env의 {@code KASL_E2E_MAIL_URL})로 꺼낸다.
 * <li>IP별 횟수 제한은 끈다(모든 테스트가 한 IP에서 실제로 로그인한다). 횟수 제한 자체는 백엔드 통합 테스트가 본다.
 * <li>업로드 검사는 개발 환경의 테스트용 검사기다(EICAR만 탐지). 실제 clamd는 Quadlet 검증에서 본다.
 * <li>이 명령이 만든 것만 지운다: 컨테이너 {@code demoe2e-<작업 트리 id>-dev-db}·{@code demoe2e-<작업 트리 id>-dev-imaging}, 볼륨
 * {@code demoe2e-<작업 트리 id>-dev-db-data}(다른 스택은 {@code demoe2e-<작업 트리 id>-<스택>-dev-*}), {@code build/e2e-real/} 아래의 파일,
 * 여기서 띄운 앱 프로세스.
 * <li>동시 실행: 컨테이너·볼륨 이름에 작업 트리 id({@link dev.isaacwell.kasl.repotools.CheckoutId}, 루트 경로의 해시)를 붙이고 상태 폴더는 그 작업 트리의
 * {@code build/e2e-real/}이라, 다른 작업 트리(다른 worktree, {@code check all}의 깨끗한 복제본)의 test e2e demo와 함께 돌아도 겹치지 않는다. id는 작업
 * 트리마다 늘 같아서 이전 실행이 강제로 끝나 남긴 것을 다음 실행이 찾아 지운다. 같은 작업 트리에서 겹친 test e2e demo는 스택마다 잠금으로 하나씩만 돈다(겹치면 기다리지 않고 멈춘다). 앱의 사이트
 * 코드는 작업 트리와 상관없이 demoe2e다.
 * <li>포트는 고정하지 않는다. 비어 있는 것을 골라 {@code build/e2e-real/stack.env}에 적는다.
 * <li>구성은 설정으로 나눈 넷과 점검 구성이다. 둘째·셋째·넷째 구성은 같은 DB·같은 주소에서 앱만 다시 띄운다: 주소(origin)가 같아야 등록해 둔 패스키가 그대로 통한다. Playwright는
 * stack.env의 {@code KASL_E2E_VARIANT}를 보고 구성에 맞는 테스트만 돌린다.
 * <ul>
 * <li>기본 구성({@code e2e/real/*.spec.ts}): 데모의 기본값(AI 꺼짐, 누구나 가입).
 * <li>점검 구성({@code e2e/real/maintenance/*.spec.ts}): 앱을 다시 띄우지 않고 점검 표시 파일만 만든다.
 * <li>둘째 구성(alt, {@code e2e/real/alt/*.spec.ts}): AI 모듈(작성 보조·대체 텍스트·번역 초안·관리자 챗봇·방문자 AI)과 회원의 초대 가입(invite). AI는 바깥으로
 * 아무것도 보내지 않는 개발용 가짜 공급자(fake)를 쓴다.
 * <li>셋째 구성(guarded, {@code e2e/real/guarded/*.spec.ts}): 가입 승인(approval), IP 접근 제어(전달 헤더의 방문자 IP, 국내 IP 목록), 부가통신사업자의
 * 심의 요청. 가입 방식은 한 번에 하나라 둘째 구성에 넣을 수 없다.
 * <li>넷째 구성(selling, {@code e2e/real/selling/*.spec.ts}): 물건과 디지털 콘텐츠를 판매하는 사이트(프로필 {@code selling}). 푸터의 사업자 정보, 공개 준비
 * 단계, 이용약관·처리방침·내부 관리계획의 판매 문장을 시행까지 보고, 상점의 주문부터 결제(모의 결제), 청약철회, 환급, 정기 결제까지 확인한다. 다른 구성의 문서와 화면은 판매하지 않는 사이트의 것이라 따로
 * 띄운다.
 * </ul>
 * <li>엔진은 셋이고 기본은 Chromium 하나다({@code --all-engines}면 셋). 세 엔진 모두 Playwright 컨테이너의 브라우저다({@link BrowserContainer}):
 * Playwright 테스트 러너는 이 PC에서 돌고 브라우저의 localhost 연결을 이 PC로 넘겨 받으므로 주소가 그대로 {@code http://localhost:<포트>}다(패스키의 origin.
 * macOS·Windows의 podman machine에서도 같다).
 * <li>test e2e demo는 엔진별 스택({@link Stack#ALL}: Chromium, Firefox, WebKit)을 따로 띄워 동시에 돈다. 스택마다 DB·imgproxy·앱·첫 관리자가
 * 따로이고, 스택마다 엔진은 하나다(한 서버에 엔진을 동시에 붙이면 패스키의 서명 횟수, 횟수 제한 기록, 사이트 설정이 부딪친다). 스택은 하나씩 차례로 띄우고(고른 포트가 겹치지 않는다. 프론트 빌드와
 * jar는 첫 스택이 한 번 만든다) 테스트만 동시에 돈다. 출력 순서는 늘 같다: 첫 스택은 그대로 흘려 보내고, 다른 스택은 자기 상태 폴더의 {@code run.log}에 받았다가 첫 스택이 끝난 뒤 스택
 * 순서대로 이어 찍는다({@code ./kasl-repo check expected}가 Playwright 실행 순서대로 수를 읽는다). {@code test e2e demo}는 매번 실행하고 돌리고 중지한다:
 * 띄워 둔 데모에 테스트를 다시 돌리면 이전 실행이 남긴 DB 상태(예: 하루 AI 한도)가 섞이므로 그런 하위 명령은 두지 않는다. 시작할 때 스택마다 이전 실행이 남긴 것을 알리고 지운다. 손으로 보는
 * 데모({@code demo start})는 이것과 따로다(개발용 실행, {@code DevApp}).
 * <li>엔진 고르기({@link Engines}): {@code test ui core|demo}처럼 {@code --project=X}로 고르고 여러 번 줄 수 있다({@code --} 앞에서만). 주지
 * 않으면 Chromium 하나다. 고른 엔진과 겹치는 스택만 실행하고 스택의 엔진도 고른 것으로 줄인다. 출력은 고른 것 중 첫 스택이 흘려 보낸다. {@code --} 뒤의 Playwright 인자는 스택마다
 * 그 스택의 {@code --project} 뒤에 붙어 고른 엔진 모두에 적용되고, 인자가 있으면 {@code --pass-with-no-tests}를 더한다(인자에 맞는 테스트가 없는 구성도 실패하지 않게).
 * <li>한 구성이 실패해도 나머지 구성과 다른 스택을 끝까지 실행하고, 스택 순서로 처음 실패한 것의 종료 코드로 끝난다.
 * </ul>
 *
 * <p>
 * 환경 변수: {@code KASL_E2E_SKIP_BUILD=1}이면 프론트 빌드와 jar 만들기를 건너뛴다(이미 만든 것을 쓴다). {@code KASL_E2E_BOOTSTRAP_USERNAME}은 첫
 * 관리자의 아이디다(기본 e2e-owner. 스택을 띄울 때 stack.env에 적는다).
 */
public final class E2eRealCommand implements CommandAction {

    static final String TEST_USAGE = """
            사용법: ./kasl-repo test e2e demo [--project=X … | --all-engines] [--trace-on-rerun] [-- <playwright 인자>]
              데모 사이트를 실제로 실행하고 E2E(기본 구성, 점검 구성, 둘째 구성, 셋째 구성, 넷째 구성)를 마친 뒤 중지합니다. 기본은 Chromium 하나입니다.
              --all-engines: 세 엔진(chromium, firefox, webkit)을 엔진마다 데모를 따로 실행해 함께 돌립니다.
              --project=X로 엔진을 고르고 여러 번 줄 수 있습니다(-- 앞에서만). -- 뒤의 Playwright 인자는 고른 엔진 모두에 적용됩니다.
              --trace-on-rerun: 처음에는 trace·스크린샷 없이 돌리고, 실패한 테스트만 기록을 켜고 다시 돌립니다(다시 돌려 통과해도 실패입니다).
              반복 실행: -- --repeat-each=N은 한 실행 안에서 반복하므로 DB 상태가 쌓입니다(예: 하루 AI 한도).
                         매번 빈 DB에서 반복하려면 ./kasl-repo test e2e demo를 여러 번 실행합니다.""";

    /** Playwright가 설치된 프론트 폴더. 데모 사이트의 node_modules는 이것을 가리킨다(frontend/scripts/link-demo-site.js). */
    static final String FRONTEND = "frontend";

    /**
     * 등록할 경로: {@code test e2e demo}(확인). 데모를 실행해 두는 것은 {@code demo start}다(개발용 실행, 다른 사이트 코드). KASL 저장소에서
     * {@code test e2e}만은 명령이 아니라 그룹이다({@code test ui}처럼 묶음을 꼭 고른다).
     */
    public static List<Command> commands() {
        E2eRealCommand e2e = new E2eRealCommand();
        Set<Workspace.Kind> kasl = EnumSet.of(Workspace.Kind.KASL);
        return List.of(
                new Alias("test e2e demo", e2e, List.of("run"), "데모 사이트를 실제로 실행하고 E2E를 마친 뒤 중지합니다(기본: Chromium)",
                        TEST_USAGE, Section.BUILD_TEST, kasl));
    }

    @Override
    public int run(Context context, List<String> args) throws InterruptedException {
        if (args.isEmpty() || !args.getFirst()
                .equals("run")) {
            throw DevToolException.usage(TEST_USAGE);
        }
        return run(context, Engines.parse(args.subList(1, args.size())));
    }

    private static int run(Context context, Engines engines) throws InterruptedException {
        // 프론트 의존성이 없으면 먼저 설치한다(Playwright 버전 확인과 프론트 빌드가 쓴다)
        Path root = context.root();
        FrontendModules.ensureOrFail(root, root.resolve(FRONTEND), context.out());
        // 앱을 띄우기 전에 브라우저 컨테이너를 쓸 수 있는지 본다(Playwright 버전, 이미지)
        String problem = BrowserContainer.versionProblem(context.root()
                .resolve(FRONTEND), FRONTEND);
        if (problem != null) {
            throw DevToolException.fail(problem);
        }
        BrowserContainer.ensureImage(context);
        List<Stack> stacks = engines.stacks();
        Stack first = stacks.getFirst();
        List<Stack> others = stacks.subList(1, stacks.size());
        List<String> args = engines.playwrightArgs();
        E2eReal.lock(context, first);
        E2eReal e2e = new E2eReal(context, first, null);
        e2e.traceOnRerun(engines.traceOnRerun());
        // 이전 실행이 강제로 끝나 남긴 것(앱, 컨테이너, 데이터, 브라우저 컨테이너)은 먼저 치운다. 데모의 개발용 실행(demo start·dev)과는 사이트 코드가 달라 건드리지 않는다
        BrowserContainer.removeOrphans(context);
        clearLeftovers(context, e2e);
        // 어디서 실패하거나 중단되어도 내린다
        context.cleanups()
                .register("e2e-real down", e2e::down);
        e2e.up();

        // 다른 스택: 차례로 실행한다(프론트 빌드와 jar는 첫 스택이 만든 것을 쓴다). 출력은 각자의 기록 파일로
        List<Lane> lanes = new ArrayList<>();
        try {
            for (Stack stack : others) {
                // Lane.open이 기록 파일을 비우므로 잠금을 먼저 잡는다: 다른 실행이 쓰는 기록을 지우지 않는다
                E2eReal.lock(context, stack);
                Lane lane = Lane.open(context, stack);
                lanes.add(lane);
                lane.e2e()
                        .traceOnRerun(engines.traceOnRerun());
                clearLeftovers(context, lane.e2e());
                // 내릴 때의 알림은 이 프로세스의 출력으로 보낸다: 그때는 기록 파일이 이미 닫혔을 수 있다
                context.cleanups()
                        .register("e2e-real down " + stack.name(), new E2eReal(context, stack, null)::down);
                context.out()
                        .printf("%s 스택을 실행합니다(기록: %s)…%n", stack.label(), context.root()
                                .relativize(lane.log()));
                context.out()
                        .flush();
                lane.e2e()
                        .up();
            }
        } catch (RuntimeException e) {
            printLogs(context, lanes);
            closeAll(lanes);
            throw e;
        }

        // 테스트만 동시에 돈다
        for (Lane lane : lanes) {
            lane.start(args);
        }
        int status;
        RuntimeException failure = null;
        InterruptedException interrupted = null;
        try {
            status = stages(e2e, args);
        } catch (RuntimeException e) {
            failure = e;
            status = Exit.FAIL;
        } catch (InterruptedException e) {
            // 중단되어도 다른 스택을 기다리고 그 기록을 찍은 뒤 예외를 넘긴다
            interrupted = e;
            status = Exit.FAIL;
        }
        try {
            for (Lane lane : lanes) {
                lane.join();
            }
            printLogs(context, lanes);
        } finally {
            closeAll(lanes);
        }
        if (failure != null) {
            throw failure;
        }
        if (interrupted != null) {
            throw interrupted;
        }
        for (Lane lane : lanes) {
            if (status == Exit.OK) {
                status = lane.status();
            }
        }
        return status;
    }

    /** 이전 실행이 남긴 것이 있으면 알리고 지운다. */
    static void clearLeftovers(Context context, E2eReal e2e) {
        if (e2e.hasLeftovers()) {
            context.out()
                    .printf("앞선 실행이 남긴 %s 스택의 앱과 데이터를 지웁니다.%n", e2e.stack()
                            .label());
            context.out()
                    .flush();
            e2e.down();
        }
    }

    /** 첫 스택이 아닌 스택들(순서대로). */
    static List<Stack> otherStacks() {
        return Stack.ALL.subList(1, Stack.ALL.size());
    }

    /**
     * 한 스택의 다섯 구성: 기본 구성, 점검 구성, 둘째 구성, 셋째 구성, 넷째 구성. 실패한 구성이 있어도 나머지를 끝까지 실행해 한 번에 모두 알리고, 먼저 실패한 것의 종료 코드를 돌려준다. 앱이
     * 시작하지 못하면 예외로 끝난다.
     */
    static int stages(E2eReal e2e, List<String> args) throws InterruptedException {
        PrintStream out = e2e.out();
        e2e.clearOldReruns(args);
        int status = e2e.runVariant(args);
        out.println("점검 구성(점검 표시 파일과 확인 링크)…");
        status = firstFailure(status, e2e.maintenanceRun(args));
        out.println("둘째 구성(AI 켬, 초대 가입)으로 데모 사이트를 다시 실행합니다…");
        e2e.switchVariant("alt");
        status = firstFailure(status, e2e.runVariant(args));
        out.println(GuideText.fold("셋째 구성(가입 승인, 방문자 IP 전달과 국내 IP 목록)으로 데모 사이트를 다시 실행합니다…"));
        e2e.switchVariant("guarded");
        status = firstFailure(status, e2e.runVariant(args));
        out.println(GuideText.fold("넷째 구성(물건과 디지털 콘텐츠를 판매하는 사이트)으로 데모 사이트를 다시 실행합니다…"));
        e2e.switchVariant("selling");
        return firstFailure(status, e2e.runVariant(args));
    }

    /** 앞의 구성이 실패했으면 그 종료 코드, 아니면 이번 구성의 종료 코드. */
    static int firstFailure(int earlier, int current) {
        return earlier == Exit.OK ? current : earlier;
    }

    private static void closeAll(List<Lane> lanes) {
        for (Lane lane : lanes) {
            lane.close();
        }
    }

    /** 다른 스택의 기록을 스택 순서대로 이어 찍는다. */
    private static void printLogs(Context context, List<Lane> lanes) {
        PrintStream out = context.out();
        for (Lane lane : lanes) {
            out.printf("== %s 스택의 기록(%s)%n", lane.e2e()
                    .stack()
                    .label(),
                    context.root()
                            .relativize(lane.log()));
            out.flush();
            lane.e2e()
                    .out()
                    .flush();
            try {
                Files.copy(lane.log(), out);
            } catch (IOException e) {
                out.println("기록을 읽지 못했습니다: " + e.getMessage());
            }
            out.flush();
        }
    }

    /** 첫 스택과 함께 도는 다른 스택 하나. 알림과 하위 프로세스의 출력은 모두 {@code <상태 폴더>/run.log}에 덧붙인다. */
    private static final class Lane {

        private final E2eReal e2e;
        private final Path log;
        private final PrintStream stream;
        private @Nullable Thread thread;
        private volatile int status = Exit.FAIL;

        private Lane(E2eReal e2e, Path log, PrintStream stream) {
            this.e2e = e2e;
            this.log = log;
            this.stream = stream;
        }

        /** 기록 파일을 닫는다(스택의 테스트가 끝나고 기록을 찍은 뒤). */
        void close() {
            stream.close();
        }

        static Lane open(Context context, Stack stack) {
            Path log = stack.stateDir(context.root())
                    .resolve("run.log");
            PrintStream stream;
            try {
                Files.createDirectories(log.getParent());
                Files.writeString(log, "", StandardCharsets.UTF_8);
                // 하위 프로세스도 같은 파일에 덧붙이므로 이어 쓰기로 연다
                stream = new PrintStream(new FileOutputStream(log.toFile(), true), true, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Map<String, String> env = new LinkedHashMap<>(context.env());
            // 프론트 빌드와 jar는 첫 스택이 만들었다
            env.put("KASL_E2E_SKIP_BUILD", "1");
            Context own = new Context(context.workspace(), context.cwd(), env, stream, stream, context.cleanups());
            return new Lane(new E2eReal(own, stack, log), log, stream);
        }

        E2eReal e2e() {
            return e2e;
        }

        Path log() {
            return log;
        }

        int status() {
            return status;
        }

        void start(List<String> args) {
            Thread started = new Thread(() -> {
                try {
                    status = stages(e2e, args);
                } catch (DevToolException e) {
                    report(e.getMessage());
                    status = e.exitCode() == Exit.OK ? Exit.FAIL : e.exitCode();
                } catch (InterruptedException e) {
                    report("중단되었습니다");
                    status = Exit.FAIL;
                } catch (RuntimeException e) {
                    report(e.toString());
                    status = Exit.FAIL;
                }
            }, "e2e-real-" + e2e.stack()
                    .name());
            started.start();
            thread = started;
        }

        private void report(@Nullable String message) {
            if (message != null && !message.isEmpty()) {
                e2e.out()
                        .println(message);
            }
            e2e.out()
                    .flush();
        }

        void join() throws InterruptedException {
            Thread started = thread;
            if (started != null) {
                started.join();
            }
        }
    }
}
