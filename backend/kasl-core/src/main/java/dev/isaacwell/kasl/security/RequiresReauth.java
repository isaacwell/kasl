package dev.isaacwell.kasl.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 방금 패스키로 다시 인증한 관리자만 부를 수 있다(보안 설정 변경, 계정 관리, 내려받기 등).
 *
 * <p>
 * 권한 선언({@link RequiresPermission}, {@link SuperAdminOnly}, {@link AuthenticatedOnly})과 <b>함께</b> 붙인다. 권한 선언을 대신하지 않는다.
 * 재인증이 유효한지는 인증 영역의 {@link AdminPermissionEvaluator}가 판정한다.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresReauth {
}
