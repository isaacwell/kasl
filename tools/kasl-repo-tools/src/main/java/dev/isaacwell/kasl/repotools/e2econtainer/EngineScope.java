package dev.isaacwell.kasl.repotools.e2econtainer;

import java.util.List;

/**
 * 화면 E2E({@code test ui core|demo})와 실제 서버 E2E({@code test e2e demo})가 돌릴 엔진의 공통 규칙. 엔진을 고르지 않으면 {@value #DEFAULT} 하나이고
 * {@value #OPTION}를 주면 세 엔진이다. {@code check all}도 같은 규칙을 쓴다({@code --strict}면 세 엔진).
 *
 * <p>
 * 평소에는 Chromium 하나로 빨리 확인하고, 엔진마다 다른 문제는 CI(늘 세 엔진)와 릴리스 전의 {@code check all --strict}가 잡는다. 여러 화면이 함께 쓰는 코드를 고쳤으면 관련된
 * 테스트만 {@code --project=firefox|webkit}으로 바로 돌린다.
 */
public final class EngineScope {

    /** 세 엔진을 모두 돌리는 옵션. */
    public static final String OPTION = "--all-engines";

    /** 엔진을 고르지 않았을 때 돌리는 엔진. */
    public static final String DEFAULT = "chromium";

    /** 모든 엔진(Playwright 프로젝트 이름). 결과를 내는 순서다. */
    public static final List<String> ALL = List.of(DEFAULT, "firefox", "webkit");

    private EngineScope() {
    }

    /** 엔진을 고르지 않은 실행이 돌릴 엔진. */
    public static List<String> engines(boolean allEngines) {
        return allEngines ? ALL : List.of(DEFAULT);
    }
}
