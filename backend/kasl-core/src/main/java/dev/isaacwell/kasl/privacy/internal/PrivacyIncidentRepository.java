package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.privacy.IncidentNoticeAnswers;
import dev.isaacwell.kasl.privacy.NoticePeople;
import dev.isaacwell.kasl.privacy.NoticeTally;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Answer;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Group;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.MailDelivery;
import dev.isaacwell.kasl.privacy.PrivacyIncident.Notice;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeContent;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticeKind;
import dev.isaacwell.kasl.privacy.PrivacyIncident.NoticePurpose;
import dev.isaacwell.kasl.privacy.PrivacyIncident.ReportStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncidents.NoticeRecord;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 유출 사고의 저장소 ({@code kasl.privacy_incident}, {@code kasl.privacy_incident_notice}). 입력 검사, 신고 대상 계산, 감사 기록은
 * {@code PrivacyIncidents}가 한다: 사고를 읽는 메소드는 신고 대상인지와 결과를 기다리는 사람을 셈할 규칙({@link ReportRule})을 받는다.
 */
public class PrivacyIncidentRepository {

    private static final String COLUMNS = """
            id, title, kind, known_at, breach_confirmed_at, known_how, occurred_note, affected_groups,
            subject_estimate, sensitive_or_unique, external_intrusion, report_status, reported_at, report_note,
            intrusion_report_status, intrusion_reported_at, intrusion_report_note, intrusion_incident_id, mitigation,
            late_reason, status,
            closed_at, created_by_name, created_at, updated_by_name, updated_at, version
            """;

    private static final String NOTICE_COLUMNS = """
            n.id, incident_id, kind, purpose, channel, audience, recipient_count, unknown_contact_count,
            first_noticed_count, first_breach_noticed_count, breach_wording, variant, contents::text, content_hash, manual_method, posting_location, posting_from, posting_until, sent_at,
            created_by_name, b.id AS batch, b.total, b.sent, b.failed,
            failed_mails_confirmed
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public PrivacyIncidentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 처리자 칸에 남길 이름({@link RecorderNames}). */
    public String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    // ---- 조회 ----

    /** 사고 하나(통지 포함). */
    public Optional<PrivacyIncident> find(long id, ReportRule rule) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.privacy_incident WHERE id = :id")
                .param("id", id)
                .query((result, row) -> map(result, rule))
                .optional();
    }

    /** 사고 목록(안 때 최근 것부터, 통지 포함). */
    public List<PrivacyIncident> list(long offset, int limit, ReportRule rule) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_incident
                 ORDER BY known_at DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query((result, row) -> map(result, rule))
                .list();
    }

    /** 사고의 전체 수. */
    public long count() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.privacy_incident")
                .query(Long.class)
                .single();
    }

    /** 열린 사고(id 순서). */
    public List<PrivacyIncident> open(ReportRule rule) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.privacy_incident WHERE status = 'OPEN' ORDER BY id")
                .query((result, row) -> map(result, rule))
                .list();
    }

    /** 종결했는데 이메일 통지가 아직 전송 중이거나, 종결할 때 확인한 것보다 많이 실패한 사고(id 순서). */
    public List<PrivacyIncident> closedWithUnsettledMail(ReportRule rule) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_incident
                 WHERE status = 'CLOSED'
                   AND id IN (SELECT n.incident_id
                                FROM kasl.privacy_incident_notice n
                                JOIN kasl.mail_batch b ON b.id = n.mail_batch_id
                               WHERE b.sent + b.failed < b.total OR b.failed > n.failed_mails_confirmed)
                 ORDER BY id
                """.formatted(COLUMNS))
                .query((result, row) -> map(result, rule))
                .list();
    }

    // ---- 적기 ----

    /** 침해사고 기록이 열려 있는지. 열려 있으면 이 트랜잭션이 끝날 때까지 종결하지 못하게 잠근다. */
    public boolean lockOpenIntrusion(long intrusionIncidentId) {
        return jdbcClient.sql("SELECT id FROM kasl.intrusion_incident WHERE id = :id AND status = 'OPEN' FOR SHARE")
                .param("id", intrusionIncidentId)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    /**
     * 사고를 연다.
     *
     * @param intrusionIncidentId
     *            연결할 침해사고 기록. 없으면 {@code null}
     */
    public long insert(IncidentValues values, @Nullable Long intrusionIncidentId, @Nullable Long createdBy,
            String createdByName, Instant now) {
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.privacy_incident (title, kind, known_at, breach_confirmed_at, known_how,
                                occurred_note, affected_groups, subject_estimate, sensitive_or_unique, external_intrusion, report_status, reported_at,
                                report_note, intrusion_report_status, intrusion_reported_at, intrusion_report_note,
                                intrusion_incident_id, late_reason, status, created_by, created_by_name, created_at)
                        VALUES (:title, :kind, :knownAt, :confirmedAt, :knownHow, :occurred, CAST(:groups AS text[]), :estimate, :sensitive,
                                :intrusion, :reportStatus, :reportedAt, :reportNote, :intrusionStatus, :intrusionAt,
                                :intrusionNote, :intrusionIncident, :late, 'OPEN', :by, :byName, :now)
                        RETURNING id
                        """)
                .param("title", values.title())
                .param("kind", values.kind()
                        .name())
                .param("knownAt", Timestamp.from(values.knownAt()))
                .param("confirmedAt", PrivacyRows.timestamp(values.breachConfirmedAt()), Types.TIMESTAMP)
                .param("knownHow", values.knownHow())
                .param("occurred", values.occurredNote(), Types.VARCHAR)
                .param("groups", groupsLiteral(values.groups()))
                .param("estimate", values.estimate(), Types.INTEGER)
                .param("sensitive", values.sensitive()
                        .name())
                .param("intrusion", values.intrusion()
                        .name())
                .param("reportStatus", values.reportStatus()
                        .name())
                .param("reportedAt", PrivacyRows.timestamp(values.reportedAt()), Types.TIMESTAMP)
                .param("reportNote", values.reportNote(), Types.VARCHAR)
                .param("intrusionStatus", intrusionStatus(values), Types.VARCHAR)
                .param("intrusionAt", PrivacyRows.timestamp(values.intrusionReportedAt()), Types.TIMESTAMP)
                .param("intrusionNote", values.intrusionNote(), Types.VARCHAR)
                .param("intrusionIncident", intrusionIncidentId, Types.BIGINT)
                .param("late", values.lateReason(), Types.VARCHAR)
                .param("by", createdBy, Types.BIGINT)
                .param("byName", createdByName)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /**
     * 열린 사고의 기록을 고친다.
     *
     * @return 고친 행 수(버전이 맞지 않거나 종결했으면 0)
     */
    public int update(long id, long version, IncidentValues values, String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_incident
                   SET title = :title, kind = :kind, known_at = :knownAt,
                       breach_confirmed_at = :confirmedAt, known_how = :knownHow,
                       occurred_note = :occurred, affected_groups = CAST(:groups AS text[]),
                       subject_estimate = :estimate, sensitive_or_unique = :sensitive,
                       external_intrusion = :intrusion, report_status = :reportStatus, reported_at = :reportedAt,
                       report_note = :reportNote, intrusion_report_status = :intrusionStatus,
                       intrusion_reported_at = :intrusionAt, intrusion_report_note = :intrusionNote,
                       late_reason = :late, updated_by_name = :byName, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND status = 'OPEN'
                """)
                .param("title", values.title())
                .param("kind", values.kind()
                        .name())
                .param("knownAt", Timestamp.from(values.knownAt()))
                .param("confirmedAt", PrivacyRows.timestamp(values.breachConfirmedAt()), Types.TIMESTAMP)
                .param("knownHow", values.knownHow())
                .param("occurred", values.occurredNote(), Types.VARCHAR)
                .param("groups", groupsLiteral(values.groups()))
                .param("estimate", values.estimate(), Types.INTEGER)
                .param("sensitive", values.sensitive()
                        .name())
                .param("intrusion", values.intrusion()
                        .name())
                .param("reportStatus", values.reportStatus()
                        .name())
                .param("reportedAt", PrivacyRows.timestamp(values.reportedAt()), Types.TIMESTAMP)
                .param("reportNote", values.reportNote(), Types.VARCHAR)
                .param("intrusionStatus", intrusionStatus(values), Types.VARCHAR)
                .param("intrusionAt", PrivacyRows.timestamp(values.intrusionReportedAt()), Types.TIMESTAMP)
                .param("intrusionNote", values.intrusionNote(), Types.VARCHAR)
                .param("late", values.lateReason(), Types.VARCHAR)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 통지 하나를 적는다. 적은 뒤에는 고치지 않는다. 정보주체 수는 관리자가 적은 값이므로 바꾸지 않는다.
     *
     * @return 통지 기록의 id
     */
    public long insertNotice(long incidentId, NoticeRecord notice, String channel, @Nullable String audience,
            @Nullable Integer count, @Nullable Integer unknown, @Nullable NoticePeople people, @Nullable String method,
            @Nullable String location, @Nullable LocalDate from, @Nullable LocalDate until, @Nullable Long createdBy,
            String createdByName, Instant sentAt, @Nullable Long mailBatchId) {
        NoticePurpose purpose = notice.purpose();
        IncidentNoticeAnswers answers = notice.answers();
        return jdbcClient.sql("""
                INSERT INTO kasl.privacy_incident_notice (incident_id, kind, purpose, channel, audience,
                        recipient_count, unknown_contact_count, first_noticed_count, first_breach_noticed_count,
                        breach_wording, variant, contents, content_hash, answers,
                        manual_method, posting_location, posting_from, posting_until, sent_at, created_by,
                        created_by_name, mail_batch_id)
                VALUES (:incident, :kind, :purpose, :channel, :audience, :count, :unknown, :first, :firstBreach,
                        :breachWording, :variant,
                        CAST(:contents AS jsonb), :hash, CAST(:answers AS jsonb), :method, :location, :from, :until,
                        :sentAt, :by, :byName, :batch)
                RETURNING id
                """)
                .param("incident", incidentId)
                .param("kind", notice.kind()
                        .name())
                .param("purpose", purpose == null ? null : purpose.name(), Types.VARCHAR)
                .param("channel", channel)
                .param("audience", audience, Types.VARCHAR)
                .param("count", count, Types.INTEGER)
                .param("unknown", unknown, Types.INTEGER)
                .param("first", people == null ? null : people.firstNoticed(), Types.INTEGER)
                .param("firstBreach", people == null ? null : people.firstBreachNoticed(), Types.INTEGER)
                .param("breachWording", notice.breachWording())
                .param("variant", notice.variant())
                .param("contents", Json.write(notice.contents()))
                .param("hash", notice.contentHash())
                .param("answers", answers == null ? null : IncidentNoticeDraftRepository.writeAnswers(answers),
                        Types.VARCHAR)
                .param("method", method, Types.VARCHAR)
                .param("location", location, Types.VARCHAR)
                .param("from", from, Types.DATE)
                .param("until", until, Types.DATE)
                .param("sentAt", Timestamp.from(sentAt))
                .param("batch", mailBatchId, Types.BIGINT)
                .param("by", createdBy, Types.BIGINT)
                .param("byName", createdByName)
                .query(Long.class)
                .single();
    }

    /**
     * 통지를 적기 전에 버전을 올린다. 사고의 내용을 고친 것이 아니므로 마지막 수정자와 수정 시각은 그대로 둔다.
     *
     * @return 고친 행 수(버전이 다르거나 종결했으면 0)
     */
    public int claimNotice(long id, long version) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_incident SET version = version + 1
                 WHERE id = :id AND version = :version AND status = 'OPEN'
                """)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /**
     * 사고를 종결한다.
     *
     * @return 고친 행 수
     */
    public int close(long id, long version, String mitigation, @Nullable String lateReason, String updatedByName,
            Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_incident
                   SET mitigation = :mitigation, late_reason = :late, status = 'CLOSED', closed_at = :now,
                       updated_by_name = :byName, updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version AND status = 'OPEN'
                """)
                .param("mitigation", mitigation)
                .param("late", lateReason, Types.VARCHAR)
                .param("now", Timestamp.from(now))
                .param("byName", updatedByName)
                .param("id", id)
                .param("version", version)
                .update();
    }

    /** 이메일을 받지 못한 사람에게 다른 방법으로 알렸다고 관리자가 확인한 전송 실패의 수를 적는다. */
    public void confirmFailedMails(long noticeId, int failed) {
        jdbcClient.sql("UPDATE kasl.privacy_incident_notice SET failed_mails_confirmed = :failed WHERE id = :id")
                .param("failed", failed)
                .param("id", noticeId)
                .update();
    }

    /**
     * 종결한 사고를 다시 연다. 조치와 늦은 까닭은 그대로 둔다.
     *
     * @return 고친 행 수(버전이 다르거나 종결하지 않았으면 0)
     */
    public int reopen(long id, long version, String updatedByName, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.privacy_incident
                   SET status = 'OPEN', closed_at = NULL, updated_by_name = :byName, updated_at = :now,
                       version = version + 1
                 WHERE id = :id AND version = :version AND status = 'CLOSED'
                """)
                .param("now", Timestamp.from(now))
                .param("byName", updatedByName)
                .param("id", id)
                .param("version", version)
                .update();
    }

    // ---- 파기 ----

    /** 종결 시각이 그 시각보다 앞선 사고의 id(id 순서). */
    public List<Long> closedBefore(Instant cutoff) {
        return jdbcClient.sql("SELECT id FROM kasl.privacy_incident WHERE closed_at < :cutoff ORDER BY id")
                .param("cutoff", Timestamp.from(cutoff))
                .query((result, row) -> result.getLong(1))
                .list();
    }

    /**
     * 사고를 지운다(통지와 받은 사람 표는 함께 지워지고, 이메일 통지의 전송 결과도 지운다). 목록이 비어 있으면 부르지 않는다.
     *
     * @return 지운 사고 수
     */
    public long delete(List<Long> ids) {
        List<Long> batches = jdbcClient.sql("""
                SELECT mail_batch_id FROM kasl.privacy_incident_notice
                 WHERE incident_id IN (:ids) AND mail_batch_id IS NOT NULL
                """)
                .param("ids", ids)
                .query((result, row) -> result.getLong(1))
                .list();
        int deleted = jdbcClient.sql("DELETE FROM kasl.privacy_incident WHERE id IN (:ids)")
                .param("ids", ids)
                .update();
        if (!batches.isEmpty()) {
            jdbcClient.sql("DELETE FROM kasl.mail_batch WHERE id IN (:batches)")
                    .param("batches", batches)
                    .update();
        }
        return deleted;
    }

    // ---- 도우미 ----

    private static String groupsLiteral(List<Group> groups) {
        return "{" + String.join(",", groups.stream()
                .map(Enum::name)
                .toList()) + "}";
    }

    private static @Nullable String intrusionStatus(IncidentValues values) {
        IntrusionReportStatus status = values.intrusionStatus();
        return status == null ? null : status.name();
    }

    private PrivacyIncident map(ResultSet result, ReportRule rule) throws SQLException {
        long id = result.getLong("id");
        Array array = result.getArray("affected_groups");
        List<Group> groups = new ArrayList<>();
        for (Object group : (Object[]) array.getArray()) {
            groups.add(Group.valueOf(String.valueOf(group)));
        }
        int estimate = result.getInt("subject_estimate");
        Integer subjectEstimate = result.wasNull() ? null : estimate;
        String intrusion = result.getString("intrusion_report_status");
        Long intrusionIncident = PrivacyRows.id(result, "intrusion_incident_id");
        Instant knownAt = result.getTimestamp("known_at")
                .toInstant();
        IncidentKind kind = IncidentKind.valueOf(result.getString("kind"));
        Answer sensitive = Answer.valueOf(result.getString("sensitive_or_unique"));
        Answer external = Answer.valueOf(result.getString("external_intrusion"));
        List<Notice> notices = notices(id);
        IncidentStatus status = IncidentStatus.valueOf(result.getString("status"));
        // 종결한 사고는 결과를 모두 알렸는지 확인을 마쳤으므로 받은 사람의 표를 다시 찾지 않는다
        NoticeTally tally = NoticeTally.of(subjectEstimate, notices, status == IncidentStatus.OPEN
                ? rule.awaitingResult(notices)
                : 0);
        Instant confirmedAt = PrivacyRows.instant(result, "breach_confirmed_at");
        boolean possibilityNoticed = notices.stream()
                .anyMatch(notice -> notice.kind() == NoticeKind.POSSIBILITY);
        return new PrivacyIncident(id, result.getString("title"), kind,
                knownAt, confirmedAt, result.getString("known_how"), result.getString("occurred_note"), groups,
                subjectEstimate,
                sensitive, external,
                ReportStatus.valueOf(result.getString("report_status")),
                PrivacyRows.instant(result, "reported_at"), result.getString("report_note"), intrusion == null
                        ? null
                        : IntrusionReportStatus.valueOf(intrusion),
                PrivacyRows.instant(result,
                        "intrusion_reported_at"),
                result.getString("intrusion_report_note"), intrusionIncident, result.getString(
                        "mitigation"),
                result.getString("late_reason"), status,
                PrivacyRows.instant(result, "closed_at"),
                result.getString("created_by_name"), result.getTimestamp("created_at")
                        .toInstant(),
                result.getString("updated_by_name"), PrivacyRows.instant(result,
                        "updated_at"),
                result.getLong("version"), notices,
                knownAt.plus(ComplianceDefaults.PERSONAL_DATA_BREACH_NOTICE_DEADLINE),
                confirmedAt == null || !possibilityNoticed
                        ? null
                        : confirmedAt.plus(ComplianceDefaults.PERSONAL_DATA_BREACH_NOTICE_DEADLINE),
                PrivacyIncident.reportDeadlineOf(kind, knownAt, confirmedAt), intrusionIncident == null
                        ? knownAt.plus(ComplianceDefaults.INCIDENT_REPORT_DEADLINE)
                        : null,
                rule.required(kind, sensitive, external, tally.subjects()), tally, rule.untoldFailedMails(notices,
                        status));
    }

    private List<Notice> notices(long incidentId) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.privacy_incident_notice n
                  LEFT JOIN kasl.mail_batch b ON b.id = n.mail_batch_id
                 WHERE incident_id = :id
                 ORDER BY sent_at, n.id
                """.formatted(NOTICE_COLUMNS))
                .param("id", incidentId)
                .query((result, row) -> {
                    int count = result.getInt("recipient_count");
                    Integer recipients = result.wasNull() ? null : count;
                    int unknown = result.getInt("unknown_contact_count");
                    Integer unknownCount = result.wasNull() ? null : unknown;
                    int first = result.getInt("first_noticed_count");
                    NoticePeople people = result.wasNull()
                            ? null
                            : new NoticePeople(first, result.getInt("first_breach_noticed_count"));
                    String purpose = result.getString("purpose");
                    MailDelivery mail = PrivacyRows.id(result, "batch") == null
                            ? null
                            : new MailDelivery(result.getInt("total") - result.getInt("sent") - result.getInt(
                                    "failed"), result.getInt("sent"), result.getInt("failed"));
                    return new Notice(result.getLong("id"), NoticeKind.valueOf(result.getString("kind")),
                            purpose == null ? null : NoticePurpose.valueOf(purpose), result.getString("channel"),
                            result.getString("audience"), recipients, unknownCount, people, result.getString("variant"),
                            contents(result.getString("contents")), result.getString("content_hash"),
                            result.getString("manual_method"), result.getString("posting_location"), PrivacyRows
                                    .date(result, "posting_from"),
                            PrivacyRows.date(result, "posting_until"),
                            result.getTimestamp("sent_at")
                                    .toInstant(),
                            result.getString("created_by_name"), mail, result.getBoolean("breach_wording"),
                            result.getInt(
                                    "failed_mails_confirmed"));
                })
                .list();
    }

    /** 알린 글. 언어 순서는 태그의 순서로 둔다(jsonb는 넣은 순서를 지키지 않는다). */
    private static Map<String, NoticeContent> contents(String json) {
        Map<String, NoticeContent> contents = new TreeMap<>();
        for (Map.Entry<String, Object> entry : Json.readObject(json)
                .entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> content) {
                Object subject = content.get("subject");
                contents.put(entry.getKey(), new NoticeContent(subject == null ? null : String.valueOf(subject), String
                        .valueOf(content.get("text"))));
            }
        }
        return contents;
    }

    /** 저장된 값만으로 알 수 없는 것을 셈하는 규칙. {@code PrivacyIncidents}가 준다. */
    public interface ReportRule {

        /**
         * 신고 대상인지.
         *
         * @param kind
         *            유출·유출 가능성
         * @param sensitive
         *            민감정보·고유식별정보가 들었는지
         * @param intrusion
         *            외부 불법 접근에 의한 것인지
         * @param subjects
         *            정보주체 수
         * @return 신고 대상이면 참
         */
        boolean required(IncidentKind kind, Answer sensitive, Answer intrusion, int subjects);

        /**
         * 유출 가능성을 이메일로 받고 결과는 받지 못한 사람 가운데 지금도 알릴 수 있는 사람 수.
         *
         * @param notices
         *            사고의 통지
         */
        int awaitingResult(List<Notice> notices);

        /**
         * 끝내 전송하지 못했는데 받을 사람에게 다른 방법으로 알린 기록이 없는 이메일의 수.
         *
         * @param notices
         *            사고의 통지
         * @param status
         *            사고의 상태
         */
        int untoldFailedMails(List<Notice> notices, IncidentStatus status);
    }

    /**
     * 열기·고치기에서 검사를 마친 값.
     *
     * @param title
     *            사고 이름
     * @param kind
     *            유출·유출 가능성
     * @param knownAt
     *            안 때
     * @param breachConfirmedAt
     *            유출 가능성으로 적은 사고에서 유출을 확인한 때
     * @param knownHow
     *            알게 된 경위
     * @param occurredNote
     *            유출 시점과 경위
     * @param groups
     *            유출된 무리(겹치지 않음)
     * @param estimate
     *            정보주체 수
     * @param sensitive
     *            민감정보·고유식별정보가 들었는지
     * @param intrusion
     *            외부 불법 접근에 의한 것인지
     * @param reportStatus
     *            보호위원회 신고
     * @param reportedAt
     *            신고한 때
     * @param reportNote
     *            신고 메모
     * @param intrusionStatus
     *            침해사고 신고
     * @param intrusionReportedAt
     *            침해사고 신고한 때
     * @param intrusionNote
     *            침해사고 신고 메모
     * @param lateReason
     *            기한을 넘긴 까닭
     */
    public record IncidentValues(String title, IncidentKind kind, Instant knownAt,
            @Nullable Instant breachConfirmedAt, String knownHow, @Nullable String occurredNote, List<Group> groups,
            @Nullable Integer estimate, Answer sensitive,
            Answer intrusion, ReportStatus reportStatus, @Nullable Instant reportedAt, @Nullable String reportNote,
            @Nullable IntrusionReportStatus intrusionStatus, @Nullable Instant intrusionReportedAt,
            @Nullable String intrusionNote, @Nullable String lateReason) {
    }
}
