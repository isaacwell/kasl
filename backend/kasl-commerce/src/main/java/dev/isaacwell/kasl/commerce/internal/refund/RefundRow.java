package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.RefundOrigin;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.RefundStatus;
import dev.isaacwell.kasl.commerce.RefundView;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 환급({@code commerce_refund}의 한 행).
 *
 * @param failure
 *            마지막 실패의 종류. 다시 요청하는 중이면 앞서 실패한 이유가 남아 있다
 * @param moduleAmount
 *            모듈이 금액을 정한 정기 결제 해지의 환급이거나 그것을 이어받았는지
 * @param restoreMatchedAt
 *            복원 전에 처리한 환급으로 확인해 업체에 다시 요청하지 않은 때
 * @param providerMatch
 *            업체의 관리 화면에서 한 환급이면 어느 환급에서 제외했는지
 * @param providerConfirmedFor
 *            관리자가 같은 환급으로 확인한 실패한 환급
 * @param remainingWon
 *            그 결제에서 더 환급할 수 있는 금액
 * @param owedWon
 *            실패한 환급에서 아직 환급하지 않은 금액: 그 뒤에 이 환급을 대신한 환급(업체의 관리 화면에서 환급한 것 포함)을 제외한 금액이다. 실패하지 않았거나 이미 대신했으면 0이다
 * @param unmatchedWon
 *            실패한 환급이면, 그 결제를 업체의 관리 화면에서 환급한 금액 가운데 어느 환급에서도 제외하지 않은 금액
 */
public record RefundRow(long id, long paymentId, long orderId, String orderNumber, @Nullable Long withdrawalId,
        RefundReason reason, @Nullable String reasonText, long amountWon, RefundStatus status, String requestKey,
        RefundOrigin origin, @Nullable String manualMethod, String actor, RefundDue due,
        @Nullable Long delayInterestWon, @Nullable LocalDate delayInterestPaidOn,
        @Nullable String delayInterestMethod, Instant requestedAt, @Nullable Instant completedAt,
        @Nullable Instant appliedAt, @Nullable RefundFailure failure, @Nullable String failureText,
        @Nullable String followupError, @Nullable Instant dismissedAt, @Nullable String dismissedBy,
        @Nullable String dismissedReason, @Nullable Instant correctedAt, @Nullable String correctedBy,
        @Nullable Long correctedWon, @Nullable RefundCorrectionBasis correctedBasis, @Nullable String correctedReason,
        @Nullable Long correctedSuccessorId, boolean moduleAmount, @Nullable Instant restoreMatchedAt,
        @Nullable ProviderMatch providerMatch, @Nullable Long providerConfirmedFor,
        long remainingWon, long owedWon, long unmatchedWon) {

    /** 복원 전에 처리해 구매자가 이미 이메일을 받은 환급인지. 다시 적용한 직접 환급과, 업체에서 확인한 환급이다. */
    boolean notifiedBeforeRestore() {
        return restoreMatchedAt != null || RefundOperations.REPLAY.equals(actor);
    }

    /** 업체에 요청하는 중인지. */
    boolean open() {
        return status == RefundStatus.REQUESTED || status == RefundStatus.UNKNOWN;
    }

    /** 같은 요청 키로 다시 요청할 수 있는지: 업체가 처리하지 않은 것이 확실한 실패만 된다. */
    boolean retryable() {
        return status == RefundStatus.FAILED && failure != null && failure.retryable();
    }

    /** 직접 환급한 기록으로 대신할 수 있는지: 실패가 확정되었고 아직 대신한 기록이 없다. 결과를 알 수 없는 환급을 대신하면 두 번 환급될 수 있다. */
    boolean replaceable() {
        return status == RefundStatus.FAILED && owedWon > 0;
    }

    /** 결제의 취소인지. 남은 금액을 모두 돌려주므로 업체의 관리 화면에서 환급한 것과 겹쳐도 두 번 환급하지 않는다. */
    boolean cancelsPayment() {
        return reason == RefundReason.AUTO_CANCEL || reason == RefundReason.PAYMENT_CANCEL;
    }

    /** 업체의 관리 화면에서 한 환급과 같은 것으로 확인할 수 있는 금액. 없으면 0이다. */
    long confirmableWon() {
        return replaceable() && !cancelsPayment() ? Math.min(unmatchedWon, owedWon) : 0;
    }

    /** 이 실패한 환급에서 제외한 업체의 환급에 기록하는 이유. 기한이 없고 돌려주어야 하는 이유가 달라 서로 대신하지 않는 환급은 이유로 구분한다. */
    RefundReason providerReason() {
        boolean byReason = withdrawalId == null && due.dueOn() == null && separate(reason);
        return byReason ? reason : RefundReason.OTHER;
    }

    /** 서로 대신하는 환급인지. {@link FailedRefunds#OWED}가 남은 금액을 구할 때와 같은 기준이다. */
    boolean sameDuty(RefundRow other) {
        if (withdrawalId != null || other.withdrawalId != null) {
            return Objects.equals(withdrawalId, other.withdrawalId);
        }
        return Objects.equals(due.dueOn(), other.due.dueOn()) && (due.dueOn() != null || reason == other.reason);
    }

    /** 돌려주어야 하는 이유가 서로 달라 대신하지 않는 이유인지. */
    static boolean separate(RefundReason reason) {
        return reason == RefundReason.MISMATCH || reason == RefundReason.MINOR_CANCEL;
    }

    /** 법정 기한이 걸린 실패한 환급이 남아 있는지. 이 환급을 대신하는 환급은 청약철회와 기한을 이어받아야 한다. */
    boolean dueRemains() {
        return replaceable() && (withdrawalId != null || due.dueOn() != null);
    }

    /** 환급하지 않기로 하고 끝낼 수 있는지: 실패가 확정되어 남은 금액이 있고, 법에 따라 돌려주어야 하는 환급이 아니다. */
    boolean dismissible() {
        return replaceable() && !mandatory();
    }

    /** 법에 따라 돌려주어야 하는 환급인지. 이유가 합의여도 청약철회나 법정 기한이 있는 환급을 이어받았으면 돌려주어야 한다. */
    boolean mandatory() {
        return withdrawalId != null || due.dueOn() != null || mandatory(reason);
    }

    /** 금액을 정정할 수 있는지: 실패가 확정되어 남은 금액이 있는 법정 환급이고, 관리자가 금액을 입력했거나 복원 전에 이미 환급했을 수 있다. */
    boolean correctable() {
        return replaceable() && mandatory() && (!fixedAmount() || refundedBeforeRestore());
    }

    /** 복원 전에 이미 환급했을 수 있어 요청하지 않은 환급인지. 결제의 취소는 남은 금액을 모두 돌려주어야 하므로 제외한다. */
    boolean refundedBeforeRestore() {
        return status == RefundStatus.FAILED && failure == RefundFailure.FOUND_AFTER_RESTORE
                && !cancelsPayment();
    }

    /** 모듈이 금액을 정해 관리자가 잘못 입력할 수 없는 환급인지. */
    boolean fixedAmount() {
        return moduleAmount || reason == RefundReason.AUTO_CANCEL || reason == RefundReason.PAYMENT_CANCEL
                || reason == RefundReason.SUBSCRIPTION_CANCEL;
    }

    /** 이유만으로 법에 따라 돌려주어야 하는 환급인지. 이유를 추가하면 여기에서 정한다. */
    static boolean mandatory(RefundReason reason) {
        return switch (reason) {
            // 청약철회(전자상거래법 제18조), 공급 불가(제15조), 미성년자의 계약 취소(민법 제5조, 제741조)
            case WITHDRAWAL, MISMATCH, SUPPLY_IMPOSSIBLE, MINOR_CANCEL -> true;
            // 주문으로 인정하지 않는 결제와 이용하지 않을 기간의 대금
            case AUTO_CANCEL, PAYMENT_CANCEL, SUBSCRIPTION_CANCEL -> true;
            case AGREEMENT, OTHER -> false;
        };
    }

    /** 관리자가 다시 요청할 수 있는지. 자동 취소는 남은 금액이 달라졌어도 남은 금액으로 다시 취소할 수 있다. */
    private boolean canRequestAgain() {
        return status == RefundStatus.FAILED && remainingWon > 0 && (reason == RefundReason.AUTO_CANCEL
                || (retryable() && amountWon <= owedWon));
    }

    static RefundRow of(ResultSet result, int rowNumber) throws SQLException {
        return new RefundRow(result.getLong("id"), result.getLong("payment_id"), result.getLong("order_id"), result
                .getString("order_number"), Rows.optionalLong(result, "withdrawal_id"),
                RefundReason.valueOf(result
                        .getString("reason_kind")),
                result.getString("reason_text"), result.getLong("amount"),
                RefundStatus.valueOf(result.getString("status")), result.getString("request_key"), RefundOrigin.of(
                        result.getString("origin")),
                result.getString("manual_method"), result.getString("actor"), new RefundDue(Rows
                        .optionalDate(result, "due_on"), result.getLong("goods_amount"),
                        Rows.optionalDate(result, "goods_due_on")),
                Rows.optionalLong(result, "delay_interest"), Rows.optionalDate(result, "delay_interest_paid_on"),
                result.getString("delay_interest_method"), Rows
                        .instant(result, "requested_at"),
                Rows.optionalInstant(result, "completed_at"),
                Rows.optionalInstant(result, "applied_at"), Rows.optionalEnum(result, "failure_category",
                        RefundFailure.class),
                result.getString("failure_text"), result.getString("followup_error"),
                Rows.optionalInstant(result, "dismissed_at"), result.getString("dismissed_by"), result.getString(
                        "dismissed_reason"),
                Rows.optionalInstant(result, "corrected_at"), result.getString("corrected_by"),
                Rows.optionalLong(result, "corrected_amount"), Rows.optionalEnum(result, "corrected_basis",
                        RefundCorrectionBasis.class),
                result.getString("corrected_reason"), Rows.optionalLong(result, "corrected_successor_id"),
                result.getBoolean("module_amount"), Rows.optionalInstant(result, "restore_matched_at"),
                Rows.optionalEnum(result, "provider_match", ProviderMatch.class), Rows.optionalLong(result,
                        "provider_confirmed_for"),
                result.getLong("remaining"), result.getLong("owed"), result.getLong("unmatched"));
    }

    /** 끝난 환급은 확정한 지연배상금, 끝나지 않은 환급은 남은 금액을 오늘 환급한다고 가정한 지연배상금. */
    private @Nullable Long delayInterest(LocalDate today) {
        if (status == RefundStatus.SUCCEEDED) {
            return delayInterestWon;
        }
        long left = open() ? amountWon : owedWon;
        return due.remaining(left)
                .interest(left, today);
    }

    RefundDtos.AdminRefund toAdmin(LocalDate today) {
        return new RefundDtos.AdminRefund(id, orderId, orderNumber, withdrawalId, amountWon, status, reason, reasonText,
                origin.code(), manualMethod, actor, due.dueOn(), due.goodsOrNull(), due.goodsDueOn(),
                delayInterest(today), delayInterestPaidOn, delayInterestMethod,
                requestedAt, completedAt,
                failure == null || status != RefundStatus.FAILED ? null : failure.name(),
                status == RefundStatus.FAILED ? failureText : null, canRequestAgain(),
                replaceable(), replaceable() ? owedWon : null, dismissible(), dismissedAt, dismissedBy, dismissedReason,
                correctable(), correctedAt, correctedBy, correctedWon, correctedBasis, correctedReason,
                correctedSuccessorId, followupError, restoreMatchedAt, providerMatch == null
                        ? null
                        : providerMatch.name(),
                confirmableWon() > 0 ? confirmableWon() : null);
    }

    RefundView toView(StoredOrder order) {
        return new View(id, order, amountWon, status, reason, Optional.ofNullable(reasonText), origin, Optional
                .ofNullable(withdrawalId), Optional.ofNullable(due.dueOn()), requestedAt,
                Optional.ofNullable(completedAt));
    }

    private record View(long id, OrderView order, long amountWon, RefundStatus status, RefundReason reason,
            Optional<String> reasonText, RefundOrigin origin, Optional<Long> withdrawalId, Optional<LocalDate> dueOn,
            Instant requestedAt, Optional<Instant> completedAt) implements RefundView {
    }
}
