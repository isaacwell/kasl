package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.OrderChargeKind;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.WithdrawalLimit;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.legal.SalesKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** 주문 API의 요청과 응답. 금액은 원 단위의 정수다. */
public final class OrderDtos {

    private OrderDtos() {
    }

    /** 구매자에게 표시하는 결제의 진행 상황. */
    public enum BuyerPaymentState {

        /** 결제할 금액이 없는 주문이다. */
        NOT_REQUIRED,

        /** 결제를 시작하지 않았다. */
        NOT_STARTED,

        /** 결제창으로 이동했고 아직 돌아오지 않았다. 다시 결제할 수 있다. */
        WAITING,

        /** 결제의 결과를 확인하고 있다. 다시 결제할 수 없다. */
        CHECKING,

        /** 결제는 끝났고 주문을 처리하고 있다. */
        PROCESSING,

        /** 운영자가 결제를 취소하고 있다. */
        CANCELLING,

        /** 결제가 끝나고 주문이 확인되었다. */
        DONE,

        /** 결제하지 못했다. 다시 결제할 수 있다. */
        FAILED,

        /** 사이트의 확인에서 거부되어 결제를 진행하지 않았다. 대금은 결제되지 않았다. */
        REFUSED_BY_SITE,

        /** 주문이 다른 주문으로 대체되었다. */
        ORDER_CHANGED,

        /** 주문이 확인 전에 끝났다. */
        ORDER_ENDED
    }

    /** 주문한 상품. withdrawnQuantity는 청약철회를 수락한 수량이다. */
    public record OrderLineItem(int seq, SalesKind kind, String name, @Nullable String option, long unitPriceWon,
            int quantity, long amountWon, @Nullable String supplyTerms, List<OrderLineLabel> info,
            WithdrawalTerms.Rule withdrawalRule, @Nullable WithdrawalLimit withdrawalLimit, int withdrawalDays,
            @Nullable Instant supplyStartedAt, @Nullable Instant suppliedAt, int withdrawnQuantity) {
    }

    /** 상품 정보의 이름과 값. */
    public record OrderLineLabel(String label, String value) {
    }

    /** 배송비, 그 밖의 비용, 할인. 할인도 양수다. */
    public record OrderChargeItem(OrderChargeKind kind, String label, long amountWon) {
    }

    /** 단순 변심으로 물건을 반환할 때의 비용. amountWon은 BUYER_AMOUNT에, method(산정하는 방법)는 BUYER_METHOD에 있다. */
    public record OrderReturnCost(ReturnCost.Kind kind, @Nullable Long amountWon, @Nullable String method) {
    }

    /** 구매자나 받는 사람의 연락처. */
    public record OrderContact(@Nullable String name, @Nullable String email, @Nullable String phone,
            @Nullable String address) {

        @Override
        public String toString() {
            return "OrderContact[]";
        }
    }

    /**
     * 정기 결제의 조건.
     *
     * @param nextChargeOn
     *            오늘 결제하면 정해지는 2회차의 결제일. 정기 결제는 결제한 날에 시작하므로 다른 날에 결제하면 달라진다. 무료 기간이 남아 있으면 결제할 금액이 없는 회차의 날짜다. 시작했거나
     *            무효인 주문이면 null이고, 시작한 정기 결제의 결제일은 정기 결제의 상세에 있다
     * @param regularChargeOn
     *            오늘 결제하면 정해지는, 정상 금액을 처음 결제하는 날(introCycles + 1회차). 처음 회차가 무료이면 대금을 처음 결제하는 날이기도 하다. 처음 회차의 할인·무료가
     *            없으면(introCycles가 0) 첫 결제부터 정상 금액이므로 null이다. nextChargeOn이 null인 주문에서도 null이다
     * @param cancellationChoices
     *            이 사이트에서 구매자가 해지하는 방법
     */
    public record OrderRecurring(CycleUnit cycleUnit, int cycleCount, long regularPriceWon, int introCycles,
            NoConsentAction withoutConsent, @Nullable LocalDate nextChargeOn,
            @Nullable LocalDate regularChargeOn, List<CancellationChoice> cancellationChoices) {
    }

    /** 구매자의 주문 목록의 한 줄. */
    public record MyOrderSummary(String orderNumber, OrderStatus status, BuyerPaymentState payment, String firstItem,
            int itemCount, long totalWon, long refundedWon, Instant placedAt, @Nullable Instant payableUntil,
            @Nullable Long subscriptionId, @Nullable Integer cycleNo) {
    }

    /** 구매자의 결제 내용. */
    public record MyPayment(long amountWon, @Nullable PaymentMethodKind method, @Nullable Integer installmentMonths,
            @Nullable Instant approvedAt, @Nullable String approvalNumber) {
    }

    /** 구매자에게 표시하는 환급. */
    public record MyRefund(long amountWon, boolean completed, Instant requestedAt, @Nullable Instant completedAt) {
    }

    /**
     * 구매자의 주문 상세.
     *
     * @param refunds
     *            환급. 금액을 정정하거나 다른 환급으로 대신해 끝낸 실패한 환급은 처리하는 중이 아니므로 포함하지 않는다
     * @param refundCorrections
     *            청약철회가 아닌 환급의 금액을 정정한 기록. 청약철회의 기록은 withdrawal의 신청마다 있다
     */
    public record MyOrderDetail(String orderNumber, OrderStatus status, BuyerPaymentState payment,
            List<OrderLineItem> lines, List<OrderChargeItem> charges, long totalWon, long refundedWon,
            OrderContact buyer, @Nullable OrderContact recipient, Instant placedAt, @Nullable Instant payableUntil,
            @Nullable Instant confirmedAt, @Nullable Instant completedAt, @Nullable VoidCause voidCause,
            @Nullable String replacedBy, @Nullable MyPayment paid, List<MyRefund> refunds,
            List<WithdrawalDtos.MyRefundCorrection> refundCorrections,
            @Nullable OrderRecurring recurring, @Nullable Long subscriptionId, @Nullable Integer cycleNo,
            boolean contractAvailable, WithdrawalDtos.@Nullable MyWithdrawalInfo withdrawal,
            @Nullable OrderReturnCost returnCost) {
    }

    /** 구매자가 확인하는 문구 하나. */
    public record ConfirmationNotice(String item, @Nullable Integer lineSeq, boolean checkbox, String text,
            String textHash) {
    }

    /** 구매자의 주문 확인 화면. {@code termsVersion}은 이 주문에 적용될 이용약관의 버전이고, 시행 중인 약관이 없으면 {@code null}이다. */
    public record OrderConfirmationPage(String orderNumber, List<OrderLineItem> lines, List<OrderChargeItem> charges,
            long totalWon, @Nullable Instant payableUntil, OrderContact buyer, @Nullable OrderContact recipient,
            @Nullable OrderRecurring recurring, List<ConfirmationNotice> notices, @Nullable Integer termsVersion,
            OrderCheckout.Action action) {
    }

    /** 구매자가 확인한 항목. 표시만 하는 문구도 함께 보낸다. */
    public record ConfirmedNotice(@NotBlank @Size(max = 50) String item, @Nullable Integer lineSeq,
            @NotBlank @Size(max = 64) String textHash) {
    }

    /** 주문의 확인. */
    public record OrderConfirmRequest(@NotEmpty @Size(max = 500) List<@Valid ConfirmedNotice> confirmed) {
    }

    /** 확인의 결과. 결제할 금액이 있으면 launchPath로 이동한다. 없으면 이미 확정되었다. */
    public record OrderConfirmResult(boolean confirmed, @Nullable String launchPath) {
    }

    /**
     * 결제의 결과. reason은 일반 텍스트다. replacedBy는 같은 구매자의 새 주문일 때만 있다. enrollmentFailed는 정기 결제의 결제 수단을 등록하지 못해 결제를 시작하지 않았는지다.
     */
    public record PaymentStatusView(BuyerPaymentState state, @Nullable PaymentFailureCategory failure,
            @Nullable String reason, @Nullable String replacedBy, boolean enrollmentFailed) {
    }

    /**
     * 계약 내용을 적은 문서. 일반 텍스트다. locale은 문서를 작성한 언어(예: ko)로, 화면의 언어와 다르면 본문에 언어를 표시해야 한다. rewritten은 판매자의 주소가 없는 문서를 보낸 뒤
     * 판매자의 정보를 추가해 다시 작성한 문서인지다.
     */
    public record ContractDocumentView(String text, String locale, Instant createdAt, @Nullable Instant sentAt,
            @Nullable Instant deliveryFailedAt, boolean rewritten) {
    }

    /** 관리자의 주문 목록의 조건. */
    public enum OrderFilter {

        /** 전체. */
        ALL,

        /** 구매자의 확인·결제를 기다리는 주문. */
        PENDING,

        /** 확인되었고 공급이 끝나지 않은 주문. */
        TO_SUPPLY,

        /** 결제되었지만 주문의 처리가 끝나지 않은 주문. */
        FOLLOWUP,

        /** 취소해야 하는데 취소하지 못한 결제가 있는 주문. */
        CANCEL_FAILED,

        /** 확인·결제의 기한이 없는 대기 주문. 만든 순서다. */
        NO_DEADLINE
    }

    /** 관리자의 주문 목록의 한 줄. 전자우편주소는 일부를 가린다. */
    public record AdminOrderSummary(long id, String orderNumber, OrderStatus status, String firstItem, int itemCount,
            long totalWon, long paidWon, long refundedWon, @Nullable String buyerEmailMasked, Instant placedAt,
            @Nullable Instant payableUntil, @Nullable Instant confirmedAt, boolean checkingPayment,
            boolean followupFailed, boolean cancelFailed, boolean withdrawalOpen, @Nullable Long subscriptionId,
            @Nullable Integer cycleNo) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return CommerceAuditAction.ORDER + ":" + id;
        }
    }

    /** 관리자에게 표시하는 결제 시도. */
    public record AdminPayment(long id, PaymentOrigin origin, AttemptStatus status, String provider, String attemptRef,
            long amountWon, @Nullable Long capturedWon, long refundedWon, long refundPendingWon,
            @Nullable Boolean partiallyRefundable, @Nullable PaymentMethodKind method,
            @Nullable Integer installmentMonths, @Nullable String providerPaymentId, @Nullable String approvalNumber,
            Instant createdAt, @Nullable Instant approvedAt, @Nullable Instant closedAt,
            @Nullable Instant lastCheckedAt, @Nullable PaymentFailureCategory failure, @Nullable String failureCode,
            @Nullable String failureText) {
    }

    /** 구매자가 확인한 항목의 기록. */
    public record AdminConfirmation(String item, @Nullable Integer lineSeq, String messageKey, String textHash,
            String locale, Instant confirmedAt) {
    }

    /** 대체 관계에 있는 주문. */
    public record RelatedOrder(long id, String orderNumber, OrderStatus status, long totalWon, Instant placedAt) {
    }

    /** 계약 문서의 발송 상황. locale은 문서를 작성한 언어다. */
    public record ContractDelivery(String locale, Instant createdAt, @Nullable Instant sentAt,
            @Nullable Instant deliveryFailedAt,
            boolean sellerAddressIncluded) {
    }

    /** 실패한 처리. */
    public record OrderFailure(int count, @Nullable Instant failedAt, @Nullable String error) {
    }

    /** 관리자가 이 주문에 할 수 있는 처리. 권한은 화면이 따로 확인한다. */
    public record OrderActions(boolean supply, boolean checkPayment, boolean retry, boolean cancelPayment,
            boolean refund, boolean resendContract) {
    }

    /** 관리자의 주문 상세. contract는 최신 계약 문서이고, earlierContracts는 판매자의 정보를 추가해 다시 작성하기 전의 문서다. */
    public record AdminOrderDetail(long id, String orderNumber, OrderStatus status, List<OrderLineItem> lines,
            List<OrderChargeItem> charges, long totalWon, long paidWon, long refundedWon, OrderContact buyer,
            @Nullable Long memberId, boolean memberWithdrawn, @Nullable OrderContact recipient, String locale,
            @Nullable String subjectType, @Nullable String subjectReference, @Nullable String siteReference,
            Instant placedAt, String placedBy, @Nullable Instant payableUntil, @Nullable Instant confirmedAt,
            @Nullable Instant completedAt, @Nullable VoidCause voidCause, @Nullable String voidReason,
            @Nullable String voidedBy, @Nullable Instant voidedAt, @Nullable RelatedOrder replaces,
            @Nullable RelatedOrder replacedBy, @Nullable OrderRecurring recurring, @Nullable Long subscriptionId,
            @Nullable Integer cycleNo, List<AdminPayment> payments, List<RefundDtos.AdminRefund> refunds,
            List<WithdrawalDtos.AdminWithdrawalSummary> withdrawals, List<AdminConfirmation> confirmations,
            @Nullable ContractDelivery contract, List<ContractDelivery> earlierContracts,
            @Nullable OrderFailure followupFailure,
            @Nullable OrderFailure guardFailure, OrderActions actions,
            @Nullable OrderReturnCost returnCost) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return CommerceAuditAction.ORDER + ":" + id;
        }
    }

    /** 공급의 기록. lineSeq를 생략하면 모든 상품이다. completed가 false이면 공급의 시작만 기록한다. */
    public record OrderSupplyRequest(@Nullable Integer lineSeq, @NotNull Instant at, @NotNull Boolean completed) {
    }

    /** 결제 취소. */
    public record PaymentCancelRequest(@NotBlank @Size(max = 1000) String reason) {
    }
}
