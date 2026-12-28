package dev.isaacwell.kasl.web;

import java.util.List;

/**
 * 방문자가 이름(닉네임)으로 쓸 수 없는 낱말을 더하는 자리. 사이트와 선택 모듈이 빈으로 등록하면 {@link ReservedNames}가 기본 낱말과 함께 본다.
 *
 * <pre>{@code
 * @Bean
 * ReservedNameSource clubReservedNames() {
 *     return () -> List.of("동호회장", "총무");
 * }
 * }</pre>
 */
@FunctionalInterface
public interface ReservedNameSource {

    /**
     * 쓸 수 없는 낱말. 이 낱말을 담은 이름은 모두 거부되므로 짧고 흔한 말은 넣지 않는다. 앱을 시작할 때 한 번 읽는다.
     */
    List<String> names();
}
