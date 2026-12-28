/**
 * 자동 구성과 설정 속성({@code kasl.*}). KASL 모듈끼리만 쓴다: 사이트 코드는 이 패키지에 기대지 않는다({@code kasl-test}의 경계 규칙이 막는다).
 *
 * <p>
 * 다른 모듈의 {@code @AutoConfiguration(after = …)}이나 다른 패키지의 테스트가 이름으로 가리키는 자동 구성만 public이다. 나머지는 Spring Boot가
 * {@code AutoConfiguration.imports}의 이름으로 올리므로 패키지 공개로 둔다.
 */
@NullMarked
package dev.isaacwell.kasl.autoconfigure;

import org.jspecify.annotations.NullMarked;
