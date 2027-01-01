package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.SubscriptionView;
import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheckDecision;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewReason;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * DB에서 읽은 정기 결제.
 *
 * @param name
 *            상품의 이름. 첫 주문의 첫 상품이고, 상품이 더 있으면 그 수를 덧붙이지 않는다
 * @param anchorOn
 *            첫 기간의 시작일
 * @param chargeFailures
 *            이번 회차에서 이어서 실패한 횟수. 결제 수단을 변경한 직후의 시도는 세지 않는다
 * @param nextRetryOn
 *            다시 시도할 날. 시도하는 중이면 비어 있다
 * @param chargeSeed
 *            회차의 참조 번호를 계산하는 값
 */
record StoredSubscription(long id, long firstOrderId, String firstOrderNumber, String name, SubscriptionStatus status,
        CycleUnit cycleUnit, int cycleCount, long amountWon, long regularWon, int introCycles,
        NoConsentAction introNoConsent, LocalDate anchorOn, int currentCycleNo, LocalDate currentPeriodStart,
        LocalDate currentPeriodEnd, @Nullable LocalDate nextChargeOnOrNull, int chargeFailures,
        @Nullable LocalDate nextRetryOn, @Nullable Long credentialId, @Nullable CancellationChoice cancelChoiceOrNull,
        @Nullable Instant cancelRequestedAt, @Nullable String cancelRequestedBy, @Nullable String cancelReason,
        @Nullable Instant endedAtOrNull, @Nullable EndReason endReasonOrNull, String chargeSeed,
        Restoration restoration, @Nullable Long memberIdOrNull) implements SubscriptionView {

    /**
     * 백업에서 복원한 뒤의 확인.
     *
     * @param review
     *            업체에서 발견한 결제를 관리자가 확인해야 하는 이유
     * @param reviewCycleNo
     *            확인해야 하는 회차
     * @param reviewFound
     *            발견한 결제(JSON)
     * @param clearedCycleNo
     *            발견한 결제를 모두 환급한 것을 확인해 새로 결제하기로 한 회차
     * @param inquiryFailedAt
     *            결제하기 전의 조회가 실패하기 시작한 때
     * @param refundCheckSince
     *            다시 적용으로 종료해 환급 여부를 확인해야 하는 때
     */
    record Restoration(@Nullable RestoreReviewReason review, @Nullable Integer reviewCycleNo,
            @Nullable String reviewFound, @Nullable Integer clearedCycleNo, @Nullable Instant inquiryFailedAt,
            @Nullable Instant refundCheckSince, @Nullable Instant refundCheckedAt, @Nullable String refundCheckedBy,
            @Nullable RefundCheckDecision refundCheckDecision, @Nullable String refundCheckFound) {
    }

    CyclePeriods periods() {
        return new CyclePeriods(anchorOn, cycleUnit, cycleCount);
    }

    boolean ended() {
        return status == SubscriptionStatus.ENDED;
    }

    /** 복원 뒤의 다시 적용으로 종료해 환급 여부를 확인하는 정기 결제인지. 백업할 때 결제 중이던 회차의 결제를 취소하지 않고 확인한다. */
    boolean endedByReplay() {
        return ended() && restoration.refundCheckSince() != null;
    }

    /** 앞으로도 결제하는 상태인지. 해지를 예약했거나 종료했으면 결제하지 않는다. */
    boolean renewing() {
        return status == SubscriptionStatus.ACTIVE || status == SubscriptionStatus.PAYMENT_FAILED;
    }

    @Override
    public Optional<Long> memberId() {
        return Optional.ofNullable(memberIdOrNull);
    }

    @Override
    public Optional<LocalDate> nextChargeOn() {
        return Optional.ofNullable(nextChargeOnOrNull);
    }

    @Override
    public Optional<CancellationChoice> cancelChoice() {
        return Optional.ofNullable(cancelChoiceOrNull);
    }

    @Override
    public Optional<Instant> endedAt() {
        return Optional.ofNullable(endedAtOrNull);
    }

    @Override
    public Optional<EndReason> endReason() {
        return Optional.ofNullable(endReasonOrNull);
    }
}
