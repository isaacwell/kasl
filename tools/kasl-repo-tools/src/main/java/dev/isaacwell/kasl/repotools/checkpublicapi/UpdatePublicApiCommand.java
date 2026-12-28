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
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code update public-api}: 사이트용 API 목록 셋을 지금 코드로 만든다. 목록을 처음 만들 때와, 전체 빌드 없이 목록만 다시 만들 때 쓴다.
 */
public final class UpdatePublicApiCommand implements Command {

    static final String USAGE = """
            사용법: ./kasl-repo update public-api
              백엔드 모듈을 컴파일하고 사이트용 API 목록 셋(scripts/public-api/의 java.txt, settings.txt, frontend.txt)을 만듭니다.
              목록을 처음 만들 때 한 번 실행합니다. 그 뒤로는 ./kasl-repo build가 다시 만들므로, 전체 빌드 없이 목록만 볼 때 씁니다.
              만든 파일은 함께 커밋하세요.""";

    private final PublicApiFiles.Steps steps;

    public UpdatePublicApiCommand() {
        this(PublicApiFiles::system);
    }

    UpdatePublicApiCommand(PublicApiFiles.Steps steps) {
        this.steps = steps;
    }

    @Override
    public String name() {
        return "update public-api";
    }

    @Override
    public String summary() {
        return "사이트용 API 목록(Java, 프론트 export, 설정)을 지금 코드로 만듭니다";
    }

    @Override
    public String usage() {
        return USAGE;
    }

    @Override
    public Section section() {
        return Section.BUILD_TEST;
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
        Path dir = context.root()
                .resolve(PublicApiFiles.DIR);
        int code = PublicApiFiles.generate(context, steps, dir);
        if (code != Exit.OK) {
            context.err()
                    .println("사이트용 API 목록을 만들지 못했습니다");
            return code;
        }
        Lists lists = PublicApiFiles.read(dir, new ArrayList<>());
        if (lists == null) {
            throw new IllegalStateException("만든 목록을 읽지 못했습니다: " + dir);
        }
        context.out()
                .println("사이트용 API 목록을 만들었습니다: " + PublicApiFiles.DIR + " (" + lists.counts() + "). 바뀐 파일을 커밋하세요");
        return Exit.OK;
    }
}
