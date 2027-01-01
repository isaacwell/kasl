package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.RefundStatus;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreSource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** 환급 API의 요청과 응답. */
public final class RefundDtos {

    private RefundDtos() {
    }

    /** 백업 뒤에 직접 환급한 기록을 적용하지 못한 이유. */
    public enum UnappliedReason {

        /** 결제를 결제대행 업체에 확인하는 중이다. 확인되면 자동으로 적용한다. */
        WAITING,

        /** 대응하는 결제를 찾지 못했다. */
        NOT_FOUND,

        /** 결제에서 환급할 수 있는 금액보다 많다. 같은 환급을 이미 기록했을 수 있다. */
        EXCEEDS
    }

    /**
     * 백업 뒤에 직접 환급한 기록 가운데 복원한 DB에 적용하지 못한 것.
     *
     * @param orderNumber
     *            환급할 때의 주문 번호. 복원한 뒤에 다시 반영한 정기 결제의 회차는 주문 번호가 다르다
     * @param attemptRef
     *            업체에 보낸 결제의 참조 번호(업체의 관리 화면에서 주문 번호로 표시되는 값)
     * @param refundedOn
     *            환급한 날
     */
    public record UnappliedRefund(long id, String orderNumber, String attemptRef, long amountWon,
            LocalDate refundedOn, RefundReason reason, UnappliedReason unapplied) {
    }

    /**
     * 환급 화면에 표시하는 복원의 안내.
     *
     * @param held
     *            관리자가 아직 확인하지 않았는지. 정기 결제를 제공하는 사이트이면 자동 결제도 보류하고 있다
     * @param releasable
     *            환급 화면에서 확인을 끝낼 수 있는지. 정기 결제를 제공하는 사이트이면 거짓이고, 정기 결제 화면에서 보류를 해제한다
     * @param source
     *            복원을 알게 된 방법. 복원한 적이 없으면 null이고, 그때는 다른 값도 비어 있다
     * @param detectedAt
     *            복원을 감지한 때. 확인을 끝낼 때 그대로 보낸다
     * @param lostSince
     *            이때부터 detectedAt까지의 환급은 기록이 사라졌을 수 있다. 알 수 없으면 null이다
     * @param logUntil
     *            다시 적용한 기록 가운데 가장 늦은 시각. 다시 적용한 기록이 없으면 null이다
     * @param matchedRefunds
     *            업체에서 확인해 기록한 복원 전의 환급의 수. 업체의 환급 한 건은 나누어 기록했어도 하나로 센다
     * @param stoppedRefunds
     *            복원 전의 환급과 같은 것인지 알 수 없어 요청하지 않았고 아직 관리자가 처리하지 않은 환급의 수
     * @param unapplied
     *            적용하지 못한 직접 환급. held가 거짓이어도 남아 있을 수 있다
     */
    public record RestoreNotice(boolean held, boolean releasable, @Nullable RestoreSource source,
            @Nullable Instant detectedAt, @Nullable Instant lostSince, @Nullable Instant logUntil, int matchedRefunds,
            int stoppedRefunds, List<UnappliedRefund> unapplied, @Nullable Instant releasedAt,
            @Nullable String releasedBy) {
    }

    /** 환급 목록의 조건. */
    public enum RefundFilter {

        /** 전체. */
        ALL,

        /** 업체에 요청했고 결과를 확인하는 중인 환급. */
        IN_PROGRESS,

        /** 실패한 환급. */
        FAILED,

        /** 환급되었지만 주문에 반영하지 못한 환급. */
        FOLLOWUP
    }

    /**
     * 환급. failureCategory는 실패한 이유의 종류로, REJECTED(업체의 거절), REFUNDED_AT_PROVIDER(거절된 뒤 업체에서 환급한 금액이 확인되어 다시 시도할 수 없음),
     * REPLACED_BY_MANUAL(직접 환급한 것으로 기록해 다시 시도할 수 없음), AMOUNT_CHANGED(업체의 누적 환급액이 기록과 다름), EXCEEDED(남은 금액보다 많음),
     * PROVIDER_REFUND_FOUND(업체의 관리 화면에서 한 환급이 이 환급과 같은 것인지 확인해야 함), FOUND_AFTER_RESTORE(백업에서 복원하기 전에 처리한 것으로 보이는 환급이
     * 확인됨), PARTIAL_UNSUPPORTED(일부 환급을 지원하지 않음), PAYMENT_MISMATCH(업체의 결제가 기록과 다름), DISMISSED(환급하지 않기로 하고 끝냄),
     * CORRECTED(금액을 정정하고 끝냄)다. origin은 module(이 사이트가 요청), provider-side(결제대행 업체의 관리 화면에서 취소), manual(업체를 거치지 않음),
     * auto-cancel(자동 취소)이다. delayInterestWon은 기한이 지나 환급 금액과 별도로 지급해야 하는 지연배상금으로, 끝나지 않은 환급이면 오늘 환급된다고 가정한 예상 금액이고 끝난
     * 환급이면 끝난 날까지로 확정한 금액이다. 결제대행 업체를 통해 지급할 수 없으므로 amountWon에 포함하지 않는다. delayInterestPaidOn과 delayInterestMethod는 따로
     * 지급한 날과 방법이고, 지급한 사실을 기록하지 않았으면 null이다. manuallyReplaceable은 이 실패한 환급을 직접 환급한 것으로 기록할 수 있는지이고, manualAmountWon은 그때
     * 기록해야 하는 금액이다(업체의 관리 화면에서 일부를 환급했으면 나머지 금액이다). goodsAmountWon은 물건과 그 밖의 상품을 함께 철회해 기한이 둘인 환급에서 물건의 대금이고,
     * goodsDueOn은 그 대금의 기한이다(물건을 돌려받지 않았으면 null). 이때 dueOn은 나머지 금액의 기한이다. dismissible은 환급하지 않기로 하고 끝낼 수 있는지이고,
     * dismissedAt·dismissedBy·dismissedReason은 끝낸 때와 처리한 사람, 이유다. correctable은 금액을 정정할 수 있는 법정 환급인지이고, corrected로 시작하는
     * 값은 정정한 때와 처리한 사람, 정정한 뒤 더 환급하기로 한 금액, 근거, 이유다(amountWon은 정정하기 전의 금액이다). correctedSuccessorId는 정정한 금액을 이어받은 새 환급의
     * 번호이고, 더 환급할 금액이 없으면 null이다. restoreMatchedAt은 복원 전에 처리한 환급으로 확인해 업체에 다시 요청하지 않은 때이고, 그런 환급이 아니면 null이다.
     * providerMatch는 업체의 관리 화면에서 한 환급을 어느 실패한 환급에서 제외했는지로, SINGLE(실패한 환급이 하나뿐임), ORDERED(여럿이어서 기한이 빠른 것부터 제외함),
     * CONFIRMED(관리자가 같은 환급으로 확인함), UNMATCHED(제외한 환급이 없음)이고 다른 환급이면 null이다. confirmableWon은 이 실패한 환급을 업체의 관리 화면에서 한 환급과
     * 같은 것으로 확인할 수 있는 금액이고, 확인할 수 없으면 null이다.
     */
    public record AdminRefund(long id, long orderId, String orderNumber, @Nullable Long withdrawalId, long amountWon,
            RefundStatus status, RefundReason reason, @Nullable String reasonText, String origin,
            @Nullable String manualMethod, String actor, @Nullable LocalDate dueOn,
            @Nullable Long goodsAmountWon, @Nullable LocalDate goodsDueOn, @Nullable Long delayInterestWon,
            @Nullable LocalDate delayInterestPaidOn, @Nullable String delayInterestMethod, Instant requestedAt,
            @Nullable Instant completedAt, @Nullable String failureCategory,
            @Nullable String failureText, boolean retryable, boolean manuallyReplaceable,
            @Nullable Long manualAmountWon, boolean dismissible, @Nullable Instant dismissedAt,
            @Nullable String dismissedBy, @Nullable String dismissedReason,
            boolean correctable, @Nullable Instant correctedAt, @Nullable String correctedBy,
            @Nullable Long correctedAmountWon, @Nullable RefundCorrectionBasis correctedBasis,
            @Nullable String correctedReason, @Nullable Long correctedSuccessorId,
            @Nullable String followupError, @Nullable Instant restoreMatchedAt, @Nullable String providerMatch,
            @Nullable Long confirmableWon) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return CommerceAuditAction.ORDER + ":" + orderId;
        }
    }

    /** 환급의 실행. */
    public record RefundCreateRequest(@NotNull Long orderId, @NotNull @Min(1) Long amountWon,
            @NotNull RefundReason reason, @Nullable @Size(max = 1000) String reasonText) {
    }

    /**
     * 실패한 환급을 결제대행 업체를 거치지 않고 직접 환급한 사실의 기록. 이유, 청약철회, 환급 기한은 실패한 환급에서 이어받는다. amountWon은 실패한 환급에서 남은
     * 금액(manualAmountWon)과 같아야 한다. 여러 번에 나누어 환급했으면 모두 환급한 뒤 마지막으로 환급한 날로 한 번 기록한다. delayInterestWon은 함께 지급한 지연배상금이고,
     * 입력하지 않으면 지급해야 하는 금액을 계산해 기록한다.
     */
    public record ManualReplacementRequest(@NotNull @Min(1) Long amountWon, @NotNull LocalDate refundedOn,
            @NotBlank @Size(max = 200) String method, @Nullable @Min(0) Long delayInterestWon) {
    }

    /** 실패한 환급을 환급하지 않기로 하고 끝내는 요청. reason은 필수이고, 구매자의 개인정보를 적지 않는다(전자우편주소와 계좌번호·전화번호로 보이는 숫자는 거부한다). */
    public record RefundDismissalRequest(@NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 법에 따라 돌려주어야 하는 환급의 금액을 정정하기 전에 확인할 값.
     *
     * @param owedWon
     *            정정하기 전의 남은 금액. 정정 요청에 그대로 보낸다
     * @param refundedWon
     *            같은 환급에서 이미 환급한 금액
     * @param beforeWon
     *            정정하기 전에 환급하기로 한 총액. 같은 결제의 다른 환급이 먼저 끝나 결제의 남은 금액이 부족하면 refundedWon과 owedWon의 합계보다 많다
     * @param paidWon
     *            결제 금액
     * @param refundableWon
     *            결제에서 더 환급할 수 있는 금액
     * @param dueOn
     *            법정 기한. 정정해도 달라지지 않는다
     * @param delayInterestWon
     *            남은 금액을 오늘 환급한다고 가정한 지연배상금
     * @param withdrawal
     *            청약철회의 환급이면 수락할 때의 내용
     * @param bases
     *            이 환급의 이유에 사용하는 근거
     * @param requestSupported
     *            결제대행 업체에 일부 금액의 환급을 요청할 수 있는지. 아니면 직접 환급한 기록만 선택할 수 있다
     * @param cardPaid
     *            카드로 결제했는지. 카드 결제는 결제를 취소해 환급하는 것이 원칙이다(전자상거래법 제18조 제3항)
     * @param buyerEmailKnown
     *            구매자에게 정정한 내용을 보낼 이메일 주소가 있는지
     * @param closingRefundIds
     *            정정하면 함께 닫는 실패한 환급. 요청한 환급을 포함한다
     */
    public record CorrectionOptions(long refundId, long orderId, long owedWon, long refundedWon, long beforeWon,
            long paidWon,
            long refundableWon, @Nullable LocalDate dueOn, @Nullable Long goodsAmountWon,
            @Nullable LocalDate goodsDueOn, @Nullable Long delayInterestWon,
            @Nullable CorrectionWithdrawal withdrawal, List<CorrectionBasisOption> bases, boolean requestSupported,
            boolean cardPaid, boolean buyerEmailKnown, List<Long> closingRefundIds) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return CommerceAuditAction.ORDER + ":" + orderId;
        }
    }

    /**
     * 정정할 환급이 속한 청약철회.
     *
     * @param acceptedRefundWon
     *            수락하면서 구매자에게 알린 환급액
     * @param fullWon
     *            환급한 총액이 이 금액 이상이면 공제의 근거를 저장하지 않는다
     * @param leastWon
     *            환급한 총액이 이 금액 이상이면 입력의 오류로 정정할 수 있다
     * @param acceptedGround
     *            수락한 근거
     */
    public record CorrectionWithdrawal(long id, long acceptedRefundWon, long fullWon, long leastWon,
            WithdrawalGround acceptedGround, @Nullable RefundShortfallBasis shortfallBasis,
            @Nullable String shortfallReason) {
    }

    /**
     * 정정의 근거.
     *
     * @param guide
     *            선택하기 전에 확인할 내용(문구)
     * @param selectable
     *            선택할 수 있는지
     * @param refusal
     *            선택할 수 없는 이유(문구)
     * @param zeroAllowed
     *            더 환급하지 않고 끝내는 정정(0원)에 사용할 수 있는지
     * @param zeroRefusal
     *            0원 정정에 사용할 수 없는 이유(문구)
     */
    public record CorrectionBasisOption(RefundCorrectionBasis basis, String label, String guide, boolean selectable,
            @Nullable String refusal, boolean zeroAllowed, @Nullable String zeroRefusal) {
    }

    /** 정정한 금액의 처리 방법. */
    public enum CorrectionSettlement {

        /** 결제대행 업체에 환급을 요청한다. */
        REQUEST,

        /** 업체를 거치지 않고 직접 환급한 사실을 기록한다. */
        MANUAL
    }

    /** 정정하면서 기록하는 직접 환급. delayInterestWon은 함께 지급한 지연배상금이고, 입력하지 않으면 지급해야 하는 금액을 계산해 기록한다. */
    public record CorrectionManual(@NotNull LocalDate refundedOn, @NotBlank @Size(max = 200) String method,
            @Nullable @Min(0) Long delayInterestWon) {
    }

    /**
     * 금액의 정정. owedWon은 화면에 표시한 남은 금액이고 그 사이에 달라졌으면 거부한다. amountWon은 앞으로 더 환급할 금액이고 0원이면 더 환급하지 않고 끝낸다. reason은 구매자에게
     * 보내는 이메일에 그대로 표시하므로 이메일 주소와 계좌번호·전화번호로 보이는 숫자는 거부한다. settlement는 amountWon이 0보다 크면 필수이고 0이면 비워 둔다. manual은
     * settlement가 MANUAL일 때만 입력한다.
     */
    public record CorrectionRequest(@NotNull Long owedWon, @NotNull @Min(0) Long amountWon,
            @NotNull RefundCorrectionBasis basis, @NotBlank @Size(max = 500) String reason,
            @Nullable CorrectionSettlement settlement, @Nullable @Valid CorrectionManual manual) {
    }

    /** 정정한 결과. corrected는 정정한 환급, successor는 새 환급(더 환급하지 않으면 null), buyerNotified는 구매자에게 이메일을 보냈는지다. */
    public record CorrectionResult(AdminRefund corrected, @Nullable AdminRefund successor, boolean buyerNotified)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return corrected.subjectRef();
        }
    }

    /** 지연배상금을 따로 지급한 사실의 기록. method는 "계좌 이체"처럼 지급한 방법이고, 계좌번호나 전화번호는 받지 않는다. */
    public record DelayInterestPaymentRequest(@NotNull LocalDate paidOn, @NotBlank @Size(max = 50) String method) {
    }

    /** 결제대행 업체를 거치지 않은 환급의 기록. 지연배상금을 입력하면 환급한 날에 같은 방법으로 함께 지급한 것으로 기록한다. */
    public record ManualRefundCreateRequest(@NotNull Long orderId, @NotNull @Min(1) Long amountWon,
            @NotNull LocalDate refundedOn, @NotBlank @Size(max = 200) String method, @NotNull RefundReason reason,
            @Nullable @Size(max = 1000) String reasonText, @Nullable @Min(0) Long delayInterestWon) {
    }
}
