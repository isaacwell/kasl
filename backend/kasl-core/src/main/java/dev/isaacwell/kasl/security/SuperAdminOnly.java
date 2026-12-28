package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 관리자 API의 권한 선언: 최고관리자만 부를 수 있다(계정·역할 관리, IP 규칙, 영구 삭제 등).
 *
 * <p>
 * 메뉴 권한으로 나타낼 수 없는 API에 쓴다. 코어와 선택 모듈만 쓴다. 사이트 코드는 {@link RequiresPermission}을 쓴다.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@ModuleApi
public @interface SuperAdminOnly {
}
