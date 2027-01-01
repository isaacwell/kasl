package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 금액 변경의 예고와 정기 결제마다의 동의. 동의 행은 정기 결제의 행을 잠근 트랜잭션에서만 변경한다.
 */
class PriceConsentStore {

    private static final String SELECT = """
            SELECT c.*, p.kind, p.no_consent_action, p.reason
              FROM kasl.commerce_price_change_consent c JOIN kasl.commerce_price_change p ON p.id = c.price_change_id
            """;

    private static final String CHANGES = """
            SELECT p.*, count(c.id) AS targets,
                   count(c.id) FILTER (WHERE c.status = 'CONSENTED') AS consented,
                   count(c.id) FILTER (WHERE c.status = 'DECLINED') AS declined,
                   count(c.id) FILTER (WHERE c.status = 'PENDING') AS pending,
                   count(c.id) FILTER (WHERE c.status = 'LAPSED') AS lapsed
              FROM kasl.commerce_price_change p
              LEFT JOIN kasl.commerce_price_change_consent c ON c.price_change_id = p.id
             WHERE p.kind = 'ANNOUNCED'
            """;

    private final JdbcClient jdbcClient;

    PriceConsentStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    long insertChange(boolean introEnd, long newWon, LocalDate effectiveOn, NoConsentAction withoutConsent,
            @Nullable String siteItemReference, @Nullable String reason, @Nullable String announcedBy, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.commerce_price_change (kind, new_amount, effective_on, no_consent_action,
                    site_item_reference, reason, announced_by, announced_at)
                VALUES (:kind, :amount, :effective, :action, :item, :reason, :by, :now) RETURNING id
                """)
                .param("kind", introEnd ? "INTRO_END" : "ANNOUNCED")
                .param("amount", newWon)
                .param("effective", effectiveOn)
                .param("action", withoutConsent.name())
                .param("item", siteItemReference)
                .param("reason", reason)
                .param("by", announcedBy)
                .param("now", Rows.timestamp(now))
                .query(Rows::id)
                .single();
    }

    /** 정기 결제 하나에 적용할 변경을 추가한다. 새 금액은 예고의 금액을 그대로 복사한다. 인하이거나 같은 금액이면 동의가 필요하지 않다. */
    void insertConsent(long priceChangeId, long subscriptionId, int cycleNo, LocalDate appliesOn, long oldWon) {
        jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_price_change_consent (price_change_id, subscription_id, applies_cycle_no,
                            applies_on, old_amount, new_amount, status)
                        SELECT p.id, :subscription, :cycle, :on, :old, p.new_amount,
                               CASE WHEN p.new_amount > :old THEN 'PENDING' ELSE 'NOT_REQUIRED' END
                          FROM kasl.commerce_price_change p WHERE p.id = :change
                        """)
                .param("change", priceChangeId)
                .param("subscription", subscriptionId)
                .param("cycle", cycleNo)
                .param("on", appliesOn)
                .param("old", oldWon)
                .update();
    }

    /** 그 회차에 적용할 변경. */
    Optional<PriceConsent> ofCycle(long subscriptionId, int cycleNo) {
        return jdbcClient.sql(SELECT + " WHERE c.subscription_id = :subscription AND c.applies_cycle_no = :cycle")
                .param("subscription", subscriptionId)
                .param("cycle", cycleNo)
                .query(PriceConsentStore::row)
                .optional();
    }

    /** 그 회차 뒤에 적용할 변경. 적용하는 순서다. */
    List<PriceConsent> after(long subscriptionId, int cycleNo) {
        return jdbcClient.sql(SELECT + """
                 WHERE c.subscription_id = :subscription AND c.applies_cycle_no > :cycle ORDER BY c.applies_cycle_no
                """)
                .param("subscription", subscriptionId)
                .param("cycle", cycleNo)
                .query(PriceConsentStore::row)
                .list();
    }

    List<PriceConsent> all(long subscriptionId) {
        return after(subscriptionId, 0);
    }

    Optional<PriceConsent> findByCredential(long credentialId) {
        return jdbcClient.sql(SELECT + " WHERE c.credential_id = :credential")
                .param("credential", credentialId)
                .query(PriceConsentStore::row)
                .optional();
    }

    /** 구매자가 확인한 문구를 기록한다. 결제 수단을 다시 등록해야 하면 등록을 마칠 때까지 동의한 것이 아니다. */
    void recordEvidence(long consentId, ConsentText text, Locale locale, @Nullable Long credentialId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_price_change_consent
                   SET status = 'PENDING', responded_at = NULL, message_key = :key, text_hash = :hash, locale = :locale,
                       credential_id = :credential
                 WHERE id = :id AND status IN ('PENDING', 'DECLINED')
                """)
                .param("id", consentId)
                .param("key", text.messageKey())
                .param("hash", text.hash())
                .param("locale", locale.toLanguageTag())
                .param("credential", credentialId)
                .update();
    }

    /** 동의한 것으로 변경한다. 이 뒤로는 변경할 수 없다. */
    void markConsented(long consentId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_price_change_consent SET status = 'CONSENTED', responded_at = :now
                 WHERE id = :id AND status = 'PENDING'
                """)
                .param("id", consentId)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 동의하지 않은 것으로 변경한다. 진행 중인 다시 등록과의 연결을 끊어, 등록을 마쳐도 동의로 처리하지 않는다. */
    void markDeclined(long consentId, String messageKey, String textHash, String locale, Instant now) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_price_change_consent
                           SET status = 'DECLINED', responded_at = :now, message_key = :key, text_hash = :hash, locale = :locale,
                               credential_id = NULL
                         WHERE id = :id AND status IN ('PENDING', 'DECLINED')
                        """)
                .param("id", consentId)
                .param("key", messageKey)
                .param("hash", textHash)
                .param("locale", locale)
                .param("now", Rows.timestamp(now))
                .update();
    }

    /** 첫 주문의 번호가 같은 정기 결제의, 응답을 기다리는 변경. 백업에서 복원하면 id를 다른 변경이 다시 받을 수 있다. */
    Optional<PriceConsent> findPending(long consentId, String orderNumber) {
        return jdbcClient.sql(SELECT + """
                  JOIN kasl.commerce_subscription s ON s.id = c.subscription_id
                  JOIN kasl.commerce_order o ON o.id = s.first_order_id
                 WHERE c.id = :id AND o.order_number = :number AND c.status = 'PENDING'
                """)
                .param("id", consentId)
                .param("number", orderNumber)
                .query(PriceConsentStore::row)
                .optional();
    }

    /** 응답 없이 그 회차를 처리했다. 동의하지 않는다고 한 응답은 그대로 둔다. */
    void lapse(long consentId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_price_change_consent SET status = 'LAPSED'
                 WHERE id = :id AND status = 'PENDING'
                """)
                .param("id", consentId)
                .update();
    }

    /** 응답하지 않은 인상을 뒤의 회차로 옮긴다. 확인한 문구의 날짜가 달라지므로 그 기록을 비운다. */
    void postpone(long consentId, int cycleNo, LocalDate appliesOn) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_price_change_consent
                           SET postponed_from = coalesce(postponed_from, applies_on), applies_cycle_no = :cycle, applies_on = :on,
                               message_key = NULL, text_hash = NULL, locale = NULL, credential_id = NULL
                         WHERE id = :id AND status = 'PENDING'
                        """)
                .param("id", consentId)
                .param("cycle", cycleNo)
                .param("on", appliesOn)
                .update();
    }

    /** 적용할 날짜를 변경한다. 응답을 기다리는 변경이 확인한 문구의 기록은 날짜가 달라지므로 비운다. */
    void moveDates(long consentId, LocalDate appliesOn, @Nullable LocalDate postponedFrom) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_price_change_consent
                           SET applies_on = :on, postponed_from = CAST(:from AS date),
                               message_key = CASE WHEN status = 'PENDING' THEN NULL ELSE message_key END,
                               text_hash = CASE WHEN status = 'PENDING' THEN NULL ELSE text_hash END,
                               locale = CASE WHEN status = 'PENDING' THEN NULL ELSE locale END,
                               credential_id = CASE WHEN status = 'PENDING' THEN NULL ELSE credential_id END
                         WHERE id = :id
                        """)
                .param("id", consentId)
                .param("on", appliesOn)
                .param("from", postponedFrom)
                .update();
    }

    /** 여러 정기 결제의, 지금 회차의 뒤에 적용할 변경. 적용하는 순서다. */
    Map<Long, List<PriceConsent>> upcoming(List<Long> subscriptionIds) {
        if (subscriptionIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql(SELECT + """
                  JOIN kasl.commerce_subscription s ON s.id = c.subscription_id
                 WHERE c.subscription_id IN (:ids) AND c.applies_cycle_no > s.current_cycle_no
                 ORDER BY c.applies_cycle_no
                """)
                .param("ids", subscriptionIds)
                .query(PriceConsentStore::row)
                .list()
                .stream()
                .collect(Collectors.groupingBy(PriceConsent::subscriptionId));
    }

    /** 정기 결제가 종료되어 적용하지 않게 된 변경을 닫는다. */
    void lapseAll(long subscriptionId) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_price_change_consent SET status = 'LAPSED'
                 WHERE subscription_id = :id AND status = 'PENDING'
                """)
                .param("id", subscriptionId)
                .update();
    }

    /** 앞선 회차의 금액이 정해져 변경 전의 금액이 달라졌다. 동의가 필요한지도 다시 정한다. */
    void rebase(long consentId, long oldWon) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_price_change_consent
                           SET old_amount = :old,
                               status = CASE WHEN new_amount <= :old THEN 'NOT_REQUIRED'
                                             WHEN status = 'NOT_REQUIRED' THEN 'PENDING' ELSE status END
                         WHERE id = :id AND status IN ('PENDING', 'DECLINED', 'NOT_REQUIRED')
                        """)
                .param("id", consentId)
                .param("old", oldWon)
                .update();
    }

    /** 관리자의 목록. 최근 것이 먼저다. */
    List<AdminPriceChange> changes(int limit, long offset) {
        return jdbcClient.sql(CHANGES + " GROUP BY p.id ORDER BY p.id DESC LIMIT :limit OFFSET :offset")
                .param("limit", limit)
                .param("offset", offset)
                .query(PriceConsentStore::change)
                .list();
    }

    long countChanges() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.commerce_price_change WHERE kind = 'ANNOUNCED'")
                .query(Long.class)
                .single();
    }

    AdminPriceChange requireChange(long priceChangeId) {
        return jdbcClient.sql(CHANGES + " AND p.id = :id GROUP BY p.id")
                .param("id", priceChangeId)
                .query(PriceConsentStore::change)
                .single();
    }

    /**
     * 대상이 모두 파기되어 동의 행이 없는 예고를 삭제한다. 예고는 동의 행과 같은 트랜잭션에서 만들므로, 커밋된 예고에 동의 행이 없으면 파기된 것이다. 트랜잭션 안에서 호출한다.
     */
    int purgeOrphans() {
        jdbcClient.sql("SELECT set_config('kasl.commerce_purge', 'on', true)")
                .query(String.class)
                .single();
        return jdbcClient.sql("""
                DELETE FROM kasl.commerce_price_change p
                 WHERE NOT EXISTS (SELECT 1 FROM kasl.commerce_price_change_consent c WHERE c.price_change_id = p.id)
                """)
                .update();
    }

    private static PriceConsent row(ResultSet result, int rowNumber) throws SQLException {
        return new PriceConsent(result.getLong("id"), result.getLong("price_change_id"), result.getLong(
                "subscription_id"), "INTRO_END".equals(result.getString("kind")), result.getLong("old_amount"),
                result
                        .getLong("new_amount"),
                NoConsentAction.valueOf(result.getString("no_consent_action")), result.getString("reason"),
                result.getInt("applies_cycle_no"),
                result.getObject("applies_on", LocalDate.class), PriceConsentStatus.valueOf(result.getString(
                        "status")),
                Rows.optionalDate(result, "postponed_from"), Rows.optionalInstant(result, "responded_at"),
                Rows.optionalLong(result, "credential_id"));
    }

    private static AdminPriceChange change(ResultSet result, int rowNumber) throws SQLException {
        return new AdminPriceChange(result.getLong("id"), result.getString("site_item_reference"), result.getLong(
                "new_amount"), result.getObject("effective_on", LocalDate.class),
                NoConsentAction.valueOf(result
                        .getString("no_consent_action")),
                result.getString("reason"), result.getString("announced_by"), Rows.instant(result, "announced_at"),
                result.getInt("targets"), result.getInt("consented"), result.getInt("declined"), result.getInt(
                        "pending"),
                result.getInt("lapsed"));
    }
}
