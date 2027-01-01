package dev.isaacwell.kasl.devtools.site.sitebuild;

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

/**
 * 사이트 저장소의 {@code build}, {@code test unit}, {@code format}. 백엔드는 Gradle, 프론트는 {@code frontend/}의 npm이다.
 *
 * <pre>
 *   ./kasl build                       ./gradlew build (포맷·린트·컴파일·테스트, 프론트 검사와 빌드, 실행 jar)
 *   ./kasl build backend [인자…]       ./gradlew build -x frontendCheck -x frontendBuild [인자…]
 *   ./kasl build frontend              npm --prefix frontend run check → ./gradlew --quiet :backend:frontendBuild
 *   ./kasl test unit [backend [인자…] | frontend]    ./gradlew test → npm --prefix frontend run test:only
 *   ./kasl format [backend | frontend]                ./gradlew spotlessApply → npm --prefix frontend run format
 * </pre>
 *
 * <ul>
 * <li>{@code build}의 대상을 적지 않으면 {@code ./gradlew build} 하나다. 사이트의 Gradle 빌드가 프론트 검사({@code frontendCheck})와 빌드
 * ({@code frontendBuild})까지 한다. {@code test unit}·{@code format}은 대상을 적지 않으면 백엔드 다음 프론트를 차례로 돌리고, 먼저 실패한 곳에서 멈춘다. 대상 없이
 * 인자를 주면 사용법 오류다(어느 도구로 갈지 모호하다).
 * <li>{@code build backend}는 프론트 작업 둘을 뺀다: {@code bootJar}가 {@code frontendBuild}에 기대므로 {@code frontendCheck}만 빼면 Vite
 * 빌드가 그대로 돈다.
 * <li>{@code build frontend}: 사이트의 {@code npm run check}에는 Vite 빌드가 없어(타입, 린트, 테스트) 뒤에 {@code :backend:frontendBuild}를
 * 돌린다. 이 작업이 {@code build-settings.ts}를 다시 만들고({@code generateBuildSettings}) 관리자 주소 검사를 맡는다. API 명세가 필요 없고, API 타입은 다시
 * 만들지 않는다(커밋된 것을 쓴다).
 * <li>커밋하는 생성 파일({@value #GENERATED_DIR} 아래: API 타입 {@code site-api.ts}, {@code build-settings.ts})은 Gradle 빌드가 다시
 * 만든다(백엔드 테스트가 뽑은 명세로 {@code frontendGenApi}, yaml로 {@code generateBuildSettings}). 이 명령은 빌드 전후로 그 폴더의 내용을
 * 비교해({@link GeneratedFiles}) 바뀌었으면 끝에(빌드가 실패해도) 알린다. 종료 코드는 바꾸지 않는다.
 * <li>{@code --check-generated}({@code build}·{@code build backend}만): 바뀐 생성 파일이 있으면 빌드가 통과해도 1로 끝낸다. 사이트의
 * {@code check all}(곧 CI)이 넘긴다. 다시 만든 파일은 되돌리지 않는다. 대상을 가르기 전에 인자에서 빼므로 Gradle에 넘어가지 않는다.
 * <li>백엔드 대상의 남은 인자는 Gradle 명령 뒤에 그대로 붙인다. Windows에서는 {@code gradlew.bat}가 배치 해석으로 바꿔 버리는 글자({@link #WINDOWS_UNSAFE})가
 * 든 인자를 실행 전에 거부한다. 프론트 대상은 인자를 받지 않는다: {@code npm run check}는 여러 스크립트를 잇고 {@code -- 인자}는 마지막 것에만 붙는다.
 * <li>{@code frontend/node_modules}가 없거나 잠금 파일과 다르면 {@code npm ci --ignore-scripts}를 먼저 한다({@link FrontendModules}.
 * Gradle의 {@code frontendInstall}과 같다. 의존성의 설치 스크립트를 돌리지 않는다).
 * </ul>
 */
public final class SiteBuild implements CommandAction {

    /** 하는 일. */
    public enum Mode {
        BUILD, TEST, FORMAT
    }

    /** 대상을 적지 않았을 때의 고정 인자. 사용자 인자와 겹치지 않게 낱말이 아닌 것을 쓴다. */
    static final String BOTH = "<both>";

    static final String BACKEND = "backend";

    static final String FRONTEND = "frontend";

    /** Windows의 {@code gradlew.bat}에 안전하게 넘길 수 없는 글자. */
    static final String WINDOWS_UNSAFE = "\"%^&|<>";

    /** 커밋하는 생성 파일의 폴더. */
    static final String GENERATED_DIR = "frontend/src/generated";

    static final String CHECK_GENERATED_ONLY = GeneratedFiles.CHECK_OPTION
            + "는 ./kasl build와 ./kasl build backend에만 사용합니다";

    static final String FRONTEND_ARGS = "npm 명령에는 인자를 넘기지 않습니다. npm 명령은 frontend/에서 직접 실행하세요";

    static final String BUILD_USAGE = """
            사용법: ./kasl build [--check-generated] [backend [--check-generated] [gradle 인자…] | frontend]
              ./kasl build                    ./gradlew build (포맷·린트·컴파일·테스트, 프론트 검사와 빌드, 실행 jar)
              ./kasl build backend [인자…]    ./gradlew build -x frontendCheck -x frontendBuild [인자…]  예: ./kasl build backend --offline
              ./kasl build frontend           npm --prefix frontend run check 뒤에 ./gradlew :backend:frontendBuild
                                              (API 타입은 다시 만들지 않습니다. 백엔드 API를 변경했으면 ./kasl build)
              --check-generated               생성 파일이 다시 만든 것과 다르면 실패합니다(check all과 CI가 사용합니다)

              build와 build backend는 백엔드 테스트가 뽑은 API 명세로 frontend/src/generated/site-api.ts를, application.yaml로
              build-settings.ts를 먼저 다시 만듭니다. 변경되면 끝에 알립니다. 함께 커밋하세요.
              (백엔드 빌드는 API 타입을 만들 때 Node와 frontend/node_modules를 사용합니다. 없거나 package-lock.json과 다르면 npm ci에 네트워크가 필요합니다)""";

    static final String TEST_USAGE = """
            사용법: ./kasl test unit [backend [gradle 인자…] | frontend]
              ./kasl test unit                      백엔드(./gradlew test) 뒤에 프론트(npm --prefix frontend run test:only)
              ./kasl test unit backend [인자…]      ./gradlew test [인자…]  예: ./kasl test unit backend --tests '*Policy*'
              ./kasl test unit frontend             npm --prefix frontend run test:only""";

    static final String FORMAT_USAGE = """
            사용법: ./kasl format [backend | frontend]
              ./kasl format              백엔드(./gradlew spotlessApply) 뒤에 프론트(npm --prefix frontend run format)
              ./kasl format backend      ./gradlew spotlessApply [인자…]
              ./kasl format frontend     npm --prefix frontend run format""";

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

    private final Mode mode;

    private final Steps steps;

    private final boolean windows;

    public SiteBuild(Mode mode) {
        this(mode, SiteBuild::system, Os.isWindows());
    }

    SiteBuild(Mode mode, Steps steps, boolean windows) {
        this.mode = mode;
        this.steps = steps;
        this.windows = windows;
    }

    /** 등록할 경로: {@code build…}, {@code test}, {@code test unit…}, {@code format…}. */
    public static List<Command> commands() {
        Set<Workspace.Kind> site = EnumSet.of(Workspace.Kind.SITE);
        SiteBuild build = new SiteBuild(Mode.BUILD);
        SiteBuild test = new SiteBuild(Mode.TEST);
        SiteBuild format = new SiteBuild(Mode.FORMAT);
        return List.of(
                new Alias("build", build, List.of(BOTH), "사이트 전체를 빌드하고 검사합니다(./gradlew build)", BUILD_USAGE,
                        Section.BUILD_TEST, site),
                new Alias("build backend", build, List.of(BACKEND), "백엔드만 빌드하고 검사합니다(뒤의 인자는 Gradle에 넘깁니다)",
                        BUILD_USAGE, Section.BUILD_TEST, site),
                new Alias("build frontend", build, List.of(FRONTEND), "프론트만 검사하고 빌드합니다(npm run check, frontendBuild)",
                        BUILD_USAGE, Section.BUILD_TEST, site),
                new Alias("test unit", test, List.of(BOTH), "백엔드와 프론트의 단위·통합 테스트를 실행합니다", TEST_USAGE,
                        Section.BUILD_TEST, site),
                new Alias("test unit backend", test, List.of(BACKEND), "백엔드 테스트만 실행합니다(뒤의 인자는 Gradle에 넘깁니다)",
                        TEST_USAGE, Section.BUILD_TEST, site),
                new Alias("test unit frontend", test, List.of(FRONTEND), "프론트 테스트만 실행합니다", TEST_USAGE,
                        Section.BUILD_TEST, site),
                new Alias("format", format, List.of(BOTH), "백엔드와 프론트의 포맷을 맞춥니다", FORMAT_USAGE, Section.BUILD_TEST,
                        site),
                new Alias("format backend", format, List.of(BACKEND), "백엔드의 포맷을 맞춥니다(./gradlew spotlessApply)",
                        FORMAT_USAGE, Section.BUILD_TEST, site),
                new Alias("format frontend", format, List.of(FRONTEND), "프론트의 포맷을 맞춥니다(npm run format)", FORMAT_USAGE,
                        Section.BUILD_TEST, site));
    }

    @Override
    public int run(Context context, List<String> givenArgs) {
        List<String> args = new ArrayList<>(givenArgs);
        boolean checkGenerated = args.remove(GeneratedFiles.CHECK_OPTION);
        if (checkGenerated) {
            String target = args.isEmpty() ? BOTH : args.getFirst();
            if (mode != Mode.BUILD || !(target.equals(BOTH) || target.equals(BACKEND))) {
                throw DevToolException.usage(CHECK_GENERATED_ONLY + "\n" + usage());
            }
        }
        if (mode != Mode.BUILD) {
            return dispatch(context, args);
        }
        Path root = context.root();
        List<String> dirs = List.of(GENERATED_DIR);
        GeneratedFiles.Snapshot before = GeneratedFiles.snapshot(root, dirs);
        int code = Exit.FAIL;
        try {
            code = dispatch(context, args);
        } finally {
            List<String> changed = GeneratedFiles.changes(before, GeneratedFiles.snapshot(root, dirs));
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
                    throw DevToolException.usage("대상(backend|frontend)을 지정하지 않으면 인자를 넘길 수 없습니다. 예: ./kasl "
                            + path() + " backend " + String.join(" ", rest) + "\n" + usage());
                }
                if (mode == Mode.BUILD) {
                    // 사이트의 Gradle 빌드가 프론트 검사와 빌드까지 한다
                    yield step(context, gradle(root, List.of("build")), root);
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
                            + " (인자 " + arg + "). .\\gradlew.bat를 직접 사용하세요");
                }
            }
        }
        List<String> tasks = new ArrayList<>(switch (mode) {
            case BUILD -> List.of("build", "-x", "frontendCheck", "-x", "frontendBuild");
            case TEST -> List.of("test");
            case FORMAT -> List.of("spotlessApply");
        });
        tasks.addAll(extra);
        return step(context, gradle(root, tasks), root);
    }

    private int frontend(Context context, Path root) {
        int installed = FrontendModules.ensure(root, root.resolve("frontend"), context.out(), Tools.npm(), steps::run);
        if (installed != Exit.OK) {
            return installed;
        }
        String npm = Tools.npm();
        List<List<String>> commands = switch (mode) {
            case BUILD -> List.of(List.of(npm, "--prefix", "frontend", "run", "check"),
                    gradle(root, List.of("--quiet", ":backend:frontendBuild")));
            case TEST -> List.of(List.of(npm, "--prefix", "frontend", "run", "test:only"));
            case FORMAT -> List.of(List.of(npm, "--prefix", "frontend", "run", "format"));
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

    private List<String> gradle(Path root, List<String> tasks) {
        List<String> command = new ArrayList<>();
        command.add(root.resolve(windows ? "gradlew.bat" : "gradlew")
                .toString());
        command.addAll(tasks);
        return command;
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
