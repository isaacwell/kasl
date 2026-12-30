package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;

/**
 * 코어의 각 영역과 선택 모듈이 경로 규칙의 예외를 등록하는 자리. 빈으로 등록하면 {@link PublicEndpointRegistry}가 모은다.
 *
 * <p>
 * <b>사이트 코드는 등록할 수 없다.</b> 예외 목록은 코어가 관리하고 사이트가 늘릴 수 없어야 경로를 잘못 정해도 노출되지 않는다. 구현 클래스(람다라면 람다를 만든 클래스)의 패키지가
 * {@value PublicEndpointRegistry#ALLOWED_PACKAGE} 아래가 아니면 앱이 시작하지 않는다. 비회원이 개인정보를 보내는 사이트의 쓰기는 코어의 공개 폼을 거치고, 그 밖의 쓰기는
 * 정해진 자리와 한도 안에서만 {@link PublicWrite}로 연다.
 */
@FunctionalInterface
@ModuleApi
public interface PublicEndpointProvider {

    /**
     * 이 영역이 여는 예외 목록.
     */
    List<PublicEndpoint> publicEndpoints();
}
