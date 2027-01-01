/**
 * 상점: 주문·결제 모듈({@code kasl-commerce})을 사용하는 견본. 판매하는 사이트로 실행할 때(프로필 {@code selling})만 동작한다.
 *
 * <ul>
 * <li>상품은 코드에 있다({@link org.example.demo.shop.ShopProduct}): 배송하는 머그컵, 주문 제작 머그컵, 전자책, 무료 자료, 관리자가 금액을 확정하는 맞춤 견적, 정기
 * 결제 이용권.
 * <li>주문 만들기는 {@link org.example.demo.shop.ShopService}와 {@link org.example.demo.shop.ShopQuoteService}가 하고, 주문 확인과 결제,
 * 주문 내역, 청약철회, 환급의 화면은 모듈이 제공한다.
 * <li>주문의 상태가 변경되는 트랜잭션에서 하는 일은 {@link org.example.demo.shop.ShopOrderHandler}, 결제를 진행하기 전의 확인은
 * {@link org.example.demo.shop.ShopOrderGuard}에 있다.
 * </ul>
 */
@NullMarked
package org.example.demo.shop;

import org.jspecify.annotations.NullMarked;
