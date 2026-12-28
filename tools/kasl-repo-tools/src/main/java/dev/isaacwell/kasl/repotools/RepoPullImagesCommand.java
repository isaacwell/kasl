package dev.isaacwell.kasl.repotools;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.pullimages.PullImages;
import dev.isaacwell.kasl.devtools.site.pullimages.PullImagesCommand;
import dev.isaacwell.kasl.repotools.checkcode.RepoCodeCheck;
import dev.isaacwell.kasl.repotools.checkdeploy.CheckDeployCommand;
import dev.isaacwell.kasl.repotools.checkimages.CheckImages;
import dev.isaacwell.kasl.repotools.linuxcheck.LinuxBox;
import dev.isaacwell.kasl.repotools.manual.ManualBrowser;

/**
 * KASL 저장소의 {@code pull images [browsers|checks|services]}. 사이트의 {@code pull images}와 같은 코드({@link PullImages})에 검사 도구의
 * 이미지를 더한다.
 *
 * <ul>
 * <li>{@code browsers}: 화면 E2E({@code test ui}, {@code test e2e demo}, {@code check all})의 브라우저 컨테이너.
 * <li>{@code checks}: 검사가 받아 쓰는 고정 이미지. gitleaks({@code check leaks}), shellcheck·Caddy·HAProxy({@code check deploy}),
 * semgrep·hadolint·actionlint({@code check code}). squawk·zizmor는 이미지가 아니라 uv로 받는 패키지라 넣지 않는다.
 * <li>{@code services}: 개발용 컨테이너({@code demo start --no-app})의 PostgreSQL·imgproxy·메일 수신(사이트와 같은 이미지 목록).
 * </ul>
 *
 * <p>
 * 리눅스 검사 컨테이너({@value LinuxBox#IMAGE_NAME})와 설명서 브라우저는 이 PC에서 빌드하는 이미지라 받지 않고 알림 줄만 찍는다. 빌드는 그것을 쓰는 명령이 PC 전체 잠금 안에서 정의
 * 파일의 해시로 이름을 붙여 한다. 여기서도 빌드하면 같은 일을 하는 곳이 둘이 된다. 미리 만들려면 {@code ./kasl-repo doctor}가 안내하는 명령이나 그 검사를 한 번 돌린다.
 */
public final class RepoPullImagesCommand implements Command {

    static final List<String> GROUPS = List.of("browsers", "checks", "services");

    /** {@code checks} 묶음. */
    static PullImages.Group checks(Path root) {
        return new PullImages.Group("checks", () -> {
            List<String> images = new ArrayList<>();
            images.add(CheckImages.image(root.resolve(CheckImages.FILE), "IMAGE_GITLEAKS"));
            images.addAll(CheckDeployCommand.pinnedImages(root));
            images.addAll(RepoCodeCheck.pinnedImages(root));
            return images;
        }, List.of(LinuxBox.IMAGE_NAME + ", " + ManualBrowser.IMAGE_NAME
                + ": 이 PC에서 빌드하는 이미지라 받지 않습니다(쓰는 명령이 처음 돌 때 빌드합니다)"));
    }

    @Override
    public String name() {
        return "pull images";
    }

    @Override
    public String summary() {
        return "개발용 컨테이너 이미지(브라우저, 검사 도구, 개발용 서비스)를 미리 받습니다";
    }

    @Override
    public String usage() {
        return PullImages.usage(KaslDev.PROGRAM, GROUPS);
    }

    @Override
    public Section section() {
        return Section.RUN;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.KASL);
    }

    @Override
    public int run(Context context, List<String> args) {
        return PullImages.run(context, args, List.of(PullImagesCommand.browsers(), checks(context.root()),
                PullImagesCommand.services(context)), usage());
    }
}
