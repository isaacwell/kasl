package dev.isaacwell.kasl.devtools;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.isaacwell.kasl.devtools.core.Alias;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.GeneratedFiles;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.codecheck.ToolMode;
import dev.isaacwell.kasl.devtools.release.ImageCommand;
import dev.isaacwell.kasl.devtools.release.SiteScan;
import dev.isaacwell.kasl.devtools.site.sitebuild.SiteBuild;

/**
 * 사이트의 {@code check all}: 사이트 CI가 하는 것을 이 PC에서 같은 차례로 돌린다. 사이트 CI 워크플로({@code kaslCi}가 고른 곳의 {@code ci.yml},
 * {@code none}이면 없다)도 작업마다 이 명령을 {@code --only}로 부른다(비밀 값·컨테이너 소켓을 작업마다 나눠 주는 구성은 그대로 둔다).
 *
 * <ul>
 * <li>단계: {@code build}({@code ./kasl build --check-generated}, 포맷·린트·테스트·프론트 빌드. 커밋된 생성 파일이 다시 만든 것과 다르면 실패),
 * {@code leaks}({@code ./kasl check leaks}), {@code code} ({@code ./kasl check code}),
 * {@code image}({@code ./kasl build image build/image.tar} 뒤 {@code ./kasl check image}).
 * <li>CI처럼 {@code build}·{@code leaks}·{@code code}는 하나가 실패해도 끝까지 돌고, {@code image}는 앞 단계가 하나라도 실패하면 돌리지 않는다(CI의 이미지
 * 작업이 빌드·정적 분석 작업을 기다리는 것과 같다). 하나라도 실패하면 1이다.
 * <li>{@code leaks}·{@code code}가 도구를 준비하지 못해 건너뛴 검사만 남겼으면(77, 개발 PC) 실패로 세지 않고 요약에 적으며, 마지막 줄에도 건너뛴 검사가 있다고 적는다.
 * {@code --strict}이거나 CI({@code CI=true})면 그 단계가 실패다({@code --strict}는 {@code check leaks}·{@code check code}에 그대로
 * 넘긴다). 그 밖의 단계가 77을 내면 실패로 센다.
 * <li>{@code build}를 이번 실행에서 통과했으면 {@code image}는 jar를 다시 빌드하지 않는다({@code KASL_IMAGE_SKIP_BUILD=1}).
 * </ul>
 */
public final class SiteCheckAll implements CommandAction {

    static final List<String> STAGES = List.of("build", "leaks", "code", "image");

    static final String IMAGE_FILE = "build/image.tar";

    static final String USAGE = """
            사용법: ./kasl check all [--only <단계>[,<단계>…]] [--strict]
              사이트 CI가 하는 것을 차례로 실행합니다: build(빌드와 테스트. 커밋된 생성 파일이 다시 만든 것과 다르면 실패), leaks(비밀 값 유출), code(정적 분석), image(이미지 빌드와 취약점 검사).
              build·leaks·code는 하나가 실패해도 끝까지 실행하고, image는 앞 단계가 실패하면 실행하지 않습니다. 하나라도 실패하면 1로 끝납니다.
              leaks·code가 도구를 준비하지 못하면 건너뛴 검사로 기록하고 실패로 세지 않습니다(마지막 줄에 건너뛴 검사가 있다고 표시합니다).
              --strict와 CI(CI=true)에서는 이것도 실패입니다.
              --only로 단계를 선택합니다(CI의 작업마다 이것으로 실행합니다)""";

    /** 도구를 준비하지 못해 건너뛴 검사(77)를 실패로 세지 않는 단계. */
    static final List<String> SKIPPABLE = List.of("leaks", "code");

    /**
     * 읽은 인자.
     *
     * @param stages
     *            돌릴 단계(정한 차례)
     * @param strict
     *            준비하지 못한 도구를 실패로 볼지
     */
    record Options(List<String> stages, boolean strict) {
    }

    /** 한 단계가 하는 일. */
    interface Stage {

        /**
         * 단계를 실행한다.
         *
         * @param context
         *            실행 맥락
         * @param buildPassed
         *            이번 실행에서 build 단계를 통과했는지
         * @param strict
         *            준비하지 못한 도구를 실패로 볼지({@code --strict})
         * @return 종료 코드
         */
        int run(Context context, boolean buildPassed, boolean strict) throws Exception;
    }

    private final Map<String, Stage> stages;

    public SiteCheckAll() {
        this(systemStages());
    }

    SiteCheckAll(Map<String, Stage> stages) {
        this.stages = stages;
    }

    /** 등록할 경로: {@code check all}(사이트). */
    public static Command command() {
        return new Alias("check all", new SiteCheckAll(), List.of(), "사이트 CI가 하는 검사를 모두 실행합니다(빌드, 비밀 값, 정적 분석, 이미지)",
                USAGE, Section.CHECK, EnumSet.of(Workspace.Kind.SITE));
    }

    private static Map<String, Stage> systemStages() {
        Map<String, Stage> stages = new LinkedHashMap<>();
        stages.put("build",
                (context, buildPassed, strict) -> new SiteBuild(SiteBuild.Mode.BUILD).run(context,
                        List.of(GeneratedFiles.CHECK_OPTION)));
        stages.put("leaks", (context, buildPassed, strict) -> SiteScan.leaks(context, strict));
        stages.put("code", (context, buildPassed, strict) -> SiteScan.code(context, strict));
        stages.put("image", (context, buildPassed, strict) -> {
            Context imageContext = context;
            if (buildPassed) {
                Map<String, String> env = new HashMap<>(context.env());
                env.put("KASL_IMAGE_SKIP_BUILD", "1");
                imageContext = new Context(context.workspace(), context.cwd(), Map.copyOf(env), context.out(),
                        context.err(), context.cleanups());
            }
            ImageCommand image = new ImageCommand();
            int built = image.run(imageContext, List.of("build", IMAGE_FILE));
            return built != Exit.OK ? built : image.run(imageContext, List.of("scan", IMAGE_FILE));
        });
        return stages;
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        Options options = parse(args);
        boolean ci = ToolMode.site(context.env()) == ToolMode.CI;
        PrintStream out = context.out();
        Map<String, String> results = new LinkedHashMap<>();
        boolean failed = false;
        boolean skipped = false;
        boolean buildPassed = false;
        for (String name : options.stages()) {
            if (name.equals("image") && failed) {
                results.put(name, "실행하지 않음(앞 단계 실패)");
                continue;
            }
            out.println();
            out.println("=== " + name);
            out.flush();
            int code = runStage(context, name, buildPassed, options.strict());
            if (code == Exit.OK) {
                results.put(name, "통과");
                if (name.equals("build")) {
                    buildPassed = true;
                }
            } else if (code == Exit.SKIPPED && SKIPPABLE.contains(name) && !options.strict() && !ci) {
                results.put(name, "건너뛴 검사 있음(도구를 준비하지 못함. --strict와 CI에서는 실패입니다)");
                skipped = true;
            } else {
                results.put(name, "실패(종료 코드 " + code + ")");
                failed = true;
            }
        }
        out.println();
        out.println("=== 요약");
        for (Map.Entry<String, String> entry : results.entrySet()) {
            out.println("  " + entry.getKey() + ": " + entry.getValue());
        }
        if (failed) {
            out.println("사이트 검사 실패");
        } else if (skipped) {
            out.println("사이트 검사 통과(건너뛴 검사 있음)");
        } else {
            out.println("사이트 검사 통과");
        }
        out.flush();
        return failed ? Exit.FAIL : Exit.OK;
    }

    private int runStage(Context context, String name, boolean buildPassed, boolean strict) throws Exception {
        Stage stage = stages.get(name);
        if (stage == null) {
            throw new IllegalStateException("단계가 없습니다: " + name);
        }
        try {
            return stage.run(context, buildPassed, strict);
        } catch (DevToolException e) {
            if (e.getMessage() != null) {
                context.err()
                        .println(e.getMessage());
            }
            return e.exitCode() == Exit.OK ? Exit.FAIL : e.exitCode();
        }
    }

    /** {@code --only a,b}와 {@code --strict}를 읽는다. 단계는 정한 차례대로이고, {@code --only}가 없으면 모든 단계. */
    static Options parse(List<String> args) {
        String value = null;
        boolean strict = false;
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if (arg.equals("--strict") && !strict) {
                strict = true;
            } else if (arg.equals("--only") && value == null && i + 1 < args.size()) {
                i++;
                value = args.get(i);
            } else if (arg.startsWith("--only=") && value == null) {
                value = arg.substring("--only=".length());
            } else {
                throw DevToolException.usage(USAGE);
            }
        }
        if (value == null) {
            return new Options(STAGES, strict);
        }
        List<String> wanted = new ArrayList<>();
        for (String part : value.split(",", -1)) {
            String name = part.strip();
            if (!STAGES.contains(name)) {
                throw DevToolException.usage("모르는 단계입니다: " + name + " (사용할 수 있는 것: " + String.join(", ", STAGES) + ")\n"
                        + USAGE);
            }
            wanted.add(name);
        }
        List<String> ordered = new ArrayList<>();
        for (String name : STAGES) {
            if (wanted.contains(name)) {
                ordered.add(name);
            }
        }
        return new Options(List.copyOf(ordered), strict);
    }
}
