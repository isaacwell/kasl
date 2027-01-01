/**
 * 주문·결제 모듈의 공개 API. 사이트는 {@link dev.isaacwell.kasl.commerce.Orders}로 주문을 만들고
 * {@link dev.isaacwell.kasl.commerce.OrderTransactionHandler}로 자기 처리를 연결한다. 결제대행 업체의 연결은
 * {@code dev.isaacwell.kasl.commerce.payment}에 있다.
 *
 * <p>
 * 날짜({@code LocalDate})는 모두 대한민국 시간의 날짜다. 다른 시간대의 서버에서 {@code LocalDate.now()}로 만든 값을 넘기지 않는다.
 *
 * <p>
 * 이 패키지의 enum에는 값이 추가될 수 있다. {@code switch}로 처리할 때는 {@code default}를 둔다.
 */
@NullMarked
package dev.isaacwell.kasl.commerce;

import org.jspecify.annotations.NullMarked;
