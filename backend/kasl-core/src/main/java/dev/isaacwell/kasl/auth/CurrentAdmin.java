package dev.isaacwell.kasl.auth;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 컨트롤러 메소드의 인자에 지금 로그인한 관리자({@link AdminPrincipal})를 넣는다.
 *
 * <pre>
 * &#64;PostMapping("/api/admin/notices")
 * &#64;RequiresPermission(menu = "notice", action = PermissionAction.CREATE)
 * NoticeDetail create(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody NoticeForm form) { … }
 * </pre>
 *
 * <p>
 * 권한 선언이 있는 관리자 API에서만 쓴다. 로그인한 관리자가 없으면 401이다.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentAdmin {
}
