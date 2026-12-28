package dev.isaacwell.kasl.sales;

/**
 * 거래 기록에 든 개인정보 항목 하나. 개인정보 처리방침의 표에 적는 사실이 된다.
 *
 * @param labelKey
 *            항목 이름의 메시지 키(예: {@code site.order.item.recipient-address}). 받는 사람처럼 구매자가 아닌 사람의 정보이면 이름에서 드러나게 적는다
 * @param required
 *            주문할 때 꼭 받는 항목인지
 */
public record TradeRecordItem(String labelKey, boolean required) {
}
