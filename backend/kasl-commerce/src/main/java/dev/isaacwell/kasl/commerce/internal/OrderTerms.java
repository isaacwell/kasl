package dev.isaacwell.kasl.commerce.internal;

import java.time.Instant;

/**
 * 주문에 적용되는 이용약관. 시행한 버전은 수정하거나 삭제할 수 없고 이전 버전도 계속 공개되므로, 번호만 저장해도 주문할 때의 내용을 확인할 수 있다.
 *
 * @param version
 *            버전 번호
 * @param effectiveFrom
 *            시행한 때
 */
public record OrderTerms(int version, Instant effectiveFrom) {
}
