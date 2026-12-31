package dev.isaacwell.kasl.devtools.site.devrun;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.rundev.DevApp;
import dev.isaacwell.kasl.devtools.site.rundev.RunDevCommand;

/**
 * 사이트 저장소의 개발용 실행 명령(이 PC): {@code start}, {@code stop}, {@code status}, {@code restart}, {@code reset}, {@code dev}.
 * 하는 일은 {@link DevApp}과 {@code RunDev}다.
 */
public final class DevRunCommands {

    static final String USAGE = """
            사용법: ./kasl start [--no-app] [--skip-build] [--setup-link] [--app-port N]
                   ./kasl stop | status | reset
                   ./kasl restart [--skip-build] [--setup-link] [--app-port N]
                   ./kasl dev [옵션은 ./kasl help dev]
              이 PC의 개발용 실행입니다. 운영 서버와는 관계없습니다.
              start      개발용 컨테이너(PostgreSQL, imgproxy, 이메일 수신 mailpit)를 실행하고 실행 jar(화면 포함)를 빌드해 앱(백엔드)을 실행해 둡니다
                         --no-app이면 개발용 컨테이너만 실행하고, IDE의 앱에 필요한 값을 모두 담은 build/run-dev/ide.env를 작성합니다
                         앱이 보내는 이메일은 외부로 나가지 않고 mailpit이 받습니다. 끝에 알리는 "이메일 보기" 주소에서 확인합니다
              stop       앱(백엔드)과 개발용 컨테이너를 중지합니다. 데이터(DB, 업로드한 파일)는 남습니다
              status     실행 중인 것과 주소, 첫 관리자 설정 링크의 위치
              restart    다시 빌드하고 앱(백엔드)만 다시 실행합니다(--skip-build면 빌드 없이). 데이터와 포트는 그대로입니다
              reset      데이터(DB 볼륨, 업로드한 파일, 기록과 상태 파일)를 삭제합니다. 실행 중이면 거부합니다(먼저 stop)
              dev        개발용 컨테이너, 백엔드, Vite 개발 서버를 이 터미널에서 함께 실행합니다(Ctrl+C로 끝냅니다)
              start·dev는 같은 개발용 컨테이너와 데이터를 사용합니다. 함께 실행하지는 않습니다""";

    private DevRunCommands() {
    }

    /** 등록할 명령. */
    public static List<Command> commands() {
        return List.of(
                new DevRunCommand("start", "이 PC에서 사이트를 실행해 둡니다(--no-app이면 개발용 컨테이너만)", DevRunCommands::start),
                new DevRunCommand("stop", "이 PC에서 실행해 둔 앱과 개발용 컨테이너를 중지합니다(데이터는 남습니다)", DevRunCommands::stop),
                new DevRunCommand("status", "이 PC에서 실행해 둔 것과 주소를 표시합니다", DevRunCommands::status),
                new DevRunCommand("restart", "다시 빌드하고 앱(백엔드)만 다시 실행합니다", DevRunCommands::restart),
                new DevRunCommand("reset", "이 PC의 개발용 데이터(DB, 업로드한 파일)를 삭제합니다", DevRunCommands::reset),
                new RunDevCommand());
    }

    private static DevApp app(Context context) {
        Tools.require("podman");
        return new DevApp(context, RunDevCommand.startSettings(context.root(), Tools.gradlew(context.root()), USAGE));
    }

    private static int start(Context context, List<String> args) throws InterruptedException {
        return app(context).start(args);
    }

    private static int restart(Context context, List<String> args) throws InterruptedException {
        return app(context).restart(args);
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

    /** 명령이 하는 일. */
    @FunctionalInterface
    interface Action {

        int run(Context context, List<String> args) throws InterruptedException;
    }

    /** 명령의 이름과 하는 일. */
    private record DevRunCommand(String name, String summary, Action action) implements Command {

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
            return EnumSet.of(Workspace.Kind.SITE);
        }

        @Override
        public int run(Context context, List<String> args) throws Exception {
            return action.run(context, args);
        }
    }
}
