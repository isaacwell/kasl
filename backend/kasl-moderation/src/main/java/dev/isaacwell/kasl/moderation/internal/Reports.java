package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.moderation.ObjectionStatus;
import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.moderation.ReportLookup.DeletionCause;
import dev.isaacwell.kasl.moderation.AuthorDisclosure;
import dev.isaacwell.kasl.moderation.AuthorMeasure;
import dev.isaacwell.kasl.moderation.IllegalFilmingIntake;
import dev.isaacwell.kasl.moderation.MeasureGround;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.ReportMeasureContext;
import dev.isaacwell.kasl.moderation.ReportReason;
import dev.isaacwell.kasl.moderation.ReportParticipants;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.moderation.TargetMeasure;
import dev.isaacwell.kasl.moderation.internal.ReportContacts.Contact;
import dev.isaacwell.kasl.moderation.internal.ReportContacts.FormalContact;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurgeGuard;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.retention.RestoredHoldGrace;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.security.IpHasher;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.status.OpsAlerts;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.moderation.OperatorMeasures;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import dev.isaacwell.kasl.i18n.TypeNames;

/**
 * 신고와 임시조치 ({@code kasl.report}).
 *
 * <ul>
 * <li>회원과 비회원이 방문자가 쓴 콘텐츠(회원 글, 댓글 등)를 신고한다. 신고한 사람은 회원 id나 IP의 해시로만 남긴다. 해시는 서버 비밀 값의 HMAC이고({@link IpHasher}), 신고를
 * 처리하고 {@link #IP_HASH_RETENTION} 안에 예약 작업이 비운다.
 * <li>불법촬영물 등의 신고는 세부 사유(별지 서식의 다섯 칸)를 받고 접수하는 트랜잭션에서 바로 차단한다. 관리자가 이미 살펴보고 차단을 풀었거나 조치하지 않기로 한 글은 같은 사유의 신고로 다시 자동
 * 차단하지 않는다. 비회원의 신고로 바로 막는 수에는 상한이 있고(신고인 하루, 사이트 전체 한 시간), 넘으면 접수만 하고 점검 알림과 운영 알림 메일로 지체 없이 확인하게 한다. 회원의 신고는 상한과 관계없이
 * 막는다. 정식 신고서를 갖추면 신고인마다 같은 수만큼 한 번 더 막고, 사이트 상한은 함께 센다. 접수 직후에만 정식 신고·삭제요청서(성명·휴대폰 번호·이메일·동의)를 이어서 받는다: 응답의 일회용 값으로
 * 묶는다.
 * <li>불법촬영물 사유로 막은 글은 "직접 확인했고 불법촬영물이 아니다"를 확인해야 풀 수 있다. 판단이 어려우면 방송미디어통신심의위원회에 심의를 요청하고 그동안 차단을 유지한다. "해당" 통보를 받은 글은 풀
 * 수 없고 지운다 (시행령 제30조의5 ⑤).
 * <li>정식 신고의 처리 결과는 신고일부터 14일 안에 알린다. 고시는 한 번의 연장을 허용한다(유통방지 고시 제5조 ③). 운영 주체의 법적 성격 질문 7이 "예"(사전조치의무사업자)인 사이트는 두 번째
 * 연장을 거부하고(409 {@code report-notice-extension-limit}), 그 밖의 사이트는 두 번째 연장도 받고 화면의 경고와 감사 기록({@code repeated})을 남긴다.
 * <li>관리자는 기관·단체의 삭제 요청을 신고로 등록할 수 있다. 등록하면 바로 막는다 (시행령 제30조의5 ①).
 * <li>관리자는 임시조치(처음 건 때부터 30일 이내의 접근 차단), 삭제, 조치하지 않음, 차단 해제 가운데 하나로 처리한다. 조치는 게시자와 신고인(회원 또는 연락처를 남긴 비회원)에게 메일로 알리고 감사
 * 로그에 남긴다.
 * <li>임시조치 기간이 끝나도 저절로 풀지 않는다: 끝나기 전과 끝난 뒤에 관리자가 삭제하거나 풀도록 점검 알림에 띄운다.
 * <li>처리 중인 신고가 있는 글을 작성자가 지우면 기능이 내용을 비우지 않고 잠가 둔다({@link #holdDeletion}). 사본은 만들지 않는다. 그 글의 신고가 모두 끝나는 트랜잭션에서
 * {@link ReportTarget#finishDeletion}으로 비운다. <b>신고 처리가 끝나기 전에는 저절로 비우지 않는다</b>: 삭제 요청 뒤
 * {@link #DELETE_HOLD_ALERT_AFTER}가 지나도록 처리하지 않으면 점검 알림과 운영 알림 메일로 알린다.
 * <li>같은 글을 막는 일과 푸는 일은 글마다 하나인 잠금({@link #lockTargets})으로 줄을 선다. 잠그는 순서는 어디서나 글의 잠금 → 그 글의 신고 행 → 글이다: 순서가 엇갈리면 서로
 * 기다리다 멈춘다.
 * <li>코어가 글을 영구 삭제하기 전에 묻는 확인 장치이기도 하다({@link #holdsPurge}): 그 글에 처리 중인 신고가 있으면 코어가 글을 남겨 두고, 처리가 끝나면 코어에 알려 마무리하게 한다.
 * </ul>
 */
public class Reports implements ReportLookup, OperatorMeasures, ContentPurgeGuard {

    private static final Logger log = LoggerFactory.getLogger(Reports.class);

    /** 다시 적용 기록의 종류: 신고 조치로 글을 막았다(임시조치, 불법촬영물 등의 즉시 차단). */
    public static final String REPLAY_BLOCK = "report.block";

    /** 다시 적용 기록의 종류: 신고 조치로 글을 지웠다. */
    public static final String REPLAY_REMOVE = "report.remove";

    /** 처리 내용의 최대 길이. */
    static final int MAX_NOTE_LENGTH = 1000;

    /** 신고 하나의 처리 이력으로 읽는 최대 건수. */
    private static final int MAX_HISTORY = 100;

    /** 임시조치 기간의 상한(일). 법정 상한(30일): 줄이는 것은 자유, 늘리면 위반. */
    static final int MAX_MEASURE_DAYS = ComplianceDefaults.TEMPORARY_MEASURE_MAX_DAYS;

    /** 관리자가 처리한 신고에 신고인의 IP 해시를 남겨 두는 기간의 법정 상한(5일): 줄이는 것은 자유, 늘리면 위반. 정리 작업은 실행 간격만큼 앞당겨 비운다. */
    static final Duration IP_HASH_RETENTION = ComplianceDefaults.MEMBER_REPORT_IP_HASH_RETENTION_MAX;

    /**
     * 삭제 요청을 받고도 이 기간이 지나도록 신고를 처리하지 않으면 알린다. 잠가 둔 내용은 신고 처리가 끝나기 전에는 저절로 비우지 않으므로(판단과 심의 요청에 쓸 원본이다), 지워 달라고 한 내용이 잊힌
     * 채 남지 않게 관리자에게 알리는 기준이다: 점검 알림은 이때부터 뜨고, 운영 알림 메일은 {@link #DELETE_HOLD_MAIL_INTERVAL}마다 간다. 법이 정한 값이 아니라 KASL이 고른
     * 값이라 {@code ComplianceDefaults}가 아니라 여기에 둔다.
     */
    public static final Duration DELETE_HOLD_ALERT_AFTER = Duration.ofDays(7);

    /** 오래 보존 중인 신고를 운영 알림 메일로 다시 알리는 간격. */
    public static final Duration DELETE_HOLD_MAIL_INTERVAL = Duration.ofDays(7);

    /** 운영 알림 메일의 종류. 메일 종류는 {@code ops.report-delete-hold}다. */
    public static final String DELETE_HOLD_ALERT_KIND = "report-delete-hold";

    /** 자동 삭제 보류에서 신고 하나를 가리키는 종류의 이름. */
    public static final String RETENTION_TYPE = "report";

    private static final String DELETE_HOLD_MAIL = "kasl.mail.ops.report-delete-hold.";

    /** 운영 알림 메일의 종류: 신고 처리가 끝났는데 남아 있던 잠가 둔 삭제를 매일 작업이 마무리했다. 메일 종류는 {@code ops.report-missed-finish}다. */
    public static final String MISSED_FINISH_ALERT_KIND = "report-missed-finish";

    private static final String MISSED_FINISH_MAIL = "kasl.mail.ops.report-missed-finish.";

    /** 정식 신고를 이어서 받을 수 있는 시간: 접수 직후에만 받는다. */
    static final Duration FORMAL_WINDOW = Duration.ofMinutes(30);

    /** 비회원 신고의 자동 차단 상한(신고인마다 하루)을 세는 종류 이름. */
    static final String GUEST_AUTO_BLOCK_REPORTER_KIND = "report-auto-block-guest";

    /** 비회원 신고의 자동 차단 상한(사이트 전체 한 시간)을 세는 종류 이름. */
    static final String GUEST_AUTO_BLOCK_SITE_KIND = "report-auto-block-site";

    /** 회원 신고의 자동 차단 상한(신고한 회원마다 하루)을 세는 종류 이름. */
    static final String MEMBER_AUTO_BLOCK_KIND = "report-auto-block-member";

    /** 비회원 신고의 자동 차단 상한(신고 대상이 정한 묶음마다 한 시간)을 세는 종류 이름. */
    static final String GUEST_AUTO_BLOCK_GROUP_KIND = "report-auto-block-group";

    /** 묶음({@link ReportTarget#autoBlockGroup})의 최대 길이. */
    private static final int MAX_AUTO_BLOCK_GROUP_LENGTH = 100;

    /** 정식 신고서를 받아 막는 수의 상한(처음 신고한 신고인마다 하루)을 세는 종류 이름. */
    static final String FORMAL_AUTO_BLOCK_REPORTER_KIND = "report-auto-block-formal";

    /**
     * 정식 신고의 접수 안내 메일의 한도(받는 주소마다). 신고서의 주소는 주인이 확인되지 않은 글자라, 남의 메일함을 채우는 데 쓰이지 않게 한다. 넘어도 신고는 그대로 받고 결과 통지는 보낸다.
     */
    static final RateLimitPolicy FORMAL_MAIL_POLICY = RateLimitPolicy.of("report-formal-mail", 3, Duration.ofDays(1));

    /** 자동 차단을 건너뛴 까닭: 관리자가 이미 판단한 글이다. */
    static final String SKIPPED_REVIEWED = "reviewed-before";

    /** 자동 차단을 건너뛴 까닭: 비회원 신고의 자동 차단 상한을 넘었다. */
    static final String SKIPPED_GUEST_LIMIT = "guest-limit";

    /** 자동 차단을 건너뛴 까닭: 회원 신고의 자동 차단 상한을 넘었다. */
    static final String SKIPPED_MEMBER_LIMIT = "member-limit";

    /** 자동 차단을 건너뛴 이유: 접수하면서 차단하지 않고 바로 알리기로 한 종류다({@link IllegalFilmingIntake#alertOnReceipt}). */
    static final String SKIPPED_TARGET_POLICY = "target-policy";

    /** 상한을 넘어 막지 않은 까닭 전부. 정식 신고서를 받으면 그때 막을 수 있는 신고다. */
    static final Set<String> SKIPPED_OVER_LIMIT = Set.of(SKIPPED_GUEST_LIMIT, SKIPPED_MEMBER_LIMIT);

    /** 정식 신고서를 받고도 막지 않은 까닭(감사 기록의 상세): 상한을 넘었다. */
    private static final String SKIPPED_FORMAL_LIMIT = "formal-limit";

    private static final String FORMAL_TARGET = """
            SELECT id, created_at, target_type, target_id, status, auto_block_skipped, reporter_ip_hash,
                   reporter_member_id
              FROM kasl.report
             WHERE formal_token_hash = :hash AND formal_token_expires_at > :now AND formal_at IS NULL
            """;

    private static final String SITE_KEY = "site";

    /** 아직 접수하지 않은 신고: 어느 신고의 id와도 같지 않다. */
    private static final long NO_REPORT = -1;

    private static final String UNKNOWN_REPORTER_KEY = "unknown";

    private static final int REPORTER_KEY_LENGTH = 32;

    /** 임시조치가 끝나기 며칠 전부터 점검 알림을 띄울지. 정식 신고의 처리 결과 기한에도 같은 날수를 쓴다. */
    static final int ALERT_DAYS_BEFORE = 3;

    private static final Set<AgencyChannel> AGENCY_CHANNELS = Set.of(AgencyChannel.EMAIL, AgencyChannel.DOCUMENT,
            AgencyChannel.PHONE, AgencyChannel.OTHER);

    private static final Set<AgencyChannel> PERSONAL_CHANNELS = Set.of(AgencyChannel.INQUIRY, AgencyChannel.EMAIL,
            AgencyChannel.PHONE, AgencyChannel.POST, AgencyChannel.OTHER);

    /** 아청법 제34조 ②의 신고의무 기관인지. */
    private final BooleanSupplier childProtectionReporter;

    /** 사전조치의무사업자인지(질문 7이 "예"만). 결과 통지 기한의 연장을 고시가 허용하는 횟수까지만 받는다. */
    private final BooleanSupplier preventiveMeasureDuty;

    /** 심의를 요청할 수 있는 사이트인지(부가통신사업자). 아니면 심의 요청을 받지 않고 관리자가 직접 판단한다. */
    private final BooleanSupplier illegalFilmingReview;

    private static final String COLUMNS = """
            r.id, r.target_type, r.target_id, r.reason, r.illegal_kinds, r.detail, r.reporter_member_id, r.agency_name,
            r.agency_channel, r.personal_channel, r.location, r.status, r.auto_blocked, r.auto_block_skipped,
            r.measure_until, r.measure_started_at,
            r.handled_by_name, r.handled_at, r.handle_note, r.created_at, r.formal_at, r.review_requested_on,
            r.review_replied_on, r.review_result, r.review_reason, r.delete_requested_at, r.delete_request_cause,
            r.version, r.legal_request_id, r.investigator_reported_on, r.investigator_agency, r.investigator_receipt,
            r.illegal, r.illegal_marked_at, r.origin, r.applicant_notified_on, r.applicant_notice_channel,
            r.applicant_notice_skip_reason, r.author_hide_notice, r.author_release_notice, c.report_id AS contact_id, c.notice_due_on,
            (SELECT ob.status FROM kasl.report_objection ob WHERE ob.report_id = r.id) AS objection_status,
            c.notice_extended_until, c.notice_extension_reason, c.result_notified_at, c.consent_version,
            EXISTS (SELECT 1 FROM kasl.report o WHERE o.target_type = r.target_type AND o.target_id = r.target_id
                       AND o.illegal) AS target_illegal,
            EXISTS (SELECT 1 FROM kasl.report o WHERE o.target_type = r.target_type AND o.target_id = r.target_id
                       AND o.status = 'BLOCKED') AS target_blocked,
            EXISTS (SELECT 1 FROM kasl.report o WHERE o.target_type = r.target_type AND o.target_id = r.target_id
                       AND o.status = 'BLOCKED' AND o.id <> r.id) AS other_blocked
            """;

    private static final String FROM = """
              FROM kasl.report r
              LEFT JOIN kasl.report_contact c ON c.report_id = r.id
            """;

    private final Supplier<List<ReportTarget>> targetSource;

    private final TypeNames typeNames;

    private final BooleanSupplier showBlockedTitles;

    private volatile @Nullable Map<String, ReportTarget> targetsByType;

    private final @Nullable ReportParticipants participants;

    private final ReportMails mails;

    private final IpHasher ipHasher;

    private final ReportContacts contacts;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final RateLimiter rateLimiter;

    private final Supplier<AutoBlockLimits> autoBlockLimits;

    private final KeyedHasher mailLimitHasher;

    private final Supplier<@Nullable ContentPurges> purges;

    private final Supplier<@Nullable RetentionHoldOperations> retentionHolds;

    private final RestoredHoldGrace holdGrace;

    private final ReportRemovals removals;

    private final @Nullable OpsAlerts opsAlerts;

    private final @Nullable ReportAutoBlockAlerts autoBlockAlerts;

    private final Runnable notBlockedAlert;

    private final JdbcClient jdbcClient;

    private final TargetMeasures targetMeasures;

    private final ReportObjections objections;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * 처리가 끝난 신고 행({@code kasl.report})의 보관 기간: <b>처리 완료일부터 사이트가 고른 처리 기록의 기간</b> (설정
     * {@code kasl.legal.records-retention-years}, 권장 3년). 유통방지 고시 제5조 ④("신고서와 처리결과를 3년간 보관")는 사전조치의무사업자가 불법촬영물등 신고(접수
     * 사유 {@code ILLEGAL_FILMING})에 지는 의무라, 그 사이트의 불법촬영물등 신고만 고른 값이 짧아도 3년이다({@link #illegalFilmingRecordRetention},
     * {@code RetentionChoices#illegalFilmingReportRecords()}). 법이 모든 사이트에 기간을 정하지 않아 사이트가 고르고, 그 뒤에는 보관 목적이 끝나므로 표준
     * 개인정보 보호지침(개인정보위 고시) 제10조 ①에 따라 지운다.
     *
     * <p>
     * 처리하지 않은 신고({@code OPEN})와 막아 둔 신고({@code BLOCKED}: 임시조치, 즉시 차단, 심의 중)는 기한이 없다. 처리가 끝난 신고(삭제, 조치하지 않음, 해제)만
     * {@code handled_at}부터 센다: 끝난 신고는 다시 조치할 수 없어 {@code handled_at}이 곧 처리 완료 시각이다.
     */
    private final Period recordRetention;

    /**
     * 불법촬영물등 신고의 보관 기간({@link #illegalFilmingRecordRetention})을 거는 신고 행의 조건(SQL, {@code kasl.report}의 열): 접수 사유가
     * 불법촬영물등이거나 다른 사유로 접수된 신고를 처리하면서 불법촬영물등으로 확인해 표시했다(생성 열 {@code illegal}). 처리 결과와 접수 경로와 관계없다. 이 조건은 여기에만 둔다:
     * 파기({@link #purgeRecords()})가 쓰고, 처리방침 사실과 화면은 기간 값만 쓴다.
     */
    static final String ILLEGAL_FILMING_RECORD = "illegal";

    /**
     * 불법촬영물등 신고(접수 사유 {@code ILLEGAL_FILMING})의 보관 기간: 사전조치의무사업자면 고른 값과 3년 가운데 긴 것, 아니면 {@link #recordRetention}과 같다.
     * 처리 결과(조치하지 않음 포함)와 접수 경로(관리자 대리 등록 포함)와 관계없다.
     */
    private final Period illegalFilmingRecordRetention;

    private final String baseUrl;

    private final ReportLocations locations;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param targets
     *            신고를 받을 수 있는 콘텐츠(기능이 등록한 것)
     * @param participants
     *            회원 모듈의 연결(로그인한 신고인, 회원의 알림 주소). 회원 모듈이 없으면 {@code null}
     * @param mails
     *            메일
     * @param ipHasher
     *            비회원 신고인의 IP 해시({@code kasl.report.ip-hash})
     * @param contacts
     *            신고인의 연락처
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param rateLimiter
     *            자동 차단 상한과 접수 안내 메일의 한도를 센다
     * @param mailLimitHasher
     *            접수 안내 메일의 한도를 세는 주소의 키({@code kasl.report.mail-limit}). 횟수 제한 표에 주소를 그대로 두지 않는다
     * @param autoBlockLimits
     *            불법촬영물 등 신고로 바로 막는 글의 수의 상한. 관리자가 사이트 설정에서 바꾸므로 신고마다 다시 읽는다
     * @param retentionHolds
     *            자동 삭제 보류. 쓸 때 꺼낸다. 없으면 보류를 보지 않는다
     * @param holdGrace
     *            백업에서 복원한 뒤 보류를 다시 등록할 때까지 자동 삭제를 멈추는 기간
     * @param removals
     *            신고 삭제에 딸린 처리: 불법촬영물등의 같은 이미지 격리와 보류 사본의 열람 제한 표시
     * @param purges
     *            코어의 영구 삭제 확인. 신고 처리가 끝나면 남겨 둔 글을 마무리하라고 알린다. 쓸 때 꺼낸다(코어가 이 빈을 확인 장치로 꺼낸다). 콘텐츠 영역이 없는 실행 모드에서는
     *            {@code null}을 낸다
     * @param opsAlerts
     *            운영 알림 메일. 없으면 오래 보존 중인 신고를 메일로 알리지 않는다(점검 알림은 뜬다)
     * @param autoBlockAlerts
     *            접수하면서 바로 차단한 신고의 운영 알림. 운영 알림이 없는 구성이면 {@code null}
     * @param notBlockedAlert
     *            차단하지 않고 알리기로 한 종류의 신고를 접수한 직후 부른다({@link ReportDeadlineAlerts#alertNotBlockedNow()})
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     * @param recordRetention
     *            처리가 끝난 신고 행의 보관 기간(사이트가 고른 처리 기록의 값)
     * @param illegalFilmingRecordRetention
     *            처리가 끝난 불법촬영물등 신고의 보관 기간(사전조치의무사업자면 3년 하한)
     * @param baseUrl
     *            사이트의 주소(끝의 빗금 없음). 메일에 적는 주소에서 언어 접두어를 넣을 자리를 찾는다
     * @param locations
     *            신고된 글의 게시 위치
     * @param objections
     *            조치에 대한 게시자의 의견
     * @param preventiveMeasureDuty
     *            사전조치의무사업자인지(질문 7이 "예"만). 결과 통지 기한의 두 번째 연장을 거부한다
     * @param illegalFilmingReview
     *            방송미디어통신심의위원회에 심의를 요청할 수 있는 사이트인지(부가통신사업자)
     */
    public Reports(Supplier<List<ReportTarget>> targets, @Nullable ReportParticipants participants, ReportMails mails,
            IpHasher ipHasher, ReportContacts contacts, AuditLog auditLog, ReplayLog replayLog,
            RateLimiter rateLimiter, KeyedHasher mailLimitHasher, Supplier<AutoBlockLimits> autoBlockLimits,
            Supplier<@Nullable ContentPurges> purges, Supplier<@Nullable RetentionHoldOperations> retentionHolds,
            RestoredHoldGrace holdGrace, ReportRemovals removals, @Nullable OpsAlerts opsAlerts,
            @Nullable ReportAutoBlockAlerts autoBlockAlerts, Runnable notBlockedAlert, JdbcClient jdbcClient,
            TransactionTemplate transaction, Clock clock, Period recordRetention, Period illegalFilmingRecordRetention,
            String baseUrl, ReportLocations locations, ReportObjections objections,
            BooleanSupplier childProtectionReporter,
            BooleanSupplier preventiveMeasureDuty,
            BooleanSupplier illegalFilmingReview, TypeNames typeNames, BooleanSupplier showBlockedTitles) {
        this.childProtectionReporter = childProtectionReporter;
        this.preventiveMeasureDuty = preventiveMeasureDuty;
        this.illegalFilmingReview = illegalFilmingReview;
        this.typeNames = typeNames;
        this.showBlockedTitles = showBlockedTitles;
        this.purges = purges;
        this.retentionHolds = retentionHolds;
        this.holdGrace = holdGrace;
        this.removals = removals;
        this.opsAlerts = opsAlerts;
        this.autoBlockAlerts = autoBlockAlerts;
        this.notBlockedAlert = notBlockedAlert;
        this.targetSource = targets;
        this.participants = participants;
        this.mails = mails;
        this.ipHasher = ipHasher;
        this.contacts = contacts;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.rateLimiter = rateLimiter;
        this.autoBlockLimits = autoBlockLimits;
        this.mailLimitHasher = mailLimitHasher;
        this.jdbcClient = jdbcClient;
        this.objections = objections;
        this.targetMeasures = new TargetMeasures(jdbcClient, objections, clock);
        this.transaction = transaction;
        this.clock = clock;
        this.recordRetention = recordRetention;
        this.illegalFilmingRecordRetention = illegalFilmingRecordRetention;
        this.baseUrl = baseUrl;
        this.locations = locations;
    }

    /**
     * 종류별 신고 대상. 처음 쓸 때 꺼내 확인한다: 신고 대상인 기능이 {@link ReportLookup}(이 빈)을 주입받으므로 만들 때 꺼내면 빈이 순환한다. 앱이 시작할 때
     * {@link #targetTypes}가 한 번 불려 잘못된 종류는 시작에서 막힌다.
     */
    private Map<String, ReportTarget> targets() {
        Map<String, ReportTarget> known = targetsByType;
        if (known != null) {
            return known;
        }
        Map<String, ReportTarget> byType = new LinkedHashMap<>();
        for (ReportTarget target : targetSource.get()) {
            if (!target.type()
                    .matches("[a-z][a-z0-9-]{0,49}") || byType.put(target.type(), target) != null) {
                throw new IllegalStateException("신고 대상의 종류가 규칙을 어기거나 두 번 등록됐습니다: " + target.type());
            }
            // 잘못 선언한 값(이유가 없는 제외·알림, 제외할 수 없는 사유)은 만들 때 예외를 내므로 시작할 때 드러나게 한 번 읽는다
            target.reasons();
            target.illegalFilmingIntake();
        }
        targetsByType = byType;
        return byType;
    }

    /**
     * 신고를 받을 수 있는 콘텐츠의 종류(등록한 순서).
     */
    public List<String> targetTypes() {
        return List.copyOf(targets().keySet());
    }

    /**
     * 불법촬영물 등 신고를 접수하면서 차단하지 않고 바로 알리기로 한 종류({@link IllegalFilmingIntake#alertOnReceipt}).
     */
    public List<AlertOnReceiptType> alertOnReceiptTypes() {
        List<AlertOnReceiptType> types = new ArrayList<>();
        for (ReportTarget target : targets().values()) {
            if (target.illegalFilmingIntake() instanceof IllegalFilmingIntake.AlertOnReceipt alert) {
                types.add(new AlertOnReceiptType(target.type(), typeNames.name(target.type()), alert.reason()));
            }
        }
        return types;
    }

    /**
     * 차단하지 않고 알리기로 한 종류가 있는데 운영 알림 메일을 받는 사람이 없는지. 그동안은 그 종류도 접수하면서 바로 차단한다.
     */
    public boolean alertRecipientUnset() {
        return !alertable() && !alertOnReceiptTypes().isEmpty();
    }

    private boolean alertable() {
        return opsAlerts != null && opsAlerts.recipientCount() > 0;
    }

    /** 이 종류의 불법촬영물 등 신고를 차단하지 않고 접수하는지. 알릴 사람이 없으면 선언과 관계없이 차단한다: 아무도 모르는 접수로는 "지체 없이"를 지킬 수 없다. */
    private boolean alertsOnly(ReportTarget target) {
        return target.illegalFilmingIntake() instanceof IllegalFilmingIntake.AlertOnReceipt && alertable();
    }

    /** 커밋한 뒤 바로 알린다. 실패해도 접수는 끝났다: 매시 작업이 다시 알린다. */
    private void alertNotBlocked() {
        try {
            notBlockedAlert.run();
        } catch (RuntimeException e) {
            log.error("차단하지 않은 불법촬영물 등 신고의 운영 알림을 보내지 못했습니다. 매시 작업이 다시 알립니다", e);
        }
    }

    // ---- 신고 ----

    /**
     * 이 종류가 받는 신고 사유. 신고 화면이 선택 목록에 표시한다.
     *
     * @throws InvalidInputException
     *             모르는 종류일 때
     */
    public ReportOptionsView options(String targetType) {
        ReportTarget target = targets().get(targetType);
        if (target == null) {
            throw InvalidInputException.of("targetType", "kasl.report.error.target");
        }
        return new ReportOptionsView(target.reasons()
                .accepted());
    }

    /**
     * 신고를 받는다. 같은 사람이 같은 글을 처리 전에 다시 신고하면 새로 쌓지 않는다(응답은 같다). 불법촬영물 등의 신고는 앞 신고도 불법촬영물 등일 때만 묶는다. 다만 앞 신고에 없던 연락처(권리침해의
     * 이메일)는 그 신고에 더하고, 불법촬영물 신고면 그 신고에 정식 신고를 이어 낼 일회용 값을 새로 준다.
     *
     * <p>
     * 불법촬영물 등 신고가 자동 차단 상한(비회원과 회원이 따로다)을 넘으면 접수만 하고 막지 않는다. 응답은 상한 안의 신고와 같다: 신고인에게 상한을 드러내지 않는다.
     *
     * @param reporterId
     *            로그인한 회원의 id. 비회원이면 {@code null}
     * @param ip
     *            신고한 사람의 IP. 해시로만 남긴다
     * @throws InvalidInputException
     *             모르는 종류이거나, 그 종류가 받지 않는 사유이거나, 없는 글(회원 전용 대상에 비회원이 낸 신고는 빼고: {@link ReportTarget#visibility}), 불법촬영물
     *             신고에 세부 사유가 없거나, 이메일을 주고 동의하지 않았을 때
     */
    public ReportReceipt report(ReportRequest request, @Nullable Long reporterId,
            @Nullable String ip) {
        ReportTarget target = targets().get(request.targetType());
        if (target == null) {
            throw InvalidInputException.of("targetType", "kasl.report.error.target");
        }
        if (!target.reasons()
                .accepts(request.reason())) {
            throw InvalidInputException.of("reason", "kasl.report.error.reason-not-accepted");
        }
        boolean illegal = request.reason() == ReportReason.ILLEGAL_FILMING;
        Set<IllegalFilmingKind> kinds = kinds(request.illegalKinds());
        if (illegal && kinds.isEmpty()) {
            throw InvalidInputException.of("illegalKinds", "kasl.report.error.illegal-kinds");
        }
        if (!illegal && !kinds.isEmpty()) {
            // 세부 사유는 불법촬영물등 신고에만 받는다(다른 사유의 신고는 관리자가 처리하면서 표시한다)
            throw InvalidInputException.of("illegalKinds", "kasl.report.error.illegal-kinds-not-allowed");
        }
        // 권리침해 신고의 연락받을 이메일은 비회원에게만 받는다(회원은 계정 이메일로 알린다).
        String given = request.reason() == ReportReason.RIGHTS_INFRINGEMENT && reporterId == null
                ? blankToNull(request.email())
                : null;
        String email = given == null ? null : requireEmail(given);
        if (email != null && !Boolean.TRUE.equals(request.emailConsent())) {
            throw InvalidInputException.of("emailConsent", "kasl.report.error.email-consent");
        }
        Instant now = clock.instant();
        String detail = blankToNull(request.detail());
        String locale = mails.locale(request.locale() == null ? "" : request.locale())
                .toLanguageTag();
        // 비회원은 방문자 하나의 단위(IPv4 주소, IPv6 /64)로 묶는다.
        List<String> ipHashes = reporterId != null || ip == null
                ? List.of()
                : List.of(ipHasher.hashVisitor(ip));
        String ipHash = ipHashes.isEmpty() ? null : ipHashes.getFirst();
        String formalToken = illegal ? newToken() : null;
        Instant formalUntil = illegal ? now.plus(FORMAL_WINDOW) : null;
        if (reporterId == null && target.visibility()
                .membersOnly() && !target.reportableBy(request.targetId(), null)) {
            // 회원 전용 대상: 비회원에게 글이 있는지 드러내지 않는다. 저장하지 않고 있는 글과 같은 모양으로 답한다
            // (정식 신고서 값은 어디에도 맞지 않는다).
            return new ReportReceipt(now, formalToken, formalUntil, reviewProvision());
        }
        // 상한은 접수 트랜잭션 밖에서 센다: 세는 일은 따로 커밋하므로(RateLimiter) 안에서 세면 요청 하나가 DB 연결 둘을 겹쳐 잡는다.
        boolean alertsOnly = illegal && alertsOnly(target);
        boolean limited = illegal && !alertsOnly && wouldAutoBlock(target, request, reporterId, ipHashes)
                && !blockedByOther(request.targetType(), request.targetId(), NO_REPORT)
                && !autoBlockAllowed(false, reporterId, ipHash, target, request.targetId());
        Received received = transaction.execute(status -> {
            if (illegal) {
                // 막을지 정하는 값(관리자가 이미 판단했는지)을 읽기 전에 잠근다: 관리자가 푸는 중이면 그 판단이 커밋된 뒤에 읽는다
                lockTarget(request.targetType(), request.targetId());
            }
            // 없는 글과 신고하는 사람에게 보이지 않는 글은 같은 400이다
            if (!target.reportableBy(request.targetId(), reporterId)) {
                throw InvalidInputException.of("targetId", "kasl.report.error.target");
            }
            Optional<Long> earlier = openReportOf(request, reporterId, ipHashes);
            if (earlier.isPresent()) {
                long id = earlier.get();
                if (email != null && !contacts.exists(id)) {
                    contacts.saveRightsEmail(id, email, locale);
                }
                return new Received(illegal && formalToken != null && formalUntil != null && issueFormalToken(id,
                        formalToken, formalUntil), false);
            }
            // 불법촬영물 등은 판단을 기다리지 않고 바로 막는다. 풀지 지울지는 관리자가 정한다.
            // 관리자가 이미 살펴본 글이면 다시 자동으로 막지 않고 접수로만 받는다.
            // 자동 차단 상한을 넘었으면 접수만 하고 점검 알림으로 지체 없이 확인하게 한다.
            boolean reviewed = illegal && reviewedBefore(request.targetType(), request.targetId());
            boolean urgent = illegal && !reviewed && !limited && !alertsOnly;
            String notBlocked = alertsOnly
                    ? SKIPPED_TARGET_POLICY
                    : reporterId == null ? SKIPPED_GUEST_LIMIT : SKIPPED_MEMBER_LIMIT;
            String skipped = !illegal || urgent ? null : reviewed ? SKIPPED_REVIEWED : notBlocked;
            BeforeHide before = null;
            if (urgent) {
                ReportMeasureContext measure = measure(MeasureGround.REPORT, request.reason(), true, true, null,
                        request.targetType(), request.targetId(), null);
                before = block(target, request.targetId(), measure);
                recordMeasure(REPLAY_BLOCK, request.targetType(), request.targetId(), request.reason(), measure, before
                        .notice());
            }
            long id = insert(request.targetType(), request.targetId(), request.reason(), kinds, detail, reporterId,
                    ipHash, urgent ? ReportStatus.BLOCKED : ReportStatus.OPEN, urgent, null, null, null, now, target);
            if (skipped != null) {
                markAutoBlockSkipped(id, skipped);
            }
            if (before != null) {
                tellHidden(id, target, request.targetId(), before);
                recordAutoBlock(now);
            }
            if (formalToken != null && formalUntil != null) {
                issueFormalToken(id, formalToken, formalUntil);
            }
            if (email != null) {
                contacts.saveRightsEmail(id, email, locale);
            }
            auditLog.record(AuditEntry.builder(ReportAuditAction.CREATE)
                    .actor(reporterId == null
                            ? AuditActor.system("report")
                            : AuditActor.member(reporterId, null))
                    .target(ReportLookup.SUBJECT_TYPE, id)
                    .detail("targetType", request.targetType())
                    .detail("targetId", request.targetId())
                    .detail("reason", request.reason()
                            .name())
                    .detail("illegalKinds", kinds.isEmpty() ? null : names(kinds))
                    .detail("autoBlocked", urgent)
                    .detail("autoBlockSkipped", skipped)
                    .detail("contact", email == null ? null : "email")
                    .build());
            return new Received(true, SKIPPED_TARGET_POLICY.equals(skipped));
        });
        if (received != null && received.alert()) {
            alertNotBlocked();
        }
        boolean withToken = illegal && received != null && received.issued();
        return new ReportReceipt(now, withToken ? formalToken : null, withToken ? formalUntil : null,
                reviewProvision());
    }

    /**
     * 심의를 요청할 때 정식 신고서의 정보를 방송미디어통신심의위원회에 보낼 수 있는 사이트인지.
     */
    public boolean reviewProvision() {
        return illegalFilmingReview.getAsBoolean();
    }

    /**
     * 정식 신고서가 지금 보이는 동의 문구의 버전.
     */
    public String formalConsentVersion() {
        return reviewProvision()
                ? ReportContacts.FORMAL_CONSENT_VERSION
                : ReportContacts.FORMAL_CONSENT_VERSION_NO_REVIEW;
    }

    /**
     * 이 불법촬영물 등 신고가 접수되면 글을 바로 막게 되는지: 있는 글이고, 같은 사람의 처리 전 신고에 묶이지 않고, 관리자가 이미 판단한 글이 아니다. 막지 않을 신고가 상한을 쓰지 않게 세기 전에
     * 본다.
     */
    private boolean wouldAutoBlock(ReportTarget target, ReportRequest request, @Nullable Long reporterId,
            List<String> ipHashes) {
        return target.reportableBy(request.targetId(), reporterId)
                && openReportOf(request, reporterId, ipHashes).isEmpty()
                && !reviewedBefore(request.targetType(), request.targetId());
    }

    /**
     * 자동 차단 하나를 세고 상한 안인지 돌려준다. 회원은 회원마다, 비회원은 신고인마다와 사이트 전체로 센다. 회원의 신고는 사이트 전체의 몫을 쓰지 않는다. 비회원의 키는 IP 해시의 앞부분이다(횟수 제한
     * 표에 신고 기록과 같은 값이 남지 않게).
     *
     * <p>
     * 이미 상한에 닿았으면 더하지 않고 거절한다: 센 수가 바로 막은 글의 수로 남아, 관리자가 상한을 늘리면 늘린 만큼 바로 더 막는다. 마지막 판정은 세는 문장 하나가
     * 하므로({@link RateLimiter#hit}) 동시에 몰린 신고도 상한을 넘겨 막지 못한다.
     *
     * @param formal
     *            정식 신고서를 받아 막는 것인지. 신고인마다의 상한은 간편 신고와 같은 값으로 따로 센다
     */
    private boolean autoBlockAllowed(boolean formal, @Nullable Long memberId, @Nullable String ipHash,
            ReportTarget target, long targetId) {
        AutoBlockLimits limits = autoBlockLimits.get();
        if (memberId != null) {
            RateLimitPolicy member = RateLimitPolicy.of(formal
                    ? FORMAL_AUTO_BLOCK_REPORTER_KIND
                    : MEMBER_AUTO_BLOCK_KIND, limits.memberPerDay(), Duration.ofDays(1));
            String memberKey = "member:" + memberId;
            return rateLimiter.peek(member, memberKey)
                    .allowed()
                    && rateLimiter.hit(member, memberKey)
                            .allowed();
        }
        RateLimitPolicy reporter = RateLimitPolicy.of(formal
                ? FORMAL_AUTO_BLOCK_REPORTER_KIND
                : GUEST_AUTO_BLOCK_REPORTER_KIND, limits.guestPerReporterDay(), Duration.ofDays(1));
        RateLimitPolicy site = RateLimitPolicy.of(GUEST_AUTO_BLOCK_SITE_KIND, limits.guestPerSiteHour(),
                Duration.ofHours(1));
        String reporterKey = ipHash == null
                ? UNKNOWN_REPORTER_KEY
                : ipHash.substring(0, Math.min(REPORTER_KEY_LENGTH, ipHash.length()));
        String group = autoBlockGroup(target, targetId);
        RateLimitPolicy perGroup = RateLimitPolicy.of(GUEST_AUTO_BLOCK_GROUP_KIND, limits.guestPerGroupHour(), Duration
                .ofHours(1));
        return rateLimiter.peek(reporter, reporterKey)
                .allowed()
                && (group == null || rateLimiter.peek(perGroup, group)
                        .allowed())
                && rateLimiter.peek(site, SITE_KEY)
                        .allowed()
                && rateLimiter.hit(reporter, reporterKey)
                        .allowed()
                && (group == null || rateLimiter.hit(perGroup, group)
                        .allowed())
                && rateLimiter.hit(site, SITE_KEY)
                        .allowed();
    }

    /** 상한을 따로 세는 묶음의 키({@code 종류:묶음}). 대상이 묶음을 정하지 않았으면 {@code null}. */
    private static @Nullable String autoBlockGroup(ReportTarget target, long targetId) {
        String group = target.autoBlockGroup(targetId);
        if (group == null) {
            return null;
        }
        if (group.isBlank() || group.length() > MAX_AUTO_BLOCK_GROUP_LENGTH) {
            throw new IllegalStateException("신고 대상 " + target.type() + "의 autoBlockGroup은 1자에서 "
                    + MAX_AUTO_BLOCK_GROUP_LENGTH + "자까지여야 합니다");
        }
        return target.type() + ":" + group;
    }

    /** 접수하면서 바로 차단한 것을 운영 알림 대기열에 넣는다. */
    private void recordAutoBlock(Instant now) {
        ReportAutoBlockAlerts alerts = autoBlockAlerts;
        if (alerts != null) {
            alerts.record(now);
        }
    }

    private void markAutoBlockSkipped(long id, String skipped) {
        jdbcClient.sql("UPDATE kasl.report SET auto_block_skipped = :skipped WHERE id = :id")
                .param("skipped", skipped)
                .param("id", id)
                .update();
    }

    /**
     * 법적 요청의 기록에 남기는 글의 위치: 사이트 안의 글이면 경로 그대로, 다른 도메인의 글이면 전체 주소.
     *
     * @throws ReportLocationRejectedException
     *             기능이 준 전체 주소를 받지 않을 때
     */
    @Nullable
    String requestLocation(ReportTarget target, long targetId) {
        String location = locations.require(target, targetId)
                .url();
        return target.publicAddress(targetId) == null ? target.publicPath(targetId) : location;
    }

    /**
     * 기능이 준 전체 주소를 받지 않아 위치 없이 접수한 신고 가운데 처리를 마치지 않은 것의 수.
     */
    public int locationRejectedCount() {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.report WHERE location_rejected AND status IN ('OPEN', 'BLOCKED')
                """)
                .query(Integer.class)
                .single();
    }

    /**
     * 메일에 적는 글의 전체 주소: 받는 사람이 그 글을 여는 언어의 화면({@link ReportTarget#pageLocale}). 신고·요청의 기록에 남긴 위치는 바꾸지 않는다.
     *
     * @param location
     *            기록에 남긴 위치. 사이트 안의 경로나 전체 주소다
     * @param reader
     *            받는 사람의 언어
     */
    @Nullable
    String mailAddress(@Nullable String location, String targetType, long targetId, Locale reader) {
        String path = location != null && location.startsWith(baseUrl + "/")
                ? location.substring(baseUrl.length())
                : location;
        if (path == null || !path.startsWith("/")) {
            return path;
        }
        ReportTarget target = targets().get(targetType);
        Locale page = target == null ? null : target.pageLocale(targetId, reader);
        return baseUrl + (page == null ? "" : mails.pathPrefix(page)) + path;
    }

    private long insert(String targetType, long targetId, ReportReason reason, Set<IllegalFilmingKind> kinds,
            @Nullable String detail, @Nullable Long reporterId, @Nullable String ipHash, ReportStatus status,
            boolean autoBlocked, @Nullable String agencyName, @Nullable AgencyChannel agencyChannel,
            @Nullable AgencyChannel personalChannel, Instant now, ReportTarget target) {
        ReportOrigin origin = ReportOrigin.REPORT;
        if (personalChannel != null) {
            origin = ReportOrigin.PERSONAL;
        } else if (agencyName != null) {
            origin = ReportOrigin.AGENCY;
        }
        return insert(targetType, targetId, reason, kinds, detail, reporterId, ipHash, status, autoBlocked, agencyName,
                agencyChannel, personalChannel, now, target, origin);
    }

    private long insert(String targetType, long targetId, ReportReason reason, Set<IllegalFilmingKind> kinds,
            @Nullable String detail, @Nullable Long reporterId, @Nullable String ipHash, ReportStatus status,
            boolean autoBlocked, @Nullable String agencyName, @Nullable AgencyChannel agencyChannel,
            @Nullable AgencyChannel personalChannel, Instant now, ReportTarget target, ReportOrigin origin) {
        // 방문자의 신고는 위치를 받지 못해도 접수한다. 관리자의 등록과 조치는 앞에서 거절했다
        ReportLocations.Location location = locations.of(target, targetId);
        return jdbcClient.sql("""
                INSERT INTO kasl.report (target_type, target_id, reason, illegal_kinds, detail,
                                                reporter_member_id, reporter_ip_hash, agency_name, agency_channel,
                                                personal_channel, location, status, auto_blocked, created_at,
                                                blocked_at, origin, location_rejected)
                VALUES (:type, :targetId, :reason, :kinds, :detail, :reporterId, :ipHash, :agencyName, :agencyChannel,
                        :personalChannel, :location, :status, :autoBlocked, :now,
                        CASE WHEN :status = 'BLOCKED' THEN CAST(:now AS timestamptz) END, :origin,
                        :locationRejected)
                RETURNING id
                """)
                .param("origin", origin.name())
                .param("type", targetType)
                .param("targetId", targetId)
                .param("reason", reason.name())
                .param("kinds", kinds.isEmpty() ? null : names(kinds).toArray(String[]::new))
                .param("detail", detail)
                .param("reporterId", reporterId)
                .param("ipHash", ipHash)
                .param("agencyName", agencyName)
                .param("agencyChannel", agencyChannel == null ? null : agencyChannel.name())
                .param("personalChannel", personalChannel == null ? null : personalChannel.name())
                .param("location", location.url())
                .param("locationRejected", location.rejected())
                .param("status", status.name())
                .param("autoBlocked", autoBlocked)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    private boolean issueFormalToken(long id, String token, Instant until) {
        return jdbcClient.sql("""
                UPDATE kasl.report SET formal_token_hash = :hash, formal_token_expires_at = :until
                 WHERE id = :id AND formal_at IS NULL AND status IN ('OPEN', 'BLOCKED')
                """)
                .param("hash", sha256(token))
                .param("until", Timestamp.from(until))
                .param("id", id)
                .update() == 1;
    }

    /**
     * 같은 사람이 같은 글에 낸 처리 전의 신고. 새 신고가 불법촬영물 등이면 앞 신고도 불법촬영물 등일 때만 묶는다: 사유가 다른 앞 신고(예: 스팸)에 묶으면 즉시 차단과 긴급 알림이 일어나지 않는다.
     * 불법촬영물이 아닌 새 신고는 사유와 관계없이 묶는다.
     */
    private Optional<Long> openReportOf(ReportRequest request, @Nullable Long reporterId,
            List<String> ipHashes) {
        if (reporterId == null && ipHashes.isEmpty()) {
            return Optional.empty();
        }
        return jdbcClient.sql("""
                SELECT id FROM kasl.report
                 WHERE target_type = :type AND target_id = :targetId AND handled_at IS NULL
                   AND (reporter_member_id = :reporterId OR reporter_ip_hash IN (:ipHashes))
                   AND (:illegal = false OR reason = 'ILLEGAL_FILMING')
                 ORDER BY id LIMIT 1
                """)
                .param("type", request.targetType())
                .param("targetId", request.targetId())
                .param("illegal", request.reason() == ReportReason.ILLEGAL_FILMING)
                .param("reporterId", reporterId)
                // 빈 목록은 IN에 넣을 수 없어 어떤 해시와도 같지 않은 값을 넣는다.
                .param("ipHashes", ipHashes.isEmpty() ? List.of("") : ipHashes)
                .query(Long.class)
                .optional();
    }

    /**
     * 관리자가 불법촬영물등 신고(처리 중에 표시한 신고 포함)를 살펴보고 이 글의 차단을 풀었거나 조치하지 않기로 한 적이 있는지.
     */
    private boolean reviewedBefore(String targetType, long targetId) {
        Integer reviewed = jdbcClient.sql("""
                SELECT count(*) FROM kasl.report
                 WHERE target_type = :type AND target_id = :targetId AND illegal
                   AND status IN ('RESTORED', 'DISMISSED')
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query(Integer.class)
                .single();
        return reviewed > 0;
    }

    /**
     * 불법촬영물 신고에 이어 정식 신고·삭제요청서를 받는다. 신고 직후에 받은 일회용 값으로만 낼 수 있다: 익명 신고는 나중에 그 신고로 돌아올 수 없다.
     *
     * <p>
     * 자동 차단 상한을 넘어 막지 않았던 신고면 이때 막는다: 같은 날 여러 글을 신고한 피해자가 사람의 확인을 기다리지 않게 한다. 신고서의 성명·연락처는 확인하지 않은 글자라 이 차단도 센다(신고인마다
     * 하루 같은 수를 간편 신고와 따로, 비회원이면 사이트 전체의 몫은 간편 신고와 함께). 상한을 넘었거나 그사이 관리자가 판단한 글이면 접수만 한다. 응답은 어느 경우에도 같다.
     *
     * @throws InvalidInputException
     *             일회용 값이 맞지 않거나 기한이 지났을 때(필드 {@code token})
     */
    public ReportFormalReceipt submitFormal(ReportFormalRequest request) {
        Instant now = clock.instant();
        FormalContact contact = new FormalContact(request.name()
                .strip(),
                request.phone()
                        .replaceAll("[^0-9]", ""),
                requireEmail(request.email()),
                request.birthDate());
        String locale = mails.locale(request.locale() == null ? "" : request.locale())
                .toLanguageTag();
        String tokenHash = sha256(request.token());
        FormalTarget seen = formalTarget(FORMAL_TARGET, tokenHash, now);
        // 상한과 메일의 한도는 트랜잭션 밖에서 센다: 세는 일은 따로 커밋하므로(RateLimiter) 안에서 세면 요청 하나가 DB 연결 둘을 겹쳐 잡는다.
        // 세고 나서 접수가 실패하면 몫 하나가 그냥 쓰인다(덜 막는 쪽이다)
        ReportTarget seenTarget = targets().get(seen.targetType());
        boolean allowed = seenTarget != null && blocksOnFormal(seen) && (blockedByOther(seen.targetType(), seen
                .targetId(), seen.id())
                || autoBlockAllowed(true, seen.reporterMemberId(), seen.reporterIpHash(), seenTarget, seen
                        .targetId()));
        boolean mailed = rateLimiter.hit(FORMAL_MAIL_POLICY, mailLimitHasher.hash(contact.email()
                .toLowerCase(Locale.ROOT)))
                .allowed();
        FormalReceived received = transaction.execute(status -> {
            lockTarget(seen.targetType(), seen.targetId());
            FormalTarget report = formalTarget(FORMAL_TARGET + " FOR UPDATE", tokenHash, now);
            long id = report.id();
            LocalDate due = KstTime.toDate(report.createdAt())
                    .plusDays(ComplianceDefaults.ILLEGAL_FILMING_RESULT_NOTICE_DAYS);
            contacts.saveFormal(id, contact, locale, formalConsentVersion(), due);
            jdbcClient.sql("""
                    UPDATE kasl.report
                       SET formal_at = :now, formal_token_hash = NULL, formal_token_expires_at = NULL
                     WHERE id = :id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
            boolean eligible = blocksOnFormal(report);
            boolean blocked = eligible && allowed;
            if (blocked) {
                blockSkippedOnFormal(report);
                recordAutoBlock(now);
            }
            auditLog.record(AuditEntry.builder(ReportAuditAction.FORMAL)
                    .actor(AuditActor.system("report"))
                    .target(ReportLookup.SUBJECT_TYPE, id)
                    .detail("autoBlocked", blocked ? Boolean.TRUE : null)
                    .detail("autoBlockSkipped", eligible && !blocked ? SKIPPED_FORMAL_LIMIT : null)
                    .detail("receiptMail", mailed ? null : "limited")
                    .detail("consentVersion", formalConsentVersion())
                    .detail("noticeDueOn", due.toString())
                    .build());
            if (mailed) {
                mails.formalReceived(contact.email(), locale, due);
            }
            return new FormalReceived(due, !blocked && report.status() == ReportStatus.OPEN
                    && SKIPPED_TARGET_POLICY.equals(report.autoBlockSkipped()));
        });
        if (received.alert()) {
            alertNotBlocked();
        }
        return new ReportFormalReceipt(now, received.dueOn());
    }

    /**
     * 일회용 값으로 정식 신고를 이어 낼 신고를 찾는다.
     *
     * @throws InvalidInputException
     *             일회용 값이 맞지 않거나 기한이 지났을 때(필드 {@code token})
     */
    private FormalTarget formalTarget(@CompileTimeConstant String sql, String tokenHash, Instant now) {
        return jdbcClient.sql(sql)
                .param("hash", tokenHash)
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> new FormalTarget(result.getLong(1), result.getTimestamp(2)
                        .toInstant(), String.valueOf(result.getString(3)), result.getLong(4),
                        ReportStatus.valueOf(result
                                .getString(5)),
                        result.getString(6), result.getString(7), result.getObject(8, Long.class)))
                .optional()
                .orElseThrow(() -> InvalidInputException.of("token", "kasl.report.error.formal-expired"));
    }

    /**
     * 정식 신고서를 받으면 막을 신고인지: 자동 차단 상한을 넘어 막지 않았고, 처리 전이고, 글이 있고, 관리자가 이미 판단한 글이 아니다. 상한은 따로 본다. 차단하지 않고 알리기로 한 종류는 정식
     * 신고서를 받아도 막지 않는다. 접수한 뒤 알릴 사람이 없어졌으면 막는다.
     */
    private boolean blocksOnFormal(FormalTarget report) {
        ReportTarget target = targets().get(report.targetType());
        return report.status() == ReportStatus.OPEN && report.autoBlockSkipped() != null
                && (SKIPPED_OVER_LIMIT.contains(report.autoBlockSkipped())
                        || SKIPPED_TARGET_POLICY.equals(report.autoBlockSkipped()))
                && target != null && !alertsOnly(target) && target.exists(report.targetId())
                && !reviewedBefore(report.targetType(), report
                        .targetId());
    }

    /**
     * 자동 차단 상한을 넘어 막지 않았던 신고({@link #blocksOnFormal})를 정식 신고서를 받으면서 막는다. 접수 때의 즉시 차단과 같은 상태("바로 차단, 판단 대기")가 된다.
     */
    private void blockSkippedOnFormal(FormalTarget report) {
        ReportTarget target = targets().get(report.targetType());
        if (target == null) {
            return;
        }
        ReportMeasureContext measure = measure(MeasureGround.REPORT, ReportReason.ILLEGAL_FILMING, true, true, null,
                report.targetType(), report.targetId(), null);
        BeforeHide before = block(target, report.targetId(), measure);
        recordMeasure(REPLAY_BLOCK, report.targetType(), report.targetId(), ReportReason.ILLEGAL_FILMING, measure,
                before.notice());
        jdbcClient.sql("""
                UPDATE kasl.report
                   SET status = 'BLOCKED', auto_blocked = true, auto_block_skipped = NULL, blocked_at = :now,
                       version = version + 1
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(clock.instant()))
                .param("id", report.id())
                .update();
        tellHidden(report.id(), target, report.targetId(), before);
    }

    // ---- 같은 글의 신고를 줄 세우기 ----

    /**
     * 글마다 하나인 잠금을 잡는다(트랜잭션이 끝날 때 풀린다). 새 신고의 행은 커밋되기 전에는 다른 트랜잭션에 보이지 않아 행 잠금으로는 줄을 세울 수 없다: 이 잠금이 없으면 새 신고가 글을 막는 중에 앞
     * 신고의 차단을 풀 때, 새 신고는 "차단"으로 남고 글은 공개된다. 이미 잡은 잠금이면 바로 돌아온다.
     */
    private void lockTarget(String targetType, long targetId) {
        lockKey(targetKey(targetType, targetId));
    }

    /**
     * 여러 글을 한 트랜잭션에서 막거나 풀기 전에 그 글들의 잠금을 모두 잡고, 이어서 그 글들의 신고 행을 모두 잠근다. 하나씩 처리하면서 잡으면 안 된다: 댓글처럼 여러 글이 함께 쓰는 행(묶음)을 앞의
     * 글에서 잠근 채 다음 글의 잠금을 기다리게 되어, 그 글을 처리하는 다른 트랜잭션과 엇갈린다. 글의 잠금은 키의 순서로 잡는다: 같은 글들을 다른 순서로 적은 두 요청도 같은 순서로 기다린다.
     */
    void lockTargets(Collection<TargetKey> targets) {
        targets.stream()
                .map(target -> targetKey(target.type(), target.id()))
                .distinct()
                .sorted()
                .forEach(this::lockKey);
        List<Long> ids = new ArrayList<>();
        for (TargetKey target : targets) {
            ids.addAll(jdbcClient.sql("SELECT id FROM kasl.report WHERE target_type = :type AND target_id = :targetId")
                    .param("type", target.type())
                    .param("targetId", target.id())
                    .query((result, rowNumber) -> result.getLong(1))
                    .list());
        }
        if (!ids.isEmpty()) {
            jdbcClient.sql("SELECT id FROM kasl.report WHERE id IN (:ids) ORDER BY id FOR UPDATE")
                    .param("ids", ids)
                    .query((result, rowNumber) -> result.getLong(1))
                    .list();
        }
    }

    private void lockKey(long key) {
        jdbcClient.sql("SELECT pg_advisory_xact_lock(:key)")
                .param("key", key)
                .query((result, rowNumber) -> 0)
                .single();
    }

    /** 글의 잠금 번호: 용도와 글의 종류·번호의 SHA-256 앞 8바이트. */
    private static long targetKey(String targetType, long targetId) {
        return HexFormat.fromHexDigitsToLong(sha256("report-target:" + targetType + ":" + targetId).substring(0, 16));
    }

    /**
     * 글을 막는다. 신고 기능이 글을 막는 곳은 모두 이 메소드를 지난다: 같은 글의 차단을 푸는 트랜잭션과 줄을 선다. 관리자의 판단처럼 막을지를 정하는 값은 부르는 쪽이 잠근 뒤에 읽는다.
     *
     * @param measure
     *            기능에 전달할 조치의 내용
     * @return 막기 전의 상태. 글쓴이에게 알릴지 정하는 데 쓴다
     */
    private BeforeHide block(ReportTarget target, long targetId, ReportMeasureContext measure) {
        lockTarget(target.type(), targetId);
        BeforeHide before = new BeforeHide(target.visibleToOthers(targetId), hideTold(target.type(), targetId),
                authorContact(target, targetId), authorMember(target, targetId));
        target.block(targetId, measure);
        return before;
    }

    /**
     * 기능에 전달할 조치의 내용. 게시자에게 알려도 되는 범위를 여기에서만 정한다: 불법촬영물등에 대한 조치이거나 같은 글에 처리 중인 불법촬영물등 신고가 있으면 사실만, 게시자에게 알리지 않기로 한 법적
     * 요청이면 개별 통지 없음, 그 밖은 조치의 종류와 기한까지다.
     *
     * @param illegal
     *            불법촬영물등에 대한 조치인지(처리하면서 표시한 신고 포함)
     * @param automatic
     *            접수에 따라 자동으로 하는 조치인지
     * @param legal
     *            법적 요청의 근거. 아니면 {@code null}
     */
    private ReportMeasureContext measure(MeasureGround ground, ReportReason reason, boolean illegal, boolean automatic,
            @Nullable Instant until, String targetType, long targetId, @Nullable LegalGround legal) {
        AuthorDisclosure disclosure = AuthorDisclosure.DISCLOSED;
        if (illegal || hasPendingIllegalFilmingReport(targetType, targetId)) {
            disclosure = AuthorDisclosure.HIDDEN_FACT_ONLY;
        } else if (legal != null && !legal.notifies()) {
            disclosure = AuthorDisclosure.NOT_NOTIFIED;
        }
        return ReportMeasureContext.of(ground, reason, illegal, automatic, disclosure, until, false, legal == null
                ? null
                : legal.basis());
    }

    /** 관리자가 신고를 처리하는 조치의 내용. */
    private ReportMeasureContext measure(ReportView report, @Nullable Instant until) {
        MeasureGround ground = switch (report.reporter()) {
            case AGENCY, PERSONAL -> MeasureGround.REQUEST;
            case MEMBER, GUEST -> MeasureGround.REPORT;
            case OPERATOR -> MeasureGround.OPERATOR;
        };
        return measure(ground, report.reason(), report.illegalFilming(), false, until, report.targetType(), report
                .targetId(), null);
    }

    /** 법적 요청이나 저작권 게시중단에 따른 조치의 내용. */
    private ReportMeasureContext legalMeasure(long requestId, ReportReason reason, String targetType, long targetId) {
        LegalGround legal = jdbcClient.sql("SELECT basis, notify_author FROM kasl.legal_request WHERE id = :id")
                .param("id", requestId)
                .query((result, rowNumber) -> new LegalGround(String.valueOf(result.getString(1)), !Boolean.FALSE
                        .equals(result.getObject(2, Boolean.class))))
                .single();
        return measure(MeasureGround.LEGAL_REQUEST, reason, false, false, null, targetType, targetId, legal);
    }

    /**
     * 법적 요청의 근거.
     *
     * @param basis
     *            근거의 이름
     * @param notifies
     *            게시자에게 알리는 요청인지. 법이 통지를 정한 근거이면 담당자가 선택한 값이 없고 언제나 알린다
     */
    private record LegalGround(String basis, boolean notifies) {
    }

    /**
     * 막기 전의 글.
     *
     * @param visible
     *            다른 사람이 볼 수 있던 글인지
     * @param told
     *            이미 막혀 있었고 그 사실을 글쓴이가 아는지
     * @param author
     *            글쓴이의 통지 주소
     * @param authorMember
     *            통지 주소를 아는 글쓴이인 회원. 회원이 아니면 {@code null}
     */
    private record BeforeHide(boolean visible, boolean told, Optional<ReportTarget.NoticeContact> author,
            @Nullable Long authorMember) {

        /**
         * 막은 사실을 글쓴이에게 따로 알려야 하는지와 알릴 수 있는지. 보이지 않던 글은 달라진 것이 없어 알리지 않는다: 알리지 않기로 한 기관 요청으로 가린 글일 수 있다.
         */
        AuthorMail notice() {
            if (told) {
                return AuthorMail.SENT;
            }
            return visible ? reachable() : AuthorMail.NOT_SENT;
        }

        /** 막기 전의 상태와 관계없이 알리는 조치(임시조치, 게시자에게 알리는 기관 요청)의 결과. */
        AuthorMail reachable() {
            return author.isPresent() ? AuthorMail.SENT : AuthorMail.NO_ADDRESS;
        }

        /** 지금 막은 사실만 알리는 메일을 보낼지. */
        boolean mails() {
            return !told && notice() == AuthorMail.SENT;
        }
    }

    /** 이 글이 막혀 있고 그 사실을 글쓴이에게 알렸는지. */
    private boolean hideTold(String targetType, long targetId) {
        return Boolean.TRUE.equals(jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.report
                                WHERE target_type = :type AND target_id = :targetId AND status = 'BLOCKED'
                                  AND author_hide_notice = 'SENT')
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query((result, rowNumber) -> result.getBoolean(1))
                .single());
    }

    /**
     * 막은 사실을 글쓴이에게 알렸는지 적는다. 신고 행이 막힌 상태가 된 뒤에 부른다. 알렸으면 그 글을 막고 있는 신고 모두에 적는다: 어느 신고가 마지막에 풀리든 다시 공개된 것을 알린다.
     */
    private void saveHideNotice(long reportId, ReportTarget target, long targetId, AuthorMail notice) {
        jdbcClient.sql("""
                UPDATE kasl.report SET author_hide_notice = :notice
                 WHERE id = :id OR (:told AND target_type = :type AND target_id = :targetId AND status = 'BLOCKED')
                """)
                .param("notice", notice.name())
                .param("told", notice == AuthorMail.SENT)
                .param("id", reportId)
                .param("type", target.type())
                .param("targetId", targetId)
                .update();
    }

    /** 푼 사실을 글쓴이에게 알렸는지 적는다. */
    private void saveReleaseNotice(long reportId, AuthorMail notice) {
        jdbcClient.sql("UPDATE kasl.report SET author_release_notice = :notice WHERE id = :id")
                .param("notice", notice.name())
                .param("id", reportId)
                .update();
    }

    /**
     * 불법촬영물등 신고로 막은 사실을 글쓴이에게 알리고 그 결과를 적는다. 메일에는 가렸다는 사실만 적고 사유와 신고가 있었다는 것은 적지 않는다. 이미 막혀 있던 글이면 다시 보내지 않는다.
     */
    private void tellHidden(long reportId, ReportTarget target, long targetId, BeforeHide before) {
        if (before.mails()) {
            String location = locations.of(target, targetId)
                    .url();
            before.author()
                    .ifPresent(author -> mails.hidden(author.email(), author.localeTag(), target.type(), targetId,
                            locale -> mailAddress(location, target.type(), targetId, locale), clock.instant(),
                            objectionLink(objections.invite(reportId, false, before.authorMember(), clock.instant()))));
        }
        saveHideNotice(reportId, target, targetId, before.notice());
    }

    /** 신고된 글 하나. */
    record TargetKey(String type, long id) {
    }

    // ---- 예약 작업 ----

    /**
     * 관리자가 처리한 신고에서 신고인의 IP 해시를 비운다. 이 해시는 처리 전의 거듭 신고를 줄이는 데만 쓰므로 처리한 뒤에는 둘 이유가 없다. 임시조치나 심의 요청처럼 막아 둔 채인 신고도 마지막 처리
     * 시각({@code handled_at})부터 센다. 처리하지 않은 신고의 해시는 그대로 둔다. 정리 작업이 매시 돌므로 {@link #IP_HASH_RETENTION}에서 실행 간격을 뺀 때가 지난 것을
     * 비운다: 실제로 남는 기간이 5일을 넘지 않는다.
     *
     * @return 비운 신고 수
     */
    public int purgeIpHashes() {
        if (holdGrace.pausesPurge()) {
            return 0;
        }
        Instant before = clock.instant()
                .minus(IP_HASH_RETENTION)
                .plus(ReportContacts.PURGE_INTERVAL);
        List<Long> held = retentionHeldReports();
        Integer cleared = transaction.execute(status -> jdbcClient.sql("""
                UPDATE kasl.report SET reporter_ip_hash = NULL
                 WHERE reporter_ip_hash IS NOT NULL AND handled_at <= :before AND id NOT IN (:held)
                """)
                .param("before", Timestamp.from(before))
                .param("held", held)
                .update());
        return cleared == null ? 0 : cleared;
    }

    /**
     * 기한이 지난 정식 신고의 일회용 값을 비우고, 파기 시각이 된 신고인 연락처를 지운다.
     *
     * @return 지운 연락처의 수
     */
    public int purgeContacts() {
        Integer purged = transaction.execute(status -> {
            jdbcClient.sql("""
                    UPDATE kasl.report SET formal_token_hash = NULL, formal_token_expires_at = NULL
                     WHERE formal_token_expires_at <= :now
                    """)
                    .param("now", Timestamp.from(clock.instant()))
                    .update();
            objections.purgeTokens(clock.instant());
            if (holdGrace.pausesPurge()) {
                return 0;
            }
            int deleted = contacts.purgeExpired(retentionHeldReports());
            if (deleted > 0) {
                auditLog.record(AuditEntry.builder(ReportAuditAction.CONTACT_PURGE)
                        .actor(AuditActor.system("report-purge"))
                        .detail("count", deleted)
                        .build());
            }
            return deleted;
        });
        return purged == null ? 0 : purged;
    }

    /** 처리가 끝난 신고 행의 보관 기간(사이트가 고른 처리 기록의 값). 처리방침의 신고 행에 적는다. */
    public Period recordRetention() {
        return recordRetention;
    }

    /** 처리가 끝난 불법촬영물등 신고의 보관 기간(사전조치의무사업자면 3년 하한). */
    public Period illegalFilmingRecordRetention() {
        return illegalFilmingRecordRetention;
    }

    /**
     * 처리 완료일부터 보관 기간이 지난 신고 행을 지운다. 불법촬영물등 신고(접수 사유 {@code ILLEGAL_FILMING}, 처리 중에 표시한 신고)는
     * {@link #illegalFilmingRecordRetention}, 나머지는 {@link #recordRetention}이다. 연락처({@code report_contact})는 함께 지워진다(기한이
     * 같거나 짧으면 보통은 먼저 {@link #purgeContacts()}가 지웠다). 기한은 한국 날짜로 센다(정식 신고인 정보의 파기 시각과 같다). 정리 작업이 매시 돌므로 실행 간격만큼 앞당겨 지워
     * 실제 보관이 기한을 넘지 않는다. 지운 건수만 감사 로그에 남긴다.
     *
     * <p>
     * 지우는 것은 처리가 끝난 신고뿐이라 글의 상태(차단, 삭제)는 글 쪽에 그대로 남는다. 다시 적용 기록은 신고 id가 아니라 글을 가리키고, 백업 뒤의 조치만 다시 거므로 지운 신고와 엇갈리지 않는다.
     * 관리자가 살펴본 글을 다시 자동 차단하지 않는 판단은 지운 신고에서는 더 읽지 않는다: 보관 기간이 지나면 새 불법촬영물 신고가 다시 바로 차단한다.
     *
     * @return 지운 신고의 수
     */
    public int purgeRecords() {
        if (holdGrace.pausesPurge()) {
            return 0;
        }
        Instant before = clock.instant()
                .plus(ReportContacts.PURGE_INTERVAL);
        List<Long> held = retentionHeldReports();
        Integer purged = transaction.execute(status -> {
            int deleted = jdbcClient.sql("""
                    DELETE FROM kasl.report
                     WHERE status IN ('REMOVED', 'DISMISSED', 'RESTORED') AND handled_at IS NOT NULL
                       AND (handled_at AT TIME ZONE :zone + CASE WHEN %s
                                THEN CAST(:illegalRetention AS interval) ELSE CAST(:retention AS interval) END)
                           AT TIME ZONE :zone <= :before
                       AND id NOT IN (:held)
                    """.formatted(ILLEGAL_FILMING_RECORD))
                    .param("held", held)
                    .param("zone", KstTime.ZONE_ID)
                    .param("retention", recordRetention.toString())
                    .param("illegalRetention", illegalFilmingRecordRetention.toString())
                    .param("before", Timestamp.from(before))
                    .update();
            if (deleted > 0) {
                auditLog.record(AuditEntry.builder(ReportAuditAction.PURGE)
                        .actor(AuditActor.system("report-purge"))
                        .detail("count", deleted)
                        .build());
            }
            return deleted;
        });
        return purged == null ? 0 : purged;
    }

    /**
     * 자동 삭제를 건너뛸 신고의 id (근거가 "기타"인 보류만 센다): 신고에 직접 걸린 보류, 보류가 걸린 기관 요청이 막은 신고, 보류된 회원이 그 기간에 접수한 신고. 예약 작업이 신고인 IP 해시,
     * 연락처, 신고 행을 지울 때 뺀다. 보류가 끝나면 다음 실행이 지운다. 빈 목록이면 SQL의 {@code NOT IN ()}이 깨지므로 없는 id 하나를 담아 돌려준다.
     */
    private List<Long> retentionHeldReports() {
        RetentionHoldOperations holds = retentionHolds.get();
        Set<Long> held = new HashSet<>();
        if (holds != null) {
            held.addAll(holds.heldIds(RETENTION_TYPE));
            // 보류가 걸린 기관 요청이 글을 막은 신고 행(요청의 조치 기록이다)
            Set<Long> legalRequests = holds.heldIds(LegalRequests.RETENTION_TYPE);
            if (!legalRequests.isEmpty()) {
                held.addAll(jdbcClient.sql("SELECT id FROM kasl.report WHERE legal_request_id IN (:requests)")
                        .param("requests", List.copyOf(legalRequests))
                        .query((result, rowNumber) -> result.getLong(1))
                        .list());
            }
            for (RetentionHolds.MemberScope scope : holds.memberScopes()) {
                held.addAll(jdbcClient.sql("""
                        SELECT id FROM kasl.report
                         WHERE reporter_member_id = :member
                           AND (CAST(:from AS timestamptz) IS NULL OR created_at >= CAST(:from AS timestamptz))
                           AND (CAST(:until AS timestamptz) IS NULL OR created_at < CAST(:until AS timestamptz))
                        """)
                        .param("member", scope.memberId())
                        .param("from", scope.from() == null ? null : Timestamp.from(scope.from()), Types.TIMESTAMP)
                        .param("until", scope.until() == null ? null : Timestamp.from(scope.until()), Types.TIMESTAMP)
                        .query((result, rowNumber) -> result.getLong(1))
                        .list());
            }
        }
        if (held.isEmpty()) {
            return List.of(-1L);
        }
        log.info("자동 삭제 보류가 걸린 신고 {}건은 기한이 지나도 지우지 않습니다", held.size());
        return List.copyOf(held);
    }

    // ---- 관리자 ----

    /**
     * 신고 목록(최근 것부터).
     *
     * @param status
     *            한 상태만 볼 때 그 상태
     * @param held
     *            참이면 "보존 중"인 신고만: 삭제 요청을 받아 내용을 잠가 뒀고 아직 처리가 끝나지 않은 신고(알림이 가리키는 목록)
     * @param overdue
     *            참이면 결과 통지 기한(연장했으면 연장한 날)을 넘겼는데 아직 결과를 알리지 않은 정식 신고만
     * @param objection
     *            참이면 게시자의 의견에 아직 회신하지 않은 신고만
     */
    public PageResponse<ReportView> list(@Nullable ReportStatus status, boolean held, boolean overdue,
            boolean objection, PageRequestParams page) {
        List<String> conditions = new ArrayList<>();
        if (status != null) {
            conditions.add("r.status = :status");
        }
        if (held) {
            conditions.add("r.delete_requested_at IS NOT NULL AND r.status IN ('OPEN', 'BLOCKED')");
        }
        if (objection) {
            conditions.add("r.id IN (SELECT report_id FROM kasl.report_objection WHERE status = 'RECEIVED')");
        }
        if (overdue) {
            conditions.add("""
                    c.kind = 'ILLEGAL_FILMING_FORMAL' AND c.result_notified_at IS NULL
                       AND coalesce(c.notice_extended_until, c.notice_due_on) < :today""");
        }
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        JdbcClient.StatementSpec query = jdbcClient.sql("""
                SELECT %s
                %s
                %s
                 ORDER BY r.created_at DESC, r.id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS, FROM, where))
                .param("limit", page.size())
                .param("offset", (long) (page.page() - 1) * page.size());
        JdbcClient.StatementSpec count = jdbcClient.sql("SELECT count(*)" + FROM + where);
        if (status != null) {
            query = query.param("status", status.name());
            count = count.param("status", status.name());
        }
        if (overdue) {
            Date today = Date.valueOf(KstTime.today(clock));
            query = query.param("today", today);
            count = count.param("today", today);
        }
        return PageResponse.of(query.query(this::map)
                .list(), page,
                count.query(Long.class)
                        .single());
    }

    /**
     * 신고 하나.
     *
     * @throws NotFoundException
     *             없는 신고일 때
     */
    public ReportView get(long id) {
        return find(id).orElseThrow(NotFoundException::new);
    }

    /**
     * 관리자 화면에 보일 신고: 신고된 글의 제목을 채운다. 불법촬영물 등으로 신고된 글은 제목도 피해일 수 있어 언제나 숨기고(내용은 상세에서 재인증 뒤 기능의 화면으로 본다), 막은 글의 제목은 사이트
     * 설정({@code kasl.report.show-blocked-titles}, 기본 숨김)을 따른다. 지운 글이나 제목이 없는 콘텐츠(댓글)는 제목이 없다.
     */
    public ReportView shown(ReportView view) {
        ReportView titled = titled(view);
        ReportTarget target = targets().get(view.targetType());
        IllegalFilmingIntake intake = target == null ? null : target.illegalFilmingIntake();
        return titled.withTarget(previewMode(titled), target == null ? null : target.visibleToOthers(view.targetId()),
                titled.illegalFilming() && intake instanceof IllegalFilmingIntake.AlertOnReceipt alert
                        ? alert.reason()
                        : null,
                mails.confirmNotIllegal(view.targetType(), LocaleContextHolder.getLocale()),
                objections.shownFor(view.id(), view.targetType(), view.targetId())
                        .map(ReportObjectionView::of)
                        .orElse(null))
                .withHistory(history(view.id()));
    }

    /**
     * 처리 이력(오래된 순). 신고 행에는 마지막 처리만 남으므로(해제하면 임시조치의 사유가 덮인다) 처리할 때마다 남긴 감사 로그에서 읽는다. 감사 로그의 보관 기간이 지난 처리는 나오지 않는다.
     */
    private List<ReportHandling> history(long id) {
        List<ReportHandling> newestFirst = auditLog.find(AuditLogQuery.builder()
                .action(ReportAuditAction.HANDLE)
                .target(ReportLookup.SUBJECT_TYPE, id)
                .build(), PageRequest.of(0, MAX_HISTORY))
                .map(this::handling)
                .getContent();
        return newestFirst.reversed();
    }

    private ReportHandling handling(AuditRecord entry) {
        Map<String, @Nullable Object> detail = entry.detail();
        Object note = detail.get("note");
        return new ReportHandling(ReportAction.valueOf(String.valueOf(detail.get("action"))), ReportStatus.valueOf(
                String.valueOf(detail.get("result"))), note == null ? null : note.toString(),
                // 예약 작업의 이름은 내부 값이라 내지 않는다. 감사 로그에는 로그인 아이디만 있어 지금의 표시 이름을 찾는다(지운 계정이면 아이디)
                entry.actorType() == AuditActorType.SYSTEM
                        ? null
                        : RecorderNames.recorderName(jdbcClient, new AuditActor(entry.actorType(), entry.actorId(),
                                entry.actorName())),
                entry.occurredAt());
    }

    private ReportView titled(ReportView view) {
        TitleHidden hidden = view.targetTitleHidden();
        if (hidden == TitleHidden.ILLEGAL_FILMING) {
            return view;
        }
        if (hidden == TitleHidden.BLOCKED && !showBlockedTitles.getAsBoolean()) {
            return view;
        }
        return view.withTitle(titleOf(view.targetType(), view.targetId()), null);
    }

    private @Nullable String titleOf(String targetType, long targetId) {
        ReportTarget target = targets().get(targetType);
        String title = null;
        if (target != null && target.exists(targetId)) {
            title = target.title(targetId);
        }
        return title == null || title.isBlank() ? null : title.strip();
    }

    /**
     * 기관 요청 화면에 보일 글의 제목. 신고 처리 화면과 같은 규칙으로 숨긴다: 불법촬영물 등으로 신고된 글은 언제나, 막은 글은 사이트 설정이 허용하지 않으면.
     */
    ShownTitle shownTitle(String targetType, long targetId) {
        if (hasIllegalReport(targetType, targetId)) {
            return new ShownTitle(null, TitleHidden.ILLEGAL_FILMING);
        }
        if (!showBlockedTitles.getAsBoolean() && isBlocked(targetType, targetId)) {
            return new ShownTitle(null, TitleHidden.BLOCKED);
        }
        return new ShownTitle(titleOf(targetType, targetId), null);
    }

    private boolean isBlocked(String targetType, long targetId) {
        return Boolean.TRUE.equals(jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.report
                                WHERE target_type = :type AND target_id = :targetId AND status = 'BLOCKED')
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query((result, rowNumber) -> result.getBoolean(1))
                .single());
    }

    /**
     * 글의 제목이나 숨긴 까닭. 제목이 없는 콘텐츠이거나 없어진 글이면 둘 다 {@code null}이다.
     */
    record ShownTitle(@Nullable String title, @Nullable TitleHidden hidden) {
    }

    /**
     * 목록 한 페이지의 신고를 관리자 화면에 보일 형태로 바꾼다({@link #shown(ReportView)}).
     */
    public PageResponse<ReportView> shown(PageResponse<ReportView> page) {
        // 목록에는 미리보기를 묻지 않는다(글마다 본문을 읽지 않게)
        return new PageResponse<>(page.items()
                .stream()
                .map(this::titled)
                .toList(), page.page(), page.size(), page.totalItems(), page.totalPages());
    }

    /**
     * 정식 신고·삭제요청서를 서식의 칸 순서로 푼다. 재인증한 신고 처리 관리자만 본다(개인정보 처리 메뉴의 열람 기록이 남는다).
     *
     * @throws NotFoundException
     *             없는 신고이거나 정식 신고가 아니거나 신고인 정보를 이미 파기했을 때
     */
    public ReportFormalView formal(long id) {
        ReportView report = get(id);
        Contact contact = contacts.find(id)
                .filter(found -> found.kind() == ReportContacts.ContactKind.ILLEGAL_FILMING_FORMAL)
                .orElseThrow(NotFoundException::new);
        FormalContact value = contact.value();
        if (value == null) {
            throw new NotFoundException();
        }
        return new ReportFormalView(id, value.name(), value.birthDate(), value.phone(), value.email(),
                report.location(), report.illegalKinds(), contact.consentVersion(), contact.consentedAt(),
                report.createdAt());
    }

    /**
     * 관리자가 대신 등록하는 삭제 요청: 기관·단체의 요청(시행령 제30조의5 ①)과 개인의 요청(신고 버튼을 누를 수 없는 피해자 등이 1:1 문의·이메일·전화로 알려 온 것). 등록하면 그 글을 바로
     * 막는다(관리자가 이미 판단한 글이어도 막는다: 새 요청은 새 판단의 계기다). 대상이 회원만 보는 글이나 그 댓글이어도 된다(관리자는 보는 사람을 따지지 않는다:
     * {@link ReportTarget#exists}만 본다). 개인 요청은 요청한 사람의 이름·연락처를 받지 않는다.
     *
     * <p>
     * 불법촬영물등이 아닌 사유는 개인의 요청만 받고, 판단하기 전에는 차단하지 않는다: 접수한 신고로 등록하고 관리자가 신고 처리에서 조치한다. 기관·단체의 요청은 불법촬영물등만 받는다(그 밖의 기관 요청은
     * 법적 요청으로 등록한다).
     *
     * @throws InvalidInputException
     *             모르는 종류이거나 없는 글일 때, 구분과 맞지 않는 값(기관 요청에 기관 이름이 없음, 그 구분에 없는 경로)일 때
     */
    public ReportView registerAgency(ReportAgencyRequest request, AdminPrincipal admin) {
        ReportTarget target = targets().get(request.targetType());
        if (target == null) {
            throw InvalidInputException.of("targetType", "kasl.report.error.target");
        }
        ReportReason reason = request.reason() == null ? ReportReason.ILLEGAL_FILMING : request.reason();
        boolean illegal = reason == ReportReason.ILLEGAL_FILMING;
        Set<IllegalFilmingKind> kinds = requireKinds(illegal, request.illegalKinds());
        boolean personal = request.requestKind() == RequestKind.PERSONAL;
        if (!personal && !illegal) {
            throw InvalidInputException.of("reason", "kasl.report.error.agency-reason");
        }
        String agencyName = personal ? null : blankToNull(request.agencyName());
        if (!personal && agencyName == null) {
            throw InvalidInputException.of("agencyName", "kasl.report.error.agency-name");
        }
        if (!(personal ? PERSONAL_CHANNELS : AGENCY_CHANNELS).contains(request.channel())) {
            throw InvalidInputException.of("channel", "kasl.report.error.request-channel");
        }
        Instant now = clock.instant();
        Long id = transaction.execute(status -> {
            lockTarget(request.targetType(), request.targetId());
            if (!target.exists(request.targetId())) {
                // 관리자는 찾기에서 고른 글이라 까닭을 알 수 있게 상태를 안내한다
                throw InvalidInputException.of("targetId", "kasl.report.error.target-state",
                        String.valueOf(request.targetId()));
            }
            locations.require(target, request.targetId());
            BeforeHide before = null;
            if (illegal) {
                ReportMeasureContext measure = measure(MeasureGround.REQUEST, reason, true, false, null, request
                        .targetType(), request.targetId(), null);
                before = block(target, request.targetId(), measure);
                recordMeasure(REPLAY_BLOCK, request.targetType(), request.targetId(), reason, measure, before
                        .notice());
            }
            long created = insert(request.targetType(), request.targetId(), reason, kinds,
                    blankToNull(request.detail()), null, null, illegal ? ReportStatus.BLOCKED : ReportStatus.OPEN,
                    illegal, agencyName, personal
                            ? null
                            : request.channel(),
                    personal ? request.channel() : null, now, target);
            if (before != null) {
                tellHidden(created, target, request.targetId(), before);
            }
            auditLog.record(AuditEntry.builder(ReportAuditAction.CREATE)
                    .target(ReportLookup.SUBJECT_TYPE, created)
                    .detail("targetType", request.targetType())
                    .detail("targetId", request.targetId())
                    .detail("reason", reason.name())
                    .detail("illegalKinds", kinds.isEmpty() ? null : names(kinds))
                    .detail("source", personal ? "personal" : "agency")
                    .detail(personal ? "requestChannel" : "agencyChannel", request.channel()
                            .name())
                    .detail("autoBlocked", illegal)
                    .detail("registeredBy", admin.id())
                    .build());
            return created;
        });
        return get(id == null ? 0 : id);
    }

    /** 불법촬영물등이면 세부 사유가 하나 이상 있어야 하고, 다른 사유면 없어야 한다. */
    private static Set<IllegalFilmingKind> requireKinds(boolean illegal,
            @Nullable List<IllegalFilmingKind> requested) {
        Set<IllegalFilmingKind> kinds = kinds(requested);
        if (illegal && kinds.isEmpty()) {
            throw InvalidInputException.of("illegalKinds", "kasl.report.error.illegal-kinds");
        }
        if (!illegal && !kinds.isEmpty()) {
            throw InvalidInputException.of("illegalKinds", "kasl.report.error.illegal-kinds-not-allowed");
        }
        return kinds;
    }

    /** 대신 등록하는 요청과 직접 조치의 화면이 알아야 하는 것. */
    public ReportRegistrationView registration() {
        return new ReportRegistrationView(mails.termsInForce(), MAX_MEASURE_DAYS, alertOnReceiptTypes(), alertable());
    }

    // ---- 운영자의 직접 조치 ----

    /**
     * 신고나 요청 없이 운영자가 판단해 조치한다. 출처가 "운영자 직접"인 신고 행을 만들고 이어서 신고 처리와 같은 코드로 조치한다: 30일 상한, 같은 이미지 격리, 수사기관 신고 기록, 다시 적용 기록,
     * 게시자 통지가 같다.
     *
     * <p>
     * 처리 중인 신고가 있는 글에는 하지 않는다: 따로 조치하면 신고한 사람이 결과를 통지받지 못하고(정보통신망법 제44조의2 ②) 같은 글의 판단이 둘로 나뉜다. 기관 등의 법적 요청으로만 차단된 글에는 할
     * 수 있다.
     *
     * @throws InvalidInputException
     *             모르는 종류이거나 없는 글일 때, 사유와 맞지 않는 조치나 세부 사유일 때(불법촬영물등은 차단과 삭제, 그 밖의 사유는 임시조치와 삭제)
     * @throws ConflictException
     *             처리 중인 신고가 있는 글일 때
     */
    public ReportView registerOperator(ReportOperatorRequest request, AdminPrincipal admin) {
        ReportTarget target = targets().get(request.targetType());
        if (target == null) {
            throw InvalidInputException.of("targetType", "kasl.report.error.target");
        }
        boolean illegal = request.reason() == ReportReason.ILLEGAL_FILMING;
        Set<IllegalFilmingKind> kinds = requireKinds(illegal, request.illegalKinds());
        boolean known = request.action() == ReportAction.REMOVE || request.action() == (illegal
                ? ReportAction.BLOCK
                : ReportAction.TEMPORARY_BLOCK);
        if (!known) {
            throw InvalidInputException.of("action", illegal
                    ? "kasl.report.error.operator-action-illegal"
                    : "kasl.report.error.operator-action");
        }
        Instant now = clock.instant();
        Long id = transaction.execute(status -> {
            lockTargets(List.of(new TargetKey(request.targetType(), request.targetId())));
            if (!target.exists(request.targetId())) {
                throw InvalidInputException.of("targetId", "kasl.report.error.target-state",
                        String.valueOf(request.targetId()));
            }
            locations.require(target, request.targetId());
            handlingReport(request.targetType(), request.targetId()).ifPresent(handling -> {
                throw new ConflictException("kasl.report.error.operator-pending", String.valueOf(handling));
            });
            long created = insert(request.targetType(), request.targetId(), request.reason(), kinds, null, null, null,
                    ReportStatus.OPEN, false, null, null, null, now, target, ReportOrigin.OPERATOR);
            auditLog.record(AuditEntry.builder(ReportAuditAction.CREATE)
                    .target(ReportLookup.SUBJECT_TYPE, created)
                    .detail("targetType", request.targetType())
                    .detail("targetId", request.targetId())
                    .detail("reason", request.reason()
                            .name())
                    .detail("illegalKinds", kinds.isEmpty() ? null : names(kinds))
                    .detail("source", "operator")
                    .detail("autoBlocked", false)
                    .detail("registeredBy", admin.id())
                    .build());
            handleLocked(created, new ReportHandleRequest(request.action(), request.days(), request.note(), null, null,
                    null, 0L, request.investigatorReportedOn(), request.investigatorAgency(), request
                            .investigatorReceipt(),
                    null, null, null, null, null, null), admin, now);
            return created;
        });
        return get(id == null ? 0 : id);
    }

    /** 그 글의 처리 중인 신고(접수, 차단) 가운데 가장 먼저 접수한 것. 기관 등의 법적 요청이 만든 행은 신고 처리에서 조치하지 않으므로 뺀다. */
    private Optional<Long> handlingReport(String targetType, long targetId) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.report
                 WHERE target_type = :type AND target_id = :targetId AND status IN ('OPEN', 'BLOCKED')
                   AND legal_request_id IS NULL
                 ORDER BY id LIMIT 1
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query(Long.class)
                .optional();
    }

    @Override
    public TargetMeasure temporaryBlock(String targetType, long targetId, ReportReason reason, int days, String note,
            AdminPrincipal admin) {
        return operate(targetType, targetId, reason, ReportAction.TEMPORARY_BLOCK, days, note, admin);
    }

    @Override
    public TargetMeasure remove(String targetType, long targetId, ReportReason reason, String note,
            AdminPrincipal admin) {
        return operate(targetType, targetId, reason, ReportAction.REMOVE, null, note, admin);
    }

    @Override
    public TargetMeasure release(String targetType, long targetId, String note, AdminPrincipal admin) {
        requireOperator(admin);
        requireNote(note);
        Instant now = clock.instant();
        Long id = transaction.execute(status -> {
            lockTargets(List.of(new TargetKey(targetType, targetId)));
            long found = jdbcClient.sql("""
                    SELECT id FROM kasl.report
                     WHERE target_type = :type AND target_id = :targetId AND status = 'BLOCKED' AND NOT illegal
                       AND origin = 'OPERATOR'
                     ORDER BY id LIMIT 1
                    """)
                    .param("type", targetType)
                    .param("targetId", targetId)
                    .query(Long.class)
                    .optional()
                    .orElseThrow(() -> new ConflictException("kasl.report.error.operator-release"));
            if (pendingObjection(found)) {
                // 이 호출에는 게시자에게 보낼 회신이 없다
                throw new ConflictException("kasl.report.error.objection-pending");
            }
            handleLocked(found, new ReportHandleRequest(ReportAction.RESTORE, null, note, null, null, null, get(found)
                    .version(), null, null, null, null, null, null, null, null, null), admin, now);
            return found;
        });
        return measureOf(targetType, targetId, id == null ? 0 : id);
    }

    private TargetMeasure operate(String targetType, long targetId, ReportReason reason, ReportAction action,
            @Nullable Integer days, String note, AdminPrincipal admin) {
        requireOperator(admin);
        requireNote(note);
        if (reason == ReportReason.ILLEGAL_FILMING) {
            throw new IllegalArgumentException("불법촬영물등의 조치는 신고 처리 메뉴에서만 할 수 있습니다(세부 사유, 불법촬영물이 아님의 확인, 심의 절차)");
        }
        ReportView handled = registerOperator(new ReportOperatorRequest(targetType, targetId, reason, null, action,
                days, note, null, null, null), admin);
        return measureOf(targetType, targetId, handled.id());
    }

    private static void requireOperator(AdminPrincipal admin) {
        if (!admin.has(ReportLookup.MENU, PermissionAction.UPDATE)) {
            throw new ForbiddenException();
        }
    }

    /** 화면의 요청은 Bean Validation이 검사하지만 사이트 코드의 호출은 지나지 않는다. */
    private static void requireNote(String note) {
        if (note.isBlank() || note.length() > MAX_NOTE_LENGTH) {
            throw InvalidInputException.of("note", "kasl.report.error.operator-note", MAX_NOTE_LENGTH);
        }
    }

    private TargetMeasure measureOf(String targetType, long targetId, long reportId) {
        return targetMeasures.of(targetType, targetId)
                .stream()
                .filter(measure -> measure.reportId() == reportId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 신고를 처리한다.
     *
     * @throws ConflictException
     *             지금 상태에서 할 수 없는 조치이거나 다른 관리자가 먼저 처리했을 때
     * @throws InvalidInputException
     *             임시조치의 기간이 없거나 상한을 넘을 때, 불법촬영물 신고를 풀면서 확인하지 않았을 때, 심의 결과나 날짜가 맞지 않을 때
     */
    public ReportView handle(long id, ReportHandleRequest request, AdminPrincipal admin) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            // 그 글의 신고를 모두 잠근 뒤에 읽는다: 작성자의 삭제 요청(holdDeletion)과 같은 글의 다른 신고 처리가 줄을 선다
            lockReportsOfTarget(id);
            handleLocked(id, request, admin, now);
        });
        return get(id);
    }

    /** 신고 하나를 처리한다. 부른 쪽의 트랜잭션 안에서, 그 글의 신고를 모두 잠근 뒤에 부른다. */
    private void handleLocked(long id, ReportHandleRequest request, AdminPrincipal admin, Instant now) {
        ReportView report = get(id);
        ReportTarget target = targets().get(report.targetType());
        if (report.version() != request.version() || target == null) {
            throw new ConflictException();
        }
        if (report.legalRequestId() != null) {
            // 기관 등의 요청으로 막은 글은 그 요청의 흐름(이의신청 결과, 재개, 철회 등)으로만 풀거나 지운다
            throw new ConflictException("kasl.report.error.legal-request");
        }
        if (request.action() == ReportAction.REVIEW_REQUEST && !reviewProvision()) {
            // 심의 요청을 정한 법령(시행령 제30조의5 ③)은 조치의무사업자의 것이다. 이미 요청한 심의의 결과는 설정이 바뀐 뒤에도 받는다
            throw new ConflictException("kasl.report.error.review-unavailable");
        }
        Set<IllegalFilmingKind> marked = markKinds(report, request);
        if (!marked.isEmpty()) {
            // 표시를 먼저 적고 다시 읽는다: 아래의 조치(같은 이미지 격리와 보류 사본의 열람 제한 표시, 다시 적용 기록, 수사기관 신고 기록)가 모두 불법촬영물등 신고로 판단한다.
            // 버전은 처리의 UPDATE가 한 번 올린다
            markIllegal(id, marked, now);
            report = get(id);
        }
        // 지우면 제목과 비회원의 통지 주소도 비워지므로 조치하기 전에 읽는다
        String authorTitle = authorMailTitle(target, report);
        Optional<ReportTarget.NoticeContact> author = authorContact(target, report.targetId());
        Long authorMember = authorMember(target, report.targetId());
        Outcome outcome = apply(report, request, target, now);
        String objectionAnswer = objectionAnswer(report, request, outcome);
        InvestigatorReport investigator = investigatorReport(report, request, outcome);
        ApplicantNotice applicant = applicantNotice(report, request, outcome);
        String reviewReason = reviewReason(request);
        // 막거나 지운 조치는 닫는 변경이다: 복원하면 그 글이 다시 보인다. 차단 해제와 "조치하지 않음"은 기록하지 않는다
        // 불법촬영물등으로 표시한 신고는 다시 적용 때도 불법촬영물등 신고로 남게 그 사유로 기록한다
        ReportReason measureReason = report.illegalFilming() ? ReportReason.ILLEGAL_FILMING : report.reason();
        if (outcome.hide() != null) {
            recordMeasure(REPLAY_BLOCK, report.targetType(), report.targetId(), measureReason, measure(report,
                    outcome.until()), hideNotice(outcome));
        } else if (outcome.status() == ReportStatus.REMOVED) {
            recordMeasure(REPLAY_REMOVE, report.targetType(), report.targetId(), measureReason, measure(report,
                    null), null);
        }
        int updated = jdbcClient.sql("""
                UPDATE kasl.report
                   SET status = :status, measure_until = :until, measure_started_at = :started,
                       blocked_at = CASE WHEN :status = 'BLOCKED' THEN coalesce(blocked_at, :now) ELSE blocked_at END,
                       review_requested_on = :requestedOn, review_replied_on = :repliedOn, review_result = :result,
                       review_reason = coalesce(:reviewReason, review_reason),
                       handled_by = :adminId, handled_by_name = :adminName, handled_at = :now, handle_note = :note,
                       formal_token_hash = CASE WHEN :keepToken THEN formal_token_hash END,
                       formal_token_expires_at = CASE WHEN :keepToken THEN formal_token_expires_at END,
                       objection_token_hash = CASE WHEN :status = 'BLOCKED' THEN objection_token_hash END,
                       objection_token_expires_at = CASE WHEN :status = 'BLOCKED' THEN objection_token_expires_at END,
                       investigator_reported_on = coalesce(:investigatorOn, investigator_reported_on),
                       investigator_agency = coalesce(:investigatorAgency, investigator_agency),
                       investigator_receipt = CASE WHEN :investigatorAgency IS NULL THEN investigator_receipt
                                                   ELSE :investigatorReceipt END,
                       applicant_notified_on = CASE WHEN :applicantNotice THEN :applicantOn
                                                    ELSE applicant_notified_on END,
                       applicant_notice_channel = CASE WHEN :applicantNotice THEN :applicantChannel
                                                       ELSE applicant_notice_channel END,
                       applicant_notice_skip_reason = CASE WHEN :applicantNotice THEN :applicantSkipReason
                                                           ELSE applicant_notice_skip_reason END,
                       version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .param("applicantNotice", applicant != null)
                .param("applicantOn", applicant == null ? null : date(applicant.notifiedOn()), Types.DATE)
                .param("applicantChannel", applicant == null ? null : name(applicant.channel()), Types.VARCHAR)
                .param("applicantSkipReason", applicant == null ? null : applicant.skipReason(), Types.VARCHAR)
                .param("investigatorOn", investigator == null ? null : Date.valueOf(investigator.reportedOn()),
                        Types.DATE)
                .param("investigatorAgency", investigator == null ? null : investigator.agency(), Types.VARCHAR)
                .param("investigatorReceipt", investigator == null ? null : investigator.receipt(),
                        Types.VARCHAR)
                .param("status", outcome.status()
                        .name())
                // 판단할 때까지 막아 두는 것은 처리를 마친 것이 아니다: 신고인이 쓰고 있던 정식 신고서를 그대로 받는다
                .param("keepToken", request.action() == ReportAction.BLOCK)
                .param("until", timestamp(outcome.until()))
                .param("started", timestamp(outcome.measureStartedAt()))
                .param("requestedOn", date(outcome.reviewRequestedOn()))
                .param("repliedOn", date(outcome.reviewRepliedOn()))
                .param("result", outcome.reviewResult() == null
                        ? null
                        : outcome.reviewResult()
                                .name())
                .param("reviewReason", reviewReason, Types.VARCHAR)
                .param("adminId", admin.id())
                .param("adminName", admin.displayName())
                .param("now", Timestamp.from(now))
                .param("note", request.note()
                        .strip())
                .param("id", id)
                .param("version", request.version())
                .update();
        if (updated != 1) {
            throw new ConflictException();
        }
        boolean measureExpired = report.status() == ReportStatus.BLOCKED && report.measureUntil() != null
                && !report.measureUntil()
                        .isAfter(now);
        auditLog.record(AuditEntry.builder(ReportAuditAction.HANDLE)
                .target(ReportLookup.SUBJECT_TYPE, id)
                .detail("targetType", report.targetType())
                .detail("targetId", report.targetId())
                .detail("reason", report.reason()
                        .name())
                .detail("illegalMarked", marked.isEmpty() ? null : Boolean.TRUE)
                .detail("illegalKinds", marked.isEmpty() ? null : names(marked))
                .detail("action", request.action()
                        .name())
                .detail("result", outcome.status()
                        .name())
                .detail("measureUntil", outcome.until() == null
                        ? null
                        : outcome.until()
                                .toString())
                .detail("measureExpired", measureExpired ? Boolean.TRUE : null)
                .detail("confirmedNotIllegal", outcome.confirmed() ? Boolean.TRUE : null)
                .detail("reviewRequestedOn", request.action() == ReportAction.REVIEW_REQUEST
                        ? String.valueOf(outcome.reviewRequestedOn())
                        : null)
                .detail("reviewResult", request.action() == ReportAction.REVIEW_RESULT && outcome
                        .reviewResult() != null
                                ? outcome.reviewResult()
                                        .name()
                                : null)
                .detail("reviewRepliedOn", request.action() == ReportAction.REVIEW_RESULT
                        ? String.valueOf(outcome.reviewRepliedOn())
                        : null)
                .detail("reviewReason", reviewReason)
                .detail("note", request.note()
                        .strip())
                .detail("investigatorReportedOn", investigator == null
                        ? null
                        : investigator.reportedOn()
                                .toString())
                .detail("investigatorAgency", investigator == null ? null : investigator.agency())
                .detail("investigatorReceipt", investigator == null ? null : investigator.receipt())
                .detail("applicantNotifiedOn", applicant == null || applicant.notifiedOn() == null
                        ? null
                        : applicant.notifiedOn()
                                .toString())
                .detail("applicantNoticeChannel", applicant == null ? null : name(applicant.channel()))
                .detail("applicantNoticeSkipReason", applicant == null ? null : applicant.skipReason())
                .build());
        if (outcome.status()
                .closed()) {
            contacts.close(id);
        }
        if (objectionAnswer != null) {
            answerObjection(report, objectionResult(outcome.status()), objectionAnswer, author, admin, now);
        }
        notifyParties(report, outcome, target, author, authorMember, authorTitle);
        if (outcome.status()
                .closed()) {
            finishDeletionIfSettled(target, report.targetType(), report.targetId());
        }
    }

    /**
     * 관리자가 대신 등록한 개인의 권리침해 요청에 결과를 알린 기록. 연락처를 저장하지 않으므로 메일로 알릴 수 없는데, 법은 조치를 하고 즉시 신청인에게 알리도록 한다(정보통신망법 제44조의2 ②).
     * 임시조치를 적용할 때와 처리를 마칠 때 꼭 받는다. 그 밖의 처리에서는 받지 않는다.
     *
     * @throws InvalidInputException
     *             꼭 있어야 하는데 빠졌거나, 알린 날이 접수한 날보다 앞이거나 앞날이거나, 알린 기록과 알리지 못한 이유를 함께 줬을 때
     */
    private @Nullable ApplicantNotice applicantNotice(ReportView report, ReportHandleRequest request,
            Outcome outcome) {
        LocalDate on = request.applicantNotifiedOn();
        AgencyChannel channel = request.applicantNoticeChannel();
        String skipped = blankToNull(request.applicantNoticeSkipReason());
        boolean required = report.applicantNoticeRequired() && (outcome.status()
                .closed() || request.action() == ReportAction.TEMPORARY_BLOCK);
        if (!required) {
            if (on != null || channel != null || skipped != null) {
                throw InvalidInputException.of("applicantNotifiedOn", "kasl.report.error.applicant-notice-unused");
            }
            return null;
        }
        if (skipped != null && on == null && channel == null) {
            return new ApplicantNotice(null, null, skipped);
        }
        if (skipped != null || on == null) {
            throw InvalidInputException.of("applicantNotifiedOn", "kasl.report.error.applicant-notice");
        }
        if (on.isAfter(KstTime.today(clock)) || on.isBefore(KstTime.toDate(report.createdAt()))) {
            throw InvalidInputException.of("applicantNotifiedOn", "kasl.report.error.applicant-notice-date");
        }
        if (channel == null || !PERSONAL_CHANNELS.contains(channel)) {
            throw InvalidInputException.of("applicantNoticeChannel", "kasl.report.error.applicant-notice-channel");
        }
        return new ApplicantNotice(on, channel, null);
    }

    /**
     * 다른 사유로 접수된 신고를 처리하면서 불법촬영물등으로 표시할 세부 사유. 불법촬영물등 신고가 아닌 신고의 삭제(선택)와 심의 요청(꼭 있다)에서만 받는다. 표시는 처리 중인 신고(접수, 차단)에만 하고
     * 되돌리지 않는다.
     *
     * @return 표시할 세부 사유. 표시하지 않으면 빈 집합
     * @throws InvalidInputException
     *             그 밖의 조치나 이미 불법촬영물등 신고인 신고에 세부 사유를 줬거나, 심의 요청인데 세부 사유가 없을 때
     * @throws ConflictException
     *             처리가 끝난 신고이거나 이미 심의를 요청한 신고일 때
     */
    private static Set<IllegalFilmingKind> markKinds(ReportView report, ReportHandleRequest request) {
        Set<IllegalFilmingKind> kinds = kinds(request.illegalKinds());
        boolean allowed = !report.illegalFilming() && (request.action() == ReportAction.REMOVE || request
                .action() == ReportAction.REVIEW_REQUEST);
        if (!allowed) {
            if (!kinds.isEmpty()) {
                throw InvalidInputException.of("illegalKinds", "kasl.report.error.illegal-kinds-not-allowed");
            }
            return kinds;
        }
        if (kinds.isEmpty()) {
            if (request.action() == ReportAction.REVIEW_REQUEST) {
                // 심의 요청은 불법촬영물등으로 의심되는 정보에 대한 것이다(시행령 제30조의5 ③): 다른 사유의 신고는 표시와 함께만 요청한다
                throw InvalidInputException.of("illegalKinds", "kasl.report.error.illegal-kinds");
            }
            return kinds;
        }
        boolean handling = report.status() == ReportStatus.OPEN || report.status() == ReportStatus.BLOCKED;
        if (!handling || (request.action() == ReportAction.REVIEW_REQUEST && report.review() != null)) {
            throw new ConflictException();
        }
        return kinds;
    }

    private void markIllegal(long id, Set<IllegalFilmingKind> kinds, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.report SET illegal_marked_at = :now, illegal_kinds = :kinds
                 WHERE id = :id AND reason <> 'ILLEGAL_FILMING' AND illegal_marked_at IS NULL
                """)
                .param("now", Timestamp.from(now))
                .param("kinds", names(kinds).toArray(String[]::new))
                .param("id", id)
                .update();
    }

    private Outcome apply(ReportView report, ReportHandleRequest request, ReportTarget target,
            Instant now) {
        boolean illegal = report.illegalFilming();
        boolean blocked = report.status() == ReportStatus.BLOCKED;
        boolean open = report.status() == ReportStatus.OPEN;
        ReportReview review = report.review();
        boolean reviewPending = review != null && review.result() == null;
        LocalDate requestedOn = review == null ? null : review.requestedOn();
        LocalDate repliedOn = review == null ? null : review.repliedOn();
        ReviewResult result = review == null ? null : review.result();
        Instant started = report.measureStartedAt();
        return switch (request.action()) {
            case DISMISS -> {
                if (!open) {
                    throw new ConflictException();
                }
                boolean confirmed = requireConfirmed(illegal, report.targetType(), request);
                yield new Outcome(ReportStatus.DISMISSED, null, null, requestedOn, repliedOn, result, null, null,
                        "dismissed", confirmed);
            }
            case RESTORE -> {
                // 심의 중이거나 "해당" 통보를 받은 글은 풀 수 없다(시행령 제30조의5 ⑤).
                if (!blocked || reviewPending || result == ReviewResult.APPLICABLE) {
                    throw new ConflictException();
                }
                boolean confirmed = requireConfirmed(illegal, report.targetType(), request);
                // 다른 신고·기관 요청이 아직 막고 있으면 글은 막힌 채 둔다(그 신고·요청의 철회나 해제로 푼다)
                boolean blockedByOther = blockedByOther(report.targetType(), report.targetId(), report.id());
                if (!blockedByOther) {
                    target.unblock(report.targetId(), measure(report, null));
                }
                // 메일 제목은 조치의 법 이름을 따른다: 불법촬영물등은 접속차단, 그 밖은 임시조치의 해제
                // 다른 신고·요청이 막고 있거나, 작성자가 지웠거나, 기능이 다른 까닭으로 가린 글은 해제해도 공개되지 않는다: 다시 볼 수 있다고 알리지 않는다
                boolean visible = !blockedByOther && report.deletion() == null && target.visibleToOthers(report
                        .targetId());
                String mail = (illegal ? "access-block-restored" : "restored") + (visible ? "" : "-hidden");
                yield new Outcome(ReportStatus.RESTORED, null, null, requestedOn, repliedOn, result, null, mail,
                        mail, confirmed);
            }
            case TEMPORARY_BLOCK -> {
                // 임시조치는 권리침해 등의 절차다(정보통신망법 제44조의2). 불법촬영물은 차단을 유지한 채 삭제·해제·심의 요청으로 정한다.
                if (!(open || blocked) || illegal) {
                    throw new ConflictException();
                }
                int days = requireDays(request.days());
                Instant start = blocked && report.measureUntil() != null
                        ? started != null ? started : report.handledAt()
                        : now;
                Instant until = now.plus(days, ChronoUnit.DAYS);
                Instant limit = (start == null ? now : start).plus(MAX_MEASURE_DAYS, ChronoUnit.DAYS);
                if (until.isAfter(limit)) {
                    // 처음 건 때부터 30일을 넘겨 늘릴 수 없다(제44조의2 ④). 끝나면 삭제하거나 풀어야 한다.
                    throw InvalidInputException.of("days", "kasl.report.error.days-total", MAX_MEASURE_DAYS,
                            KstTime.format(limit, Locale.KOREAN));
                }
                yield new Outcome(ReportStatus.BLOCKED, until, start == null ? now : start, requestedOn, repliedOn,
                        result, block(target, report.targetId(), measure(report, until)), "blocked", "blocked", false);
            }
            case REMOVE -> {
                if (!(open || blocked)) {
                    throw new ConflictException();
                }
                remove(target, report, measure(report, null));
                yield new Outcome(ReportStatus.REMOVED, null, null, requestedOn, repliedOn, result, null, "removed",
                        "removed", false);
            }
            case BLOCK -> {
                // 접수하면서 막지 않은 불법촬영물등 신고(자동 차단 상한을 넘었거나 앞서 판단한 글)를 판단할 때까지 막는다. 접수 즉시 차단처럼 글쓴이에게는 가린 사실만 알리고, 신고인에게는
                // 삭제하거나 풀 때 알린다
                if (!illegal || !open) {
                    throw new ConflictException();
                }
                yield new Outcome(ReportStatus.BLOCKED, null, null, null, null, null, block(target, report
                        .targetId(), measure(report, null)), null, null, false);
            }
            case REVIEW_REQUEST -> {
                if (!illegal || !(open || blocked) || review != null) {
                    throw new ConflictException();
                }
                LocalDate on = reviewDate(request.reviewDate(), null);
                // 심의 중에는 차단을 유지한다. 접수로만 받았던 글이면 이때 막는다.
                yield new Outcome(ReportStatus.BLOCKED, null, null, on, null, null, open
                        ? block(target, report.targetId(), measure(report, null))
                        : null, null, "review-requested", false);
            }
            case REVIEW_RESULT -> {
                if (!illegal || !blocked || !reviewPending || requestedOn == null) {
                    throw new ConflictException();
                }
                if (request.reviewResult() == null) {
                    throw InvalidInputException.of("reviewResult", "kasl.report.error.review-result");
                }
                LocalDate on = reviewDate(request.reviewDate(), requestedOn);
                if (request.reviewResult() == ReviewResult.APPLICABLE) {
                    // "해당" 통보: 지체 없이 지운다(시행령 제30조의5 ⑤). 풀 수 없다. 보류가 걸려 있어도 지운다(사본은 보류 상세에 남는다).
                    remove(target, report, measure(report, null));
                    yield new Outcome(ReportStatus.REMOVED, null, null, requestedOn, on, ReviewResult.APPLICABLE,
                            null, "removed", "removed", false);
                }
                // "비해당"과 "심의하지 않음": 차단은 그대로 두고 관리자가 풀지 지울지 정한다(점검 알림에 다시 뜬다).
                yield new Outcome(ReportStatus.BLOCKED, null, null, requestedOn, on, request.reviewResult(),
                        null, null, null, false);
            }
        };
    }

    /** 막은 조치를 글쓴이에게 알리는지: 임시조치는 언제나 알리고, 그 밖은 보이던 글을 막았을 때만 알린다. */
    private static @Nullable AuthorMail hideNotice(Outcome outcome) {
        BeforeHide before = outcome.hide();
        if (before == null) {
            return null;
        }
        return outcome.authorMail() == null ? before.notice() : before.reachable();
    }

    /**
     * 신고 삭제. 보류가 걸려 있어도 평소대로 지운다: 영장·법원 명령, 법령상 보존 의무의 보류는 걸 때 뜬 사본이 보류 상세에 남는다. 불법촬영물등이면 다른 글의 같은 이미지를 함께 격리하고 그 글의
     * 사본에 열람 제한 표시를 켠다.
     */
    private void remove(ReportTarget target, ReportView report, ReportMeasureContext measure) {
        // 불법촬영물등이면 다른 글의 같은 이미지(복사해 만든 사본 포함)도 함께 격리하고 사본에 열람 제한을 표시한다. 글의 파일이 남아 있을 때 찾는다
        removals.beforeRemove(target, report.targetId(), report.id());
        target.remove(report.targetId(), measure);
    }

    /**
     * 수사기관 신고의 기록 (아동·청소년의 성보호에 관한 법률 제34조 ②). 신고의무 기관이 아동·청소년성착취물 사유가 있는 신고를 삭제로 처리하면 신고한 날과 기관이 꼭 있다. 그 밖에는 적은 것만
     * 받는다. 아무것도 적지 않았으면 {@code null}이다.
     *
     * @throws InvalidInputException
     *             꼭 있어야 하는데 빠졌거나, 날이 앞날이거나, 기관 없이 날이나 접수번호만 적었을 때
     */
    private @Nullable InvestigatorReport investigatorReport(ReportView report, ReportHandleRequest request,
            Outcome outcome) {
        boolean required = outcome.status() == ReportStatus.REMOVED && report.illegalKinds()
                .contains(IllegalFilmingKind.CHILD_SEXUAL_EXPLOITATION) && childProtectionReporter.getAsBoolean();
        LocalDate on = request.investigatorReportedOn();
        String agency = blankToNull(request.investigatorAgency());
        String receipt = blankToNull(request.investigatorReceipt());
        if (!required && on == null && agency == null && receipt == null) {
            return null;
        }
        if (on == null || on.isAfter(KstTime.today(clock))) {
            throw InvalidInputException.of("investigatorReportedOn", "kasl.report.error.investigator-date");
        }
        if (agency == null) {
            throw InvalidInputException.of("investigatorAgency", "kasl.report.error.investigator-agency");
        }
        return new InvestigatorReport(on, agency, receipt);
    }

    /** 불법촬영물 사유의 글을 풀거나 조치하지 않기로 할 때는 "직접 확인했고 불법촬영물이 아니다"를 확인해야 한다. */
    private boolean requireConfirmed(boolean illegal, String targetType, ReportHandleRequest request) {
        if (!illegal) {
            return false;
        }
        if (!Boolean.TRUE.equals(request.confirmedNotIllegal())) {
            String own = mails.confirmNotIllegalKey(targetType);
            throw InvalidInputException.of("confirmedNotIllegal", own == null
                    ? "kasl.report.error.confirm-not-illegal"
                    : own);
        }
        return true;
    }

    /**
     * 위원회가 심의하지 않기로 하고 통보한 사유(정보통신에 관한 심의규정 제11조 ⑤). "심의하지 않음"에는 꼭 있고, 그 밖의 처리에서는 받지 않는다.
     */
    private static @Nullable String reviewReason(ReportHandleRequest request) {
        String reason = blankToNull(request.reviewReason());
        boolean notReviewed = request.action() == ReportAction.REVIEW_RESULT
                && request.reviewResult() == ReviewResult.NOT_REVIEWED;
        if (notReviewed && reason == null) {
            throw InvalidInputException.of("reviewReason", "kasl.report.error.review-reason");
        }
        return notReviewed ? reason : null;
    }

    private LocalDate reviewDate(@Nullable LocalDate given, @Nullable LocalDate notBefore) {
        LocalDate today = KstTime.today(clock);
        LocalDate on = given == null ? today : given;
        if (on.isAfter(today) || (notBefore != null && on.isBefore(notBefore))) {
            throw InvalidInputException.of("reviewDate", "kasl.report.error.review-date");
        }
        return on;
    }

    /**
     * 정식 신고의 처리 결과 통지 기한을 늘린다 (유통방지 고시 제5조 ③). 신고인에게 연장 사유와 처리 완료 예정일을 바로 알린다. 고시는 한 번의 연장을 허용하고 의무는 사전조치의무사업자에게 있다: 질문
     * 7이 "예"인 사이트는 두 번째 연장을 거부한다. 그 밖의 사이트("아니요")는 두 번째 연장도 받고 감사 기록에 {@code repeated}와 앞의 예정일을 남긴다(화면은 두 번째부터 경고를
     * 보인다). 연장을 거부해도 처리와 결과 통지는 그대로 할 수 있다.
     *
     * @throws ConflictException
     *             정식 신고가 아니거나 이미 결과를 알렸을 때, 읽었던 버전이 다를 때
     * @throws ReportNoticeExtensionLimitException
     *             사전조치의무사업자의 사이트에서 고시가 허용하는 횟수만큼 이미 연장했을 때
     * @throws InvalidInputException
     *             새 기한이 지금 기한(늘렸으면 늘린 예정일)보다 늦지 않을 때(필드 {@code until})
     */
    public ReportView extendNotice(long id, ReportNoticeExtensionRequest request, AdminPrincipal admin) {
        transaction.executeWithoutResult(status -> {
            ReportView report = get(id);
            ReportNotice notice = report.notice();
            if (report.version() != request.version() || notice == null || notice.notifiedAt() != null) {
                throw new ConflictException();
            }
            LocalDate previousUntil = notice.extendedUntil();
            // 표에는 마지막 연장만 남는다. 한도를 지키는 사이트에서는 연장한 수가 0이나 1이라 이것으로 정확히 센다
            int extensions = previousUntil == null ? 0 : 1;
            if (notice.extensionLimited() && extensions >= ComplianceDefaults.PREVENTIVE_RESULT_NOTICE_EXTENSIONS) {
                throw new ReportNoticeExtensionLimitException();
            }
            LocalDate current = previousUntil == null ? notice.dueOn() : previousUntil;
            if (!request.until()
                    .isAfter(current)) {
                throw InvalidInputException.of("until", "kasl.report.error.notice-until");
            }
            String reason = request.reason()
                    .strip();
            if (!contacts.extend(id, previousUntil, request.until(), reason)) {
                throw new ConflictException();
            }
            jdbcClient.sql("UPDATE kasl.report SET version = version + 1 WHERE id = :id")
                    .param("id", id)
                    .update();
            AuditEntry.Builder entry = AuditEntry.builder(ReportAuditAction.NOTICE_EXTEND)
                    .target(ReportLookup.SUBJECT_TYPE, id)
                    .detail("dueOn", notice.dueOn()
                            .toString())
                    .detail("until", request.until()
                            .toString())
                    .detail("reason", reason)
                    .detail("extendedBy", admin.id());
            if (previousUntil != null) {
                // 고시가 허용하는 한 번을 넘긴 연장
                entry.detail("repeated", true)
                        .detail("previousUntil", previousUntil.toString());
            }
            auditLog.record(entry.build());
            contacts.find(id)
                    .ifPresent(contact -> {
                        FormalContact value = contact.value();
                        if (value != null) {
                            mails.noticeExtended(value.email(), contact.locale(), request.until(), reason);
                        }
                    });
        });
        return get(id);
    }

    // ---- 다시 적용 ----

    /**
     * 신고 조치의 다시 적용 기록. 대상은 콘텐츠의 종류와 id로 가리킨다. 값은 {@link MeasureRecord}에 있다.
     */
    private void recordMeasure(String kind, String targetType, long targetId, ReportReason reason,
            ReportMeasureContext measure, @Nullable AuthorMail hideNotice) {
        replayLog.record(kind, ReplayTarget.of(targetType, targetId), MeasureRecord.of(reason, measure, hideNotice)
                .toPayload());
    }

    /**
     * 다시 적용: 백업 뒤에 막았던 글을 다시 막는다. 여러 번 실행해도 결과가 같다.
     *
     * <p>
     * 복원된 DB의 신고는 백업 시점의 상태다(접수만 됐거나, 아예 없다). 막은 글을 관리자가 다시 판단할 수 있게 그 글의 신고를 "바로 차단, 판단 대기"로 맞춘다: 처리 전인 신고가 있으면 그것을,
     * 없으면 신고한 사람 없는 신고 한 건을 만든다. 점검 알림({@code report-urgent})에 뜬다. 조치 기록이 끊기지 않게 감사 로그({@code report.replay})에도 남긴다.
     *
     * <p>
     * 메일은 보내지 않는다. 막은 사실을 글쓴이에게 알렸는지는 기록한 대로 되살려, 다시 공개할 때 알릴지 정하는 데 쓴다.
     *
     * @param measure
     *            기록한 조치
     * @return 막았으면 참. 등록되지 않은 종류이거나 없는 글, 이미 막힌 글이면 거짓
     */
    public boolean blockForReplay(String targetType, long targetId, MeasureRecord measure) {
        ReportTarget target = targets().get(targetType);
        if (target == null) {
            return false;
        }
        Instant now = clock.instant();
        Instant until = measure.until();
        AuthorMail authorNotice = measure.authorNotice();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            lockTargets(List.of(new TargetKey(targetType, targetId)));
            if (!target.blockForReplay(targetId, measure.replayContext(hasPendingIllegalFilmingReport(targetType,
                    targetId)))) {
                return Boolean.FALSE;
            }
            int updated = jdbcClient.sql("""
                    UPDATE kasl.report
                       SET status = 'BLOCKED', auto_blocked = true, measure_until = :until,
                           author_hide_notice = :authorNotice, blocked_at = coalesce(blocked_at, :now),
                           version = version + 1
                     WHERE target_type = :type AND target_id = :targetId AND status IN ('OPEN', 'BLOCKED')
                    """)
                    .param("authorNotice", authorNotice == null ? null : authorNotice.name(), Types.VARCHAR)
                    .param("until", until == null ? null : Timestamp.from(until))
                    .param("now", Timestamp.from(now))
                    .param("type", targetType)
                    .param("targetId", targetId)
                    .update();
            ReportReason replayed = measure.reason();
            // 불법촬영물등으로 막은 기록인데 복원된 DB에 그 글의 불법촬영물등 신고가 없으면(백업 뒤에 다른 사유의 신고를 표시해 막았다) 그 신고를 남긴다:
            // 보관 기간과 신고기록목록이 그 행을 본다
            if (updated == 0 || (replayed == ReportReason.ILLEGAL_FILMING && !hasIllegalReport(targetType,
                    targetId))) {
                jdbcClient.sql("""
                        INSERT INTO kasl.report (target_type, target_id, reason, status, auto_blocked,
                                                        measure_until, author_hide_notice, created_at,
                                                        blocked_at, origin)
                        VALUES (:type, :targetId, :reason, 'BLOCKED', true, :until, :authorNotice, :now, :now,
                                :origin)
                        """)
                        .param("origin", (measure.ground() == MeasureGround.OPERATOR
                                ? ReportOrigin.OPERATOR
                                : ReportOrigin.REPORT).name())
                        .param("authorNotice", authorNotice == null ? null : authorNotice.name(), Types.VARCHAR)
                        .param("type", targetType)
                        .param("targetId", targetId)
                        .param("reason", replayed.name())
                        .param("until", until == null ? null : Timestamp.from(until))
                        .param("now", Timestamp.from(now))
                        .update();
            }
            recordReplayAudit("block", targetType, targetId);
            return Boolean.TRUE;
        }));
    }

    /**
     * 다시 적용: 백업 뒤에 지웠던 글을 다시 지운다. 그 글의 처리 전인 신고는 "삭제"로 닫는다. 여러 번 실행해도 결과가 같다.
     *
     * <p>
     * 불법촬영물등으로 지운 기록인데 복원된 DB에 그 글의 불법촬영물등 신고가 없으면(백업 뒤에 다른 사유의 신고를 표시해 지웠다) 신고한 사람 없는 불법촬영물등 신고 한 건을 "삭제"로 남긴다: 보관 기간과
     * 신고기록목록, 같은 이미지 격리와 보류 사본의 열람 제한 표시가 그 행을 본다.
     *
     * @param measure
     *            기록한 조치
     * @return 지웠으면 참. 등록되지 않은 종류이거나 없는 글, 이미 지운 글이면 거짓
     */
    public boolean removeForReplay(String targetType, long targetId, MeasureRecord measure) {
        ReportTarget target = targets().get(targetType);
        if (target == null) {
            return false;
        }
        Instant now = clock.instant();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            lockTargets(List.of(new TargetKey(targetType, targetId)));
            // 같은 이미지 격리와 사본의 열람 제한 표시가 이 행을 보도록 지우기 전에 남긴다. 지우지 못하면 되돌린다
            if (measure.reason() == ReportReason.ILLEGAL_FILMING && target.exists(targetId) && !hasIllegalReport(
                    targetType, targetId)) {
                jdbcClient.sql("""
                        INSERT INTO kasl.report (target_type, target_id, reason, status, auto_blocked, handled_at,
                                                        created_at, origin)
                        VALUES (:type, :targetId, 'ILLEGAL_FILMING', 'REMOVED', false, :now, :now, :origin)
                        """)
                        .param("origin", (measure.ground() == MeasureGround.OPERATOR
                                ? ReportOrigin.OPERATOR
                                : ReportOrigin.REPORT).name())
                        .param("type", targetType)
                        .param("targetId", targetId)
                        .param("now", Timestamp.from(now))
                        .update();
            }
            boolean pendingIllegal = hasPendingIllegalFilmingReport(targetType, targetId);
            removals.beforeRemove(target, targetId, null);
            if (!target.removeForReplay(targetId, measure.replayContext(pendingIllegal))) {
                status.setRollbackOnly();
                return Boolean.FALSE;
            }
            List<Long> closed = jdbcClient.sql("""
                    UPDATE kasl.report
                       SET status = 'REMOVED', measure_until = NULL, handled_at = :now, formal_token_hash = NULL,
                           formal_token_expires_at = NULL, version = version + 1
                     WHERE target_type = :type AND target_id = :targetId AND status IN ('OPEN', 'BLOCKED')
                    RETURNING id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("type", targetType)
                    .param("targetId", targetId)
                    .query((result, rowNumber) -> result.getLong(1))
                    .list();
            for (long id : closed) {
                contacts.close(id);
            }
            target.finishDeletion(targetId);
            releasePurge(targetType, targetId);
            recordReplayAudit("remove", targetType, targetId);
            return Boolean.TRUE;
        }));
    }

    /** 그 글에 불법촬영물등 신고(처리 중에 표시한 신고 포함)가 있는지. 상태와 관계없다. */
    private boolean hasIllegalReport(String targetType, long targetId) {
        return Boolean.TRUE.equals(jdbcClient
                .sql("""
                        SELECT EXISTS (SELECT 1 FROM kasl.report WHERE target_type = :type AND target_id = :targetId AND illegal)
                        """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query((result, rowNumber) -> result.getBoolean(1))
                .single());
    }

    private void recordReplayAudit(String measure, String targetType, long targetId) {
        auditLog.record(AuditEntry.builder(ReportAuditAction.REPLAY)
                .actor(AuditActor.system("replay"))
                .detail("measure", measure)
                .detail("targetType", targetType)
                .detail("targetId", targetId)
                .build());
    }

    private static int requireDays(@Nullable Integer days) {
        if (days == null || days < 1 || days > MAX_MEASURE_DAYS) {
            throw InvalidInputException.of("days", "kasl.report.error.days", MAX_MEASURE_DAYS);
        }
        return days;
    }

    /** 게시자의 메일에 적을 글의 제목. 제목이 없는 콘텐츠와, 제목을 언제나 가리는 불법촬영물등 신고면 {@code null}. */
    private static @Nullable String authorMailTitle(ReportTarget target, ReportView report) {
        if (report.illegalFilming() || !target.exists(report.targetId())) {
            return null;
        }
        return blankToNull(target.title(report.targetId()));
    }

    /** 기관 등의 요청을 게시자에게 알리는 메일에 적을 글의 제목. 제목이 없는 콘텐츠와, 제목을 언제나 가리는 불법촬영물등 신고가 있는 글이면 {@code null}. */
    @Nullable
    String authorMailTitle(ReportTarget target, String targetType, long targetId) {
        if (hasIllegalReport(targetType, targetId) || !target.exists(targetId)) {
            return null;
        }
        return blankToNull(target.title(targetId));
    }

    /**
     * 조치를 게시자와 신고인에게 알린다(정보통신망법 제44조의2 ②, 유통방지 고시 제5조 ③). 신고인이 연락처(정식 신고, 권리침해 신고의 이메일)를 남겼으면 그 주소로, 아니면 신고한 회원의 계정
     * 이메일로 보낸다. 처리가 끝난 결과를 보냈으면 정식 신고의 "결과 통지"로 적는다.
     *
     * <p>
     * 푼 것은 가린 사실을 알린 게시자에게만 알린다: 알린 적이 없는데 알리면 가려졌던 사실이 드러난다. 게시자가 지운 글이면 알리지 않는다.
     *
     * @param author
     *            게시자의 통지 주소. 조치하기 전에 읽은 값이다: 비회원 댓글을 지우면 주소도 함께 비워진다
     * @param authorMember
     *            게시자인 회원. 조치하기 전에 읽은 값이다. 회원이 아니면 {@code null}
     * @param authorTitle
     *            게시자의 메일에 적을 글의 제목. 없으면 {@code null}
     */
    private void notifyParties(ReportView report, Outcome outcome, ReportTarget target,
            Optional<ReportTarget.NoticeContact> author, @Nullable Long authorMember, @Nullable String authorTitle) {
        Function<Locale, @Nullable String> url = locale -> mailAddress(report.location(), report.targetType(), report
                .targetId(), locale);
        String authorMail = authorMail(report, outcome.authorMail());
        BeforeHide before = outcome.hide();
        boolean restored = outcome.status() == ReportStatus.RESTORED;
        AuthorMail release = report.deletion() != null
                ? AuthorMail.NOT_SENT
                : releaseNotice(report.authorHideNotice(), author);
        if (before != null && authorMail == null) {
            tellHidden(report.id(), target, report.targetId(), before);
        } else if (before != null) {
            saveHideNotice(report.id(), target, report.targetId(), before.reachable());
        } else if (restored) {
            saveReleaseNotice(report.id(), release);
        }
        if (authorMail != null && (!restored || release == AuthorMail.SENT)) {
            author.ifPresent(
                    found -> mails.measure(found.email(), found.localeTag(), "author." + authorMail, report,
                            url, authorTitle, outcome.until(), clock.instant(), measureObjection(report, outcome,
                                    target, authorMember)));
        }
        String reporterMail = outcome.reporterMail();
        if (reporterMail == null) {
            return;
        }
        Optional<Contact> contact = contacts.find(report.id());
        if (contact.isPresent()) {
            FormalContact value = contact.get()
                    .value();
            if (value != null) {
                mails.measure(value.email(), contact.get()
                        .locale(), "reporter." + reporterMail, report, url, null, outcome.until(), clock.instant(),
                        null);
                if (outcome.status()
                        .closed()) {
                    contacts.markNotified(report.id());
                }
            }
            return;
        }
        // 신고한 회원의 id는 화면에 내지 않으므로 여기서만 읽는다.
        if (participants == null) {
            return;
        }
        ReportParticipants known = participants;
        Optional<ReportTarget.NoticeContact> reporter = jdbcClient.sql(
                "SELECT reporter_member_id FROM kasl.report WHERE id = :id AND reporter_member_id IS NOT NULL")
                .param("id", report.id())
                .query(Long.class)
                .optional()
                .flatMap(known::contact);
        reporter.ifPresent(
                found -> mails.measure(found.email(), found.localeTag(), "reporter." + reporterMail, report,
                        url, null, outcome.until(), clock.instant(), null));
    }

    // ---- 게시자의 의견 ----

    /**
     * 게시자에게 조치를 알리는 메일에 넣을 의견 제출 링크. 받지 않는 사이트이거나 조치가 끝났거나(해제) 게시자가 스스로 삭제한 글이면 {@code null}이고 메일은 문의처를 안내한다.
     *
     * <p>
     * 삭제하면서 비회원의 통지 주소도 비워진 글은 의견을 받아도 회신을 보낼 수 없다. 회신하려고 주소를 따로 남기지 않고 문의처를 안내한다.
     */
    private ReportMails.@Nullable ObjectionLink measureObjection(ReportView report, Outcome outcome,
            ReportTarget target, @Nullable Long authorMember) {
        boolean removed = outcome.status() == ReportStatus.REMOVED;
        if (!removed && outcome.status() != ReportStatus.BLOCKED) {
            return null;
        }
        if (removed && authorMember == null && authorContact(target, report.targetId()).isEmpty()) {
            return null;
        }
        return objectionLink(objections.invite(report.id(), removed, authorMember, clock.instant()));
    }

    private ReportMails.@Nullable ObjectionLink objectionLink(ReportObjections.@Nullable Invitation invitation) {
        String path = objections.pagePath();
        if (invitation == null || path == null) {
            return null;
        }
        // 값은 주소의 조각에 넣는다: 서버의 접속 기록과 다른 사이트로 넘어가는 주소에 남지 않는다
        return new ReportMails.ObjectionLink(locale -> baseUrl + mails.pathPrefix(locale) + path + "#" + invitation
                .token(), invitation.until(), invitation.member());
    }

    /** 조치를 알릴 게시자가 회원이면 그 회원의 id. 회원이 아니거나 탈퇴했으면 {@code null}. */
    private @Nullable Long authorMember(ReportTarget target, long targetId) {
        Long memberId = target.authorMemberId(targetId);
        return memberId == null || participants == null || participants.contact(memberId)
                .isEmpty() ? null : memberId;
    }

    /**
     * 메일의 일회용 링크로 게시자의 의견을 받는다.
     *
     * @param memberId
     *            로그인한 회원. 로그인하지 않았으면 {@code null}
     * @throws NotFoundException
     *             의견 제출 화면으로 의견을 받지 않는 사이트일 때
     * @throws ReportObjectionLoginRequiredException
     *             회원 게시자에게 보낸 링크인데 로그인하지 않았을 때
     * @throws InvalidInputException
     *             값이 맞지 않거나 기한이 지났거나 이미 제출했거나, 다른 회원으로 로그인했을 때(필드 {@code token}). 어느 경우인지 구분하지 않는다
     */
    public void submitObjection(String token, String body, @Nullable Long memberId, Locale locale) {
        if (!objections.enabled()) {
            throw new NotFoundException();
        }
        boolean member = token.startsWith(ReportObjections.MEMBER_TOKEN);
        if (member && memberId == null) {
            throw new ReportObjectionLoginRequiredException();
        }
        Instant now = clock.instant();
        String hash = ReportObjections.hash(token, memberId);
        long id = objections.findByToken(hash, now)
                .orElseThrow(Reports::objectionTokenRejected);
        transaction.executeWithoutResult(status -> {
            lockReportsOfTarget(id);
            // 기다리는 동안 다른 요청이 먼저 제출했거나 관리자가 조치를 해제했을 수 있다
            if (!objections.findByToken(hash, now)
                    .equals(Optional.of(id))) {
                throw objectionTokenRejected();
            }
            receiveObjection(id, body, member ? memberId : null, locale, now);
        });
    }

    private static InvalidInputException objectionTokenRejected() {
        return InvalidInputException.of("token", "kasl.report.error.objection-token");
    }

    /**
     * 사이트의 화면에서 로그인한 회원 게시자의 의견을 받는다.
     *
     * @throws NotFoundException
     *             의견 제출 화면으로 의견을 받지 않는 사이트이거나, 없는 글이거나, 그 회원이 작성한 글이 아닐 때
     * @throws ConflictException
     *             의견을 받는 조치가 없거나 이미 제출했을 때
     */
    public void submitObjection(String targetType, long targetId, String body, long memberId, Locale locale) {
        ReportTarget target = targets().get(targetType);
        if (!objections.enabled() || target == null || !Long.valueOf(memberId)
                .equals(target.authorMemberId(targetId))) {
            throw new NotFoundException();
        }
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            lockTargets(List.of(new TargetKey(targetType, targetId)));
            long id = objections.submittable(targetType, targetId, now)
                    .orElseThrow(() -> new ConflictException("kasl.report.error.objection-closed"));
            receiveObjection(id, body, memberId, locale, now);
        });
    }

    /** 의견을 저장하고 게시자에게 접수를 알린다. 메일과 감사 기록에 의견의 내용을 넣지 않는다. 신고한 사람에게는 알리지 않는다. */
    private void receiveObjection(long id, String body, @Nullable Long memberId, Locale locale, Instant now) {
        ReportView report = get(id);
        objections.save(id, memberId, body.strip(), mails.locale(locale.toLanguageTag())
                .toLanguageTag(), now);
        AuditEntry.Builder entry = AuditEntry.builder(ReportAuditAction.OBJECTION_SUBMIT)
                .target(ReportLookup.SUBJECT_TYPE, id)
                .detail("targetType", report.targetType())
                .detail("targetId", report.targetId());
        if (memberId == null) {
            entry.actor(AuditActor.system("report"));
        }
        auditLog.record(entry.build());
        objectionContact(report, memberId).ifPresent(author -> mails.objectionReceived(author.email(), author
                .localeTag(), report.targetType(), now));
    }

    private Optional<ReportTarget.NoticeContact> objectionContact(ReportView report, @Nullable Long memberId) {
        if (memberId != null && participants != null) {
            return participants.contact(memberId);
        }
        ReportTarget target = targets().get(report.targetType());
        return target == null ? Optional.empty() : authorContact(target, report.targetId());
    }

    private boolean pendingObjection(long reportId) {
        return objections.find(reportId)
                .filter(found -> found.status() == ObjectionStatus.RECEIVED)
                .isPresent();
    }

    /**
     * 조치하면서 게시자에게 보낼 회신. 회신을 기다리는 의견이 있는 신고를 해제·삭제하거나 임시조치의 기간을 다시 정하면 꼭 있다: 그 조치가 의견에 대한 답이다. 그 밖의 조치에서는 받지 않는다(조치 없이
     * 회신만 할 때는 {@link #answerObjection(long, ReportObjectionAnswerRequest, AdminPrincipal)}).
     *
     * @throws InvalidInputException
     *             꼭 있어야 하는데 없거나, 받지 않는 조치에 있을 때(필드 {@code objectionAnswer})
     */
    private @Nullable String objectionAnswer(ReportView report, ReportHandleRequest request, Outcome outcome) {
        String answer = blankToNull(request.objectionAnswer());
        boolean required = (outcome.status()
                .closed() || request.action() == ReportAction.TEMPORARY_BLOCK) && pendingObjection(report.id());
        if (required && answer == null) {
            throw InvalidInputException.of("objectionAnswer", "kasl.report.error.objection-answer");
        }
        if (!required && answer != null) {
            throw InvalidInputException.of("objectionAnswer", "kasl.report.error.objection-answer-unused");
        }
        return answer;
    }

    private static ReportObjectionResult objectionResult(ReportStatus status) {
        return switch (status) {
            case RESTORED -> ReportObjectionResult.RELEASED;
            case REMOVED -> ReportObjectionResult.REMOVED;
            case OPEN, BLOCKED, DISMISSED -> ReportObjectionResult.KEPT;
        };
    }

    /**
     * 조치를 유지하면서 게시자의 의견에 회신한다.
     *
     * @throws ConflictException
     *             회신을 기다리는 의견이 없거나 다른 관리자가 먼저 처리했을 때
     */
    public ReportView answerObjection(long id, ReportObjectionAnswerRequest request, AdminPrincipal admin) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            lockReportsOfTarget(id);
            ReportView report = get(id);
            if (report.version() != request.version() || !pendingObjection(id)) {
                throw new ConflictException();
            }
            ReportTarget target = targets().get(report.targetType());
            answerObjection(report, ReportObjectionResult.KEPT, request.answer()
                    .strip(), target == null ? Optional.empty() : authorContact(target, report.targetId()), admin, now);
            jdbcClient.sql("UPDATE kasl.report SET version = version + 1 WHERE id = :id")
                    .param("id", id)
                    .update();
        });
        return get(id);
    }

    /** 회신을 저장하고 의견을 제출한 게시자에게 보낸다. 탈퇴했거나 주소가 없으면 저장만 한다. */
    private void answerObjection(ReportView report, ReportObjectionResult result, String answer,
            Optional<ReportTarget.NoticeContact> author, AdminPrincipal admin, Instant now) {
        ReportObjections.Objection objection = objections.find(report.id())
                .orElseThrow(ConflictException::new);
        if (!objections.answer(report.id(), result, answer, admin.id(), admin.displayName(), now)) {
            throw new ConflictException();
        }
        Long memberId = objection.memberId();
        Optional<ReportTarget.NoticeContact> contact = memberId == null || participants == null
                ? author
                : participants.contact(memberId);
        auditLog.record(AuditEntry.builder(ReportAuditAction.OBJECTION_ANSWER)
                .target(ReportLookup.SUBJECT_TYPE, report.id())
                .detail("result", result.name())
                .detail("answer", answer)
                .detail("mailed", contact.isPresent())
                .build());
        boolean removed = report.status() == ReportStatus.REMOVED;
        contact.ifPresent(found -> mails.objectionAnswered(found.email(), found.localeTag(), report.targetType(),
                report.targetId(), locale -> mailAddress(report.location(), report.targetType(), report.targetId(),
                        locale),
                result, removed, answer));
    }

    /**
     * 게시자에게 보낼 문구의 이름. 운영자가 직접 한 조치에는 신고라는 말이 없는 문구를 쓴다: 신고가 없었는데 신고가 있었다고 알리면 사실과 다르다. 불법촬영물등으로 삭제했으면 사유의 종류도 적지 않는
     * 문구를 쓴다.
     */
    private static @Nullable String authorMail(ReportView report, @Nullable String name) {
        if (name == null || report.reporter() != ReporterKind.OPERATOR) {
            return name;
        }
        return switch (name) {
            case "blocked" -> "operator-blocked";
            case "removed" -> report.illegalFilming() ? "operator-removed-fact" : "operator-removed";
            default -> name;
        };
    }

    /** 푼 사실을 글쓴이에게 알릴지. 주소가 없으면 관리자가 알 수 있게 그 사실을 먼저 적는다. */
    private static AuthorMail releaseNotice(@Nullable AuthorMail hide,
            Optional<ReportTarget.NoticeContact> author) {
        if (author.isEmpty()) {
            return AuthorMail.NO_ADDRESS;
        }
        return hide == AuthorMail.SENT ? AuthorMail.SENT : AuthorMail.NOT_SENT;
    }

    // ---- 기관 등의 요청 ----

    /**
     * 그 종류의 신고 대상. 등록되지 않은 종류면 {@code null}.
     */
    @Nullable
    ReportTarget target(String targetType) {
        return targets().get(targetType);
    }

    /**
     * 기관 등의 요청으로 글을 막는다. 부른 쪽의 트랜잭션 안에서, 막을 글을 모두 {@link #lockTargets}로 잠근 뒤에 쓴다. 그 글마다 신고 행을 하나 만들어(요청한 곳은
     * {@code agency_name}, 경로는 공문) 가림·다시 적용·잠가 둔 삭제를 일반 신고와 같은 코드로 처리한다. 등록한 관리자가 이미 판단한 것으로 적어(처리한 사람·시각) 신고 처리의 "판단
     * 대기" 알림에 뜨지 않게 한다. 임시조치의 기간은 없다.
     *
     * @param notifies
     *            막은 사실을 부른 쪽이 글쓴이에게 알리는지
     * @return 만든 신고 행의 id
     */
    long blockForLegalRequest(long requestId, ReportTarget target, long targetId, ReportReason reason,
            String requester, boolean notifies, AdminPrincipal admin, Instant now) {
        locations.require(target, targetId);
        ReportMeasureContext measure = legalMeasure(requestId, reason, target.type(), targetId);
        BeforeHide before = block(target, targetId, measure);
        AuthorMail notice = before.told()
                ? AuthorMail.SENT
                : notifies ? before.reachable() : AuthorMail.NOT_SENT;
        recordMeasure(REPLAY_BLOCK, target.type(), targetId, reason, measure, notice);
        long id = insert(target.type(), targetId, reason, Set.of(), null, null, null, ReportStatus.BLOCKED, false,
                requester, AgencyChannel.DOCUMENT, null, now, target);
        jdbcClient.sql("""
                UPDATE kasl.report
                   SET legal_request_id = :requestId, handled_by = :adminId, handled_by_name = :adminName,
                       handled_at = :now
                 WHERE id = :id
                """)
                .param("requestId", requestId)
                .param("adminId", admin.id())
                .param("adminName", admin.displayName())
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
        saveHideNotice(id, target, targetId, notice);
        return id;
    }

    /**
     * 기관 등의 요청으로 막은 글을 지우거나(이의신청 기각, 재개 요청 없음 등) 되돌린다(요청 철회, 재개 등). 부른 쪽의 트랜잭션 안에서, 처리할 글을 모두 {@link #lockTargets}로 잠근
     * 뒤에 쓴다. 되돌릴 때 그 글을 다른 신고·요청이 아직 막고 있으면 글은 막힌 채 둔다. 보류가 걸려 있어도 지운다(사본은 보류 상세에 남는다).
     *
     * @param adminId
     *            처리한 관리자. 예약 작업이면 {@code null}
     * @param notifies
     *            다시 공개되면 글쓴이에게 알리는 요청인지
     * @return 다시 공개된 것을 글쓴이에게 알릴지와 알릴 수 있는지. 다시 공개되지 않았으면(지웠거나, 계속 가려져 있거나, 이미 끝난 신고 행) {@code null}
     */
    @Nullable
    AuthorMail finishLegalReport(long reportId, boolean remove, boolean notifies, @Nullable Long adminId,
            @Nullable String adminName, Instant now) {
        lockReportsOfTarget(reportId);
        ReportView report = find(reportId).orElse(null);
        if (report == null || report.status() != ReportStatus.BLOCKED) {
            return null;
        }
        ReportTarget target = targets().get(report.targetType());
        if (target == null) {
            return null;
        }
        Long requestId = report.legalRequestId();
        ReportMeasureContext measure = requestId == null
                ? measure(report, null)
                : legalMeasure(requestId, report.reason(), report.targetType(), report.targetId());
        ReportStatus status = remove ? ReportStatus.REMOVED : ReportStatus.RESTORED;
        if (remove) {
            if (target.exists(report.targetId())) {
                remove(target, report, measure);
            }
            recordMeasure(REPLAY_REMOVE, report.targetType(), report.targetId(), report.reason(), measure, null);
        }
        jdbcClient.sql("""
                UPDATE kasl.report
                   SET status = :status, handled_by = :adminId, handled_by_name = :adminName, handled_at = :now,
                       handle_note = NULL, version = version + 1
                 WHERE id = :id
                """)
                .param("status", status.name())
                .param("adminId", adminId, Types.BIGINT)
                .param("adminName", adminName, Types.VARCHAR)
                .param("now", Timestamp.from(now))
                .param("id", reportId)
                .update();
        AuditEntry.Builder entry = AuditEntry.builder(ReportAuditAction.HANDLE)
                .target(ReportLookup.SUBJECT_TYPE, reportId)
                .detail("targetType", report.targetType())
                .detail("targetId", report.targetId())
                .detail("reason", report.reason()
                        .name())
                .detail("action", (remove ? ReportAction.REMOVE : ReportAction.RESTORE).name())
                .detail("result", status.name())
                .detail("legalRequestId", report.legalRequestId());
        if (adminId == null) {
            entry.actor(AuditActor.system(LegalRequests.SYSTEM_ACTOR));
        }
        auditLog.record(entry.build());
        AuthorMail notice = null;
        if (!remove && target.exists(report.targetId()) && !blockedByOther(report.targetType(), report
                .targetId(), reportId)) {
            target.unblock(report.targetId(), measure);
            if (report.deletion() == null && target.visibleToOthers(report.targetId())) {
                notice = notifies
                        ? releaseNotice(report.authorHideNotice(), authorContact(target, report.targetId()))
                        : AuthorMail.NOT_SENT;
            }
        }
        if (!remove) {
            saveReleaseNotice(reportId, notice == null ? AuthorMail.NOT_SENT : notice);
        }
        finishDeletionIfSettled(target, report.targetType(), report.targetId());
        return notice;
    }

    /** 다른 신고·요청이 그 글을 막고 있는지. 풀지 정할 때는 글의 잠금을 잡은 뒤에 본다: 커밋되지 않은 새 신고는 보이지 않는다. */
    private boolean blockedByOther(String targetType, long targetId, long reportId) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.report
                 WHERE target_type = :type AND target_id = :targetId AND status = 'BLOCKED' AND id <> :reportId
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .param("reportId", reportId)
                .query(Integer.class)
                .single() > 0;
    }

    /**
     * 글쓴이에게 알릴 주소: 회원이면 계정 이메일, 아니면 기능이 아는 통지 주소(비회원 댓글의 통지용 이메일). 없으면 비어 있다.
     */
    Optional<ReportTarget.NoticeContact> authorContact(ReportTarget target, long targetId) {
        Long authorId = target.authorMemberId(targetId);
        Optional<ReportTarget.NoticeContact> author = authorId == null || participants == null
                ? Optional.empty()
                : participants.contact(authorId);
        if (author.isEmpty()) {
            author = Optional.ofNullable(target.authorNoticeContact(targetId));
        }
        return author;
    }

    /** 회원 모듈의 연결. 없으면 {@code null}. */
    @Nullable
    ReportParticipants participants() {
        return participants;
    }

    // ---- 점검 알림 ----

    /**
     * 그때부터 접수한 신고의 수(대시보드의 "이번 주"). 운영자가 직접 한 조치는 접수한 것이 아니므로 세지 않는다.
     */
    public int receivedSince(Instant since) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.report WHERE created_at >= :since AND origin <> 'OPERATOR'")
                .param("since", Timestamp.from(since))
                .query(Integer.class)
                .single();
    }

    /**
     * 처리를 기다리는 신고의 수.
     */
    public int openCount() {
        return count("status = 'OPEN'");
    }

    /**
     * 막은 뒤 관리자의 판단을 기다리는 신고의 수: 바로 차단한 신고(불법촬영물 등, 기관 요청), 관리자가 판단할 때까지 막아 둔 신고와 심의에서 "비해당"이나 "심의하지 않음" 통보를 받은 신고. 심의
     * 중인 신고는 위원회의 회신을 기다리므로 넣지 않는다. 불법촬영물등에는 임시조치가 없어, 심의를 요청하지 않고 막아 둔 것은 모두 판단을 기다린다.
     */
    public int urgentCount() {
        return count("""
                status = 'BLOCKED' AND ((auto_blocked AND handled_at IS NULL)
                OR (illegal AND review_requested_on IS NULL AND legal_request_id IS NULL)
                OR review_result IN ('NOT_APPLICABLE', 'NOT_REVIEWED'))
                """);
    }

    /**
     * 임시조치 기간이 끝났는데 삭제하거나 풀지 않은 신고의 수와 가장 먼저 끝난 날.
     */
    public DueCount expiredMeasures() {
        return jdbcClient
                .sql("""
                        SELECT count(*), min(measure_until) FROM kasl.report
                         WHERE status = 'BLOCKED' AND measure_until <= :now
                        """)
                .param("now", Timestamp.from(clock.instant()))
                .query(DueCount::ofInstant)
                .single();
    }

    /**
     * 임시조치 기간이 {@link #ALERT_DAYS_BEFORE}일 안에 끝나는 신고의 수와 가장 먼저 끝나는 날. 끝나도 저절로 풀리지 않으므로 미리 판단하게 한다.
     */
    public DueCount expiringMeasures() {
        Instant now = clock.instant();
        return jdbcClient.sql("""
                SELECT count(*), min(measure_until) FROM kasl.report
                 WHERE status = 'BLOCKED' AND measure_until > :now AND measure_until <= :soon
                """)
                .param("now", Timestamp.from(now))
                .param("soon", Timestamp.from(now.plus(ALERT_DAYS_BEFORE, ChronoUnit.DAYS)))
                .query(DueCount::ofInstant)
                .single();
    }

    /**
     * 정식 신고 가운데 처리 결과를 아직 알리지 않았고 기한이 {@link #ALERT_DAYS_BEFORE}일 안이거나 지난 것의 수와 가장 이른 기한.
     */
    public DueCount noticesDue() {
        return contacts.noticesDue(KstTime.today(clock)
                .plusDays(ALERT_DAYS_BEFORE));
    }

    private int count(@CompileTimeConstant String condition) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.report WHERE " + condition)
                .query(Integer.class)
                .single();
    }

    private Optional<ReportView> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + FROM + " WHERE r.id = :id")
                .param("id", id)
                .query(this::map)
                .optional();
    }

    /**
     * 여러 신고를 한 번의 조회로 읽는다(신고 기록 내려받기의 묶음). 없는 번호는 빠진다.
     *
     * @return 번호 순
     */
    List<ReportView> findAll(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("SELECT " + COLUMNS + FROM + " WHERE r.id IN (:ids) ORDER BY r.id")
                .param("ids", ids)
                .query(this::map)
                .list();
    }

    private ReportView map(ResultSet result, int rowNumber) throws SQLException {
        Timestamp until = result.getTimestamp("measure_until");
        Timestamp started = result.getTimestamp("measure_started_at");
        Timestamp handledAt = result.getTimestamp("handled_at");
        result.getLong("reporter_member_id");
        boolean memberReporter = !result.wasNull();
        String agencyName = result.getString("agency_name");
        String personalChannel = result.getString("personal_channel");
        String agencyChannel = personalChannel != null ? personalChannel : result.getString("agency_channel");
        ReporterKind reporter = switch (ReportOrigin.valueOf(String.valueOf(result.getString("origin")))) {
            case OPERATOR -> ReporterKind.OPERATOR;
            case PERSONAL -> ReporterKind.PERSONAL;
            case AGENCY -> ReporterKind.AGENCY;
            case REPORT -> memberReporter ? ReporterKind.MEMBER : ReporterKind.GUEST;
        };
        ReportReason reason = ReportReason.valueOf(String.valueOf(result.getString("reason")));
        Date applicantOn = result.getDate("applicant_notified_on");
        String applicantChannel = result.getString("applicant_notice_channel");
        String applicantSkipped = result.getString("applicant_notice_skip_reason");
        ApplicantNotice applicant = applicantOn == null && applicantSkipped == null
                ? null
                : new ApplicantNotice(applicantOn == null ? null : applicantOn.toLocalDate(), applicantChannel == null
                        ? null
                        : AgencyChannel.valueOf(applicantChannel), applicantSkipped);
        Instant measureStart = started != null ? started.toInstant() : handledAt == null ? null : handledAt.toInstant();
        Instant limit = until == null || measureStart == null
                ? null
                : measureStart.plus(MAX_MEASURE_DAYS, ChronoUnit.DAYS);
        Date requestedOn = result.getDate("review_requested_on");
        Date repliedOn = result.getDate("review_replied_on");
        String reviewResult = result.getString("review_result");
        ReportReview review = requestedOn == null
                ? null
                : new ReportReview(requestedOn.toLocalDate(), repliedOn == null ? null : repliedOn.toLocalDate(),
                        reviewResult == null ? null : ReviewResult.valueOf(reviewResult),
                        result.getString("review_reason"));
        result.getLong("contact_id");
        boolean contact = !result.wasNull();
        Date dueOn = result.getDate("notice_due_on");
        Date extended = result.getDate("notice_extended_until");
        Timestamp notified = result.getTimestamp("result_notified_at");
        ReportNotice notice = null;
        if (dueOn != null) {
            LocalDate effectiveDue = extended == null ? dueOn.toLocalDate() : extended.toLocalDate();
            long overdueDays = notified == null
                    ? Math.max(0, ChronoUnit.DAYS.between(effectiveDue, KstTime.today(clock)))
                    : 0;
            notice = new ReportNotice(dueOn.toLocalDate(), extended == null ? null : extended.toLocalDate(), result
                    .getString("notice_extension_reason"), notified == null ? null : notified.toInstant(),
                    preventiveMeasureDuty.getAsBoolean(), overdueDays > 0, (int) overdueDays);
        }
        Date investigatorOn = result.getDate("investigator_reported_on");
        String investigatorAgency = result.getString("investigator_agency");
        InvestigatorReport investigator = investigatorOn == null || investigatorAgency == null
                ? null
                : new InvestigatorReport(investigatorOn.toLocalDate(), investigatorAgency, result.getString(
                        "investigator_receipt"));
        Timestamp deleteRequested = result.getTimestamp("delete_requested_at");
        String deleteCause = result.getString("delete_request_cause");
        ReportDeletion deletion = deleteRequested == null
                ? null
                : new ReportDeletion(deleteRequested.toInstant(), deleteCause == null
                        ? DeletionCause.AUTHOR
                        : DeletionCause.valueOf(deleteCause));
        String targetType = String.valueOf(result.getString("target_type"));
        Timestamp markedAt = result.getTimestamp("illegal_marked_at");
        String objectionStatus = result.getString("objection_status");
        return new ReportView(result.getLong("id"), targetType, result
                .getLong("target_id"), reason,
                kinds(result.getArray(
                        "illegal_kinds")),
                result.getBoolean("illegal"), markedAt == null ? null : markedAt.toInstant(),
                result.getString("detail"), reporter, agencyName, agencyChannel == null
                        ? null
                        : AgencyChannel.valueOf(agencyChannel),
                result.getString("location"), ReportStatus.valueOf(result.getString("status")), result.getBoolean(
                        "auto_blocked"),
                AutoBlockSkip.of(result.getString("auto_block_skipped")),
                until == null ? null : until.toInstant(), until == null ? null : measureStart, limit, result.getString(
                        "handled_by_name"),
                handledAt == null ? null : handledAt.toInstant(), result.getString("handle_note"), result.getTimestamp(
                        "created_at")
                        .toInstant(),
                MAX_MEASURE_DAYS, result.getTimestamp("formal_at") != null,
                ReportContacts.FORMAL_CONSENT_VERSION_NO_REVIEW
                        .equals(result.getString("consent_version")),
                contact, review, notice, deletion,
                investigator, typeNames.name(targetType), null, result.getBoolean("target_illegal")
                        ? TitleHidden.ILLEGAL_FILMING
                        : result.getBoolean("target_blocked") ? TitleHidden.BLOCKED : null,
                legalRequestId(result), result.getBoolean("other_blocked"), null, null, List.of(), AuthorMail.of(
                        result.getString("author_hide_notice")),
                AuthorMail.of(result.getString(
                        "author_release_notice")),
                reporter == ReporterKind.PERSONAL && reason == ReportReason.RIGHTS_INFRINGEMENT, applicant, null, null,
                objectionStatus == null ? null : ObjectionStatus.valueOf(objectionStatus), null,
                result.getLong("version"));
    }

    private static @Nullable Long legalRequestId(ResultSet result) throws SQLException {
        long value = result.getLong("legal_request_id");
        return result.wasNull() ? null : value;
    }

    private static List<IllegalFilmingKind> kinds(@Nullable Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        List<IllegalFilmingKind> kinds = new ArrayList<>();
        for (Object value : (Object[]) array.getArray()) {
            kinds.add(IllegalFilmingKind.valueOf(String.valueOf(value)));
        }
        return List.copyOf(kinds);
    }

    private static Set<IllegalFilmingKind> kinds(@Nullable List<IllegalFilmingKind> requested) {
        Set<IllegalFilmingKind> kinds = EnumSet.noneOf(IllegalFilmingKind.class);
        if (requested != null) {
            for (IllegalFilmingKind kind : requested) {
                if (kind != null) {
                    kinds.add(kind);
                }
            }
        }
        return kinds;
    }

    private static List<String> names(Set<IllegalFilmingKind> kinds) {
        return kinds.stream()
                .map(IllegalFilmingKind::name)
                .toList();
    }

    /** 연락받을 이메일은 코어의 주소 검사를 거친 주소 하나다. */
    private static String requireEmail(String raw) {
        return EmailAddresses.normalize(raw)
                .orElseThrow(() -> InvalidInputException.of("email", "kasl.report.error.email-invalid"));
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static @Nullable String name(@Nullable Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static @Nullable Timestamp timestamp(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static @Nullable Date date(@Nullable LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }

    // ---- 신고 처리 중의 삭제 요청 ----

    /**
     * 그 신고가 가리키는 글과 그 글의 신고를 모두 잠근다({@link #lockTargets}). 같은 글의 신고 접수·처리와 삭제 요청이 줄을 서서, 새 신고가 막은 글을 풀거나 마지막 신고가 끝나는 때를
     * 놓치지 않는다.
     */
    private void lockReportsOfTarget(long reportId) {
        jdbcClient.sql("SELECT target_type, target_id FROM kasl.report WHERE id = :id")
                .param("id", reportId)
                .query((result, rowNumber) -> new TargetKey(String.valueOf(result.getString(1)), result.getLong(2)))
                .optional()
                .ifPresent(target -> lockTargets(List.of(target)));
    }

    /**
     * 그 글의 신고가 모두 끝났으면 기능이 잠가 둔 삭제를 마무리하게 한다. 신고 처리의 트랜잭션 안에서 부른다.
     */
    private void finishDeletionIfSettled(ReportTarget target, String targetType, long targetId) {
        if (!hasPendingReport(targetType, targetId)) {
            target.finishDeletion(targetId);
            releasePurge(targetType, targetId);
        }
    }

    /**
     * 그 글의 신고가 모두 끝났다고 코어에 알린다. 코어가 영구 삭제를 미루고 남겨 둔 글이면(휴지통의 글 등) 다른 장치도 막지 않을 때 영구 삭제를 마무리한다. 남겨 둔 글이 아니면 아무 일도 없다.
     */
    private void releasePurge(String targetType, long targetId) {
        ContentPurges known = purges.get();
        if (known != null) {
            known.release(Owner.of(targetType, targetId));
        }
    }

    /**
     * 코어의 영구 삭제 전 확인 ({@link ContentPurgeGuard}): 그 글에 처리 중인 신고가 있으면 남겨 두게 한다. 신고 대상의 종류 이름이 글의 종류({@code Owner.type})와
     * 같은 것만 해당한다(휴지통을 쓰는 글을 신고 대상으로 등록할 때 같은 이름을 쓴다). 삭제 요청을 받은 사실을 신고에 적는다({@link #holdDeletion}: 이미 적혔으면 그대로). 영구 삭제의
     * 까닭은 보지 않는다: 처리 중인 신고는 본인의 삭제도 남긴다.
     */
    @Override
    public boolean holdsPurge(Owner owner, ContentPurgeCause cause) {
        return holdDeletion(owner.type(), owner.id(), DeletionCause.CONTENT_PURGE);
    }

    @Override
    public boolean wouldHoldPurge(Owner owner, ContentPurgeCause cause) {
        return hasPendingReport(owner.type(), owner.id());
    }

    /**
     * 작성자 쪽의 삭제를 받는다 ({@link ReportLookup#holdDeletion}). 처리 중인 신고를 잠그고(신고 처리와 줄을 선다) 요청 시각과 까닭을 적는다. 이미 적힌 신고는 그대로 둔다.
     */
    @Override
    public boolean holdDeletion(String targetType, long targetId, DeletionCause cause) {
        Instant now = clock.instant();
        Boolean held = transaction.execute(status -> {
            List<Long> pending = jdbcClient.sql("""
                    SELECT id FROM kasl.report
                     WHERE target_type = :type AND target_id = :targetId AND status IN ('OPEN', 'BLOCKED')
                     ORDER BY id FOR UPDATE
                    """)
                    .param("type", targetType)
                    .param("targetId", targetId)
                    .query((result, rowNumber) -> result.getLong(1))
                    .list();
            if (pending.isEmpty()) {
                return Boolean.FALSE;
            }
            List<Long> marked = jdbcClient.sql("""
                    UPDATE kasl.report
                       SET delete_requested_at = :now, delete_request_cause = :cause, version = version + 1
                     WHERE id IN (:ids) AND delete_requested_at IS NULL
                    RETURNING id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("cause", cause.name())
                    .param("ids", pending)
                    .query((result, rowNumber) -> result.getLong(1))
                    .list();
            if (!marked.isEmpty()) {
                // 누가 지웠는지와 내용은 남기지 않는다: 대상과 신고 id, 까닭뿐이다
                auditLog.record(AuditEntry.builder(ReportAuditAction.DELETE_HOLD)
                        .actor(AuditActor.system("report-hold"))
                        .detail("targetType", targetType)
                        .detail("targetId", targetId)
                        .detail("reportIds", marked.stream()
                                .sorted()
                                .toList())
                        .detail("cause", cause.name())
                        .build());
            }
            return Boolean.TRUE;
        });
        return Boolean.TRUE.equals(held);
    }

    /**
     * 잠가 둔 글의 내용(관리자 신고 상세). 신고 기능은 저장하지 않고 그때마다 기능에서 읽는다.
     *
     * @throws NotFoundException
     *             없는 신고이거나, 삭제 요청이 없거나, 처리가 끝나 이미 비운 글일 때
     */
    public ReportHeldContentView heldContent(long id) {
        ReportView report = get(id);
        ReportTarget target = targets().get(report.targetType());
        ReportDeletion deletion = report.deletion();
        if (target == null || deletion == null || report.status()
                .closed()) {
            throw new NotFoundException();
        }
        ReportTarget.HeldContent content = transaction.execute(status -> target.heldContent(report.targetId()));
        if (content == null) {
            throw new NotFoundException();
        }
        return new ReportHeldContentView(id, content.author(), content.title(), content.body(), content.files(),
                content.context());
    }

    /**
     * 신고 상세의 본문 미리보기 상태. 기능이 미리보기를 주는 살아 있는 글만이다: 지운 글·삭제 요청으로 잠가 둔 글(잠가 둔 내용은 {@link #heldContent}), 가린 글, 미리보기를 구현하지
     * 않은 종류는 {@code null}이다. 제목을 숨긴 글(불법촬영물 등 신고는 언제나, 막은 글은 사이트 설정에 따라)은 본문도 접어 둔다.
     */
    private @Nullable TargetPreview previewMode(ReportView titled) {
        if (readPreview(titled) == null) {
            return null;
        }
        return titled.targetTitleHidden() == null ? TargetPreview.SHOWN : TargetPreview.FOLDED;
    }

    private ReportTarget.@Nullable Preview readPreview(ReportView view) {
        ReportTarget target = targets().get(view.targetType());
        if (target == null || view.deletion() != null) {
            return null;
        }
        return transaction.execute(status -> target.exists(view.targetId())
                ? target.preview(view.targetId())
                : null);
    }

    /**
     * 신고 상세의 본문 미리보기. 신고 처리 메뉴의 열람 기록이 남는다. 접어 둔 미리보기를 열면 감사 로그에 따로 남긴다({@code report.preview-open}, 본문은 넣지 않는다). 링크의
     * 주소는 사이트 안 경로와 {@code http(s)} 주소만 내보내고 그 밖의 것은 이름만 남긴다.
     *
     * @throws NotFoundException
     *             없는 신고이거나 미리 볼 수 없는 글일 때
     */
    public ReportPreviewView preview(long id) {
        ReportView view = titled(get(id));
        ReportTarget.Preview preview = readPreview(view);
        if (preview == null) {
            throw new NotFoundException();
        }
        TitleHidden folded = view.targetTitleHidden();
        if (folded != null) {
            // 연 사실만 남긴다: 본문·이름은 넣지 않는다
            transaction.executeWithoutResult(status -> auditLog.record(AuditEntry.builder(
                    ReportAuditAction.PREVIEW_OPEN)
                    .target(ReportLookup.SUBJECT_TYPE, id)
                    .detail("targetType", view.targetType())
                    .detail("targetId", view.targetId())
                    .detail("folded", folded.name())
                    .build()));
        }
        return new ReportPreviewView(id, preview.body(), preview.links()
                .stream()
                .map(link -> new ReportTarget.PreviewLink(link.name(), link.kind(), safeLink(link.url())))
                .toList());
    }

    /** 미리보기 링크로 내보낼 수 있는 주소: 사이트 안 경로({@code /}로 시작하고 {@code //}가 아닌 것)와 {@code http(s)} 주소. */
    static @Nullable String safeLink(@Nullable String url) {
        if (url == null) {
            return null;
        }
        String value = url.strip();
        boolean local = value.startsWith("/") && !value.startsWith("//") && !value.startsWith("/\\");
        String lower = value.toLowerCase(Locale.ROOT);
        boolean web = lower.startsWith("https://") || lower.startsWith("http://");
        return (local || web) && value.chars()
                .noneMatch(Character::isWhitespace) ? value : null;
    }

    /**
     * 삭제 요청을 받고 {@link #DELETE_HOLD_ALERT_AFTER}가 지나도록 처리하지 않아 내용을 보존 중인 신고. 점검 알림과 운영 알림 메일이 쓴다.
     */
    public StaleHolds staleHolds() {
        Instant now = clock.instant();
        return jdbcClient.sql("""
                SELECT count(*), min(delete_requested_at),
                       count(*) FILTER (WHERE review_requested_on IS NOT NULL AND review_result IS NULL)
                  FROM kasl.report
                 WHERE status IN ('OPEN', 'BLOCKED') AND delete_requested_at <= :before
                """)
                .param("before", Timestamp.from(now.minus(DELETE_HOLD_ALERT_AFTER)))
                .query((result, rowNumber) -> {
                    Timestamp oldest = result.getTimestamp(2);
                    return new StaleHolds(result.getInt(1), oldest == null
                            ? 0
                            : (int) Duration.between(oldest.toInstant(), now)
                                    .toDays(),
                            result.getInt(3));
                })
                .single();
    }

    /**
     * 오래 보존 중인 신고가 있으면 운영 알림 메일로 알린다. 처음 생겼을 때 한 번, 그 뒤로는 남아 있는 동안 {@link #DELETE_HOLD_MAIL_INTERVAL}마다 한 번이다. "이미
     * 알렸는가"는 감사 로그의 발송 기록({@code report.delete-hold-alert})으로 판단한다: 앱이 다시 떠도, 앱이 여러 개여도 같은 주에 두 번 나가지 않는다. 받는 사람을 설정하지
     * 않은 사이트에는 보내지 않고 기록도 남기지 않는다(점검 알림은 뜬다). 본문에는 건수와 날수만 넣는다(대상, 신고 내용, 사람의 정보는 넣지 않는다).
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alertStaleHolds() {
        OpsAlerts alerts = opsAlerts;
        if (alerts == null || alerts.recipientCount() == 0) {
            return false;
        }
        StaleHolds stale = staleHolds();
        if (stale.count() == 0) {
            return false;
        }
        Instant now = clock.instant();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Optional<AuditRecord> last = auditLog.find(AuditLogQuery.builder()
                    .action(ReportAuditAction.DELETE_HOLD_ALERT)
                    .build(), PageRequest.of(0, 1))
                    .stream()
                    .findFirst();
            if (last.isPresent() && !holdAlertDue(last.get(), now)) {
                return Boolean.FALSE;
            }
            MailTemplate.Builder mail = MailTemplate.builder(DELETE_HOLD_MAIL + "subject")
                    .paragraph(DELETE_HOLD_MAIL + "body")
                    .fact("kasl.mail.ops.common.at", KstTime.format(now, Locale.KOREAN))
                    .fact(DELETE_HOLD_MAIL + "count", String.valueOf(stale.count()))
                    .fact(DELETE_HOLD_MAIL + "oldest-days", String.valueOf(stale.oldestDays()));
            if (reviewProvision() || stale.underReview() > 0) {
                // 심의를 요청하지 않는 사이트에 남은 심의가 없으면 심의 줄을 적지 않는다
                mail.fact(DELETE_HOLD_MAIL + "under-review", String.valueOf(stale.underReview()));
            }
            int recipients = alerts.send(DELETE_HOLD_ALERT_KIND, mail.paragraph(DELETE_HOLD_MAIL + "action")
                    .build());
            auditLog.record(AuditEntry.builder(ReportAuditAction.DELETE_HOLD_ALERT)
                    .actor(AuditActor.system("report-hold-alert"))
                    .detail("count", stale.count())
                    .detail("oldestDays", stale.oldestDays())
                    .detail("underReview", stale.underReview())
                    .detail("sent_at", now.toString())
                    .detail("recipients", recipients)
                    .build());
            return Boolean.TRUE;
        }));
    }

    /**
     * 신고 처리가 끝났는데 마무리되지 않은 잠가 둔 삭제를 찾아 마무리한다. 잠가 둔 삭제는 그 글의 신고가 모두 끝나는 트랜잭션에서 마무리된다({@link #finishDeletionIfSettled}).
     * 그 마무리를 놓친 글(버그, 손으로 고친 신고 행, 기능이 잠그기만 하고 신고가 먼저 끝난 경합)은 다시 볼 계기가 없어 내용이 끝없이 남는다. 매일 작업이 기능마다
     * {@link ReportTarget#heldDeletionIds}를 받아 처리 중인 신고가 없는 글에 {@link ReportTarget#finishDeletion}을 다시 부른다.
     *
     * <p>
     * 마무리한 글이 있으면 감사 기록({@code report.delete-hold-sweep}, 종류별 건수)을 남기고 운영 알림 메일로 알린다: 나오지 않아야 정상이므로 나왔다는 것 자체가 살펴볼 신호다.
     * 처리 중인 신고가 있는 글, 기능이 다른 까닭으로 계속 잠가 두는 글(마무리를 불러도 남는 글)은 세지 않는다.
     *
     * @return 마무리한 글의 수
     */
    public int finishMissedDeletions() {
        Map<String, Integer> finished = new TreeMap<>();
        for (ReportTarget target : targets().values()) {
            int count = finishMissedDeletions(target);
            if (count > 0) {
                finished.put(target.type(), count);
            }
        }
        int total = finished.values()
                .stream()
                .mapToInt(Integer::intValue)
                .sum();
        if (total == 0) {
            return 0;
        }
        Instant now = clock.instant();
        log.warn("신고 처리가 끝났는데 남아 있던 잠가 둔 삭제 {}건을 마무리했습니다: {}", total, finished);
        OpsAlerts alerts = opsAlerts;
        int recipients = alerts == null || alerts.recipientCount() == 0
                ? 0
                : alerts.send(MISSED_FINISH_ALERT_KIND, MailTemplate.builder(MISSED_FINISH_MAIL + "subject")
                        .paragraph(MISSED_FINISH_MAIL + "body")
                        .fact("kasl.mail.ops.common.at", KstTime.format(now, Locale.KOREAN))
                        .fact(MISSED_FINISH_MAIL + "count", String.valueOf(total))
                        .fact(MISSED_FINISH_MAIL + "types", String.join(", ", finished.keySet()))
                        .paragraph(MISSED_FINISH_MAIL + "action")
                        .build());
        transaction.executeWithoutResult(status -> auditLog.record(AuditEntry.builder(
                ReportAuditAction.DELETE_HOLD_SWEEP)
                .actor(AuditActor.system("report-hold-sweep"))
                .detail("count", total)
                .detail("types", Map.copyOf(finished))
                .detail("recipients", recipients)
                .build()));
        return total;
    }

    /**
     * 그 글의 파일이 연결된 소유자 ({@link ReportTarget#fileOwner}). 등록되지 않은 종류면 종류 이름과 글의 id다.
     */
    public Owner fileOwner(String targetType, long targetId) {
        ReportTarget target = targets().get(targetType);
        return target == null ? Owner.of(targetType, targetId) : target.fileOwner(targetId);
    }

    /**
     * 신고된 글의 이미지와 내용(SHA-256)이 같은 이미지를 쓰는 다른 글. 다른 글에서 복사해 만든 사본은 원본과 같은 SHA-256이다. 글의 파일이 이미 지워졌으면 빈 목록이다.
     *
     * @throws NotFoundException
     *             없는 신고
     */
    public ReportSameImagesView sameImages(long id) {
        ReportView report = get(id);
        List<SameImagePlace> places = removals.sameImageOwners(fileOwner(report.targetType(), report.targetId()))
                .stream()
                .map(owner -> new SameImagePlace(owner.type(), typeNames.name(owner.type()), owner.id()))
                .toList();
        return new ReportSameImagesView(report.illegalFilming(), places);
    }

    /**
     * 신고된 글과 같은 이미지를 쓰는 다른 글들.
     *
     * @param illegalFilming
     *            불법촬영물등 신고(표시 포함)인지. 참이면 삭제할 때 이 글들의 같은 이미지도 함께 격리된다
     * @param places
     *            같은 이미지를 쓰는 다른 글(종류, 번호 순서)
     */
    public record ReportSameImagesView(boolean illegalFilming, List<SameImagePlace> places) {

        /** 목록을 고정한다. */
        public ReportSameImagesView {
            places = List.copyOf(places);
        }
    }

    /**
     * 같은 이미지를 쓰는 글 하나.
     *
     * @param ownerType
     *            글 종류(파일 소유자 종류)
     * @param typeName
     *            종류의 표시 이름
     * @param ownerId
     *            글 번호
     */
    public record SameImagePlace(String ownerType, String typeName, long ownerId) {
    }

    /** 한 기능의 잠가 둔 글 가운데 처리 중인 신고가 없는 것을 마무리한다. 글 하나마다 트랜잭션을 따로 열고, 하나가 실패해도 나머지를 본다. */
    private int finishMissedDeletions(ReportTarget target) {
        String type = target.type();
        Set<Long> pending = pendingTargetIds(type);
        List<Long> candidates = target.heldDeletionIds()
                .stream()
                .filter(id -> !pending.contains(id))
                .toList();
        if (candidates.isEmpty()) {
            return 0;
        }
        // 목록을 읽은 뒤에 신고 처리가 마무리한 글을 버그로 세지 않게, 신고를 본 뒤의 목록으로 한 번 더 거른다
        Set<Long> stillHeld = Set.copyOf(target.heldDeletionIds());
        int finished = 0;
        for (long id : candidates) {
            if (!stillHeld.contains(id)) {
                continue;
            }
            try {
                transaction.executeWithoutResult(status -> {
                    if (!hasPendingReport(type, id)) {
                        target.finishDeletion(id);
                        releasePurge(type, id);
                    }
                });
            } catch (RuntimeException e) {
                log.warn("잠가 둔 삭제를 마무리하지 못했습니다: {} {}", type, id, e);
            }
        }
        Set<Long> left = Set.copyOf(target.heldDeletionIds());
        for (long id : candidates) {
            if (stillHeld.contains(id) && !left.contains(id)) {
                finished++;
            }
        }
        return finished;
    }

    /**
     * 마지막으로 알린 뒤 일주일이 지났는지(매시간 도는 작업의 흔들림만큼 한 시간을 덜 본다). 기준은 감사 로그의 기록 시각이 아니라 이 앱의 시계로 적은 발송
     * 시각이다({@code HostJobAlerts}와 같다).
     */
    private static boolean holdAlertDue(AuditRecord last, Instant now) {
        if (!(last.detail()
                .get("sent_at") instanceof String sentAt)) {
            return true;
        }
        try {
            return !now.isBefore(Instant.parse(sentAt)
                    .plus(DELETE_HOLD_MAIL_INTERVAL)
                    .minus(ReportContacts.PURGE_INTERVAL));
        } catch (DateTimeParseException e) {
            return true;
        }
    }

    @Override
    public Set<Long> pendingTargetIds(String targetType) {
        return Set.copyOf(jdbcClient.sql("""
                SELECT DISTINCT target_id FROM kasl.report
                 WHERE target_type = :type AND status IN ('OPEN', 'BLOCKED')
                """)
                .param("type", targetType)
                .query((result, rowNumber) -> result.getLong(1))
                .list());
    }

    @Override
    public Set<Long> pendingPartyMemberIds() {
        Map<String, ReportTarget> known = targets();
        Set<Long> members = new HashSet<>();
        // 행을 모두 읽은 뒤에 기능에 작성자를 묻는다(기능이 같은 연결로 조회한다)
        List<PendingParty> pending = jdbcClient.sql("""
                SELECT target_type, target_id, reporter_member_id FROM kasl.report
                 WHERE status IN ('OPEN', 'BLOCKED')
                """)
                .query((result, rowNumber) -> {
                    long reporter = result.getLong(3);
                    return new PendingParty(String.valueOf(result.getString(1)), result.getLong(2), result.wasNull()
                            ? null
                            : reporter);
                })
                .list();
        for (PendingParty party : pending) {
            if (party.reporterMemberId() != null) {
                members.add(party.reporterMemberId());
            }
            ReportTarget target = known.get(party.targetType());
            Long author = target == null ? null : target.authorMemberId(party.targetId());
            if (author != null) {
                members.add(author);
            }
        }
        return Set.copyOf(members);
    }

    /**
     * 처리가 끝나지 않은 신고(접수, 차단)가 있는지.
     */
    @Override
    public boolean hasPendingReport(String targetType, long targetId) {
        Integer pending = jdbcClient.sql("""
                SELECT count(*) FROM kasl.report
                 WHERE target_type = :type AND target_id = :targetId AND status IN ('OPEN', 'BLOCKED')
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query(Integer.class)
                .single();
        return pending > 0;
    }

    @Override
    public Optional<Long> pendingReportId(String targetType, long targetId) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.report
                 WHERE target_type = :type AND target_id = :targetId AND status IN ('OPEN', 'BLOCKED')
                 ORDER BY id DESC LIMIT 1
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query(Long.class)
                .optional();
    }

    @Override
    public boolean hasPendingIllegalFilmingReport(String targetType, long targetId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.report
                                WHERE target_type = :type AND target_id = :targetId
                                  AND status IN ('OPEN', 'BLOCKED') AND illegal)
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query(Boolean.class)
                .single();
    }

    @Override
    public Optional<String> legalBlockBasis(String targetType, long targetId) {
        return jdbcClient.sql("""
                SELECT l.basis FROM kasl.report r
                  JOIN kasl.legal_request l ON l.id = r.legal_request_id
                 WHERE r.target_type = :type AND r.target_id = :targetId AND r.status = 'BLOCKED'
                 ORDER BY r.id DESC
                 LIMIT 1
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query((result, rowNumber) -> result.getString(1))
                .optional();
    }

    @Override
    public List<AuthorMeasure> authorMeasures(String targetType, long targetId) {
        return targetMeasures.forAuthor(targetType, targetId);
    }

    @Override
    public List<TargetMeasure> measures(String targetType, long targetId) {
        return targetMeasures.of(targetType, targetId);
    }

    @Override
    public void authorKnowsHidden(String targetType, long targetId) {
        transaction.executeWithoutResult(status -> {
            // 새 신고가 막는 중이면 끝나기를 기다린다: 커밋되지 않은 신고의 행은 보이지 않는다
            lockTarget(targetType, targetId);
            jdbcClient.sql("""
                    UPDATE kasl.report SET author_hide_notice = :notice
                     WHERE target_type = :type AND target_id = :targetId AND status = 'BLOCKED'
                    """)
                    .param("notice", AuthorMail.SENT.name())
                    .param("type", targetType)
                    .param("targetId", targetId)
                    .update();
        });
    }

    /** 일회용 값의 SHA-256(16진수). DB에는 이것만 둔다. */
    static String sha256(String token) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private String newToken() {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw);
    }

    private record FormalTarget(long id, Instant createdAt, String targetType, long targetId, ReportStatus status,
            @Nullable String autoBlockSkipped, @Nullable String reporterIpHash, @Nullable Long reporterMemberId) {
    }

    /** 처리 중인 신고 하나의 대상과 신고한 회원. */
    private record PendingParty(String targetType, long targetId, @Nullable Long reporterMemberId) {
    }

    /**
     * 오래 보존 중인 신고의 요약.
     *
     * @param count
     *            삭제 요청 뒤 {@link #DELETE_HOLD_ALERT_AFTER}가 지나도록 처리하지 않은 신고의 수
     * @param oldestDays
     *            그 가운데 가장 오래된 삭제 요청이 지난 날수
     * @param underReview
     *            그 가운데 심의를 요청하고 회신을 기다리는 신고의 수
     */
    public record StaleHolds(int count, int oldestDays, int underReview) {
    }

    /**
     * 조치의 결과.
     *
     * @param hide
     *            막는 조치면 막기 전의 글. 다시 적용 기록도 이때만 남긴다. 막지 않는 조치면 {@code null}
     * @param authorMail
     *            게시자에게 보낼 문구의 이름. 가린 사실만 알리거나({@link #tellHidden}) 보내지 않으면 {@code null}
     * @param reporterMail
     *            신고인에게 보낼 문구의 이름. 보내지 않으면 {@code null}
     * @param confirmed
     *            "불법촬영물이 아님"을 확인했는지
     */
    private record Outcome(ReportStatus status, @Nullable Instant until, @Nullable Instant measureStartedAt,
            @Nullable LocalDate reviewRequestedOn, @Nullable LocalDate reviewRepliedOn,
            @Nullable ReviewResult reviewResult, @Nullable BeforeHide hide, @Nullable String authorMail,
            @Nullable String reporterMail, boolean confirmed) {
    }

    // ---- 요청과 응답 ----

    /** 신고의 상태. */
    public enum ReportStatus {
        /** 접수됨. */
        OPEN,
        /** 접근을 막음(임시조치, 즉시 차단, 심의 중). */
        BLOCKED,
        /** 삭제함. */
        REMOVED,
        /** 조치하지 않음. */
        DISMISSED,
        /** 막았던 것을 풂. */
        RESTORED;

        /** 처리가 끝난 상태인지(다시 조치할 수 없다). */
        boolean closed() {
            return this == REMOVED || this == DISMISSED || this == RESTORED;
        }
    }

    /** 관리자의 조치. */
    public enum ReportAction {
        /** 임시조치: 정한 날수 동안 접근을 막는다. 처음 건 때부터 30일을 넘길 수 없다. 불법촬영물 사유에는 쓰지 않는다. */
        TEMPORARY_BLOCK,
        /** 판단할 때까지 막는다. 접수하면서 막지 않은 불법촬영물 사유의 신고에만 쓴다. 기간이 없고, 삭제·해제·심의 요청으로 정한다. */
        BLOCK,
        /** 삭제. */
        REMOVE,
        /** 조치하지 않음. 불법촬영물 사유면 "불법촬영물이 아님"을 확인해야 한다. */
        DISMISS,
        /** 차단 해제. 불법촬영물 사유면 "불법촬영물이 아님"을 확인해야 하고, 심의 중이거나 "해당" 통보를 받은 글은 풀 수 없다. */
        RESTORE,
        /** 방송미디어통신심의위원회에 심의를 요청했다(불법촬영물 사유, 부가통신사업자인 사이트만). 심의 중에는 차단을 유지한다. */
        REVIEW_REQUEST,
        /** 심의 결과를 받았다. "해당"이면 지운다. */
        REVIEW_RESULT
    }

    /** 심의 결과. */
    public enum ReviewResult {
        /** 불법촬영물등에 해당한다는 통보. 지체 없이 지운다. */
        APPLICABLE,
        /** 해당하지 않는다는 통보. */
        NOT_APPLICABLE,
        /** 심의하지 않는다는 통보(정보통신에 관한 심의규정 제11조 ⑤). 통보받은 사유를 함께 적는다. 그 뒤는 비해당과 같다. */
        NOT_REVIEWED
    }

    /**
     * 관리자가 대신 등록하는 요청이 온 경로. 기관·단체 요청은 {@code EMAIL}·{@code DOCUMENT}·{@code PHONE}·{@code OTHER}, 개인 요청은
     * {@code INQUIRY}·{@code EMAIL}·{@code PHONE}·{@code POST}·{@code OTHER}를 쓴다.
     */
    public enum AgencyChannel {
        /** 전자우편. */
        EMAIL,
        /** 공문(우편·팩스 포함). 기관·단체 요청만. */
        DOCUMENT,
        /** 전화. */
        PHONE,
        /** 그 밖의 경로. */
        OTHER,
        /** 1:1 문의. 개인 요청만. */
        INQUIRY,
        /** 우편. 개인 요청만. */
        POST
    }

    /** 관리자가 대신 등록하는 요청의 구분. */
    public enum RequestKind {
        /** 기관·단체의 요청(시행령 제30조의5 ①). */
        AGENCY,
        /** 개인의 요청(피해자 등). 요청한 사람의 정보는 받지 않는다. */
        PERSONAL
    }

    /**
     * 불법촬영물 등 신고로 바로 막는 글의 수의 상한. 법(전기통신사업법 제22조의5 ①)의 의무는 "인식한 경우 지체 없이 삭제·접속차단"이고 접수하는 즉시 막는 것은 그보다 엄격한 처리라, 이 값은 법에서
     * 온 값이 아니다. 넘은 신고도 접수하고 관리자에게 바로 알린다.
     *
     * @param guestPerReporterDay
     *            비회원 신고인 하나(IPv4 주소, IPv6 /64)의 신고로 하루에 막는 글의 수
     * @param guestPerSiteHour
     *            사이트 전체에서 비회원의 신고로 한 시간에 막는 글의 수
     * @param memberPerDay
     *            회원 한 명의 신고로 하루에 막는 글의 수
     * @param guestPerGroupHour
     *            신고 대상이 정한 묶음({@link ReportTarget#autoBlockGroup}) 하나에서 비회원의 신고로 한 시간에 막는 글의 수
     */
    public record AutoBlockLimits(int guestPerReporterDay, int guestPerSiteHour, int memberPerDay,
            int guestPerGroupHour) {
    }

    /**
     * 신고를 접수한 결과.
     *
     * @param issued
     *            정식 신고를 이어 낼 일회용 값을 저장했는지
     * @param alert
     *            차단하지 않고 알리기로 한 종류의 새 신고인지
     */
    private record Received(boolean issued, boolean alert) {
    }

    /**
     * 정식 신고서를 접수한 결과.
     *
     * @param dueOn
     *            결과를 알릴 기한
     * @param alert
     *            차단하지 않고 알리기로 한 종류라 다시 알려야 하는지
     */
    private record FormalReceived(LocalDate dueOn, boolean alert) {
    }

    /**
     * 신고 화면이 표시할 것.
     *
     * @param reasons
     *            이 종류가 받는 신고 사유(표시하는 순서)
     */
    public record ReportOptionsView(List<ReportReason> reasons) {
    }

    /**
     * 불법촬영물 등 신고를 접수하면서 차단하지 않고 바로 알리기로 한 종류.
     *
     * @param type
     *            신고 대상의 종류
     * @param name
     *            종류의 이름
     * @param reason
     *            차단하면 중단되는 범위와 이유(사이트를 만든 사람이 적은 글)
     */
    public record AlertOnReceiptType(String type, String name, String reason) {
    }

    /**
     * 불법촬영물 등 신고를 접수하면서 바로 차단하지 않은 까닭.
     */
    public enum AutoBlockSkip {
        /** 관리자가 전에 판단한 글이다. */
        REVIEWED_BEFORE,
        /** 비회원 신고의 상한을 넘었다. */
        GUEST_LIMIT,
        /** 회원 신고의 상한을 넘었다. */
        MEMBER_LIMIT,
        /** 접수하면서 차단하지 않고 바로 알리기로 한 종류다. */
        TARGET_POLICY;

        static @Nullable AutoBlockSkip of(@Nullable String stored) {
            return stored == null ? null : switch (stored) {
                case SKIPPED_REVIEWED -> REVIEWED_BEFORE;
                case SKIPPED_GUEST_LIMIT -> GUEST_LIMIT;
                case SKIPPED_MEMBER_LIMIT -> MEMBER_LIMIT;
                case SKIPPED_TARGET_POLICY -> TARGET_POLICY;
                default -> throw new IllegalStateException("모르는 값입니다(kasl.report.auto_block_skipped): " + stored);
            };
        }
    }

    /** 가리거나 다시 공개한 사실을 글쓴이에게 이메일로 알렸는지. */
    public enum AuthorMail {
        /** 알렸다. */
        SENT,
        /** 글쓴이의 이메일 주소가 없어 알리지 못했다. */
        NO_ADDRESS,
        /** 알릴 일이 아니라 알리지 않았다: 이미 가려져 있던 글, 알리지 않기로 한 기관 요청, 가린 사실을 알린 적이 없는 글, 글쓴이가 지운 글. */
        NOT_SENT;

        static @Nullable AuthorMail of(@Nullable String stored) {
            return stored == null ? null : valueOf(stored);
        }
    }

    /** 신고한 사람의 구분. 누구인지는 화면에 내지 않는다. */
    public enum ReporterKind {
        /** 회원. */
        MEMBER,
        /** 비회원. */
        GUEST,
        /** 관리자가 등록한 기관·단체의 요청. */
        AGENCY,
        /** 관리자가 등록한 개인의 요청(피해자 등). */
        PERSONAL,
        /** 신고나 요청 없이 운영자가 직접 한 조치. */
        OPERATOR
    }

    /** 신고 행이 어디에서 시작되었는지({@code kasl.report.origin}). */
    enum ReportOrigin {
        /** 방문자나 회원의 신고. */
        REPORT,
        /** 관리자가 등록한 기관·단체의 요청. 기관 등의 법적 요청이 만든 행도 여기에 든다. */
        AGENCY,
        /** 관리자가 등록한 개인의 요청. */
        PERSONAL,
        /** 운영자의 직접 조치. */
        OPERATOR
    }

    /**
     * 신고 요청.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param reason
     *            사유
     * @param detail
     *            자세한 내용(선택)
     * @param illegalKinds
     *            불법촬영물 등 신고의 세부 사유(그 사유일 때 하나 이상)
     * @param email
     *            권리침해 신고에서 처리 결과를 받을 비회원의 이메일(선택). 회원이면 무시한다
     * @param emailConsent
     *            이메일 수집·이용 동의. 이메일을 줄 때 참이어야 한다
     * @param locale
     *            알림 메일의 언어(선택)
     */
    public record ReportRequest(@NotBlank @Size(max = 50) String targetType, @NotNull Long targetId,
            @NotNull ReportReason reason, @Nullable @Size(max = 1000) String detail,
            @Nullable @Size(max = 5) List<IllegalFilmingKind> illegalKinds,
            @Nullable @Email @Size(max = 254) String email, @Nullable Boolean emailConsent,
            @Nullable @Size(max = 35) String locale) {
    }

    /**
     * 신고를 받았다는 응답.
     *
     * @param receivedAt
     *            받은 시각
     * @param formalToken
     *            불법촬영물 신고에 정식 신고를 이어 낼 일회용 값. 그 사유가 아니면 {@code null}
     * @param formalExpiresAt
     *            일회용 값의 기한(30분)
     * @param reviewProvision
     *            심의를 요청할 때 정식 신고서의 정보를 방송미디어통신심의위원회에 보낼 수 있는 사이트인지. 신고서의 안내 문구를 정한다
     */
    public record ReportReceipt(Instant receivedAt, @Nullable String formalToken,
            @Nullable Instant formalExpiresAt, boolean reviewProvision) {
    }

    /**
     * 불법촬영물 정식 신고·삭제요청서. 서식의 필수 칸(성명, 휴대폰 번호, 이메일)과 동의는 꼭 있어야 하고 생년월일은 선택이다. 유통 위치는 신고한 글의 주소가 들어간다.
     *
     * @param token
     *            신고 접수 응답의 일회용 값
     * @param name
     *            성명(기관·단체명)
     * @param phone
     *            휴대폰 번호. 붙임표와 공백은 지운다
     * @param email
     *            처리 결과를 받을 이메일
     * @param birthDate
     *            생년월일(선택)
     * @param consent
     *            개인정보 수집·이용 동의
     * @param locale
     *            알림 메일의 언어(선택)
     */
    public record ReportFormalRequest(@NotBlank @Size(max = 200) String token,
            @NotBlank @Size(max = 100) @Pattern(regexp = "[^\\p{Cntrl}]*") String name,
            @NotBlank @Pattern(regexp = "01[016789][- ]?[0-9]{3,4}[- ]?[0-9]{4}") String phone,
            @NotBlank @Email @Size(max = 254) @Pattern(regexp = "[^\\p{Cntrl}]*") String email,
            @Nullable @Past LocalDate birthDate, @AssertTrue Boolean consent,
            @Nullable @Size(max = 35) String locale) {
    }

    /**
     * 정식 신고를 받았다는 응답.
     *
     * @param receivedAt
     *            받은 시각
     * @param noticeDueOn
     *            처리 결과를 알릴 기한(신고일부터 14일)
     */
    public record ReportFormalReceipt(Instant receivedAt, LocalDate noticeDueOn) {
    }

    /**
     * 신고 처리 요청.
     *
     * @param action
     *            조치
     * @param days
     *            임시조치의 날수(1~30). 임시조치일 때만 쓴다
     * @param note
     *            처리 내용(판단의 근거)
     * @param confirmedNotIllegal
     *            불법촬영물 사유의 글을 풀거나 조치하지 않을 때: 글을 직접 확인했고 불법촬영물이 아니라고 판단했는지
     * @param reviewResult
     *            심의 결과(심의 결과를 적을 때)
     * @param reviewDate
     *            심의 요청일 또는 회신일. 없으면 오늘
     * @param version
     *            읽었던 신고의 버전
     * @param investigatorReportedOn
     *            수사기관에 신고한 날(아청법 제34조 ②). 신고의무 기관이 아동·청소년성착취물 신고를 삭제로 처리하면 꼭 있다
     * @param investigatorAgency
     *            신고한 수사기관. 날과 함께 꼭 있다
     * @param investigatorReceipt
     *            접수번호(선택)
     * @param illegalKinds
     *            다른 사유로 접수된 신고를 처리하면서 불법촬영물등으로 확인해 표시할 때의 세부 사유. 불법촬영물등 신고가 아닌 신고의 삭제에서는 선택(주면 표시한다), 심의 요청에서는 꼭 있다. 그
     *            밖의 조치에서는 주지 않는다. 표시는 되돌리지 않는다
     * @param reviewReason
     *            위원회가 심의하지 않기로 하고 통보한 사유. 심의 결과가 "심의하지 않음"이면 꼭 있다
     * @param applicantNotifiedOn
     *            요청한 사람에게 결과를 알린 날. 신고의 {@code applicantNoticeRequired}가 참이면 임시조치를 적용할 때와 처리를 마칠 때 이 값과 경로, 또는 알리지 못한
     *            이유 가운데 하나가 꼭 있다
     * @param applicantNoticeChannel
     *            요청한 사람에게 결과를 알린 경로. 알린 날과 함께 있다
     * @param applicantNoticeSkipReason
     *            요청한 사람에게 결과를 알리지 못한 이유
     * @param objectionAnswer
     *            게시자의 의견에 대한 회신. 게시자에게 그대로 보낸다. 회신을 기다리는 의견이 있는 신고를 해제·삭제하거나 임시조치하면 꼭 있고, 그 밖에는 주지 않는다
     */
    public record ReportHandleRequest(@NotNull ReportAction action, @Nullable @Min(1) @Max(30) Integer days,
            @NotBlank @Size(max = 1000) String note, @Nullable Boolean confirmedNotIllegal,
            @Nullable ReviewResult reviewResult, @Nullable LocalDate reviewDate, @NotNull Long version,
            @Nullable LocalDate investigatorReportedOn, @Nullable @Size(max = 200) String investigatorAgency,
            @Nullable @Size(max = 100) String investigatorReceipt,
            @Nullable @Size(max = 5) List<IllegalFilmingKind> illegalKinds,
            @Nullable @Size(max = 500) String reviewReason, @Nullable LocalDate applicantNotifiedOn,
            @Nullable AgencyChannel applicantNoticeChannel,
            @Nullable @Size(max = 500) String applicantNoticeSkipReason,
            @Nullable @Size(max = ReportObjections.MAX_LENGTH) String objectionAnswer) {
    }

    /**
     * 조치를 유지하면서 게시자의 의견에 보내는 회신.
     *
     * @param answer
     *            회신. 게시자에게 그대로 보낸다
     * @param version
     *            읽었던 신고의 버전
     */
    public record ReportObjectionAnswerRequest(@NotBlank @Size(max = ReportObjections.MAX_LENGTH) String answer,
            @NotNull Long version) {
    }

    /**
     * 메일의 링크로 제출하는 의견.
     *
     * @param token
     *            링크의 일회용 값
     * @param body
     *            의견
     */
    public record ReportObjectionRequest(@NotBlank @Size(max = 100) String token,
            @NotBlank @Size(max = ReportObjections.MAX_LENGTH) String body) {
    }

    /**
     * 로그인한 회원 게시자가 사이트의 화면에서 제출하는 의견.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param body
     *            의견
     */
    public record ReportMemberObjectionRequest(@NotBlank @Size(max = 50) String targetType, @NotNull Long targetId,
            @NotBlank @Size(max = ReportObjections.MAX_LENGTH) String body) {
    }

    /**
     * 신고 상세에 표시하는 게시자의 의견.
     *
     * @param reportId
     *            의견이 연결된 신고. 같은 글의 다른 신고일 수 있다
     * @param body
     *            의견
     * @param status
     *            회신을 기다리는지({@code RECEIVED}), 회신했는지({@code ANSWERED})
     * @param result
     *            회신한 결과. 회신 전이면 {@code null}
     * @param answer
     *            회신. 회신 전이면 {@code null}
     * @param submittedAt
     *            제출한 시각
     * @param answeredAt
     *            회신한 시각
     * @param answeredByName
     *            회신한 관리자
     */
    public record ReportObjectionView(long reportId, String body, ObjectionStatus status,
            @Nullable ReportObjectionResult result, @Nullable String answer, Instant submittedAt,
            @Nullable Instant answeredAt, @Nullable String answeredByName) {

        static ReportObjectionView of(ReportObjections.Objection found) {
            return new ReportObjectionView(found.reportId(), found.body(), found.status(), found.result(), found
                    .answer(), found.submittedAt(), found.answeredAt(), found.answeredByName());
        }
    }

    /**
     * 처리 결과 통지 기한의 연장 요청.
     *
     * @param until
     *            새 처리 완료 예정일
     * @param reason
     *            연장 사유. 신고인에게 그대로 알린다
     * @param version
     *            읽었던 신고의 버전
     */
    public record ReportNoticeExtensionRequest(@NotNull LocalDate until,
            @NotBlank @Size(max = 500) String reason, @NotNull Long version) {
    }

    /**
     * 관리자가 대신 등록하는 삭제 요청(기관·단체 요청, 개인 요청).
     *
     * @param requestKind
     *            요청의 구분. 없으면 기관·단체 요청
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param agencyName
     *            요청한 기관·단체의 이름. 기관·단체 요청이면 반드시 있어야 하고 개인 요청이면 쓰지 않는다(요청한 사람의 이름을 받지 않는다)
     * @param channel
     *            요청이 온 경로(구분마다 고를 수 있는 값이 다르다)
     * @param illegalKinds
     *            세부 사유. 사유가 불법촬영물등이면 하나 이상 있어야 하고, 다른 사유면 주지 않는다
     * @param detail
     *            요청의 내용(문서 번호, 접수 번호 등, 선택). 개인 요청이면 요청한 사람의 이름·연락처를 적지 않는다
     * @param reason
     *            사유. 없으면 불법촬영물등. 기관·단체 요청이면 불법촬영물등만 받는다. 개인의 다른 사유 요청은 차단하지 않고 접수한 신고로 등록한다
     */
    public record ReportAgencyRequest(@Nullable RequestKind requestKind,
            @NotBlank @Size(max = 50) String targetType, @NotNull Long targetId,
            @Nullable @Size(max = 100) String agencyName, @NotNull AgencyChannel channel,
            @Nullable @Size(max = 5) List<IllegalFilmingKind> illegalKinds, @Nullable @Size(max = 1000) String detail,
            @Nullable ReportReason reason) {
    }

    /**
     * 신고나 요청 없이 운영자가 직접 하는 조치.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param reason
     *            사유
     * @param illegalKinds
     *            불법촬영물등의 세부 사유(그 사유일 때 하나 이상). 다른 사유면 주지 않는다
     * @param action
     *            조치. 불법촬영물등이면 {@code BLOCK}·{@code REMOVE}, 다른 사유면 {@code TEMPORARY_BLOCK}·{@code REMOVE}만 받는다
     * @param days
     *            임시조치의 날수(1~30). 임시조치일 때만 쓴다
     * @param note
     *            판단의 근거. 처리 기록에만 남기고 게시자에게 보내지 않는다
     * @param investigatorReportedOn
     *            수사기관에 신고한 날(아청법 제34조 ②). 신고의무 기관이 아동·청소년성착취물을 삭제하면 꼭 있다
     * @param investigatorAgency
     *            신고한 수사기관. 날과 함께 꼭 있다
     * @param investigatorReceipt
     *            접수번호(선택)
     */
    public record ReportOperatorRequest(@NotBlank @Size(max = 50) String targetType, @NotNull Long targetId,
            @NotNull ReportReason reason, @Nullable @Size(max = 5) List<IllegalFilmingKind> illegalKinds,
            @NotNull ReportAction action, @Nullable @Min(1) @Max(30) Integer days,
            @NotBlank @Size(max = MAX_NOTE_LENGTH) String note, @Nullable LocalDate investigatorReportedOn,
            @Nullable @Size(max = 200) String investigatorAgency,
            @Nullable @Size(max = 100) String investigatorReceipt) {
    }

    /**
     * 요청 등록과 직접 조치의 화면이 알아야 하는 것.
     *
     * @param termsInForce
     *            시행 중인 이용약관이 있는지. 임시조치의 내용과 절차는 약관에 미리 밝혀야 한다(정보통신망법 제44조의2 ⑤)
     * @param maxMeasureDays
     *            임시조치 기간의 상한(일)
     * @param alertOnReceiptTypes
     *            불법촬영물 등 신고를 접수하면서 차단하지 않고 바로 알리기로 한 종류. 차단하면 그 종류의 서비스 단위 전체가 표시되지 않으므로 관리자가 등록하면서 차단할 때 확인을 받는다
     * @param alertRecipients
     *            운영 알림 메일을 받는 사람이 있는지. 없으면 {@code alertOnReceiptTypes}도 접수하면서 바로 차단한다
     */
    public record ReportRegistrationView(boolean termsInForce, int maxMeasureDays,
            List<AlertOnReceiptType> alertOnReceiptTypes, boolean alertRecipients) {
    }

    /**
     * 관리자가 대신 등록한 개인의 권리침해 요청에 결과를 알린 기록(마지막 조치의 것). 조치마다의 값은 감사 기록에 있다.
     *
     * @param notifiedOn
     *            알린 날(한국 날짜). 알리지 못했으면 {@code null}
     * @param channel
     *            알린 경로. 알리지 못했으면 {@code null}
     * @param skipReason
     *            알리지 못한 이유. 알렸으면 {@code null}
     */
    public record ApplicantNotice(@Nullable LocalDate notifiedOn, @Nullable AgencyChannel channel,
            @Nullable String skipReason) {
    }

    /**
     * 심의 요청의 기록.
     *
     * @param requestedOn
     *            요청일
     * @param repliedOn
     *            회신일
     * @param result
     *            결과. 회신 전이면 {@code null}(심의 중)
     * @param reason
     *            위원회가 심의하지 않기로 하고 통보한 사유. 결과가 "심의하지 않음"일 때만 있다
     */
    public record ReportReview(LocalDate requestedOn, @Nullable LocalDate repliedOn,
            @Nullable ReviewResult result, @Nullable String reason) {
    }

    /**
     * 정식 신고의 처리 결과 통지.
     *
     * @param dueOn
     *            기한(신고일부터 14일)
     * @param extendedUntil
     *            연장한 처리 완료 예정일
     * @param extensionReason
     *            연장 사유
     * @param notifiedAt
     *            처리 결과를 알린 시각
     * @param extensionLimited
     *            연장을 고시가 허용하는 횟수({@link ComplianceDefaults#PREVENTIVE_RESULT_NOTICE_EXTENSIONS})까지만 받는지. 사전조치의무사업자(질문
     *            7이 "예")의 사이트만 참이다. 참이고 이미 연장했으면 서버가 다시 연장하지 않는다
     * @param overdue
     *            기한(연장했으면 연장한 날)이 지났는데 아직 결과를 알리지 않았는지. 오늘은 서버의 한국 날짜로 정한다(점검 알림 {@code report-notice-due}와 같은 기준). 알린
     *            뒤에는 거짓이다
     * @param overdueDays
     *            기한을 넘긴 날수. 넘기지 않았으면 0
     */
    public record ReportNotice(LocalDate dueOn, @Nullable LocalDate extendedUntil,
            @Nullable String extensionReason, @Nullable Instant notifiedAt, boolean extensionLimited,
            boolean overdue, int overdueDays) {
    }

    /**
     * 수사기관 신고의 기록 (아청법 제34조 ②).
     *
     * @param reportedOn
     *            신고한 날(한국 날짜)
     * @param agency
     *            신고한 수사기관
     * @param receipt
     *            접수번호. 없으면 {@code null}
     */
    public record InvestigatorReport(LocalDate reportedOn, String agency, @Nullable String receipt) {
    }

    /**
     * 신고 처리 중에 받은 삭제 요청. 내용은 처리가 끝날 때까지 기능이 잠가 둔다.
     *
     * @param requestedAt
     *            요청을 받은 시각
     * @param cause
     *            까닭(작성자가 지움, 댓글이 달린 글이 영구 삭제됨, 그 글의 영구 삭제가 요청됨)
     */
    public record ReportDeletion(Instant requestedAt, DeletionCause cause) {
    }

    /**
     * 잠가 둔 글의 내용(관리자 신고 상세). 신고 처리가 끝나면 볼 수 없다.
     *
     * @param reportId
     *            신고의 id
     * @param author
     *            작성자의 표시 이름
     * @param title
     *            제목(댓글은 {@code null})
     * @param body
     *            본문
     * @param files
     *            첨부
     * @param context
     *            이 콘텐츠가 달린 원본 글의 남겨 둔 내용(댓글의 맥락). 없으면 {@code null}
     */
    public record ReportHeldContentView(long reportId, @Nullable String author, @Nullable String title,
            @Nullable String body, List<ReportTarget.HeldFile> files,
            ReportTarget.@Nullable HeldContext context) implements PersonalDataView {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public ReportHeldContentView {
            files = List.copyOf(files);
        }

        @Override
        public String subjectRef() {
            return ReportLookup.SUBJECT_TYPE + ":" + reportId;
        }
    }

    /**
     * 관리자 화면의 신고. 신고한 사람이 누구인지는 없다(회원·비회원·기관의 구분만).
     *
     * @param id
     *            신고의 id
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     * @param reason
     *            사유
     * @param illegalKinds
     *            불법촬영물 등 신고의 세부 사유(처리 중에 표시한 신고는 관리자가 고른 것)
     * @param illegalFilming
     *            불법촬영물등 신고인지: 접수 사유가 불법촬영물등이거나 처리 중에 불법촬영물등으로 표시했다. 불법촬영물등 신고의 절차(심의 요청, 확인 뒤 해제, 보관 기간)가 이 값을 따른다
     * @param illegalMarkedAt
     *            다른 사유로 접수된 신고를 처리 중에 불법촬영물등으로 표시한 시각. 표시하지 않았으면 {@code null}
     * @param detail
     *            자세한 내용
     * @param reporter
     *            신고한 사람의 구분
     * @param agencyName
     *            요청한 기관·단체(기관 요청일 때)
     * @param agencyChannel
     *            관리자가 대신 등록한 요청(기관·단체 요청, 개인 요청)이 온 경로
     * @param location
     *            글을 보는 공개 화면의 주소(유통 위치)
     * @param status
     *            상태
     * @param autoBlocked
     *            접수하면서 바로 차단했는지(불법촬영물 등, 기관 요청)
     * @param autoBlockSkipped
     *            불법촬영물 등 신고를 접수하면서 바로 차단하지 않은 까닭. 차단했거나 다른 사유의 신고면 {@code null}
     * @param measureUntil
     *            임시조치가 끝나는 시각
     * @param measureStartedAt
     *            임시조치를 처음 건 시각
     * @param measureLimit
     *            임시조치를 늘릴 수 있는 끝(처음 건 때부터 30일)
     * @param handledByName
     *            처리한 관리자의 이름(그때의 표시 이름)
     * @param handledAt
     *            처리한 시각
     * @param handleNote
     *            처리 내용
     * @param createdAt
     *            접수한 시각
     * @param maxMeasureDays
     *            임시조치 기간의 상한(일)
     * @param formal
     *            정식 신고·삭제요청서를 받았는지
     * @param formalWithoutReview
     *            신고서의 정보를 방송미디어통신심의위원회에 보내지 않는다는 안내를 받고 낸 정식 신고서인지. 그 뒤 사이트가 심의를 요청하게 되었어도 이 신고서의 정보는 보내지 않는다
     * @param reporterContact
     *            신고인의 연락처(정식 신고, 권리침해 신고의 이메일)가 있는지. 값은 내지 않는다
     * @param review
     *            심의 요청의 기록
     * @param notice
     *            정식 신고의 처리 결과 통지
     * @param deletion
     *            신고 처리 중에 받은 삭제 요청. 없으면 {@code null}
     * @param investigatorReport
     *            수사기관 신고의 기록(아청법 제34조 ②). 적지 않았으면 {@code null}
     * @param targetTypeName
     *            신고된 글의 종류 이름("회원 글" 등, 모르면 종류 그대로)
     * @param targetTitle
     *            신고된 글의 제목(관리자 목록에 짧게 보인다). 숨겼거나 없으면 {@code null}
     * @param targetTitleHidden
     *            제목을 숨긴 까닭. 숨기지 않았으면 {@code null}
     * @param legalRequestId
     *            이 신고 행을 만든 기관 등의 요청. 값이 있으면 신고 처리가 아니라 그 요청의 흐름으로만 푼다·지운다
     * @param blockedByOther
     *            같은 글을 다른 신고나 요청이 막고 있다
     * @param targetVisible
     *            지금 다른 사람이 볼 수 있는 글인지({@link ReportTarget#visibleToOthers}). 목록이거나 등록되지 않은 종류면 {@code null}
     * @param targetPreview
     *            신고 상세의 본문 미리보기: 바로 보이는지, 접어 두고 [내용 보기]로 여는지. 미리 볼 수 없거나 목록이면 {@code null}
     * @param history
     *            처리 이력(오래된 순). 목록이면 비어 있다
     * @param authorHideNotice
     *            글을 가린 사실을 글쓴이에게 이메일로 알렸는지. 가리지 않은 신고면 {@code null}
     * @param authorReleaseNotice
     *            가린 것을 푼 사실을 글쓴이에게 이메일로 알렸는지. 풀지 않은 신고면 {@code null}
     * @param applicantNoticeRequired
     *            임시조치를 적용하거나 처리를 마칠 때 요청한 사람에게 결과를 알린 기록을 받는 신고인지(관리자가 대신 등록한 개인의 권리침해 요청)
     * @param applicantNotice
     *            요청한 사람에게 결과를 알린 기록. 없으면 {@code null}
     * @param alertOnReceiptReason
     *            불법촬영물 등 신고를 접수하면서 차단하지 않고 바로 알리기로 한 종류면 그 이유. 아니거나 목록이면 {@code null}
     * @param confirmNotIllegal
     *            해제하거나 조치하지 않을 때 확인하는 문구를 종류마다 정했으면 그 문구. 없으면 {@code null}이고 화면의 공통 문구를 쓴다
     * @param objectionStatus
     *            이 신고에 연결된 게시자의 의견의 상태. 없으면 {@code null}
     * @param objection
     *            이 글에 한 조치에 대한 게시자의 의견. 상세에만 있다. 없으면 {@code null}
     * @param version
     *            동시 수정을 막는 값
     */
    public record ReportView(long id, String targetType, long targetId, ReportReason reason,
            List<IllegalFilmingKind> illegalKinds, boolean illegalFilming, @Nullable Instant illegalMarkedAt,
            @Nullable String detail, ReporterKind reporter,
            @Nullable String agencyName, @Nullable AgencyChannel agencyChannel, @Nullable String location,
            ReportStatus status, boolean autoBlocked, @Nullable AutoBlockSkip autoBlockSkipped,
            @Nullable Instant measureUntil,
            @Nullable Instant measureStartedAt, @Nullable Instant measureLimit, @Nullable String handledByName,
            @Nullable Instant handledAt, @Nullable String handleNote, Instant createdAt, int maxMeasureDays,
            boolean formal, boolean formalWithoutReview, boolean reporterContact, @Nullable ReportReview review,
            @Nullable ReportNotice notice, @Nullable ReportDeletion deletion,
            @Nullable InvestigatorReport investigatorReport, String targetTypeName, @Nullable String targetTitle,
            @Nullable TitleHidden targetTitleHidden, @Nullable Long legalRequestId, boolean blockedByOther,
            @Nullable Boolean targetVisible, @Nullable TargetPreview targetPreview, List<ReportHandling> history,
            @Nullable AuthorMail authorHideNotice, @Nullable AuthorMail authorReleaseNotice,
            boolean applicantNoticeRequired, @Nullable ApplicantNotice applicantNotice,
            @Nullable String alertOnReceiptReason, @Nullable String confirmNotIllegal,
            @Nullable ObjectionStatus objectionStatus, @Nullable ReportObjectionView objection, long version)
            implements
                PersonalDataView {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public ReportView {
            illegalKinds = List.copyOf(illegalKinds);
            history = List.copyOf(history);
        }

        /**
         * 제목만 바꾼 사본.
         */
        ReportView withTitle(@Nullable String title, @Nullable TitleHidden hidden) {
            return new ReportView(id, targetType, targetId, reason, illegalKinds, illegalFilming, illegalMarkedAt,
                    detail, reporter, agencyName,
                    agencyChannel, location, status, autoBlocked, autoBlockSkipped, measureUntil, measureStartedAt,
                    measureLimit,
                    handledByName, handledAt, handleNote, createdAt, maxMeasureDays, formal,
                    formalWithoutReview, reporterContact, review,
                    notice, deletion, investigatorReport, targetTypeName, title, hidden, legalRequestId,
                    blockedByOther, targetVisible, targetPreview, history, authorHideNotice, authorReleaseNotice,
                    applicantNoticeRequired, applicantNotice, alertOnReceiptReason, confirmNotIllegal,
                    objectionStatus, objection, version);
        }

        /**
         * 상세에만 싣는 글의 상태(미리보기, 다른 사람이 볼 수 있는지)를 채운 사본.
         */
        ReportView withTarget(@Nullable TargetPreview preview, @Nullable Boolean visible,
                @Nullable String alertReason, @Nullable String confirmText,
                @Nullable ReportObjectionView authorObjection) {
            return new ReportView(id, targetType, targetId, reason, illegalKinds, illegalFilming, illegalMarkedAt,
                    detail, reporter, agencyName,
                    agencyChannel, location, status, autoBlocked, autoBlockSkipped, measureUntil, measureStartedAt,
                    measureLimit,
                    handledByName, handledAt, handleNote, createdAt, maxMeasureDays, formal,
                    formalWithoutReview, reporterContact, review,
                    notice, deletion, investigatorReport, targetTypeName, targetTitle, targetTitleHidden,
                    legalRequestId, blockedByOther, visible, preview, history, authorHideNotice, authorReleaseNotice,
                    applicantNoticeRequired, applicantNotice, alertReason, confirmText, objectionStatus,
                    authorObjection, version);
        }

        /**
         * 처리 이력만 바꾼 사본.
         */
        ReportView withHistory(List<ReportHandling> handlings) {
            return new ReportView(id, targetType, targetId, reason, illegalKinds, illegalFilming, illegalMarkedAt,
                    detail, reporter, agencyName,
                    agencyChannel, location, status, autoBlocked, autoBlockSkipped, measureUntil, measureStartedAt,
                    measureLimit,
                    handledByName, handledAt, handleNote, createdAt, maxMeasureDays, formal,
                    formalWithoutReview, reporterContact, review,
                    notice, deletion, investigatorReport, targetTypeName, targetTitle, targetTitleHidden,
                    legalRequestId, blockedByOther, targetVisible, targetPreview, handlings, authorHideNotice,
                    authorReleaseNotice, applicantNoticeRequired, applicantNotice, alertOnReceiptReason,
                    confirmNotIllegal, objectionStatus, objection, version);
        }

        @Override
        public String subjectRef() {
            return ReportLookup.SUBJECT_TYPE + ":" + id;
        }
    }

    /**
     * 처리 한 번.
     *
     * @param action
     *            조치
     * @param result
     *            조치한 뒤의 상태
     * @param note
     *            처리 사유. 기관 등의 요청을 끝내며 한 처리면 {@code null}(사유는 그 요청의 처리 기록에 있다)
     * @param handledByName
     *            처리한 사람. 저절로 처리했으면 {@code null}
     * @param handledAt
     *            처리한 때
     */
    public record ReportHandling(ReportAction action, ReportStatus result, @Nullable String note,
            @Nullable String handledByName, Instant handledAt) {
    }

    /**
     * 신고 상세의 본문 미리보기.
     */
    public enum TargetPreview {

        /** 바로 보인다. */
        SHOWN,

        /** 접어 두고 [내용 보기]를 눌러야 열린다(불법촬영물 등 신고, 사이트 설정으로 제목을 숨긴 막은 글). 열면 감사 로그에 남는다. */
        FOLDED
    }

    /**
     * 신고 상세의 미리보기. 본문은 글자만이고, 이미지·첨부는 이름과 종류만이다.
     *
     * @param reportId
     *            신고의 id
     * @param body
     *            본문(글자만)
     * @param links
     *            이미지와 첨부
     */
    public record ReportPreviewView(long reportId, String body, List<ReportTarget.PreviewLink> links)
            implements
                PersonalDataView {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public ReportPreviewView {
            links = List.copyOf(links);
        }

        @Override
        public String subjectRef() {
            return ReportLookup.SUBJECT_TYPE + ":" + reportId;
        }
    }

    /**
     * 신고 목록에서 신고된 글의 제목을 숨긴 까닭.
     */
    public enum TitleHidden {

        /** 불법촬영물 등으로 신고된 글: 제목도 피해일 수 있어 언제나 숨긴다. */
        ILLEGAL_FILMING,

        /** 막은(임시조치·차단한) 글: 사이트 설정으로 보일 수 있고 기본은 숨긴다. */
        BLOCKED
    }

    /**
     * 정식 신고·삭제요청서(서식의 칸 순서).
     *
     * @param reportId
     *            신고의 id
     * @param name
     *            성명(기관·단체명)
     * @param birthDate
     *            생년월일
     * @param phone
     *            휴대폰 번호
     * @param email
     *            이메일
     * @param location
     *            유통 위치
     * @param illegalKinds
     *            요청 사유
     * @param consentVersion
     *            동의 문구의 버전
     * @param consentedAt
     *            동의한 시각
     * @param reportedAt
     *            신고한 시각
     */
    public record ReportFormalView(long reportId, String name, @Nullable LocalDate birthDate, String phone,
            String email, @Nullable String location, List<IllegalFilmingKind> illegalKinds, String consentVersion,
            Instant consentedAt, Instant reportedAt) implements PersonalDataView {

        /**
         * 목록을 바뀌지 않게 복사한다.
         */
        public ReportFormalView {
            illegalKinds = List.copyOf(illegalKinds);
        }

        @Override
        public String subjectRef() {
            return ReportLookup.SUBJECT_TYPE + ":" + reportId;
        }
    }
}
