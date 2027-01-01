package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.db.SqlFragment;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 결제 수단의 저장과 조회. 식별값은 암호화한 값만 다룬다.
 */
class CredentialStore {

    /** 업체가 식별값을 발급했는지 알 수 없는 등록의 {@code failure_code}. */
    static final String UNKNOWN_RESULT = "unknown-result";

    /** 업체의 응답이 요청한 등록과 다른 등록의 {@code failure_code}. */
    static final String MISMATCH = "mismatch";

    /** 구매자가 금액 변경에 대한 응답을 변경해 닫은 등록의 {@code failure_code}. 등록에 실패한 것이 아니다. */
    static final String REPLACED = "replaced";

    private static final String SELECT = "SELECT * FROM kasl.commerce_payment_credential";

    private final JdbcClient jdbcClient;

    CredentialStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 등록을 시작한다. 주소의 토큰은 해시만 저장한다. */
    long insert(String provider, long orderId, @Nullable Long subscriptionId, String enrollRef, String tokenHash,
            Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.commerce_payment_credential (provider, owner_order_id, subscription_id, enroll_ref,
                    launch_token_hash, status, created_at)
                VALUES (:provider, :order, :subscription, :ref, :token, 'PENDING', :now) RETURNING id
                """)
                .param("provider", provider)
                .param("order", orderId)
                .param("subscription", subscriptionId)
                .param("ref", enrollRef)
                .param("token", tokenHash)
                .param("now", Rows.timestamp(now))
                .query(Rows::id)
                .single();
    }

    Optional<Credential> findByToken(String tokenHash) {
        return jdbcClient.sql(SELECT + " WHERE launch_token_hash = :token")
                .param("token", tokenHash)
                .query(CredentialStore::row)
                .optional();
    }

    Optional<Credential> find(long credentialId) {
        return jdbcClient.sql(SELECT + " WHERE id = :id")
                .param("id", credentialId)
                .query(CredentialStore::row)
                .optional();
    }

    Credential lock(long credentialId) {
        return jdbcClient.sql(SELECT + " WHERE id = :id FOR UPDATE")
                .param("id", credentialId)
                .query(CredentialStore::row)
                .single();
    }

    /** 첫 주문에 등록했고 아직 정기 결제에 연결하지 않은, 사용할 수 있는 결제 수단. */
    Optional<Credential> findUnlinked(long orderId) {
        return jdbcClient.sql(SELECT + """
                 WHERE owner_order_id = :order AND subscription_id IS NULL AND status = 'ACTIVE'
                   AND revoke_requested_at IS NULL
                """)
                .param("order", orderId)
                .query(CredentialStore::row)
                .optional();
    }

    /**
     * 등록한 식별값을 저장한다.
     *
     * @param discard
     *            사용하지 않고 폐기할 값인지. 업체에는 남아 있으므로 저장해야 폐기를 요청할 수 있다
     */
    void activate(long credentialId, String sealed, @Nullable String label, boolean discard, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential
                   SET status = 'ACTIVE', sealed_value = :sealed, display_label = :label, activated_at = :now,
                       failure_category = NULL, failure_code = NULL, failure_text = NULL,
                       revoke_requested_at = :revoke
                 WHERE id = :id
                """)
                .param("id", credentialId)
                .param("sealed", sealed)
                .param("label", label)
                .param("now", Rows.timestamp(now))
                .param("revoke", Rows.timestamp(discard ? now : null))
                .update();
    }

    void link(long credentialId, long subscriptionId) {
        jdbcClient.sql("UPDATE kasl.commerce_payment_credential SET subscription_id = :subscription WHERE id = :id")
                .param("id", credentialId)
                .param("subscription", subscriptionId)
                .update();
    }

    /**
     * 식별값의 발급을 요청할 권한을 얻는다. 같은 등록의 복귀가 동시에 도착해도 하나만 얻는다. 요청하던 앱이 종료되어 끝나지 않은 등록은 다시 돌아온 요청이 이어받는다.
     *
     * @param stalled
     *            이 시각까지 시작하고 끝나지 않은 요청은 중단된 것으로 본다
     */
    boolean claim(long credentialId, Instant now, Instant stalled) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential SET status = 'COMPLETING', completing_at = :now
                 WHERE id = :id AND (status = 'PENDING' OR (status = 'COMPLETING' AND completing_at <= :stalled))
                """)
                .param("id", credentialId)
                .param("now", Rows.timestamp(now))
                .param("stalled", Rows.timestamp(stalled))
                .update() > 0;
    }

    /** 발급을 요청한 뒤 끝나지 않은 등록. */
    List<Credential> findStalled(Instant before, int limit) {
        return jdbcClient
                .sql(SELECT + " WHERE status = 'COMPLETING' AND completing_at <= :before ORDER BY id LIMIT :limit")
                .param("before", Rows.timestamp(before))
                .param("limit", limit)
                .query(CredentialStore::row)
                .list();
    }

    /** 업체에 발급을 요청하지 않은 등록을 닫는다. 다른 요청이 발급을 요청하는 중이면 그 결과를 따르므로 변경하지 않는다. */
    void closeWaiting(long credentialId, PaymentFailureCategory category, @Nullable String code,
            @Nullable String text) {
        fail(credentialId, "PENDING", category, code, text);
    }

    /** 등록하지 못했음을 기록한다. 이미 끝난 등록은 변경하지 않는다. */
    boolean markFailed(long credentialId, PaymentFailureCategory category, @Nullable String code,
            @Nullable String text) {
        return fail(credentialId, "PENDING,COMPLETING", category, code, text);
    }

    private boolean fail(long credentialId, String from, PaymentFailureCategory category, @Nullable String code,
            @Nullable String text) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential
                   SET status = 'FAILED', failure_category = :category, failure_code = :code, failure_text = :text
                 WHERE id = :id AND status = ANY (string_to_array(:from, ','))
                """)
                .param("id", credentialId)
                .param("from", from)
                .param("category", category.name())
                .param("code", code)
                .param("text", text)
                .update() > 0;
    }

    /** 등록한 결제 수단으로 결제하지 않은 이유를 구매자에게 표시할 수 있게 기록한다. */
    void recordRefusal(long credentialId, String code, @Nullable String text) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential
                   SET failure_category = 'OTHER', failure_code = :code, failure_text = :text WHERE id = :id
                """)
                .param("id", credentialId)
                .param("code", code)
                .param("text", text)
                .update();
    }

    /** 폐기를 요청한다. 이 뒤로는 결제에 사용하지 않는다. */
    void requestRevoke(long credentialId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential SET revoke_requested_at = :now
                 WHERE id = :id AND status = 'ACTIVE' AND revoke_requested_at IS NULL
                """)
                .param("id", credentialId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 폐기했음을 기록하고 값과 표시용 이름을 비운다. */
    void markRevoked(long credentialId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential
                   SET status = 'REVOKED', revoked_at = :now, sealed_value = NULL, display_label = NULL
                 WHERE id = :id AND status = 'ACTIVE'
                """)
                .param("id", credentialId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 폐기하지 못한 횟수를 늘리고 그 횟수를 돌려준다. */
    int recordRevokeFailure(long credentialId) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential SET revoke_failures = revoke_failures + 1
                 WHERE id = :id AND status = 'ACTIVE' RETURNING revoke_failures
                """)
                .param("id", credentialId)
                .query(Integer.class)
                .optional()
                .orElse(0);
    }

    /** 폐기를 요청했지만 아직 폐기하지 못한 결제 수단. 적게 실패한 것이 먼저다. */
    List<Long> findRevokable(int limit) {
        return ids(SqlFragment.of("""
                SELECT id FROM kasl.commerce_payment_credential
                 WHERE status = 'ACTIVE' AND revoke_requested_at IS NOT NULL ORDER BY revoke_failures, id LIMIT :limit
                """), limit);
    }

    /** 폐기해야 하는 결제 수단에 폐기를 요청한다: 종료되고 진행 중인 결제와 환급이 없는 정기 결제의 것. */
    int requestRevokeOfEnded(Instant now) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.commerce_payment_credential c SET revoke_requested_at = :now
                          FROM kasl.commerce_subscription s
                         WHERE s.id = c.subscription_id AND s.status = 'ENDED' AND c.status = 'ACTIVE'
                           AND c.revoke_requested_at IS NULL
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_order o JOIN kasl.commerce_refund r ON r.order_id = o.id
                                            WHERE o.subscription_id = s.id AND r.status IN ('REQUESTED', 'UNKNOWN'))
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_order o JOIN kasl.commerce_payment p ON p.order_id = o.id
                                            WHERE o.subscription_id = s.id AND p.status IN ('CONFIRMING', 'UNKNOWN'))
                        """)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 폐기해야 하는 결제 수단에 폐기를 요청한다: 등록했지만 첫 주문의 결제가 진행되지 않는 것. */
    int requestRevokeOfUnused(Instant now, Instant before) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.commerce_payment_credential c SET revoke_requested_at = :now
                          FROM kasl.commerce_order o
                         WHERE o.id = c.owner_order_id AND c.subscription_id IS NULL AND c.status = 'ACTIVE'
                           AND c.revoke_requested_at IS NULL
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                            WHERE p.order_id = o.id AND p.status IN ('CONFIRMING', 'UNKNOWN', 'PAID'))
                           AND (o.status <> 'PENDING' OR c.activated_at <= :before
                                OR EXISTS (SELECT 1 FROM kasl.commerce_payment p
                                            WHERE p.credential_id = c.id AND p.status IN ('FAILED', 'EXPIRED')))
                        """)
                .param("now", Rows.timestamp(now))
                .param("before", Rows.timestamp(before))
                .update();
    }

    /** 돌아오지 않은 등록을 닫는다. */
    void expirePending(Instant before) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential SET status = 'FAILED', failure_category = 'WINDOW_EXPIRED'
                 WHERE status = 'PENDING' AND created_at <= :before
                """)
                .param("before", Rows.timestamp(before))
                .update();
    }

    /** 첫 주문이 무효가 되었거나 정기 결제가 종료되어 더 진행하지 않는 등록을 닫는다. 업체에 발급을 요청하는 중이면 발급받은 값을 폐기할 수 있게 그대로 둔다. */
    void closePending(long orderId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential SET status = 'FAILED', failure_category = 'OTHER'
                 WHERE owner_order_id = :order AND status = 'PENDING'
                """)
                .param("order", orderId)
                .update();
    }

    /** 첫 주문에 등록한 결제 수단 전체에 폐기를 요청한다. */
    void requestRevokeOfOrder(long orderId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_payment_credential SET revoke_requested_at = :now
                 WHERE owner_order_id = :order AND status = 'ACTIVE' AND revoke_requested_at IS NULL
                """)
                .param("order", orderId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 구매자에게 표시할, 첫 주문의 마지막 등록이 끝난 이유. */
    Optional<EnrollmentResults.Failure> lastFailure(long orderId) {
        return jdbcClient.sql("""
                SELECT failure_category, failure_code, failure_text FROM kasl.commerce_payment_credential
                 WHERE owner_order_id = :order AND subscription_id IS NULL ORDER BY id DESC LIMIT 1
                """)
                .param("order", orderId)
                .query((result, rowNumber) -> new EnrollmentResults.Failure(Rows.optionalEnum(result,
                        "failure_category", PaymentFailureCategory.class), result.getString("failure_code"),
                        result
                                .getString("failure_text")))
                .optional()
                .filter(failure -> failure.category() != null);
    }

    /** 시작한 정기 결제에 마지막으로 등록하려던 결제 수단이 등록되지 않은 이유. 구매자가 응답을 변경해 닫은 등록이거나, 그 등록을 시작한 뒤에 다른 창에서 등록했으면 비어 있다. */
    Optional<PaymentFailureCategory> lastReplacementFailure(long subscriptionId) {
        return jdbcClient.sql("""
                SELECT c.failure_category FROM kasl.commerce_payment_credential c
                 WHERE c.id = (SELECT max(id) FROM kasl.commerce_payment_credential WHERE subscription_id = :id)
                   AND c.status = 'FAILED' AND c.failure_category IS NOT NULL
                   AND c.failure_code IS DISTINCT FROM :replaced
                   AND NOT EXISTS (SELECT 1 FROM kasl.commerce_payment_credential later
                                    WHERE later.subscription_id = :id AND later.activated_at >= c.created_at)
                """)
                .param("id", subscriptionId)
                .param("replaced", REPLACED)
                .query((result, rowNumber) -> PaymentFailureCategory.valueOf(result.getString(1)))
                .optional();
    }

    boolean revokeFailed(long subscriptionId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.commerce_payment_credential
                                WHERE subscription_id = :id AND status = 'ACTIVE' AND revoke_failures > 0)
                """)
                .param("id", subscriptionId)
                .query(Boolean.class)
                .single();
    }

    int countRevokeFailed() {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_payment_credential WHERE status = 'ACTIVE' AND revoke_failures > 0
                """)
                .query(Integer.class)
                .single();
    }

    /** 발급되었는지 알 수 없는 등록 가운데 최근 것의 수. */
    int countUnknownEnrollments(Instant since) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_payment_credential
                 WHERE status = 'FAILED' AND failure_code = :code AND created_at >= :since
                """)
                .param("code", UNKNOWN_RESULT)
                .param("since", Rows.timestamp(since))
                .query(Integer.class)
                .single();
    }

    private List<Long> ids(SqlFragment sql, int limit) {
        return jdbcClient.sql(sql.sql())
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    private static Credential row(ResultSet result, int rowNumber) throws SQLException {
        return new Credential(result.getLong("id"), result.getString("provider"), result.getLong("owner_order_id"), Rows
                .optionalLong(result, "subscription_id"), result.getString("enroll_ref"),
                Credential.Status.valueOf(
                        result.getString("status")),
                result.getString("sealed_value"), result.getString("display_label"), Rows.instant(result,
                        "created_at"),
                Rows.optionalInstant(result, "revoke_requested_at"));
    }
}
