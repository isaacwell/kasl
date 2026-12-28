package dev.isaacwell.kasl.repotools.e2ereal;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.repotools.e2econtainer.EngineScope;
import dev.isaacwell.kasl.repotools.e2econtainer.FailedRerun;

/**
 * {@code test e2e demo}의 인자: 돌릴 엔진과 Playwright 인자. {@code test ui core|demo}처럼 엔진은 {@code --project=X}(또는
 * {@code --project X})로 고르고 여러 번 줄 수 있다. 주지 않으면 Chromium 하나이고 {@value EngineScope#OPTION}면 세 엔진이다. 엔진은 {@code --} 앞에서만
 * 받고, Playwright 인자는 {@code --} 뒤에 준다.
 *
 * <p>
 * 고른 엔진과 겹치는 스택만 띄우고 스택의 엔진도 고른 것으로 줄인다({@link #stacks()}). Playwright 인자는 스택마다 그 스택의 {@code --project} 뒤에 붙어 고른 엔진 모두에
 * 적용된다.
 *
 * @param engines
 *            돌릴 엔진(늘 {@link #ALL}의 순서, 겹치지 않는다)
 * @param playwrightArgs
 *            {@code --} 뒤의 Playwright 인자
 * @param traceOnRerun
 *            {@code --} 앞에 {@value FailedRerun#OPTION}이 있었는가(첫 실행은 기록 없이, 실패한 테스트만 기록을 켜고 다시 돌린다)
 */
record Engines(List<String> engines, List<String> playwrightArgs, boolean traceOnRerun) {

    /** 실제 서버 E2E의 엔진(Playwright 프로젝트 이름). */
    static final List<String> ALL = EngineScope.ALL;

    Engines {
        engines = List.copyOf(engines);
        playwrightArgs = List.copyOf(playwrightArgs);
    }

    /**
     * {@code test e2e demo}의 인자를 나눈다. {@code --} 앞에는 {@code --project=X}({@code --project X}),
     * {@value EngineScope#OPTION}, {@value FailedRerun#OPTION}만 받는다. {@code --} 뒤에 엔진 옵션이 있거나, {@code --project}와
     * {@value EngineScope#OPTION}을 함께 주거나, 모르는 엔진·인자면 사용법 오류(2)다.
     */
    static Engines parse(List<String> args) {
        Set<String> chosen = new LinkedHashSet<>();
        boolean allEngines = false;
        boolean traceOnRerun = false;
        int separator = args.indexOf("--");
        List<String> before = separator < 0 ? args : args.subList(0, separator);
        List<String> after = separator < 0 ? List.of() : args.subList(separator + 1, args.size());
        for (int index = 0; index < before.size(); index++) {
            String arg = before.get(index);
            if (arg.startsWith("--project=")) {
                chosen.add(engine(arg.substring("--project=".length())));
            } else if (arg.equals("--project")) {
                if (index + 1 >= before.size()) {
                    throw DevToolException.usage("--project 뒤에 엔진(" + String.join(", ", ALL) + ")을 적으세요");
                }
                index++;
                chosen.add(engine(before.get(index)));
            } else if (arg.equals(EngineScope.OPTION)) {
                allEngines = true;
            } else if (arg.equals(FailedRerun.OPTION)) {
                traceOnRerun = true;
            } else {
                throw DevToolException.usage(
                        "모르는 인자입니다: " + arg + " (Playwright 인자는 -- 뒤에 적습니다)\n" + E2eRealCommand.TEST_USAGE);
            }
        }
        for (String arg : after) {
            if (arg.equals("--project") || arg.startsWith("--project=")) {
                throw DevToolException
                        .usage("--project는 -- 앞에 적습니다(-- 뒤는 Playwright 인자입니다)\n" + E2eRealCommand.TEST_USAGE);
            }
            if (arg.equals(EngineScope.OPTION)) {
                throw DevToolException.usage(EngineScope.OPTION + "는 -- 앞에 적습니다(-- 뒤는 Playwright 인자입니다)\n"
                        + E2eRealCommand.TEST_USAGE);
            }
        }
        if (allEngines && !chosen.isEmpty()) {
            throw DevToolException
                    .usage("--project와 " + EngineScope.OPTION + "는 함께 쓰지 않습니다\n" + E2eRealCommand.TEST_USAGE);
        }
        if (chosen.isEmpty()) {
            chosen.addAll(EngineScope.engines(allEngines));
        }
        List<String> engines = new ArrayList<>();
        for (String engine : ALL) {
            if (chosen.contains(engine)) {
                engines.add(engine);
            }
        }
        return new Engines(engines, after, traceOnRerun);
    }

    private static String engine(String project) {
        if (!ALL.contains(project)) {
            throw DevToolException
                    .usage("모르는 엔진입니다: " + project + " (--project는 " + String.join(", ", ALL) + " 중에서 고릅니다)");
        }
        return project;
    }

    /** 띄울 스택: {@link Stack#ALL} 가운데 고른 엔진과 겹치는 것만, 그 순서대로. 스택의 엔진도 고른 것으로 줄인다. */
    List<Stack> stacks() {
        List<Stack> result = new ArrayList<>();
        for (Stack stack : Stack.ALL) {
            List<String> projects = new ArrayList<>();
            for (String project : stack.projects()) {
                if (engines.contains(project)) {
                    projects.add(project);
                }
            }
            if (!projects.isEmpty()) {
                result.add(stack.withProjects(projects));
            }
        }
        return List.copyOf(result);
    }
}
