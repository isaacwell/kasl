package dev.isaacwell.kasl.commerce.internal.record;

import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.refund.FailedRefunds;
import dev.isaacwell.kasl.commerce.internal.withdrawal.StoredWithdrawal;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalStore;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.sales.SeparatedTradeRecord;
import dev.isaacwell.kasl.sales.TradeRecordItem;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 주문의 거래 기록(계약과 청약철회, 대금 결제와 공급). 회원이 탈퇴하면 끝난 주문의 내용을 분리해 넘기고 원래 테이블에서는 구매자의 정보를 비운다. 보존 기간이 지난 주문은 삭제한다(전자상거래법 제6조,
 * 시행령 제6조).
 *
 * <p>
 * 끝난 주문은 공급이 끝났거나 계약이 해소되었고, 처리하는 중인 청약철회·환급, 실패해서 아직 환급하지 못한 금액, 지급하지 않은 지연배상금, 이어지는 정기 결제가 없는 주문이다. 끝나지 않은 주문이 있어도
 * 회원은 바로 탈퇴하고, 주문은 끝난 뒤에 매일 하는 작업이 분리한다: 판매자가 구매자에게 돌려줄 돈이 있으면 연락처와 거래 내용이 계약의 이행에 필요하다(개인정보 보호법 제15조 제1항 제4호). 보존 기간은
 * 공급, 마지막 환급과 지연배상금의 지급, 청약철회가 끝난 때 가운데 가장 늦은 때부터 센다.
 */
public class OrderTradeRecords implements TradeRecordSource {

    private static final Logger log = LoggerFactory.getLogger(OrderTradeRecords.class);

    /**
     * 끝난 주문 o의 조건. 주문에 반영하지 않은 환급은 끝나지 않은 것이다.
     *
     * <p>
     * 실패한 환급은 돌려줄 돈이 남은 것이다. 남은 금액은 점검 알림과 같은 식으로 구한다: 다른 방법으로 환급했거나 환급하지 않기로 했거나 금액을 정정했으면 남지 않는다.
     */
    private static final String SETTLED = """
            NOT EXISTS (SELECT 1 FROM kasl.commerce_withdrawal w WHERE w.order_id = o.id
                           AND (w.status = 'REQUESTED' OR (w.status = 'ACCEPTED' AND w.closed_at IS NULL)))
            AND NOT EXISTS (SELECT 1 FROM kasl.commerce_refund r WHERE r.order_id = o.id
                               AND (r.status IN ('REQUESTED', 'UNKNOWN')
                                    OR (r.status = 'SUCCEEDED' AND (r.applied_at IS NULL
                                        OR (r.delay_interest > 0 AND r.delay_interest_paid_on IS NULL)))))
            AND NOT EXISTS (SELECT 1 FROM kasl.commerce_refund r JOIN kasl.commerce_payment p ON p.id = r.payment_id
                             WHERE r.order_id = o.id AND r.status = 'FAILED' AND\s""" + FailedRefunds.OWED + """
             > 0)
            AND NOT EXISTS (SELECT 1 FROM kasl.commerce_subscription s
                             WHERE (s.id = o.subscription_id OR s.first_order_id = o.id) AND s.status <> 'ENDED')
            """;

    /** 주문 o가 끝난 때. */
    private static final String SETTLED_AT = """
            greatest(o.completed_at, o.voided_at,
                     (SELECT max(l.supplied_at) FROM kasl.commerce_order_line l WHERE l.order_id = o.id),
                     (SELECT max(greatest(r.completed_at, r.dismissed_at, r.corrected_at, r.delay_interest_paid_on::timestamp AT TIME ZONE 'Asia/Seoul'))
                        FROM kasl.commerce_refund r WHERE r.order_id = o.id),
                     (SELECT max(coalesce(w.closed_at, w.decided_at)) FROM kasl.commerce_withdrawal w
                       WHERE w.order_id = o.id))
            """;

    /** 분리한 기록에만 남긴 글을 대신하는 값. 비울 수 없는 열에 사용한다. */
    private static final String MOVED = "분리 보관한 거래 기록에 있습니다";

    private final JdbcClient jdbcClient;

    private final OrderStore orders;

    private final WithdrawalStore withdrawals;

    private final OrderVoids voids;

    private final OrderRecordFields fields;

    private final RetentionHoldType holdType;

    private final TransactionTemplate separately;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB
     * @param orders
     *            주문
     * @param withdrawals
     *            청약철회
     * @param voids
     *            확인되지 않은 주문의 무효
     * @param messages
     *            문구
     * @param holdType
     *            주문의 법적 보류
     * @param transactionManager
     *            확인되지 않은 주문을 하나씩 무효로 하는 트랜잭션
     * @param clock
     *            시각
     */
    public OrderTradeRecords(JdbcClient jdbcClient, OrderStore orders, WithdrawalStore withdrawals, OrderVoids voids,
            MessageSource messages, RetentionHoldType holdType, PlatformTransactionManager transactionManager,
            Clock clock) {
        this.jdbcClient = jdbcClient;
        this.orders = orders;
        this.withdrawals = withdrawals;
        this.voids = voids;
        this.fields = new OrderRecordFields(jdbcClient, messages);
        this.holdType = holdType;
        this.separately = new TransactionTemplate(transactionManager);
        this.separately.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    @Override
    public String key() {
        return CommerceAuditAction.ORDER;
    }

    @Override
    public Set<TradeRecordKind> kinds() {
        return Set.of(TradeRecordKind.CONTRACT, TradeRecordKind.PAYMENT_AND_SUPPLY);
    }

    @Override
    public List<String> tables() {
        return List.of("kasl.commerce_order", "kasl.commerce_order_recurring", "kasl.commerce_order_line",
                "kasl.commerce_order_charge", "kasl.commerce_order_confirmation", "kasl.commerce_order_member",
                "kasl.commerce_contract_document", "kasl.commerce_subscription", "kasl.commerce_payment_credential",
                "kasl.commerce_payment", "kasl.commerce_withdrawal", "kasl.commerce_withdrawal_item",
                "kasl.commerce_refund",
                "kasl.commerce_price_change", "kasl.commerce_price_change_consent",
                "kasl.commerce_subscription_notice");
    }

    /** 이름과 전화번호는 법령이 요구하지 않아 주문에 없을 수 있다. */
    @Override
    public List<TradeRecordItem> items() {
        return List.of(TradeRecordItem.required("kasl.sales.record.field.email"), TradeRecordItem.optional(
                "kasl.sales.record.field.name"), TradeRecordItem.optional("kasl.sales.record.field.phone"),
                TradeRecordItem.optional("kasl.commerce.record.item.recipient"), TradeRecordItem.optional(
                        "kasl.sales.record.field.address"));
    }

    @Override
    public RetentionHoldType holdType() {
        return holdType;
    }

    @Override
    public List<SeparatedTradeRecord> separate(long memberId) {
        List<Long> ids = jdbcClient.sql("""
                SELECT o.id FROM kasl.commerce_order o JOIN kasl.commerce_order_member m ON m.order_id = o.id
                 WHERE m.member_id = :member ORDER BY o.id FOR UPDATE OF o
                """)
                .param("member", memberId)
                .query(Rows::id)
                .list();
        if (ids.isEmpty()) {
            return List.of();
        }
        jdbcClient.sql("UPDATE kasl.commerce_order SET withdrawn = true WHERE id IN (:ids)")
                .param("ids", ids)
                .update();
        voidPending(ids);
        shortenVoidActors();
        return separateFinished(ids);
    }

    @Override
    public List<SeparatedTradeRecord> separateCompleted() {
        List<Long> open = jdbcClient.sql("""
                SELECT id FROM kasl.commerce_order WHERE withdrawn AND separated_at IS NULL AND status <> 'VOID'
                 ORDER BY id FOR UPDATE
                """)
                .query(Rows::id)
                .list();
        List<SeparatedTradeRecord> records = new ArrayList<>();
        shortenVoidActors();
        if (!open.isEmpty()) {
            voidPending(open);
            records.addAll(separateFinished(open));
        }
        records.addAll(separateLater());
        return records;
    }

    /**
     * 탈퇴한 회원의 확인되지 않은 주문을 무효로 한다. 계약이 성립하지 않아 구매자의 정보를 보관할 이유가 없다. 결제의 결과를 확인하는 중이거나 결제된 주문은 끝난 뒤에 처리한다. 사이트의 처리가 실패해도
     * 회원의 탈퇴는 진행해야 하므로 이 트랜잭션이 커밋된 뒤에 주문마다 따로 처리하고, 실패한 주문은 매일 다시 시도한다.
     */
    private void voidPending(Collection<Long> ids) {
        List<Long> pending = jdbcClient.sql("""
                SELECT o.id FROM kasl.commerce_order o
                 WHERE o.id IN (:ids) AND o.status = 'PENDING'
                   AND NOT EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                    WHERE p.order_id = o.id AND p.status IN ('CONFIRMING', 'UNKNOWN', 'PAID'))
                 ORDER BY o.id
                """)
                .param("ids", ids)
                .query(Rows::id)
                .list();
        if (pending.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            public void afterCommit() {
                pending.forEach(OrderTradeRecords.this::voidLeft);
            }
        });
    }

    private void voidLeft(long id) {
        try {
            separately.executeWithoutResult(status -> {
                voids.voidUnpaid(id, VoidCause.BUYER_LEFT, "구매자가 탈퇴함", "system");
                shortenVoidActors();
            });
        } catch (RuntimeException e) {
            log.error("탈퇴한 회원의 주문을 무효로 하지 못했습니다. 다음 날 다시 시도합니다: 주문 {}", id, FailureTexts.loggable(e));
            separately.executeWithoutResult(status -> orders.recordFollowupFailure(id, FailureTexts.of(e), clock
                    .instant()));
        }
    }

    /** 탈퇴한 회원의 무효인 주문에서 회원 번호를 삭제한다. 탈퇴한 뒤에 결제를 취소해 무효가 된 주문도 처리하도록 탈퇴한 회원의 주문을 모두 확인한다. */
    private void shortenVoidActors() {
        jdbcClient.sql("""
                UPDATE kasl.commerce_order
                   SET placed_by = split_part(placed_by, ':', 1), voided_by = split_part(voided_by, ':', 1)
                 WHERE withdrawn AND status = 'VOID' AND (placed_by LIKE 'member:%' OR voided_by LIKE 'member:%')
                """)
                .update();
    }

    private List<SeparatedTradeRecord> separateFinished(Collection<Long> ids) {
        List<Long> finished = jdbcClient.sql("""
                SELECT o.id FROM kasl.commerce_order o
                 WHERE o.id IN (:ids) AND o.separated_at IS NULL AND o.status IN ('COMPLETED', 'CANCELLED') AND\s"""
                + SETTLED + " ORDER BY o.id")
                .param("ids", ids)
                .query(Rows::id)
                .list();
        List<SeparatedTradeRecord> records = new ArrayList<>();
        for (long id : finished) {
            StoredOrder order = orders.require(id);
            StoredOrder.Person person = order.person();
            records.add(SeparatedTradeRecord.builder(id, kinds(), order.orderNumber(), settledAt(id))
                    .name(person.buyerName())
                    .email(person.buyerEmail())
                    .phone(person.buyerPhone())
                    .address(person.recipientAddress())
                    .fields(fields.of(order, withdrawals.load(order)))
                    .build());
            clear(id);
        }
        return records;
    }

    /**
     * 분리한 뒤에 받은 청약철회와 분리한 뒤에 추가한 환급이 끝나면 그 기록을 따로 넘긴다. 이미 분리한 기록은 수정하지 않는다. 처음 넘기는 기록은 주문의 번호를 사용하고 종류로 앞 기록과 구분한다. 그
     * 뒤의 기록은 번호와 종류가 겹치지 않게 청약철회나 환급의 번호를 음수로 사용한다. 주문의 법적 보류는 거래 번호로 모든 기록에 적용된다.
     */
    private List<SeparatedTradeRecord> separateLater() {
        List<Long> ids = jdbcClient.sql("""
                SELECT o.id FROM kasl.commerce_order o
                 WHERE o.separated_at IS NOT NULL
                   AND (EXISTS (SELECT 1 FROM kasl.commerce_withdrawal w
                                 WHERE w.order_id = o.id AND w.received_at > o.separated_at)
                        OR EXISTS (SELECT 1 FROM kasl.commerce_refund r
                                    WHERE r.order_id = o.id AND r.requested_at > o.separated_at))
                   AND\s""" + SETTLED + " ORDER BY o.id FOR UPDATE")
                .query(Rows::id)
                .list();
        List<SeparatedTradeRecord> records = new ArrayList<>();
        for (long id : ids) {
            StoredOrder order = orders.require(id);
            Instant separatedAt = separatedAt(id);
            List<StoredWithdrawal> later = withdrawals.load(order)
                    .stream()
                    .filter(withdrawal -> withdrawal.receivedAt()
                            .isAfter(separatedAt))
                    .toList();
            TradeRecordKind kind = later.isEmpty() ? TradeRecordKind.PAYMENT_AND_SUPPLY : TradeRecordKind.CONTRACT;
            long eventId = later.isEmpty()
                    ? firstRefundAfter(id, separatedAt)
                    : later.getFirst()
                            .id();
            SeparatedTradeRecord.Builder record = SeparatedTradeRecord.builder(recorded(id, kind) ? -eventId : id, Set
                    .of(kind), order.orderNumber(), settledAt(id))
                    .fields(fields.after(order, later, separatedAt));
            if (!later.isEmpty()) {
                StoredWithdrawal.Contact contact = later.getFirst()
                        .contact();
                record.name(contact.name())
                        .email(contact.email());
            }
            records.add(record.build());
            clear(id);
        }
        return records;
    }

    private long firstRefundAfter(long orderId, Instant separatedAt) {
        return jdbcClient.sql("""
                SELECT min(id) FROM kasl.commerce_refund WHERE order_id = :order AND requested_at > :separated
                """)
                .param("order", orderId)
                .param("separated", Rows.timestamp(separatedAt))
                .query(Long.class)
                .single();
    }

    /** 분리한 뒤에 생긴 일의 기록을 이 주문의 번호와 종류로 이미 넘겼는지. */
    private boolean recorded(long orderId, TradeRecordKind kind) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl_retained.trade_record
                                WHERE source_key = :key AND source_id = :order AND kinds = :kind)
                """)
                .param("key", key())
                .param("order", orderId)
                .param("kind", kind.name())
                .query(Boolean.class)
                .single();
    }

    private Instant separatedAt(long orderId) {
        return jdbcClient.sql("SELECT separated_at FROM kasl.commerce_order WHERE id = :order")
                .param("order", orderId)
                .query((result, rowNumber) -> Rows.instant(result, "separated_at"))
                .single();
    }

    private Instant settledAt(long orderId) {
        return jdbcClient.sql("SELECT " + SETTLED_AT + " AS settled_at FROM kasl.commerce_order o WHERE o.id = :order")
                .param("order", orderId)
                .query((result, rowNumber) -> Rows.instant(result, "settled_at"))
                .single();
    }

    /**
     * 넘긴 주문의 구매자 정보를 비운다. 처리한 사람이 구매자이면 회원 번호를 삭제하고, 사람이 작성한 글은 구매자의 정보가 있을 수 있어 분리한 기록에만 남긴다. 계약 문서의 본문은 분리한 때를 기록한
     * 뒤에만 비울 수 있다.
     */
    private void clear(long orderId) {
        Instant now = clock.instant();
        jdbcClient.sql("""
                UPDATE kasl.commerce_order
                   SET separated_at = :now, buyer_name = NULL, buyer_email = NULL, buyer_phone = NULL,
                       recipient_name = NULL, recipient_phone = NULL, recipient_address = NULL,
                       placed_by = CASE WHEN placed_by LIKE 'member:%' THEN 'member' ELSE placed_by END
                 WHERE id = :order
                """)
                .param("order", orderId)
                .param("now", Rows.timestamp(now))
                .update();
        jdbcClient.sql("""
                UPDATE kasl.commerce_contract_document SET body_text = NULL, body_template = NULL
                 WHERE order_id = :order
                """)
                .param("order", orderId)
                .update();
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal
                   SET detail = NULL, contact_name = NULL, contact_email = NULL,
                       registered_by = CASE WHEN registered_by LIKE 'member:%' THEN 'member' ELSE registered_by END,
                       decided_by = CASE WHEN decided_by LIKE 'member:%' THEN 'member' ELSE decided_by END,
                       accepted_ground_reason = CASE WHEN accepted_ground_reason IS NOT NULL THEN :moved END,
                       shortfall_reason = CASE WHEN shortfall_reason IS NOT NULL THEN :moved END
                 WHERE order_id = :order
                """)
                .param("order", orderId)
                .param("moved", MOVED)
                .update();
        jdbcClient.sql("""
                UPDATE kasl.commerce_withdrawal_item
                   SET reject_reason = CASE WHEN reject_reason IS NOT NULL THEN :moved END,
                       reject_ordinary_reason = CASE WHEN reject_ordinary_reason IS NOT NULL THEN :moved END
                 WHERE withdrawal_id IN (SELECT id FROM kasl.commerce_withdrawal WHERE order_id = :order)
                """)
                .param("order", orderId)
                .param("moved", MOVED)
                .update();
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund
                   SET reason_text = CASE WHEN reason_text IS NOT NULL THEN :moved END,
                       dismissed_reason = CASE WHEN dismissed_reason IS NOT NULL THEN :moved END,
                       corrected_reason = CASE WHEN corrected_reason IS NOT NULL THEN :moved END,
                       manual_method = CASE WHEN manual_method IS NOT NULL THEN :moved END,
                       delay_interest_method = CASE WHEN delay_interest_method IS NOT NULL THEN :moved END,
                       actor = CASE WHEN actor LIKE 'member:%' THEN 'member' ELSE actor END
                 WHERE order_id = :order
                """)
                .param("order", orderId)
                .param("moved", MOVED)
                .update();
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET cancel_reason = CASE WHEN cancel_reason IS NOT NULL THEN :moved END,
                       cancel_requested_by = CASE WHEN cancel_requested_by LIKE 'member:%' THEN 'member'
                                                  ELSE cancel_requested_by END
                 WHERE first_order_id = :order
                """)
                .param("order", orderId)
                .param("moved", MOVED)
                .update();
    }

    /**
     * 보존 기간이 지난 주문을 삭제한다. 정기 결제의 회차 주문은 하나의 계속되는 계약이라 모두 기간이 지났을 때 함께 삭제하고, 하나라도 법적 보류가 있으면 모두 보존한다. 확인되지 않고 무효가 된 주문은
     * 무효가 된 때를 끝난 때로 본다.
     */
    @Override
    public int purgeCompletedBefore(Map<TradeRecordKind, Instant> cutoffs, Set<Long> heldIds) {
        Instant cutoff = cutoffs.values()
                .stream()
                .min(Comparator.naturalOrder())
                .orElseThrow(() -> new IllegalStateException("거래 기록의 기준 시각이 없습니다"));
        List<Long> held = new ArrayList<>(heldIds);
        // 빈 목록은 SQL의 IN에 사용할 수 없다. 0번 주문은 없다
        held.add(0L);
        purging("on");
        int deleted = jdbcClient.sql("""
                WITH old AS (
                    SELECT o.id, o.subscription_id,
                           o.status IN ('COMPLETED', 'CANCELLED', 'VOID') AND o.id NOT IN (:held)
                           AND\s""" + SETTLED_AT + " < :cutoff AND " + SETTLED + """
                           AS expired
                      FROM kasl.commerce_order o WHERE o.placed_at < :cutoff)
                DELETE FROM kasl.commerce_order d USING old
                 WHERE d.id = old.id AND old.expired
                   AND NOT EXISTS (SELECT 1 FROM kasl.commerce_order c
                                    WHERE c.subscription_id = old.subscription_id
                                      AND c.id NOT IN (SELECT e.id FROM old e WHERE e.expired))
                """)
                .param("held", held)
                .param("cutoff", Rows.timestamp(cutoff))
                .update();
        purging("off");
        return deleted;
    }

    /** 삭제를 허용하는 설정. 이 트랜잭션에서 이어지는 다른 거래 기록의 처리에는 허용하지 않는다. */
    private void purging(String value) {
        jdbcClient.sql("SELECT set_config('kasl.commerce_purge', :value, true)")
                .param("value", value)
                .query(String.class)
                .single();
    }
}
