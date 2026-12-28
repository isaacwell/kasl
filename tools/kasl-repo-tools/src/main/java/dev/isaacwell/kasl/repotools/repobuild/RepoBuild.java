package dev.isaacwell.kasl.repotools.repobuild;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.FrontendModules;
import dev.isaacwell.kasl.devtools.core.GeneratedFiles;
import dev.isaacwell.kasl.devtools.core.Os;
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.checkpublicapi.PublicApiFiles;

/**
 * KASL 저장소의 {@code build}, {@code test unit}, {@code format}. 백엔드는 Gradle, 프론트는 npm 작업 공간({@code frontend/})과 데모 사이트의
 * 프론트다.
 *
 * <pre>
 *   ./kasl-repo build [backend [--rerun-tests] [gradle 인자…] | frontend]   ./gradlew build → npm --prefix frontend run check(데모 검사 포함)
 *   ./kasl-repo test unit [backend [gradle 인자…] | frontend]    ./gradlew test → npm --prefix frontend run test, 데모 test:only
 *   ./kasl-repo format [backend | frontend]                      ./gradlew spotlessApply → npm run format(코어 작업 공간, 데모)
 * </pre>
 *
 * <ul>
 * <li>대상을 적지 않으면 백엔드 다음 프론트를 차례로 돌리고, 먼저 실패한 곳에서 멈춘다. 대상 없이 인자를 주면 사용법 오류다(어느 도구로 갈지 모호하다).
 * <li>{@code build backend --rerun-tests}는 Gradle 작업 맨 앞에 {@code cleanTest}를 둔다({@code ./gradlew cleanTest build}): 이전
 * 실행의 테스트 결과를 다시 쓰지 않고 테스트를 처음부터 돌린다(전체 검사의 backend 단계와 같다). Gradle 인자 뒤에 붙이면 {@code build}보다 늦게 돌아 소용이 없어 옵션으로 둔다.
 * <li>백엔드 대상의 남은 인자는 Gradle 명령 뒤에 그대로 붙인다. Windows에서는 {@code gradlew.bat}가 배치 해석으로 바꿔 버리는 글자({@link #WINDOWS_UNSAFE})가
 * 든 인자를 실행 전에 거부한다.
 * <li>프론트 대상은 인자를 받지 않는다: {@code npm run check}는 여러 스크립트를 잇고 {@code -- 인자}는 마지막 것에만 붙는다.
 * <li>{@code frontend/node_modules}가 없으면 {@code npm ci --ignore-scripts}를 먼저 한다({@link FrontendModules}). 데모 사이트의 프론트는
 * 이 폴더를 가리키는 링크({@code frontend/scripts/link-demo-site.js})를 쓰므로 따로 설치하지 않는다. 있지만 잠금 파일과 맞지 않는 경우는 판단하지 않는다.
 * <li>커밋하는 생성 파일(코어의 API 타입 {@code frontend/packages/kasl/src/*}{@code /generated/schema.ts}, 데모의
 * {@code site-api.ts}·{@code build-settings.ts})은 백엔드 빌드가 다시 만든다(루트의 {@code generateCoreApiTypes}·
 * {@code generateDemoApiTypes}, 데모의 {@code generateBuildSettings}). 이 명령은 빌드 전후로 그 폴더를 비교해({@link GeneratedFiles})
 * 바뀌었으면 끝에(빌드가 실패해도) 알린다. {@code build frontend}는 API 명세가 필요 없고 API 타입을 다시 만들지 않는다. 사이트용 API
 * 목록({@value PublicApiFiles#DIR})은 백엔드 빌드가 Java와 설정을, 프론트 빌드가 export를 다시 만든다(목록을 처음 만든 뒤부터).
 * <li>{@code --check-generated}({@code build}, {@code build backend}, {@code build frontend}만): 바뀐 생성 파일이 있으면 빌드가 통과해도
 * 1로 끝낸다. 전체 검사의 backend·frontend 단계가 쓴다. Gradle에는 넘기지 않는다.
 * </ul>
 */
public final class RepoBuild implements CommandAction {

    /** 하는 일. */
    public enum Mode {
        BUILD, TEST, FORMAT
    }

    /** 대상을 적지 않았을 때의 고정 인자. 사용자가 칠 만한 인자와 겹치지 않는 값을 쓴다. */
    static final String BOTH = "<both>";

    static final String BACKEND = "backend";

    /** {@code build backend}의 옵션: 테스트를 처음부터 돌린다({@code cleanTest}를 맨 앞에). */
    static final String RERUN_TESTS = "--rerun-tests";

    static final String FRONTEND = "frontend";

    /** Windows의 {@code gradlew.bat}에 안전하게 넘길 수 없는 글자. */
    static final String WINDOWS_UNSAFE = "\"%^&|<>";

    /** 커밋하는 생성 파일의 폴더. */
    static final List<String> GENERATED_DIRS = List.of("frontend/packages/kasl/src/*/generated",
            "examples/demo-site/frontend/src/generated", PublicApiFiles.DIR);

    static final String CHECK_GENERATED_ONLY = GeneratedFiles.CHECK_OPTION
            + "는 ./kasl-repo build, ./kasl-repo build backend, ./kasl-repo build frontend에만 씁니다";

    static final String FRONTEND_ARGS = "npm 명령에는 인자를 넘기지 않습니다. npm 명령은 frontend/에서 직접 실행하세요";

    /** 사용법 끝에 붙이는 프론트 의존성 안내. */
    static final String MODULES_NOTE = "\n\n  프론트 대상은 frontend/node_modules가 없으면 npm ci를 먼저 실행합니다. 폴더가 있으면 잠금 파일과 맞는지는 보지"
            + " 않으므로,\n  package-lock.json이 바뀌었으면 frontend/node_modules 폴더를 지운 뒤 다시 실행하세요.";

    static final String BUILD_USAGE = """
            사용법: ./kasl-repo build [--check-generated] [backend [--rerun-tests] [--check-generated] [gradle 인자…] | frontend [--check-generated]]
              ./kasl-repo build                    백엔드(./gradlew build) 뒤에 프론트(npm --prefix frontend run check, 데모 검사 포함)
              ./kasl-repo build backend [인자…]    ./gradlew build [인자…]  예: ./kasl-repo build backend --offline
                --rerun-tests                 앞선 결과를 쓰지 않고 테스트를 처음부터 돌립니다(./gradlew cleanTest build)
              ./kasl-repo build frontend           npm --prefix frontend run check (API 타입은 build backend가 다시 만듭니다)
              --check-generated                    생성 파일이 다시 만든 것과 다르면 실패합니다(check all이 씁니다)

              백엔드 빌드는 모듈과 데모의 테스트가 뽑은 API 명세로 코어(frontend/packages/kasl/src/*/generated)와
              데모(examples/demo-site/frontend/src/generated)의 생성 파일을 다시 만듭니다. 사이트용 API 목록(scripts/public-api)은
              백엔드 빌드가 Java와 설정을, 프론트 빌드가 export를 다시 만듭니다. 바뀌면 끝에 알립니다. 함께 커밋하세요.
              (API 타입을 만들 때 Node와 frontend/node_modules를 씁니다. node_modules가 없으면 npm ci에 네트워크가 필요합니다)"""
            + MODULES_NOTE;

    static final String TEST_USAGE = """
            사용법: ./kasl-repo test unit [backend [gradle 인자…] | frontend]
              ./kasl-repo test unit                      백엔드(./gradlew test) 뒤에 프론트(npm --prefix frontend run test, 데모 test:only)
              ./kasl-repo test unit backend [인자…]      ./gradlew test [인자…]  예: ./kasl-repo test unit backend --tests '*Policy*'
              ./kasl-repo test unit frontend             npm --prefix frontend run test, 데모 사이트의 test:only"""
            + MODULES_NOTE;

    static final String FORMAT_USAGE = """
            사용법: ./kasl-repo format [backend | frontend]
              ./kasl-repo format              백엔드(./gradlew spotlessApply) 뒤에 프론트(npm run format: frontend/, 데모 사이트)
              ./kasl-repo format backend      ./gradlew spotlessApply [인자…]
              ./kasl-repo format frontend     npm --prefix frontend run format, 데모 사이트의 format""" + MODULES_NOTE;

    /** 한 단계를 돌리고 종료 코드를 받는다. 테스트는 가짜를 넣어 명령줄을 비교한다. */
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

    private final Mode mode;

    private final Steps steps;

    private final boolean windows;

    public RepoBuild(Mode mode) {
        this(mode, RepoBuild::system, Os.isWindows());
    }

    RepoBuild(Mode mode, Steps steps, boolean windows) {
        this.mode = mode;
        this.steps = steps;
        this.windows = windows;
    }

    /**
     * 등록할 명령: {@code build}, {@code test unit}, {@code format}과 각각의 {@code backend}·{@code frontend}.
     */
    public static List<Command> commands() {
        Set<Workspace.Kind> kasl = EnumSet.of(Workspace.Kind.KASL);
        RepoBuild build = new RepoBuild(Mode.BUILD);
        RepoBuild test = new RepoBuild(Mode.TEST);
        RepoBuild format = new RepoBuild(Mode.FORMAT);
        return List.of(
                new Alias("build", build, List.of(BOTH), "백엔드(./gradlew build)와 프론트(npm run check)를 빌드하고 검사합니다",
                        BUILD_USAGE, Section.BUILD_TEST, kasl),
                new Alias("build backend", build, List.of(BACKEND), "백엔드만 빌드하고 검사합니다(뒤의 인자는 Gradle에 넘깁니다)",
                        BUILD_USAGE, Section.BUILD_TEST, kasl),
                new Alias("build frontend", build, List.of(FRONTEND), "프론트만 빌드하고 검사합니다(데모 사이트 포함)", BUILD_USAGE,
                        Section.BUILD_TEST, kasl),
                new Alias("test unit", test, List.of(BOTH), "백엔드와 프론트의 단위·통합 테스트를 실행합니다", TEST_USAGE,
                        Section.BUILD_TEST, kasl),
                new Alias("test unit backend", test, List.of(BACKEND), "백엔드 테스트만 실행합니다(뒤의 인자는 Gradle에 넘깁니다)",
                        TEST_USAGE, Section.BUILD_TEST, kasl),
                new Alias("test unit frontend", test, List.of(FRONTEND), "프론트 테스트만 실행합니다(데모 사이트 포함)", TEST_USAGE,
                        Section.BUILD_TEST, kasl),
                new Alias("format", format, List.of(BOTH), "백엔드와 프론트의 포맷을 맞춥니다", FORMAT_USAGE, Section.BUILD_TEST,
                        kasl),
                new Alias("format backend", format, List.of(BACKEND), "백엔드의 포맷을 맞춥니다(./gradlew spotlessApply)",
                        FORMAT_USAGE, Section.BUILD_TEST, kasl),
                new Alias("format frontend", format, List.of(FRONTEND), "프론트의 포맷을 맞춥니다(npm run format)", FORMAT_USAGE,
                        Section.BUILD_TEST, kasl));
    }

    @Override
    public int run(Context context, List<String> givenArgs) {
        List<String> args = new ArrayList<>(givenArgs);
        boolean checkGenerated = args.remove(GeneratedFiles.CHECK_OPTION);
        if (checkGenerated) {
            if (mode != Mode.BUILD) {
                throw DevToolException.usage(CHECK_GENERATED_ONLY + "\n" + usage());
            }
        }
        if (mode != Mode.BUILD) {
            return dispatch(context, args);
        }
        Path root = context.root();
        GeneratedFiles.Snapshot before = GeneratedFiles.snapshot(root, GENERATED_DIRS);
        int code = Exit.FAIL;
        try {
            code = dispatch(context, args);
        } finally {
            List<String> changed = GeneratedFiles.changes(before, GeneratedFiles.snapshot(root, GENERATED_DIRS));
            if (checkGenerated && !changed.isEmpty()) {
                context.err()
                        .println(GeneratedFiles.failure(changed));
                if (code == Exit.OK) {
                    code = Exit.FAIL;
                }
            } else {
                GeneratedFiles.announce(context.out(), changed);
            }
        }
        return code;
    }

    private int dispatch(Context context, List<String> args) {
        String target = args.isEmpty() ? BOTH : args.getFirst();
        List<String> rest = args.isEmpty() ? List.of() : args.subList(1, args.size());
        Path root = context.root();
        return switch (target) {
            case BACKEND -> backend(context, root, rest);
            case FRONTEND -> {
                if (!rest.isEmpty()) {
                    throw DevToolException.usage(FRONTEND_ARGS);
                }
                yield frontend(context, root);
            }
            case BOTH -> {
                if (!rest.isEmpty()) {
                    throw DevToolException.usage("대상(backend|frontend)을 적지 않으면 인자를 넘길 수 없습니다. 예: ./kasl-repo "
                            + path() + " backend " + String.join(" ", rest) + "\n" + usage());
                }
                int code = backend(context, root, List.of());
                yield code != Exit.OK ? code : frontend(context, root);
            }
            default -> throw DevToolException.usage(usage());
        };
    }

    private String path() {
        return switch (mode) {
            case BUILD -> "build";
            case TEST -> "test unit";
            case FORMAT -> "format";
        };
    }

    private String usage() {
        return switch (mode) {
            case BUILD -> BUILD_USAGE;
            case TEST -> TEST_USAGE;
            case FORMAT -> FORMAT_USAGE;
        };
    }

    private int backend(Context context, Path root, List<String> extra) {
        if (windows) {
            for (String arg : extra) {
                String unsafe = unsafe(arg);
                if (unsafe != null) {
                    throw DevToolException.usage("Windows에서는 이 글자를 gradlew.bat에 안전하게 넘길 수 없습니다: " + unsafe
                            + " (인자 " + arg + "). .\\gradlew.bat를 직접 쓰세요");
                }
            }
        }
        List<String> gradleArgs = new ArrayList<>(extra);
        List<String> command = new ArrayList<>();
        command.add(gradlew(root));
        if (mode == Mode.BUILD && gradleArgs.remove(RERUN_TESTS)) {
            command.add("cleanTest");
        }
        command.add(switch (mode) {
            case BUILD -> "build";
            case TEST -> "test";
            case FORMAT -> "spotlessApply";
        });
        command.addAll(gradleArgs);
        return step(context, command, root);
    }

    private int frontend(Context context, Path root) {
        int installed = FrontendModules.ensure(root, root.resolve("frontend"), context.out(), Tools.npm(), steps::run);
        if (installed != Exit.OK) {
            return installed;
        }
        String npm = Tools.npm();
        String demo = "examples/demo-site/frontend";
        List<List<String>> commands = switch (mode) {
            // check에 데모 검사(check:demo)가 들어 있다
            case BUILD -> List.of(List.of(npm, "--prefix", "frontend", "run", "check"));
            case TEST -> List.of(List.of(npm, "--prefix", "frontend", "run", "test"),
                    List.of("node", "frontend/scripts/link-demo-site.js"),
                    List.of(npm, "--prefix", demo, "run", "test:only"));
            case FORMAT -> List.of(List.of(npm, "--prefix", "frontend", "run", "format"),
                    List.of("node", "frontend/scripts/link-demo-site.js"),
                    List.of(npm, "--prefix", demo, "run", "format"));
        };
        for (List<String> command : commands) {
            int code = step(context, command, root);
            if (code != Exit.OK) {
                return code;
            }
        }
        return Exit.OK;
    }

    private int step(Context context, List<String> command, Path dir) {
        context.out()
                .println("== " + String.join(" ", command));
        return steps.run(command, dir);
    }

    private String gradlew(Path root) {
        return root.resolve(windows ? "gradlew.bat" : "gradlew")
                .toString();
    }

    /** 인자에 든 첫 위험 글자. 없으면 null. */
    static @Nullable String unsafe(String arg) {
        for (int i = 0; i < arg.length(); i++) {
            char c = arg.charAt(i);
            if (WINDOWS_UNSAFE.indexOf(c) >= 0) {
                return String.valueOf(c);
            }
        }
        return null;
    }

    private static int system(List<String> command, Path dir) {
        return Proc.of(command)
                .dir(dir)
                .run()
                .exitCode();
    }
}
