package dev.isaacwell.kasl.devtools.site.sync;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.CommandAction;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code upgrade [--check | --diff]} — KASL 버전을 올린 뒤 할 일을 차례로 한다: KASL이 관리하는 파일을 맞추고({@link SyncCommand}) 통과하면 업그레이드
 * 안내를 보이고 검사한다({@code UpgradeCheckCommand}). {@code --check}는 KASL이 관리하는 파일을 비교하기만 하고, {@code --diff}는 꺼낸 부품의 원본 차이까지
 * 보인다.
 */
public final class UpgradeCommand implements Command {

    public static final String USAGE = """
            사용법: ./kasl upgrade [--check | --diff]
              ./kasl upgrade           KASL이 관리하는 파일(실행 스크립트, CI, KASL 스킬·지침, Gradle wrapper 등)과 KASL 관리 npm 버전을 kaslVersion의 원본으로
                                       맞추고, 새 버전의 업그레이드 안내를 표시하고 검사합니다. 통과하면 kaslUpgradedVersion을 새 버전으로 변경합니다
              ./kasl upgrade --check   KASL이 관리하는 파일을 비교하기만 합니다. 같으면 0, 다르면 1(Gradle 작업 checkKaslManagedFiles가 부릅니다)
              ./kasl upgrade --diff    ./kasl upgrade의 작업에 더해 추출한 부품의 추출 당시 버전과 현재 버전의 원본 차이를 표시합니다
              CI 파일은 gradle.properties의 kaslCi(github | forgejo | none)가 선택한 곳의 것만 맞춥니다. kaslCi를 변경한 뒤 ./kasl upgrade를
              실행하면 선택한 곳의 파일을 만들고 앞의 것(KASL이 만든 것)을 삭제합니다""";

    private final CommandAction sync;

    private final CommandAction check;

    /**
     * @param sync
     *            KASL이 관리하는 파일 맞추기
     * @param check
     *            업그레이드 안내 검사
     */
    public UpgradeCommand(CommandAction sync, CommandAction check) {
        this.sync = sync;
        this.check = check;
    }

    @Override
    public String name() {
        return "upgrade";
    }

    @Override
    public String summary() {
        return "KASL 버전을 변경한 뒤 KASL이 관리하는 파일을 맞추고 업그레이드 안내를 검사합니다(--check는 비교만)";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.SITE;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    @Override
    public int run(Context context, List<String> args) throws Exception {
        if (args.size() > 1) {
            throw DevToolException.usage(USAGE);
        }
        String option = args.isEmpty() ? "" : args.getFirst();
        return switch (option) {
            case "" -> then(sync.run(context, List.of()), context, List.of());
            case "--check" -> sync.run(context, List.of("--check"));
            case "--diff" -> then(sync.run(context, List.of()), context, List.of("--diff"));
            default -> throw DevToolException.usage(USAGE);
        };
    }

    private int then(int synced, Context context, List<String> checkArgs) throws Exception {
        return synced != Exit.OK ? synced : check.run(context, checkArgs);
    }
}
