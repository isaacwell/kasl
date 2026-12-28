package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

/**
 * 코어의 다른 영역과 선택 모듈이 코어의 필터 체인에 자기 부품을 끼우는 자리.
 *
 * <p>
 * {@code SecurityFilterChain}은 코어가 만드는 하나뿐이다. 인증 영역은 여기서 인증 정보 저장소({@code securityContext}), 세션 활동 필터, IP 접근 제어 필터,
 * 로그아웃 처리를 끼운다. 코어가 기본 규칙(경로 규칙, CSRF, 보안 헤더)을 다 넣은 <b>뒤에</b> 빈의 순서대로 불린다.
 *
 * <p>
 * <b>사이트 코드는 등록할 수 없다.</b> 구현 클래스의 패키지가 {@value PublicEndpointRegistry#ALLOWED_PACKAGE} 아래가 아니면 앱이 시작하지 않는다. 경로
 * 규칙({@code
 * authorizeHttpRequests})과 CSRF, 헤더 설정은 여기서 바꾸지 않는다.
 */
@FunctionalInterface
@ModuleApi
public interface KaslHttpSecurityCustomizer {

    /**
     * 필터 체인에 부품을 더한다.
     *
     * @param http
     *            코어가 기본 규칙을 넣은 설정
     */
    void customize(HttpSecurity http);
}
