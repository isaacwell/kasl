/**
 * 결제대행 업체를 연결하는 규격. 업체의 API를 옮긴 모양이 아니라 모듈이 업체에 요구하는 일로 정의한다. 구현은
 * {@link dev.isaacwell.kasl.commerce.payment.PaymentProvider}(정기 결제를 제공하면
 * {@link dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider})를 빈으로 등록한다.
 *
 * <p>
 * 구현이 지킬 것:
 * <ul>
 * <li>금액과 참조 번호는 모듈이 넘긴 값만 업체에 보낸다. 복귀 요청에 금액이 있으면 넘겨받은 금액과 대조하고, 다르면 확정하지 않는다.
 * <li>{@code requestKey}가 같은 요청은 한 번만 처리한다. 업체가 중복 방지 키를 보장하지 않으면 그 키로 처리한 것이 있는지 조회해 확인한 뒤에 요청한다. 지키지 않으면 두 번 결제하거나 두
 * 번 환급한다.
 * <li>결과를 알 수 없으면 추측하지 않고 {@link dev.isaacwell.kasl.commerce.payment.PaymentProviderException}의 {@code UNKNOWN_RESULT}를
 * 던진다.
 * <li>업체의 오류 코드는 예외의 {@code code}로 전달한다. 모듈은 예외의 메시지를 로그에 남기지 않는다.
 * <li>비밀 값, 결제 수단의 번호, 요청과 응답의 본문을 로그에 남기지 않는다. 결제 수단의 정보를 사이트의 서버로 받지 않는다.
 * <li>업체의 주소와 필요한 비밀 값을 코어에 선언하고({@code OutboundTargetProvider}, {@code RequiredSecretProvider}), 앱의 환경과 업체 키의 종류(운영용,
 * 테스트용)가 맞지 않으면 시작을 거부한다.
 * <li>호출의 제한 시간은 구현이 정해 {@code callTimeout()}으로 선언하고 반드시 지킨다. 60초 이상일 수 있고 2분을 넘을 수 없다. 모듈은 업체를 호출하는 동안 DB 연결과 잠금을 유지하지
 * 않는다.
 * </ul>
 *
 * <p>
 * 이 패키지의 enum과 인터페이스에는 값과 메소드가 추가될 수 있다. 구현이 등록하는 인터페이스에 추가되는 메소드에는 기본 구현이 있다.
 */
@NullMarked
package dev.isaacwell.kasl.commerce.payment;

import org.jspecify.annotations.NullMarked;
