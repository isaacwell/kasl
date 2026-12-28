package dev.isaacwell.kasl.devtools.site.pullimages;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import dev.isaacwell.kasl.devtools.KaslDevtools;
import dev.isaacwell.kasl.devtools.core.BrowserContainer;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.Section;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckTools;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;

/**
 * 사이트 저장소의 {@code pull images [browsers|checks|services]}. 사이트가 쓰는 고정 이미지(이 도구의 {@code kasl/dev-images.env}·
 * {@code kasl/check-images.env})를 미리 받는다: {@code browsers}는 실제 서버 E2E({@code test e2e})의 브라우저 컨테이너, {@code checks}는 검사
 * 도구, {@code services}는 개발용 컨테이너({@code start --no-app})의 PostgreSQL·imgproxy·메일 수신. 하는 일은 {@link PullImages}.
 */
public final class PullImagesCommand implements Command {

    /** 사이트와 KASL 저장소가 함께 쓰는 묶음: 브라우저 컨테이너. */
    public static PullImages.Group browsers() {
        return new PullImages.Group("browsers", () -> List.of(BrowserContainer.image()), List.of());
    }

    /**
     * 사이트의 묶음: 검사({@code check code}·{@code check leaks})가 고정 버전과 같은 도구가 이 PC에 없을 때 쓰는 고정 이미지(semgrep, shellcheck,
     * hadolint, actionlint, gitleaks). zizmor·squawk는 이미지가 아니라 uv로 받는 패키지라 넣지 않는다.
     */
    public static PullImages.Group checks() {
        return new PullImages.Group("checks", () -> {
            EnvFile pins = CheckTools.bundled();
            return List.of(CheckTools.image(pins, "IMAGE_SEMGREP"), CheckTools.image(pins, "IMAGE_SHELLCHECK"),
                    CheckTools.image(pins, "IMAGE_HADOLINT"), CheckTools.image(pins, "IMAGE_ACTIONLINT"),
                    CheckTools.image(pins, "IMAGE_GITLEAKS"));
        }, List.of());
    }

    /** 사이트와 KASL 저장소가 함께 쓰는 묶음: 개발용 컨테이너({@code start --no-app})의 이미지. */
    public static PullImages.Group services(Context context) {
        return new PullImages.Group("services", () -> ServicesSettings.images(context), List.of());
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
        return PullImages.usage(KaslDevtools.PROGRAM, List.of("browsers", "checks", "services"));
    }

    @Override
    public Section section() {
        return Section.RUN;
    }

    @Override
    public Set<Workspace.Kind> workspaces() {
        return EnumSet.of(Workspace.Kind.SITE);
    }

    @Override
    public int run(Context context, List<String> args) {
        return PullImages.run(context, args, List.of(browsers(), checks(), services(context)), usage());
    }
}
