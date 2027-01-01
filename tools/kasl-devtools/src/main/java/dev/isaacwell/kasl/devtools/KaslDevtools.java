package dev.isaacwell.kasl.devtools;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.ServiceLoader;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandProvider;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Dispatcher;
import dev.isaacwell.kasl.devtools.core.Signals;

/**
 * kasl-devtools의 진입점. 클래스패스의 명령 제공자({@link CommandProvider})를 {@link ServiceLoader}로 모두 찾아 나눠 준다: 프레임워크의 명령
 * ({@link FrameworkCommands})과, 사이트가 권장 인프라를 쓰면({@code kaslInfra=recommended}) 함께 설치되는 권장 인프라의 명령. KASL 저장소는 검사 명령까지 더한
 * kasl-repo-tools의 {@code KaslDev}를 쓴다. 프로그램 이름은 {@link #PROGRAM}이다.
 */
public final class KaslDevtools {

    /**
     * 사이트 Gradle 플러그인이 시작 스크립트의 JVM 옵션으로 주는 사이트의 {@code kaslInfra} 값({@code -Dkasl.infra=none}). {@code none}이면 모르는 명령에
     * 권장 인프라 안내를 덧붙인다.
     */
    public static final String INFRA_PROPERTY = "kasl.infra";

    /** {@code kaslInfra=none}인 사이트에서 모르는 명령을 쳤을 때 덧붙이는 안내. */
    static final String NONE_HINT = "이 사이트는 권장 인프라를 사용하지 않습니다(gradle.properties의 kaslInfra=none). 배포·서버 도구 같은 권장 인프라의 명령을 사용하려면"
            + " kaslInfra=recommended로 변경하고 다시 실행하세요";

    /** 사용법과 안내에 찍는 프로그램 이름. 리눅스·macOS 셸과 PowerShell에서 그대로 통하고, cmd.exe에서는 앞의 {@code ./}만 뺀다. */
    public static final String PROGRAM = "./kasl";

    private KaslDevtools() {
    }

    public static void main(String[] args) {
        System.exit(run(PROGRAM, List.of(), args));
    }

    /** 클래스패스의 모든 제공자의 명령. 제공자는 {@link CommandProvider#order()}, 같으면 클래스 이름 순이다. */
    public static List<Command> commands() {
        List<CommandProvider> providers = new ArrayList<>();
        ServiceLoader.load(CommandProvider.class, KaslDevtools.class.getClassLoader())
                .forEach(providers::add);
        return commands(providers);
    }

    /** 주어진 제공자의 명령을 차례대로 잇는다. (경로, 작업 트리 종류)가 겹쳐도 여기서는 거르지 않는다({@link Dispatcher}가 거부한다). */
    static List<Command> commands(List<CommandProvider> providers) {
        List<CommandProvider> sorted = new ArrayList<>(providers);
        sorted.sort(Comparator.comparingInt(CommandProvider::order)
                .thenComparing(provider -> provider.getClass()
                        .getName()));
        List<Command> commands = new ArrayList<>();
        for (CommandProvider provider : sorted) {
            commands.addAll(provider.commands());
        }
        return commands;
    }

    /** 모르는 명령에 덧붙일 안내. {@code kaslInfra=none}인 사이트만 있다. */
    static @Nullable String unknownCommandHint(@Nullable String infra) {
        return "none".equals(infra) ? NONE_HINT : null;
    }

    /**
     * 신호 처리와 종료 훅을 걸고 {@link #commands()}에 {@code extra}를 이어 나눠 준다. 다른 진입점(kasl-repo-tools)이 자기 명령을 더해 부른다. 같은 경로의 명령을
     * 덮어쓰지 않는다: 작업 트리 종류({@link Command#workspaces()})가 다르면 함께 등록되고(KASL 저장소의 {@code pull images}와 사이트의
     * {@code pull images}), 디스패처가 지금 종류의 것만 쓴다. (경로, 종류)가 겹치면 시작하지 않는다.
     *
     * @return 종료 코드. {@code System.exit}은 부른 쪽이 한다
     */
    public static int run(String program, List<Command> extra, String[] args) {
        Cleanups.installShutdownHook();
        Signals.install();
        List<Command> all = new ArrayList<>(commands());
        all.addAll(extra);
        int code = new Dispatcher(program, all, unknownCommandHint(System.getProperty(INFRA_PROPERTY))).dispatch(
                Context.system(), args);
        System.out.flush();
        System.err.flush();
        return code;
    }
}
