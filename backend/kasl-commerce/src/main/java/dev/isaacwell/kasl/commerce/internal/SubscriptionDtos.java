package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** 정기 결제 API의 요청과 응답. */
public final class SubscriptionDtos {

    private SubscriptionDtos() {
    }

    /**
     * 구매자의 정기 결제 목록의 한 줄.
     *
     * @param nextChargeOn
     *            대금을 결제하는 다음 날. 무료인 회차에는 결제하는 대금이 없으므로 정상 금액을 처음 결제하는 날이다. 정해진 결제가 없으면 null이다: 해지를 예약했거나 종료했거나, 결제하는
     *            중이거나, 결제 예정일이 지나 구매자의 동의를 기다리는 중이다
     * @param nextChargeWon
     *            그날 결제하는 금액(원). 구매자가 응답하기 전의 인상이면, 동의하지 않을 때 종료하는 변경은 새 금액이고 지금 금액을 유지하는 변경은 지금 금액이다
     */
    public record MySubscriptionSummary(long id, SubscriptionStatus status, String name, long amountWon,
            CycleUnit cycleUnit, int cycleCount, LocalDate currentPeriodStart, LocalDate currentPeriodEnd,
            @Nullable LocalDate nextChargeOn, @Nullable Long nextChargeWon, @Nullable Instant endedAt,
            @Nullable EndReason endReason, boolean consentRequested) {
    }

    /** 정기 결제의 회차. */
    public record SubscriptionCycle(int cycleNo, String orderNumber, OrderStatus status, long amountWon,
            @Nullable Instant paidAt) {
    }

    /**
     * 구매자의 정기 결제 상세.
     *
     * @param paymentMethod
     *            결제대행 업체가 준 표시용 이름
     * @param paymentMethodFailure
     *            결제 수단을 변경하거나 금액 변경에 동의하면서 마지막으로 등록하려던 결제 수단이 등록되지 않은 이유. 첫 주문의 결제 결과와 같은 종류다. 그 뒤에 등록했거나 다시 등록하는 중이거나
     *            정기 결제가 끝났으면 null이다
     */
    public record MySubscriptionDetail(MySubscriptionSummary summary, @Nullable String paymentMethod,
            @Nullable LocalDate nextRetryOn, @Nullable CancellationChoice cancelChoice,
            @Nullable Instant cancelRequestedAt, List<SubscriptionCycle> cycles, @Nullable MyPriceChange priceChange,
            @Nullable PaymentFailureCategory paymentMethodFailure) {
    }

    /** 바로 종료할 때의 환급액 계산. */
    public record RefundCalculation(long paidWon, long refundedWon, int periodDays, int usedDays, boolean cancelDayUsed,
            boolean roundedUp) {
    }

    /** 해지하는 방법 하나와 그 결과. */
    public record CancellationOption(CancellationChoice choice, LocalDate endsOn, long refundWon,
            @Nullable RefundCalculation calculation) {
    }

    /** 해지 화면. settingsDecided가 false이면 운영 주체가 계산의 방법을 선택하기 전이다(개발 환경에만 있다). */
    public record CancellationPage(long subscriptionId, List<CancellationOption> options, boolean settingsDecided) {
    }

    /**
     * 구매자의 해지.
     *
     * @param refundWon
     *            구매자가 화면에서 확인한, 선택한 방법의 환급액(CancellationOption.refundWon). 지금 계산한 금액과 다르면 해지하지 않고 409(refund-changed)로
     *            응답한다
     */
    public record SubscriptionCancelRequest(@NotNull CancellationChoice choice, @NotNull @Min(0) Long refundWon) {
    }

    /** 이동할 주소. */
    public record LaunchPath(String launchPath) {
    }

    /** 금액 변경에 대한 구매자의 응답. */
    public enum PriceConsentStatus {

        /** 응답하지 않았다. */
        PENDING,

        /** 동의했다. */
        CONSENTED,

        /** 동의하지 않았다. */
        DECLINED,

        /** 응답 없이 그 회차가 처리되었다. */
        LAPSED,

        /** 금액을 내리는 변경이라 동의가 필요하지 않다. */
        NOT_REQUIRED
    }

    /**
     * 구매자가 동의하는 금액 변경.
     *
     * @param introEnded
     *            처음 약정한 할인·무료 기간이 끝나 정상 금액이 적용되는 변경인지. 아니면 운영자가 예고한 변경이다
     * @param paymentMethodRequired
     *            동의하면 결제 수단을 다시 등록해야 하는지
     * @param answerFrom
     *            응답할 수 있는 첫 날
     * @param respondBy
     *            응답을 기다리는 마지막 날. 동의 요청의 이메일에 표시하는 날짜와 같고, 이날까지 동의하지 않으면 {@code withoutConsent}대로 처리한다. 이미 동의했으면
     *            {@code null}
     * @param text
     *            동의하는 내용. 일반 텍스트다
     */
    public record MyPriceChange(long id, boolean introEnded, long currentPriceWon, long newPriceWon,
            LocalDate appliesOn, NoConsentAction withoutConsent, @Nullable String paymentMethod,
            boolean paymentMethodRequired, PriceConsentStatus status, LocalDate answerFrom,
            @Nullable LocalDate respondBy,
            boolean answerable, String text, String textHash) {
    }

    /** 금액 변경에 대한 동의. */
    public record PriceConsentRequest(@NotBlank @Size(max = 64) String textHash) {
    }

    /** 동의의 결과. launchPath가 있으면 결제 수단을 다시 등록해야 동의가 끝난다. */
    public record PriceConsentResult(PriceConsentStatus status, @Nullable String launchPath) {
    }

    /** 관리자의 정기 결제 목록의 조건. */
    public enum SubscriptionFilter {

        /** 전체. */
        ALL,

        /** 이용 중. */
        ACTIVE,

        /** 결제하지 못해 다시 시도하는 중. */
        PAYMENT_FAILED,

        /** 기간이 끝날 때 종료하도록 예약함. */
        CANCEL_SCHEDULED,

        /** 종료함. */
        ENDED,

        /** 금액 변경의 동의 요청을 발송하지 못함. 관리자 할 일의 건수와 같은 조건이다. */
        CONSENT_REQUEST_FAILED,

        /** 복원 뒤 결제대행 업체에서 발견한 결제를 관리자가 확인해야 함. 보류 안내의 reviews와 같은 조건이다. */
        RESTORE_REVIEW,

        /** 복원 뒤의 다시 적용으로 종료해 관리자가 환급 여부를 확인해야 함. 보류 안내의 refundChecks와 같은 조건이다. */
        REFUND_CHECK
    }

    /** 백업에서 복원한 것을 알게 된 방법. */
    public enum RestoreSource {

        /** 서버 운영자가 복원 뒤의 다시 적용을 실행했다. */
        REPLAY,

        /** DB와 기록 파일의 표시가 다르다. 다시 적용을 실행하지 않았거나, 기록 폴더 없이 서버를 이전했다. */
        MARK,

        /** DB에 없는 결제를 결제대행 업체에서 발견했다. 다시 적용을 실행하지 않은 것으로 보인다. */
        PROVIDER
    }

    /**
     * 복원 뒤의 자동 결제 보류.
     *
     * @param held
     *            보류하고 있는지. 거짓이어도 reviews나 refundChecks가 남아 있을 수 있다
     * @param source
     *            복원을 알게 된 방법. 복원한 적이 없으면 null이고, 그때는 다른 값도 비어 있다
     * @param detectedAt
     *            보류를 시작한 때. 해제할 때 그대로 보낸다
     * @param logUntil
     *            다시 적용한 기록 가운데 가장 늦은 시각. 그 뒤부터 복원까지의 해지는 반영되지 않았을 수 있다. 다시 적용한 기록이 없으면 null이다
     * @param adopted
     *            결제대행 업체에서 이미 결제한 것을 확인해 반영한 회차의 수
     * @param reviews
     *            관리자가 확인해야 하는 정기 결제의 수(목록의 RESTORE_REVIEW)
     * @param waiting
     *            결제일이나 다시 시도할 날이 지나 해제를 기다리는 정기 결제의 수
     * @param refundChecks
     *            다시 적용으로 종료해 환급 여부를 확인해야 하는 정기 결제의 수(목록의 REFUND_CHECK)
     * @param unappliedRefunds
     *            백업 뒤에 직접 환급한 기록 가운데 대응하는 결제를 확인하지 못한 것의 수. 내용은 환급 화면의 복원 안내에 있다
     * @param matchedRefunds
     *            업체에서 확인해 기록한 복원 전의 환급의 수. 업체의 환급 한 건은 나누어 기록했어도 하나로 센다
     * @param releasedAt
     *            마지막으로 해제한 때
     * @param releasedBy
     *            해제한 사람
     */
    public record RestoreHold(boolean held, @Nullable RestoreSource source, @Nullable Instant detectedAt,
            @Nullable Instant logUntil, int adopted, int reviews, int waiting, int refundChecks, int unappliedRefunds,
            int matchedRefunds,
            @Nullable Instant releasedAt, @Nullable String releasedBy) {
    }

    /**
     * 보류의 해제.
     *
     * @param confirmed
     *            기록이 없는 기간의 해지 신청을 확인했는지. 참이 아니면 400이다
     * @param detectedAt
     *            화면에 표시한 보류의 시작. 그 사이에 보류를 새로 시작했으면 해제하지 않고 409(restore-hold-changed)로 응답한다
     */
    public record RestoreReleaseRequest(@NotNull @AssertTrue Boolean confirmed, @NotNull Instant detectedAt) {
    }

    /** 결제대행 업체에서 발견한 결제를 자동으로 반영할 수 없는 이유. */
    public enum RestoreReviewReason {

        /** 결제한 금액이 이 회차의 금액과 다르다. 구매자의 동의 기록이 없어 금액을 확정할 수 없는 경우를 포함한다. */
        AMOUNT_MISMATCH,

        /** 결제대행 업체에서 환급한 금액이 있다. */
        REFUNDED,

        /** 같은 회차의 결제가 둘 이상이다. */
        MULTIPLE,

        /** 이 회차에 사용할 참조 번호가 남지 않아 더 결제할 수 없다. 새로 결제할 수 없고 해지만 할 수 있다. */
        ATTEMPTS_EXHAUSTED
    }

    /**
     * 결제대행 업체에서 발견한 결제.
     *
     * @param attemptRef
     *            업체에 보낸 참조 번호(업체의 관리 화면에서 주문 번호로 표시되는 값)
     * @param providerPaymentId
     *            업체의 결제 번호. 업체가 알려 주지 않았으면 null이다
     */
    public record RestoreReviewPayment(String attemptRef, @Nullable String providerPaymentId, long paidWon,
            long refundedWon) {
    }

    /**
     * 관리자가 확인해야 하는 회차. 종료한 정기 결제에도 남아 있을 수 있다.
     *
     * @param expectedWon
     *            기록으로 계산한 이 회차의 금액. 동의 기록이 없어 결제하지 않을 회차이면 null이다
     * @param payments
     *            발견한 결제. 이유가 ATTEMPTS_EXHAUSTED이면 비어 있다
     * @param clearable
     *            "새로 결제"를 선택할 수 있는지. 선택하면 업체에서 모두 환급했는지 다시 조회한다. 종료한 정기 결제이면 확인을 끝내는 것이며 결제하지 않는다. 업체에 결제가 남아 있으면 환급 여부
     *            확인으로 넘긴다
     */
    public record RestoreReview(RestoreReviewReason reason, int cycleNo, @Nullable Long expectedWon,
            List<RestoreReviewPayment> payments, boolean clearable) {
    }

    /** 다시 적용으로 종료한 정기 결제의 환급을 확인한 결정. */
    public enum RefundCheckDecision {

        /** 환급을 요청했다. 같은 금액의 환급이 결제대행 업체에 이미 있으면 다시 환급하지 않는다. */
        REQUESTED,

        /** 이미 환급했거나 환급할 금액이 없음을 확인했다. */
        CONFIRMED
    }

    /**
     * 다시 적용으로 종료한 정기 결제의 환급 확인. 종료한 사실만 다시 적용하고 환급은 요청하지 않으므로 관리자가 확인한다.
     *
     * @param orderId
     *            환급을 요청할 회차의 주문
     * @param refundWon
     *            종료한 날까지 이용한 기간을 제외하고 계산한 환급액. 백업 뒤에 결제한 회차가 있으면 실제와 다를 수 있다. 0이면 요청할 수 없고, 확인한 뒤에는 0이다
     * @param foundPayments
     *            결제대행 업체에 남아 있지만 이 사이트에 주문이 없는 결제. 환급하려면 업체의 관리 화면에서 환급해야 하고, refundWon에 포함되지 않는다. 없으면 비어 있다
     * @param checkedAt
     *            확인한 때. 아직 확인하지 않았으면 checkedBy, decision과 함께 null이다
     */
    public record RefundCheck(Instant since, long orderId, String orderNumber, long refundWon,
            List<RestoreReviewPayment> foundPayments, @Nullable Instant checkedAt, @Nullable String checkedBy,
            @Nullable RefundCheckDecision decision) {
    }

    /**
     * 환급 확인의 결정.
     *
     * @param refundWon
     *            REQUESTED일 때 화면에서 확인한 환급액. 지금 계산한 금액과 다르면 409(refund-changed)로 응답한다. CONFIRMED이면 비워 둔다
     */
    public record RefundCheckRequest(@NotNull RefundCheckDecision decision, @Nullable @Min(1) Long refundWon) {
    }

    /**
     * 관리자의 정기 결제 목록의 한 줄.
     *
     * @param nextChargeOn
     *            대금을 결제하는 다음 날. 구매자의 목록과 같은 값이다
     * @param nextChargeWon
     *            그날 결제하는 금액(원)
     * @param restoreReview
     *            복원 뒤 관리자가 확인해야 하는 이유. 없으면 null이다
     * @param refundCheckNeeded
     *            다시 적용으로 종료해 환급 여부를 확인해야 하는지
     */
    public record AdminSubscriptionSummary(long id, long firstOrderId, String firstOrderNumber, String name,
            @Nullable String buyerEmailMasked, SubscriptionStatus status, long amountWon, CycleUnit cycleUnit,
            int cycleCount, int currentCycleNo, LocalDate currentPeriodStart, LocalDate currentPeriodEnd,
            @Nullable LocalDate nextChargeOn, @Nullable Long nextChargeWon, int chargeFailures,
            @Nullable LocalDate nextRetryOn,
            @Nullable Instant endedAt, @Nullable EndReason endReason,
            @Nullable RestoreReviewReason restoreReview, boolean refundCheckNeeded) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return CommerceAuditAction.ORDER + ":" + firstOrderId;
        }
    }

    /**
     * 정기 결제의 금액 변경과 그 구매자의 응답.
     *
     * @param postponedFrom
     *            동의 요청을 발송한 날부터 결제 예정일까지 7일이 되지 않아 인상을 뒤의 회차로 옮겼으면 처음의 적용 예정일. appliesOn이 옮긴 날이다. 옮기지 않았으면 null이다
     * @param requestFailedAt
     *            구매자에게 동의 요청을 발송하지 못한 마지막 때. 뒤에 발송했거나, 구매자가 응답했거나, 정기 결제가 이용 중이 아니어서 더 요청하지 않으면 null이다
     */
    public record AdminPriceConsent(long priceChangeId, boolean introEnded, long newPriceWon, int appliesCycleNo,
            LocalDate appliesOn, @Nullable LocalDate postponedFrom, PriceConsentStatus status,
            @Nullable Instant respondedAt, @Nullable Instant requestFailedAt) {
    }

    /**
     * 관리자의 정기 결제 상세.
     *
     * @param developmentActions
     *            다음 회차의 결제와 통지를 지금 실행하고 날짜를 앞당길 수 있는지. 운영 환경에서는 false이고 그 API도 404다
     * @param inquiryFailedAt
     *            결제하기 전에 결제대행 업체에 조회하지 못해 결제를 미루기 시작한 때. 업체가 결제를 거절한 것이 아니다. 조회하고 있으면 null이다
     * @param restoreReview
     *            복원 뒤 관리자가 확인해야 하는 회차
     * @param refundCheck
     *            다시 적용으로 종료한 정기 결제의 환급 확인. 확인한 뒤에도 기록을 표시한다
     */
    public record AdminSubscriptionDetail(AdminSubscriptionSummary summary, @Nullable Long memberId,
            long regularPriceWon, int introCycles, NoConsentAction introWithoutConsent,
            @Nullable CancellationChoice cancelChoice, @Nullable Instant cancelRequestedAt,
            @Nullable String cancelRequestedBy, @Nullable String cancelReason, @Nullable String paymentMethod,
            boolean revokeFailed, List<SubscriptionCycle> cycles, List<AdminPriceConsent> priceConsents,
            CancellationPage cancellation, boolean developmentActions, @Nullable Instant inquiryFailedAt,
            @Nullable RestoreReview restoreReview, @Nullable RefundCheck refundCheck) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return summary.subjectRef();
        }
    }

    /**
     * 개발 환경에서 정기 결제의 날짜를 앞당긴다.
     *
     * @param days
     *            앞당길 일수. 결제일이 오늘보다 앞이 되면 409로 거부한다
     */
    public record DateAdvanceRequest(@NotNull @Min(1) @Max(3650) Integer days) {
    }

    /**
     * 판매자의 해지. 바로 종료하고 이용하지 않은 기간의 금액을 환급한다.
     *
     * @param refundWon
     *            관리자가 상세에서 확인한, 바로 종료할 때의 환급액. 지금 계산한 금액과 다르면 해지하지 않고 409(refund-changed)로 응답한다
     */
    public record SellerCancelRequest(@NotBlank @Size(max = 1000) String reason, @NotNull @Min(0) Long refundWon) {
    }

    /**
     * 예고하기 전에 확인할 금액 변경. 대상은 정기 결제의 번호나 사이트의 상품 참조값 가운데 하나로 지정한다.
     */
    public record PriceChangePreviewRequest(@Nullable @Size(max = 1000) List<@NotNull Long> subscriptionIds,
            @Nullable @Size(max = 200) String siteItemReference, @NotNull @Min(0) Long newPriceWon,
            @NotNull LocalDate effectiveOn, @NotNull NoConsentAction withoutConsent,
            @NotBlank @Size(max = 1000) String reason) {
    }

    /**
     * 금액 변경을 지금 예고하면 적용되는 대상.
     *
     * @param targets
     *            실제로 적용되는 정기 결제의 수
     * @param ended
     *            번호로 지정했지만 이미 종료되어 제외되는 수. 상품으로 지정하면 종료된 것은 처음부터 대상이 아니므로 0이다
     * @param cancelScheduled
     *            해지를 예약해 제외되는 수
     * @param sameAmount
     *            변경할 금액과 이미 같은 금액이라 제외되는 수
     * @param consentRequired
     *            금액이 올라 구매자에게 동의를 요청하는 수
     * @param postponed
     *            구매자가 응답할 시간이 모자라, 적용 시작일 뒤의 첫 회차가 아니라 그 뒤의 회차부터 적용하는 수
     */
    public record PriceChangePreview(int targets, int ended, int cancelScheduled, int sameAmount,
            int consentRequired, int postponed, List<PriceChangePreviewGroup> groups) {
    }

    /**
     * 상품의 이름과 종전 금액이 같은 대상.
     *
     * @param firstAppliesOn
     *            새 금액을 처음 결제하는 날 가운데 가장 이른 날
     * @param lastAppliesOn
     *            새 금액을 처음 결제하는 날 가운데 가장 늦은 날
     */
    public record PriceChangePreviewGroup(String name, long oldWon, int count, LocalDate firstAppliesOn,
            LocalDate lastAppliesOn) {
    }

    /**
     * 금액 변경의 예고. 대상은 정기 결제의 번호나 사이트의 상품 참조값 가운데 하나로 지정한다.
     *
     * @param expectedTargets
     *            관리자가 미리 보기에서 확인한 대상의 수. 실제 대상의 수와 다르면 예고하지 않고 409(price-change-targets-changed)로 응답한다
     */
    public record PriceChangeCreateRequest(@Nullable @Size(max = 1000) List<@NotNull Long> subscriptionIds,
            @Nullable @Size(max = 200) String siteItemReference, @NotNull @Min(0) Long newPriceWon,
            @NotNull LocalDate effectiveOn, @NotNull NoConsentAction withoutConsent,
            @NotBlank @Size(max = 1000) String reason, @NotNull @Min(1) Integer expectedTargets) {

        /** 미리 보기와 함께 사용하는 내용. */
        public PriceChangePreviewRequest content() {
            return new PriceChangePreviewRequest(subscriptionIds, siteItemReference, newPriceWon, effectiveOn,
                    withoutConsent, reason);
        }
    }

    /** 금액 변경의 예고와 동의 현황. */
    public record AdminPriceChange(long id, @Nullable String siteItemReference, long newPriceWon, LocalDate effectiveOn,
            NoConsentAction withoutConsent, @Nullable String reason, @Nullable String announcedBy, Instant announcedAt,
            int targets, int consented, int declined, int pending, int lapsed) {
    }
}
