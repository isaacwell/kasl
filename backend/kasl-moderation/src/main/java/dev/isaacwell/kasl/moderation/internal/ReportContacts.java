package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.security.Sealer;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.Optional;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 신고인의 연락처 ({@code kasl.report_contact}). 신고 표와 따로 두고 내용은 {@link Sealer}로 암호화한다. 부른 쪽의 트랜잭션 안에서 쓴다.
 *
 * <ul>
 * <li><b>불법촬영물 정식 신고</b>(성명, 휴대폰 번호, 이메일, 생년월일(선택)): 신고인의 동의로 받는다. 처리 완료일부터 {@link #FORMAL_RETENTION} 동안 둔다.
 * <li><b>권리침해 신고의 비회원 이메일</b>: 처리 경과와 결과를 알릴 수단(정보통신망법 제44조의2 ①). 동의로 받고 처리가 끝나면 {@link #RIGHTS_EMAIL_RETENTION} 뒤에
 * 지운다.
 * </ul>
 *
 * <p>
 * 처리가 끝나기 전(접수, 차단, 심의 중)에는 기한이 없다: 처리가 끝난 때({@link #close}) 파기 시각을 정한다.
 */
public class ReportContacts {

    /**
     * 불법촬영물 정식 신고인 정보의 보유 기간: <b>처리 완료일부터 3년</b>. 법이 정한 값이 아니라 신고인에게 받는 동의(전기통신사업법 시행령 별지 서식 뒤쪽의 "보유기간 3년"과 같다)로 정한 값이라
     * {@code ComplianceDefaults}가 아니라 여기에 둔다. 사전조치의무사업자에게는 유통방지 고시 제5조 ④("신고서와 처리결과를 3년간 보관")와 같은 기간이다. 바꾸면 동의 문구와 그
     * 버전({@link #FORMAL_CONSENT_VERSION})을 함께 바꾼다.
     */
    public static final Period FORMAL_RETENTION = Period.ofYears(3);

    /**
     * 권리침해 신고 비회원 이메일의 보유 기간: <b>처리 완료 뒤 5일</b>. 처리 결과를 알리면 목적이 끝나므로 표준 개인정보 보호지침(개인정보위 고시) 제10조 ①의 "5일 이내 파기"를 따른다(신고인
     * IP 해시와 같은 기준). 법정 상한이라 값은 {@link ComplianceDefaults#MEMBER_REPORT_RIGHTS_EMAIL_RETENTION_MAX}에 있다: 줄이는 것은 자유, 늘리면
     * 위반. 완료 뒤 곧바로 지우지 않는 것은 결과 메일이 발송 대기에서 다시 시도되는 동안과 바로 뒤의 문의를 받을 여유를 두려는 것이다.
     */
    public static final Duration RIGHTS_EMAIL_RETENTION = ComplianceDefaults.MEMBER_REPORT_RIGHTS_EMAIL_RETENTION_MAX;

    /**
     * 불법촬영물 정식 신고 동의 문구의 버전: 심의를 요청하면 신고서의 정보가 위원회에 전달될 수 있다고 알린 문구. 화면의 동의 문구({@code kasl.report.formal.consent.*})를
     * 바꾸면 {@link #FORMAL_CONSENT_VERSION_NO_REVIEW}와 함께 올린다.
     */
    public static final String FORMAL_CONSENT_VERSION = "1";

    /** 불법촬영물 정식 신고 동의 문구의 버전: 심의를 요청하지 않는 사이트가 신고서의 정보를 위원회에 보내지 않는다고 알린 문구. */
    public static final String FORMAL_CONSENT_VERSION_NO_REVIEW = "1-no-review";

    /** 권리침해 신고 이메일 동의 문구의 버전. 화면의 문구({@code kasl.report.email.consent*})를 바꾸면 올린다. */
    public static final String RIGHTS_CONSENT_VERSION = "1";

    /** 정리 작업의 실행 간격. 파기 기한보다 이만큼 앞서 지워 실제 보관이 기한을 넘지 않게 한다. */
    static final Duration PURGE_INTERVAL = Duration.ofHours(1);

    /** 값을 이어 붙일 때 쓰는 구분 문자(단위 구분자). 입력 검증이 제어 문자를 막는다. */
    private static final String SEPARATOR = "\u001f";

    private final Sealer sealer;

    private final JdbcClient jdbcClient;

    private final Clock clock;

    /**
     * @param sealer
     *            암호화
     * @param jdbcClient
     *            DB 연결
     * @param clock
     *            현재 시각의 출처
     */
    public ReportContacts(Sealer sealer, JdbcClient jdbcClient, Clock clock) {
        this.sealer = sealer;
        this.jdbcClient = jdbcClient;
        this.clock = clock;
    }

    /**
     * 정식 신고인의 정보를 남긴다.
     *
     * @param consentVersion
     *            신고인이 동의한 문구의 버전
     * @param dueOn
     *            처리 결과를 알릴 기한(신고일부터 14일)
     */
    public void saveFormal(long reportId, FormalContact contact, String locale, String consentVersion,
            LocalDate dueOn) {
        String plain = String.join(SEPARATOR, contact.name(), contact.phone(), contact.email(),
                contact.birthDate() == null
                        ? ""
                        : contact.birthDate()
                                .toString());
        insert(reportId, ContactKind.ILLEGAL_FILMING_FORMAL, plain, locale, consentVersion, dueOn);
    }

    /**
     * 권리침해 신고의 비회원 이메일을 남긴다.
     */
    public void saveRightsEmail(long reportId, String email, String locale) {
        insert(reportId, ContactKind.RIGHTS_EMAIL, email, locale, RIGHTS_CONSENT_VERSION, null);
    }

    private void insert(long reportId, ContactKind kind, String plain, String locale, String consentVersion,
            @Nullable LocalDate dueOn) {
        Timestamp now = Timestamp.from(clock.instant());
        jdbcClient.sql("""
                INSERT INTO kasl.report_contact (report_id, kind, sealed, locale, consent_version, consented_at,
                                                        notice_due_on, created_at)
                VALUES (:reportId, :kind, :sealed, :locale, :consentVersion, :now, :dueOn, :now)
                """)
                .param("reportId", reportId)
                .param("kind", kind.name())
                .param("sealed", sealer.seal(ModerationRekeyTargets.REPORT_CONTACT_COLUMN, context(reportId), plain))
                .param("locale", locale)
                .param("consentVersion", consentVersion)
                .param("now", now)
                .param("dueOn", dueOn == null ? null : Date.valueOf(dueOn))
                .update();
    }

    /**
     * 그 신고에 연락처가 있는지.
     */
    public boolean exists(long reportId) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.report_contact WHERE report_id = :id")
                .param("id", reportId)
                .query(Integer.class)
                .single() > 0;
    }

    /**
     * 연락처를 읽는다. 풀 수 없는 값(그 값을 잠근 예전 마스터 키가 설정에 없다)은 내용 없이 돌려준다.
     */
    public Optional<Contact> find(long reportId) {
        return jdbcClient.sql("SELECT " + CONTACT_COLUMNS + " FROM kasl.report_contact WHERE report_id = :id")
                .param("id", reportId)
                .query(this::map)
                .optional();
    }

    /**
     * 여러 신고의 연락처를 한 번의 조회로 읽는다(신고 기록 내려받기의 묶음). 연락처가 없는 신고는 빠진다.
     *
     * @return 신고 번호별 연락처
     */
    public Map<Long, Contact> findAll(Collection<Long> reportIds) {
        if (reportIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Contact> found = new HashMap<>();
        for (Contact contact : jdbcClient.sql("""
                SELECT %s
                  FROM kasl.report_contact
                 WHERE report_id IN (:ids)
                """.formatted(CONTACT_COLUMNS))
                .param("ids", reportIds)
                .query(this::map)
                .list()) {
            found.put(contact.reportId(), contact);
        }
        return found;
    }

    private static final String CONTACT_COLUMNS = """
            report_id, kind, sealed, locale, consent_version, consented_at, notice_due_on, notice_extended_until,
            result_notified_at""";

    private Contact map(ResultSet result, int rowNumber) throws SQLException {
        long reportId = result.getLong("report_id");
        ContactKind kind = ContactKind.valueOf(result.getString("kind"));
        Optional<String> plain = sealer.open(context(reportId), String.valueOf(result.getString("sealed")));
        Date dueOn = result.getDate("notice_due_on");
        Date extended = result.getDate("notice_extended_until");
        Timestamp notified = result.getTimestamp("result_notified_at");
        return new Contact(reportId, kind, plain.map(value -> parse(kind, value))
                .orElse(null), String.valueOf(result.getString("locale")),
                String.valueOf(result.getString("consent_version")),
                result.getTimestamp("consented_at")
                        .toInstant(),
                dueOn == null ? null : dueOn.toLocalDate(), extended == null ? null : extended.toLocalDate(),
                notified == null ? null : notified.toInstant());
    }

    private static FormalContact parse(ContactKind kind, String plain) {
        if (kind == ContactKind.RIGHTS_EMAIL) {
            return new FormalContact("", "", plain, null);
        }
        String[] parts = plain.split(SEPARATOR, -1);
        String birth = parts.length > 3 ? parts[3] : "";
        return new FormalContact(parts[0], parts.length > 1 ? parts[1] : "", parts.length > 2 ? parts[2] : "",
                birth.isEmpty() ? null : LocalDate.parse(birth));
    }

    /**
     * 신고 처리가 끝났다: 파기 시각을 정한다(이미 정했으면 그대로 둔다).
     */
    public void close(long reportId) {
        Instant now = clock.instant();
        jdbcClient.sql("""
                UPDATE kasl.report_contact
                   SET retain_until = CASE kind WHEN 'ILLEGAL_FILMING_FORMAL' THEN CAST(:formalUntil AS timestamptz)
                                       ELSE CAST(:rightsUntil AS timestamptz) END
                 WHERE report_id = :id AND retain_until IS NULL
                """)
                .param("formalUntil", Timestamp.from(KstTime.toDateTime(now)
                        .plus(FORMAL_RETENTION)
                        .toInstant()))
                .param("rightsUntil", Timestamp.from(now.plus(RIGHTS_EMAIL_RETENTION)))
                .param("id", reportId)
                .update();
    }

    /**
     * 처리 결과를 알렸다.
     */
    public void markNotified(long reportId) {
        jdbcClient.sql("""
                UPDATE kasl.report_contact SET result_notified_at = :now
                 WHERE report_id = :id AND result_notified_at IS NULL
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("id", reportId)
                .update();
    }

    /**
     * 처리 결과 통지의 기한을 늘린다. 두 번째 연장도 받는다. 읽은 뒤 다른 사람이 먼저 늘렸으면 늘리지 않는다.
     *
     * @param previousUntil
     *            읽었을 때의 연장 예정일. 늘린 적이 없으면 {@code null}
     * @return 늘렸으면 참. 그 사이에 다른 사람이 늘렸거나 이미 알렸으면 거짓
     */
    public boolean extend(long reportId, @Nullable LocalDate previousUntil, LocalDate until, String reason) {
        return jdbcClient.sql("""
                UPDATE kasl.report_contact
                   SET notice_extended_until = :until, notice_extension_reason = :reason, notice_extended_at = :now
                 WHERE report_id = :id AND kind = 'ILLEGAL_FILMING_FORMAL'
                   AND notice_extended_until IS NOT DISTINCT FROM CAST(:previous AS date)
                   AND result_notified_at IS NULL
                """)
                .param("until", Date.valueOf(until))
                .param("reason", reason)
                .param("now", Timestamp.from(clock.instant()))
                .param("previous", previousUntil == null ? null : Date.valueOf(previousUntil), Types.DATE)
                .param("id", reportId)
                .update() == 1;
    }

    /**
     * 처리 결과를 아직 알리지 않은 정식 신고 가운데 기한(연장했으면 연장한 날)이 {@code soon} 이전인 것의 수와 가장 이른 기한.
     */
    public DueCount noticesDue(LocalDate soon) {
        return jdbcClient.sql("""
                SELECT count(*), min(coalesce(notice_extended_until, notice_due_on)) FROM kasl.report_contact
                 WHERE kind = 'ILLEGAL_FILMING_FORMAL' AND result_notified_at IS NULL
                   AND coalesce(notice_extended_until, notice_due_on) <= :soon
                """)
                .param("soon", Date.valueOf(soon))
                .query(DueCount::ofDate)
                .single();
    }

    /**
     * 파기 시각이 된 연락처를 지운다. 실행 간격만큼 앞당겨 지워 실제 보관이 기한을 넘지 않게 한다.
     *
     * <p>
     * 처리가 끝나지 않은 신고(접수, 차단)의 연락처는 지우지 않는다: 파기 시각은 처리가 끝난 때에만 정하므로({@link #close}) 그런 행에는 보통 시각이 없지만, 시각이 잘못 들어가도 처리 결과를
     * 알릴 주소가 처리 전에 사라지지 않게 지우는 문장에서 신고의 상태를 다시 본다.
     *
     * @param heldReportIds
     *            자동 삭제 보류가 걸린 신고의 id. 그 신고의 연락처는 지우지 않는다
     * @return 지운 수
     */
    public int purgeExpired(Collection<Long> heldReportIds) {
        return jdbcClient.sql("""
                DELETE FROM kasl.report_contact c
                 WHERE c.retain_until <= :before AND c.report_id NOT IN (:held)
                   AND NOT EXISTS (SELECT 1 FROM kasl.report r
                                    WHERE r.id = c.report_id AND r.status IN ('OPEN', 'BLOCKED'))
                """)
                .param("held", heldReportIds.isEmpty() ? List.of(-1L) : List.copyOf(heldReportIds))
                .param("before", Timestamp.from(clock.instant()
                        .plus(PURGE_INTERVAL)))
                .update();
    }

    /** 신고인 연락처 암호문의 맥락(보류 사본이 풀 때도 쓴다). */
    static String context(long reportId) {
        return "report-contact:" + reportId;
    }

    /** 연락처의 종류. */
    public enum ContactKind {
        /** 불법촬영물 정식 신고·삭제요청서의 신고인. */
        ILLEGAL_FILMING_FORMAL,
        /** 권리침해 신고의 비회원 이메일. */
        RIGHTS_EMAIL
    }

    /**
     * 정식 신고인의 정보. 권리침해 신고의 연락처는 이메일만 채우고 나머지는 비워 돌려준다.
     *
     * @param name
     *            성명(기관·단체명)
     * @param phone
     *            휴대폰 번호(숫자만)
     * @param email
     *            이메일
     * @param birthDate
     *            생년월일(선택)
     */
    public record FormalContact(String name, String phone, String email, @Nullable LocalDate birthDate) {
    }

    /**
     * 저장된 연락처.
     *
     * @param reportId
     *            신고의 id
     * @param kind
     *            종류
     * @param value
     *            푼 내용. 풀 수 없으면 {@code null}
     * @param locale
     *            알림 메일의 언어
     * @param consentVersion
     *            동의 문구의 버전
     * @param consentedAt
     *            동의한 시각
     * @param noticeDueOn
     *            처리 결과를 알릴 기한(정식 신고만)
     * @param noticeExtendedUntil
     *            연장한 기한
     * @param resultNotifiedAt
     *            처리 결과를 알린 시각
     */
    public record Contact(long reportId, ContactKind kind, @Nullable FormalContact value, String locale,
            String consentVersion, Instant consentedAt, @Nullable LocalDate noticeDueOn,
            @Nullable LocalDate noticeExtendedUntil, @Nullable Instant resultNotifiedAt) {
    }
}
