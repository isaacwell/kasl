package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalChannel;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** 청약철회 API의 요청과 응답. */
public final class WithdrawalDtos {

    private WithdrawalDtos() {
    }

    /**
     * 구매자가 그 주문의 청약철회를 신청할 수 있는지와 지금까지의 신청.
     *
     * @param open
     *            지금 신청할 수 있는지
     * @param until
     *            마음이 바뀐 경우의 마지막 날. 기간이 시작하지 않았으면 {@code null}이다
     * @param untilNotAsAgreed
     *            표시·광고나 계약과 다른 경우의 마지막 날
     * @param restrictedLines
     *            청약철회가 제한될 수 있는 상품의 순서
     * @param available
     *            신청할 수 있는 상품과 수량. 이미 수락했거나 처리하는 중인 수량은 제외한다. 남은 수량이 없는 상품은 없다
     * @param requests
     *            지금까지의 신청. 최근 것이 먼저다
     */
    public record MyWithdrawalInfo(boolean open, @Nullable LocalDate until, @Nullable LocalDate untilNotAsAgreed,
            List<Integer> restrictedLines, List<WithdrawalQuantity> available, List<MyWithdrawal> requests) {
    }

    /** 상품의 순서와 수량. */
    public record WithdrawalQuantity(@NotNull Integer lineSeq, @NotNull @Min(1) Integer quantity) {
    }

    /** 환급 기한을 계산하는 기준(전자상거래법 제18조 제2항). */
    public enum RefundDueRule {

        /** 보낸 물건만 철회했다. 돌려받은 날부터 3영업일이고, 돌려받은 날을 기록하기 전에는 기한이 없다. */
        FROM_RETURN,

        /** 용역이나 디지털 콘텐츠, 보내지 않은 물건만 철회했다. 청약철회를 한 날부터 3영업일이다. */
        FROM_DECLARATION,

        /** 둘 다 있다. refundDueOn은 물건이 아닌 상품의 기한이고, 물건은 돌려받은 날부터 3영업일이다. */
        MIXED
    }

    /**
     * 청약철회한 상품과 처리한 결과.
     *
     * @param quantity
     *            신청한 수량
     * @param acceptedQuantity
     *            수락한 수량. 처리하기 전이면 0이다
     * @param rejectedQuantity
     *            거절한 수량. 처리하기 전이면 0이다
     */
    public record WithdrawalItem(int lineSeq, String name, @Nullable String option, long unitPriceWon, int quantity,
            int acceptedQuantity, int rejectedQuantity, @Nullable WithdrawalRejectionBasis rejectionBasis,
            @Nullable String rejectionReason, @Nullable WithdrawalRejectionBasis ordinaryRejectionBasis,
            @Nullable String ordinaryRejectionReason) {
    }

    /**
     * 구매자의 청약철회 신청.
     *
     * @param partlyRejected
     *            ACCEPTED인데 신청한 상품이나 수량의 일부를 거절했는지
     * @param refundDueUnknown
     *            기한이 진행되지만 공휴일을 알 수 없는 해라서 날짜를 계산할 수 없는지. 돌려받은 날을 기록하기 전이라 기한이 없는 것과 구분한다
     * @param shortfallBasis
     *            수락한 상품의 대금보다 적게 환급하는 근거. 근거를 기록하지 않았으면 {@code null}
     * @param shortfallReason
     *            그 근거에 관해 판매자가 구매자에게 알린 설명
     * @param corrections
     *            판매자가 환급할 금액을 정정한 기록. 정정한 순서다
     */
    public record MyWithdrawal(long id, WithdrawalGround ground, WithdrawalStatus status, LocalDate declaredOn,
            Instant receivedAt, List<WithdrawalItem> items, boolean partlyRejected, RefundDueRule refundDueRule,
            @Nullable LocalDate refundDueOn, boolean refundDueUnknown, @Nullable LocalDate returnedOn,
            @Nullable Long acceptedRefundWon, @Nullable Instant decidedAt, @Nullable Instant closedAt,
            @Nullable WithdrawalGround acceptedGround, @Nullable String acceptedGroundReason,
            @Nullable RefundShortfallBasis shortfallBasis, @Nullable String shortfallReason,
            List<MyRefundCorrection> corrections) {
    }

    /**
     * 판매자가 환급할 금액을 정정한 기록. 정정할 때 구매자에게 이메일로 알린 내용과 같고, 처리한 관리자는 포함하지 않는다.
     *
     * @param beforeWon
     *            정정하기 전의 환급 총액
     * @param totalWon
     *            정정한 환급 총액. 이미 환급한 금액을 포함한다
     * @param refundedWon
     *            정정할 때까지 환급한 금액
     */
    public record MyRefundCorrection(Instant correctedAt, long beforeWon, long totalWon, long refundedWon,
            RefundCorrectionBasis basis, String reason) {
    }

    /** 구매자의 신청. knownOn은 표시·광고나 계약과 다른 사실을 안 날이다. items를 생략하면 신청할 수 있는 상품 전체다. */
    public record WithdrawalCreateRequest(@NotNull WithdrawalGround ground, @Nullable LocalDate knownOn,
            @Nullable @Size(max = 2000) String detail,
            @Nullable @Size(max = 200) List<@Valid WithdrawalQuantity> items) {
    }

    /** 관리자의 청약철회 목록의 조건. */
    public enum WithdrawalFilter {

        /** 전체. */
        ALL,

        /** 처리를 기다리는 신청. 환급 기한이 가까운 순서다. */
        REQUESTED,

        /** 수락했고 환급이 끝나지 않은 신청. 환급 기한이 가까운 순서다. */
        REFUNDING,

        /** 사이트의 처리에 전달하지 못한 신청. */
        DELIVERY_FAILED
    }

    /**
     * 관리자의 청약철회 목록의 한 줄.
     *
     * @param partlyRejected
     *            ACCEPTED인데 신청한 상품이나 수량의 일부를 거절했는지
     * @param refundDueRule
     *            기한의 기준. MIXED이면 refundDueOn은 물건이 아닌 상품의 기한이므로, 지났어도 물건의 기한이 지난 것은 아니다
     * @param refundDueUnknown
     *            기한이 진행되지만 공휴일을 알 수 없는 해라서 날짜를 계산할 수 없는지
     * @param businessDaysLeft
     *            환급 기한까지 남은 영업일. 기한이 지났으면 음수이고, 기한이 없거나 영업일을 계산할 수 없으면 {@code null}이다
     */
    public record AdminWithdrawalSummary(long id, long orderId, String orderNumber, WithdrawalStatus status,
            WithdrawalGround ground, WithdrawalChannel channel, LocalDate declaredOn, Instant receivedAt,
            boolean partlyRejected, @Nullable LocalDate returnedOn, RefundDueRule refundDueRule,
            @Nullable LocalDate refundDueOn, boolean refundDueUnknown, @Nullable Integer businessDaysLeft,
            @Nullable Instant closedAt,
            boolean deliveryFailed) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return CommerceAuditAction.ORDER + ":" + orderId;
        }
    }

    /**
     * 거절할 수 있는 근거.
     *
     * @param reason
     *            선택할 수 없는 이유(문구). 선택할 수 있으면 {@code null}
     * @param guide
     *            선택하기 전에 확인할 내용(문구). 없으면 {@code null}
     */
    public record RejectionOption(WithdrawalRejectionBasis basis, boolean selectable, @Nullable String reason,
            @Nullable String guide) {
    }

    /**
     * AS_AGREED로 거절할 때 함께 정하는, 일반 청약철회도 할 수 없는 근거.
     *
     * @param decided
     *            기간이 지나 이미 정해진 근거. 있으면 관리자가 선택하지 않는다
     * @param options
     *            관리자가 선택할 근거. decided가 있으면 비어 있다
     */
    public record OrdinaryRejection(@Nullable WithdrawalRejectionBasis decided, List<RejectionOption> options) {
    }

    /**
     * 수락한 상품의 대금보다 적게 환급하는 근거.
     *
     * @param forNotAsAgreed
     *            표시·계약과 다르다는 이유로 수락할 때도 선택할 수 있는지. 일반 청약철회로 수락하면 모두 선택할 수 있다
     * @param guide
     *            선택하기 전에 확인할 내용(문구)
     */
    public record ShortfallOption(RefundShortfallBasis basis, boolean forNotAsAgreed, String guide) {
    }

    /**
     * 관리자가 처리하는 상품. 거절의 근거는 상품마다 다르다.
     *
     * @param rejectionOptions
     *            이 상품을 거절할 수 있는 근거. 처리가 끝났으면 비어 있다
     * @param ordinaryRejection
     *            표시·계약과 다르다는 신청을 AS_AGREED로 거절할 때 함께 정하는 근거. 그 신청이 아니거나 처리가 끝났으면 {@code null}
     */
    public record AdminWithdrawalItem(WithdrawalItem item, List<RejectionOption> rejectionOptions,
            @Nullable OrdinaryRejection ordinaryRejection) {
    }

    /** 관리자의 청약철회 상세. 금액은 입력할 때 참고로 표시하는 값이고 계산한 환급 금액이 아니다. */
    public record AdminWithdrawalDetail(AdminWithdrawalSummary summary, @Nullable String detail,
            @Nullable LocalDate knownOn, String registeredBy, @Nullable String contactName,
            @Nullable String contactEmail, long paidWon, long refundedWon, long refundPendingWon, long refundableWon,
            @Nullable Long delayInterestWon, List<AdminWithdrawalItem> items, List<OrderDtos.OrderLineItem> lines,
            List<OrderDtos.OrderChargeItem> charges, OrderDtos.@Nullable OrderReturnCost returnCost,
            List<ShortfallOption> shortfallOptions,
            @Nullable Long acceptedRefundWon, @Nullable RefundShortfallBasis shortfallBasis,
            @Nullable String shortfallReason, @Nullable String decidedBy, @Nullable Instant decidedAt,
            List<RefundDtos.AdminRefund> refunds, @Nullable String deliveryError,
            @Nullable Instant deliveryFailedAt, @Nullable WithdrawalGround acceptedGround,
            @Nullable String acceptedGroundReason) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return summary.subjectRef();
        }
    }

    /**
     * 화면 밖에서 받은 신청의 등록. contactName과 contactEmail은 거래 기록을 분리 보관한 주문의 신청에서만 필요하다. items를 생략하면 신청할 수 있는 상품 전체다.
     */
    public record WithdrawalRegisterRequest(@NotNull Long orderId, @NotNull WithdrawalGround ground,
            @NotNull WithdrawalChannel channel, @NotNull LocalDate declaredOn, @Nullable LocalDate knownOn,
            @Nullable @Size(max = 2000) String detail, @Nullable @Size(max = 100) String contactName,
            @Nullable @Email @Size(max = 254) String contactEmail,
            @Nullable @Size(max = 200) List<@Valid WithdrawalQuantity> items) {
    }

    /**
     * 상품 하나의 거절. ordinaryBasis와 ordinaryReason은 AS_AGREED로 거절하고 일반 청약철회 기간이 지나지 않았을 때 필요하다.
     *
     * @param quantity
     *            거절하는 수량. 생략하면 신청한 수량 전체다. 모두 거절할 때는 사용하지 않는다
     */
    public record WithdrawalItemRejection(@NotNull Integer lineSeq, @Nullable @Min(1) Integer quantity,
            @NotNull WithdrawalRejectionBasis basis, @NotBlank @Size(max = 1000) String reason,
            @Nullable WithdrawalRejectionBasis ordinaryBasis, @Nullable @Size(max = 1000) String ordinaryReason) {
    }

    /** 수락. rejections에 있는 상품은 거절하고 나머지를 수락한다. 수락한 상품의 대금보다 적게 환급하면 근거를 선택한다. */
    public record WithdrawalAcceptRequest(@NotNull @Min(0) Long refundWon,
            @Nullable @Size(max = 200) List<@Valid WithdrawalItemRejection> rejections,
            @Nullable RefundShortfallBasis shortfallBasis, @Nullable @Size(max = 1000) String shortfallReason,
            @Nullable Boolean asChangeOfMind, @Nullable @Size(max = 1000) String asChangeOfMindReason) {
    }

    /** 모두 거절. 신청한 상품마다 근거와 이유가 있어야 한다. */
    public record WithdrawalRejectRequest(
            @NotEmpty @Size(max = 200) List<@Valid WithdrawalItemRejection> rejections) {
    }

    /** 돌려받은 날. */
    public record WithdrawalReturnedRequest(@NotNull LocalDate returnedOn) {
    }
}
