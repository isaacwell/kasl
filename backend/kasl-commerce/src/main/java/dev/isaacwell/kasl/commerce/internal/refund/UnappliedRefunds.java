package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.UnappliedReason;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.UnappliedRefund;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.payment.internal.Attempt;
import dev.isaacwell.kasl.commerce.payment.internal.AttemptStore;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentAuditAction;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 백업 뒤에 기록한 직접 환급을 복원한 DB에 다시 추가한다. 백업 뒤에 결제한 것은 다시 적용할 때 결제가 아직 확인되지 않았으므로 저장해 두고, 결제를 확인하는 트랜잭션에서 추가한다. 기록이 사라지면 관리자가
 * 같은 금액을 다시 환급할 수 있으므로, 대응하는 결제를 찾지 못한 것도 관리자가 확인할 때까지 남긴다.
 */
public class UnappliedRefunds {

    private final JdbcClient jdbcClient;

    private final RefundStore store;

    private final AttemptStore attempts;

    private final OrderStore orders;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB
     * @param store
     *            환급
     * @param attempts
     *            결제 시도
     * @param orders
     *            주문
     * @param auditLog
     *            감사 로그
     * @param clock
     *            시계
     */
    public UnappliedRefunds(JdbcClient jdbcClient, RefundStore store, AttemptStore attempts, OrderStore orders,
            AuditLog auditLog, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.store = store;
        this.attempts = attempts;
        this.orders = orders;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /** 다시 적용의 결과. */
    enum Replayed {

        /** 환급으로 추가했다. */
        APPLIED,

        /** 결제가 확인되면 추가하도록 저장했다. */
        SAVED,

        /** 이미 추가했거나 저장했다. */
        KNOWN
    }

    /**
     * 기록한 직접 환급.
     *
     * @param requestKey
     *            환급의 요청 키. 같은 환급을 두 번 추가하지 않게 한다
     * @param attemptRef
     *            업체에 보낸 결제의 참조 번호
     */
    record Manual(String requestKey, String attemptRef, String orderNumber, long amountWon, RefundReason reason,
            Instant completedAt) {

        private static Manual of(ResultSet result, int rowNumber) throws SQLException {
            return new Manual(result.getString("request_key"), result.getString("attempt_ref"), result.getString(
                    "order_number"), result.getLong("amount"), RefundReason.valueOf(result.getString("reason_kind")),
                    Rows.instant(result, "completed_at"));
        }
    }

    /** 기록 하나를 다시 적용한다. 호출한 쪽의 트랜잭션에 참여한다. */
    Replayed replay(Manual refund) {
        if (store.exists(refund.requestKey()) || saved(refund.requestKey())) {
            return Replayed.KNOWN;
        }
        Attempt found = attempts.findByReference(refund.attemptRef())
                .orElse(null);
        if (found != null) {
            StoredOrder order = orders.lock(found.orderId());
            Attempt attempt = attempts.lock(found.orderId(), found.id());
            if (applicable(order, attempt, refund.amountWon())) {
                insert(attempt, refund);
                return Replayed.APPLIED;
            }
        }
        save(refund);
        return Replayed.SAVED;
    }

    /**
     * 확인한 결제에 저장해 둔 직접 환급을 추가한다. 주문과 결제를 잠근 트랜잭션에서 호출한다.
     *
     * @return 추가한 환급. 커밋한 뒤 주문에 반영한다
     */
    List<Long> apply(Attempt found) {
        List<Manual> waiting = jdbcClient.sql(
                "SELECT * FROM kasl.commerce_unapplied_refund WHERE attempt_ref = :reference ORDER BY id")
                .param("reference", found.reference())
                .query(Manual::of)
                .list();
        List<Long> applied = new ArrayList<>();
        for (Manual refund : waiting) {
            Attempt attempt = attempts.lock(found.orderId(), found.id());
            if (applicable(orders.require(found.orderId()), attempt, refund.amountWon())) {
                applied.add(insert(attempt, refund));
                delete(refund.requestKey());
            }
        }
        return applied;
    }

    /** 결제가 확인된 뒤에도 남아 있는 것이 있는 결제. */
    List<Long> due(int limit) {
        return jdbcClient.sql("""
                SELECT p.id FROM kasl.commerce_payment p JOIN kasl.commerce_order o ON o.id = p.order_id
                 WHERE p.attempt_ref IN (SELECT attempt_ref FROM kasl.commerce_unapplied_refund)
                   AND p.refund_pending_amount = 0 AND (p.status = 'PAID' OR p.captured_amount IS NOT NULL)
                 ORDER BY p.id LIMIT :limit
                """)
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /**
     * 지금 추가할 수 있는지. 확인하지 않은 회차의 전액은 주문을 확인한 뒤에 추가한다: 먼저 추가하면 회차의 주문이 무효가 되어 이용 중인 정기 결제가 종료된다. 이미 종료한 정기 결제의 회차는 주문을
     * 확인하지 않으므로 바로 추가한다.
     */
    private boolean applicable(StoredOrder order, Attempt attempt, long amountWon) {
        boolean unconfirmedCycle = attempt.status() == AttemptStatus.PAID && order.status() == OrderStatus.PENDING
                && order.subscriptionIdOrNull() != null && amountWon == attempt.refundableWon() && !ended(order.id());
        return attempt.refundPendingWon() == 0 && amountWon <= attempt.refundableWon() && !unconfirmedCycle;
    }

    private boolean ended(long orderId) {
        return jdbcClient.sql("""
                SELECT s.status = 'ENDED' FROM kasl.commerce_order o JOIN kasl.commerce_subscription s
                    ON s.id = o.subscription_id WHERE o.id = :order
                """)
                .param("order", orderId)
                .query(Boolean.class)
                .single();
    }

    /** 같은 금액이 남은 실패한 환급이 있으면 그 환급을 대신한 것으로 기록해 청약철회와 환급 기한을 이어받는다. 구매자는 이미 환급 완료 이메일을 받았다. */
    private long insert(Attempt attempt, Manual refund) {
        long amountWon = refund.amountWon();
        RefundRow replaced = store.ofPayment(attempt.id())
                .reversed()
                .stream()
                .filter(row -> row.replaceable() && row.owedWon() == amountWon && (row.reason() == refund
                        .reason() || row.dueRemains()))
                .findFirst()
                .orElse(null);
        RefundDue due = replaced == null
                ? RefundDue.NONE
                : replaced.due()
                        .part(amountWon, replaced.owedWon());
        long id = store.insertCompleted(refund.requestKey(), attempt.id(), new RefundOperations.Command(attempt
                .orderId(), amountWon, refund.reason(), null, replaced == null ? null : replaced.withdrawalId(), due,
                due.interest(amountWon, KstTime.toDate(refund.completedAt())), null, RefundOperations.REPLAY),
                "복원 전에 기록한 환급입니다. 방법은 기록에 남지 않았습니다", refund.completedAt(), null, clock
                        .instant());
        if (replaced != null) {
            store.replaceByManual(replaced.id());
        }
        auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_MANUAL)
                .actor(AuditActor.system())
                .target(CommerceAuditAction.ORDER, attempt.orderId())
                .detail("refund", id)
                .detail("amount", amountWon)
                .detail("replayed", true)
                .build());
        return id;
    }

    private boolean saved(String requestKey) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_unapplied_refund WHERE request_key = :key)
                """)
                .param("key", requestKey)
                .query(Boolean.class)
                .single();
    }

    private void save(Manual refund) {
        jdbcClient.sql("""
                INSERT INTO kasl.commerce_unapplied_refund (request_key, attempt_ref, order_number, amount, reason_kind,
                    completed_at, created_at)
                VALUES (:key, :reference, :number, :amount, :reason, :completed, :now)
                """)
                .param("key", refund.requestKey())
                .param("reference", refund.attemptRef())
                .param("number", refund.orderNumber())
                .param("amount", refund.amountWon())
                .param("reason", refund.reason()
                        .name())
                .param("completed", Rows.timestamp(refund.completedAt()))
                .param("now", Rows.timestamp(clock.instant()))
                .update();
    }

    private void delete(String requestKey) {
        jdbcClient.sql("DELETE FROM kasl.commerce_unapplied_refund WHERE request_key = :key")
                .param("key", requestKey)
                .update();
    }

    /** 남아 있는 것. */
    List<UnappliedRefund> list() {
        return jdbcClient
                .sql("""
                        SELECT u.*, CASE WHEN p.id IS NULL OR p.status IN ('FAILED', 'EXPIRED') AND p.captured_amount IS NULL THEN 'NOT_FOUND'
                                         WHEN p.status <> 'PAID' AND p.captured_amount IS NULL THEN 'WAITING'
                                         WHEN u.amount > coalesce(p.captured_amount, p.amount) - p.refunded_amount - p.refund_pending_amount
                                             THEN 'EXCEEDS'
                                         ELSE 'WAITING' END AS unapplied
                          FROM kasl.commerce_unapplied_refund u
                          LEFT JOIN kasl.commerce_payment p ON p.attempt_ref = u.attempt_ref
                         ORDER BY u.id
                        """)
                .query((result, rowNumber) -> new UnappliedRefund(result.getLong("id"), result.getString(
                        "order_number"), result.getString("attempt_ref"), result.getLong("amount"),
                        KstTime.toDate(Rows
                                .instant(result, "completed_at")),
                        RefundReason.valueOf(result.getString(
                                "reason_kind")),
                        UnappliedReason.valueOf(result.getString("unapplied"))))
                .list();
    }

    /** 관리자가 확인한 것을 삭제한다. 호출한 쪽의 트랜잭션에 참여한다. */
    void confirm(long id) {
        UnappliedRefund refund = list().stream()
                .filter(found -> found.id() == id)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        jdbcClient.sql("DELETE FROM kasl.commerce_unapplied_refund WHERE id = :id")
                .param("id", id)
                .update();
        auditLog.record(AuditEntry.builder(PaymentAuditAction.UNAPPLIED_CONFIRM)
                .target(CommerceAuditAction.ORDER, refund.orderNumber())
                .detail("amount", refund.amountWon())
                .detail("refundedOn", refund.refundedOn()
                        .toString())
                .detail("attemptRef", refund.attemptRef())
                .build());
    }
}
