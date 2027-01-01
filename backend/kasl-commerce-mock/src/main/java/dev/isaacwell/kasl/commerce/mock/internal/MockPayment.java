package dev.isaacwell.kasl.commerce.mock.internal;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 모의 결제가 기억하는 결제.
 *
 * @param attemptRef
 *            모듈의 참조 번호
 * @param paymentKey
 *            모의 결제가 발급한 결제 번호
 * @param windowKey
 *            결제창 주소의 무작위 값
 * @param title
 *            상품 이름
 * @param amountWon
 *            요청한 금액
 * @param returnUrl
 *            결제창에서 돌아갈 주소
 * @param cancelUrl
 *            취소하고 돌아갈 주소
 * @param status
 *            상태
 * @param scenario
 *            구매자가 선택한 결과
 * @param capturedWon
 *            확정된 금액
 * @param installmentMonths
 *            할부 개월 수. 일시불은 0이다
 * @param approvalNumber
 *            승인 번호
 * @param approvedAt
 *            확정된 때
 * @param nextRefund
 *            다음 환급의 결과
 * @param refunds
 *            처리한 환급
 * @param noticeDelaySeconds
 *            통지를 보내기 전에 기다리는 시간
 */
public record MockPayment(String attemptRef, String paymentKey, String windowKey, String title, long amountWon,
        URI returnUrl, URI cancelUrl, Status status, @Nullable MockScenario scenario, long capturedWon,
        @Nullable Integer installmentMonths, @Nullable String approvalNumber, @Nullable Instant approvedAt,
        NextRefund nextRefund, List<Refund> refunds, int noticeDelaySeconds) {

    /** 상태. */
    public enum Status {

        /** 결제창을 열었다. */
        READY,

        /** 구매자가 결제창에서 승인을 선택했다. */
        AUTHENTICATED,

        /** 대금이 확정되었다. */
        PAID,

        /** 거절되었다. */
        DECLINED
    }

    /**
     * 처리한 환급.
     *
     * @param requestKey
     *            중복 방지 키
     * @param number
     *            모의 결제가 발급한 환급 번호
     * @param amountWon
     *            금액
     * @param refundedAt
     *            처리한 때
     */
    public record Refund(String requestKey, String number, long amountWon, Instant refundedAt) {
    }

    /** 처리한 환급의 합. */
    public long refundedWon() {
        return refunds.stream()
                .mapToLong(Refund::amountWon)
                .sum();
    }

    /** 돌아갈 주소에는 결제의 토큰이 있으므로 표시하지 않는다. */
    @Override
    public String toString() {
        return "MockPayment[" + attemptRef + " " + status + "]";
    }
}
