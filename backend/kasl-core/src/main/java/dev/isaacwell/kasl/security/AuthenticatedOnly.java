package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 관리자 API의 권한 선언: 로그인만 하면 부를 수 있다(내 계정, 현재 사용자, 활동 신호).
 *
 * <p>
 * 메뉴 권한과 무관하게 모든 관리자에게 열린 API에 쓴다. 코어와 선택 모듈만 쓴다. 사이트 코드는 {@link RequiresPermission}을 쓴다.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ModuleApi
public @interface AuthenticatedOnly {
}
