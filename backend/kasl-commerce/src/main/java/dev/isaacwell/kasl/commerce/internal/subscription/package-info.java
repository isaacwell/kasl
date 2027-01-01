/**
 * 정기 결제의 실행: 결제 수단의 등록, 회차 결제, 해지와 환급액, 금액 변경의 동의, 통지.
 *
 * <p>
 * 잠금의 순서는 정기 결제({@code SubscriptionStore.lock}) → 주문 → 정기 결제의 행 → 결제 → 환급이다. 첫 잠금은 새 회차 주문의 생성과 해지를 순서대로 처리하고, 주문을 확인하는
 * 트랜잭션은 이 잠금 없이 주문과 정기 결제의 행만 잠근다.
 */
@NullMarked
package dev.isaacwell.kasl.commerce.internal.subscription;

import org.jspecify.annotations.NullMarked;
