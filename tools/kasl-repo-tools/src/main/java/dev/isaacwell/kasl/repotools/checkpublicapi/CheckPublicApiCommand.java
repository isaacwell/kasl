package dev.isaacwell.kasl.repotools.checkpublicapi;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Skips;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.newsite.text.GuideText;
import dev.isaacwell.kasl.repotools.newsite.ReleaseAttachments;

/**
 * {@code check public-api}: 커밋된 사이트용 API 목록을 직전 릴리스와 비교한다({@link PublicApi#compare}). 빌드하지 않는다: 목록이 지금 코드와 같은지는 빌드의
 * {@code --check-generated}가 본다.
 *
 * <ul>
 * <li>목록이 하나도 없고 릴리스한 버전도 없으면 건너뛴 검사로 적는다
 * <li>목록이 일부만 있거나, 릴리스한 버전이 있는데 목록이 없으면 실패한다
 * </ul>
 */
public final class CheckPublicApiCommand implements Command {

    static final String CHECK = "사이트용 API 목록의 비교";

    static final String USAGE = """
            사용법: ./kasl-repo check public-api
              사이트 코드가 쓸 수 있는 Java 타입과 멤버, 프론트 export, kasl.* 설정의 목록(scripts/public-api/)을 직전 릴리스의 목록
              (scripts/public-api-released.txt)과 비교합니다. 깨지는 변경이 있으면 그 이름이 이 버전의 업그레이드 안내
              (tools/kasl-devtools/src/main/resources/kasl/upgrade/<버전>.txt)에 나와야 통과합니다.
              1.0.0부터는 없앤 API가 직전 릴리스에서 @Deprecated였어야 합니다.
              빌드하지 않습니다. 목록은 ./kasl-repo build가 다시 만들고, 처음 만들 때는 ./kasl-repo update public-api입니다.""";

    @Override
    public String name() {
        return "check public-api";
    }

    @Override
    public String summary() {
        return "사이트용 API 목록을 직전 릴리스와 비교해, 깨지는 변경이 업그레이드 안내에 적혔는지 봅니다";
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
    public int run(Context context, List<String> args) throws IOException {
        if (!args.isEmpty()) {
            throw DevToolException.usage(USAGE);
        }
        Path root = context.root();
        PublicApi.Released released = PublicApi.released(root.resolve(PublicApi.RELEASED));
        List<String> missing = new ArrayList<>();
        Lists current = PublicApiFiles.read(root.resolve(PublicApiFiles.DIR), missing);
        if (current == null) {
            if (released == null && !PublicApiFiles.started(root)) {
                Skips.report(context.out(), CHECK, "목록을 아직 만들지 않았습니다(" + PublicApiFiles.UPDATE + ")");
                return Exit.OK;
            }
            context.err()
                    .println(GuideText
                            .fold("사이트용 API 목록이 없습니다(" + PublicApiFiles.DIR + "의 " + String.join(", ", missing) + "): "
                                    + PublicApiFiles.UPDATE + "로 다시 만들어 커밋하세요"));
            return Exit.FAIL;
        }
        PublicApi.Result result = PublicApi.compare(released, current, ReleaseAttachments.mavenVersion(root),
                root.resolve(
                        PublicApi.NOTES));
        result.lines()
                .forEach(result.ok() ? context.out()::println : context.err()::println);
        if (result.skipped()) {
            Skips.report(context.out(), CHECK, "릴리스한 버전이 없습니다");
        }
        return result.ok() ? Exit.OK : Exit.FAIL;
    }
}
