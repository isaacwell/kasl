package dev.isaacwell.kasl.devtools.core.codecheck;

import java.util.Map;

/** 검사 도구를 어디서 가져오는가. */
public enum ToolMode {

    /** KASL 저장소: 이 PC에 깔린 도구는 쓰지 않는다. 이미지가 있는 도구는 고정 이미지 컨테이너로, 없는 도구는 고정 버전을 uvx로 받는다. */
    PINNED,

    /** 사이트의 개발 PC: 깔린 도구의 버전이 고정 버전과 같으면 그것을, 아니면 고정 이미지 컨테이너(없으면 uvx)를 쓴다. */
    LOCAL_OR_PINNED,

    /**
     * 사이트 CI(컨테이너 소켓이 없다): 고정 버전과 같은 깔린 도구를 쓰고, 없으면 PyPI에 있는 도구는 그 버전을 uvx로, 이미지뿐인 도구(hadolint, actionlint, shellcheck,
     * gitleaks)는 공식 릴리스의 실행 파일을 고정 주소에서 받아 sha256을 대조한 뒤 쓴다({@link ReleaseBinary}). 컨테이너는 쓰지 않는다.
     */
    CI;

    /**
     * 사이트 명령의 방식: CI(환경 변수 {@code CI=true}, Forgejo·GitHub Actions가 넣는다)면 {@link #CI}, 아니면 {@link #LOCAL_OR_PINNED}.
     */
    public static ToolMode site(Map<String, String> env) {
        return "true".equals(env.get("CI")) ? CI : LOCAL_OR_PINNED;
    }
}
