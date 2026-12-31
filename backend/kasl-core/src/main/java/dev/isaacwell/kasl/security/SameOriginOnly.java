package dev.isaacwell.kasl.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 다른 출처의 스크립트에 절대로 허용하지 않는 공개 조회 API. {@code /api/public/} 아래의 {@code @GetMapping}에 붙인다.
 *
 * <p>
 * 사이트가 {@code kasl.security.cors}로 상위 주소를 허용해도 이 API의 응답에는 허용 헤더가 붙지 않고, 이 주소를 직접 적으면 앱이 시작하지 않는다. 쓰기 요청에 사용할 토큰처럼 이
 * 사이트의 화면만 받아야 하는 값을 돌려주는 API에 붙인다.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface SameOriginOnly {
}
