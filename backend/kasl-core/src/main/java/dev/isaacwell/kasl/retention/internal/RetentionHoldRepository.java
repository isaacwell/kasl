package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.retention.RetentionConsentItem;
import dev.isaacwell.kasl.retention.RetentionConsentNotice;
import dev.isaacwell.kasl.retention.RetentionDisclosure;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldBasis;
import dev.isaacwell.kasl.retention.RetentionHoldReasonType;
import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 자동 삭제 보류의 저장소 ({@code kasl.retention_hold}). "살아 있는 보류"는 해제하지 않았고 만료일이 오늘(한국 시간)이거나 그 뒤인 행이다: 오늘은 부르는 쪽이 앱의 시계로 정해
 * 넘긴다(DB의 시각을 쓰지 않는다).
 */
public class RetentionHoldRepository {

    private static final String COLUMNS = """
            id, target_type, target_id, period_from, period_to, basis, reason, reference,
            expires_on, created_by, created_by_name, created_at, extended_at, released_at, released_by_name,
            version, reason_type, legal_basis, issued_on, secrecy, notice_answer, notice_permitted, notice_record,
            notice_sent_at, notice_sent_by_name, consent_items,
            log_from, log_to,
            log_ip, scope, access_handling, investigator_notice_plan, release_contact_requested, disclosure,
            consent_notice, choice_reason, agency_notified_on, agency_notice_note
            """;

    private static final String ACTIVE = "released_at IS NULL AND expires_on >= :today";

    private static final String PURGEABLE = """
            (h.released_at IS NOT NULL OR h.expires_on < :today)
               AND coalesce(h.released_at, (h.expires_on + 1)::timestamp AT TIME ZONE 'Asia/Seoul') <= :cutoff
               AND h.updated_at <= :cutoff
               AND NOT (h.notice_record IS NULL AND h.notice_sent_at IS NULL
                        AND (h.secrecy IS FALSE OR coalesce(h.disclosure, '') IN ('HIDE_WHILE_HELD', 'NOTIFY')))
               AND NOT EXISTS (SELECT 1 FROM kasl_retained.hold_snapshot s WHERE s.hold_id = h.id)
               AND NOT EXISTS (SELECT 1 FROM kasl.privacy_request r WHERE r.hold_id = h.id AND r.closed_at IS NULL)
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public RetentionHoldRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 처리자 칸에 남길 이름. 관리자이면 그때의 표시 이름이다({@link RecorderNames}). */
    public String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    public long insert(String targetType, long targetId, @Nullable LocalDate periodFrom, @Nullable LocalDate periodTo,
            RetentionHoldBasis basis, String reason, @Nullable String reference, LocalDate expiresOn,
            RetentionHold.Legal legal, RetentionHold.Notice notice, RetentionHold.@Nullable LogScope logScope,
            RetentionHold.Investigation investigation, @Nullable Long createdBy, String createdByName, Instant now) {
        RetentionDisclosure disclosure = investigation.disclosure();
        RetentionConsentNotice consentNotice = investigation.consentNotice();
        RetentionHoldReasonType reasonType = legal.reasonType();
        Boolean secrecy = legal.secrecy();
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.retention_hold (target_type, target_id, period_from, period_to, basis, reason,
                                reference, expires_on, created_by, created_by_name, created_at, updated_at, reason_type, legal_basis,
                                issued_on, secrecy, notice_answer, notice_permitted, notice_record, consent_items, log_from,
                                log_to, log_ip, scope, access_handling, investigator_notice_plan, release_contact_requested,
                                disclosure, consent_notice, choice_reason)
                        VALUES (:type, :targetId, :periodFrom, :periodTo, :basis, :reason, :reference, :expiresOn,
                                :createdBy, :createdByName, :now, :now, :reasonType, :legalBasis, :issuedOn, :secrecy, :noticeAnswer,
                                :noticePermitted, :noticeRecord, string_to_array(:consentItems, ','), :logFrom, :logTo, :logIp,
                                :scope, :accessHandling, :noticePlan, :releaseContact, :disclosure, :consentNotice,
                                :choiceReason)
                        RETURNING id
                        """)
                .param("type", targetType)
                .param("targetId", targetId)
                .param("periodFrom", date(periodFrom), Types.DATE)
                .param("periodTo", date(periodTo), Types.DATE)
                .param("basis", basis.name())
                .param("reason", reason)
                .param("reference", reference, Types.VARCHAR)
                .param("expiresOn", Date.valueOf(expiresOn))
                .param("createdBy", createdBy, Types.BIGINT)
                .param("createdByName", createdByName)
                .param("now", Timestamp.from(now))
                .param("reasonType", reasonType == null ? null : reasonType.name(), Types.VARCHAR)
                .param("legalBasis", legal.legalBasis(), Types.VARCHAR)
                .param("issuedOn", date(legal.issuedOn()), Types.DATE)
                .param("secrecy", secrecy, Types.BOOLEAN)
                .param("noticeAnswer", notice.answer(), Types.VARCHAR)
                .param("noticePermitted", notice.permitted())
                .param("noticeRecord", notice.record(), Types.VARCHAR)
                .param("consentItems", legal.consentItems()
                        .stream()
                        .map(RetentionConsentItem::name)
                        .sorted()
                        .collect(Collectors.joining(",")))
                .param("logFrom", logScope == null ? null : Timestamp.from(logScope.from()), Types.TIMESTAMP)
                .param("logTo", logScope == null ? null : Timestamp.from(logScope.to()), Types.TIMESTAMP)
                .param("logIp", logScope == null ? null : logScope.ip(), Types.VARCHAR)
                .param("scope", investigation.scope(), Types.VARCHAR)
                .param("accessHandling", investigation.accessHandling(), Types.VARCHAR)
                .param("noticePlan", investigation.noticePlan(), Types.VARCHAR)
                .param("releaseContact", investigation.releaseContactRequested())
                .param("disclosure", disclosure == null ? null : disclosure.name(), Types.VARCHAR)
                .param("consentNotice", consentNotice == null ? null : consentNotice.name(), Types.VARCHAR)
                .param("choiceReason", investigation.choiceReason(), Types.VARCHAR)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }

    /**
     * 살아 있는 보류를 다른 대상에도 똑같이 건다: 등록한 사람과 시각, 만료일, 통지 기록까지 그대로 옮기고 번호와 버전만 새로 받는다. 원래 보류는 잠근다(같은 때의 해제·연장이 기다린다).
     *
     * @return 새 보류의 id(원래 보류의 순서)
     */
    public List<Long> copyActive(String targetType, long from, long to, Instant now, LocalDate today) {
        List<Long> sources = jdbcClient.sql("""
                SELECT id FROM kasl.retention_hold
                 WHERE target_type = :type AND target_id = :from AND %s
                 ORDER BY id
                   FOR UPDATE
                """.formatted(ACTIVE))
                .param("type", targetType)
                .param("from", from)
                .param("today", Date.valueOf(today))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
        List<Long> copied = new ArrayList<>();
        for (long source : sources) {
            copied.add(jdbcClient.sql("""
                    INSERT INTO kasl.retention_hold (target_type, target_id, period_from, period_to, basis, reason,
                            reference, expires_on, created_by, created_by_name, created_at, extended_at, updated_at,
                            reason_type, legal_basis, issued_on, secrecy, notice_answer, notice_permitted,
                            notice_record, notice_sent_at, notice_sent_by_name, consent_items, log_from, log_to, log_ip,
                            scope, access_handling, investigator_notice_plan, release_contact_requested, disclosure,
                            consent_notice, choice_reason, agency_notified_on, agency_notice_note)
                    SELECT target_type, :to, period_from, period_to, basis, reason, reference, expires_on, created_by,
                           created_by_name, created_at, extended_at, :now, reason_type, legal_basis, issued_on, secrecy,
                           notice_answer, notice_permitted, notice_record, notice_sent_at, notice_sent_by_name,
                           consent_items, log_from, log_to, log_ip, scope, access_handling, investigator_notice_plan,
                           release_contact_requested, disclosure, consent_notice, choice_reason, agency_notified_on,
                           agency_notice_note
                      FROM kasl.retention_hold WHERE id = :source
                    RETURNING id
                    """)
                    .param("to", to)
                    .param("now", Timestamp.from(now))
                    .param("source", source)
                    .query((result, rowNumber) -> result.getLong(1))
                    .single());
        }
        return copied;
    }

    /** 보류 하나를 잠그고 읽는다. */
    public Optional<RetentionHold> lock(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.retention_hold WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(RetentionHoldRepository::map)
                .optional();
    }

    public Optional<RetentionHold> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.retention_hold WHERE id = :id")
                .param("id", id)
                .query(RetentionHoldRepository::map)
                .optional();
    }

    /** 목록 화면의 한 쪽. 살아 있는 것 먼저, 그 안에서는 만료일이 이른 것부터. */
    public List<RetentionHold> list(boolean includeEnded, LocalDate today, long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.retention_hold
                 WHERE (:includeEnded OR (%s))
                 ORDER BY (%s) DESC, expires_on, id
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS, ACTIVE, ACTIVE))
                .param("includeEnded", includeEnded)
                .param("today", Date.valueOf(today))
                .param("limit", limit)
                .param("offset", offset)
                .query(RetentionHoldRepository::map)
                .list();
    }

    public long count(boolean includeEnded, LocalDate today) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.retention_hold WHERE (:includeEnded OR (" + ACTIVE + "))")
                .param("includeEnded", includeEnded)
                .param("today", Date.valueOf(today))
                .query((result, rowNumber) -> result.getLong(1))
                .single();
    }

    /** 그 종류에서 그 근거의 살아 있는 보류가 걸린 대상의 id. */
    public List<Long> activeTargetIds(String targetType, RetentionHoldBasis basis, LocalDate today) {
        return jdbcClient.sql("""
                SELECT DISTINCT target_id
                  FROM kasl.retention_hold
                 WHERE target_type = :type AND basis = :basis AND %s
                """.formatted(ACTIVE))
                .param("type", targetType)
                .param("basis", basis.name())
                .param("today", Date.valueOf(today))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 그 종류의 보류. 살아 있는 것만이거나, 끝난 것까지. */
    public List<RetentionHold> ofType(String targetType, boolean activeOnly, LocalDate today) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.retention_hold
                 WHERE target_type = :type AND (NOT :activeOnly OR (%s))
                 ORDER BY id
                """.formatted(COLUMNS, ACTIVE))
                .param("type", targetType)
                .param("activeOnly", activeOnly)
                .param("today", Date.valueOf(today))
                .query(RetentionHoldRepository::map)
                .list();
    }

    /** 그 대상에 걸린 보류. 살아 있는 것만이거나, 끝난 것까지. */
    public List<RetentionHold> ofTarget(String targetType, long targetId, boolean activeOnly, LocalDate today) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.retention_hold
                 WHERE target_type = :type AND target_id = :targetId AND (NOT :activeOnly OR (%s))
                 ORDER BY id
                """.formatted(COLUMNS, ACTIVE))
                .param("type", targetType)
                .param("targetId", targetId)
                .param("activeOnly", activeOnly)
                .param("today", Date.valueOf(today))
                .query(RetentionHoldRepository::map)
                .list();
    }

    /** 그 대상들에 걸린 살아 있는 보류(등록한 순서). 목록이 비어 있으면 부르지 않는다. */
    public List<RetentionHold> activeOfTargets(String targetType, Collection<Long> targetIds, LocalDate today) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.retention_hold
                 WHERE target_type = :type AND target_id IN (:targetIds) AND %s
                 ORDER BY id
                """.formatted(COLUMNS, ACTIVE))
                .param("type", targetType)
                .param("targetIds", List.copyOf(targetIds))
                .param("today", Date.valueOf(today))
                .query(RetentionHoldRepository::map)
                .list();
    }

    /** 그 보류들 가운데 살아 있는 것의 id. 목록이 비어 있으면 부르지 않는다. */
    public List<Long> activeIds(Collection<Long> ids, LocalDate today) {
        return jdbcClient.sql("SELECT id FROM kasl.retention_hold WHERE id IN (:ids) AND " + ACTIVE)
                .param("ids", List.copyOf(ids))
                .param("today", Date.valueOf(today))
                .query((result, row) -> result.getLong(1))
                .list();
    }

    /** 만료일을 바꾼다. 버전이 맞지 않으면 0이다. */
    public int updateExpiry(long id, LocalDate expiresOn, Instant now, long version) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.retention_hold SET expires_on = :expiresOn, extended_at = :now, updated_at = :now, version = version + 1
                         WHERE id = :id AND version = :version AND released_at IS NULL
                        """)
                .param("expiresOn", Date.valueOf(expiresOn))
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 해제한다. 버전이 맞지 않거나 이미 해제했으면 0이다. */
    public int release(long id, String releasedByName, Instant now, long version) {
        return jdbcClient.sql("""
                UPDATE kasl.retention_hold SET released_at = :now, released_by_name = :name, updated_at = :now,
                       version = version + 1
                 WHERE id = :id AND version = :version AND released_at IS NULL
                """)
                .param("now", Timestamp.from(now))
                .param("name", releasedByName)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 본인 통지의 기록(수사기관의 답, 통지해도 된다는 확인, 통지 기록)을 고친다. 버전이 맞지 않으면 0이다. */
    public int updateNotice(long id, @Nullable String answer, boolean permitted, @Nullable String record,
            Instant now, long version) {
        return jdbcClient.sql("""
                UPDATE kasl.retention_hold SET notice_answer = :answer, notice_permitted = :permitted,
                       notice_record = :record, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .param("answer", answer, Types.VARCHAR)
                .param("permitted", permitted)
                .param("record", record, Types.VARCHAR)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 보전조치의 결과를 수사기관에 통보한 날과 메모를 적는다. 버전이 맞지 않으면 0이다. */
    public int updateAgencyNotice(long id, LocalDate notifiedOn, @Nullable String note, Instant now, long version) {
        return jdbcClient.sql("""
                UPDATE kasl.retention_hold SET agency_notified_on = :notifiedOn, agency_notice_note = :note,
                       updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .param("notifiedOn", Date.valueOf(notifiedOn))
                .param("note", note, Types.VARCHAR)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 화면에서 본인 통지를 보낸 시각과 관리자를 적는다. 버전이 맞지 않으면 0이다. */
    public int markNoticeSent(long id, String sentByName, Instant now, long version) {
        return jdbcClient.sql("""
                UPDATE kasl.retention_hold SET notice_sent_at = :now, notice_sent_by_name = :name,
                       updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND released_at IS NULL
                """)
                .param("now", Timestamp.from(now))
                .param("name", sentByName)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 끝난(해제·만료) 보류 가운데 본인에게 알릴 것으로 정했는데 통지 기록이 없는 것의 수. 조건은 {@link RetentionHold#noticeMissingAfterEnd}와 같다.
     */
    public int countNoticeMissingAfterEnd(LocalDate today) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.retention_hold
                 WHERE (released_at IS NOT NULL OR expires_on < :today)
                   AND notice_record IS NULL AND notice_sent_at IS NULL
                   AND (secrecy = false OR disclosure IN ('HIDE_WHILE_HELD', 'NOTIFY'))
                """)
                .param("today", Date.valueOf(today))
                .query(Integer.class)
                .single();
    }

    /**
     * 살아 있는 보류 가운데 비밀유지 요청이 없다고 골라 지금 본인에게 알릴 수 있는데 통지 기록이 없는 것의 수. 조건은 {@link RetentionHold#noticeMissing}과 같다(목록의 "통지
     * 기록 없음").
     */
    public int countNoticeMissingActive(LocalDate today) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.retention_hold WHERE " + ACTIVE + """
                   AND secrecy = false AND notice_record IS NULL AND notice_sent_at IS NULL
                """)
                .param("today", Date.valueOf(today))
                .query(Integer.class)
                .single();
    }

    /** 그 근거의 살아 있는 보류의 수. */
    public int countActive(RetentionHoldBasis basis, LocalDate today) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.retention_hold WHERE " + ACTIVE + " AND basis = :basis")
                .param("today", Date.valueOf(today))
                .param("basis", basis.name())
                .query(Integer.class)
                .single();
    }

    /** 살아 있는 보류 가운데 만료일이 그날이거나 그 전인 것의 수와 가장 이른 만료일. */
    public Expiring expiring(LocalDate today, LocalDate until) {
        return jdbcClient.sql("""
                SELECT count(*), min(expires_on)
                  FROM kasl.retention_hold
                 WHERE %s AND expires_on <= :until
                """.formatted(ACTIVE))
                .param("today", Date.valueOf(today))
                .param("until", Date.valueOf(until))
                .query((result, rowNumber) -> {
                    Date earliest = result.getDate(2);
                    return new Expiring(result.getInt(1), earliest == null ? null : earliest.toLocalDate());
                })
                .single();
    }

    /**
     * 이제 기록을 지워도 되는 끝난 보류. 끝난 때(해제한 시각이나 만료일 다음 날 0시)와 마지막으로 고친 때가 모두 그 시각보다 앞서고, 사본이 남지 않았고, 본인에게 알릴 것으로 정했으면 통지 기록이
     * 있고 (조건은 {@link RetentionHold#noticeMissingAfterEnd}와 같다), 이어진 요구가 모두 종결됐다.
     *
     * @param cutoff
     *            이 시각 이전에 끝났고 그 뒤로 고치지 않은 것
     */
    public List<Long> purgeableEnded(LocalDate today, Instant cutoff) {
        return jdbcClient.sql("SELECT h.id FROM kasl.retention_hold h WHERE " + PURGEABLE + " ORDER BY h.id")
                .param("today", Date.valueOf(today))
                .param("cutoff", Timestamp.from(cutoff))
                .query((result, row) -> result.getLong(1))
                .list();
    }

    /** 끝난 보류의 기록을 지운다. 그 사이 조건({@link #purgeableEnded})이 달라졌으면 0이다. */
    public int deleteEnded(long id, LocalDate today, Instant cutoff) {
        return jdbcClient.sql("DELETE FROM kasl.retention_hold h WHERE h.id = :id AND " + PURGEABLE)
                .param("id", id)
                .param("today", Date.valueOf(today))
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }

    private static RetentionHold map(ResultSet result, int rowNumber) throws SQLException {
        long createdBy = result.getLong("created_by");
        Long createdByOrNull = result.wasNull() ? null : createdBy;
        boolean secrecy = result.getBoolean("secrecy");
        Boolean secrecyOrNull = result.wasNull() ? null : secrecy;
        String reasonType = result.getString("reason_type");
        Set<RetentionConsentItem> consentItems = new HashSet<>();
        Array items = result.getArray("consent_items");
        if (items != null) {
            for (Object item : (Object[]) items.getArray()) {
                consentItems.add(RetentionConsentItem.valueOf(String.valueOf(item)));
            }
        }
        RetentionHold.Legal legal = new RetentionHold.Legal(reasonType == null
                ? null
                : RetentionHoldReasonType.valueOf(reasonType), result.getString("legal_basis"),
                date(result,
                        "issued_on"),
                secrecyOrNull, consentItems);
        RetentionHold.Notice notice = new RetentionHold.Notice(result.getString("notice_answer"), result.getBoolean(
                "notice_permitted"), result.getString("notice_record"), instant(result, "notice_sent_at"),
                result
                        .getString("notice_sent_by_name"));
        Instant logFrom = instant(result, "log_from");
        Instant logTo = instant(result, "log_to");
        RetentionHold.LogScope logScope = logFrom == null || logTo == null
                ? null
                : new RetentionHold.LogScope(logFrom, logTo, result.getString("log_ip"));
        String disclosure = result.getString("disclosure");
        String consentNotice = result.getString("consent_notice");
        RetentionHold.Investigation investigation = new RetentionHold.Investigation(result.getString("scope"), result
                .getString("access_handling"), result.getString("investigator_notice_plan"),
                result.getBoolean(
                        "release_contact_requested"),
                disclosure == null
                        ? null
                        : RetentionDisclosure.valueOf(disclosure),
                consentNotice == null
                        ? null
                        : RetentionConsentNotice.valueOf(consentNotice),
                result.getString(
                        "choice_reason"));
        return new RetentionHold(result.getLong("id"), String.valueOf(result.getString("target_type")),
                result.getLong("target_id"), date(result, "period_from"), date(result, "period_to"),
                RetentionHoldBasis.valueOf(result.getString("basis")), String.valueOf(result.getString("reason")),
                result.getString("reference"),
                result.getDate("expires_on")
                        .toLocalDate(),
                createdByOrNull, String.valueOf(result.getString("created_by_name")),
                result.getTimestamp("created_at")
                        .toInstant(),
                instant(result, "extended_at"), instant(result, "released_at"),
                result.getString("released_by_name"), result.getLong("version"), legal, notice,
                logScope, investigation, new RetentionHold.AgencyNotice(date(result, "agency_notified_on"),
                        result.getString("agency_notice_note")));
    }

    private static @Nullable Date date(@Nullable LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }

    private static @Nullable LocalDate date(ResultSet result, String column) throws SQLException {
        Date value = result.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static @Nullable Instant instant(ResultSet result, String column) throws SQLException {
        Timestamp value = result.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    /**
     * 만료가 다가온 보류의 요약.
     *
     * @param count
     *            보류 수
     * @param earliest
     *            가장 이른 만료일. 없으면 {@code null}
     */
    public record Expiring(int count, @Nullable LocalDate earliest) {
    }
}
