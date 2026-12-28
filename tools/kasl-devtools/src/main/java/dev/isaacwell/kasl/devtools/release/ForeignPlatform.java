package dev.isaacwell.kasl.devtools.release;

import org.jspecify.annotations.Nullable;

/**
 * 이 PC와 다른 CPU의 이미지를 만들다 실패했을 때의 안내. 앱 이미지의 Containerfile에는 실행 단계(RUN)가 있어 에뮬레이션이 없으면 podman이
 * {@code exec format error}만 남기고 멈춘다. 에뮬레이션이 있는지는 미리 묻지 않는다: macOS·Windows에서는 podman machine 안의 일이라 이 PC에서 볼 수 없다.
 */
public final class ForeignPlatform {

    private ForeignPlatform() {
    }

    /**
     * 빌드가 실패한 뒤에 덧붙일 안내.
     *
     * @param platform
     *            만들려던 CPU 종류({@code linux/amd64})
     * @param hostArch
     *            이 PC의 CPU 종류({@code arm64})
     * @return 안내. 이 PC와 같은 CPU면 null
     */
    public static @Nullable String hint(String platform, String hostArch) {
        String own = "linux/" + hostArch;
        if (platform.equals(own)) {
            return null;
        }
        return "이 PC(" + own + ")에서 다른 CPU(" + platform + ")의 이미지를 만들지 못했습니다. 위 오류가 \"exec format error\"이면 이 PC에 "
                + platform + " 에뮬레이션이 없는 것입니다.\n"
                + "  운영 이미지는 " + platform + " PC(릴리스 빌드 VM)에서 만드세요. 이 PC에서 확인만 하려면 환경 변수 KASL_IMAGE_PLATFORM="
                + own + "을 주세요";
    }
}
