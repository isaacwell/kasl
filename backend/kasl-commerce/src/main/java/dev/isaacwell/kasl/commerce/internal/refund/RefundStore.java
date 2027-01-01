package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.commerce.RefundOrigin;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionRecords;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.MyRefundCorrection;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 환급의 저장과 조회. 상태를 변경하는 메소드는 주문 행과 결제 행을 차례로 잠근 트랜잭션에서 호출한다. 결제의 누적 환급액은 DB의 트리거가 상태에 맞게 변경한다.
 */
public class RefundStore {

    private static final String SELECT = """
            SELECT r.*, o.order_number,
                   coalesce(p.captured_amount, p.amount) - p.refunded_amount - p.refund_pending_amount AS remaining,\s"""
            + FailedRefunds.OWED + """
                      AS owed,
                    CASE WHEN r.status <> 'FAILED' THEN 0 ELSE (
                        SELECT coalesce(sum(u.amount), 0)::bigint FROM kasl.commerce_refund u
                         WHERE u.payment_id = r.payment_id AND u.provider_match = 'UNMATCHED') END AS unmatched,\s"""
            + FailedRefunds.MODULE_AMOUNT + """
                            AS module_amount
                      FROM kasl.commerce_refund r
                      JOIN kasl.commerce_order o ON o.id = r.order_id
                      JOIN kasl.commerce_payment p ON p.id = r.payment_id
                    """;

    private static final int KEY_BYTES = 18;

    private final SecureRandom random = new SecureRandom();

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public RefundStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 업체에 요청할 환급을 만든다. 바로 요청할 수 있게 확인할 시각을 지금으로 한다.
     *
     * @return 환급의 번호
     */
    long insertRequested(long paymentId, RefundOperations.Command command, RefundOrigin origin, Instant now) {
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_refund (payment_id, order_id, withdrawal_id, reason_kind, reason_text, amount,
                            status, request_key, origin, actor, due_on, goods_amount, goods_due_on, delay_interest,
                            calculation, requested_at, next_check_at)
                        VALUES (:payment, :order, :withdrawal, :reason, :reasonText, :amount, 'REQUESTED', :key, :origin,
                            :actor, :dueOn, :goods, :goodsDueOn, :delayInterest, CAST(:calculation AS jsonb), :now, :now) RETURNING id
                        """)
                .param("payment", paymentId)
                .param("order", command.orderId())
                .param("withdrawal", command.withdrawalId())
                .param("reason", command.reason()
                        .name())
                .param("reasonText", command.reasonText())
                .param("amount", command.amountWon())
                .param("key", newKey())
                .param("origin", origin.code())
                .param("actor", command.actor())
                .param("dueOn", command.due()
                        .dueOn())
                .param("goods", command.due()
                        .goodsOrNull())
                .param("goodsDueOn", command.due()
                        .goodsDueOn())
                .param("delayInterest", command.delayInterestWon())
                .param("calculation", command.calculationJson())
                .param("now", Rows.timestamp(now))
                .query(Long.class)
                .single();
    }

    /**
     * 업체를 거치지 않고 이미 끝난 환급을 기록한다.
     *
     * @return 환급의 번호
     */
    long insertCompleted(long paymentId, RefundOperations.Command command,
            String manualMethod, Instant completedAt,
            @Nullable LocalDate delayInterestPaidOn, Instant now) {
        return insertCompleted(newKey(), paymentId, command, manualMethod, completedAt,
                delayInterestPaidOn, now);
    }

    /** 요청 키를 지정해 이미 끝난 환급을 기록한다. 백업 뒤의 기록을 다시 적용할 때 같은 환급을 두 번 기록하지 않게 한다. */
    long insertCompleted(String requestKey, long paymentId, RefundOperations.Command command,
            String manualMethod, Instant completedAt,
            @Nullable LocalDate delayInterestPaidOn, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.commerce_refund (payment_id, order_id, withdrawal_id, reason_kind, reason_text, amount,
                    status, request_key, origin, manual_method, actor, due_on, goods_amount,
                    goods_due_on, delay_interest,
                    delay_interest_paid_on, delay_interest_method, requested_at, completed_at)
                VALUES (:payment, :order, :withdrawal, :reason, :reasonText, :amount, 'SUCCEEDED', :key,
                    'manual', :method, :actor, :dueOn, :goods, :goodsDueOn, :delayInterest, :paidOn, :paidMethod, :now,
                    :completed) RETURNING id
                """)
                .param("payment", paymentId)
                .param("order", command.orderId())
                .param("withdrawal", command.withdrawalId())
                .param("reason", command.reason()
                        .name())
                .param("reasonText", command.reasonText())
                .param("amount", command.amountWon())
                .param("key", requestKey)
                .param("method", manualMethod)
                .param("actor", command.actor())
                .param("dueOn", command.due()
                        .dueOn())
                .param("goods", command.due()
                        .goodsOrNull())
                .param("goodsDueOn", command.due()
                        .goodsDueOn())
                .param("delayInterest", command.delayInterestWon())
                .param("paidOn", delayInterestPaidOn)
                .param("paidMethod", delayInterestPaidOn == null ? null : manualMethod)
                .param("now", Rows.timestamp(now))
                .param("completed", Rows.timestamp(completedAt))
                .query(Long.class)
                .single();
    }

    /**
     * 업체의 관리 화면에서 한 환급을 기록한다.
     *
     * @param firstId
     *            업체의 환급 한 건을 나누어 기록하면 그 첫 행
     * @return 환급의 번호
     */
    long insertProviderSide(long paymentId, RefundOperations.Command command, ProviderMatch match,
            @Nullable Long firstId, @Nullable String providerRefundId, Instant completedAt, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.commerce_refund (payment_id, order_id, withdrawal_id, reason_kind, reason_text, amount,
                    status, request_key, provider_refund_id, origin, actor, due_on, goods_amount, goods_due_on,
                    delay_interest, provider_match, provider_first_id, requested_at, completed_at)
                VALUES (:payment, :order, :withdrawal, :reason, :reasonText, :amount, 'SUCCEEDED', :key, :providerId,
                    'provider-side', :actor, :dueOn, :goods, :goodsDueOn, :delayInterest, :match, :first, :now,
                    :completed) RETURNING id
                """)
                .param("payment", paymentId)
                .param("order", command.orderId())
                .param("withdrawal", command.withdrawalId())
                .param("reason", command.reason()
                        .name())
                .param("reasonText", command.reasonText())
                .param("amount", command.amountWon())
                .param("key", newKey())
                .param("providerId", providerRefundId)
                .param("actor", command.actor())
                .param("dueOn", command.due()
                        .dueOn())
                .param("goods", command.due()
                        .goodsOrNull())
                .param("goodsDueOn", command.due()
                        .goodsDueOn())
                .param("delayInterest", command.delayInterestWon())
                .param("match", match.name())
                .param("first", firstId)
                .param("now", Rows.timestamp(now))
                .param("completed", Rows.timestamp(completedAt))
                .query(Long.class)
                .single();
    }

    /**
     * 업체의 관리 화면에서 한 환급을 실패한 환급과 같은 것으로 기록한다. 금액이 더 많으면 이 금액만큼 새 행으로 나누고 나머지는 그대로 둔다. 이미 주문에 반영했으면 새 행도 반영한 것으로 한다.
     *
     * @param found
     *            업체의 관리 화면에서 한 환급. 아직 어느 환급에서도 제외하지 않았다
     * @param amountWon
     *            같은 것으로 확인한 금액
     * @param failed
     *            실패한 환급. 청약철회와 이유를 이어받는다
     */
    void confirm(RefundRow found, long amountWon, RefundRow failed, RefundDue due, @Nullable Long delayInterestWon) {
        long id = found.id();
        if (amountWon < found.amountWon()) {
            jdbcClient.sql("UPDATE kasl.commerce_refund SET amount = amount - :amount WHERE id = :id")
                    .param("id", id)
                    .param("amount", amountWon)
                    .update();
            id = jdbcClient.sql("""
                    INSERT INTO kasl.commerce_refund (payment_id, order_id, reason_kind, reason_text, amount, status,
                        request_key, provider_refund_id, origin, actor, provider_match, provider_first_id, requested_at,
                        completed_at, applied_at, restore_matched_at)
                    SELECT payment_id, order_id, reason_kind, reason_text, :amount, status, :key, provider_refund_id,
                           origin, actor, provider_match, coalesce(provider_first_id, id), requested_at, completed_at,
                           applied_at, restore_matched_at
                      FROM kasl.commerce_refund WHERE id = :id RETURNING id
                    """)
                    .param("id", id)
                    .param("amount", amountWon)
                    .param("key", newKey())
                    .query(Long.class)
                    .single();
        }
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund
                   SET provider_match = 'CONFIRMED', provider_confirmed_for = :failed, withdrawal_id = :withdrawal,
                       reason_kind = :reason, due_on = :dueOn, goods_amount = :goods, goods_due_on = :goodsDueOn,
                       delay_interest = :delayInterest
                 WHERE id = :id
                """)
                .param("id", id)
                .param("failed", failed.id())
                .param("withdrawal", failed.withdrawalId())
                .param("reason", failed.providerReason()
                        .name())
                .param("dueOn", due.dueOn())
                .param("goods", due.goodsOrNull())
                .param("goodsDueOn", due.goodsDueOn())
                .param("delayInterest", delayInterestWon)
                .update();
    }

    /** 업체의 관리 화면에서 한 환급 가운데 아직 어느 환급에서도 제외하지 않은 금액. */
    long unmatched(long paymentId) {
        return jdbcClient.sql("""
                SELECT coalesce(sum(amount), 0)::bigint FROM kasl.commerce_refund
                 WHERE payment_id = :payment AND provider_match = 'UNMATCHED'
                """)
                .param("payment", paymentId)
                .query(Long.class)
                .single();
    }

    /** 아직 어느 환급에서도 제외하지 않은 업체의 환급 가운데 복원 전에 이 사이트에서 처리한 것일 수 있는 것이 있는지. */
    boolean unmatchedBeforeRestore(long paymentId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_refund
                                WHERE payment_id = :payment AND provider_match = 'UNMATCHED'
                                  AND restore_matched_at IS NOT NULL)
                """)
                .param("payment", paymentId)
                .query(Boolean.class)
                .single();
    }

    /** 지연배상금을 지급한 사실을 기록한다. */
    void recordDelayInterestPayment(long refundId, LocalDate paidOn, String method) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund SET delay_interest_paid_on = :paidOn, delay_interest_method = :method
                 WHERE id = :id
                """)
                .param("id", refundId)
                .param("paidOn", paidOn)
                .param("method", method)
                .update();
    }

    private String newKey() {
        byte[] bytes = new byte[KEY_BYTES];
        random.nextBytes(bytes);
        return "refund-" + HexFormat.of()
                .formatHex(bytes);
    }

    /** 번호로 조회한다. 없으면 404다. */
    RefundRow require(long refundId) {
        return jdbcClient.sql(SELECT + " WHERE r.id = :id")
                .param("id", refundId)
                .query(RefundRow::of)
                .optional()
                .orElseThrow(NotFoundException::new);
    }

    /** 결제의 환급. 만든 순서다. */
    List<RefundRow> ofPayment(long paymentId) {
        return jdbcClient.sql(SELECT + " WHERE r.payment_id = :payment ORDER BY r.id")
                .param("payment", paymentId)
                .query(RefundRow::of)
                .list();
    }

    /** 주문의 환급. 만든 순서다. */
    List<RefundRow> ofOrder(long orderId) {
        return jdbcClient.sql(SELECT + " WHERE r.order_id = :order ORDER BY r.id")
                .param("order", orderId)
                .query(RefundRow::of)
                .list();
    }

    /** 주문에서 청약철회가 아닌 환급의 금액을 정정한 기록. */
    List<MyRefundCorrection> corrections(long orderId) {
        return RefundCorrectionRecords.find(jdbcClient, orderId, null);
    }

    /** 업체가 알고 있는 환급의 합: 업체를 거치지 않은 환급을 제외하고 끝난 것. */
    long knownToProvider(long paymentId) {
        return jdbcClient.sql("""
                SELECT coalesce(sum(amount), 0)::bigint FROM kasl.commerce_refund
                 WHERE payment_id = :payment AND status = 'SUCCEEDED' AND origin <> 'manual'
                """)
                .param("payment", paymentId)
                .query(Long.class)
                .single();
    }

    /** 그 요청 키의 환급이 있는지. */
    boolean exists(String requestKey) {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM kasl.commerce_refund WHERE request_key = :key)")
                .param("key", requestKey)
                .query(Boolean.class)
                .single();
    }

    /** 그 요청 키의 환급이 있고 금액을 정정했는지. */
    boolean corrected(String requestKey) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_refund WHERE request_key = :key AND corrected_at IS NOT NULL)
                """)
                .param("key", requestKey)
                .query(Boolean.class)
                .single();
    }

    /** 복원 전에 처리한 환급으로 확인해 업체에 다시 요청하지 않았음을 기록한다. */
    void markRestoreMatched(long refundId, Instant now) {
        jdbcClient.sql("UPDATE kasl.commerce_refund SET restore_matched_at = :now WHERE id = :id")
                .param("id", refundId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /**
     * 마지막으로 감지한 복원과 관련된 환급의 수.
     *
     * @param matched
     *            복원 전에 처리한 환급으로 확인한 것
     * @param stopped
     *            복원 전의 환급과 같은 것인지 알 수 없어 요청하지 않았고 아직 처리하지 않은 것
     */
    record Restored(int matched, int stopped) {
    }

    Restored restored() {
        return jdbcClient.sql("""
                SELECT (SELECT count(*) FROM kasl.commerce_refund r JOIN kasl.commerce_restore_state t
                            ON r.restore_matched_at >= t.detected_at WHERE r.provider_first_id IS NULL) AS matched,
                       (SELECT count(*) FROM kasl.commerce_refund r JOIN kasl.commerce_payment p ON p.id = r.payment_id
                          JOIN kasl.commerce_order o ON o.id = r.order_id
                         WHERE r.failure_category = 'FOUND_AFTER_RESTORE' AND (""" + FailedRefunds.OWED + """
                         ) > 0) AS stopped
                """)
                .query((result, rowNumber) -> new Restored(result.getInt("matched"), result.getInt("stopped")))
                .single();
    }

    /** 이미 기록한 업체의 환급 번호인지. */
    boolean recorded(long paymentId, String providerRefundId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_refund
                                WHERE payment_id = :payment AND provider_refund_id = :providerId)
                """)
                .param("payment", paymentId)
                .param("providerId", providerRefundId)
                .query(Boolean.class)
                .single();
    }

    /**
     * 확인할 때가 된 환급을 한 곳에서만 처리하게 다음 확인 시각을 미룬다.
     *
     * @return 처리해도 되는지
     */
    boolean claim(long refundId, Instant now, Instant leaseUntil) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_refund SET next_check_at = :lease, check_count = check_count + 1
                 WHERE id = :id AND status IN ('REQUESTED', 'UNKNOWN') AND next_check_at <= :now
                """)
                .param("id", refundId)
                .param("lease", Rows.timestamp(leaseUntil))
                .param("now", Rows.timestamp(now))
                .update() > 0;
    }

    /**
     * 이 처리가 아직 이 환급을 맡고 있으면 맡은 시간을 늘린다. 조회가 오래 걸려 다른 곳에서 이어서 처리하기 시작했으면 거짓이고, 이때 요청하면 두 번 요청하게 된다.
     *
     * @param lease
     *            {@link #claim}에서 지정한 시각
     */
    boolean extend(long refundId, Instant lease, Instant until) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_refund SET next_check_at = :until
                 WHERE id = :id AND status IN ('REQUESTED', 'UNKNOWN') AND next_check_at = :lease
                """)
                .param("id", refundId)
                .param("until", Rows.timestamp(until))
                .param("lease", Rows.timestamp(lease))
                .update() > 0;
    }

    /** 업체에 요청하기 직전에 표시한다. 이 표시가 있으면 업체가 처리했을 수 있다. */
    void markSent(long refundId) {
        jdbcClient.sql("UPDATE kasl.commerce_refund SET status = 'UNKNOWN' WHERE id = :id")
                .param("id", refundId)
                .update();
    }

    /** 결과를 확인하지 못해 간격을 두 배로 늘려 다시 확인한다(최대 6시간). */
    void postpone(long refundId, String error, Instant now) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_refund
                           SET failure_text = :error,
                               next_check_at = CAST(:now AS timestamptz)
                                   + least(interval '6 hours', interval '1 minute' * power(2, least(greatest(check_count - 1, 0), 10)))
                         WHERE id = :id AND status IN ('REQUESTED', 'UNKNOWN')
                        """)
                .param("id", refundId)
                .param("error", error)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /**
     * 환급이 끝났다.
     *
     * @param delayInterestWon
     *            끝난 날까지의 지연배상금
     */
    void markSucceeded(long refundId, @Nullable String providerRefundId, Instant completedAt,
            @Nullable Long delayInterestWon) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_refund
                           SET status = 'SUCCEEDED', completed_at = :completed, provider_refund_id = :providerId,
                               delay_interest = :delayInterest, next_check_at = NULL, failure_category = NULL, failure_text = NULL
                         WHERE id = :id
                        """)
                .param("id", refundId)
                .param("completed", Rows.timestamp(completedAt))
                .param("providerId", providerRefundId)
                .param("delayInterest", delayInterestWon)
                .update();
    }

    /**
     * 환급이 실패했다.
     *
     * @param retryAfter
     *            같은 요청 키로 자동으로 다시 요청하는 시각의 기준. 처리한 횟수에 따라 30분부터 두 배로 늘려 최대 하루 뒤에 다시 요청한다. 사람이 결정해야 하면 {@code null}이다
     */
    void markFailed(long refundId, RefundFailure failure, String text, @Nullable Instant retryAfter) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_refund
                           SET status = 'FAILED', failure_category = :category, failure_text = :text,
                               next_check_at = CAST(:retryAfter AS timestamptz)
                                   + least(interval '1 day', interval '30 minutes' * power(2, least(greatest(check_count - 1, 0), 10)))
                         WHERE id = :id
                        """)
                .param("id", refundId)
                .param("category", failure.name())
                .param("text", text)
                .param("retryAfter", Rows.timestamp(retryAfter))
                .update();
    }

    /** 실패한 환급을 다시 요청하는 상태로 변경한다. 앞서 실패한 이유는 남긴다. */
    void reopen(long refundId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund SET status = 'REQUESTED', next_check_at = :now
                 WHERE id = :id AND status = 'FAILED'
                """)
                .param("id", refundId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /**
     * 거절된 환급을 다시 요청하지 못하게 한다. 그 뒤에 업체의 관리 화면에서 환급한 금액이 발견되었으므로 거절된 환급이 처리된 것일 수 있다. 더 환급하려면 남은 금액을 확인하고 새로 요청한다.
     */
    void stopRejected(long paymentId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund SET failure_category = :category, failure_text = :text, next_check_at = NULL
                 WHERE payment_id = :payment AND status = 'FAILED' AND failure_category = 'REJECTED'
                """)
                .param("payment", paymentId)
                .param("category", RefundFailure.REFUNDED_AT_PROVIDER.name())
                .param("text", RefundFailure.REFUNDED_AT_PROVIDER.text())
                .update();
    }

    /** 실패한 환급을 직접 환급한 기록으로 대신한다. 다시 요청하지 못하게 한다. */
    void replaceByManual(long refundId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund SET failure_category = :category, failure_text = :text, next_check_at = NULL
                 WHERE id = :id AND status = 'FAILED'
                """)
                .param("id", refundId)
                .param("category", RefundFailure.REPLACED_BY_MANUAL.name())
                .param("text", RefundFailure.REPLACED_BY_MANUAL.text())
                .update();
    }

    /** 실패한 환급을 환급하지 않기로 하고 끝낸다. 다시 요청하지 못하게 한다. */
    void dismiss(long refundId, String reason, String actor, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund
                   SET failure_category = :category, failure_text = :text, next_check_at = NULL,
                       dismissed_at = :now, dismissed_by = :actor, dismissed_reason = :reason
                 WHERE id = :id AND status = 'FAILED'
                """)
                .param("id", refundId)
                .param("category", RefundFailure.DISMISSED.name())
                .param("text", RefundFailure.DISMISSED.text())
                .param("now", Rows.timestamp(now))
                .param("actor", actor)
                .param("reason", reason)
                .update();
    }

    /**
     * 실패한 환급의 금액을 정정하고 끝낸다. 다시 요청하지 못하게 한다.
     *
     * @param beforeWon
     *            정정하기 전의 환급 총액
     * @param refundedWon
     *            이미 환급한 금액
     * @param amountWon
     *            정정한 뒤 더 환급할 금액
     */
    void correct(long refundId, long beforeWon, long refundedWon, long amountWon, RefundCorrectionBasis basis,
            String reason, String actor, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund
                   SET failure_category = :category, failure_text = :text, next_check_at = NULL, corrected_at = :now,
                       corrected_by = :actor, corrected_amount = :amount, corrected_basis = :basis,
                       corrected_reason = :reason, corrected_from = :before, corrected_refunded = :refunded
                 WHERE id = :id AND status = 'FAILED'
                """)
                .param("id", refundId)
                .param("category", RefundFailure.CORRECTED.name())
                .param("text", RefundFailure.CORRECTED.text())
                .param("now", Rows.timestamp(now))
                .param("actor", actor)
                .param("amount", amountWon)
                .param("basis", basis.name())
                .param("reason", reason)
                .param("before", beforeWon)
                .param("refunded", refundedWon)
                .update();
    }

    /** 정정하고 끝낸 환급에 정정한 금액을 이어받은 새 환급을 기록한다. */
    void succeededBy(List<Long> refundIds, long successorId) {
        jdbcClient.sql("UPDATE kasl.commerce_refund SET corrected_successor_id = :successor WHERE id IN (:ids)")
                .param("successor", successorId)
                .param("ids", refundIds)
                .update();
    }

    /** 종료된 정기 결제의 확인하지 않은 회차 주문인지. 제공하지 않을 회차이므로 결제한 금액을 반드시 돌려줘야 한다. */
    boolean pendingAfterEnd(long orderId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_order o
                                 JOIN kasl.commerce_subscription s ON s.id = o.subscription_id
                                WHERE o.id = :id AND o.status = 'PENDING' AND s.status = 'ENDED')
                """)
                .param("id", orderId)
                .query(Boolean.class)
                .single();
    }

    /** 자동으로 다시 요청하지 않게 한다. */
    void stopRetry(long refundId) {
        jdbcClient.sql("UPDATE kasl.commerce_refund SET next_check_at = NULL WHERE id = :id AND status = 'FAILED'")
                .param("id", refundId)
                .update();
    }

    /** 확인하거나 다시 요청할 때가 된 환급. */
    List<RefundRow> due(Instant now, int limit) {
        return jdbcClient.sql(SELECT + " WHERE r.next_check_at <= :now ORDER BY r.next_check_at, r.id LIMIT :limit")
                .param("now", Rows.timestamp(now))
                .param("limit", limit)
                .query(RefundRow::of)
                .list();
    }

    /** 끝났지만 주문에 반영하지 않은 환급. 실패할 때마다 간격을 두 배로 늘린다(최대 6시간). */
    List<Long> unapplied(Instant now, int limit) {
        return jdbcClient
                .sql("""
                        SELECT id FROM kasl.commerce_refund
                         WHERE status = 'SUCCEEDED' AND applied_at IS NULL
                           AND (followup_failed_at IS NULL OR followup_failed_at
                                + least(interval '6 hours', interval '1 minute' * power(2, least(followup_failures, 10))) <= :now)
                         ORDER BY id LIMIT :limit
                        """)
                .param("now", Rows.timestamp(now))
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /** 주문에 반영했다. */
    void markApplied(long refundId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund
                   SET applied_at = :now, followup_failures = 0, followup_failed_at = NULL, followup_error = NULL
                 WHERE id = :id
                """)
                .param("id", refundId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 주문에 반영하는 처리가 실패했음을 기록한다. */
    void recordFollowupFailure(long refundId, String error, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_refund
                   SET followup_failures = followup_failures + 1, followup_failed_at = :now, followup_error = :error
                 WHERE id = :id AND applied_at IS NULL
                """)
                .param("id", refundId)
                .param("error", error)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 관리자의 목록. */
    PageResponse<RefundDtos.AdminRefund> list(RefundDtos.RefundFilter filter, @Nullable String query,
            PageRequestParams page, LocalDate today) {
        String where = " WHERE " + switch (filter) {
            case ALL -> "TRUE";
            case IN_PROGRESS -> "r.status IN ('REQUESTED', 'UNKNOWN')";
            case FAILED -> "r.status = 'FAILED'";
            case FOLLOWUP -> "r.status = 'SUCCEEDED' AND r.applied_at IS NULL";
        } + " AND (CAST(:pattern AS text) IS NULL OR o.order_number ILIKE :pattern ESCAPE '\\')";
        String pattern = SearchPattern.contains(query)
                .orElse(null);
        long total = jdbcClient.sql(
                "SELECT count(*) FROM kasl.commerce_refund r JOIN kasl.commerce_order o ON o.id = r.order_id" + where)
                .param("pattern", pattern)
                .query(Long.class)
                .single();
        List<RefundDtos.AdminRefund> items = jdbcClient.sql(SELECT + where
                + " ORDER BY r.id DESC LIMIT :limit OFFSET :offset")
                .param("pattern", pattern)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(RefundRow::of)
                .list()
                .stream()
                .map(row -> row.toAdmin(today))
                .toList();
        return PageResponse.of(items, page, total);
    }

    /**
     * 관리자가 처리해야 하는 환급의 수. 주문의 점검 알림이 따로 알리는 결제의 취소는 {@code cancelFailed}에만 있다.
     *
     * @param cancelFailed
     *            취소해야 하는데 취소하지 못한 결제
     * @param refundFailed
     *            실패한 뒤 해결되지 않은 그 밖의 환급
     * @param followupFailed
     *            환급은 끝났지만 주문에 반영하지 못함
     * @param delayed
     *            결과를 한 시간 넘게 확인하지 못함
     * @param latestCancel
     *            취소하지 못한 결제 가운데 가장 늦은 것의 요청 시각
     */
    public record Pending(int cancelFailed, int refundFailed, int followupFailed, int delayed,
            @Nullable Instant latestCancel) {
    }

    /**
     * 관리자가 처리해야 하는 환급을 센다. 실패한 환급은 일부를 환급했어도 남은 금액이 있는 동안 센다. 취소하지 못한 결제는 환급 행이 여러 개여도 하나로 센다.
     */
    public Pending pending(Instant delayedBefore) {
        return jdbcClient
                .sql("""
                        WITH failed AS (
                            SELECT r.payment_id, r.requested_at,\s""" + FailedRefunds.CANCEL + " AS cancel, "
                        + FailedRefunds.OWED
                        + """
                                            AS owed
                                      FROM kasl.commerce_refund r JOIN kasl.commerce_payment p ON p.id = r.payment_id
                                      JOIN kasl.commerce_order o ON o.id = r.order_id
                                     WHERE r.status = 'FAILED')
                                SELECT (SELECT count(DISTINCT payment_id) FROM failed WHERE cancel AND owed > 0) AS cancel_failed,
                                       (SELECT count(*) FROM failed WHERE NOT cancel AND owed > 0) AS refund_failed,
                                       (SELECT max(requested_at) FROM failed WHERE cancel AND owed > 0) AS latest_cancel,
                                       (SELECT count(*) FROM kasl.commerce_refund
                                         WHERE status = 'SUCCEEDED' AND applied_at IS NULL AND followup_failures > 0) AS followup_failed,
                                       (SELECT count(*) FROM kasl.commerce_refund
                                         WHERE status IN ('REQUESTED', 'UNKNOWN') AND requested_at <= :before) AS delayed
                                """)
                .param("before", Rows.timestamp(delayedBefore))
                .query((result, rowNumber) -> new Pending(result.getInt("cancel_failed"), result.getInt(
                        "refund_failed"), result.getInt("followup_failed"), result.getInt("delayed"),
                        Rows
                                .optionalInstant(result, "latest_cancel")))
                .single();
    }
}
