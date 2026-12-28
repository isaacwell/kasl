package dev.isaacwell.kasl.devtools.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 한 명령 클래스를 여러 경로로 나눠 등록할 때 쓰는 명령. 고정 인자를 사용자 인자 앞에 붙여 대상에 넘긴다(예: {@code test e2e demo} → 실제 서버 E2E의 {@code run}). 대상
 * 클래스 자신은 등록하지 않는다.
 *
 * @param path
 *            명령 경로
 * @param target
 *            실제로 실행할 대상
 * @param fixedArgs
 *            사용자 인자 앞에 붙일 인자
 * @param summary
 *            한 줄 설명
 * @param usage
 *            {@code help <경로>}에 찍는 사용법
 * @param section
 *            {@code help}의 구역
 * @param workspaces
 *            쓸 수 있는 작업 트리의 종류
 */
public record Alias(String path, CommandAction target, List<String> fixedArgs, String summary, String usage,
        Section section, Set<Workspace.Kind> workspaces) implements Command {

    public Alias {
        fixedArgs = List.copyOf(fixedArgs);
        workspaces = Set.copyOf(workspaces);
    }

    /** 사용법이 한 줄 설명과 같은 별칭. */
    public Alias(String path, CommandAction target, List<String> fixedArgs, String summary, Section section,
            Set<Workspace.Kind> workspaces) {
        this(path, target, fixedArgs, summary, summary, section, workspaces);
    }

    @Override
    public String name() {
        return path;
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        List<String> all = new ArrayList<>(fixedArgs);
        all.addAll(args);
        return target.run(context, List.copyOf(all));
    }
}
