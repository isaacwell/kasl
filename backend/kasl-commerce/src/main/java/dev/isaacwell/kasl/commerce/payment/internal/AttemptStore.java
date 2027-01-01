package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentHint;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.core.NotFoundException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 결제 시도의 저장과 조회. 상태를 변경하는 메소드는 주문 행과 결제 행을 차례로 잠근 트랜잭션에서 호출한다. 누적 환급액은 환급 테이블의 트리거가 변경하므로 여기에는 변경하는 메소드가 없다.
 */
public class AttemptStore {

    /** 업체에 같은 시도를 다시 조회하는 간격의 하한. 통지가 몰려도 조회가 늘어나지 않게 한다. */
    public static final Duration MIN_INTERVAL = Duration.ofSeconds(10);

    private static final Duration MAX_ACTIVE_INTERVAL = Duration.ofMinutes(30);

    private static final Duration MAX_LATE_INTERVAL = Duration.ofHours(6);

    private static final String REFERENCE_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final int REFERENCE_LENGTH = 24;

    private final SecureRandom random = new SecureRandom();

    private final JdbcClient jdbcClient;

    private final CommerceReplay replay;

    /**
     * @param jdbcClient
     *            DB
     * @param replay
     *            다시 적용 기록
     */
    public AttemptStore(JdbcClient jdbcClient, CommerceReplay replay) {
        this.jdbcClient = jdbcClient;
        this.replay = replay;
    }

    /**
     * 새 참조 번호로 시도를 만든다. 참조 번호가 DB에만 있으면 백업에서 복원할 때 업체의 결제를 찾을 수 없게 되므로 다시 적용 기록에 남긴다.
     *
     * @param orderId
     *            주문
     * @param origin
     *            결제를 시작한 방법
     * @param provider
     *            업체 구현의 이름
     * @param status
     *            처음 상태
     * @param amountWon
     *            금액
     * @param tokenHash
     *            연결 주소의 토큰의 해시. 서버가 시작하는 결제에는 없다
     * @param credentialId
     *            사용할 결제 수단
     * @param now
     *            지금
     * @param settlesBy
     *            대금이 새로 확정될 수 없게 되는 시각
     * @param nextCheckAt
     *            처음 조회할 시각
     * @return 시도의 번호
     */
    public long insert(long orderId, PaymentOrigin origin, String provider, AttemptStatus status, long amountWon,
            @Nullable String tokenHash, @Nullable Long credentialId, Instant now, Instant settlesBy,
            Instant nextCheckAt) {
        String reference = newReference();
        long id = insert(new NewAttempt(orderId, origin, provider, reference, status, amountWon, credentialId, now,
                settlesBy, nextCheckAt), tokenHash, null, null);
        if (replay.enabled()) {
            replay.payment(CommerceReplay.PAYMENT_OPEN, orderId, Map.of("orderNumber", orderNumber(orderId),
                    "attemptRef", reference, "provider", provider, "origin", origin.name(), "amount", amountWon,
                    "createdAt", now.toString(), "settlesBy", settlesBy.toString()));
        }
        return id;
    }

    /**
     * 정기 결제의 회차에 정해진 참조 번호로 시도를 만든다. 번호를 정기 결제의 값에서 다시 계산할 수 있으므로 다시 적용 기록에 남기지 않는다.
     *
     * @param restored
     *            복원한 뒤 업체에서 발견한 결제인지
     */
    long insertCycle(long orderId, String provider, AttemptStatus status, long amountWon, @Nullable Long credentialId,
            PaymentOperations.CycleAttempt cycle, boolean restored, Instant now, Instant settlesBy,
            Instant nextCheckAt) {
        return insert(new NewAttempt(orderId, PaymentOrigin.RECURRING, provider, cycle.reference(), status, amountWon,
                credentialId, now, settlesBy, nextCheckAt), null, cycle.number(), restored ? now : null);
    }

    /** 만들 시도. */
    private record NewAttempt(long orderId, PaymentOrigin origin, String provider, String reference,
            AttemptStatus status, long amountWon, @Nullable Long credentialId, Instant createdAt, Instant settlesBy,
            Instant nextCheckAt) {
    }

    private long insert(NewAttempt attempt, @Nullable String tokenHash, @Nullable Integer cycleAttemptNo,
            @Nullable Instant restoredAt) {
        return jdbcClient.sql("""
                INSERT INTO kasl.commerce_payment (order_id, origin, provider, attempt_ref, launch_token_hash, status,
                    amount, credential_id, created_at, settles_by, next_check_at, cycle_attempt_no, restored_at)
                VALUES (:order, :origin, :provider, :reference, :token, :status, :amount, :credential, :now, :settlesBy,
                    :nextCheck, :cycleAttempt, :restored) RETURNING id
                """)
                .param("order", attempt.orderId())
                .param("origin", attempt.origin()
                        .name())
                .param("provider", attempt.provider())
                .param("reference", attempt.reference())
                .param("token", tokenHash)
                .param("status", attempt.status()
                        .name())
                .param("amount", attempt.amountWon())
                .param("credential", attempt.credentialId())
                .param("now", Rows.timestamp(attempt.createdAt()))
                .param("settlesBy", Rows.timestamp(attempt.settlesBy()))
                .param("nextCheck", Rows.timestamp(attempt.nextCheckAt()))
                .param("cycleAttempt", cycleAttemptNo)
                .param("restored", Rows.timestamp(restoredAt))
                .query(Long.class)
                .single();
    }

    private String orderNumber(long orderId) {
        return jdbcClient.sql("SELECT order_number FROM kasl.commerce_order WHERE id = :id")
                .param("id", orderId)
                .query(String.class)
                .single();
    }

    /**
     * 백업 뒤에 만든 시도를 복원한 DB에 다시 추가하고 바로 조회하게 한다. 그 주문에 이미 확인하는 중이거나 결제된 시도가 있으면 {@code READY}로 추가한다: 조회해서 결제가 발견되면 자동으로
     * 취소된다.
     *
     * @param orderNumber
     *            기록할 때의 주문 번호. 복원한 뒤 같은 id를 받은 다른 주문에 추가하지 않게 확인한다
     * @return 추가했는지. 주문이 없거나 다르거나 금액이 다르거나 이미 있는 시도이면 거짓이다
     */
    public boolean insertForReplay(long orderId, String orderNumber, PaymentOrigin origin, String provider,
            String reference, long amountWon, Instant createdAt, Instant settlesBy, Instant now) {
        boolean sameOrder = jdbcClient
                .sql("SELECT id FROM kasl.commerce_order WHERE id = :id AND order_number = :number AND total_amount = :amount FOR UPDATE")
                .param("id", orderId)
                .param("number", orderNumber)
                .param("amount", amountWon)
                .query(Rows::id)
                .optional()
                .isPresent();
        if (!sameOrder || findByReference(reference).isPresent()) {
            return false;
        }
        boolean live = lockOfOrder(orderId).stream()
                .anyMatch(attempt -> attempt.status()
                        .checking() || attempt.status() == AttemptStatus.PAID);
        insert(new NewAttempt(orderId, origin, provider, reference, live ? AttemptStatus.READY : AttemptStatus.UNKNOWN,
                amountWon, null, createdAt, settlesBy, now), null, null, null);
        return true;
    }

    /** 번호로 조회한다. */
    public Optional<Attempt> find(long paymentId) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_payment WHERE id = :id")
                .param("id", paymentId)
                .query(Attempt::of)
                .optional();
    }

    /** 참조 번호로 조회한다. */
    public Optional<Attempt> findByReference(String reference) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_payment WHERE attempt_ref = :reference")
                .param("reference", reference)
                .query(Attempt::of)
                .optional();
    }

    private String newReference() {
        StringBuilder reference = new StringBuilder(REFERENCE_LENGTH);
        for (int i = 0; i < REFERENCE_LENGTH; i++) {
            reference.append(REFERENCE_LETTERS.charAt(random.nextInt(REFERENCE_LETTERS.length())));
        }
        return reference.toString();
    }

    /** 번호로 조회한다. */
    public Attempt require(long paymentId) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_payment WHERE id = :id")
                .param("id", paymentId)
                .query(Attempt::of)
                .optional()
                .orElseThrow(NotFoundException::new);
    }

    /** 연결 주소의 토큰으로 조회한다. */
    public Optional<Attempt> findByToken(String tokenHash) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_payment WHERE launch_token_hash = :token")
                .param("token", tokenHash)
                .query(Attempt::of)
                .optional();
    }

    /** 주문의 시도. 만든 순서다. 잠그지 않는다. */
    public List<Attempt> ofOrder(long orderId) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_payment WHERE order_id = :order ORDER BY id")
                .param("order", orderId)
                .query(Attempt::of)
                .list();
    }

    /** 주문의 시도를 모두 잠그고 조회한다. 주문 행을 먼저 잠근다. */
    public List<Attempt> lockOfOrder(long orderId) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_payment WHERE order_id = :order ORDER BY id FOR UPDATE")
                .param("order", orderId)
                .query(Attempt::of)
                .list();
    }

    /** 주문의 시도를 모두 잠그고 그 가운데 하나를 돌려준다. */
    public Attempt lock(long orderId, long paymentId) {
        return lockOfOrder(orderId).stream()
                .filter(attempt -> attempt.id() == paymentId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
    }

    /** 이미 확인된 다른 결제가 이 업체의 결제 번호를 사용하는지. 확인되지 않은 번호는 복귀 요청이 보낸 값이라 근거가 되지 않는다. */
    public boolean usedByOther(Attempt attempt, String providerPaymentId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_payment
                                WHERE provider = :provider AND provider_payment_id = :providerId AND id <> :id
                                  AND (status = 'PAID' OR captured_amount IS NOT NULL))
                """)
                .param("provider", attempt.provider())
                .param("providerId", providerPaymentId)
                .param("id", attempt.id())
                .query(Boolean.class)
                .single();
    }

    /**
     * 통지가 가리키는 시도를 바로 조회하게 한다. 다른 행을 잠그지 않는다. 확인하지 않은 업체 번호는 여러 시도에 있을 수 있어 모두 조회한다.
     *
     * @return 일치하는 시도
     */
    public List<Long> requestCheck(String provider, PaymentHint hint, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET next_check_at = :now
                 WHERE provider = :provider AND (attempt_ref = :reference OR provider_payment_id = :providerId)
                RETURNING id
                """)
                .param("now", Rows.timestamp(now))
                .param("provider", provider)
                .param("reference", hint.attemptRef())
                .param("providerId", hint.providerPaymentId())
                .query(Rows::id)
                .list();
    }

    /** 조회할 때가 된 시도. */
    public List<Long> due(Instant now, int limit) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.commerce_payment WHERE next_check_at <= :now ORDER BY next_check_at, id LIMIT :limit
                """)
                .param("now", Rows.timestamp(now))
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /**
     * 조회를 시작한다고 기록한다. 마지막 조회에서 {@link #MIN_INTERVAL}이 지나지 않았으면 시작하지 않고, 그 시각에 조회하도록 예약한다.
     *
     * @return 조회해도 되는지
     */
    public boolean startCheck(long paymentId, Instant now) {
        boolean started = jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET last_checked_at = :now, check_count = check_count + 1
                 WHERE id = :id AND (last_checked_at IS NULL OR last_checked_at <= :before)
                """)
                .param("id", paymentId)
                .param("now", Rows.timestamp(now))
                .param("before", Rows.timestamp(now.minus(MIN_INTERVAL)))
                .update() > 0;
        if (!started) {
            jdbcClient.sql("""
                    UPDATE kasl.commerce_payment
                       SET next_check_at = greatest(next_check_at, last_checked_at + interval '10 seconds')
                     WHERE id = :id AND next_check_at IS NOT NULL
                    """)
                    .param("id", paymentId)
                    .update();
        }
        return started;
    }

    /**
     * 다음에 조회할 시각을 정한다. 조회할 때마다 간격을 두 배로 늘리고, 대금이 새로 확정될 수 없게 되는 시각에는 반드시 한 번 조회한다.
     */
    public void scheduleNext(Attempt attempt, Instant now) {
        jdbcClient.sql("UPDATE kasl.commerce_payment SET next_check_at = :next WHERE id = :id")
                .param("id", attempt.id())
                .param("next", Rows.timestamp(nextCheck(attempt, now)))
                .update();
    }

    static Instant nextCheck(Attempt attempt, Instant now) {
        long minutes = 1L << Math.min(attempt.checkCount(), 10);
        if (now.isBefore(attempt.settlesBy())) {
            Instant next = now.plus(min(Duration.ofMinutes(minutes), MAX_ACTIVE_INTERVAL));
            return next.isBefore(attempt.settlesBy()) ? next : attempt.settlesBy();
        }
        return now.plus(min(Duration.ofMinutes(minutes), MAX_LATE_INTERVAL));
    }

    private static Duration min(Duration first, Duration second) {
        return first.compareTo(second) <= 0 ? first : second;
    }

    /** 결제창을 연 때부터 다시 대금이 확정될 수 있는 시간을 계산한다. */
    public void extendWindow(long paymentId, Instant settlesBy, Instant nextCheckAt) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment
                   SET settles_by = greatest(settles_by, :settlesBy), next_check_at = :nextCheck
                 WHERE id = :id AND status = 'READY'
                """)
                .param("id", paymentId)
                .param("settlesBy", Rows.timestamp(settlesBy))
                .param("nextCheck", Rows.timestamp(nextCheckAt))
                .update();
    }

    /** 복귀 요청에서 읽은 업체의 결제 번호를 저장한다. 이미 확인된 결제의 번호는 변경하지 않는다. */
    public void rememberProviderId(long paymentId, String providerPaymentId) {
        setProviderId(paymentId, providerPaymentId);
        Attempt attempt = require(paymentId);
        if (replay.enabled() && providerPaymentId.equals(attempt.providerPaymentId())) {
            replay.payment(CommerceReplay.PAYMENT_CONFIRM, attempt.orderId(), Map.of("attemptRef", attempt.reference(),
                    "providerPaymentId", providerPaymentId));
        }
    }

    private void setProviderId(long paymentId, String providerPaymentId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET provider_payment_id = :providerId
                 WHERE id = :id AND status <> 'PAID' AND captured_amount IS NULL
                """)
                .param("id", paymentId)
                .param("providerId", providerPaymentId)
                .update();
    }

    /**
     * 백업 뒤에 저장한 업체의 결제 번호를 복원한 DB에 다시 저장한다.
     *
     * @return 저장했는지. 시도가 없거나 이미 번호가 있거나 확인된 결제이면 거짓이다
     */
    public boolean rememberForReplay(String reference, String providerPaymentId) {
        Attempt attempt = findByReference(reference).orElse(null);
        if (attempt == null || attempt.providerPaymentId() != null || attempt.status() == AttemptStatus.PAID || attempt
                .capturedWon() != null) {
            return false;
        }
        setProviderId(attempt.id(), providerPaymentId);
        return true;
    }

    /** 다른 결제의 번호로 밝혀진 값을 지운다. */
    public void forgetProviderId(long paymentId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET provider_payment_id = NULL
                 WHERE id = :id AND status <> 'PAID' AND captured_amount IS NULL
                """)
                .param("id", paymentId)
                .update();
    }

    /** 결과를 확인하는 상태({@code CONFIRMING}이나 {@code UNKNOWN})로 변경한다. */
    public void markChecking(long paymentId, AttemptStatus status, Instant now, Instant nextCheckAt) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment
                   SET status = :status, confirm_started_at = coalesce(confirm_started_at, :now),
                       next_check_at = :nextCheck, failure_category = NULL, failure_code = NULL, failure_text = NULL
                 WHERE id = :id
                """)
                .param("id", paymentId)
                .param("status", status.name())
                .param("now", Rows.timestamp(now))
                .param("nextCheck", Rows.timestamp(nextCheckAt))
                .update();
    }

    /**
     * 서버가 시작하는 결제를 업체에 요청하기 직전에 표시한다. 한 번만 성공하므로 같은 시도를 두 번 요청하지 않는다.
     *
     * @return 요청해도 되는지
     */
    public boolean startCharge(long paymentId, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET confirm_started_at = :now
                 WHERE id = :id AND status = 'CONFIRMING' AND confirm_started_at IS NULL
                """)
                .param("id", paymentId)
                .param("now", Rows.timestamp(now))
                .update() > 0;
    }

    /** 결제되지 않았다고 기록한다. 업체에는 대금이 확정될 수 없게 될 때까지 계속 조회한다. */
    public void markFailed(long paymentId, PaymentFailureCategory category, @Nullable String code,
            @Nullable String text) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment
                   SET status = 'FAILED', failure_category = :category, failure_code = :code, failure_text = :text
                 WHERE id = :id
                """)
                .param("id", paymentId)
                .param("category", category.name())
                .param("code", code)
                .param("text", text)
                .update();
    }

    /** 업체에 결제가 없음을 확인하고 닫는다. 더 조회하지 않는다. */
    public void close(long paymentId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET closed_at = coalesce(closed_at, :now), next_check_at = NULL
                 WHERE id = :id
                """)
                .param("id", paymentId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 이 주문의 결제로 인정한다. */
    public void markPaid(long paymentId, PaymentReport report, Instant now) {
        recordCapture(paymentId, "PAID", report, now);
    }

    /** 대금을 받은 때. 업체가 승인한 때이고, 알려 주지 않았으면 결제 시도를 만든 때다. */
    public Instant paidAt(long paymentId) {
        return jdbcClient
                .sql("SELECT coalesce(approved_at, created_at) AS paid_at FROM kasl.commerce_payment WHERE id = :id")
                .param("id", paymentId)
                .query((result, rowNumber) -> Rows.instant(result, "paid_at"))
                .single();
    }

    /** 카드로 결제했는지. 업체가 결제 수단을 알려 주지 않았으면 거짓이다. */
    public boolean paidByCard(long paymentId) {
        return jdbcClient.sql("SELECT coalesce(method_kind = 'CARD', false) FROM kasl.commerce_payment WHERE id = :id")
                .param("id", paymentId)
                .query(Boolean.class)
                .single();
    }

    /** 승인되었지만 이 주문의 결제로 인정하지 않는다. 상태는 결제되지 않은 것으로 두고 승인된 금액만 기록한다. */
    public void markRejected(Attempt attempt, String code, PaymentReport report, Instant now) {
        AttemptStatus status = attempt.status() == AttemptStatus.EXPIRED ? AttemptStatus.EXPIRED : AttemptStatus.FAILED;
        recordCapture(attempt.id(), status.name(), report, now);
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment SET failure_category = 'OTHER', failure_code = :code WHERE id = :id
                """)
                .param("id", attempt.id())
                .param("code", code)
                .update();
    }

    private void recordCapture(long paymentId, String status, PaymentReport report, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment
                   SET status = :status, captured_amount = :captured, next_check_at = NULL,
                       provider_payment_id = coalesce(:providerId, provider_payment_id), method_kind = :method,
                       installment_months = :installment, approved_at = :approvedAt, approval_number = :approvalNumber,
                       partially_refundable = :partial, failure_category = NULL, failure_code = NULL,
                       failure_text = NULL, closed_at = NULL
                 WHERE id = :id
                """)
                .param("id", paymentId)
                .param("status", status)
                .param("captured", report.paidWon())
                .param("providerId", report.providerPaymentId()
                        .orElse(null))
                .param("method", report.methodKind()
                        .map(Enum::name)
                        .orElse(null))
                .param("installment", report.installmentMonths()
                        .orElse(null))
                .param("approvedAt", Rows.timestamp(report.approvedAt()
                        .orElse(now)))
                .param("approvalNumber", report.approvalNumber()
                        .orElse(null))
                .param("partial", report.partiallyRefundable()
                        .orElse(null))
                .update();
    }

    /** 확인된 결제를 더 조회하지 않는다(통지로 등록된 조회를 마쳤다). */
    public void clearCheck(long paymentId) {
        jdbcClient.sql("UPDATE kasl.commerce_payment SET next_check_at = NULL WHERE id = :id")
                .param("id", paymentId)
                .update();
    }

    /** 대금이 확정될 수 있는 시간이 지난 지 오래되었는데 업체의 조회로 결과를 확인하지 못한 시도의 수. */
    public int unconfirmed(Instant before) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_payment
                 WHERE next_check_at IS NOT NULL AND closed_at IS NULL AND settles_by <= :before
                """)
                .param("before", Rows.timestamp(before))
                .query(Integer.class)
                .single();
    }
}
