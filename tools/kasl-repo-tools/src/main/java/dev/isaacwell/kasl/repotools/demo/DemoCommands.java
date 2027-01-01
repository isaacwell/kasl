package dev.isaacwell.kasl.repotools.demo;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.InstalledModules;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.rundev.DevApp;
import dev.isaacwell.kasl.devtools.site.rundev.DevAppSettings;
import dev.isaacwell.kasl.devtools.site.rundev.RunDevSettings;
import dev.isaacwell.kasl.repotools.e2ereal.E2eReal;
import dev.isaacwell.kasl.repotools.rundev.RepoRunDevCommand;

/**
 * KASL 저장소의 {@code demo …}: 데모 사이트를 이 PC에서 실행한다. 사이트의 {@code start}·{@code stop}·{@code status}·{@code restart}·
 * {@code reset}·{@code dev}와 같은 코드({@link DevApp})에 데모의 값을 준다. 구성은 {@code default}, {@code ai-invite}(AI 켬, 초대 가입),
 * {@code selling}(판매하는 사이트. 상점과 주문·결제)이다.
 */
public final class DemoCommands {

    /** AI를 켜고 초대 가입으로 바꾼 구성(실제 서버 E2E의 둘째 구성과 같은 값). */
    public static final String AI_INVITE = "ai-invite";

    /** 판매하는 사이트의 구성. 백엔드의 프로필과 함께 화면도 판매하는 사이트로 빌드한다. */
    public static final String SELLING = "selling";

    /** {@code --config selling}과 같은 옵션. */
    private static final String SELLING_OPTION = "--selling";

    static final String USAGE = """
            사용법: ./kasl-repo demo start [--no-app] [--config default|ai-invite|selling | --selling] [--skip-build] [--setup-link] [--app-port N]
                   ./kasl-repo demo stop | status | reset
                   ./kasl-repo demo restart [--config default|ai-invite|selling | --selling] [--skip-build] [--setup-link] [--app-port N]
                   ./kasl-repo demo dev [옵션은 ./kasl-repo help demo dev]
              이 PC의 개발용 실행입니다(데모 사이트). 실제 서버 E2E(test e2e demo)와는 컨테이너와 데이터가 따로입니다.
              start      개발용 컨테이너(PostgreSQL, imgproxy, 이메일 수신 mailpit)를 실행하고 실행 jar(화면 포함)를 빌드해 앱(백엔드)을 실행해 둡니다
                         --no-app이면 개발용 컨테이너만 실행하고, IDE의 앱에 필요한 값을 모두 담은 build/run-dev/ide.env를 작성합니다
                         앱이 보내는 이메일은 외부로 나가지 않고 mailpit이 받습니다. 끝에 알리는 "이메일 보기" 주소에서 확인합니다
                         --config ai-invite면 AI를 켜고 가입을 초대 가입으로 둡니다(기본 default)
                         --selling이면 판매하는 사이트로 실행합니다(--config selling과 같습니다). 상점과 주문·결제 화면이 추가되고 결제는 모의 결제를 사용하므로 결제대행사의 키가 필요하지 않습니다
              stop       앱(백엔드)과 개발용 컨테이너를 멈춥니다. 데이터는 남습니다
              status     실행 중인 것과 주소, 구성, 첫 관리자 설정 링크의 위치
              restart    다시 빌드하고 앱(백엔드)만 다시 실행합니다(--skip-build면 빌드 없이). 데이터는 그대로이고, --config·--app-port가 없으면 구성과 포트도 그대로입니다
              reset      데이터(DB 볼륨, 업로드한 파일, 기록과 상태 파일)를 지웁니다. 실행 중이면 거부합니다(먼저 stop)
              dev        개발용 컨테이너, 백엔드, Vite 개발 서버를 이 터미널에서 함께 실행합니다(Ctrl+C로 끝냅니다)""";

    private DemoCommands() {
    }

    /** 등록할 명령. */
    public static List<Command> commands() {
        return List.of(
                new DemoCommand("demo start", "이 PC에서 데모 사이트를 실행해 둡니다(--no-app이면 개발용 컨테이너만)", DemoCommands::start),
                new DemoCommand("demo stop", "이 PC에서 실행해 둔 데모 앱과 개발용 컨테이너를 멈춥니다(데이터는 남습니다)", DemoCommands::stop),
                new DemoCommand("demo status", "이 PC에서 실행해 둔 데모 사이트와 주소를 보여 줍니다", DemoCommands::status),
                new DemoCommand("demo restart", "다시 빌드하고 데모 앱만 다시 실행합니다(--config로 구성을 바꿉니다)", DemoCommands::restart),
                new DemoCommand("demo reset", "이 PC의 데모 개발용 데이터(DB, 업로드한 파일)를 지웁니다", DemoCommands::reset),
                new RepoRunDevCommand());
    }

    /** 데모의 {@code start}·{@code restart} 설정: 빌드는 데모 프론트까지 만들어 jar에 넣는다. */
    public static DevAppSettings settings(Path root, Path gradlew, String npm, InstalledModules.State modules) {
        RunDevSettings dev = RepoRunDevCommand.settings(root, gradlew, npm, modules);
        Path frontend = root.resolve("frontend");
        List<RunDevSettings.Step> prepare = new ArrayList<>();
        if (modules != InstalledModules.State.CURRENT) {
            prepare.add(new RunDevSettings.Step(FrontendModules.ciCommand(npm), frontend, FrontendModules.notice(root,
                    frontend, modules)));
        }
        prepare.add(new RunDevSettings.Step(List.of("node", frontend.resolve("scripts/link-demo-site.js")
                .toString()), root));
        prepare.add(new RunDevSettings.Step(List.of(npm, "--prefix", frontend.toString(), "run", "build", "-w",
                "@isaacwell/kasl"), root));
        Map<String, List<String>> configs = new LinkedHashMap<>();
        configs.put(DevApp.DEFAULT_CONFIG, List.of());
        configs.put(AI_INVITE, E2eReal.AI_INVITE_ARGS);
        configs.put(SELLING, E2eReal.SELLING_ARGS);
        return new DevAppSettings(dev, withDemo(prepare, root, gradlew, npm, "build"), configs,
                Map.of(SELLING, withDemo(prepare, root, gradlew, npm, "build:selling")), USAGE);
    }

    /** 공통 준비 뒤에 데모 프론트(그 npm 스크립트)와 실행 jar를 빌드한다. */
    private static List<RunDevSettings.Step> withDemo(List<RunDevSettings.Step> prepare, Path root, Path gradlew,
            String npm, String script) {
        List<RunDevSettings.Step> steps = new ArrayList<>(prepare);
        steps.add(new RunDevSettings.Step(List.of(npm, "--prefix", root.resolve("examples/demo-site/frontend")
                .toString(), "run", script), root));
        steps.add(new RunDevSettings.Step(List.of(gradlew.toString(), "--quiet", ":demo-site:bootDevJar"), root));
        return steps;
    }

    /** {@code --selling}을 {@code --config selling}으로 변경한다. */
    static List<String> expand(List<String> args) {
        if (!args.contains(SELLING_OPTION)) {
            return args;
        }
        if (args.stream()
                .anyMatch(arg -> arg.equals("--config") || arg.startsWith("--config="))) {
            throw DevToolException.usage(SELLING_OPTION + "과 --config는 함께 사용할 수 없습니다\n" + USAGE);
        }
        return args.stream()
                .flatMap(arg -> arg.equals(SELLING_OPTION) ? Stream.of("--config", SELLING) : Stream.of(arg))
                .toList();
    }

    private static DevApp app(Context context) {
        Tools.require("podman");
        Tools.require("node");
        Tools.require(Tools.npm());
        Path root = context.root();
        return new DevApp(context,
                settings(root, Tools.gradlew(root), Tools.npm(), FrontendModules.state(root.resolve("frontend"))));
    }

    private static int start(Context context, List<String> args) throws InterruptedException {
        return app(context).start(expand(args));
    }

    private static int restart(Context context, List<String> args) throws InterruptedException {
        return app(context).restart(expand(args));
    }

    private static int stop(Context context, List<String> args) {
        requireNoArgs(args);
        return app(context).stop();
    }

    private static int status(Context context, List<String> args) {
        requireNoArgs(args);
        return app(context).status();
    }

    private static int reset(Context context, List<String> args) {
        requireNoArgs(args);
        return app(context).reset();
    }

    private static void requireNoArgs(List<String> args) {
        if (!args.isEmpty()) {
            throw DevToolException.usage("모르는 인자입니다: " + args.getFirst() + "\n" + USAGE);
        }
    }

    /** 하위 명령이 하는 일. */
    @FunctionalInterface
    interface Action {

        int run(Context context, List<String> args) throws InterruptedException;
    }

    /** 하위 명령 하나(이름, 요약, 하는 일). */
    private record DemoCommand(String name, String summary, Action action) implements Command {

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
        public int run(Context context, List<String> args) throws Exception {
            return action.run(context, args);
        }
    }
}
