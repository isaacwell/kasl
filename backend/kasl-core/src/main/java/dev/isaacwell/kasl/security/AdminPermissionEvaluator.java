package dev.isaacwell.kasl.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;

/**
 * 관리자 API의 권한 선언을 판정하는 자리. 인증 영역({@code auth})이 계정·역할·세션을 보고 구현한다.
 *
 * <p>
 * 코어의 웹 계층은 선언을 읽어 이 인터페이스에 묻기만 한다. 구현 빈이 없으면 기본 구현이 <b>모두 거부</b>한다. 인증 영역이 빠진 채로 관리자 API가 열리는 일이 없게 하기 위해서다. 로그인하지 않은
 * 요청은 여기까지 오지 않고 경로 규칙에서 401이 된다.
 */
public interface AdminPermissionEvaluator {

    /**
     * 이 관리자가 메뉴의 동작 권한을 가졌는지 ({@link RequiresPermission}).
     */
    boolean hasPermission(Authentication authentication, String menu, PermissionAction action);

    /**
     * 최고관리자인지 ({@link SuperAdminOnly}).
     */
    boolean isSuperAdmin(Authentication authentication);

    /**
     * 관리자 계정으로 로그인한 요청인지 ({@link AuthenticatedOnly}). 회원 세션으로 관리자 API를 부르는 것을 막는다.
     */
    boolean isAdmin(Authentication authentication);

    /**
     * 재인증이 아직 유효한지 ({@link RequiresReauth}).
     */
    boolean isRecentlyReauthenticated(Authentication authentication, HttpServletRequest request);

    /**
     * 기본 구현: 모두 거부한다.
     */
    static AdminPermissionEvaluator denyAll() {
        return new AdminPermissionEvaluator() {

            @Override
            public boolean hasPermission(Authentication authentication, String menu, PermissionAction action) {
                return false;
            }

            @Override
            public boolean isSuperAdmin(Authentication authentication) {
                return false;
            }

            @Override
            public boolean isAdmin(Authentication authentication) {
                return false;
            }

            @Override
            public boolean isRecentlyReauthenticated(Authentication authentication, HttpServletRequest request) {
                return false;
            }
        };
    }
}
