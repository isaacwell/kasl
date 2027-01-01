package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.Rows;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 정기 결제의 통지 기록. */
class NoticeStore {

    /** 통지의 종류. */
    enum Kind {
        /** 결제 전 알림. */
        PRE_CHARGE,
        /** 자동으로 갱신되는 기간의 종료일. */
        END_DATE,
        /** 금액 변경의 동의 요청. */
        CONSENT_REQUEST,
        /** 결제하지 못함. */
        CHARGE_FAILED,
        /** 종료함. */
        ENDED
    }

    /** 통지 하나. */
    record Notice(long id, long subscriptionId, int cycleNo, int attemptNo, @Nullable Long mailId) {
    }

    /** 동의 요청을 한 번도 발송하지 못한, 구매자의 응답을 기다리는 변경(c)과 발송하지 못한 때(r). 정기 결제 s에 연결한다. */
    private static final String FAILED_REQUESTS = """
              JOIN kasl.commerce_price_change_consent c
                ON c.subscription_id = s.id AND c.applies_cycle_no > s.current_cycle_no AND c.status = 'PENDING'
             CROSS JOIN LATERAL (SELECT max(n.delivery_failed_at) AS failed_at, max(n.sent_at) AS sent_at
                                   FROM kasl.commerce_subscription_notice n
                                  WHERE n.subscription_id = s.id AND n.kind = 'CONSENT_REQUEST'
                                    AND n.cycle_no = c.applies_cycle_no) r
             WHERE s.status = 'ACTIVE' AND r.failed_at IS NOT NULL AND r.sent_at IS NULL
            """;

    /** 동의 요청을 발송하지 못한 정기 결제(s)의 조건. 할 일의 건수와 관리자의 목록이 같은 조건을 사용한다. */
    static final String CONSENT_REQUEST_FAILED = """
            s.id IN (SELECT s.id FROM kasl.commerce_subscription s
            """ + FAILED_REQUESTS + ")";

    private final JdbcClient jdbcClient;

    NoticeStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 행을 먼저 만든다. 같은 통지가 이미 있으면 만들지 않고 비어 있는 값을 돌려준다. */
    Optional<Long> open(long subscriptionId, Kind kind, int cycleNo, int attemptNo, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.commerce_subscription_notice (subscription_id, kind, cycle_no, attempt_no, created_at)
                VALUES (:subscription, :kind, :cycle, :attempt, :now)
                ON CONFLICT ON CONSTRAINT commerce_subscription_notice_ux DO NOTHING RETURNING id
                """)
                .param("subscription", subscriptionId)
                .param("kind", kind.name())
                .param("cycle", cycleNo)
                .param("attempt", attemptNo)
                .param("now", Rows.timestamp(now))
                .query(Rows::id)
                .optional();
    }

    void linkMail(long noticeId, long mailId) {
        jdbcClient.sql("UPDATE kasl.commerce_subscription_notice SET mail_id = :mail WHERE id = :id")
                .param("id", noticeId)
                .param("mail", mailId)
                .update();
    }

    /** 그 회차의 통지를 처음 만든 때. */
    Optional<Instant> firstCreatedAt(long subscriptionId, Kind kind, int cycleNo) {
        return jdbcClient
                .sql("""
                        SELECT created_at FROM kasl.commerce_subscription_notice
                         WHERE subscription_id = :subscription AND kind = :kind AND cycle_no = :cycle ORDER BY attempt_no LIMIT 1
                        """)
                .param("subscription", subscriptionId)
                .param("kind", kind.name())
                .param("cycle", cycleNo)
                .query((result, rowNumber) -> Rows.instant(result, "created_at"))
                .optional();
    }

    /** 결제 전 알림을 보낼 정기 결제. */
    List<Long> findPreCharge(LocalDate today, LocalDate until, int limit) {
        return jdbcClient.sql("""
                SELECT s.id FROM kasl.commerce_subscription s
                 WHERE s.status = 'ACTIVE' AND s.next_charge_on BETWEEN :today AND :until
                   AND NOT EXISTS (SELECT 1 FROM kasl.commerce_subscription_notice n WHERE n.subscription_id = s.id
                                    AND n.kind = 'PRE_CHARGE' AND n.cycle_no = s.current_cycle_no + 1)
                 ORDER BY s.next_charge_on, s.id LIMIT :limit
                """)
                .param("today", today)
                .param("until", until)
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /** 종료일을 알릴 정기 결제. 주기가 2개월 이내인 것은 제외한다. 해지를 예약했으면 갱신되지 않으므로 알리지 않는다. */
    List<Long> findEndDate(LocalDate today, LocalDate until, int limit) {
        return jdbcClient
                .sql("""
                        SELECT s.id FROM kasl.commerce_subscription s
                         WHERE s.status = 'ACTIVE' AND (s.cycle_unit = 'YEAR' OR s.cycle_count > :exempt)
                           AND s.current_period_end BETWEEN :today AND :until
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_subscription_notice n WHERE n.subscription_id = s.id
                                            AND n.kind = 'END_DATE' AND n.cycle_no = s.current_cycle_no)
                         ORDER BY s.current_period_end, s.id LIMIT :limit
                        """)
                .param("exempt",
                        dev.isaacwell.kasl.compliance.ComplianceDefaults.CONTINUOUS_TRADE_EXPIRY_NOTICE_EXEMPT_MONTHS)
                .param("today", today)
                .param("until", until)
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /** 발송하지 못했고 다시 보낼 수 있는 기간인 종료일 통지. */
    List<Notice> findEndDateFailed(LocalDate notBefore, int limit) {
        return jdbcClient
                .sql("""
                        SELECT DISTINCT ON (n.subscription_id) n.* FROM kasl.commerce_subscription_notice n
                          JOIN kasl.commerce_subscription s ON s.id = n.subscription_id AND s.current_cycle_no = n.cycle_no
                         WHERE n.kind = 'END_DATE' AND n.delivery_failed_at IS NOT NULL AND s.status = 'ACTIVE'
                           AND s.current_period_end >= :notBefore
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_subscription_notice later
                                            WHERE later.subscription_id = n.subscription_id AND later.kind = 'END_DATE'
                                              AND later.cycle_no = n.cycle_no AND later.attempt_no > n.attempt_no)
                         ORDER BY n.subscription_id LIMIT :limit
                        """)
                .param("notBefore", notBefore)
                .param("limit", limit)
                .query((result, rowNumber) -> new Notice(result.getLong("id"), result.getLong("subscription_id"), result
                        .getInt("cycle_no"), result.getInt("attempt_no"), Rows.optionalLong(result, "mail_id")))
                .list();
    }

    /** 그 회차의 통지를 처음 발송한 때. 발송하지 못했거나 결과를 아직 모르면 비어 있다. */
    Optional<Instant> firstSentAt(long subscriptionId, Kind kind, int cycleNo) {
        return jdbcClient.sql("""
                SELECT sent_at FROM kasl.commerce_subscription_notice
                 WHERE subscription_id = :subscription AND kind = :kind AND cycle_no = :cycle AND sent_at IS NOT NULL
                 ORDER BY sent_at LIMIT 1
                """)
                .param("subscription", subscriptionId)
                .param("kind", kind.name())
                .param("cycle", cycleNo)
                .query((result, rowNumber) -> Rows.instant(result, "sent_at"))
                .optional();
    }

    /** 그 회차의 통지를 만든 횟수. */
    int attempts(long subscriptionId, Kind kind, int cycleNo) {
        return jdbcClient.sql("""
                SELECT coalesce(max(attempt_no), 0) FROM kasl.commerce_subscription_notice
                 WHERE subscription_id = :subscription AND kind = :kind AND cycle_no = :cycle
                """)
                .param("subscription", subscriptionId)
                .param("kind", kind.name())
                .param("cycle", cycleNo)
                .query(Integer.class)
                .single();
    }

    /**
     * 동의를 요청할 변경의 정기 결제. 하루에 한 번까지이고, 발송된 요청은 두 번까지다. 발송하지 못한 요청은 횟수에 포함하지 않고 다시 보낸다.
     *
     * @param only
     *            이 정기 결제만 확인하면 그 번호. 행을 잠근 뒤 다시 확인할 때 지정한다
     * @param from
     *            적용 예정일이 이날이거나 그 앞이면 요청한다
     * @param again
     *            적용 예정일이 이날이거나 그 앞이면 두 번째로 요청한다
     * @param againBefore
     *            첫 요청이 이 시각보다 앞섰을 때만 두 번째로 요청한다
     * @param today
     *            오늘이 시작한 시각
     */
    List<Long> findConsentRequests(@Nullable Long only, LocalDate from, LocalDate again, Instant againBefore,
            Instant today, int limit) {
        return jdbcClient
                .sql("""
                        SELECT s.id FROM kasl.commerce_subscription s
                          JOIN kasl.commerce_price_change_consent c ON c.subscription_id = s.id
                         CROSS JOIN LATERAL (SELECT count(*) FILTER (WHERE n.delivery_failed_at IS NULL) AS live,
                                                    max(n.created_at) AS last_at
                                               FROM kasl.commerce_subscription_notice n
                                              WHERE n.subscription_id = s.id AND n.kind = 'CONSENT_REQUEST'
                                                AND n.cycle_no = c.applies_cycle_no) n
                         WHERE s.status = 'ACTIVE' AND s.next_charge_on IS NOT NULL AND c.status = 'PENDING'
                           AND (CAST(:only AS bigint) IS NULL OR s.id = :only)
                           AND c.applies_cycle_no > s.current_cycle_no AND c.applies_on <= :from
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_price_change_consent earlier
                                            WHERE earlier.subscription_id = s.id
                                              AND earlier.applies_cycle_no > s.current_cycle_no
                                              AND earlier.applies_cycle_no < c.applies_cycle_no)
                           AND (n.last_at IS NULL OR n.last_at < :today)
                           AND (n.live = 0 OR (n.live = 1 AND c.applies_on <= :again AND n.last_at < :againBefore))
                         ORDER BY c.applies_on, s.id LIMIT :limit
                        """)
                .param("only", only)
                .param("from", from)
                .param("again", again)
                .param("againBefore", Rows.timestamp(againBefore))
                .param("today", Rows.timestamp(today))
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /** 다음 회차에 적용할 예고한 인상 가운데, 결제 예정일까지 구매자가 응답할 시간이 모자란 것의 정기 결제. */
    List<Long> findLateChanges(LocalDate before, int limit) {
        return jdbcClient.sql("""
                SELECT s.id FROM kasl.commerce_subscription s
                  JOIN kasl.commerce_price_change_consent c
                    ON c.subscription_id = s.id AND c.applies_cycle_no = s.current_cycle_no + 1
                  JOIN kasl.commerce_price_change p ON p.id = c.price_change_id
                 WHERE s.status = 'ACTIVE' AND s.next_charge_on IS NOT NULL AND c.status = 'PENDING'
                   AND p.kind = 'ANNOUNCED' AND c.applies_on < :before
                   AND NOT EXISTS (SELECT 1 FROM kasl.commerce_subscription_notice n
                                    WHERE n.subscription_id = s.id AND n.kind = 'CONSENT_REQUEST'
                                      AND n.cycle_no = c.applies_cycle_no
                                      AND n.sent_at < ((c.applies_on - :days + 1)::timestamp AT TIME ZONE 'Asia/Seoul'))
                 ORDER BY s.id LIMIT :limit
                """)
                .param("before", before)
                .param("days", ConsentTiming.RESPONSE_DAYS)
                .param("limit", limit)
                .query(Rows::id)
                .list();
    }

    /** 동의 요청을 발송하지 못한 정기 결제의 수. 구매자가 응답할 시간이 시작되지 않는다. */
    int countConsentRequestFailed() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.commerce_subscription s WHERE " + CONSENT_REQUEST_FAILED)
                .query(Integer.class)
                .single();
    }

    /** 정기 결제의 금액 변경마다, 동의 요청을 발송하지 못한 마지막 때. 뒤에 발송했거나 더 요청하지 않는 변경은 없다. */
    Map<Long, Instant> consentRequestFailures(long subscriptionId) {
        Map<Long, Instant> failures = new HashMap<>();
        jdbcClient.sql("SELECT c.id, r.failed_at FROM kasl.commerce_subscription s" + FAILED_REQUESTS
                + " AND s.id = :id")
                .param("id", subscriptionId)
                .query((RowCallbackHandler) result -> failures.put(result.getLong("id"), Rows.instant(result,
                        "failed_at")));
        return failures;
    }

    /** 발송의 결과를 아직 모르는 통지. */
    List<Notice> findUndelivered(Instant since, int limit) {
        return jdbcClient.sql("""
                SELECT * FROM kasl.commerce_subscription_notice
                 WHERE mail_id IS NOT NULL AND sent_at IS NULL AND delivery_failed_at IS NULL AND created_at >= :since
                 ORDER BY id LIMIT :limit
                """)
                .param("since", Rows.timestamp(since))
                .param("limit", limit)
                .query((result, rowNumber) -> new Notice(result.getLong("id"), result.getLong("subscription_id"), result
                        .getInt("cycle_no"), result.getInt("attempt_no"), Rows.optionalLong(result, "mail_id")))
                .list();
    }

    void markSent(long noticeId, Instant at) {
        jdbcClient.sql("UPDATE kasl.commerce_subscription_notice SET sent_at = :at WHERE id = :id")
                .param("id", noticeId)
                .param("at", Rows.timestamp(at))
                .update();
    }

    void markDeliveryFailed(long noticeId, Instant at) {
        jdbcClient.sql("UPDATE kasl.commerce_subscription_notice SET delivery_failed_at = :at WHERE id = :id")
                .param("id", noticeId)
                .param("at", Rows.timestamp(at))
                .update();
    }

    /** 종료일을 아직 알리지 못한 정기 결제의 수. 법정 통지라 발송하지 못하면 다른 방법으로 알려야 한다. */
    int countEndDateFailed(LocalDate today) {
        return jdbcClient
                .sql("""
                        SELECT count(DISTINCT s.id) FROM kasl.commerce_subscription s
                          JOIN kasl.commerce_subscription_notice n
                            ON n.subscription_id = s.id AND n.kind = 'END_DATE' AND n.cycle_no = s.current_cycle_no
                         WHERE s.status = 'ACTIVE' AND s.current_period_end >= :today AND n.delivery_failed_at IS NOT NULL
                           AND NOT EXISTS (SELECT 1 FROM kasl.commerce_subscription_notice sent WHERE sent.subscription_id = s.id
                                            AND sent.kind = 'END_DATE' AND sent.cycle_no = n.cycle_no AND sent.sent_at IS NOT NULL)
                        """)
                .param("today", today)
                .query(Integer.class)
                .single();
    }
}
