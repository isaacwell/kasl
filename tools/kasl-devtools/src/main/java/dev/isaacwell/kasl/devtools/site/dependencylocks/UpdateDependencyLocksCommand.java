package dev.isaacwell.kasl.devtools.site.dependencylocks;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * 사이트 저장소의 {@code update dependency-locks}. 의존성을 바꾼 뒤(모듈을 더함, KASL 버전 올리기, 라이브러리 추가) 잠금 파일을 다시 쓴다.
 *
 * <pre>
 *   ./kasl update dependency-locks [backend | frontend]
 *       backend:  ./gradlew backend:dependencies --write-locks (backend/gradle.lockfile)
 *       frontend: frontend/에서 npm install (frontend/package-lock.json)
 * </pre>
 *
 * <ul>
 * <li>대상을 적지 않으면 백엔드 다음 프론트를 차례로 돈다. 백엔드가 실패하면 멈춘다.
 * <li>백엔드는 빌드({@code build --write-locks})가 아니라 의존성 목록 작업으로 잠금 파일을 쓴다: 빌드는 끝까지 통과해야 잠금 파일을 쓰는데, 모듈을 더하거나 KASL 버전을 올린
 * 직후에는 프론트의 API 타입을 아직 다시 만들지 않아 프론트 검사에서 실패한다. 의존성 목록 작업은 백엔드의 모든 구성(configuration)을 해석하기만 하므로 잠금 파일이 없는 첫 실행에서도 같은
 * 결과다.
 * <li>사이트에는 의존성 검증 파일이 없다(KASL 저장소만 쓴다). 검증 파일까지 다시 쓰는 것은 KASL 저장소의 같은 명령이다.
 * </ul>
 */
public final class UpdateDependencyLocksCommand implements CommandAction {

    /** 대상을 적지 않았을 때의 고정 인자. 사용자 인자와 겹치지 않게 낱말이 아닌 것을 쓴다. */
    static final String BOTH = "<both>";

    static final String BACKEND = "backend";

    static final String FRONTEND = "frontend";

    static final String USAGE = """
            사용법: ./kasl update dependency-locks [backend | frontend]
              ./kasl update dependency-locks            백엔드 뒤에 프론트
              ./kasl update dependency-locks backend    ./gradlew backend:dependencies --write-locks (backend/gradle.lockfile)
              ./kasl update dependency-locks frontend   frontend/에서 npm install (package-lock.json)""";

    /** 한 단계를 돌리고 종료 코드를 받는다. 테스트는 가짜를 끼워 명령줄을 비교한다. */
    @FunctionalInterface
    public interface Steps {

        /**
         * 명령을 돌리고 종료 코드를 돌려준다.
         *
         * @param command
         *            명령
         * @param dir
         *            작업 폴더
         */
        int run(List<String> command, Path dir);
    }

    private final Steps steps;

    private final boolean windows;

    public UpdateDependencyLocksCommand() {
        this(UpdateDependencyLocksCommand::system, Os.isWindows());
    }

    UpdateDependencyLocksCommand(Steps steps, boolean windows) {
        this.steps = steps;
        this.windows = windows;
    }

    /** 등록할 경로: {@code update dependency-locks}, {@code … backend}, {@code … frontend}. */
    public static List<Command> commands() {
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        UpdateDependencyLocksCommand update = new UpdateDependencyLocksCommand();
        return List.of(
                new Alias("update dependency-locks", update, List.of(BOTH),
                        "의존성을 변경한 뒤 잠금 파일을 다시 작성합니다(backend/gradle.lockfile, frontend/package-lock.json)", USAGE,
                        Section.BUILD_TEST, site),
                new Alias("update dependency-locks backend", update, List.of(BACKEND),
                        "Gradle 잠금 파일을 다시 작성합니다(./gradlew backend:dependencies --write-locks)", USAGE,
                        Section.BUILD_TEST,
                        site),
                new Alias("update dependency-locks frontend", update, List.of(FRONTEND),
                        "frontend/의 package-lock.json을 다시 작성합니다(npm install)", USAGE, Section.BUILD_TEST, site));
    }

    @Override
    public int run(Context context, List<String> args) {
        String target = args.isEmpty() ? BOTH : args.getFirst();
        if (args.size() > 1) {
            throw DevToolException.usage("모르는 인자: " + String.join(" ", args.subList(1, args.size())) + "\n" + USAGE);
        }
        Path root = context.root();
        return switch (target) {
            case BACKEND -> backend(context, root);
            case FRONTEND -> frontend(context, root);
            case BOTH -> {
                int code = backend(context, root);
                yield code != Exit.OK ? code : frontend(context, root);
            }
            default -> throw DevToolException.usage("모르는 대상: " + target + " (backend 또는 frontend)\n" + USAGE);
        };
    }

    private int backend(Context context, Path root) {
        return step(context, List.of(root.resolve(windows ? "gradlew.bat" : "gradlew")
                .toString(), "backend:dependencies", "--write-locks"), root);
    }

    private int frontend(Context context, Path root) {
        return step(context, List.of(Tools.npm(), "install"), root.resolve("frontend"));
    }

    private int step(Context context, List<String> command, Path dir) {
        context.out()
                .println("== " + String.join(" ", command));
        context.out()
                .flush();
        return steps.run(command, dir);
    }

    private static int system(List<String> command, Path dir) {
        return Proc.of(command)
                .dir(dir)
                .run()
                .exitCode();
    }
}
