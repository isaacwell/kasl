package dev.isaacwell.kasl.infra.dbimage;

import java.nio.file.Path;

import dev.isaacwell.kasl.devtools.core.EnvFile;

/**
 * 권장 인프라의 외부 이미지 목록({@code images.env}, {@code IMAGE_<이름>=<저장소>:<태그>@sha256:<다이제스트>})의 자리. 목록은 서버 도구 번들에 들어 있고 (KASL
 * 저장소의 {@code infra/server/deploy/images.env}, 서버의 {@code /opt/kasl/deploy/images.env}) KASL 버전을 따른다. 사이트 저장소에는 두지 않는다.
 */
public final class ImagesEnv {

    /** KASL 저장소 루트에 대한 목록의 자리. */
    public static final String REPO_PATH = "infra/server/deploy/images.env";

    private ImagesEnv() {
    }

    /** KASL 저장소의 목록을 읽는다. 없으면 빈 것. */
    public static EnvFile readRepo(Path repoRoot) {
        return EnvFile.readIfExists(repoRoot.resolve(REPO_PATH));
    }
}
