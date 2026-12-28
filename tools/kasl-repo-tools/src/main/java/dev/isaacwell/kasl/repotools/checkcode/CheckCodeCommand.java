package dev.isaacwell.kasl.repotools.checkcode;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code check code}: 저장소의 정적 분석 검사. 검사 본문은 {@link RepoCodeCheck}이고 이 명령은 인자만 읽는다.
 *
 * <pre>
 *   ./kasl-repo check code [--strict]
 * </pre>
 *
 * {@code --strict}면 도구를 받지 못해 건너뛴 검사도 실패다. {@code check all}의 {@code code} 단계는 이것을 주지 않고 돌린다(건너뛴 검사는
 * {@code check all --strict}가 실패로 본다).
 */
public final class CheckCodeCommand implements Command {

    static final String USAGE = "사용법: ./kasl-repo check code [--strict]";

    @Override
    public String name() {
        return "check code";
    }

    @Override
    public String summary() {
        return "정적 분석을 실행합니다(semgrep과 규칙의 견본, hadolint, 사이트 템플릿과 저장소 워크플로의 actionlint·zizmor)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.CHECK;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        boolean strict = strict(args);
        return RepoCodeCheck.run(context.root(), RepoCodeCheck.steps(context.out(), strict));
    }

    static boolean strict(List<String> args) {
        if (args.isEmpty()) {
            return false;
        }
        if (args.size() == 1 && args.getFirst()
                .equals("--strict")) {
            return true;
        }
        throw DevToolException.usage(USAGE);
    }
}
