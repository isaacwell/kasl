package dev.isaacwell.kasl.core;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * KASL 모듈끼리만 쓰는 public 타입의 표시. 자바에는 "이 저장소의 다른 모듈에만 공개"가 없어 public이지만 사이트에 약속한 API가 아니다: 버전 사이에 예고 없이 바뀌거나 없어진다.
 *
 * <p>
 * 여기서 모듈은 선택 모듈({@code kasl-board}, {@code kasl-member}, {@code kasl-ai} 등)과 테스트 지원({@code kasl-test})이다. 사이트 코드가 이 표시가
 * 붙은 타입이나 그 안의 중첩 타입에 기대면 사이트의 빌드가 실패한다({@code kasl-test}의 경계 규칙
 * {@code KaslArchitectureRules.siteDoesNotUseModuleApi}).
 *
 * <p>
 * 코어의 다른 영역이 쓰지만 영역 규칙 때문에 {@code internal}에 둘 수 없는 타입에도 붙인다({@code privacy.internal}은 {@code privacy} 밖에서 쓰지 못한다).
 *
 * <p>
 * 붙이지 않는 타입: 레시피나 사이트 안내서가 쓰라고 적은 타입, Javadoc이 사이트도 구현하거나 등록할 수 있다고 적은 타입, 그런 타입의 시그니처에 나오거나 그런 타입이 던지는 타입. 한 모듈 안에서만
 * 쓰는 타입은 표시 대신 {@code internal} 패키지에 둔다.
 *
 * <p>
 * 사이트가 쓰는 타입의 메서드 가운데 일부만 모듈용이면(표시가 붙은 타입을 주고받는 메서드 등) 타입 대신 그 메서드에 붙인다. 사이트가 부르면 같은 규칙이 막고, 사이트용 API 목록에서도 빠진다.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface ModuleApi {
}
