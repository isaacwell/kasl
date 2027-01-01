package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalChannel;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalItemView;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalStatus;
import dev.isaacwell.kasl.commerce.WithdrawalView;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.RefundDueRule;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 저장된 청약철회. 열의 뜻은 {@code kasl.commerce_withdrawal}의 설명과 같다.
 *
 * @param decision
 *            처리한 결과
 * @param contact
 *            거래 기록을 분리 보관한 뒤의 신청에서 결과를 알릴 연락처
 * @param delivery
 *            사이트의 처리에 전달한 결과
 */
public record StoredWithdrawal(long id, StoredOrder order, WithdrawalGround ground, @Nullable String detail,
        WithdrawalChannel channel, String registeredBy, LocalDate declaredOn, @Nullable LocalDate knownOn,
        Instant receivedAt, WithdrawalStatus status, List<Item> items, @Nullable LocalDate returnedOnOrNull,
        @Nullable LocalDate refundDueOnOrNull, Decision decision, @Nullable Instant closedAtOrNull, Contact contact,
        Delivery delivery) implements WithdrawalView {

    /** 수락이나 거절의 내용. */
    public record Decision(@Nullable Long acceptedWon, @Nullable WithdrawalGround acceptedGround,
            @Nullable String acceptedGroundReason, @Nullable RefundShortfallBasis shortfallBasis,
            @Nullable String shortfallReason, @Nullable String decidedBy, @Nullable Instant decidedAt) {
    }

    /**
     * 철회한 상품.
     *
     * @param acceptedOrNull
     *            수락한 수량. 처리하기 전이거나 신청을 취소했으면 {@code null}
     */
    public record Item(StoredOrder.Line line, int quantity, @Nullable Integer acceptedOrNull,
            @Nullable WithdrawalRejectionBasis rejectBasis, @Nullable String rejectReason,
            @Nullable WithdrawalRejectionBasis ordinaryBasis,
            @Nullable String ordinaryReason) implements WithdrawalItemView {

        @Override
        public int acceptedQuantity() {
            return acceptedOrNull == null ? 0 : acceptedOrNull;
        }

        @Override
        public int rejectedQuantity() {
            return acceptedOrNull == null ? 0 : quantity - acceptedOrNull;
        }

        @Override
        public Optional<WithdrawalRejectionBasis> rejectionBasis() {
            return Optional.ofNullable(rejectBasis);
        }

        @Override
        public Optional<String> rejectionReason() {
            return Optional.ofNullable(rejectReason);
        }

        @Override
        public Optional<WithdrawalRejectionBasis> ordinaryRejectionBasis() {
            return Optional.ofNullable(ordinaryBasis);
        }

        @Override
        public Optional<String> ordinaryRejectionReason() {
            return Optional.ofNullable(ordinaryReason);
        }

        /** 거절한 이유가 로그에 출력되지 않게 한다. */
        @Override
        public String toString() {
            return "Item[" + line.seq() + ", " + quantity + ", " + acceptedOrNull + "]";
        }
    }

    /** 신청하면서 새로 알린 연락처. */
    public record Contact(@Nullable String name, @Nullable String email) {

        /** 연락처가 로그에 출력되지 않게 한다. */
        @Override
        public String toString() {
            return "Contact[]";
        }
    }

    /** 접수와 신청 취소를 사이트의 처리에 전달한 결과. */
    public record Delivery(@Nullable Instant requestNotifiedAt, @Nullable Instant cancelNotifiedAt, int failures,
            @Nullable Instant failedAt, @Nullable String error) {
    }

    /** 아직 전달하지 못한 것이 있는지. */
    public boolean undelivered() {
        return delivery.requestNotifiedAt() == null || (status == WithdrawalStatus.CANCELLED_BY_BUYER && delivery
                .cancelNotifiedAt() == null);
    }

    /** 처리 결과를 알릴 전자우편주소. 신청하면서 새로 알린 주소가 먼저다. 분리 보관한 주소로는 알리지 않으므로 없을 수 있다. */
    public @Nullable String notifyTo() {
        return contact.email() == null
                ? order.person()
                        .buyerEmail()
                : contact.email();
    }

    @Override
    public boolean partlyRejected() {
        return status == WithdrawalStatus.ACCEPTED && items.stream()
                .anyMatch(item -> item.rejectedQuantity() > 0);
    }

    /** 대금을 환급할 상품: 처리하기 전에는 신청한 상품이고, 수락한 뒤에는 수락한 상품이다. */
    public List<StoredOrder.Line> refundLines() {
        return items.stream()
                .filter(item -> status != WithdrawalStatus.ACCEPTED || item.acceptedQuantity() > 0)
                .map(Item::line)
                .toList();
    }

    /** 수락했고 환급이 끝나지 않았는지. */
    public boolean refunding() {
        return status == WithdrawalStatus.ACCEPTED && closedAtOrNull == null;
    }

    /** 돌려받을 물건이 있는지. */
    public boolean shippedGoods() {
        return refundLines().stream()
                .anyMatch(RefundDeadlines::shipped);
    }

    /** 기한이 진행되지만 공휴일을 알 수 없는 해라서 날짜를 계산할 수 없는지. */
    public boolean refundDueUnknown() {
        return refundDueOnOrNull == null && (returnedOnOrNull != null || RefundDeadlines.rule(
                refundLines()) != RefundDueRule.FROM_RETURN);
    }

    @Override
    public Optional<LocalDate> returnedOn() {
        return Optional.ofNullable(returnedOnOrNull);
    }

    @Override
    public Optional<LocalDate> refundDueOn() {
        return Optional.ofNullable(refundDueOnOrNull);
    }

    @Override
    public Optional<Long> acceptedRefundWon() {
        return Optional.ofNullable(decision.acceptedWon());
    }

    @Override
    public Optional<Instant> decidedAt() {
        return Optional.ofNullable(decision.decidedAt());
    }

    @Override
    public Optional<Instant> closedAt() {
        return Optional.ofNullable(closedAtOrNull);
    }

    @Override
    public Optional<WithdrawalGround> acceptedGround() {
        return Optional.ofNullable(decision.acceptedGround());
    }

    /** 신청한 이유와 연락처가 로그에 출력되지 않게 한다. */
    @Override
    public String toString() {
        return "Withdrawal[" + id + ", " + order + ", " + status + "]";
    }
}
