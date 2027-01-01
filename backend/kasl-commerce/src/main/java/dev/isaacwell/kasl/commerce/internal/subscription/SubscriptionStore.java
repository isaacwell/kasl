package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.internal.OrderMembers;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheckDecision;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewPayment;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewReason;
import dev.isaacwell.kasl.commerce.internal.refund.RefundLedger;
import dev.isaacwell.kasl.core.NotFoundException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 정기 결제의 저장과 조회.
 */
class SubscriptionStore {

    private static final String SELECT = """
            SELECT s.*, o.order_number,
                   (SELECT l.name FROM kasl.commerce_order_line l WHERE l.order_id = o.id ORDER BY l.seq LIMIT 1) AS name
              FROM kasl.commerce_subscription s
              JOIN kasl.commerce_order o ON o.id = s.first_order_id
            """;

    private final JdbcClient jdbcClient;

    private final Supplier<@Nullable OrderMembers> members;

    SubscriptionStore(JdbcClient jdbcClient, Supplier<@Nullable OrderMembers> members) {
        this.jdbcClient = jdbcClient;
        this.members = members;
    }

    /**
     * 정기 결제 하나의 처리를 순서대로 실행하게 잠근다. 주문을 잠그기 전에 호출한다. 새 회차 주문은 이 잠금을 가진 트랜잭션만 만들므로, 잠근 뒤에 조회한 회차 주문이 전부다. 트랜잭션이 끝나면 풀린다.
     */
    void lock(long subscriptionId) {
        jdbcClient.sql("SELECT pg_advisory_xact_lock(hashtextextended('kasl.commerce.subscription:' || :id, 0))")
                .param("id", String.valueOf(subscriptionId))
                .query((result, rowNumber) -> true)
                .list();
    }

    /** 다른 트랜잭션이 처리하고 있으면 기다리지 않고 {@code false}를 돌려준다. */
    boolean tryLock(long subscriptionId) {
        return jdbcClient.sql(
                "SELECT pg_try_advisory_xact_lock(hashtextextended('kasl.commerce.subscription:' || :id, 0))")
                .param("id", String.valueOf(subscriptionId))
                .query(Boolean.class)
                .single();
    }

    /**
     * 탈퇴를 처리하는 중이 아닌 회원의 행을 공유 잠금으로 잠근다. 회차 주문을 만드는 동안 탈퇴가 끝나면 주문이 회원 없이 남는다. 탈퇴를 처리하는 중이면 기다리지 않고 {@code false}를 돌려준다:
     * 탈퇴가 정기 결제의 잠금을 기다리므로 서로 기다리게 된다.
     */
    boolean tryLockMember(long memberId) {
        return !jdbcClient.sql("SELECT id FROM kasl.member WHERE id = :member FOR KEY SHARE SKIP LOCKED")
                .param("member", memberId)
                .query(Rows::id)
                .list()
                .isEmpty();
    }

    /** 행을 잠그고 조회한다. 없으면 404다. */
    StoredSubscription lockRow(long subscriptionId) {
        jdbcClient.sql("SELECT id FROM kasl.commerce_subscription WHERE id = :id FOR UPDATE")
                .param("id", subscriptionId)
                .query(Rows::id)
                .list();
        return require(subscriptionId);
    }

    /** 다른 트랜잭션이 잠그지 않은 행만 잠그고 조회한다. */
    Optional<StoredSubscription> tryLockRow(long subscriptionId) {
        return jdbcClient.sql("SELECT id FROM kasl.commerce_subscription WHERE id = :id FOR UPDATE SKIP LOCKED")
                .param("id", subscriptionId)
                .query(Rows::id)
                .optional()
                .map(this::require);
    }

    Optional<StoredSubscription> find(long subscriptionId) {
        return load(jdbcClient.sql(SELECT + " WHERE s.id = :id")
                .param("id", subscriptionId)
                .query(SubscriptionStore::row)
                .list()).stream()
                .findFirst();
    }

    StoredSubscription require(long subscriptionId) {
        return find(subscriptionId).orElseThrow(NotFoundException::new);
    }

    /** 구매자의 정기 결제. 없는 것과 다른 회원의 것은 같은 404다. */
    StoredSubscription requireOwn(long subscriptionId, long memberId) {
        return find(subscriptionId).filter(found -> Long.valueOf(memberId)
                .equals(found.memberIdOrNull()))
                .orElseThrow(NotFoundException::new);
    }

    Optional<StoredSubscription> findByFirstOrder(long orderId) {
        return load(jdbcClient.sql(SELECT + " WHERE s.first_order_id = :order")
                .param("order", orderId)
                .query(SubscriptionStore::row)
                .list()).stream()
                .findFirst();
    }

    /** 회원의 정기 결제 전체. 시작한 순서다. */
    List<StoredSubscription> ofMember(long memberId) {
        if (members.get() == null) {
            return List.of();
        }
        return load(jdbcClient.sql(SELECT + """
                  JOIN kasl.commerce_order_member m ON m.order_id = s.first_order_id
                 WHERE m.member_id = :member ORDER BY s.id
                """)
                .param("member", memberId)
                .query(SubscriptionStore::row)
                .list());
    }

    /** 지정한 순서대로 조회한다. */
    List<StoredSubscription> findAll(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, StoredSubscription> found = load(jdbcClient.sql(SELECT + " WHERE s.id IN (:ids)")
                .param("ids", ids)
                .query(SubscriptionStore::row)
                .list()).stream()
                .collect(java.util.stream.Collectors.toMap(StoredSubscription::id, value -> value));
        return ids.stream()
                .map(found::get)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** 첫 주문을 확인하면서 만든다. */
    long insert(long firstOrderId, RecurringTerms terms, long amountWon, LocalDate anchorOn, long credentialId,
            Instant now) {
        CyclePeriods periods = CyclePeriods.starting(anchorOn, terms);
        CyclePeriods.Period first = periods.of(1);
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_subscription (first_order_id, status, cycle_unit, cycle_count, amount, regular_amount,
                            intro_cycles, intro_no_consent, anchor_on, current_cycle_no, current_period_start,
                            current_period_end, next_charge_on, credential_id, charge_seed, created_at)
                        VALUES (:order, 'ACTIVE', :unit, :count, :amount, :regular, :intro, :introEnd, :anchor, 1, :start, :end,
                            :next, :credential, :seed, :now) RETURNING id
                        """)
                .param("seed", CycleReferences.newSeed())
                .param("order", firstOrderId)
                .param("unit", terms.cycleUnit()
                        .name())
                .param("count", terms.cycleCount())
                .param("amount", amountWon)
                .param("regular", terms.regularPriceWon())
                .param("intro", terms.introCycles())
                .param("introEnd", terms.introEndAction()
                        .name())
                .param("anchor", anchorOn)
                .param("start", first.start())
                .param("end", first.end())
                .param("next", periods.startOf(2))
                .param("credential", credentialId)
                .param("now", Rows.timestamp(now))
                .query(Rows::id)
                .single();
    }

    /** 첫 주문을 1회차로 연결한다. */
    void linkFirstOrder(long orderId, long subscriptionId) {
        jdbcClient.sql("UPDATE kasl.commerce_order SET subscription_id = :subscription, cycle_no = 1 WHERE id = :order")
                .param("order", orderId)
                .param("subscription", subscriptionId)
                .update();
    }

    /** 회차 주문을 확인한 뒤 다음 회차로 넘어간다. */
    void advance(StoredSubscription subscription, int cycleNo, long amountWon) {
        SubscriptionStatus status = subscription.status() == SubscriptionStatus.CANCEL_SCHEDULED
                ? SubscriptionStatus.CANCEL_SCHEDULED
                : SubscriptionStatus.ACTIVE;
        SubscriptionTransitions.require(subscription.status(), status);
        CyclePeriods.Period period = subscription.periods()
                .of(cycleNo);
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET status = :status, amount = :amount, current_cycle_no = :cycle, current_period_start = :start,
                       current_period_end = :end, next_charge_on = :next, charge_failures = 0, next_retry_on = NULL
                 WHERE id = :id
                """)
                .param("id", subscription.id())
                .param("status", status.name())
                .param("amount", amountWon)
                .param("cycle", cycleNo)
                .param("start", period.start())
                .param("end", period.end())
                .param("next", status == SubscriptionStatus.ACTIVE
                        ? subscription.periods()
                                .startOf(cycleNo + 1)
                        : null)
                .update();
    }

    /** 종료된 정기 결제의 마지막 회차를 변경한다. 종료한 뒤에 그 회차의 결제를 확인한 때이고, 종료한 상태는 그대로다. */
    void advanceEnded(StoredSubscription subscription, int cycleNo, long amountWon) {
        CyclePeriods.Period period = subscription.periods()
                .of(cycleNo);
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_subscription
                           SET amount = :amount, current_cycle_no = :cycle, current_period_start = :start, current_period_end = :end
                         WHERE id = :id AND status = 'ENDED'
                        """)
                .param("id", subscription.id())
                .param("amount", amountWon)
                .param("cycle", cycleNo)
                .param("start", period.start())
                .param("end", period.end())
                .update();
    }

    /** 회차 주문을 만들었음을 기록한다. 결과가 나올 때까지 다음 결제일이 없어 다시 만들지 않는다. */
    void markCharging(long subscriptionId) {
        jdbcClient
                .sql("UPDATE kasl.commerce_subscription SET next_charge_on = NULL, next_retry_on = NULL WHERE id = :id")
                .param("id", subscriptionId)
                .update();
    }

    /** 다시 시도하기 시작했음을 기록한다. */
    void markRetrying(long subscriptionId) {
        jdbcClient.sql("UPDATE kasl.commerce_subscription SET next_retry_on = NULL WHERE id = :id")
                .param("id", subscriptionId)
                .update();
    }

    /** 첫 기간의 시작일과, 그날에서 계산하는 날짜를 모두 변경한다. 비어 있는 날짜는 그대로 비워 둔다. */
    void moveDates(StoredSubscription subscription, CyclePeriods periods, @Nullable LocalDate nextRetryOn) {
        CyclePeriods.Period period = periods.of(subscription.currentCycleNo());
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET anchor_on = :anchor, current_period_start = :start, current_period_end = :end,
                       next_charge_on = CASE WHEN next_charge_on IS NULL THEN NULL ELSE CAST(:next AS date) END,
                       next_retry_on = CAST(:retry AS date)
                 WHERE id = :id
                """)
                .param("id", subscription.id())
                .param("anchor", periods.anchorOn())
                .param("start", period.start())
                .param("end", period.end())
                .param("next", periods.startOf(subscription.currentCycleNo() + 1))
                .param("retry", nextRetryOn)
                .update();
    }

    /** 결제하지 못한 상태로 변경한다. */
    void markFailed(StoredSubscription subscription, int failures, LocalDate nextRetryOn) {
        SubscriptionTransitions.require(subscription.status(), SubscriptionStatus.PAYMENT_FAILED);
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET status = 'PAYMENT_FAILED', charge_failures = :failures, next_retry_on = :retry
                 WHERE id = :id
                """)
                .param("id", subscription.id())
                .param("failures", failures)
                .param("retry", nextRetryOn)
                .update();
    }

    /** 기간이 끝날 때 종료하도록 예약한다. */
    void markCancelScheduled(StoredSubscription subscription, String requestedBy, Instant now) {
        SubscriptionTransitions.require(subscription.status(), SubscriptionStatus.CANCEL_SCHEDULED);
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET status = 'CANCEL_SCHEDULED', cancel_choice = 'PERIOD_END', cancel_requested_at = :now,
                       cancel_requested_by = :by, next_charge_on = NULL, next_retry_on = NULL,
                       inquiry_failed_at = NULL
                 WHERE id = :id
                """)
                .param("id", subscription.id())
                .param("by", requestedBy)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 해지 예약을 취소한다. */
    void undoCancel(StoredSubscription subscription) {
        SubscriptionTransitions.require(subscription.status(), SubscriptionStatus.ACTIVE);
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET status = 'ACTIVE', cancel_choice = NULL, cancel_requested_at = NULL, cancel_requested_by = NULL,
                       next_charge_on = :next
                 WHERE id = :id
                """)
                .param("id", subscription.id())
                .param("next", subscription.periods()
                        .startOf(subscription.currentCycleNo() + 1))
                .update();
    }

    /**
     * 종료한다. 해지를 예약했던 정기 결제가 기간이 끝나 종료되면 예약할 때의 기록을 유지한다.
     *
     * @param choice
     *            지금 해지한 방법. 해지가 아니면 {@code null}
     */
    void markEnded(StoredSubscription subscription, EndReason reason, @Nullable CancellationChoice choice,
            String requestedBy, @Nullable String text, Instant now) {
        SubscriptionTransitions.require(subscription.status(), SubscriptionStatus.ENDED);
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_subscription
                           SET status = 'ENDED', ended_at = :now, end_reason = :reason, next_charge_on = NULL, next_retry_on = NULL,
                               inquiry_failed_at = NULL,
                               cancel_choice = coalesce(CAST(:choice AS text), cancel_choice),
                               cancel_requested_at = CASE WHEN CAST(:choice AS text) IS NULL THEN cancel_requested_at ELSE :now END,
                               cancel_requested_by = CASE WHEN CAST(:choice AS text) IS NULL THEN cancel_requested_by ELSE :by END,
                               cancel_reason = coalesce(CAST(:text AS text), cancel_reason)
                         WHERE id = :id
                        """)
                .param("id", subscription.id())
                .param("reason", reason.name())
                .param("choice", choice == null ? null : choice.name())
                .param("by", requestedBy)
                .param("text", text)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 결제에 사용하는 결제 수단을 변경한다. */
    void useCredential(long subscriptionId, long credentialId) {
        jdbcClient.sql("UPDATE kasl.commerce_subscription SET credential_id = :credential WHERE id = :id")
                .param("id", subscriptionId)
                .param("credential", credentialId)
                .update();
    }

    /** 새 회차를 결제할 정기 결제. 복원 뒤에 관리자가 확인해야 하는 것은 제외한다. */
    List<Long> findDue(LocalDate today, int limit) {
        return ids(jdbcClient.sql("""
                SELECT id FROM kasl.commerce_subscription
                 WHERE status = 'ACTIVE' AND next_charge_on <= :today AND restore_review IS NULL
                 ORDER BY next_charge_on, id LIMIT :limit
                """)
                .param("today", today), limit);
    }

    /** 실패한 결제를 다시 시도할 정기 결제. */
    List<Long> findRetryDue(LocalDate today, int limit) {
        return ids(jdbcClient.sql("""
                SELECT id FROM kasl.commerce_subscription
                 WHERE status = 'PAYMENT_FAILED' AND next_retry_on <= :today AND restore_review IS NULL
                 ORDER BY next_retry_on, id LIMIT :limit
                """)
                .param("today", today), limit);
    }

    /** 해지를 예약했고 결제한 기간이 끝난 정기 결제. */
    List<Long> findPeriodEnded(LocalDate today, int limit) {
        return ids(jdbcClient.sql("""
                SELECT id FROM kasl.commerce_subscription
                 WHERE status = 'CANCEL_SCHEDULED' AND current_period_end < :today ORDER BY id LIMIT :limit
                """)
                .param("today", today), limit);
    }

    /**
     * 회차의 결제가 실패로 끝났지만 아직 처리하지 않은 정기 결제. 실패마다 통지의 행이 하나이므로 그 행이 없으면 처리하지 않은 것이다.
     */
    List<Long> findUnsettledFailures(int limit) {
        return ids(jdbcClient
                .sql("""
                        SELECT s.id FROM kasl.commerce_subscription s
                          JOIN kasl.commerce_order o ON o.subscription_id = s.id AND o.cycle_no = s.current_cycle_no + 1
                         CROSS JOIN LATERAL (SELECT count(*) FILTER (WHERE p.status = 'FAILED') AS failed,
                                                    count(*) FILTER (WHERE p.status IN ('CONFIRMING', 'UNKNOWN', 'PAID')) AS live
                                               FROM kasl.commerce_payment p WHERE p.order_id = o.id) p
                         WHERE s.status IN ('ACTIVE', 'PAYMENT_FAILED') AND s.restore_review IS NULL
                           AND o.status = 'PENDING' AND p.live = 0 AND p.failed > 0
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_subscription_notice n
                                            WHERE n.subscription_id = s.id AND n.kind = 'CHARGE_FAILED'
                                              AND n.cycle_no = o.cycle_no AND n.attempt_no = p.failed)
                         ORDER BY s.id LIMIT :limit
                        """),
                limit);
    }

    /** 다시 적용으로 종료했거나 해지를 예약한 정기 결제 가운데, 결과를 기다리던 다음 회차가 결제되지 않은 것. 다른 종료와 예약은 회차 주문을 바로 무효로 하므로 해당하지 않는다. */
    List<Long> findUnpaidAfterReplay(int limit) {
        return ids(jdbcClient.sql("""
                SELECT s.id FROM kasl.commerce_subscription s
                  JOIN kasl.commerce_order o ON o.subscription_id = s.id AND o.cycle_no = s.current_cycle_no + 1
                 WHERE o.status = 'PENDING' AND o.total_amount > 0
                   AND s.status = 'ENDED' AND s.refund_check_since IS NOT NULL
                   AND NOT EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                    WHERE p.order_id = o.id AND p.status IN ('CONFIRMING', 'UNKNOWN', 'PAID'))
                 ORDER BY s.id LIMIT :limit
                """), limit);
    }

    /** 결제할 금액이 없는 회차 주문 가운데 확인하지 못한 것. 결제가 없어 결제의 주기 작업이 다시 처리하지 않는다. */
    List<Long> findUnconfirmedFreeOrders(int limit) {
        return ids(jdbcClient.sql("""
                SELECT o.id FROM kasl.commerce_order o JOIN kasl.commerce_subscription s ON s.id = o.subscription_id
                 WHERE o.status = 'PENDING' AND o.total_amount = 0 AND s.status <> 'ENDED' ORDER BY o.id LIMIT :limit
                """), limit);
    }

    /**
     * 종료된 정기 결제에서 결제되었지만 확인하지 않은 회차 주문 가운데 결제의 취소를 요청해야 하는 것. 이미 요청했다가 실패한 것은 제외한다: 다시 요청할 수 있는 실패는 환급의 주기 작업이 간격을 늘려
     * 가며 다시 요청하고, 다시 요청할 수 없는 실패는 관리자가 처리한다. 복원 뒤의 다시 적용으로 종료한 것도 제외한다: 결제한 회차를 이미 이용했을 수 있어 관리자가 환급 여부를 확인한다.
     */
    List<Long> findPaidAfterEnd(int limit) {
        return ids(
                jdbcClient
                        .sql("""
                                SELECT o.id FROM kasl.commerce_order o JOIN kasl.commerce_subscription s ON s.id = o.subscription_id
                                 WHERE o.status = 'PENDING' AND s.status = 'ENDED' AND s.refund_check_since IS NULL
                                   AND EXISTS (SELECT 1 FROM kasl.commerce_payment p WHERE p.order_id = o.id AND p.status = 'PAID'
                                                AND p.refunded_amount < coalesce(p.captured_amount, p.amount) AND p.refund_pending_amount = 0
                                                AND NOT EXISTS (SELECT 1 FROM kasl.commerce_refund r
                                                                 WHERE r.payment_id = p.id AND r.reason_kind = 'PAYMENT_CANCEL'
                                                                   AND r.status = 'FAILED'
                                                                   AND (r.failure_category <> 'REJECTED' OR r.next_check_at IS NOT NULL)))
                                 ORDER BY o.id LIMIT :limit
                                """),
                limit);
    }

    /**
     * 바로 종료했지만 그때 같은 결제의 다른 환급이 진행 중이라 환급을 요청하지 못한 정기 결제. 복원 뒤의 다시 적용으로 종료한 것은 이미 환급했을 수 있어 관리자가 확인한다.
     */
    List<Long> findRefundDeferred(int limit) {
        return ids(jdbcClient
                .sql("""
                        SELECT s.id FROM kasl.commerce_subscription s
                          JOIN kasl.commerce_order o ON o.subscription_id = s.id AND o.cycle_no = s.current_cycle_no
                         WHERE s.status = 'ENDED' AND s.end_reason IN ('BUYER_REFUND', 'SELLER', 'MEMBER_LEFT')
                           AND s.refund_check_since IS NULL
                           AND EXISTS (SELECT 1 FROM kasl.commerce_refund r WHERE r.order_id = o.id
                                        AND r.requested_at <= s.ended_at
                                        AND (r.completed_at IS NULL OR r.completed_at >= s.ended_at))
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_refund r WHERE r.order_id = o.id
                                            AND (r.reason_kind = 'SUBSCRIPTION_CANCEL' OR r.status IN ('REQUESTED', 'UNKNOWN')))
                         ORDER BY s.id LIMIT :limit
                        """),
                limit);
    }

    /**
     * 공급의 시작이나 끝을 기록할 회차 주문: 기간이 시작했거나, 끝났거나, 정기 결제가 종료되었다. 청약철회로 종료한 회차는 환급이 끝나면 취소한 주문이 되므로 완료로 변경하지 않는다.
     */
    List<Long> findSupplyDue(LocalDate today, int limit) {
        return ids(jdbcClient
                .sql("""
                        SELECT o.id FROM kasl.commerce_order o JOIN kasl.commerce_subscription s ON s.id = o.subscription_id
                         WHERE o.status = 'CONFIRMED'
                           AND NOT (s.end_reason IS NOT DISTINCT FROM 'WITHDRAWAL' AND o.cycle_no = s.current_cycle_no)
                           AND (o.cycle_no < s.current_cycle_no OR s.status = 'ENDED' OR s.current_period_end < :today
                                OR (s.current_period_start <= :today AND EXISTS (SELECT 1 FROM kasl.commerce_order_line l
                                     WHERE l.order_id = o.id AND l.supply_started_at IS NULL)))
                         ORDER BY o.id LIMIT :limit
                        """)
                .param("today", today), limit);
    }

    /**
     * 결제 예정일이나 다시 시도할 날이 지났는데 결제하지 못한 정기 결제의 수. 작업이 이어서 실패하고 있다. 동의를 요청하고 구매자의 응답을 기다리는 것과, 따로 알리는 것(복원 뒤의 확인 필요, 업체에
     * 조회하지 못함)은 제외한다.
     */
    int countOverdue(LocalDate before) {
        return jdbcClient
                .sql("""
                        SELECT count(*) FROM kasl.commerce_subscription
                         WHERE restore_review IS NULL AND inquiry_failed_at IS NULL AND ((status = 'ACTIVE' AND next_charge_on < :before
                                AND NOT EXISTS (SELECT 1 FROM kasl.commerce_price_change_consent c
                                                  JOIN kasl.commerce_subscription_notice n
                                                    ON n.subscription_id = c.subscription_id AND n.kind = 'CONSENT_REQUEST'
                                                       AND n.cycle_no = c.applies_cycle_no
                                                 WHERE c.subscription_id = commerce_subscription.id AND c.status = 'PENDING'
                                                   AND c.applies_cycle_no = commerce_subscription.current_cycle_no + 1))
                            OR (status = 'PAYMENT_FAILED' AND next_retry_on < :before))
                        """)
                .param("before", before)
                .query(Integer.class)
                .single();
    }

    /** 지정한 때보다 먼저부터 업체에 조회하지 못해 결제하지 못하고 있는 정기 결제의 수. */
    int countInquiryFailed(Instant before) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.commerce_subscription WHERE inquiry_failed_at < :before")
                .param("before", Rows.timestamp(before))
                .query(Integer.class)
                .single();
    }

    /**
     * 복원 뒤에 확인할 것의 수.
     *
     * @param reviews
     *            발견한 결제를 확인해야 하는 정기 결제
     * @param waiting
     *            결제일이나 다시 시도할 날이 된 정기 결제
     * @param refundChecks
     *            환급 여부를 확인해야 하는 정기 결제
     * @param unappliedRefunds
     *            백업 뒤에 직접 환급했지만 대응하는 결제에 적용하지 못한 환급
     * @param matchedRefunds
     *            마지막으로 복원을 감지한 뒤, 이미 처리한 환급으로 확인한 환급
     */
    record RestoreCounts(int reviews, int waiting, int refundChecks, int unappliedRefunds, int matchedRefunds) {
    }

    RestoreCounts restoreCounts(LocalDate today) {
        return jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE restore_review IS NOT NULL) AS reviews,
                       count(*) FILTER (WHERE restore_review IS NULL
                           AND ((status = 'ACTIVE' AND next_charge_on <= :today)
                               OR (status = 'PAYMENT_FAILED' AND next_retry_on <= :today))) AS waiting,
                       count(*) FILTER (WHERE refund_check_since IS NOT NULL AND refund_checked_at IS NULL) AS checks,
                       (SELECT count(*) FROM kasl.commerce_refund r JOIN kasl.commerce_restore_state t
                            ON r.restore_matched_at >= t.detected_at WHERE r.provider_first_id IS NULL) AS matched,
                       (SELECT count(*) FROM kasl.commerce_unapplied_refund) AS unapplied
                  FROM kasl.commerce_subscription
                """)
                .param("today", today)
                .query((result, rowNumber) -> new RestoreCounts(result.getInt("reviews"), result.getInt("waiting"),
                        result.getInt("checks"), result.getInt("unapplied"), result.getInt("matched")))
                .single();
    }

    /** 회차의 결제에 사용한 가장 큰 참조 번호의 순번. 결제를 시도하지 않았으면 0이다. */
    int lastAttemptNo(long subscriptionId, int cycleNo) {
        return jdbcClient.sql("""
                SELECT coalesce(max(p.cycle_attempt_no), 0) FROM kasl.commerce_payment p
                  JOIN kasl.commerce_order o ON o.id = p.order_id
                 WHERE o.subscription_id = :id AND o.cycle_no = :cycle
                """)
                .param("id", subscriptionId)
                .param("cycle", cycleNo)
                .query(Integer.class)
                .single();
    }

    /** 이 DB에 그 참조 번호의 결제 시도가 있는지. */
    boolean attempted(String reference) {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM kasl.commerce_payment WHERE attempt_ref = :reference)")
                .param("reference", reference)
                .query(Boolean.class)
                .single();
    }

    /** 복원한 뒤 업체에서 발견해 반영한 결제의 주문인지. */
    boolean restoredPayment(long orderId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_payment
                                WHERE order_id = :order AND status = 'PAID' AND restored_at IS NOT NULL)
                """)
                .param("order", orderId)
                .query(Boolean.class)
                .single();
    }

    /** 결제하기 전에 업체에 조회하지 못했음을 기록한다. 처음 실패한 때를 유지한다. 그 사이에 다른 곳에서 결제를 시작했으면 기록하지 않는다. */
    void markInquiryFailed(long subscriptionId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription SET inquiry_failed_at = :now
                 WHERE id = :id AND inquiry_failed_at IS NULL AND restore_review IS NULL
                   AND ((status = 'ACTIVE' AND next_charge_on IS NOT NULL)
                       OR (status = 'PAYMENT_FAILED' AND next_retry_on IS NOT NULL) OR status = 'CANCEL_SCHEDULED')
                """)
                .param("id", subscriptionId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 업체에 조회했다. */
    void clearInquiryFailed(long subscriptionId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription SET inquiry_failed_at = NULL
                 WHERE id = :id AND inquiry_failed_at IS NOT NULL
                """)
                .param("id", subscriptionId)
                .update();
    }

    /** 업체에서 발견한 결제를 관리자가 확인하게 한다. 확인할 때까지 결제하지 않는다. */
    void markReview(long subscriptionId, RestoreReviewReason reason, int cycleNo, String found) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET restore_review = :reason, restore_review_cycle_no = :cycle,
                       restore_review_found = CAST(:found AS jsonb), inquiry_failed_at = NULL
                 WHERE id = :id
                """)
                .param("id", subscriptionId)
                .param("reason", reason.name())
                .param("cycle", cycleNo)
                .param("found", found)
                .update();
    }

    /**
     * 확인을 끝낸다.
     *
     * @param clearedCycleNo
     *            새로 결제하기로 한 회차. 종료한 정기 결제이면 {@code null}
     */
    void clearReview(long subscriptionId, @Nullable Integer clearedCycleNo) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET restore_review = NULL, restore_review_cycle_no = NULL, restore_review_found = NULL,
                       restore_cleared_cycle_no = coalesce(CAST(:cleared AS integer), restore_cleared_cycle_no)
                 WHERE id = :id
                """)
                .param("id", subscriptionId)
                .param("cleared", clearedCycleNo)
                .update();
    }

    /** 다시 적용으로 종료해 환급 여부를 확인해야 함을 기록한다. 이미 확인했어도 그 뒤에 결제를 발견했으면 다시 확인하게 한다. */
    void requireRefundCheck(long subscriptionId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET refund_check_since = :now, refund_checked_at = NULL, refund_checked_by = NULL,
                       refund_check_decision = NULL
                 WHERE id = :id
                """)
                .param("id", subscriptionId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 종료한 정기 결제의 결제가 업체에 남아 있다. 관리자가 환급 여부를 확인하게 한다. */
    void requireRefundCheck(long subscriptionId, FoundPayments found, Instant now) {
        requireRefundCheck(subscriptionId, now);
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription SET refund_check_found = CAST(:found AS jsonb) WHERE id = :id
                """)
                .param("id", subscriptionId)
                .param("found", found.toJson())
                .update();
    }

    /** 결제를 기다리던 회차가 결제되지 않아 확인할 환급이 없다. 이미 확인한 기록과, 업체에 결제가 남아 있어 확인해야 하는 것은 남긴다. */
    void withdrawRefundCheck(long subscriptionId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription SET refund_check_since = NULL
                 WHERE id = :id AND refund_checked_at IS NULL AND refund_check_found IS NULL
                """)
                .param("id", subscriptionId)
                .update();
    }

    /** 환급 여부를 확인했다. */
    void markRefundChecked(long subscriptionId, RefundCheckDecision decision, String by, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_subscription
                   SET refund_checked_at = :now, refund_checked_by = :by, refund_check_decision = :decision
                 WHERE id = :id
                """)
                .param("id", subscriptionId)
                .param("decision", decision.name())
                .param("by", by)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 회차 주문의 번호. 없으면 비어 있다. */
    Optional<Long> orderOfCycle(long subscriptionId, int cycleNo) {
        return jdbcClient.sql("SELECT id FROM kasl.commerce_order WHERE subscription_id = :id AND cycle_no = :cycle")
                .param("id", subscriptionId)
                .param("cycle", cycleNo)
                .query(Rows::id)
                .optional();
    }

    /** 주문의 번호. */
    String orderNumber(long orderId) {
        return jdbcClient.sql("SELECT order_number FROM kasl.commerce_order WHERE id = :id")
                .param("id", orderId)
                .query(String.class)
                .single();
    }

    /** 정기 결제의 회차 주문 전체. 회차의 순서다. */
    List<Long> ordersOf(long subscriptionId) {
        return jdbcClient.sql("SELECT id FROM kasl.commerce_order WHERE subscription_id = :id ORDER BY cycle_no")
                .param("id", subscriptionId)
                .query(Rows::id)
                .list();
    }

    /** 그 주문의 결제에서 진행 중인 환급이 있는지. */
    boolean hasOpenRefund(long orderId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_refund
                                WHERE order_id = :order AND status IN ('REQUESTED', 'UNKNOWN'))
                """)
                .param("order", orderId)
                .query(Boolean.class)
                .single();
    }

    /** 결제된 시도의 결제 금액과, 환급했거나 요청한 금액. 결제하지 않은 주문이면 0이다. */
    long[] paidAndRefunded(long orderId) {
        return jdbcClient
                .sql("""
                        SELECT coalesce(sum(amount), 0)::bigint, coalesce(sum(refunded_amount + refund_pending_amount), 0)::bigint
                          FROM kasl.commerce_payment WHERE order_id = :order AND status = 'PAID'
                        """)
                .param("order", orderId)
                .query((result, rowNumber) -> new long[]{result.getLong(1), result.getLong(2)})
                .single();
    }

    /** 이미 만든 회차 주문의 금액. 그 회차의 주문이 없으면 비어 있다. */
    Optional<Long> amountOfCycle(long subscriptionId, int cycleNo) {
        return jdbcClient.sql("""
                SELECT total_amount FROM kasl.commerce_order WHERE subscription_id = :id AND cycle_no = :cycle
                """)
                .param("id", subscriptionId)
                .param("cycle", cycleNo)
                .query(Long.class)
                .optional();
    }

    /** 실패한 시도의 수. */
    int failedAttempts(long orderId) {
        return jdbcClient
                .sql("SELECT count(*) FROM kasl.commerce_payment WHERE order_id = :order AND status = 'FAILED'")
                .param("order", orderId)
                .query(Integer.class)
                .single();
    }

    /** 복원을 감지하기 전에 만든 회차의 결제 가운데, 업체에서 이미 전액 환급해 결제로 인정하지 않은 것. */
    List<RestoreReviewPayment> refundedBeforeRestore(long orderId) {
        return jdbcClient.sql("""
                SELECT attempt_ref, provider_payment_id, captured_amount, refunded_amount FROM kasl.commerce_payment p
                 WHERE order_id = :order AND status = 'FAILED' AND failure_code = :code
                   AND EXISTS (SELECT 1 FROM kasl.commerce_restore_state s WHERE p.created_at < s.detected_at)
                 ORDER BY id
                """)
                .param("order", orderId)
                .param("code", RefundLedger.REFUNDED_BY_PROVIDER)
                .query((result, rowNumber) -> new RestoreReviewPayment(result.getString("attempt_ref"), result
                        .getString("provider_payment_id"), result.getLong("captured_amount"),
                        result.getLong(
                                "refunded_amount")))
                .list();
    }

    /** 결제된 시도에 사용한 결제 수단. */
    Optional<Long> paidCredential(long orderId) {
        return jdbcClient.sql("""
                SELECT credential_id FROM kasl.commerce_payment
                 WHERE order_id = :order AND status = 'PAID' AND credential_id IS NOT NULL
                """)
                .param("order", orderId)
                .query(Rows::id)
                .optional();
    }

    /** 첫 주문의 첫 상품을 지정한 참조값으로 주문한 정기 결제 가운데 앞으로도 결제하는 것. */
    List<Long> renewingOfItem(String siteItemReference) {
        return jdbcClient.sql("""
                SELECT s.id FROM kasl.commerce_subscription s
                 WHERE s.status IN ('ACTIVE', 'PAYMENT_FAILED')
                   AND EXISTS (SELECT 1 FROM kasl.commerce_order_line l
                                WHERE l.order_id = s.first_order_id AND l.site_item_reference = :reference)
                 ORDER BY s.id
                """)
                .param("reference", siteItemReference)
                .query(Rows::id)
                .list();
    }

    /** 첫 주문의 첫 상품을 지정한 참조값으로 주문한 정기 결제 가운데 해지를 예약한 것의 수. */
    int countScheduledOfItem(String siteItemReference) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_subscription s
                 WHERE s.status = 'CANCEL_SCHEDULED'
                   AND EXISTS (SELECT 1 FROM kasl.commerce_order_line l
                                WHERE l.order_id = s.first_order_id AND l.site_item_reference = :reference)
                """)
                .param("reference", siteItemReference)
                .query(Integer.class)
                .single();
    }

    private static List<Long> ids(JdbcClient.StatementSpec statement, int limit) {
        return statement.param("limit", limit)
                .query(Rows::id)
                .list();
    }

    private List<StoredSubscription> load(List<StoredSubscription> rows) {
        OrderMembers links = members.get();
        if (links == null || rows.isEmpty()) {
            return rows;
        }
        Collection<Long> orders = rows.stream()
                .map(StoredSubscription::firstOrderId)
                .toList();
        Map<Long, Long> found = links.membersOf(orders);
        return rows.stream()
                .map(row -> withMember(row, found.get(row.firstOrderId())))
                .toList();
    }

    private static StoredSubscription withMember(StoredSubscription row, @Nullable Long memberId) {
        return new StoredSubscription(row.id(), row.firstOrderId(), row.firstOrderNumber(), row.name(), row.status(),
                row.cycleUnit(), row.cycleCount(), row.amountWon(), row.regularWon(), row.introCycles(), row
                        .introNoConsent(),
                row.anchorOn(), row.currentCycleNo(), row.currentPeriodStart(), row.currentPeriodEnd(), row
                        .nextChargeOnOrNull(),
                row.chargeFailures(), row.nextRetryOn(), row.credentialId(), row.cancelChoiceOrNull(), row
                        .cancelRequestedAt(),
                row.cancelRequestedBy(), row.cancelReason(), row.endedAtOrNull(), row.endReasonOrNull(),
                row.chargeSeed(), row.restoration(), memberId);
    }

    private static StoredSubscription row(ResultSet result, int rowNumber) throws SQLException {
        return new StoredSubscription(result.getLong("id"), result.getLong("first_order_id"), result.getString(
                "order_number"), result.getString("name"), SubscriptionStatus.valueOf(result.getString("status")),
                CycleUnit.valueOf(result.getString("cycle_unit")), result.getInt("cycle_count"), result.getLong(
                        "amount"),
                result.getLong("regular_amount"), result.getInt("intro_cycles"), NoConsentAction.valueOf(result
                        .getString("intro_no_consent")),
                result.getObject("anchor_on", LocalDate.class), result.getInt("current_cycle_no"), result.getObject(
                        "current_period_start", LocalDate.class),
                result.getObject("current_period_end", LocalDate.class), Rows.optionalDate(result, "next_charge_on"),
                result.getInt("charge_failures"), Rows.optionalDate(result, "next_retry_on"), Rows.optionalLong(result,
                        "credential_id"),
                Rows.optionalEnum(result, "cancel_choice", CancellationChoice.class), Rows.optionalInstant(result,
                        "cancel_requested_at"),
                result.getString("cancel_requested_by"), result.getString("cancel_reason"), Rows.optionalInstant(result,
                        "ended_at"),
                Rows.optionalEnum(result, "end_reason", EndReason.class), result.getString("charge_seed"),
                restoration(result), null);
    }

    private static StoredSubscription.Restoration restoration(ResultSet result) throws SQLException {
        return new StoredSubscription.Restoration(Rows.optionalEnum(result, "restore_review",
                RestoreReviewReason.class), Rows.optionalInt(result, "restore_review_cycle_no"),
                result.getString(
                        "restore_review_found"),
                Rows.optionalInt(result, "restore_cleared_cycle_no"), Rows
                        .optionalInstant(result, "inquiry_failed_at"),
                Rows.optionalInstant(result,
                        "refund_check_since"),
                Rows.optionalInstant(result, "refund_checked_at"),
                result.getString("refund_checked_by"), Rows.optionalEnum(result, "refund_check_decision",
                        RefundCheckDecision.class),
                result.getString("refund_check_found"));
    }
}
