package dev.isaacwell.kasl.repotools.checkimages;

import java.nio.file.Path;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import dev.isaacwell.kasl.devtools.core.EnvFile;
import dev.isaacwell.kasl.devtools.core.codecheck.CheckTools;
import dev.isaacwell.kasl.devtools.core.codecheck.ToolLaunch;

/**
 * 검사 도구의 고정 값({@value #FILE}). 사이트와 함께 쓰는 kasl-devtools의 리소스이고, 저장소의 검사는 경로로 읽는다({@link CheckTools}). 이 PC에 깔린 같은 도구는
 * 쓰지 않고 고정한 버전을 스스로 받아 돌린다: OS·PC마다 버전이 다르면 결과도 다르다.
 * <ul>
 * <li>{@code IMAGE_<이름>=<저장소>:<태그>@sha256:<다이제스트>}: 컨테이너 이미지. 다이제스트는 여러 아키텍처를 묶은 목록(OCI image index)의 것이다.
 * <li>{@code PYPI_<이름>=<패키지>==<버전>}: 컨테이너 이미지가 없거나 한 아키텍처뿐인 도구를 {@code uvx}로 돌린다. PyPI는 한 번 올린 버전의 파일을 바꿀 수 없다.
 * </ul>
 */
public final class CheckImages {

    /** 고정 값 파일(저장소 루트에 대한 상대 경로). */
    public static final String FILE = "tools/kasl-devtools/src/main/resources/kasl/check-images.env";

    private CheckImages() {
    }

    /**
     * 고정한 이미지를 다이제스트로({@code docker.io/zricethezav/gitleaks@sha256:…}). 없거나 버전과 다이제스트로 고정되지 않았으면 멈춘다.
     *
     * @param file
     *            고정 값 파일
     * @param name
     *            {@code IMAGE_…} 이름
     */
    public static String image(Path file, String name) {
        return CheckTools.image(EnvFile.read(file), name);
    }

    /** 고정한 PyPI 패키지({@code 이름==버전}). 없거나 버전으로 고정되지 않았으면 멈춘다. */
    public static String pypiPackage(Path file, String name) {
        return CheckTools.pypiPackage(EnvFile.read(file), name);
    }

    /**
     * 이미지를 이 PC의 Podman에 준비한다. 없으면 받는다({@code podman pull}). 준비되면 null, 아니면 건너뛴 검사에 적을 이유(Podman이 없거나 받지 못함. 받지 못한 이유는
     * Podman이 낸 오류의 마지막 줄이다).
     *
     * @param say
     *            받기 전에 알릴 곳
     */
    public static @Nullable String prepare(String image, Consumer<String> say) {
        return ToolLaunch.prepareImage(image, say);
    }
}
