package dev.isaacwell.kasl.security;

/**
 * 운영 환경에서 꼭 있어야 하는 비밀 값 하나.
 *
 * @param property
 *            설정 이름(예: {@code spring.datasource.password}). Podman secret의 파일 이름과 같다
 * @param purpose
 *            무엇에 쓰는 값인지(개발자용 설명). 값이 없을 때 오류 문장에 들어간다
 */
public record RequiredSecret(String property, String purpose) {
}
