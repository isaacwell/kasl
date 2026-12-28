package dev.isaacwell.kasl.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 관리자 API의 권한 선언: 이 메뉴의 이 동작 권한이 있는 관리자만 부를 수 있다.
 *
 * <p>
 * 모든 {@code /api/admin/**} API에는 {@code @RequiresPermission}, {@link SuperAdminOnly}, {@link AuthenticatedOnly} 중
 * <b>정확히 하나</b>가 있어야 한다. 없으면 앱이 시작하지 않는다. 메소드에 붙인 것이 클래스에 붙인 것보다 우선한다. 사이트 코드는 이 애너테이션만 쓴다.
 *
 * <pre>
 * &#64;PutMapping("/api/admin/notices/{id}")
 * &#64;RequiresPermission(menu = "notice", action = PermissionAction.UPDATE)
 * NoticeDetail update(@PathVariable long id, @Valid @RequestBody NoticeForm form) { … }
 * </pre>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequiresPermission {

    /**
     * 관리자 메뉴 키. 기능이 메뉴를 등록할 때 쓴 값이다.
     */
    String menu();

    /**
     * 필요한 동작.
     */
    PermissionAction action();
}
