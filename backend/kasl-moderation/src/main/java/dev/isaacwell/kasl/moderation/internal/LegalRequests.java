package dev.isaacwell.kasl.moderation.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.moderation.ReportParticipants.AuthorInfo;
import dev.isaacwell.kasl.moderation.ReportParticipants;
import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.moderation.internal.LegalDeadlines.Deadline;
import dev.isaacwell.kasl.moderation.internal.LegalRequestBasis.AuthorNotice;
import dev.isaacwell.kasl.moderation.internal.LegalRequestBasis.LegalMeasure;
import dev.isaacwell.kasl.moderation.internal.LegalRequestFiles.LegalRequestFileView;
import dev.isaacwell.kasl.moderation.internal.LegalRequestFiles.Kind;
import dev.isaacwell.kasl.moderation.internal.LegalRequestFiles.Upload;
import dev.isaacwell.kasl.retention.RestoredHoldGrace;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.settings.Settings;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 기관 등의 게시물 삭제 요청과 저작권 게시중단 ({@code kasl.legal_request}).
 *
 * <ul>
 * <li>관리자가 받은 요청서를 근거({@link LegalRequestBasis})를 골라 등록한다. 요청 하나에 대상 글 여럿(요청서의 주소 목록)을 붙인다. 공개 접수는 없다.
 * <li>저작권 게시중단은 등록할 때 게시자마다 요청을 나눈다: 통보받은 날, 재개 요청 기간, 재개 판단, 재개예정일, 소송 제기 통보가 모두 "통보를 받은 복제·전송자"마다 따로다(저작권법 제103조 ③,
 * 시행령 제42조·제43조). 함께 만든 요청은 접수 번호({@code intake_no})가 같고 받은 서류를 함께 쓴다. 재개 요구가 일부 글에만 오면 그 안에서 다시 나눈다({@link #split}).
 * <li>다른 근거의 요청은 등록할 때 나누지 않고, 철회·인용·해제가 일부 글에만 오면 그때 나눈다({@link #split}). 나눈 요청은 문서 한 장에서 온 것이라 문서번호와 접수 번호가 같고, 문서마다
 * 한 번 하는 결과 통보는 한 요청에 적으면 나머지 요청에도 적힌다.
 * <li>글을 가리는 요청은 등록하는 트랜잭션에서 대상 글마다 신고 행을 만들어 가린다({@link Reports#blockForLegalRequest}): 자리 문구, 다시 적용, 보류와 상관없는 삭제는 일반
 * 신고와 같다. 그 신고 행은 신고 처리 화면에서 조치할 수 없고 요청의 흐름(이의신청 결과, 철회, 재개 등)으로만 풀거나 지운다.
 * <li>법이 게시자 통지를 정한 근거는 늘 알리고, 정하지 않은 근거는 등록할 때 관리자가 "알림/알리지 않음"과 이유를 꼭 고른다. 연락처가 없는 게시자는 "연락처 없음"으로 적는다.
 * <li>기한은 {@link LegalDeadlines}로 셈한다: 권장 처리일(말일 그대로)과 법정 기한(말일이 토요일·공휴일이면 다음 날)을 함께 보인다. 사이트가 지킬 기한의 알림은 권장 처리일로, 남의
 * 권리를 기다리는 기한(선관위 요청의 게시자 이의신청, 저작권 재개 요청)은 법정 기한이 지날 때까지 기다린다.
 * <li>선관위의 "삭제" 요청은 게시자의 이의신청 기간(가린 날부터 3일) 동안 가려 두기만 하고, 이의신청 기록이 없으면 그 뒤 매시 작업이 지운다. 이의신청 기록이 있으면 결과(철회·기각·각하)를 적을
 * 때까지 가려 둔다(공직선거법 제82조의4 ⑥, 공직선거관리규칙 제45조의3 ④).
 * <li>저작권 게시중단은 즉시 중단하고(제103조 ②), 작성자·권리주장자에게 통보하고(시행령 제41조), 재개 요청을 받아 3일 안에 판단하고(제43조 ①), 재개예정일(요구받은 날의 7일 이후~14일)에
 * 소송 제기 통보가 없으면 저절로 재개한다(제103조 ③). 30일 안에 재개 요청이 없으면 기본은 삭제이고 "유지"는 분쟁이 진행 중일 때만 이유와 다시 확인할 날로 고른다.
 * <li>권리주장자·재개 요청자의 연락처와 요청한 후보자의 이름은 {@link Sealer}로 암호화해 두고, 받은 서류는 {@link LegalRequestFiles}로 암호화해 보관한다. 요청서·재개 요청서는
 * 법이 사본을 보내라는 상대에게 메일로 붙여 보낸다(시행령 제41조, 제43조 ②).
 * <li>보관 기간은 둘로 나눠 사이트가 설정 파일에서 고른다({@code RetentionChoices}): 처리 경과 기록은 처리 기록의 기간
 * ({@code kasl.legal.records-retention-years}), 요청자 연락처와 요청서 사본, 대상 글을 쓴 회원의 번호는
 * {@code kasl.legal.request-documents-retention-months}. 기간이 지나면 매시 작업이 지운다. 분쟁·소송 중이라 붙잡아 둔 요청과 최고관리자가 자동 삭제 보류를 건
 * 요청(종류 {@link #RETENTION_TYPE})은 지우지 않는다.
 * </ul>
 */
public class LegalRequests {

    /** 점검 알림이 가리키는 관리 화면. */
    public static final String LINK = "legal-requests";

    /** 감사 로그와 정보주체 참조의 대상 종류. */
    public static final String SUBJECT_TYPE = "legal-request";

    /** 자동 삭제 보류의 종류: 보류가 걸린 요청은 보관 기간이 지나도 지우지 않는다. */
    public static final String RETENTION_TYPE = SUBJECT_TYPE;

    private static final Logger log = LoggerFactory.getLogger(LegalRequests.class);

    /** 매시 작업이 한 처리의 감사 로그 행위자 이름({@code kasl.audit.system.legal-request}). */
    static final String SYSTEM_ACTOR = "legal-request";

    /** 저작권 중단 요청의 신고 행에 적는 요청한 곳. 권리주장자의 성명은 암호화한 연락처에만 두고, 화면과 내려받기가 이 값을 이름으로 바꾼다. */
    static final String COPYRIGHT_CLAIMANT = "copyright-claimant";

    /** 후보자 요청의 신고 행에 적는 요청한 곳. 후보자의 성명은 암호화한 연락처에만 두고, 화면과 내려받기가 이 값을 이름으로 바꾼다. */
    static final String ELECTION_CANDIDATE = "election-candidate";

    /** 등록 한 번에 받는 대상 글의 상한. 저작권 게시중단은 게시자마다 나뉘므로 요청도 많아야 이만큼 생긴다. */
    static final int MAX_TARGETS = 50;

    /** 기한이 며칠 안으로 닥치면 점검 알림을 띄울지. */
    static final int ALERT_DAYS_BEFORE = 3;

    /** 선관위 요청의 이의신청 결과를 기다릴 때 점검 알림으로 다시 부르는 간격(일). */
    static final int OBJECTION_RECHECK_DAYS = 7;

    /** "유지"의 다시 확인할 날의 상한 (1년 안의 주기로 재확인). */
    static final Period KEEP_RECHECK_MAX = Period.ofYears(1);

    /** 요청한 사람이 개인일 수 있는 요청(저작권 게시중단, 후보자의 요청)의 요청한 곳 칸에 넣는 값: 이름은 암호화한 연락처에만 둔다. */
    static final String PERSONAL_REQUESTER = "-";

    /** 계정 정지 기간의 하한(일). */
    static final int MIN_SUSPENSION_DAYS = 1;

    /** 계정 정지 기간으로 받는 날수의 상한(6개월이 넘는지는 시작일로 다시 본다). */
    static final int MAX_SUSPENSION_DAYS = 184;

    private static final String SEPARATOR = "\u001f";

    private static final String MAIL = "kasl.legal-request.mail.";

    /** 후보자의 요청에 따라 바로 지운 글의 메일 문구 이름. */
    private static final String CANDIDATE_REMOVED = "CANDIDATE.removed";

    /** 회원 모듈의 예약 정지에 적는 근거({@code source}). */
    private static final String SUSPENSION_SOURCE = "legal-request";

    /**
     * 백업에서 복원한 게시중단은 재개예정일의 이 시각(한국 시간) 뒤에 재개한다. 저작권법 제103조 ③은 "그 예정일에" 재개하라고 할 뿐 시각을 정하지 않는다: 그날 안에서 가장 늦은 때로 하되, 매시
     * 작업이 한 번 빠져도 그날을 넘기지 않게 두 번 돌 시간을 남긴다.
     */
    private static final LocalTime RESTORED_RESUME_AFTER = LocalTime.of(22, 0);

    /** 요청자 연락처, 받은 서류, 대상 글을 쓴 회원의 번호 가운데 남은 것이 있는 요청. */
    private static final String DOCUMENTS_LEFT = """
            AND (EXISTS (SELECT 1 FROM kasl.legal_request_contact c WHERE c.request_id = r.id)
                 OR EXISTS (SELECT 1 FROM kasl.legal_request_file f WHERE f.request_id = r.id)
                 OR EXISTS (SELECT 1 FROM kasl.legal_request_target t
                             WHERE t.request_id = r.id AND t.author_member_id IS NOT NULL))
            """;

    private static final String COLUMNS = """
            id, intake_no, basis, measure, requester, received_on, due_on, document_no, detail, work, comply, comply_reason,
            notify_author, notify_reason, opinion, status, stage, stage_on, objection_from, objection_restart,
            result_reported_on, created_by_name, created_at, closed_at, retention_hold_reason, retention_hold_review_on, version
            """;

    private final Reports reports;

    private final ReportMails mails;

    private final LegalRequestFiles files;

    private final Sealer sealer;

    private final AuditLog auditLog;

    private final LegalDeadlines deadlines;

    private final Supplier<@Nullable Settings> settings;

    private final Period recordsRetention;

    private final @Nullable Period documentsRetention;

    private final Supplier<@Nullable RetentionHoldOperations> retentionHolds;

    private final RestoredHoldGrace holdGrace;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param reports
     *            신고(글을 가리고 지우는 곳)
     * @param mails
     *            메일
     * @param files
     *            받은 서류
     * @param sealer
     *            권리주장자·재개 요청자 연락처의 암호화
     * @param auditLog
     *            감사 로그
     * @param deadlines
     *            기한 계산
     * @param settings
     *            사이트 설정(수령인). 쓸 때 꺼낸다
     * @param recordsRetention
     *            처리 경과 기록을 요청이 끝난 뒤 두는 기간(처리 기록의 기간)
     * @param documentsRetention
     *            요청자 연락처와 요청서 사본을 요청이 끝난 뒤 두는 기간. {@code null}이면 지우지 않는다(운영 주체의 법적 성격의 구성이 없는 좁은 테스트 구성)
     * @param retentionHolds
     *            자동 삭제 보류(보관 기간이 지난 기록을 지우기 전에 묻는다). 쓸 때 꺼낸다
     * @param holdGrace
     *            백업에서 복원한 뒤 보류를 다시 설정할 때까지 자동 삭제를 멈추는 기간
     * @param jdbcClient
     *            DB 연결
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public LegalRequests(Reports reports, ReportMails mails, LegalRequestFiles files, Sealer sealer,
            AuditLog auditLog,
            LegalDeadlines deadlines, Supplier<@Nullable Settings> settings, Period recordsRetention,
            @Nullable Period documentsRetention, Supplier<@Nullable RetentionHoldOperations> retentionHolds,
            RestoredHoldGrace holdGrace, JdbcClient jdbcClient,
            TransactionTemplate transaction, Clock clock) {
        this.reports = reports;
        this.mails = mails;
        this.files = files;
        this.sealer = sealer;
        this.auditLog = auditLog;
        this.deadlines = deadlines;
        this.settings = settings;
        this.recordsRetention = recordsRetention;
        this.documentsRetention = documentsRetention;
        this.retentionHolds = retentionHolds;
        this.holdGrace = holdGrace;
        this.jdbcClient = jdbcClient;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- 근거 ----

    /**
     * 근거마다 고를 수 있는 요청 내용과 꼭 받는 칸 (등록 화면이 읽는다).
     */
    public List<BasisView> bases() {
        List<BasisView> views = new ArrayList<>();
        for (LegalRequestBasis basis : LegalRequestBasis.values()) {
            List<MeasureView> measures = new ArrayList<>();
            for (LegalMeasure measure : basis.measures()) {
                measures.add(new MeasureView(measure, measure.blocks(), basis.noticeFor(measure), basis
                        .noticeRecommended(measure)));
            }
            views.add(new BasisView(basis, measures, basis.optional(), basis.opinion(), basis.dueRequired()));
        }
        return views;
    }

    // ---- 등록 ----

    /**
     * 요청을 등록한다. 글을 가리는 요청이면 대상 글을 바로 가리고, 법이 정했거나 관리자가 고른 경우 게시자에게 알린다.
     *
     * @throws InvalidInputException
     *             근거에 없는 요청 내용, 빠진 칸(이행기간, 따를지와 이유, 알릴지와 이유, 의견제출 기회, 권리주장자), 앞날의 받은 날, 없는 글일 때
     */
    public LegalRequestCreated create(LegalRequestCreate request, AdminPrincipal admin) {
        return create(request, List.of(), admin);
    }

    /**
     * 받은 서류와 함께 요청을 등록한다. 서류는 등록하는 트랜잭션에서 암호화해 보관하므로, 저작권 게시중단이면 작성자에게 보내는 통보에 요청서 사본이 붙는다(시행령 제41조).
     *
     * <p>
     * 저작권 게시중단이면 글쓴 회원마다 요청을 하나씩 만든다. 회원이 쓰지 않은 글(비회원, 탈퇴한 회원, 관리자)은 같은 사람의 글인지 확인할 수 없어 글마다 하나씩 만든다. 트랜잭션이 하나라 전부 되거나
     * 전부 안 된다. 다른 근거의 요청은 문서번호와 결과 통보가 문서 단위라 나누지 않는다.
     *
     * @param uploads
     *            받은 서류(요청서·명령서, 소명·본인 확인 자료)
     * @throws dev.isaacwell.kasl.files.UploadRejectedException
     *             받지 않는 형식, 너무 큰 파일, 악성프로그램이 든 파일일 때
     */
    public LegalRequestCreated create(LegalRequestCreate request, List<Upload> uploads, AdminPrincipal admin) {
        LegalRequestBasis basis = request.basis();
        LegalMeasure measure = request.measure();
        if (!basis.measures()
                .contains(measure)) {
            throw InvalidInputException.of("measure", "kasl.legal-request.error.measure");
        }
        LocalDate today = KstTime.today(clock);
        if (request.receivedOn()
                .isAfter(today)) {
            throw InvalidInputException.of("receivedOn", "kasl.legal-request.error.received-on");
        }
        LocalDate dueOn = request.dueOn();
        if (basis.dueRequired() && dueOn == null) {
            throw InvalidInputException.of("dueOn", "kasl.legal-request.error.due-on");
        }
        if (dueOn != null && dueOn.isBefore(request.receivedOn())) {
            throw InvalidInputException.of("dueOn", "kasl.legal-request.error.due-on-order");
        }
        Boolean comply = null;
        String complyReason = null;
        if (basis.optional()) {
            complyReason = blankToNull(request.complyReason());
            if (request.comply() == null) {
                throw InvalidInputException.of("comply", "kasl.legal-request.error.comply");
            }
            if (complyReason == null) {
                throw InvalidInputException.of("complyReason", "kasl.legal-request.error.comply-reason");
            }
            comply = request.comply();
        }
        boolean complying = comply == null || comply;
        AuthorNotice notice = complying ? basis.noticeFor(measure) : AuthorNotice.NONE;
        Boolean notify = null;
        String notifyReason = null;
        if (notice == AuthorNotice.CHOOSE) {
            notifyReason = blankToNull(request.notifyReason());
            if (request.notifyAuthor() == null) {
                throw InvalidInputException.of("notifyAuthor", "kasl.legal-request.error.notify");
            }
            if (notifyReason == null) {
                throw InvalidInputException.of("notifyReason", "kasl.legal-request.error.notify-reason");
            }
            notify = request.notifyAuthor();
        }
        Opinion opinion = null;
        if (basis.opinion()) {
            opinion = request.opinion();
            if (opinion == null) {
                throw InvalidInputException.of("opinion", "kasl.legal-request.error.opinion");
            }
        }
        boolean takedown = basis == LegalRequestBasis.COPYRIGHT_TAKEDOWN;
        PartyContact claimant = request.claimant();
        String work = blankToNull(request.work());
        if (takedown) {
            if (claimant == null) {
                throw InvalidInputException.of("claimant", "kasl.legal-request.error.claimant");
            }
            if (work == null) {
                throw InvalidInputException.of("work", "kasl.legal-request.error.work");
            }
        }
        String requester = takedown ? PERSONAL_REQUESTER : blankToNull(request.requester());
        if (requester == null) {
            throw InvalidInputException.of("requester", "kasl.legal-request.error.requester");
        }
        // 후보자는 개인이다: 이름은 암호화한 연락처에만 두고 요청자 연락처와 함께 파기한다
        PartyContact candidate = basis == LegalRequestBasis.CANDIDATE
                ? new PartyContact(requester, null, null, null)
                : null;
        List<TargetRef> targets = distinct(request.targets());
        Map<TargetRef, ReportTarget> resolved = new LinkedHashMap<>();
        for (TargetRef ref : targets) {
            ReportTarget target = reports.target(ref.targetType());
            if (target == null) {
                throw InvalidInputException.of("targets", "kasl.report.error.target");
            }
            resolved.put(ref, target);
        }
        boolean blocks = complying && measure.blocks();
        List<LegalRequestFiles.Checked> checked = files.check(null, uploads, admin);
        Instant now = clock.instant();
        String finalRequester = candidate == null ? requester : PERSONAL_REQUESTER;
        String reportRequester = takedown
                ? COPYRIGHT_CLAIMANT
                : candidate == null ? requester : ELECTION_CANDIDATE;
        Boolean finalComply = comply;
        String finalComplyReason = complyReason;
        Boolean finalNotify = notify;
        String finalNotifyReason = notifyReason;
        Opinion finalOpinion = opinion;
        Registered registered = transaction.execute(status -> {
            if (blocks) {
                reports.lockTargets(targets.stream()
                        .map(ref -> new Reports.TargetKey(ref.targetType(), ref.targetId()))
                        .toList());
            }
            for (Map.Entry<TargetRef, ReportTarget> entry : resolved.entrySet()) {
                if (!entry.getValue()
                        .exists(entry.getKey()
                                .targetId())) {
                    throw InvalidInputException.of("targets", "kasl.report.error.target-state",
                            String.valueOf(entry.getKey()
                                    .targetId()));
                }
            }
            Stage stage = initialStage(basis, measure, complying);
            LocalDate stageOn = initialStageOn(stage, today);
            // 잠근 뒤에 글쓴이를 읽는다: 등록하는 사이에 탈퇴로 글쓴이가 지워져도 나눈 것과 적은 것이 같다
            Collection<List<Subject>> groups = groupByAuthor(resolved, takedown);
            long intakeNo = jdbcClient.sql("SELECT nextval('kasl.legal_request_intake_seq')")
                    .query(Long.class)
                    .single();
            List<Long> created = new ArrayList<>();
            for (List<Subject> group : groups) {
                long id = jdbcClient.sql("""
                        INSERT INTO kasl.legal_request (intake_no, basis, measure, requester, received_on, due_on,
                                                        document_no, detail, work, comply, comply_reason,
                                                        notify_author, notify_reason, opinion, status, stage, stage_on,
                                                        created_by, created_by_name, created_at, closed_at)
                        VALUES (:intakeNo, :basis, :measure, :requester, :receivedOn, :dueOn, :documentNo, :detail,
                                :work, :comply, :complyReason, :notify, :notifyReason, :opinion, :status, :stage,
                                :stageOn, :adminId, :adminName, :now, :closedAt)
                        RETURNING id
                        """)
                        .param("intakeNo", intakeNo)
                        .param("basis", basis.name())
                        .param("measure", measure.name())
                        .param("requester", finalRequester)
                        .param("receivedOn", Date.valueOf(request.receivedOn()))
                        .param("dueOn", dueOn == null ? null : Date.valueOf(dueOn), Types.DATE)
                        .param("documentNo", blankToNull(request.documentNo()), Types.VARCHAR)
                        .param("detail", blankToNull(request.detail()), Types.VARCHAR)
                        .param("work", work, Types.VARCHAR)
                        .param("comply", finalComply, Types.BOOLEAN)
                        .param("complyReason", finalComplyReason, Types.VARCHAR)
                        .param("notify", finalNotify, Types.BOOLEAN)
                        .param("notifyReason", finalNotifyReason, Types.VARCHAR)
                        .param("opinion", finalOpinion == null ? null : finalOpinion.name(), Types.VARCHAR)
                        .param("status", complying ? Status.OPEN.name() : closedWithoutAction(basis))
                        .param("stage", stage == null ? null : stage.name(), Types.VARCHAR)
                        .param("stageOn", stageOn == null ? null : Date.valueOf(stageOn), Types.DATE)
                        .param("adminId", admin.id())
                        .param("adminName", admin.displayName())
                        .param("now", Timestamp.from(now))
                        .param("closedAt", complying || basis == LegalRequestBasis.COPYRIGHT_RECOMMENDATION
                                ? null
                                : Timestamp.from(now), Types.TIMESTAMP)
                        .query(Long.class)
                        .single();
                created.add(id);
                for (Subject subject : group) {
                    ReportTarget target = subject.target();
                    long targetId = subject.ref()
                            .targetId();
                    Long reportId = blocks
                            ? reports.blockForLegalRequest(id, target, targetId, basis.reason(),
                                    reportRequester, notice == AuthorNotice.ALWAYS || Boolean.TRUE.equals(finalNotify),
                                    admin, now)
                            : null;
                    jdbcClient.sql("""
                            INSERT INTO kasl.legal_request_target (request_id, target_type, target_id, report_id,
                                                                   location, author_member_id)
                            VALUES (:requestId, :type, :targetId, :reportId, :location, :author)
                            """)
                            .param("requestId", id)
                            .param("type", target.type())
                            .param("targetId", targetId)
                            .param("reportId", reportId, Types.BIGINT)
                            .param("location", reports.requestLocation(target, targetId), Types.VARCHAR)
                            .param("author", subject.authorMemberId(), Types.BIGINT)
                            .update();
                }
                if (takedown && claimant != null) {
                    // 권리주장자 연락처는 요청마다 잠근다: 요청마다 끝나는 때와 보관 기간이 달라 따로 지워져야 한다
                    saveContact(id, ContactKind.CLAIMANT, claimant, now);
                }
                if (candidate != null) {
                    saveContact(id, ContactKind.CANDIDATE, candidate, now);
                }
                auditLog.record(AuditEntry.builder(takedown
                        ? LegalRequestAuditAction.COPYRIGHT_STOP
                        : LegalRequestAuditAction.CREATE)
                        .target(SUBJECT_TYPE, id)
                        .detail("intakeNo", intakeNo)
                        .detail("requests", groups.size())
                        .detail("basis", basis.name())
                        .detail("measure", measure.name())
                        .detail("targets", group.stream()
                                .map(subject -> subject.ref()
                                        .label())
                                .toList())
                        .detail("blocked", blocks)
                        .detail("comply", finalComply)
                        .detail("notifyAuthor", finalNotify)
                        .detail("registeredBy", admin.id())
                        .build());
            }
            // 서류는 파일마다 한 번만 보관하고 나눈 요청이 함께 가리킨다
            files.store(intakeNo, created, checked, admin);
            if (takedown) {
                notifyClaimantStopped(created, admin, today);
            }
            for (long id : created) {
                LegalRequestView view = load(id);
                // 지우면 비회원의 통지 주소도 비워지므로 먼저 읽는다
                Map<Reports.TargetKey, Author> contacts = authorContacts(view);
                if (basis == LegalRequestBasis.CANDIDATE && complying && measure == LegalMeasure.DELETE) {
                    // 후보자 요청은 이의신청 절차가 없다: 따르기로 했으면 바로 지운다
                    removeTargets(view, admin, now);
                    close(id, now);
                    addEvent(id, EventKind.REMOVED, today, null, null, null, admin);
                }
                if (complying) {
                    notifyOnCreate(load(id), contacts, finalNotify, admin, today);
                }
            }
            return new Registered(intakeNo, created);
        });
        if (registered == null) {
            throw new IllegalStateException("등록한 요청이 없습니다");
        }
        return new LegalRequestCreated(registered.intakeNo(), registered.ids()
                .stream()
                .map(this::get)
                .toList());
    }

    /** 등록한 결과: 접수 번호와 요청의 번호. */
    private record Registered(long intakeNo, List<Long> ids) {
    }

    /** 대상 글 하나와 그 글을 쓴 회원(회원이 쓰지 않았으면 {@code null}). */
    private record Subject(TargetRef ref, ReportTarget target, @Nullable Long authorMemberId) {
    }

    /**
     * 대상 글을 요청으로 묶는다. 저작권 게시중단이면 글쓴 회원마다 한 묶음이고, 회원이 쓰지 않은 글은 글마다 한 묶음이다. 비회원의 통지 이메일이 같아도 묶지 않는다: 이메일은 본인을 확인하는 수단이
     * 아니다. 묶음의 순서는 입력에서 처음 나온 순서다.
     */
    private static Collection<List<Subject>> groupByAuthor(Map<TargetRef, ReportTarget> resolved, boolean takedown) {
        Map<String, List<Subject>> groups = new LinkedHashMap<>();
        for (Map.Entry<TargetRef, ReportTarget> entry : resolved.entrySet()) {
            TargetRef ref = entry.getKey();
            Long author = entry.getValue()
                    .authorMemberId(ref.targetId());
            String key = !takedown ? "" : author == null ? "target:" + ref.label() : "member:" + author;
            groups.computeIfAbsent(key, ignored -> new ArrayList<>())
                    .add(new Subject(ref, entry.getValue(), author));
        }
        return groups.values();
    }

    private static String closedWithoutAction(LegalRequestBasis basis) {
        // 따르지 않기로 한 후보자 요청은 할 일이 없다. 거부한 시정권고는 거부 사유를 보호원에 통보할 때까지 열어 둔다.
        return basis == LegalRequestBasis.COPYRIGHT_RECOMMENDATION ? Status.OPEN.name() : Status.CLOSED.name();
    }

    private static @Nullable Stage initialStage(LegalRequestBasis basis, LegalMeasure measure, boolean complying) {
        if (!complying) {
            return null;
        }
        if (basis == LegalRequestBasis.ELECTION) {
            return measure == LegalMeasure.DELETE ? Stage.WAITING_OBJECTION : Stage.RESTRICTED;
        }
        if (basis == LegalRequestBasis.COPYRIGHT_TAKEDOWN) {
            return Stage.NOTICE_PENDING;
        }
        if (measure == LegalMeasure.SUSPEND_ACCOUNT) {
            return Stage.SUSPENSION_PENDING;
        }
        return null;
    }

    private @Nullable LocalDate initialStageOn(@Nullable Stage stage, LocalDate today) {
        if (stage == Stage.WAITING_OBJECTION) {
            // 게시자는 가린 날부터 3일 안에 이의신청할 수 있다: 법정 기한이 지날 때까지 기다린다
            return objectionEnd(today);
        }
        if (stage == Stage.NOTICE_PENDING) {
            return deadlines.of(today, ComplianceDefaults.COPYRIGHT_TAKEDOWN_NOTICE_DAYS)
                    .recommended();
        }
        return null;
    }

    private static List<TargetRef> distinct(List<TargetRef> targets) {
        List<TargetRef> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (TargetRef ref : targets) {
            if (seen.add(ref.label())) {
                unique.add(ref);
            }
        }
        return unique;
    }

    // ---- 게시자 알림 ----

    private void notifyOnCreate(LegalRequestView view, Map<Reports.TargetKey, Author> contacts,
            @Nullable Boolean chosen, AdminPrincipal admin, LocalDate today) {
        LegalRequestBasis basis = view.basis();
        LegalMeasure measure = view.measure();
        if (measure == LegalMeasure.SUSPEND_ACCOUNT || measure == LegalMeasure.PROVIDE_INFO) {
            // 계정 정지는 [통지하고 정지 예약]에서, 정보 제공은 제출한 뒤에 알린다
            return;
        }
        AuthorNotice rule = basis.noticeFor(measure);
        boolean send = rule == AuthorNotice.ALWAYS || (rule == AuthorNotice.CHOOSE && Boolean.TRUE.equals(chosen));
        if (!send) {
            return;
        }
        // 후보자의 삭제 요청은 따르기로 하면 바로 지운다: 가린 글과 달리 되돌릴 수 없다고 알린다
        String name = measure == LegalMeasure.WARNING
                ? "warning"
                : basis == LegalRequestBasis.CANDIDATE && measure == LegalMeasure.DELETE
                        ? CANDIDATE_REMOVED
                        : basis.name();
        notifyAuthors(view, contacts, name, admin, today, measure == LegalMeasure.WARNING
                ? EventKind.WARNING_DELIVERED
                : EventKind.AUTHOR_NOTIFIED);
    }

    /**
     * 권리주장자에게 중단 사실을 통보한다(저작권법 제103조 ②, 별지 제42호서식). 요청서 한 장에 답하는 통보라 접수마다 한 통을 보내고 위치에는 접수의 모든 글을 적는다. 통보한 사실은 요청마다
     * 적는다. 이메일이 없으면 다른 방법으로 보내고 적는다.
     */
    private void notifyClaimantStopped(List<Long> ids, AdminPrincipal admin, LocalDate today) {
        LegalRequestView first = load(ids.get(0));
        PartyContact claimant = readContact(first.id(), ContactKind.CLAIMANT).orElse(null);
        if (claimant == null || claimant.email() == null) {
            return;
        }
        List<TargetView> targets = new ArrayList<>();
        for (long id : ids) {
            targets.addAll(targetsOf(id));
        }
        mails.legal(String.valueOf(claimant.email()), "", locale -> {
            MailTemplate.Builder builder = MailTemplate.builder(MAIL + "claimant.stopped.subject")
                    .paragraph(MAIL + "claimant.stopped.body", mails.siteLabel(locale))
                    .fact(MAIL + "fact.work", first.work())
                    .fact(MAIL + "fact.locations", locations(targets, locale))
                    .fact(MAIL + "fact.stopped-at", KstTime.formatWithZone(first.createdAt(), locale));
            providerFacts(builder, locale);
            return builder.paragraph(MAIL + "no-link")
                    .build();
        });
        for (long id : ids) {
            addEvent(id, EventKind.CLAIMANT_NOTIFIED, today, "MAIL", "stopped", null, admin);
        }
    }

    /**
     * 글 하나의 글쓴이에게 알릴 것. 글을 지우면 읽을 수 없으므로 조치하기 전에 읽는다.
     *
     * @param contact
     *            알릴 주소
     * @param title
     *            메일에 적을 글의 제목. 제목이 없는 콘텐츠와 불법촬영물등으로 신고된 글이면 {@code null}
     */
    private record Author(ReportTarget.NoticeContact contact, @Nullable String title) {
    }

    /**
     * 대상 글마다 글쓴이에게 알릴 주소와 글의 제목. 알릴 주소가 없는 글은 들어 있지 않다.
     */
    private Map<Reports.TargetKey, Author> authorContacts(LegalRequestView view) {
        Map<Reports.TargetKey, Author> contacts = new HashMap<>();
        for (TargetView target : view.targets()) {
            ReportTarget found = reports.target(target.targetType());
            if (found != null) {
                reports.authorContact(found, target.targetId())
                        .ifPresent(contact -> contacts.put(new Reports.TargetKey(target.targetType(), target
                                .targetId()), new Author(contact,
                                        reports.authorMailTitle(found, target.targetType(),
                                                target.targetId()))));
            }
        }
        return contacts;
    }

    /**
     * 대상 글마다 글쓴이에게 알린다. 연락처가 없으면 "연락처 없음"으로 적는다(글 자리 안내가 남는다). 같은 사람의 여러 글이면 한 통에 모두 적는다.
     */
    private void notifyAuthors(LegalRequestView view, Map<Reports.TargetKey, Author> contacts,
            String name, @Nullable AdminPrincipal admin, LocalDate today, EventKind sentKind) {
        int sent = 0;
        // 저작권 게시중단의 통보에는 요청서 사본을 붙인다(시행령 제41조, 시행규칙 제14조)
        List<Long> copies = view.basis() == LegalRequestBasis.COPYRIGHT_TAKEDOWN
                ? files.vaultIds(view.id(), Kind.REQUEST)
                : List.of();
        // 같은 사람의 글을 모아 한 통에 적는다
        Collection<List<TargetView>> groups = byAddress(view.targets(), contacts).values();
        int missing = view.targets()
                .size()
                - groups.stream()
                        .mapToInt(List::size)
                        .sum();
        for (List<TargetView> own : groups) {
            ReportTarget.NoticeContact address = contactOf(own.getFirst(), contacts);
            String type = commonType(own);
            mails.legal(address.email(), address.localeTag(), locale -> authorMail(view, name, type, today, locale,
                    !copies.isEmpty(), builder -> ownTargets(builder, own, contacts, locale)), copies);
            sent++;
        }
        if (sent > 0) {
            addEvent(view.id(), sentKind, today, "MAIL", String.valueOf(sent), null, admin);
            if (!copies.isEmpty()) {
                addEvent(view.id(), EventKind.COPY_SENT, today, "MAIL", "request", null, admin);
            }
        }
        if (missing > 0) {
            addEvent(view.id(), EventKind.AUTHOR_NOT_REACHED, today, null, String.valueOf(missing), null, admin);
        }
    }

    /** 받는 사람이 쓴 대상 글을 하나씩 적는다: 받는 사람이 어느 글인지 알 수 있어야 한다. */
    private void ownTargets(MailTemplate.Builder builder, List<TargetView> own, Map<Reports.TargetKey, Author> contacts,
            Locale locale) {
        for (TargetView target : own) {
            Author author = contacts.get(new Reports.TargetKey(target.targetType(), target.targetId()));
            mails.target(builder, target.targetType(), target.targetId(), author == null ? null : author.title(),
                    reports.mailAddress(target.location(), target.targetType(), target.targetId(), locale), locale);
        }
    }

    private MailTemplate authorMail(LegalRequestView view, String name, @Nullable String targetType, LocalDate today,
            Locale locale, boolean copyAttached, Consumer<MailTemplate.Builder> targets) {
        String noun = mails.noun(targetType, locale);
        String key = MAIL + "author." + name + ".";
        MailTemplate.Builder builder = MailTemplate.builder(key + "subject", noun)
                .paragraph(key + "body", mails.siteLabel(locale), view.requester(), noun);
        LegalRequestBasis basis = view.basis();
        if (basis == LegalRequestBasis.COPYRIGHT_TAKEDOWN) {
            takedownFacts(builder, view, locale);
            builder.paragraph(key + "resume", ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS);
            builder.paragraph(key + (copyAttached ? "copy-attached" : "copy"));
            providerFacts(builder, locale);
        } else {
            // 후보자의 이름은 암호화한 연락처에서 푼다. 이미 파기했으면 이 줄을 뺀다(제목과 본문이 후보자의 요청임을 밝힌다)
            String requester = basis == LegalRequestBasis.CANDIDATE
                    ? readContact(view.id(), ContactKind.CANDIDATE).map(PartyContact::name)
                            .orElse(null)
                    : view.requester();
            targets.accept(builder);
            builder.fact(MAIL + "fact.requester", requester)
                    .fact(MAIL + "fact.measure-date", KstTime.formatDate(today, locale));
            // 시정요구의 이의신청서에는 관련 문서번호를 적어야 한다(정보통신에 관한 심의규정 제17조 ① 2호)
            if (basis == LegalRequestBasis.KCSC_CORRECTION) {
                builder.fact(MAIL + "fact.document-no", view.documentNo());
            }
            Deadline objection = authorObjection(view);
            if (objection != null && !"warning".equals(name)) {
                builder.fact(MAIL + "fact.objection-until", KstTime.formatDate(objection.statutory(), locale));
            }
            if (!"warning".equals(name) && basis != LegalRequestBasis.COPYRIGHT_INFO_ORDER) {
                builder.paragraph(key + (CANDIDATE_REMOVED.equals(name) ? "contact" : "objection"), noun);
            }
        }
        builder.paragraph(MAIL + "no-link");
        return builder.build();
    }

    private void takedownFacts(MailTemplate.Builder builder, LegalRequestView view, Locale locale) {
        PartyContact claimant = readContact(view.id(), ContactKind.CLAIMANT).orElse(null);
        if (claimant != null) {
            builder.fact(MAIL + "fact.claimant-name", claimant.name())
                    .fact(MAIL + "fact.claimant-phone", claimant.phone())
                    .fact(MAIL + "fact.claimant-email", claimant.email())
                    .fact(MAIL + "fact.claimant-address", claimant.address());
        }
        builder.fact(MAIL + "fact.work", view.work())
                .fact(MAIL + "fact.locations", locations(view.targets(), locale))
                .fact(MAIL + "fact.stopped-at", KstTime.formatWithZone(view.createdAt(), locale));
    }

    /** 게시물의 위치(별지 제41호·제42호서식의 "위치정보(URL등)"): 받는 사람이 그대로 열 수 있는 전체 주소를 적는다. */
    private String locations(List<TargetView> targets, Locale locale) {
        List<String> places = new ArrayList<>();
        for (TargetView target : targets) {
            places.add(mails.location(reports.mailAddress(target.location(), target.targetType(), target.targetId(),
                    locale), target.targetType(), target.targetId(), locale));
        }
        return String.join(", ", places);
    }

    /** 온라인서비스제공자의 정보(별지 제41호·제42호·제44호서식의 아래 칸): 사이트 이름과 수령인의 연락처. */
    private void providerFacts(MailTemplate.Builder builder, Locale locale) {
        Settings stored = settings.get();
        builder.fact(MAIL + "fact.provider-name", mails.siteLabel(locale));
        if (stored != null) {
            builder.fact(MAIL + "fact.provider-phone", blankToNull(stored.get(CopyrightSettings.AGENT_PHONE)))
                    .fact(MAIL + "fact.provider-email", blankToNull(stored.get(CopyrightSettings.AGENT_EMAIL)))
                    .fact(MAIL + "fact.provider-address", blankToNull(stored.get(CopyrightSettings.AGENT_ADDRESS)));
        }
    }

    // ---- 조회 ----

    /**
     * 요청 목록(새로 받은 순). 사건 목록과 함께 접수된 요청은 비어 있다.
     */
    public PageResponse<LegalRequestView> list(@Nullable Status status, PageRequestParams page) {
        String where = status == null ? "" : " WHERE status = :status";
        JdbcClient.StatementSpec query = jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.legal_request" + where
                + " ORDER BY received_on DESC, id DESC LIMIT :limit OFFSET :offset")
                .param("limit", page.size())
                .param("offset", (long) (page.page() - 1) * page.size());
        JdbcClient.StatementSpec count = jdbcClient.sql("SELECT count(*) FROM kasl.legal_request" + where);
        if (status != null) {
            query = query.param("status", status.name());
            count = count.param("status", status.name());
        }
        List<LegalRequestView> views = new ArrayList<>();
        for (Row row : query.query(LegalRequests::row)
                .list()) {
            views.add(view(row, targetsOf(row.id()), List.of(), List.of()));
        }
        return PageResponse.of(views, page, count.query(Long.class)
                .single());
    }

    /**
     * 요청 하나(대상, 사건, 기한, 할 수 있는 일).
     *
     * @throws NotFoundException
     *             없을 때
     */
    public LegalRequestView get(long id) {
        return find(id).orElseThrow(NotFoundException::new);
    }

    private Optional<LegalRequestView> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.legal_request WHERE id = :id")
                .param("id", id)
                .query(LegalRequests::row)
                .optional()
                .map(row -> view(row, targetsOf(id), siblingsOf(row), eventsOf(id)));
    }

    private LegalRequestView load(long id) {
        return get(id);
    }

    /** 같은 접수의 다른 요청. */
    private List<SiblingView> siblingsOf(Row row) {
        List<SiblingView> siblings = jdbcClient.sql("""
                SELECT r.id, r.status, r.stage, r.stage_on
                  FROM kasl.legal_request r
                 WHERE r.intake_no = :intakeNo AND r.id <> :id
                 ORDER BY r.id
                """)
                .param("intakeNo", row.intakeNo())
                .param("id", row.id())
                .query((result, rowNumber) -> {
                    String stage = result.getString("stage");
                    return new SiblingView(result.getLong("id"), List.of(), Status.valueOf(result
                            .getString("status")), stage == null ? null : Stage.valueOf(stage), nullableDate(result,
                                    "stage_on"));
                })
                .list();
        if (siblings.isEmpty()) {
            return siblings;
        }
        Map<Long, List<TargetView>> targets = targetsOf(siblings.stream()
                .map(SiblingView::id)
                .toList());
        return siblings.stream()
                .map(sibling -> sibling.with(targets.getOrDefault(sibling.id(), List.of())))
                .toList();
    }

    private LegalRequestView view(Row row, List<TargetView> targets, List<SiblingView> siblings,
            List<EventView> events) {
        boolean blocked = targets.stream()
                .anyMatch(target -> "BLOCKED".equals(target.reportStatus()));
        // 끝난 게시중단은 되돌리거나 지운 뒤라 나눌 것이 없다. 다른 근거는 끝난 뒤에도 가린 글이 남아 철회를 적을 수 있다(긴급차단 확정 등)
        boolean splittable = targets.size() > 1 && (row.status() == Status.OPEN || (blocked && row
                .basis() != LegalRequestBasis.COPYRIGHT_TAKEDOWN));
        LegalRequestView partial = new LegalRequestView(row.id(), row.intakeNo(), row.basis(), row.measure(),
                row.requester(), row
                        .receivedOn(),
                row.dueOn(), row.documentNo(), row.detail(), row.work(), row.comply(),
                row
                        .complyReason(),
                row.notifyAuthor(), row.notifyReason(), row.opinion(), row.status(), row
                        .stage(),
                waitingUntil(row, events), row.resultReportedOn(), row.createdByName(), row.createdAt(),
                row.closedAt(), blocked, hasContact(row.id(), ContactKind.CLAIMANT), hasContact(row.id(),
                        ContactKind.RESUME_REQUESTER),
                hasContact(row.id(), ContactKind.CANDIDATE),
                row.retentionHoldReason(), row.retentionHoldReviewOn(), files.list(row.id()), targets, siblings, events,
                List.of(), List.of(), List.of(), splittable, row.version());
        List<LegalAction> actions = actionsOf(partial);
        return partial.with(deadlinesOf(partial), actions, actions.contains(LegalAction.OBJECTION_RESULT)
                ? ObjectionResult.allowedFor(row.basis())
                : List.of());
    }

    private List<TargetView> targetsOf(long requestId) {
        return targetsOf(List.of(requestId)).getOrDefault(requestId, List.of());
    }

    /** 요청마다 대상 글. 대상 글이 없는 요청은 들어 있지 않다. */
    private Map<Long, List<TargetView>> targetsOf(List<Long> requestIds) {
        Map<Long, List<TargetView>> targets = new HashMap<>();
        jdbcClient.sql("""
                SELECT t.request_id, t.id, t.target_type, t.target_id, t.report_id, t.location, t.author_member_id,
                       r.status
                  FROM kasl.legal_request_target t
                  LEFT JOIN kasl.report r ON r.id = t.report_id
                 WHERE t.request_id IN (:ids) ORDER BY t.id
                """)
                .param("ids", requestIds)
                .query(result -> {
                    targets.computeIfAbsent(result.getLong("request_id"), ignored -> new ArrayList<>())
                            .add(new TargetView(result.getLong("id"), result.getString("target_type"), result.getLong(
                                    "target_id"), nullableLong(result, "report_id"), result.getString("location"),
                                    nullableLong(result, "author_member_id") != null, result.getString("status"),
                                    null, null));
                });
        return targets;
    }

    /**
     * 대상 글의 제목을 채운 요청: 관리자가 어느 글이 다시 공개되고 어느 글이 계속 가려지는지 제목으로 알아본다. 제목을 숨기는 규칙은 신고 처리 화면과
     * 같다({@link Reports#shownTitle}).
     */
    public LegalRequestView shown(LegalRequestView view) {
        return view.withTargets(titled(view.targets()), view.siblings()
                .stream()
                .map(sibling -> sibling.with(titled(sibling.targets())))
                .toList());
    }

    private List<TargetView> titled(List<TargetView> targets) {
        return targets.stream()
                .map(target -> {
                    Reports.ShownTitle title = reports.shownTitle(target.targetType(), target.targetId());
                    return new TargetView(target.id(), target.targetType(), target.targetId(), target.reportId(),
                            target.location(), target.memberAuthor(), target.reportStatus(), title.title(), title
                                    .hidden());
                })
                .toList();
    }

    private List<EventView> eventsOf(long requestId) {
        return jdbcClient.sql("""
                SELECT id, kind, occurred_on, channel, result, note, created_by_name, created_at
                  FROM kasl.legal_request_event WHERE request_id = :id ORDER BY id
                """)
                .param("id", requestId)
                .query((result, rowNumber) -> new EventView(result.getLong("id"), EventKind.valueOf(result.getString(
                        "kind")), result.getDate("occurred_on")
                                .toLocalDate(),
                        result.getString("channel"), result.getString("result"), result
                                .getString("note"),
                        result.getString("created_by_name"), result.getTimestamp(
                                "created_at")
                                .toInstant()))
                .list();
    }

    // ---- 기한 ----

    /**
     * 게시자의 이의신청을 기다리는 마지막 날 (공직선거법 제82조의4 ⑥).
     */
    private LocalDate objectionEnd(LocalDate measured) {
        return deadlines.of(measured, ComplianceDefaults.ELECTION_OBJECTION_DAYS)
                .statutory();
    }

    /**
     * 게시자의 재개 요청을 기다리는 마지막 날 (저작권법 시행령 제42조 ①).
     */
    private LocalDate resumeWindowEnd(LocalDate noticed) {
        return deadlines.of(noticed, ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS)
                .statutory();
    }

    /**
     * 지금 단계의 날. 남의 권리를 기다리는 두 단계의 날은 지금의 휴일 표로 다시 센다: 기다리는 동안 말일이 임시공휴일이 되면 기간은 그다음 날 끝난다(민법 제161조). 적어 둔 날을 그대로 쓰면 화면의
     * 법정 기한과 자동으로 처리하는 날이 달라진다. 그 밖의 단계의 날은 휴일에 따라 바뀌지 않는다.
     */
    private @Nullable LocalDate waitingUntil(Row row, List<EventView> events) {
        if (row.stage() == Stage.WAITING_OBJECTION) {
            if (row.objectionRestart()) {
                // 복원한 뒤 앱이 열리기를 기다린다: 기한은 매시 작업이 정한다
                return null;
            }
            LocalDate from = row.objectionFrom();
            return objectionEnd(from == null ? KstTime.toDate(row.createdAt()) : from);
        }
        if (row.stage() == Stage.RESUME_WINDOW) {
            // 목록은 사건을 읽지 않는다: 매시 작업이 맞춰 둔 날을 쓴다
            return events.stream()
                    .filter(event -> event.kind() == EventKind.NOTICE_DONE)
                    .map(EventView::occurredOn)
                    .reduce((first, second) -> second)
                    .map(this::resumeWindowEnd)
                    .orElse(row.stageOn());
        }
        return row.stageOn();
    }

    /**
     * 기다리는 기간이 지났는지. 휴일이 바뀌어 적어 둔 날이 달라졌으면 맞춰 적는다.
     */
    private boolean waitOver(LegalRequestView view, LocalDate today) {
        LocalDate until = view.stageOn();
        if (until == null) {
            return false;
        }
        jdbcClient.sql("""
                UPDATE kasl.legal_request SET stage_on = :until WHERE id = :id AND stage_on IS DISTINCT FROM :until
                """)
                .param("until", Date.valueOf(until))
                .param("id", view.id())
                .update();
        return until.isBefore(today);
    }

    private @Nullable Deadline authorObjection(LegalRequestView view) {
        LocalDate measured = KstTime.toDate(view.createdAt());
        return switch (view.basis()) {
            case ELECTION -> deadlines.of(measured, ComplianceDefaults.ELECTION_OBJECTION_DAYS);
            // 이용자의 기산점을 법이 정하지 않아 사이트가 받은 날부터 센다
            case KCSC_CORRECTION -> deadlines.of(view.receivedOn(), ComplianceDefaults.CORRECTION_OBJECTION_DAYS);
            case COPYRIGHT_EMERGENCY -> deadlines.of(measured, ComplianceDefaults.COPYRIGHT_EMERGENCY_OBJECTION_DAYS);
            default -> null;
        };
    }

    private List<DeadlineView> deadlinesOf(LegalRequestView view) {
        List<DeadlineView> list = new ArrayList<>();
        LocalDate received = view.receivedOn();
        LegalMeasure measure = view.measure();
        LocalDate dueOn = view.dueOn();
        if (dueOn != null) {
            list.add(new DeadlineView(DeadlineKind.REQUEST_DUE, dueOn, deadlines.extend(dueOn), false, false));
        }
        boolean reported = view.resultReportedOn() != null;
        switch (view.basis()) {
            case ELECTION -> list.add(deadline(DeadlineKind.SITE_OBJECTION, deadlines.of(received,
                    ComplianceDefaults.ELECTION_OBJECTION_DAYS), view.has(EventKind.SITE_OBJECTION), false));
            case KCSC_CORRECTION -> {
                list.add(new DeadlineView(DeadlineKind.RESULT_REPORT, KstTime.toDate(view.createdAt()), KstTime
                        .toDate(view.createdAt()), reported, true));
                list.add(deadline(DeadlineKind.SITE_OBJECTION, deadlines.of(received,
                        ComplianceDefaults.CORRECTION_OBJECTION_DAYS), view.has(EventKind.SITE_OBJECTION), false));
            }
            case COPYRIGHT_ORDER -> list.add(deadline(DeadlineKind.RESULT_REPORT, deadlines.of(received,
                    measure == LegalMeasure.SUSPEND_ACCOUNT
                            ? ComplianceDefaults.COPYRIGHT_ACCOUNT_ORDER_REPORT_DAYS
                            : measure == LegalMeasure.SUSPEND_BOARD
                                    ? ComplianceDefaults.COPYRIGHT_BOARD_ORDER_REPORT_DAYS
                                    : ComplianceDefaults.COPYRIGHT_ORDER_REPORT_DAYS),
                    reported, false));
            case COPYRIGHT_RECOMMENDATION -> list.add(deadline(DeadlineKind.RESULT_REPORT, deadlines.of(received,
                    measure == LegalMeasure.SUSPEND_ACCOUNT
                            ? ComplianceDefaults.COPYRIGHT_ACCOUNT_RECOMMENDATION_REPORT_DAYS
                            : ComplianceDefaults.COPYRIGHT_RECOMMENDATION_REPORT_DAYS),
                    reported, false));
            case COPYRIGHT_INFO_ORDER -> list.add(deadline(DeadlineKind.INFO_SUBMIT, deadlines.of(received,
                    ComplianceDefaults.COPYRIGHT_INFO_ORDER_DAYS), reported, false));
            case COPYRIGHT_TAKEDOWN -> takedownDeadlines(view, list);
            default -> {
                // 그 밖의 근거는 요청서·명령서의 기한(due_on)만 있다
            }
        }
        Deadline objection = authorObjection(view);
        if (objection != null) {
            list.add(deadline(DeadlineKind.AUTHOR_OBJECTION, objection, view.has(EventKind.AUTHOR_OBJECTION), false));
        }
        if (view.stage() == Stage.SUSPENSION_PENDING) {
            LocalDate created = KstTime.toDate(view.createdAt());
            list.add(new DeadlineView(DeadlineKind.SUSPENSION_NOTICE, created, created, false, true));
        }
        return list;
    }

    /**
     * 재개예정일로 고를 수 있는 날. 재개를 요구받은 날의 7일 이후부터 14일까지이고(저작권법 시행령 제43조 ②), 권리주장자에게 먼저 알려야 하므로 내일부터다.
     *
     * @param from
     *            처음
     * @param to
     *            끝. {@code null}이면 끝이 없다: 법이 정한 날 가운데 고를 수 있는 날이 남지 않았다. 지난 기한은 되돌릴 수 없고 게시자의 글을 계속 막아 둘 근거도 없으므로, 내일부터
     *            어느 날이든 받고 화면이 저장하기 전에 경고한다
     */
    private record ResumeDates(LocalDate from, @Nullable LocalDate to) {

        static ResumeDates selectable(LocalDate requested, LocalDate today) {
            LocalDate tomorrow = today.plusDays(1);
            LocalDate last = statutoryTo(requested);
            if (last.isBefore(tomorrow)) {
                return new ResumeDates(tomorrow, null);
            }
            LocalDate first = statutoryFrom(requested);
            return new ResumeDates(first.isBefore(tomorrow) ? tomorrow : first, last);
        }

        static LocalDate statutoryFrom(LocalDate requested) {
            return requested.plusDays(ComplianceDefaults.COPYRIGHT_RESUME_DATE_MIN_DAYS);
        }

        static LocalDate statutoryTo(LocalDate requested) {
            return requested.plusDays(ComplianceDefaults.COPYRIGHT_RESUME_DATE_MAX_DAYS);
        }

        boolean contains(LocalDate day) {
            return !day.isBefore(from) && (to == null || !day.isAfter(to));
        }
    }

    private void takedownDeadlines(LegalRequestView view, List<DeadlineView> list) {
        LocalDate stopped = KstTime.toDate(view.createdAt());
        LocalDate noticed = view.lastDate(EventKind.NOTICE_DONE);
        list.add(deadline(DeadlineKind.TAKEDOWN_NOTICE, deadlines.of(stopped,
                ComplianceDefaults.COPYRIGHT_TAKEDOWN_NOTICE_DAYS), noticed != null, false));
        if (noticed != null) {
            list.add(deadline(DeadlineKind.RESUME_REQUEST, deadlines.of(noticed,
                    ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS),
                    view.has(EventKind.RESUME_REQUESTED) && view
                            .stage() != Stage.RESUME_WINDOW,
                    false));
        }
        LocalDate requested = view.lastDate(EventKind.RESUME_REQUESTED);
        if (requested != null) {
            // 거절한 뒤 기간 안에 다시 요청할 수 있다: 마지막 요청 뒤에 판단했는지로 본다
            boolean decided = view.lastResumeDecided();
            list.add(deadline(DeadlineKind.RESUME_DECISION, deadlines.of(requested,
                    ComplianceDefaults.COPYRIGHT_RESUME_DECISION_DAYS), decided, false));
            resumeDates(requested, decided, list);
        }
    }

    /** 판단하기 전에는 지금 고를 수 있는 날을, 판단한 뒤에는 법이 정한 기간을 보인다. */
    private void resumeDates(LocalDate requested, boolean decided, List<DeadlineView> list) {
        LocalDate first = ResumeDates.statutoryFrom(requested);
        LocalDate last = ResumeDates.statutoryTo(requested);
        if (decided) {
            list.add(new DeadlineView(DeadlineKind.RESUME_DATE_RANGE, first, last, true, false));
            return;
        }
        ResumeDates dates = ResumeDates.selectable(requested, KstTime.today(clock));
        LocalDate from = dates.from();
        LocalDate to = dates.to();
        if (to == null) {
            list.add(new DeadlineView(DeadlineKind.RESUME_DATE_PASSED, first, last, false, false));
            list.add(new DeadlineView(DeadlineKind.RESUME_DATE_FROM, from, from, false, false));
        } else {
            list.add(new DeadlineView(DeadlineKind.RESUME_DATE_RANGE, from, to, false, false));
        }
    }

    private static DeadlineView deadline(DeadlineKind kind, Deadline deadline, boolean done, boolean immediate) {
        return new DeadlineView(kind, deadline.recommended(), deadline.statutory(), done, immediate);
    }

    // ---- 할 수 있는 일 ----

    private static List<LegalAction> actionsOf(LegalRequestView view) {
        LegalRequestBasis basis = view.basis();
        boolean blocked = view.blocked();
        boolean suspensionScheduled = view.suspensionScheduled();
        if (view.status() == Status.CLOSED) {
            // 끝난 요청이라도 가린 글이 남았거나(긴급차단 확정 등) 예약 정지가 있으면 철회를 적고 풀 수 있다(철회 기록으로만 푼다)
            return (blocked && basis != LegalRequestBasis.COPYRIGHT_TAKEDOWN) || suspensionScheduled
                    ? List.of(LegalAction.NOTE, LegalAction.WITHDRAWN)
                    : List.of();
        }
        EnumSet<LegalAction> actions = EnumSet.of(LegalAction.NOTE, LegalAction.AUTHOR_NOTIFIED);
        Stage stage = view.stage();
        if (basis == LegalRequestBasis.ELECTION || basis == LegalRequestBasis.KCSC_CORRECTION) {
            actions.add(LegalAction.SITE_OBJECTION);
            if (view.has(EventKind.SITE_OBJECTION) || view.has(EventKind.AUTHOR_OBJECTION)) {
                actions.add(LegalAction.OBJECTION_RESULT);
            }
        }
        if (basis == LegalRequestBasis.ELECTION || basis == LegalRequestBasis.KCSC_CORRECTION
                || basis == LegalRequestBasis.COPYRIGHT_EMERGENCY || basis == LegalRequestBasis.KCC_ORDER) {
            actions.add(LegalAction.AUTHOR_OBJECTION);
        }
        if (blocked || suspensionScheduled) {
            // 저작권 게시중단도 어느 단계에서든 철회를 받는다: 중단은 권리주장자의 요구를 근거로만 하므로(저작권법 제103조 ①·②) 그 요구를 거두면 가려 둘 근거가 없다
            actions.add(LegalAction.WITHDRAWN);
        }
        if (stage == Stage.SUSPENSION_PENDING) {
            // 비회원 글, 탈퇴한 회원, 회원 모듈이 없는 사이트 등 정지할 계정이 없으면 그 사유를 적고 이 단계를 벗어난다
            actions.add(LegalAction.NOT_SUSPENDED);
        }
        if (basis == LegalRequestBasis.COPYRIGHT_EMERGENCY) {
            actions.add(LegalAction.RELEASE_ORDER);
            actions.add(LegalAction.CONFIRMED);
        }
        boolean electionWaiting = stage == Stage.WAITING_OBJECTION || stage == Stage.OBJECTED;
        boolean takedownDisposable = stage == Stage.AWAITING_DISPOSITION || stage == Stage.KEPT
                || stage == Stage.SUIT;
        if (blocked && !electionWaiting && (basis != LegalRequestBasis.COPYRIGHT_TAKEDOWN || takedownDisposable)) {
            actions.add(LegalAction.REMOVE);
        }
        if (basis == LegalRequestBasis.COPYRIGHT_TAKEDOWN && (stage == Stage.SUIT || stage == Stage.KEPT)) {
            actions.add(LegalAction.RESTORE);
        }
        if ((basis == LegalRequestBasis.COPYRIGHT_ORDER || basis == LegalRequestBasis.COPYRIGHT_RECOMMENDATION
                || basis == LegalRequestBasis.KCSC_CORRECTION || basis == LegalRequestBasis.COPYRIGHT_INFO_ORDER)
                && view.resultReportedOn() == null) {
            actions.add(LegalAction.RESULT_REPORTED);
        }
        if (view.measure() == LegalMeasure.WARNING) {
            actions.add(LegalAction.WARNING_DELIVERED);
        }
        if (view.measure() == LegalMeasure.SUSPEND_BOARD) {
            actions.add(LegalAction.BOARD_NOTICE_POSTED);
        }
        if (basis == LegalRequestBasis.COPYRIGHT_TAKEDOWN) {
            takedownActions(stage, actions);
        }
        if (stage == null && !blocked) {
            // 가린 글이 남아 있으면 마치지 않는다: 철회(되돌림)나 삭제로 끝낸다. 취급 제한(RESTRICTED)도 철회될 때까지 연다
            actions.add(LegalAction.CLOSE);
        }
        return List.copyOf(actions);
    }

    private static void takedownActions(@Nullable Stage stage, EnumSet<LegalAction> actions) {
        if (stage == Stage.NOTICE_PENDING) {
            actions.add(LegalAction.CLAIMANT_NOTIFIED);
            actions.add(LegalAction.COPY_SENT);
            actions.add(LegalAction.NOTICE_DONE);
        }
        if (stage == Stage.RESUME_WINDOW || stage == Stage.AWAITING_DISPOSITION) {
            // 법에 재개 요구의 횟수 제한이 없다. 30일 안에 받은 것인지는 받은 날로 본다(기간이 지난 뒤에 적는 경우가 있다)
            actions.add(LegalAction.RESUME_REQUESTED);
        }
        if (stage == Stage.RESUME_DECISION) {
            actions.add(LegalAction.RESUME_DECISION);
        }
        if (stage == Stage.RESUME_SCHEDULED) {
            actions.add(LegalAction.SUIT_FILED);
            actions.add(LegalAction.COPY_SENT);
            actions.add(LegalAction.CLAIMANT_NOTIFIED);
        }
        if (stage == Stage.AWAITING_DISPOSITION || stage == Stage.KEPT || stage == Stage.SUIT) {
            actions.add(LegalAction.KEEP);
        }
    }

    // ---- 사건 ----

    /**
     * 요청에 일을 적는다(이의신청과 결과, 철회, 해제 명령, 확정 통지, 삭제, 결과 통보, 통보, 재개 요청·판단, 소송 제기 통보, 유지, 마침 등). 일에 따라 글을 지우거나 되돌리고 메일을 보낸다.
     *
     * @throws ConflictException
     *             지금 단계에서 할 수 없는 일이거나 다른 관리자가 먼저 바꿨을 때
     * @throws InvalidInputException
     *             그 일에 필요한 값이 없거나 맞지 않을 때
     */
    public LegalRequestView act(long id, LegalActionRequest request, AdminPrincipal admin) {
        LocalDate today = KstTime.today(clock);
        LocalDate on = request.on() == null ? today : request.on();
        if (on.isAfter(today)) {
            throw InvalidInputException.of("on", "kasl.legal-request.error.on");
        }
        Instant now = clock.instant();
        // 결과 통보는 문서마다 한 번이라 같은 접수의 다른 요청에도 적힌다
        boolean alsoSiblings = request.action() == LegalAction.RESULT_REPORTED || (request
                .action() == LegalAction.CLAIMANT_NOTIFIED && Boolean.TRUE.equals(request.alsoSiblings()));
        transaction.executeWithoutResult(status -> {
            if (alsoSiblings) {
                lockIntake(id);
            } else {
                lock(id);
            }
            LegalRequestView view = get(id);
            if (view.version() != request.version()) {
                throw new ConflictException();
            }
            if (!view.actions()
                    .contains(request.action())) {
                throw new ConflictException("kasl.legal-request.error.action");
            }
            apply(view, request, on, today, now, admin);
            raiseVersion(id);
        });
        return get(id);
    }

    private void apply(LegalRequestView view, LegalActionRequest request, LocalDate on, LocalDate today,
            Instant now, AdminPrincipal admin) {
        long id = view.id();
        String note = blankToNull(request.note());
        switch (request.action()) {
            case NOTE -> addEvent(id, EventKind.NOTE, on, null, null, requireText(note, "note"), admin);
            case AUTHOR_NOTIFIED -> addEvent(id, EventKind.AUTHOR_NOTIFIED, on, requireText(request.channel(),
                    "channel"), null, note, admin);
            case SITE_OBJECTION -> {
                addEvent(id, EventKind.SITE_OBJECTION, on, null, null, note, admin);
                objected(view);
            }
            case AUTHOR_OBJECTION -> {
                addEvent(id, EventKind.AUTHOR_OBJECTION, on, requireText(request.channel(), "channel"), null, note,
                        admin);
                objected(view);
            }
            case OBJECTION_RESULT -> objectionResult(view, request, on, now, admin);
            case WITHDRAWN -> {
                Reopened reopened = restoreTargets(view, admin, now);
                cancelSuspension(view);
                addEvent(id, EventKind.WITHDRAWN, on, null, null, note, admin);
                notifyReopened(view, reopened, today, admin);
                close(id, now);
            }
            case NOT_SUSPENDED -> {
                addEvent(id, EventKind.NOT_SUSPENDED, on, null, null, requireText(note, "note"), admin);
                setStage(id, null, null);
            }
            case RELEASE_ORDER -> {
                // 해제 명령을 받으면 즉시 해제한다(저작권법 시행령 제72조의7 ③)
                Reopened reopened = restoreTargets(view, admin, now);
                addEvent(id, EventKind.RELEASE_ORDER, on, null, null, note, admin);
                notifyReopened(view, reopened, today, admin);
                close(id, now);
            }
            case CONFIRMED -> {
                // 접속차단 확정 통지: 제133조의2 ① 3호의 접속차단으로 남긴다(제133조의4 ⑥)
                addEvent(id, EventKind.CONFIRMED, on, null, null, note, admin);
                close(id, now);
            }
            case REMOVE -> {
                removeTargets(view, admin, now);
                addEvent(id, EventKind.REMOVED, on, null, null, note, admin);
                close(id, now);
            }
            case RESTORE -> {
                Reopened reopened = restoreTargets(view, admin, now);
                addEvent(id, EventKind.RESTORED, on, null, null, requireText(note, "note"), admin);
                notifyReopened(view, reopened, today, admin);
                close(id, now);
            }
            case RESULT_REPORTED -> resultReported(view, request, on, note, today, admin);
            case WARNING_DELIVERED -> addEvent(id, EventKind.WARNING_DELIVERED, on, requireText(request.channel(),
                    "channel"), null, note, admin);
            case BOARD_NOTICE_POSTED -> addEvent(id, EventKind.BOARD_NOTICE_POSTED, on, null, null, note, admin);
            case CLAIMANT_NOTIFIED -> claimantNotified(view, request, on, note, admin);
            case COPY_SENT -> addEvent(id, EventKind.COPY_SENT, on, requireText(request.channel(), "channel"), null,
                    note, admin);
            case NOTICE_DONE -> noticeDone(view, on, note, admin);
            case RESUME_REQUESTED -> resumeRequested(view, request, on, note, today, now, admin);
            case RESUME_DECISION -> resumeDecision(view, request, on, today, admin);
            case SUIT_FILED -> suitFiled(view, request, on, note, admin);
            case KEEP -> keep(view, request, today, admin);
            case CLOSE -> {
                addEvent(id, EventKind.CLOSED, on, null, null, note, admin);
                close(id, now);
            }
        }
        auditLog.record(AuditEntry.builder(auditAction(request.action()))
                .target(SUBJECT_TYPE, id)
                .detail("basis", view.basis()
                        .name())
                .detail("action", request.action()
                        .name())
                .detail("on", on.toString())
                .detail("result", request.result())
                .detail("requestedTargets", request.action() == LegalAction.RESUME_REQUESTED
                        ? request.targetIds()
                        : null)
                .build());
    }

    /**
     * 권리주장자에게 메일이 아닌 방법으로 알린 일을 적는다. 요청서 한 장으로 접수되어 나뉜 요청에는 한 번에 알리므로, 고르면 중단 통보를 기다리는 다른 요청에도 같은 일을 적는다.
     */
    private void claimantNotified(LegalRequestView view, LegalActionRequest request, LocalDate on,
            @Nullable String note, AdminPrincipal admin) {
        String channel = requireText(request.channel(), "channel");
        addEvent(view.id(), EventKind.CLAIMANT_NOTIFIED, on, channel, null, note, admin);
        if (!Boolean.TRUE.equals(request.alsoSiblings())) {
            return;
        }
        if (view.stage() != Stage.NOTICE_PENDING) {
            // 재개예정일의 통보는 요청마다 다르다: 함께 적을 수 있는 것은 중단 통보뿐이다
            throw new ConflictException("kasl.legal-request.error.action");
        }
        for (SiblingView sibling : view.siblings()) {
            if (sibling.status() != Status.OPEN || sibling.stage() != Stage.NOTICE_PENDING) {
                continue;
            }
            addEvent(sibling.id(), EventKind.CLAIMANT_NOTIFIED, on, channel, null, note, admin);
            raiseVersion(sibling.id());
            recordedWith(view, sibling, LegalAction.CLAIMANT_NOTIFIED, on);
        }
    }

    /** 같은 접수의 다른 요청에 함께 적은 일의 감사 로그. */
    private void recordedWith(LegalRequestView view, SiblingView sibling, LegalAction action, LocalDate on) {
        auditLog.record(AuditEntry.builder(auditAction(action))
                .target(SUBJECT_TYPE, sibling.id())
                .detail("basis", view.basis()
                        .name())
                .detail("action", action.name())
                .detail("on", on.toString())
                .detail("recordedWith", view.id())
                .build());
    }

    /** 철회된 계정 정지 요청의 예약 정지를 거둔다(아직 시작하지 않았으면 걸지 않고, 정지했으면 푼다). */
    private void cancelSuspension(LegalRequestView view) {
        ReportParticipants participants = reports.participants();
        if (view.measure() == LegalMeasure.SUSPEND_ACCOUNT && participants != null) {
            participants.cancelScheduledSuspension(SUSPENSION_SOURCE, view.id());
        }
    }

    private static LegalRequestAuditAction auditAction(LegalAction action) {
        return switch (action) {
            case NOTICE_DONE, CLAIMANT_NOTIFIED, COPY_SENT -> LegalRequestAuditAction.COPYRIGHT_NOTICE;
            case RESUME_REQUESTED -> LegalRequestAuditAction.COPYRIGHT_RESUME_REQUEST;
            case RESUME_DECISION -> LegalRequestAuditAction.COPYRIGHT_RESUME_DECISION;
            case SUIT_FILED -> LegalRequestAuditAction.COPYRIGHT_SUIT;
            default -> LegalRequestAuditAction.EVENT;
        };
    }

    private void objected(LegalRequestView view) {
        if (view.stage() == Stage.WAITING_OBJECTION) {
            // 이의신청 기록이 있으면 결과를 적을 때까지 가려 둔다(규칙 제45조의3 ④)
            setStage(view.id(), Stage.OBJECTED, null);
        }
    }

    private void objectionResult(LegalRequestView view, LegalActionRequest request, LocalDate on, Instant now,
            AdminPrincipal admin) {
        ObjectionResult result = request.objectionResult();
        if (result == null || !view.objectionResults()
                .contains(result)) {
            throw InvalidInputException.of("objectionResult", "kasl.legal-request.error.objection-result");
        }
        long id = view.id();
        addEvent(id, EventKind.OBJECTION_RESULT, on, null, result.name(), blankToNull(request.note()), admin);
        if (result == ObjectionResult.WITHDRAWN || result == ObjectionResult.ACCEPTED) {
            notifyReopened(view, restoreTargets(view, admin, now), KstTime.today(clock), admin);
            close(id, now);
            return;
        }
        if (view.basis() == LegalRequestBasis.ELECTION) {
            if (view.measure() == LegalMeasure.DELETE) {
                removeTargets(view, admin, now);
                close(id, now);
            } else {
                // 취급 제한은 철회될 때까지 가려 둔다. 점검 알림은 두지 않는다
                setStage(id, Stage.RESTRICTED, null);
            }
        }
    }

    /**
     * 조치 결과를 통보한 날을 적는다. 결과는 명령서·권고서·시정요구서 한 장에 한 번 통보하므로(저작권법 시행령 제72조의5·제72조의6 ③, 심의규정 제16조 ②) 그 문서에서 나눈 요청에도 같은 날을
     * 적는다: 통보를 두 번 하라고 재촉하지 않고, 나눈 요청을 마쳐도 통보할 일이 사라지지 않는다.
     *
     * <p>
     * 정보 제공서는 내고 나서 그 작성자에게 메일로 알리므로(시행령 제44조의4 ④) 저절로 적지 않는다. 나눈 요청의 글도 같은 정보 제공서에 넣었다고 고른 때만 함께 적고 그 작성자에게도 알린다.
     */
    private void resultReported(LegalRequestView view, LegalActionRequest request, LocalDate on,
            @Nullable String note, LocalDate today, AdminPrincipal admin) {
        boolean infoOrder = view.basis() == LegalRequestBasis.COPYRIGHT_INFO_ORDER;
        markReported(view, on, note, today, admin);
        if (infoOrder && !Boolean.TRUE.equals(request.alsoSiblings())) {
            return;
        }
        for (SiblingView sibling : view.siblings()) {
            LegalRequestView other = load(sibling.id());
            if (other.resultReportedOn() != null || (infoOrder && other.status() != Status.OPEN)) {
                continue;
            }
            markReported(other, on, note, today, admin);
            raiseVersion(other.id());
            recordedWith(view, sibling, LegalAction.RESULT_REPORTED, on);
        }
    }

    private void markReported(LegalRequestView view, LocalDate on, @Nullable String note, LocalDate today,
            AdminPrincipal admin) {
        long id = view.id();
        jdbcClient.sql("UPDATE kasl.legal_request SET result_reported_on = :on WHERE id = :id")
                .param("on", Date.valueOf(on))
                .param("id", id)
                .update();
        addEvent(id, EventKind.RESULT_REPORTED, on, null, null, note, admin);
        if (view.basis() == LegalRequestBasis.COPYRIGHT_INFO_ORDER) {
            // 정보 제공서를 낸 뒤 지체 없이 복제·전송자에게 알린다(시행령 제44조의4 ④)
            notifyAuthors(load(id), authorContacts(view), LegalRequestBasis.COPYRIGHT_INFO_ORDER.name(), admin, today,
                    EventKind.AUTHOR_NOTIFIED);
        }
    }

    private void noticeDone(LegalRequestView view, LocalDate on, @Nullable String note, AdminPrincipal admin) {
        if (on.isBefore(KstTime.toDate(view.createdAt()))) {
            throw InvalidInputException.of("on", "kasl.legal-request.error.on-before");
        }
        LocalDate notified = view.latestDate(EventKind.AUTHOR_NOTIFIED);
        if (notified != null && on.isBefore(notified)) {
            // 30일은 게시자가 통보를 받은 날부터 센다(시행령 제42조 ①): 알리기 전의 날이면 기간이 줄어든다
            throw InvalidInputException.of("on", "kasl.legal-request.error.notice-before-notified", KstTime
                    .formatDate(notified, Locale.KOREAN));
        }
        addEvent(view.id(), EventKind.NOTICE_DONE, on, null, null, note, admin);
        // 통보받은 날부터 30일 안에 재개를 요청할 수 있다(시행령 제42조 ①): 법정 기한이 지날 때까지 기다린다
        setStage(view.id(), Stage.RESUME_WINDOW, resumeWindowEnd(on));
    }

    private void resumeRequested(LegalRequestView view, LegalActionRequest request, LocalDate on,
            @Nullable String note, LocalDate today, Instant now, AdminPrincipal admin) {
        PartyContact requester = request.party();
        if (requester == null) {
            throw InvalidInputException.of("party", "kasl.legal-request.error.party");
        }
        LocalDate noticed = view.lastDate(EventKind.NOTICE_DONE);
        if (noticed == null || on.isBefore(noticed) || on.isAfter(resumeWindowEnd(noticed))) {
            throw InvalidInputException.of("on", "kasl.legal-request.error.resume-window");
        }
        if (view.targets()
                .size() > 1) {
            // 재개 요청서에는 위치정보 칸이 있어(별지 제43호서식) 재개 요구는 글 단위로 올 수 있다. 요구하지 않은 글은 새 요청으로 나눠 중단한 채 둔다
            List<Long> requested = chosenTargets(view, request.targetIds(), "kasl.legal-request.error.resume-targets");
            List<Long> rest = view.targets()
                    .stream()
                    .map(TargetView::id)
                    .filter(target -> !requested.contains(target))
                    .toList();
            if (!rest.isEmpty()) {
                splitOff(view, rest, false, today, admin);
            }
        }
        saveContact(view.id(), ContactKind.RESUME_REQUESTER, requester, now);
        addEvent(view.id(), EventKind.RESUME_REQUESTED, on, null, null, note, admin);
        setStage(view.id(), Stage.RESUME_DECISION, deadlines.of(on, ComplianceDefaults.COPYRIGHT_RESUME_DECISION_DAYS)
                .recommended());
    }

    private void resumeDecision(LegalRequestView view, LegalActionRequest request, LocalDate on, LocalDate today,
            AdminPrincipal admin) {
        Boolean accept = request.accept();
        LocalDate requested = view.lastDate(EventKind.RESUME_REQUESTED);
        if (accept == null || requested == null) {
            throw InvalidInputException.of("accept", "kasl.legal-request.error.accept");
        }
        long id = view.id();
        if (accept) {
            LocalDate resumeOn = request.resumeOn();
            ResumeDates dates = ResumeDates.selectable(requested, today);
            if (resumeOn == null || !dates.contains(resumeOn)) {
                String from = KstTime.formatDate(dates.from(), Locale.KOREAN);
                LocalDate to = dates.to();
                throw to == null
                        ? InvalidInputException.of("resumeOn", "kasl.legal-request.error.resume-on-late", from)
                        : InvalidInputException.of("resumeOn", "kasl.legal-request.error.resume-on", from, KstTime
                                .formatDate(to, Locale.KOREAN));
            }
            addEvent(id, EventKind.RESUME_ACCEPTED, on, null, resumeOn.toString(), blankToNull(request.note()), admin);
            setStage(id, Stage.RESUME_SCHEDULED, resumeOn);
            // 권리주장자에게 재개 요구 사실과 재개예정일을 지체 없이 알린다(제103조 ③, 별지 제44호서식)
            readContact(id, ContactKind.CLAIMANT).filter(claimant -> claimant.email() != null)
                    .ifPresent(claimant -> {
                        // 재개 요청서 사본을 붙인다(시행규칙 제16조)
                        List<Long> copies = resumeRequestCopies(view);
                        mails.legal(String.valueOf(claimant.email()), "", locale -> claimantResumeMail(id, locale,
                                resumeOn, !copies.isEmpty()), copies);
                        addEvent(id, EventKind.CLAIMANT_NOTIFIED, today, "MAIL", "resume", null, admin);
                        if (!copies.isEmpty()) {
                            addEvent(id, EventKind.COPY_SENT, today, "MAIL", "resume", null, admin);
                        }
                    });
            return;
        }
        Boolean notify = request.notifyRejection();
        String reason = blankToNull(request.reason());
        if (notify == null) {
            throw InvalidInputException.of("notifyRejection", "kasl.legal-request.error.notify");
        }
        if (reason == null) {
            throw InvalidInputException.of("reason", "kasl.legal-request.error.notify-reason");
        }
        addEvent(id, EventKind.RESUME_REJECTED, on, notify ? "notify" : "no-notify", null, reason, admin);
        if (notify) {
            readContact(id, ContactKind.RESUME_REQUESTER).filter(party -> party.email() != null)
                    .ifPresent(party -> mails.legal(String.valueOf(party.email()), "", locale -> MailTemplate
                            .builder(MAIL + "resume-rejected.subject")
                            .paragraph(MAIL + "resume-rejected.body", mails.siteLabel(locale))
                            .fact(MAIL + "fact.reason", reason)
                            .paragraph(MAIL + "no-link")
                            .build()));
        }
        LocalDate noticed = view.lastDate(EventKind.NOTICE_DONE);
        LocalDate until = noticed == null ? null : resumeWindowEnd(noticed);
        if (until != null && !until.isBefore(today)) {
            // 30일이 남아 있으면 다시 요청할 수 있다(시행령 제42조 ①): 그 사이에는 삭제하지 않는다
            setStage(id, Stage.RESUME_WINDOW, until);
            return;
        }
        // 중단은 그대로다. 그 뒤는 삭제하거나 분쟁 중이면 유지를 고른다
        setStage(id, Stage.AWAITING_DISPOSITION, null);
    }

    /**
     * 권리주장자에게 붙여 보낼 재개 요청서: 마지막으로 거절한 뒤에 받은 것만. 거절한 요청의 요청서는 재개의 근거가 아니라 보내지 않는다(재개 요청자의 개인정보가 들어 있다).
     */
    private List<Long> resumeRequestCopies(LegalRequestView view) {
        Instant rejectedAt = null;
        for (EventView event : view.events()) {
            if (event.kind() == EventKind.RESUME_REJECTED) {
                rejectedAt = event.createdAt();
            }
        }
        return files.vaultIds(view.id(), Kind.RESUME_REQUEST, rejectedAt);
    }

    private MailTemplate claimantResumeMail(long id, Locale locale, LocalDate resumeOn, boolean copyAttached) {
        LegalRequestView view = get(id);
        MailTemplate.Builder builder = MailTemplate.builder(MAIL + "claimant.resume.subject")
                .paragraph(MAIL + "claimant.resume.body", mails.siteLabel(locale));
        readContact(id, ContactKind.RESUME_REQUESTER).ifPresent(party -> builder.fact(MAIL + "fact.resume-name",
                party.name())
                .fact(MAIL + "fact.resume-phone", party.phone()));
        builder.fact(MAIL + "fact.work", view.work())
                .fact(MAIL + "fact.locations", locations(view.targets(), locale))
                .fact(MAIL + "fact.resume-on", KstTime.formatDate(resumeOn, locale))
                .paragraph(MAIL + (copyAttached ? "claimant.resume.copy-attached" : "claimant.resume.copy"))
                .paragraph(MAIL + "claimant.resume.suit");
        providerFacts(builder, locale);
        return builder.paragraph(MAIL + "no-link")
                .build();
    }

    private void suitFiled(LegalRequestView view, LegalActionRequest request, LocalDate on, @Nullable String note,
            AdminPrincipal admin) {
        LocalDate resumeOn = view.stageOn();
        if (resumeOn == null || !on.isBefore(resumeOn)) {
            // 재개예정일 전에 통보한 경우에만 재개하지 않는다(제103조 ③ 단서)
            throw InvalidInputException.of("on", "kasl.legal-request.error.suit-date");
        }
        String court = requireText(request.channel(), "channel");
        String caseNo = requireText(request.result(), "result");
        addEvent(view.id(), EventKind.SUIT_FILED, on, court, caseNo, note, admin);
        setStage(view.id(), Stage.SUIT, null);
    }

    private void keep(LegalRequestView view, LegalActionRequest request, LocalDate today, AdminPrincipal admin) {
        String reason = blankToNull(request.reason());
        if (reason == null) {
            throw InvalidInputException.of("reason", "kasl.legal-request.error.keep-reason");
        }
        LocalDate recheck = request.recheckOn();
        if (recheck == null || !recheck.isAfter(today) || recheck.isAfter(today.plus(KEEP_RECHECK_MAX))) {
            throw InvalidInputException.of("recheckOn", "kasl.legal-request.error.recheck-on");
        }
        addEvent(view.id(), EventKind.KEPT, today, null, recheck.toString(), reason, admin);
        setStage(view.id(), Stage.KEPT, recheck);
    }

    // ---- 글 나누기 ----

    /**
     * 요청의 글 가운데 일부를 새 요청으로 옮긴다. 저작권 게시중단에서 일부 글만 재개를 인정하거나, 기관이 일부 글만 철회하거나, 이의신청이 일부 글만 받아들여지거나, 긴급차단이 일부 글만 해제될 때처럼
     * 글마다 다르게 처리해야 할 때 쓴다. 지금까지의 처리 기록, 연락처, 받은 서류의 연결을 그대로 옮기고, 문서번호와 접수 번호, 단계와 날짜도 같다. 나누는 것만으로는 어느 글도 공개되거나 지워지지 않고
     * 게시자에게 다시 알리지도 않는다. 다시 합치지 않는다.
     *
     * <p>
     * 끝난 요청도 가린 글이 남아 있으면(긴급차단 확정 등) 나눌 수 있다. 계정 정지 요청은 같은 회원의 글을 나누지 않는다: 정지는 글이 아니라 계정에 걸린다.
     *
     * @param targetIds
     *            옮길 글({@link TargetView#id()}). 하나 이상이고, 남는 글도 하나 이상이어야 한다
     * @return 원래 요청. 새 요청은 {@link LegalRequestView#siblings()}에 보인다
     * @throws ConflictException
     *             글이 하나이거나, 가린 글이 남지 않은 끝난 요청이거나, 끝난 저작권 게시중단이거나, 다른 관리자가 먼저 바꿨을 때
     * @throws InvalidInputException
     *             옮길 글이나 남는 글이 없거나, 이 요청의 글이 아니거나, 계정 정지 요청에서 한 회원의 글이 나뉠 때
     */
    public LegalRequestView split(long id, List<Long> targetIds, long version, AdminPrincipal admin) {
        LocalDate today = KstTime.today(clock);
        transaction.executeWithoutResult(status -> {
            lock(id);
            LegalRequestView view = get(id);
            if (view.version() != version) {
                throw new ConflictException();
            }
            if (!view.splittable()) {
                throw new ConflictException("kasl.legal-request.error.action");
            }
            List<Long> moved = chosenTargets(view, targetIds, "kasl.legal-request.error.split-targets");
            if (moved.size() == view.targets()
                    .size()) {
                throw InvalidInputException.of("targetIds", "kasl.legal-request.error.split-targets");
            }
            if (view.measure() == LegalMeasure.SUSPEND_ACCOUNT && separatesAuthor(id, moved)) {
                throw InvalidInputException.of("targetIds", "kasl.legal-request.error.split-suspension-author");
            }
            splitOff(view, moved, true, today, admin);
            raiseVersion(id);
        });
        return get(id);
    }

    /** 한 회원의 글이 옮길 글과 남는 글로 나뉘는지. */
    private boolean separatesAuthor(long id, List<Long> moved) {
        return Boolean.TRUE.equals(jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.legal_request_target m
                                 JOIN kasl.legal_request_target k
                                   ON k.request_id = m.request_id AND k.author_member_id = m.author_member_id
                                WHERE m.request_id = :id AND m.id IN (:moved) AND k.id NOT IN (:moved))
                """)
                .param("id", id)
                .param("moved", moved)
                .query((result, rowNumber) -> result.getBoolean(1))
                .single());
    }

    /** 고른 글(겹치지 않게). 하나도 없거나 이 요청의 글이 아닌 것이 있으면 400. */
    private static List<Long> chosenTargets(LegalRequestView view, @Nullable List<Long> targetIds,
            @CompileTimeConstant String errorKey) {
        List<Long> chosen = targetIds == null
                ? List.of()
                : targetIds.stream()
                        .distinct()
                        .toList();
        Set<Long> known = new HashSet<>();
        for (TargetView target : view.targets()) {
            known.add(target.id());
        }
        if (chosen.isEmpty() || !known.containsAll(chosen)) {
            throw InvalidInputException.of("targetIds", errorKey);
        }
        return chosen;
    }

    /**
     * 잠근 요청의 글 일부를 새 요청으로 옮긴다. 원래 요청의 버전은 부른 쪽이 올린다.
     *
     * @param withResumeRequests
     *            재개 요청서도 새 요청이 함께 가리킬지({@link LegalRequestFiles#share})
     */
    private void splitOff(LegalRequestView view, List<Long> moved, boolean withResumeRequests, LocalDate today,
            AdminPrincipal admin) {
        long id = view.id();
        List<TargetView> targets = view.targets()
                .stream()
                .filter(target -> moved.contains(target.id()))
                .toList();
        reports.lockTargets(targets.stream()
                .map(target -> new Reports.TargetKey(target.targetType(), target.targetId()))
                .toList());
        long created = jdbcClient
                .sql("""
                        INSERT INTO kasl.legal_request (intake_no, basis, measure, requester, received_on, due_on, document_no,
                                                        detail, work, comply, comply_reason, notify_author, notify_reason,
                                                        opinion, status, stage, stage_on, objection_from,
                                                        objection_restart, resume_restored, resume_check_on,
                                                        result_reported_on, created_by, created_by_name, created_at,
                                                        closed_at, retention_hold_reason,
                                                        retention_hold_review_on, version)
                        SELECT intake_no, basis, measure, requester, received_on, due_on, document_no, detail, work, comply,
                               comply_reason, notify_author, notify_reason, opinion, status, stage, stage_on,
                               objection_from, objection_restart, resume_restored, resume_check_on, result_reported_on,
                               created_by, created_by_name, created_at, closed_at, retention_hold_reason,
                               retention_hold_review_on, version + 1
                          FROM kasl.legal_request WHERE id = :id
                        RETURNING id
                        """)
                .param("id", id)
                .query(Long.class)
                .single();
        // 그때까지의 일은 옮긴 글에도 있었던 일이다: 원래 시각과 적은 사람 그대로 옮긴다
        jdbcClient.sql("""
                INSERT INTO kasl.legal_request_event (request_id, kind, occurred_on, channel, result, note, created_by,
                                                      created_by_name, created_at)
                SELECT :created, kind, occurred_on, channel, result, note, created_by, created_by_name, created_at
                  FROM kasl.legal_request_event WHERE request_id = :id ORDER BY id
                """)
                .param("created", created)
                .param("id", id)
                .update();
        copyContacts(id, created);
        files.share(id, created, withResumeRequests);
        jdbcClient.sql("""
                UPDATE kasl.legal_request_target SET request_id = :created WHERE request_id = :id AND id IN (:moved)
                """)
                .param("created", created)
                .param("id", id)
                .param("moved", moved)
                .update();
        jdbcClient.sql("""
                UPDATE kasl.report SET legal_request_id = :created
                 WHERE legal_request_id = :id
                   AND id IN (SELECT report_id FROM kasl.legal_request_target WHERE request_id = :created)
                """)
                .param("created", created)
                .param("id", id)
                .update();
        addEvent(id, EventKind.SPLIT, today, null, String.valueOf(created), null, admin);
        addEvent(created, EventKind.SPLIT, today, null, String.valueOf(id), null, admin);
        if (view.suspensionScheduled()) {
            splitSuspension(id, created, today, admin);
        }
        // 최고관리자만 보는 보류가 드러나지 않게 처리 기록에는 적지 않고 감사 로그에만 남긴다
        List<Long> holds = copyRetentionHolds(id, created);
        auditLog.record(AuditEntry.builder(LegalRequestAuditAction.SPLIT)
                .target(SUBJECT_TYPE, id)
                .detail("basis", view.basis()
                        .name())
                .detail("intakeNo", view.intakeNo())
                .detail("newRequest", created)
                .detail("targets", targets.stream()
                        .map(target -> target.targetType() + ":" + target.targetId())
                        .toList())
                .detail("retentionHolds", holds)
                .build());
    }

    /**
     * 예약한 계정 정지는 정지할 회원의 글이 있는 요청을 따라간다: 그 요청이 철회될 때 정지가 풀리고, 다른 요청이 철회될 때는 풀리지 않는다. 예약이 없는 쪽에는 정지가 어느 요청에 있는지 적는다.
     */
    private void splitSuspension(long from, long to, LocalDate today, AdminPrincipal admin) {
        ReportParticipants participants = reports.participants();
        Set<Long> movedMembers = new HashSet<>(jdbcClient.sql("""
                SELECT DISTINCT author_member_id FROM kasl.legal_request_target
                 WHERE request_id = :id AND author_member_id IS NOT NULL
                """)
                .param("id", to)
                .query((result, rowNumber) -> result.getLong(1))
                .list());
        boolean moved = participants != null && !movedMembers.isEmpty() && participants.moveScheduledSuspension(
                SUSPENSION_SOURCE, from, to, movedMembers) > 0;
        long without = moved ? from : to;
        long with = moved ? to : from;
        addEvent(without, EventKind.SUSPENSION_ELSEWHERE, today, null, String.valueOf(with), null, admin);
    }

    /** 연락처를 새 요청의 맥락으로 다시 잠근다: 암호문이 요청 번호에 묶여 있어 행만 복사하면 풀리지 않는다. */
    private void copyContacts(long from, long to) {
        for (ContactKind kind : ContactKind.values()) {
            Optional<Instant> savedAt = jdbcClient.sql("""
                    SELECT created_at FROM kasl.legal_request_contact WHERE request_id = :id AND kind = :kind
                    """)
                    .param("id", from)
                    .param("kind", kind.name())
                    .query((result, rowNumber) -> result.getTimestamp(1)
                            .toInstant())
                    .optional();
            Optional<PartyContact> contact = readContact(from, kind);
            if (savedAt.isPresent() && contact.isPresent()) {
                saveContact(to, kind, contact.get(), savedAt.get());
            }
        }
    }

    /**
     * 원래 요청에 걸린 자동 삭제 보류를 새 요청에도 이어 건다. 옮긴 글과 신고 행이 보류에서 빠지지 않게 한다. 보류를 등록하는 쪽도 요청 행을 먼저 잠그므로({@link #lockForHold}) 나누는
     * 중에 등록된 보류를 놓치지 않는다.
     *
     * <p>
     * 실패하면 나누기를 되돌린다(보류에서 빠진 채 나누지 않는다). 나누는 관리자는 보류를 볼 수 없으므로, 보류에서 난 오류를 그대로 내보내지 않고 나누지 못했다고만 알린다. 원인은 로그에 남긴다.
     *
     * @return 새로 건 보류의 번호
     */
    private List<Long> copyRetentionHolds(long from, long to) {
        RetentionHoldOperations holds = retentionHolds.get();
        if (holds == null) {
            return List.of();
        }
        try {
            return holds.carryOver(RETENTION_TYPE, from, to);
        } catch (RuntimeException e) {
            log.error("기관 요청 {}의 글을 나누면서 자동 삭제 보류를 이어 걸지 못해 나누기를 되돌립니다", from, e);
            throw new ConflictException("kasl.legal-request.error.split-failed");
        }
    }

    /**
     * 자동 삭제 보류를 등록하는 동안 요청 행을 잠근다. 같은 때에 글을 나누면 한쪽이 기다린다: 보류가 먼저면 나누기가 그 보류를 이어 걸고, 나누기가 먼저면 보류는 남은 글의 요청에 걸린다.
     */
    public void lockForHold(long id) {
        jdbcClient.sql("SELECT id FROM kasl.legal_request WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(Long.class)
                .optional();
    }

    // ---- 계정 정지 ----

    /**
     * 계정 정지를 통지하고 예약한다 (저작권법 제133조의2 ②·③, 시행령 제72조의3 ④). 통지 메일에는 계정, 근거의 사실(명령: 경고를 3회 이상 받은 뒤 전송함, 시정권고: 반복해서 전송함,
     * 제133조의3 ① 3호), 명령·권고의 내용, 정지 기간이 들어간다. 시정권고의 7일 전 통지는 법이 정하지 않은 것을 KASL이 명령과 같게 한다. 정지는 통지한 다음 날부터 7일을 센 뒤 그다음 날
     * 0시(한국 시간)에 시작한다. 회원의 메일 주소가 없으면 다른 통지 방법과 날을 적어야 예약된다.
     *
     * @throws ConflictException
     *             계정 정지를 기다리는 요청이 아니거나, 회원 모듈이 예약 정지를 지원하지 않을 때
     * @throws InvalidInputException
     *             정지 기간이 6개월을 넘거나, 대상이 회원의 글이 아니거나, 메일 주소가 없는데 통지 방법을 적지 않았을 때
     */
    public LegalRequestView suspend(long id, LegalSuspensionRequest request, AdminPrincipal admin) {
        ReportParticipants participants = reports.participants();
        if (participants == null || !participants.supportsScheduledSuspension()) {
            throw new ConflictException("kasl.legal-request.error.suspension-unsupported");
        }
        LocalDate today = KstTime.today(clock);
        transaction.executeWithoutResult(status -> {
            lock(id);
            LegalRequestView view = get(id);
            if (view.version() != request.version() || view.stage() != Stage.SUSPENSION_PENDING) {
                throw new ConflictException();
            }
            Long memberId = jdbcClient.sql("""
                    SELECT author_member_id FROM kasl.legal_request_target WHERE request_id = :id AND id = :targetId
                    """)
                    .param("id", id)
                    .param("targetId", request.targetId())
                    .query(Long.class)
                    .optional()
                    .orElse(null);
            if (memberId == null) {
                throw InvalidInputException.of("targetId", "kasl.legal-request.error.suspension-target");
            }
            Optional<ReportTarget.NoticeContact> contact = participants.contact(memberId);
            LocalDate noticedOn = today;
            String channel = "MAIL";
            if (contact.isEmpty()) {
                channel = requireText(request.channel(), "channel");
                LocalDate given = request.noticedOn();
                if (given == null || given.isAfter(today)) {
                    throw InvalidInputException.of("noticedOn", "kasl.legal-request.error.on");
                }
                noticedOn = given;
            }
            LocalDate startDay = suspensionStart(noticedOn);
            LocalDate endDay = startDay.plusDays(request.days());
            if (endDay.isAfter(startDay.plus(ComplianceDefaults.COPYRIGHT_ACCOUNT_SUSPENSION_MAX))) {
                throw InvalidInputException.of("days", "kasl.legal-request.error.suspension-days");
            }
            Instant startsAt = KstTime.startOfDay(startDay);
            Instant endsAt = KstTime.startOfDay(endDay);
            if (contact.isPresent()) {
                ReportTarget.NoticeContact address = contact.get();
                mails.legal(address.email(), address.localeTag(), locale -> {
                    MailTemplate.Builder template = MailTemplate.builder(MAIL + "suspension.subject")
                            .paragraph(MAIL + "suspension.body." + view.basis()
                                    .name(), mails.siteLabel(locale))
                            .fact(MAIL + "fact.account", address.email())
                            .paragraph(MAIL + "suspension.facts." + view.basis()
                                    .name());
                    String orderDetail = view.detail();
                    // 명령·권고의 내용은 선택 칸이다. 적지 않았으면 "아래 내용"을 가리키지 않는다
                    if (orderDetail != null && !orderDetail.isBlank()) {
                        template.paragraph(MAIL + "suspension.see-detail." + view.basis()
                                .name())
                                .fact(MAIL + "fact.order-detail", orderDetail);
                    }
                    return template.fact(MAIL + "fact.suspension-from", KstTime.formatWithZone(startsAt, locale))
                            .fact(MAIL + "fact.suspension-until", KstTime.formatWithZone(endsAt, locale))
                            .paragraph(MAIL + "no-link")
                            .build();
                });
            }
            if (!participants.scheduleSuspension(memberId, startsAt, endsAt, SUSPENSION_SOURCE, id)) {
                throw InvalidInputException.of("targetId", "kasl.legal-request.error.suspension-target");
            }
            addEvent(id, EventKind.SUSPENSION_SCHEDULED, noticedOn, channel, startDay + "~" + endDay, null, admin);
            setStage(id, null, null);
            raiseVersion(id);
            auditLog.record(AuditEntry.builder(LegalRequestAuditAction.SUSPENSION)
                    .target(SUBJECT_TYPE, id)
                    .subjectRef("member:" + memberId)
                    .detail("noticedOn", noticedOn.toString())
                    .detail("channel", channel)
                    .detail("startsAt", startsAt.toString())
                    .detail("endsAt", endsAt.toString())
                    .build());
        });
        return get(id);
    }

    /**
     * 정지를 시작하는 날: 통지한 다음 날부터 7일을 센 뒤 그다음 날(공휴일과 관계없다. 예: 12월 1일 통지 → 12월 9일 0시). 저작권법 제133조의2 ③의 "정지하기 7일 전"에 통지를 받은 날을
     * 넣지 않고 센다(민법 제157조).
     */
    static LocalDate suspensionStart(LocalDate noticedOn) {
        return noticedOn.plusDays(ComplianceDefaults.COPYRIGHT_ACCOUNT_SUSPENSION_NOTICE_DAYS + 1L);
    }

    // ---- 정보 제공 명령과 연락처 ----

    /**
     * 정보 제공 명령(저작권법 제103조의3)에 낼 작성자의 정보 가운데 사이트가 가진 것 (시행령 제44조의2: 성명, 주소, 연락처). 볼 때마다 사유와 함께 감사 로그에 남는다.
     *
     * @throws ConflictException
     *             정보 제공 명령이 아닐 때
     */
    public List<AuthorInfoView> authorInfo(long id, String reason, AdminPrincipal admin) {
        LegalRequestView view = get(id);
        if (view.basis() != LegalRequestBasis.COPYRIGHT_INFO_ORDER) {
            throw new ConflictException();
        }
        ReportParticipants participants = reports.participants();
        List<AuthorInfoView> infos = new ArrayList<>();
        for (TargetView target : view.targets()) {
            ReportTarget found = reports.target(target.targetType());
            if (found == null) {
                continue;
            }
            Long memberId = found.authorMemberId(target.targetId());
            AuthorInfo info = null;
            if (memberId != null && participants != null) {
                info = participants.authorInfo(memberId)
                        .orElse(null);
            }
            if (info == null) {
                ReportTarget.NoticeContact contact = found.authorNoticeContact(target.targetId());
                info = contact == null ? new AuthorInfo(null, null, null) : new AuthorInfo(null, null, contact.email());
            }
            infos.add(new AuthorInfoView(target.targetType(), target.targetId(), info.name(), info.address(), info
                    .contact(), memberId == null ? SUBJECT_TYPE + ":" + id : "member:" + memberId));
        }
        auditLog.recordInNewTransaction(AuditEntry.builder(LegalRequestAuditAction.AUTHOR_INFO)
                .target(SUBJECT_TYPE, id)
                .detail("reason", reason)
                .detail("count", infos.size())
                .detail("viewedBy", admin.id())
                .build());
        return infos;
    }

    /**
     * 권리주장자와 재개 요청자의 연락처, 요청한 후보자의 이름(복호화). 볼 때마다 감사 로그에 남는다.
     */
    public List<ContactView> contacts(long id, AdminPrincipal admin) {
        get(id);
        List<ContactView> views = new ArrayList<>();
        for (ContactKind kind : ContactKind.values()) {
            readContact(id, kind).ifPresent(contact -> views.add(new ContactView(id, kind, contact.name(), contact
                    .phone(), contact.email(), contact.address())));
        }
        auditLog.recordInNewTransaction(AuditEntry.builder(LegalRequestAuditAction.CONTACT_VIEW)
                .target(SUBJECT_TYPE, id)
                .detail("count", views.size())
                .detail("viewedBy", admin.id())
                .build());
        return views;
    }

    private void saveContact(long requestId, ContactKind kind, PartyContact contact, Instant now) {
        String plain = String.join(SEPARATOR, contact.name(), orEmpty(contact.phone()), orEmpty(contact.email()),
                orEmpty(contact.address()));
        jdbcClient.sql("""
                INSERT INTO kasl.legal_request_contact (request_id, kind, sealed, created_at)
                VALUES (:id, :kind, :sealed, :now)
                ON CONFLICT (request_id, kind) DO UPDATE SET sealed = EXCLUDED.sealed, created_at = EXCLUDED.created_at
                """)
                .param("id", requestId)
                .param("kind", kind.name())
                .param("sealed",
                        sealer.seal(ModerationRekeyTargets.LEGAL_REQUEST_CONTACT_COLUMN,
                                contactContext(requestId, kind), plain))
                .param("now", Timestamp.from(now))
                .update();
    }

    private Optional<PartyContact> readContact(long requestId, ContactKind kind) {
        return jdbcClient.sql("SELECT sealed FROM kasl.legal_request_contact WHERE request_id = :id AND kind = :kind")
                .param("id", requestId)
                .param("kind", kind.name())
                .query(String.class)
                .optional()
                .flatMap(sealed -> sealer.open(contactContext(requestId, kind), sealed))
                .map(plain -> {
                    String[] parts = plain.split(SEPARATOR, -1);
                    return new PartyContact(parts[0], part(parts, 1), part(parts, 2), part(parts, 3));
                });
    }

    private boolean hasContact(long requestId, ContactKind kind) {
        return jdbcClient.sql(
                "SELECT count(*) FROM kasl.legal_request_contact WHERE request_id = :id AND kind = :kind")
                .param("id", requestId)
                .param("kind", kind.name())
                .query(Integer.class)
                .single() > 0;
    }

    /** 요청자 연락처 암호문의 맥락(보류 사본이 풀 때도 쓴다). */
    static String contactContext(long requestId, ContactKind kind) {
        return "legal-request-contact:" + requestId + ":" + kind.name();
    }

    private static @Nullable String part(String[] parts, int index) {
        return index < parts.length && !parts[index].isEmpty() ? parts[index] : null;
    }

    private static String orEmpty(@Nullable String value) {
        return value == null ? "" : value.strip();
    }

    // ---- 예약 작업 ----

    /**
     * 매시: 이의신청 기간이 지난 선관위 "삭제" 요청의 글을 지우고, 재개 요청 기간이 지난 저작권 게시중단을 "처리 대기"로 넘기고, 재개예정일이 된 게시중단을 재개하고, 보관 기간이 지난 연락처·서류와
     * 처리 기록을 지운다({@link #purge()}).
     *
     * @return 단계를 넘긴 요청의 수(지운 기록은 세지 않는다)
     */
    public int runScheduled() {
        LocalDate today = KstTime.today(clock);
        int done = 0;
        for (Long id : idsAt(Stage.WAITING_OBJECTION, "objection_restart", today)) {
            done += systemStep(id, Stage.WAITING_OBJECTION, "WAIT_RESTARTED", view -> true,
                    view -> restartObjection(view
                            .id(), today));
        }
        for (Long id : idsAt(Stage.WAITING_OBJECTION, "NOT objection_restart", today)) {
            done += systemStep(id, Stage.WAITING_OBJECTION, null, view -> waitOver(view, today), view -> {
                removeTargets(view, null, clock.instant());
                addEvent(view.id(), EventKind.AUTO_REMOVED, today, null, null, null, null);
                close(view.id(), clock.instant());
            });
        }
        for (Long id : idsAt(Stage.RESUME_WINDOW, "true", today)) {
            done += systemStep(id, Stage.RESUME_WINDOW, null, view -> waitOver(view, today), view -> {
                addEvent(view.id(), EventKind.WINDOW_ENDED, today, null, null, null, null);
                setStage(view.id(), Stage.AWAITING_DISPOSITION, null);
            });
        }
        markResumeCheck(today);
        for (Long id : resumeDue(today)) {
            done += systemStep(id, Stage.RESUME_SCHEDULED, null, view -> true, view -> {
                Reopened reopened = restoreTargets(view, null, clock.instant());
                addEvent(view.id(), EventKind.RESUMED, today, null, null, null, null);
                notifyReopened(view, reopened, today, null);
                close(view.id(), clock.instant());
                auditLog.record(AuditEntry.builder(LegalRequestAuditAction.COPYRIGHT_RESUME)
                        .actor(AuditActor.system(SYSTEM_ACTOR))
                        .target(SUBJECT_TYPE, view.id())
                        .build());
            });
        }
        purge();
        return done;
    }

    /**
     * 복원 뒤: 이의신청을 기다리는 선관위 "삭제" 요청의 기간을 새로 재게 한다. 백업 뒤에 적은 이의신청과 요청 철회는 복원으로 사라지고 다시 적용 기록에도 없다. 옛 기한을 그대로 쓰면 이의신청을 받은
     * 글을 되돌릴 수 없게 지운다. 기간은 앱이 다시 열린 뒤 매시 작업({@link #runScheduled()})이 재기 시작한다. 그동안 글은 가려 둔 채다.
     *
     * @return 표시한 요청의 수
     */
    public int renewObjectionAfterRestore() {
        return jdbcClient.sql("""
                UPDATE kasl.legal_request SET objection_restart = true WHERE status = 'OPEN' AND stage = :stage
                """)
                .param("stage", Stage.WAITING_OBJECTION.name())
                .update();
    }

    /**
     * 복원 뒤: 재개예정일을 기다리는 저작권 게시중단을 표시한다. 백업 뒤에 받은 소송 제기 통보는 복원으로 사라지고 다시 적용 기록에도 없다. 그대로 두면 재개하지 않아야 할 글(저작권법 제103조 ③
     * 단서)이 재개예정일에 저절로 다시 공개된다.
     *
     * <p>
     * 재개예정일은 늦추지 않는다. 법이 그 예정일에 재개하게 하고(제103조 ③ 본문), 예정일은 재개를 요구받은 날부터 14일 안이어야 한다(시행령 제43조 ②). 통보가 없었던 게시중단까지 늦추면 게시자에
     * 대한 의무를 어기고 책임 면제(제103조 ⑤)도 잃는다. 대신 점검 알림과 운영 알림 메일로 통보를 다시 적게 하고, 그날에는 {@link #RESTORED_RESUME_AFTER} 뒤에 재개한다.
     *
     * @return 표시한 요청의 수
     */
    public int markResumesAfterRestore() {
        return jdbcClient.sql("""
                UPDATE kasl.legal_request SET resume_restored = true, resume_check_on = NULL
                 WHERE status = 'OPEN' AND stage = :stage
                """)
                .param("stage", Stage.RESUME_SCHEDULED.name())
                .update();
    }

    /** 복원한 뒤 처음 도는 작업이 그날을 적는다: 재개예정일이 이미 지났으면 이날 안에 재개한다. */
    private void markResumeCheck(LocalDate today) {
        jdbcClient.sql("""
                UPDATE kasl.legal_request SET resume_check_on = :today
                 WHERE status = 'OPEN' AND stage = :stage AND resume_restored AND resume_check_on IS NULL
                """)
                .param("today", Date.valueOf(today))
                .param("stage", Stage.RESUME_SCHEDULED.name())
                .update();
    }

    /**
     * 지금 재개할 게시중단. 복원한 요청은 재개예정일(그날 앱이 닫혀 있었으면 다시 열린 날)의 낮 동안만 기다린다.
     */
    private List<Long> resumeDue(LocalDate today) {
        boolean night = !LocalTime.ofInstant(clock.instant(), KstTime.ZONE)
                .isBefore(RESTORED_RESUME_AFTER);
        if (night) {
            return idsAt(Stage.RESUME_SCHEDULED, "stage_on <= :today", today);
        }
        return idsAt(Stage.RESUME_SCHEDULED, """
                stage_on <= :today AND NOT (resume_restored AND greatest(stage_on, resume_check_on) = :today)
                """, today);
    }

    /**
     * 백업에서 복원해 재개예정일 전에 소송 제기 통보를 확인해야 하는 게시중단의 수와 가장 이른 재개할 날. 점검 알림과 운영 알림 메일({@link ReportDeadlineAlerts})이 쓴다.
     */
    DueCount resumeRestored() {
        return jdbcClient.sql("""
                SELECT count(*), min(greatest(stage_on, coalesce(resume_check_on, :today))) FROM kasl.legal_request
                 WHERE status = 'OPEN' AND stage = :stage AND resume_restored
                """)
                .param("today", Date.valueOf(KstTime.today(clock)))
                .param("stage", Stage.RESUME_SCHEDULED.name())
                .query(DueCount::ofDate)
                .single();
    }

    private void restartObjection(long id, LocalDate today) {
        jdbcClient.sql("""
                UPDATE kasl.legal_request SET objection_restart = false, objection_from = :today, stage_on = :until
                 WHERE id = :id
                """)
                .param("today", Date.valueOf(today))
                .param("until", Date.valueOf(objectionEnd(today)))
                .param("id", id)
                .update();
        addEvent(id, EventKind.WAIT_RESTARTED, today, null, null, null, null);
    }

    private List<Long> idsAt(Stage stage, @CompileTimeConstant String condition, LocalDate today) {
        return jdbcClient.sql("SELECT id FROM kasl.legal_request WHERE status = 'OPEN' AND stage = :stage AND "
                + condition + " ORDER BY id")
                .param("stage", stage.name())
                .param("today", Date.valueOf(today))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private int systemStep(long id, Stage expected, @Nullable String action, Predicate<LegalRequestView> ready,
            Consumer<LegalRequestView> step) {
        Boolean changed = transaction.execute(status -> {
            lock(id);
            LegalRequestView view = get(id);
            if (view.status() != Status.OPEN || view.stage() != expected || !ready.test(view)) {
                return false;
            }
            step.accept(view);
            raiseVersion(id);
            auditLog.record(AuditEntry.builder(LegalRequestAuditAction.EVENT)
                    .actor(AuditActor.system(SYSTEM_ACTOR))
                    .target(SUBJECT_TYPE, id)
                    .detail("basis", view.basis()
                            .name())
                    .detail("stage", expected.name())
                    .detail("action", action)
                    .build());
            return true;
        });
        return Boolean.TRUE.equals(changed) ? 1 : 0;
    }

    /**
     * 보관 기간이 지난 기록을 지운다. 끝난 요청만, 끝난 때부터 센다. 분쟁·소송으로 붙잡아 둔 요청은 지우지 않는다. 연락처·서류의 기간이 없는 좁은 테스트 구성에서는 연락처와 서류를 지우지 않는다. 자동
     * 삭제 보류(종류 {@link #RETENTION_TYPE})가 걸린 요청도 아래 두 가지를 모두 지우지 않고 건수를 로그에 남긴다. 보류가 끝나면 다음 실행이 지운다.
     * <ul>
     * <li>요청자 연락처와 요청서 사본: 연락처 행과 서류의 연결을 지우고, 대상 글을 쓴 회원의 번호를 비운다(끝난 요청에서는 쓰는 곳이 없다). 다른 요청이 가리키지 않는 보관본은 암호를
     * 파기한다({@link LegalRequestFiles#destroyAll}).
     * <li>처리 경과 기록: 요청 행을 지운다(대상·사건·연락처·서류가 함께 지워진다).
     * </ul>
     *
     * <p>
     * 백업에서 복원한 뒤에는 사라진 보류를 관리자가 다시 설정할 때까지 며칠 동안 아무것도 지우지 않는다({@link RestoredHoldGrace}).
     *
     * @return 연락처·서류를 지운 요청과 요청 행을 지운 요청의 수를 더한 값
     */
    public int purge() {
        if (holdGrace.pausesPurge()) {
            return 0;
        }
        int purged = 0;
        Instant now = clock.instant();
        Set<Long> held = retentionHeldIds();
        Period documents = documentsRetention;
        if (documents != null) {
            List<Long> ids = withoutHeld(expired(documents, now, DOCUMENTS_LEFT), held);
            if (!ids.isEmpty()) {
                transaction.executeWithoutResult(status -> {
                    int destroyed = 0;
                    for (long id : ids) {
                        destroyed += files.destroyAll(id);
                        jdbcClient.sql("DELETE FROM kasl.legal_request_contact WHERE request_id = :id")
                                .param("id", id)
                                .update();
                        jdbcClient.sql(
                                "UPDATE kasl.legal_request_target SET author_member_id = NULL WHERE request_id = :id")
                                .param("id", id)
                                .update();
                    }
                    auditLog.record(AuditEntry.builder(LegalRequestAuditAction.CONTACT_PURGE)
                            .actor(AuditActor.system(SYSTEM_ACTOR))
                            .detail("count", ids.size())
                            .detail("files", destroyed)
                            .build());
                });
                purged += ids.size();
            }
        }
        List<Long> ids = withoutHeld(expired(recordsRetention, now, ""), held);
        if (!ids.isEmpty()) {
            transaction.executeWithoutResult(status -> {
                for (long id : ids) {
                    files.destroyAll(id);
                    jdbcClient.sql("DELETE FROM kasl.legal_request WHERE id = :id")
                            .param("id", id)
                            .update();
                }
                auditLog.record(AuditEntry.builder(LegalRequestAuditAction.RECORD_PURGE)
                        .actor(AuditActor.system(SYSTEM_ACTOR))
                        .detail("count", ids.size())
                        .build());
            });
            purged += ids.size();
        }
        return purged;
    }

    /**
     * 백업에서 복원해 보류가 사라졌을 수 있는 기록: 자동 삭제를 멈춘 기간이 끝나면 연락처·서류나 처리 기록이 지워질, 보류 없는 요청의 수와 보류를 다시 설정할 마지막 날. 점검 알림이 쓴다(운영 알림
     * 메일은 코어가 모든 보류에 하나로 보낸다).
     */
    DueCount holdRestored() {
        LocalDate until = holdGrace.until();
        if (until == null) {
            return new DueCount(0, null);
        }
        Instant end = RestoredHoldGrace.endOf(until);
        Set<Long> ids = new HashSet<>(expired(recordsRetention, end, ""));
        Period documents = documentsRetention;
        if (documents != null) {
            ids.addAll(expired(documents, end, DOCUMENTS_LEFT));
        }
        ids.removeAll(retentionHeldIds());
        return new DueCount(ids.size(), ids.isEmpty() ? null : until);
    }

    /** 끝난 때부터 센 보관 기간이 그 시각까지 지나는 요청. 분쟁·소송으로 붙잡아 둔 요청은 뺀다. */
    private List<Long> expired(Period retention, Instant at, @CompileTimeConstant String condition) {
        return jdbcClient.sql("""
                SELECT r.id FROM kasl.legal_request r
                 WHERE r.status = 'CLOSED' AND r.closed_at IS NOT NULL AND r.retention_hold_review_on IS NULL
                   AND (r.closed_at AT TIME ZONE :zone + CAST(:retention AS interval)) AT TIME ZONE :zone <= :at
                """ + condition + " ORDER BY r.id")
                .param("zone", KstTime.ZONE_ID)
                .param("retention", retention.toString())
                .param("at", Timestamp.from(at))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private static List<Long> withoutHeld(List<Long> expired, Set<Long> held) {
        List<Long> ids = new ArrayList<>();
        for (long id : expired) {
            if (!held.contains(id)) {
                ids.add(id);
            }
        }
        int skipped = expired.size() - ids.size();
        if (skipped > 0) {
            log.info("자동 삭제 보류가 걸린 기관 요청 {}건은 보관 기간이 지나도 지우지 않습니다", skipped);
        }
        return ids;
    }

    /**
     * 자동 삭제 보류가 걸린 기관 요청의 id. 보류는 요청 하나에 직접 건다(회원 보류의 기간은 요청에 미치지 않는다: 요청은 회원이 쓴 것이 아니다).
     */
    private Set<Long> retentionHeldIds() {
        RetentionHoldOperations holds = retentionHolds.get();
        if (holds == null) {
            return Set.of();
        }
        return holds.heldIds(RETENTION_TYPE);
    }

    // ---- 보관 ----

    /**
     * 분쟁·소송이 진행 중이라 보관 기간이 지나도 지우지 않게 붙잡아 둔다. 이유와 1년 안의 다시 확인할 날이 꼭 있다. 그날이 되면 점검 알림
     * {@code legal-request-retention-review}가 뜨고, 다시 붙잡거나 풀 때까지 지우지 않는다. 끝난 요청에도 할 수 있다.
     *
     * @throws InvalidInputException
     *             이유가 없거나 다시 확인할 날이 오늘 이전이거나 1년 넘게 뒤일 때
     */
    public LegalRequestView holdRetention(long id, LegalRetentionHold request, AdminPrincipal admin) {
        String reason = blankToNull(request.reason());
        if (reason == null) {
            throw InvalidInputException.of("reason", "kasl.legal-request.error.hold-reason");
        }
        LocalDate today = KstTime.today(clock);
        LocalDate reviewOn = request.reviewOn();
        if (!reviewOn.isAfter(today) || reviewOn.isAfter(today.plus(KEEP_RECHECK_MAX))) {
            throw InvalidInputException.of("reviewOn", "kasl.legal-request.error.recheck-on");
        }
        transaction.executeWithoutResult(status -> {
            lock(id);
            LegalRequestView view = get(id);
            if (view.version() != request.version()) {
                throw new ConflictException();
            }
            jdbcClient.sql("""
                    UPDATE kasl.legal_request
                       SET retention_hold_reason = :reason, retention_hold_review_on = :reviewOn, version = version + 1
                     WHERE id = :id
                    """)
                    .param("reason", reason)
                    .param("reviewOn", Date.valueOf(reviewOn))
                    .param("id", id)
                    .update();
            addEvent(id, EventKind.RETENTION_HELD, today, null, reviewOn.toString(), reason, admin);
            auditLog.record(AuditEntry.builder(LegalRequestAuditAction.RETENTION_HOLD)
                    .target(SUBJECT_TYPE, id)
                    .detail("hold", true)
                    .detail("reviewOn", reviewOn.toString())
                    .build());
        });
        return get(id);
    }

    /**
     * 붙잡아 둔 것을 푼다. 보관 기간이 이미 지났으면 다음 매시 작업이 지운다.
     *
     * @throws ConflictException
     *             붙잡아 두지 않았거나 다른 관리자가 먼저 바꿨을 때
     */
    public LegalRequestView releaseRetention(long id, long version, AdminPrincipal admin) {
        LocalDate today = KstTime.today(clock);
        transaction.executeWithoutResult(status -> {
            lock(id);
            LegalRequestView view = get(id);
            if (view.version() != version || view.retentionHoldReviewOn() == null) {
                throw new ConflictException();
            }
            jdbcClient.sql("""
                    UPDATE kasl.legal_request
                       SET retention_hold_reason = NULL, retention_hold_review_on = NULL, version = version + 1
                     WHERE id = :id
                    """)
                    .param("id", id)
                    .update();
            addEvent(id, EventKind.RETENTION_RELEASED, today, null, null, null, admin);
            auditLog.record(AuditEntry.builder(LegalRequestAuditAction.RETENTION_HOLD)
                    .target(SUBJECT_TYPE, id)
                    .detail("hold", false)
                    .build());
        });
        return get(id);
    }

    // ---- 서류 ----

    /**
     * 처리 중인 요청에 받은 서류를 더한다(재개 요청서, 늦게 받은 요청서 등). 이미 받은 것과 합쳐 수와 크기를 센다.
     *
     * @throws ConflictException
     *             끝난 요청일 때
     */
    public LegalRequestView addFiles(long id, List<Upload> uploads, AdminPrincipal admin) {
        LegalRequestView before = get(id);
        if (before.status() == Status.CLOSED) {
            throw new ConflictException("kasl.legal-request.error.closed");
        }
        List<LegalRequestFiles.Checked> checked = files.check(id, uploads, admin);
        transaction.executeWithoutResult(status -> {
            lock(id);
            files.store(before.intakeNo(), List.of(id), checked, admin);
            raiseVersion(id);
        });
        return get(id);
    }

    /**
     * 받은 서류의 사본을 법이 정한 상대에게 메일로 보낸다(등록 뒤에 받은 요청서, 재개 판단 뒤에 받은 재개 요청서). 요청서는 대상 글의 작성자에게(시행령 제41조), 재개 요청서는 권리주장자에게(시행령
     * 제43조 ②) 보내고 처리 기록에 "사본 보냄(메일)"을 남긴다. 메일 주소가 없으면 보내지 않으니 다른 방법으로 보내고 "사본 보냄"을 적는다.
     *
     * @throws ConflictException
     *             저작권 게시중단이 아니거나 그 단계가 아니거나 보낼 서류·주소가 없을 때
     */
    public LegalRequestView sendCopy(long id, Kind kind, long version, AdminPrincipal admin) {
        LocalDate today = KstTime.today(clock);
        transaction.executeWithoutResult(status -> {
            lock(id);
            LegalRequestView view = get(id);
            if (view.version() != version) {
                throw new ConflictException();
            }
            if (view.basis() != LegalRequestBasis.COPYRIGHT_TAKEDOWN || !view.actions()
                    .contains(LegalAction.COPY_SENT) || !kind.mailed()) {
                throw new ConflictException("kasl.legal-request.error.action");
            }
            List<Long> copies = kind == Kind.RESUME_REQUEST
                    ? resumeRequestCopies(view)
                    : files.vaultIds(id, kind);
            if (copies.isEmpty()) {
                throw new ConflictException("kasl.legal-request.error.no-copy");
            }
            int sent = 0;
            if (kind == Kind.REQUEST) {
                Set<String> addresses = new HashSet<>();
                for (TargetView target : view.targets()) {
                    ReportTarget found = reports.target(target.targetType());
                    Optional<ReportTarget.NoticeContact> contact = found == null
                            ? Optional.empty()
                            : reports.authorContact(found, target.targetId());
                    if (contact.isPresent() && addresses.add(contact.get()
                            .email())) {
                        mails.legal(contact.get()
                                .email(),
                                contact.get()
                                        .localeTag(),
                                locale -> copyMail("author", view, locale), copies);
                        sent++;
                    }
                }
            } else {
                Optional<PartyContact> claimant = readContact(id, ContactKind.CLAIMANT).filter(party -> party
                        .email() != null);
                if (claimant.isPresent()) {
                    mails.legal(String.valueOf(claimant.get()
                            .email()), "", locale -> copyMail("claimant", view, locale), copies);
                    sent++;
                }
            }
            if (sent == 0) {
                throw new ConflictException("kasl.legal-request.error.no-address");
            }
            addEvent(id, EventKind.COPY_SENT, today, "MAIL", kind == Kind.REQUEST ? "request" : "resume", null,
                    admin);
            raiseVersion(id);
            auditLog.record(AuditEntry.builder(LegalRequestAuditAction.COPYRIGHT_NOTICE)
                    .target(SUBJECT_TYPE, id)
                    .detail("action", "COPY_SENT")
                    .detail("kind", kind.name())
                    .build());
        });
        return get(id);
    }

    private MailTemplate copyMail(String to, LegalRequestView view, Locale locale) {
        MailTemplate.Builder builder = MailTemplate.builder(MAIL + "copy." + to + ".subject")
                .paragraph(MAIL + "copy." + to + ".body", mails.siteLabel(locale))
                .fact(MAIL + "fact.work", view.work())
                .fact(MAIL + "fact.locations", locations(view.targets(), locale));
        providerFacts(builder, locale);
        return builder.paragraph(MAIL + "no-link")
                .build();
    }

    /**
     * 기관 요청 기록 화면이 보이는 보관 기간: 처리 경과 기록의 해 수와 연락처·서류의 달 수. 값은 설정 파일에만 있다.
     */
    public RetentionView retention() {
        Period documents = documentsRetention;
        return new RetentionView(recordsRetention.getYears(), documents == null
                ? null
                : (int) documents.toTotalMonths());
    }

    // ---- 점검 알림 ----

    /**
     * 점검 알림에 쓰는 수.
     */
    public Alerts alerts() {
        LocalDate today = KstTime.today(clock);
        LocalDate soon = today.plusDays(ALERT_DAYS_BEFORE);
        DueCount due = new DueCount(0, null);
        DueCount overdue = new DueCount(0, null);
        DueCount restored = new DueCount(0, null);
        int deleteTomorrow = 0;
        Set<Long> reportIntakes = new HashSet<>();
        for (Long id : jdbcClient.sql("SELECT id FROM kasl.legal_request WHERE status = 'OPEN' ORDER BY id")
                .query((result, rowNumber) -> result.getLong(1))
                .list()) {
            LegalRequestView view = get(id);
            if (view.stage() == Stage.WAITING_OBJECTION && today.equals(view.stageOn())) {
                deleteTomorrow++;
            }
            LocalDate until = view.stageOn();
            if (view.stage() == Stage.WAITING_OBJECTION && until != null && view.has(EventKind.WAIT_RESTARTED)) {
                restored = restored.plus(until);
            }
            // 요청 하나는 남은 일 가운데 권장 처리일이 가장 이른 것으로 한 번 센다
            // 결과 통보는 문서마다 한 번이다: 글을 나눈 요청은 처음 하나만 센다
            boolean reportCounted = view.deadlines()
                    .stream()
                    .anyMatch(deadline -> deadline.kind() == DeadlineKind.RESULT_REPORT && !deadline.done())
                    && !reportIntakes.add(view.intakeNo());
            LocalDate next = view.deadlines()
                    .stream()
                    .filter(deadline -> !deadline.done() && deadline.kind()
                            .siteTask() && !(reportCounted && deadline.kind() == DeadlineKind.RESULT_REPORT))
                    .map(DeadlineView::recommended)
                    .min(Comparator.naturalOrder())
                    .orElse(null);
            if (next != null && next.isBefore(today)) {
                overdue = overdue.plus(next);
            } else if (next != null && !next.isAfter(soon)) {
                due = due.plus(next);
            }
        }
        int objectionWaiting = jdbcClient.sql("""
                SELECT count(*) FROM kasl.legal_request r
                 WHERE r.status = 'OPEN' AND r.stage = 'OBJECTED'
                   AND (SELECT max(e.occurred_on) FROM kasl.legal_request_event e WHERE e.request_id = r.id)
                       <= :before
                """)
                .param("before", Date.valueOf(today.minusDays(OBJECTION_RECHECK_DAYS)))
                .query(Integer.class)
                .single();
        // 재개 판단 단계의 날은 판단의 권장 처리일이다
        DueCount resumeDecision = jdbcClient.sql("""
                SELECT count(*), min(stage_on) FROM kasl.legal_request
                 WHERE status = 'OPEN' AND stage = :stage
                """)
                .param("stage", Stage.RESUME_DECISION.name())
                .query(DueCount::ofDate)
                .single();
        int resumeTomorrow = countStage(Stage.RESUME_SCHEDULED, "stage_on = :tomorrow", today);
        int disposition = countStage(Stage.AWAITING_DISPOSITION, "true", today) + countStage(Stage.KEPT,
                "stage_on <= :today", today);
        int holdReview = jdbcClient
                .sql("SELECT count(*) FROM kasl.legal_request WHERE retention_hold_review_on <= :today")
                .param("today", Date.valueOf(today))
                .query(Integer.class)
                .single();
        return new Alerts(today, due, overdue, deleteTomorrow, restored, objectionWaiting, resumeDecision,
                resumeTomorrow, resumeRestored(),
                disposition,
                agentUnset(), holdReview, holdRestored());
    }

    private int countStage(Stage stage, @CompileTimeConstant String condition, LocalDate today) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.legal_request WHERE status = 'OPEN' AND stage = :stage AND "
                + condition)
                .param("stage", stage.name())
                .param("today", Date.valueOf(today))
                .param("tomorrow", Date.valueOf(today.plusDays(1)))
                .query(Integer.class)
                .single();
    }

    /**
     * 수령인을 공지하지 않았는지: 성명·소속 부서·이메일·전화·주소가 비었거나, 팩스를 고르지 않았거나 고른 쪽의 칸(번호 또는 없는 이유)이 비었을 때 (저작권법 제103조 ④, 시행령 제44조). 사이트
     * 설정의 수령인 폼이 "다 입력함"을 보이는 판정과 같다({@link CopyrightAgentAdmin#unset}).
     */
    public boolean agentUnset() {
        Settings stored = settings.get();
        if (stored == null) {
            return true;
        }
        return CopyrightAgentAdmin.unset(stored);
    }

    /**
     * 공개 페이지 "저작권 보호 안내"의 수령인 정보 (제103조 ④, 시행령 제44조). 설정하지 않은 칸은 {@code null}이다.
     */
    public CopyrightAgentView agent() {
        Settings stored = settings.get();
        if (stored == null) {
            return new CopyrightAgentView(null, null, null, null, null, null, null, false,
                    ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS);
        }
        // 고른 쪽의 칸만 낸다: 번호 있음이면 번호, 팩스 없음이면 그 이유
        CopyrightFaxStatus fax = stored.get(CopyrightSettings.AGENT_FAX_STATUS);
        return new CopyrightAgentView(blankToNull(stored.get(CopyrightSettings.AGENT_NAME)), blankToNull(stored.get(
                CopyrightSettings.AGENT_DEPARTMENT)), blankToNull(stored.get(CopyrightSettings.AGENT_PHONE)),
                fax == CopyrightFaxStatus.NUMBER ? blankToNull(stored.get(CopyrightSettings.AGENT_FAX)) : null,
                fax == CopyrightFaxStatus.NONE
                        ? blankToNull(stored.get(CopyrightSettings.AGENT_FAX_NONE_REASON))
                        : null,
                blankToNull(stored.get(
                        CopyrightSettings.AGENT_EMAIL)),
                blankToNull(stored.get(
                        CopyrightSettings.AGENT_ADDRESS)),
                !agentUnset(), ComplianceDefaults.COPYRIGHT_RESUME_REQUEST_DAYS);
    }

    // ---- 도우미 ----

    /** 막은 글을 모두 지운다. {@code admin}이 {@code null}이면 예약 작업이다. */
    private void removeTargets(LegalRequestView view, @Nullable AdminPrincipal admin, Instant now) {
        finishTargets(view, true, admin, now);
    }

    /** 막은 글을 모두 되돌린다. {@code admin}이 {@code null}이면 예약 작업이다. */
    private Reopened restoreTargets(LegalRequestView view, @Nullable AdminPrincipal admin, Instant now) {
        return finishTargets(view, false, admin, now);
    }

    private Reopened finishTargets(LegalRequestView view, boolean remove, @Nullable AdminPrincipal admin,
            Instant now) {
        reports.lockTargets(view.targets()
                .stream()
                .filter(target -> target.reportId() != null)
                .map(target -> new Reports.TargetKey(target.targetType(), target.targetId()))
                .toList());
        // 관리자가 게시자에게 알리지 않기로 한 요청이면 다시 공개한 것도 알리지 않는다
        boolean notifies = !Boolean.FALSE.equals(view.notifyAuthor());
        List<TargetView> told = new ArrayList<>();
        int missing = 0;
        for (TargetView target : view.targets()) {
            Long reportId = target.reportId();
            if (reportId == null) {
                continue;
            }
            Reports.AuthorMail notice = reports.finishLegalReport(reportId, remove, notifies, admin == null
                    ? null
                    : admin.id(), admin == null ? null : admin.displayName(), now);
            if (notice == Reports.AuthorMail.SENT) {
                told.add(target);
            } else if (notice == Reports.AuthorMail.NO_ADDRESS) {
                missing++;
            }
        }
        return new Reopened(told, missing);
    }

    /**
     * 다시 공개된 글.
     *
     * @param told
     *            게시자에게 알릴 글
     * @param missing
     *            게시자의 주소가 없어 알리지 못하는 글의 수
     */
    private record Reopened(List<TargetView> told, int missing) {
    }

    /**
     * 막았던 글이 다시 공개된 것을 게시자에게 알리고 처리 기록에 남긴다. 같은 사람의 여러 글이면 한 통에 모두 적는다. 어느 요청이 어떻게 끝났는지는 적지 않는다.
     */
    private void notifyReopened(LegalRequestView view, Reopened reopened, LocalDate today,
            @Nullable AdminPrincipal admin) {
        Map<Reports.TargetKey, Author> contacts = authorContacts(view);
        Collection<List<TargetView>> groups = byAddress(reopened.told(), contacts).values();
        for (List<TargetView> own : groups) {
            ReportTarget.NoticeContact address = contactOf(own.getFirst(), contacts);
            String type = commonType(own);
            mails.legal(address.email(), address.localeTag(), locale -> {
                String noun = mails.noun(type, locale);
                MailTemplate.Builder builder = MailTemplate.builder(MAIL + "author.reopened.subject", noun)
                        .paragraph(MAIL + "author.reopened.body", mails.siteLabel(locale), noun);
                ownTargets(builder, own, contacts, locale);
                return builder.fact(MAIL + "fact.reopened-on", KstTime.formatDate(today, locale))
                        .paragraph(MAIL + "no-link")
                        .build();
            });
        }
        if (!groups.isEmpty()) {
            addEvent(view.id(), EventKind.AUTHOR_REOPEN_NOTIFIED, today, "MAIL", String.valueOf(groups.size()), null,
                    admin);
        }
        if (reopened.missing() > 0) {
            addEvent(view.id(), EventKind.AUTHOR_REOPEN_NOT_REACHED, today, null, String.valueOf(reopened.missing()),
                    null, admin);
        }
    }

    /** 알릴 주소가 있는 글을 받는 사람마다 모은다. */
    private static Map<String, List<TargetView>> byAddress(List<TargetView> targets,
            Map<Reports.TargetKey, Author> contacts) {
        Map<String, List<TargetView>> groups = new LinkedHashMap<>();
        for (TargetView target : targets) {
            Author author = contacts.get(new Reports.TargetKey(target.targetType(), target.targetId()));
            if (author != null) {
                groups.computeIfAbsent(author.contact()
                        .email(), ignored -> new ArrayList<>())
                        .add(target);
            }
        }
        return groups;
    }

    private static ReportTarget.NoticeContact contactOf(TargetView target, Map<Reports.TargetKey, Author> contacts) {
        return Objects.requireNonNull(contacts.get(new Reports.TargetKey(target.targetType(), target.targetId())))
                .contact();
    }

    /** 한 통이 가리키는 종류가 하나일 때만 그 종류의 말(댓글)로 부른다. 글과 댓글이 함께 있으면 {@code null}(게시물)이다. */
    private static @Nullable String commonType(List<TargetView> own) {
        boolean oneType = own.stream()
                .map(TargetView::targetType)
                .distinct()
                .count() == 1;
        return oneType
                ? own.getFirst()
                        .targetType()
                : null;
    }

    /** 같은 접수의 요청을 모두 잠근다. 두 관리자가 서로 다른 요청에서 시작해도 엇갈리지 않게 번호 순서로 잠근다. */
    private void lockIntake(long id) {
        List<Long> locked = jdbcClient.sql("""
                SELECT id FROM kasl.legal_request
                 WHERE intake_no = (SELECT intake_no FROM kasl.legal_request WHERE id = :id)
                 ORDER BY id
                   FOR UPDATE
                """)
                .param("id", id)
                .query((result, rowNumber) -> result.getLong("id"))
                .list();
        if (!locked.contains(id)) {
            throw new NotFoundException();
        }
    }

    private void raiseVersion(long id) {
        jdbcClient.sql("UPDATE kasl.legal_request SET version = version + 1 WHERE id = :id")
                .param("id", id)
                .update();
    }

    private void lock(long id) {
        if (jdbcClient.sql("SELECT id FROM kasl.legal_request WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(Long.class)
                .optional()
                .isEmpty()) {
            throw new NotFoundException();
        }
    }

    private void setStage(long id, @Nullable Stage stage, @Nullable LocalDate on) {
        jdbcClient.sql("""
                UPDATE kasl.legal_request
                   SET stage = :stage, stage_on = :on, resume_restored = false, resume_check_on = NULL
                 WHERE id = :id
                """)
                .param("stage", stage == null ? null : stage.name(), Types.VARCHAR)
                .param("on", on == null ? null : Date.valueOf(on), Types.DATE)
                .param("id", id)
                .update();
    }

    private void close(long id, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.legal_request SET status = 'CLOSED', stage = NULL, stage_on = NULL, closed_at = :now
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    private void addEvent(long requestId, EventKind kind, LocalDate on, @Nullable String channel,
            @Nullable String result, @Nullable String note, @Nullable AdminPrincipal admin) {
        jdbcClient.sql("""
                INSERT INTO kasl.legal_request_event (request_id, kind, occurred_on, channel, result, note, created_by,
                                                      created_by_name, created_at)
                VALUES (:id, :kind, :on, :channel, :result, :note, :adminId, :adminName, :now)
                """)
                .param("id", requestId)
                .param("kind", kind.name())
                .param("on", Date.valueOf(on))
                .param("channel", channel, Types.VARCHAR)
                .param("result", result, Types.VARCHAR)
                .param("note", note, Types.VARCHAR)
                .param("adminId", admin == null ? null : admin.id(), Types.BIGINT)
                .param("adminName", admin == null ? null : admin.displayName(), Types.VARCHAR)
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    private static String requireText(@Nullable String value, String field) {
        String text = blankToNull(value);
        if (text == null) {
            throw InvalidInputException.of(field, "kasl.legal-request.error.required");
        }
        return text;
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static @Nullable Long nullableLong(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    private static @Nullable LocalDate nullableDate(ResultSet result, String column) throws SQLException {
        Date value = result.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static @Nullable Boolean nullableBoolean(ResultSet result, String column) throws SQLException {
        boolean value = result.getBoolean(column);
        return result.wasNull() ? null : value;
    }

    private static Row row(ResultSet result, int rowNumber) throws SQLException {
        String opinion = result.getString("opinion");
        String stage = result.getString("stage");
        Timestamp closed = result.getTimestamp("closed_at");
        return new Row(result.getLong("id"), result.getLong("intake_no"),
                LegalRequestBasis.valueOf(result.getString("basis")), LegalMeasure
                        .valueOf(result.getString("measure")),
                result.getString("requester"),
                result.getDate("received_on")
                        .toLocalDate(),
                nullableDate(result, "due_on"), result.getString("document_no"), result
                        .getString("detail"),
                result.getString("work"), nullableBoolean(result, "comply"),
                result.getString("comply_reason"), nullableBoolean(result, "notify_author"), result.getString(
                        "notify_reason"),
                opinion == null ? null : Opinion.valueOf(opinion), Status.valueOf(result
                        .getString("status")),
                stage == null ? null : Stage.valueOf(stage), nullableDate(
                        result, "stage_on"),
                nullableDate(result, "objection_from"), result.getBoolean("objection_restart"),
                nullableDate(result, "result_reported_on"), result
                        .getString("created_by_name"),
                result.getTimestamp("created_at")
                        .toInstant(),
                closed == null ? null : closed.toInstant(),
                result.getString("retention_hold_reason"), nullableDate(result, "retention_hold_review_on"), result
                        .getLong("version"));
    }

    private record Row(long id, long intakeNo, LegalRequestBasis basis, LegalMeasure measure, String requester,
            LocalDate receivedOn,
            @Nullable LocalDate dueOn, @Nullable String documentNo, @Nullable String detail, @Nullable String work,
            @Nullable Boolean comply, @Nullable String complyReason, @Nullable Boolean notifyAuthor,
            @Nullable String notifyReason, @Nullable Opinion opinion, Status status, @Nullable Stage stage,
            @Nullable LocalDate stageOn, @Nullable LocalDate objectionFrom, boolean objectionRestart,
            @Nullable LocalDate resultReportedOn, String createdByName,
            Instant createdAt, @Nullable Instant closedAt, @Nullable String retentionHoldReason,
            @Nullable LocalDate retentionHoldReviewOn, long version) {
    }

    // ---- 값 ----

    /** 요청의 상태. */
    public enum Status {
        /** 처리 중. */
        OPEN,
        /** 끝남. */
        CLOSED
    }

    /** 흐름의 단계. */
    public enum Stage {
        /** 선관위 "삭제" 요청: 게시자의 이의신청 기간 동안 가려 둔다(stage_on: 법정 기한). 지나면 매시 작업이 지운다. */
        WAITING_OBJECTION,
        /** 선관위 요청: 이의신청 기록이 있어 결과를 기다린다. */
        OBJECTED,
        /** 취급의 거부·정지·제한: 철회될 때까지 가려 둔다. */
        RESTRICTED,
        /** 저작권 게시중단: 중단 통보를 마치기 전(stage_on: 통보 기한). */
        NOTICE_PENDING,
        /** 저작권 게시중단: 재개 요청을 기다린다(stage_on: 법정 기한). */
        RESUME_WINDOW,
        /** 저작권 게시중단: 재개 요청을 받아 판단을 기다린다(stage_on: 판단 기한). */
        RESUME_DECISION,
        /** 저작권 게시중단: 재개예정일을 기다린다(stage_on: 재개예정일). */
        RESUME_SCHEDULED,
        /** 저작권 게시중단: 소송 제기 통보를 받아 재개하지 않는다. */
        SUIT,
        /** 저작권 게시중단: 재개 요청이 없거나 불인정이라 삭제할지(기본) 분쟁 중이라 유지할지 정한다. */
        AWAITING_DISPOSITION,
        /** 저작권 게시중단: 분쟁 중이라 유지한다(stage_on: 다시 확인할 날). */
        KEPT,
        /** 계정 정지: 통지하고 예약하기를 기다린다. */
        SUSPENSION_PENDING
    }

    /** 의견제출·의견진술 기회 (정보통신망법 제44조의7 ⑤·시행령 제35조, 방송미디어통신위원회의 설치 및 운영에 관한 법률 제26조 ②). */
    public enum Opinion {
        /** 기회를 받았다. */
        GIVEN,
        /** 받지 않음: 공공의 안전·복리를 위해 긴급. */
        NOT_GIVEN_URGENT,
        /** 받지 않음: 이용자·당사자(연락처)를 알 수 없음. */
        NOT_GIVEN_UNKNOWN,
        /** 받지 않음: 법원의 확정판결 등으로 사실이 객관적으로 증명됨. */
        NOT_GIVEN_PROVEN,
        /** 기회를 포기했다. */
        WAIVED,
        /** 받지 않았고 까닭을 모른다. */
        NOT_GIVEN_OTHER
    }

    /** 이의신청의 결과. */
    public enum ObjectionResult {
        /** 요청 철회(이의신청이 이유 있음, 선관위 규칙 제45조의3 ④). 되돌린다. */
        WITHDRAWN,
        /** 기각. 선관위 "삭제" 요청이면 지운다. */
        DISMISSED,
        /** 각하(기간을 넘긴 이의신청). 선관위 "삭제" 요청이면 지운다. */
        REJECTED,
        /** 시정요구 이의신청이 받아들여짐. 되돌린다. */
        ACCEPTED;

        /**
         * 그 근거의 이의신청에 적을 수 있는 결과. 화면은 응답의 {@code objectionResults}로 이 목록만 보인다. 선관위 요청은 규칙 제45조의3 ④가 정한 각하·철회·기각이다.
         * 시정요구는 심의규정 제17조가 결과의 종류를 정하지 않아 받아들임과 받아들이지 않음 둘로 적는다.
         */
        static List<ObjectionResult> allowedFor(LegalRequestBasis basis) {
            return switch (basis) {
                case ELECTION -> List.of(WITHDRAWN, DISMISSED, REJECTED);
                case KCSC_CORRECTION -> List.of(ACCEPTED, DISMISSED);
                default -> List.of();
            };
        }
    }

    /** 사건의 종류. */
    public enum EventKind {
        /** 게시자에게 알림(메일, 글 자리 안내, 전화 등). */
        AUTHOR_NOTIFIED,
        /** 게시자의 연락처가 없어 메일로 알리지 못함(글 자리 안내만). */
        AUTHOR_NOT_REACHED,
        /** 막았던 글이 다시 공개된 것을 게시자에게 메일로 알림. */
        AUTHOR_REOPEN_NOTIFIED,
        /** 막았던 글이 다시 공개됐지만 게시자의 연락처가 없어 알리지 못함. */
        AUTHOR_REOPEN_NOT_REACHED,
        /** 경고를 전달함. */
        WARNING_DELIVERED,
        /** 사이트가 이의신청을 냄. */
        SITE_OBJECTION,
        /** 게시자가 이의신청했다고 알려 옴. */
        AUTHOR_OBJECTION,
        /** 이의신청의 결과. */
        OBJECTION_RESULT,
        /** 요청 철회. */
        WITHDRAWN,
        /** 긴급차단 해제 명령. */
        RELEASE_ORDER,
        /** 접속차단 확정 통지. */
        CONFIRMED,
        /** 글을 지움. */
        REMOVED,
        /** 글을 되돌림. */
        RESTORED,
        /** 조치 결과를 통보함(정보 제공서를 냄). */
        RESULT_REPORTED,
        /** 게시판 서비스 정지를 게시함. */
        BOARD_NOTICE_POSTED,
        /** 권리주장자에게 통보함. */
        CLAIMANT_NOTIFIED,
        /** 요청서·재개 요청서 사본을 보냄. */
        COPY_SENT,
        /** 중단 통보를 마침. */
        NOTICE_DONE,
        /** 재개 요청을 받음. */
        RESUME_REQUESTED,
        /** 재개를 인정함(결과 칸: 재개예정일). */
        RESUME_ACCEPTED,
        /** 재개를 인정하지 않음. */
        RESUME_REJECTED,
        /** 소송 제기 통보를 받음(경로 칸: 법원, 결과 칸: 사건번호). */
        SUIT_FILED,
        /** 재개함(예약 작업). */
        RESUMED,
        /** 재개 요청 기간이 지남(예약 작업). */
        WINDOW_ENDED,
        /** 분쟁 중이라 유지함(결과 칸: 다시 확인할 날). */
        KEPT,
        /** 이의신청 기간이 지나 지움(예약 작업). */
        AUTO_REMOVED,
        /** 백업에서 복원해 이의신청 기간을 새로 재기 시작함(예약 작업). */
        WAIT_RESTARTED,
        /** 계정 정지를 통지하고 예약함. */
        SUSPENSION_SCHEDULED,
        /** 글을 나누면서 예약한 계정 정지가 다른 요청에 있게 됨(결과 칸: 그 요청의 번호). */
        SUSPENSION_ELSEWHERE,
        /** 정지할 계정이 없어 정지하지 못함(메모: 사유). */
        NOT_SUSPENDED,
        /** 마침. */
        CLOSED,
        /** 메모. */
        NOTE,
        /** 분쟁·소송 중이라 보관 기간이 지나도 지우지 않게 붙잡아 둠(결과 칸: 다시 확인할 날). */
        RETENTION_HELD,
        /** 붙잡아 둔 것을 풂. */
        RETENTION_RELEASED,
        /** 글 일부를 새 요청으로 나눔(결과 칸: 상대 요청의 번호). */
        SPLIT
    }

    /** 관리자가 하는 일. */
    public enum LegalAction {
        NOTE, AUTHOR_NOTIFIED, SITE_OBJECTION, AUTHOR_OBJECTION, OBJECTION_RESULT, WITHDRAWN, RELEASE_ORDER, CONFIRMED, REMOVE, RESTORE, RESULT_REPORTED, WARNING_DELIVERED, BOARD_NOTICE_POSTED, CLAIMANT_NOTIFIED, COPY_SENT, NOTICE_DONE, RESUME_REQUESTED, RESUME_DECISION, SUIT_FILED, KEEP, NOT_SUSPENDED, CLOSE
    }

    /** 기한의 종류. */
    public enum DeadlineKind {
        /** 요청서·명령서의 이행기간. */
        REQUEST_DUE(false),
        /** 사이트의 이의신청 기한. */
        SITE_OBJECTION(false),
        /** 게시자의 이의신청(이의제기) 기한. */
        AUTHOR_OBJECTION(false),
        /** 조치 결과 통보 기한. */
        RESULT_REPORT(true),
        /** 정보 제공서 제출 기한. */
        INFO_SUBMIT(true),
        /** 중단 통보 기한. */
        TAKEDOWN_NOTICE(true),
        /** 재개 요청 기한. */
        RESUME_REQUEST(false),
        /** 재개 판단 기한. */
        RESUME_DECISION(false),
        /** 재개예정일로 고를 수 있는 날(권장 칸: 처음, 법정 칸: 끝). */
        RESUME_DATE_RANGE(false),
        /** 법이 정한 재개예정일의 기간(권장 칸: 처음, 법정 칸: 끝). 판단하기 전에 그 안에서 고를 수 있는 날이 남지 않았을 때만 {@link #RESUME_DATE_RANGE} 대신 준다. */
        RESUME_DATE_PASSED(false),
        /** {@link #RESUME_DATE_PASSED}일 때 재개예정일로 고를 수 있는 가장 이른 날(두 칸이 같다). 끝은 없다. */
        RESUME_DATE_FROM(false),
        /** 계정 정지 통지(지체 없이). */
        SUSPENSION_NOTICE(true);

        private final boolean siteTask;

        DeadlineKind(boolean siteTask) {
            this.siteTask = siteTask;
        }

        /** 사이트가 지킬 기한이라 점검 알림 "기관 요청 기한"에 세는지(재개 판단은 따로 센다). */
        public boolean siteTask() {
            return siteTask;
        }
    }

    /** 연락처의 종류. */
    public enum ContactKind {
        /** 권리주장자. */
        CLAIMANT,
        /** 재개 요청자. */
        RESUME_REQUESTER,
        /** 게시물의 삭제 등을 요청한 후보자(이름만 둔다). */
        CANDIDATE
    }

    /**
     * 대상 글.
     *
     * @param targetType
     *            콘텐츠의 종류
     * @param targetId
     *            글의 id
     */
    public record TargetRef(@NotBlank @Size(max = 50) String targetType, @NotNull Long targetId) {

        String label() {
            return targetType + ":" + targetId;
        }
    }

    /**
     * 권리주장자·재개 요청자의 연락처. 성명(상호)은 꼭 있다.
     */
    public record PartyContact(@NotBlank @Size(max = 100) @Pattern(regexp = "[^\\p{Cntrl}]*") String name,
            @Nullable @Size(max = 30) @Pattern(regexp = "[0-9+() -]*") String phone,
            @Nullable @Email @Size(max = 254) @Pattern(regexp = "[^\\p{Cntrl}]*") String email,
            @Nullable @Size(max = 300) @Pattern(regexp = "[^\\p{Cntrl}]*") String address) {
    }

    /**
     * 요청 등록.
     *
     * @param basis
     *            근거
     * @param measure
     *            요청 내용
     * @param requester
     *            요청한 곳(저작권 게시중단이면 무시한다: 권리주장자는 {@code claimant})
     * @param receivedOn
     *            받은 날
     * @param dueOn
     *            요청서의 이행기간·명령서의 기한(선관위 요청은 꼭)
     * @param documentNo
     *            문서번호(선택)
     * @param detail
     *            요청 내용의 요약(선택, 개인정보를 적지 않는다)
     * @param work
     *            저작물(저작권 게시중단은 꼭)
     * @param comply
     *            따를지(후보자 요청, 보호원 시정권고는 꼭)
     * @param complyReason
     *            그 이유
     * @param notifyAuthor
     *            게시자에게 알릴지(법이 정하지 않은 근거는 꼭)
     * @param notifyReason
     *            그 이유
     * @param opinion
     *            의견제출·의견진술 기회(제44조의7 명령, 시정요구는 꼭)
     * @param targets
     *            대상 글
     * @param claimant
     *            권리주장자(저작권 게시중단은 꼭)
     */
    public record LegalRequestCreate(@NotNull LegalRequestBasis basis, @NotNull LegalMeasure measure,
            @Nullable @Size(max = 100) @Pattern(regexp = "[^\\p{Cntrl}]*") String requester,
            @NotNull LocalDate receivedOn, @Nullable LocalDate dueOn, @Nullable @Size(max = 100) String documentNo,
            @Nullable @Size(max = 2000) String detail, @Nullable @Size(max = 500) String work, @Nullable Boolean comply,
            @Nullable @Size(max = 1000) String complyReason, @Nullable Boolean notifyAuthor,
            @Nullable @Size(max = 1000) String notifyReason, @Nullable Opinion opinion,
            @NotEmpty @Size(max = MAX_TARGETS) List<@Valid TargetRef> targets, @Nullable @Valid PartyContact claimant) {
    }

    /**
     * 요청에 적는 일.
     *
     * @param action
     *            일
     * @param on
     *            그 일이 있은 날(없으면 오늘)
     * @param channel
     *            경로(메일, 전화 등). 소송 제기 통보면 법원
     * @param result
     *            소송 제기 통보의 사건번호
     * @param objectionResult
     *            이의신청의 결과
     * @param note
     *            메모(개인정보를 적지 않는다)
     * @param party
     *            재개 요청자의 연락처
     * @param accept
     *            재개를 인정하는지
     * @param resumeOn
     *            재개예정일
     * @param notifyRejection
     *            불인정을 알릴지
     * @param reason
     *            불인정·유지의 이유
     * @param recheckOn
     *            유지할 때 다시 확인할 날
     * @param targetIds
     *            재개를 요구한 글({@link TargetView#id()}). 재개 요청을 받을 때 대상 글이 둘 이상이면 꼭 적는다. 일부면 나머지 글은 새 요청으로 나뉜다
     * @param alsoSiblings
     *            그 일을 함께 접수된 다른 요청에도 적을지. 권리주장자에게 알린 일(중단 통보를 기다리는 요청)과 정보 제공서를 낸 일(아직 내지 않은 처리 중인 요청. 그 작성자에게도 알린다)에만
     *            쓴다. 다른 근거의 결과 통보는 이 값과 관계없이 함께 적는다
     * @param version
     *            동시 수정을 막는 값
     */
    public record LegalActionRequest(@NotNull LegalAction action, @Nullable LocalDate on,
            @Nullable @Size(max = 50) String channel, @Nullable @Size(max = 200) String result,
            @Nullable ObjectionResult objectionResult, @Nullable @Size(max = 1000) String note,
            @Nullable @Valid PartyContact party, @Nullable Boolean accept, @Nullable LocalDate resumeOn,
            @Nullable Boolean notifyRejection, @Nullable @Size(max = 1000) String reason, @Nullable LocalDate recheckOn,
            @Nullable @Size(max = MAX_TARGETS) List<@NotNull Long> targetIds, @Nullable Boolean alsoSiblings,
            long version) {
    }

    /**
     * 글 나누기.
     *
     * @param targetIds
     *            새 요청으로 옮길 글({@link TargetView#id()})
     * @param version
     *            동시 수정을 막는 값
     */
    public record LegalSplitRequest(@NotNull @Size(max = MAX_TARGETS) List<@NotNull Long> targetIds, long version) {
    }

    /**
     * 등록한 결과. 저작권 게시중단은 게시자마다 요청이 나뉘므로 여럿일 수 있다. 다른 근거는 하나다.
     *
     * @param intakeNo
     *            접수 번호(함께 만든 요청에 같다)
     * @param requests
     *            만든 요청(대상 글을 적은 순)
     */
    public record LegalRequestCreated(long intakeNo, List<LegalRequestView> requests) {

        /** 목록을 바뀌지 않게 복사한다. */
        public LegalRequestCreated {
            requests = List.copyOf(requests);
        }
    }

    /**
     * 계정 정지의 통지와 예약.
     *
     * @param targetId
     *            대상 글의 번호({@link TargetView#id()}): 그 글을 쓴 회원을 정지한다
     * @param days
     *            정지 기간(일). 명령서·권고서의 기간대로 적는다
     * @param channel
     *            메일 주소가 없을 때 통지한 방법
     * @param noticedOn
     *            메일 주소가 없을 때 통지한 날
     * @param version
     *            동시 수정을 막는 값
     */
    public record LegalSuspensionRequest(long targetId, @Min(MIN_SUSPENSION_DAYS) @Max(MAX_SUSPENSION_DAYS) int days,
            @Nullable @Size(max = 50) String channel,
            @Nullable LocalDate noticedOn, long version) {
    }

    /**
     * 보관 기간이 지나도 지우지 않게 붙잡아 둠.
     *
     * @param reason
     *            이유(진행 중인 분쟁·소송)
     * @param reviewOn
     *            다시 확인할 날(1년 안)
     * @param version
     *            동시 수정을 막는 값
     */
    public record LegalRetentionHold(@NotBlank @Size(max = 1000) String reason, @NotNull LocalDate reviewOn,
            long version) {
    }

    /**
     * 근거 하나.
     */
    public record BasisView(LegalRequestBasis basis, List<MeasureView> measures, boolean optional, boolean opinion,
            boolean dueRequired) {
    }

    /**
     * 요청 내용 하나.
     */
    public record MeasureView(LegalMeasure measure, boolean blocks, AuthorNotice authorNotice,
            boolean noticeRecommended) {
    }

    /**
     * 대상 글.
     *
     * @param id
     *            대상 행의 번호
     * @param reportStatus
     *            그 글을 막은 신고 행의 상태(막지 않았으면 {@code null})
     * @param memberAuthor
     *            회원의 글인지
     * @param title
     *            글의 제목. 제목이 없는 콘텐츠(댓글 등), 숨긴 제목, 없어진 글, 목록에서는 {@code null}
     * @param titleHidden
     *            제목을 숨긴 까닭(신고 처리 화면과 같다). 숨기지 않았으면 {@code null}
     */
    public record TargetView(long id, String targetType, long targetId, @Nullable Long reportId,
            @Nullable String location, boolean memberAuthor, @Nullable String reportStatus, @Nullable String title,
            Reports.@Nullable TitleHidden titleHidden) {
    }

    /**
     * 같은 접수의 다른 요청.
     *
     * @param targets
     *            대상 글: 글을 나눈 뒤 어느 글이 계속 가려져 있는지 원래 요청의 화면에서도 알 수 있게 한다
     * @param stageOn
     *            그 단계의 날
     */
    public record SiblingView(long id, List<TargetView> targets, Status status,
            @Nullable Stage stage, @Nullable LocalDate stageOn) {

        /** 목록을 바뀌지 않게 복사한다. */
        public SiblingView {
            targets = List.copyOf(targets);
        }

        SiblingView with(List<TargetView> newTargets) {
            return new SiblingView(id, newTargets, status, stage, stageOn);
        }
    }

    /**
     * 사건.
     */
    public record EventView(long id, EventKind kind, LocalDate occurredOn, @Nullable String channel,
            @Nullable String result, @Nullable String note, @Nullable String createdByName, Instant createdAt) {
    }

    /**
     * 기한.
     *
     * @param recommended
     *            권장 처리일(말일 그대로)
     * @param statutory
     *            법정 기한(말일이 토요일·공휴일이면 다음 날)
     * @param done
     *            마쳤는지
     * @param immediate
     *            "지체 없이"인 기한(날수가 없다)
     */
    public record DeadlineView(DeadlineKind kind, LocalDate recommended, LocalDate statutory, boolean done,
            boolean immediate) {
    }

    /**
     * 요청 하나.
     *
     * @param intakeNo
     *            접수 번호. 등록 한 번에 만든 요청들과, 거기에서 글을 나눠 생긴 요청이 같다
     * @param siblings
     *            같은 접수의 다른 요청. 목록에서는 비어 있다
     * @param actions
     *            지금 할 수 있는 일
     * @param objectionResults
     *            이의신청 결과를 적을 때 고를 수 있는 결과(결과를 적을 수 없는 단계면 비어 있다)
     * @param splittable
     *            글 일부를 새 요청으로 나눌 수 있는지
     */
    public record LegalRequestView(long id, long intakeNo, LegalRequestBasis basis, LegalMeasure measure,
            String requester,
            LocalDate receivedOn, @Nullable LocalDate dueOn, @Nullable String documentNo, @Nullable String detail,
            @Nullable String work, @Nullable Boolean comply, @Nullable String complyReason,
            @Nullable Boolean notifyAuthor, @Nullable String notifyReason, @Nullable Opinion opinion, Status status,
            @Nullable Stage stage, @Nullable LocalDate stageOn, @Nullable LocalDate resultReportedOn,
            String createdByName, Instant createdAt, @Nullable Instant closedAt, boolean blocked, boolean claimant,
            boolean resumeRequester, boolean candidate, @Nullable String retentionHoldReason,
            @Nullable LocalDate retentionHoldReviewOn,
            List<LegalRequestFileView> files, List<TargetView> targets, List<SiblingView> siblings,
            List<EventView> events,
            List<DeadlineView> deadlines,
            List<LegalAction> actions, List<ObjectionResult> objectionResults, boolean splittable, long version)
            implements
                PersonalDataView {

        /** 목록을 바뀌지 않게 복사한다. */
        public LegalRequestView {
            files = List.copyOf(files);
            targets = List.copyOf(targets);
            siblings = List.copyOf(siblings);
            events = List.copyOf(events);
            deadlines = List.copyOf(deadlines);
            actions = List.copyOf(actions);
            objectionResults = List.copyOf(objectionResults);
        }

        LegalRequestView with(List<DeadlineView> newDeadlines, List<LegalAction> newActions,
                List<ObjectionResult> newObjectionResults) {
            return new LegalRequestView(id, intakeNo, basis, measure, requester, receivedOn, dueOn, documentNo, detail,
                    work,
                    comply, complyReason, notifyAuthor, notifyReason, opinion, status, stage, stageOn,
                    resultReportedOn, createdByName, createdAt, closedAt, blocked, claimant, resumeRequester, candidate,
                    retentionHoldReason, retentionHoldReviewOn, files, targets, siblings, events, newDeadlines,
                    newActions,
                    newObjectionResults, splittable, version);
        }

        LegalRequestView withTargets(List<TargetView> newTargets, List<SiblingView> newSiblings) {
            return new LegalRequestView(id, intakeNo, basis, measure, requester, receivedOn, dueOn, documentNo, detail,
                    work, comply, complyReason, notifyAuthor, notifyReason, opinion, status, stage, stageOn,
                    resultReportedOn, createdByName, createdAt, closedAt, blocked, claimant, resumeRequester, candidate,
                    retentionHoldReason, retentionHoldReviewOn, files, newTargets, newSiblings, events, deadlines,
                    actions, objectionResults, splittable, version);
        }

        /** 이 요청으로 예약한 계정 정지가 있는지. 글을 나누면서 정지할 회원의 글이 다른 요청으로 갔거나 철회되었으면 거짓이다. */
        boolean suspensionScheduled() {
            boolean scheduled = false;
            for (EventView event : events) {
                if (event.kind() == EventKind.SUSPENSION_SCHEDULED) {
                    scheduled = true;
                } else if (event.kind() == EventKind.SUSPENSION_ELSEWHERE || event.kind() == EventKind.WITHDRAWN) {
                    scheduled = false;
                }
            }
            return measure == LegalMeasure.SUSPEND_ACCOUNT && scheduled;
        }

        boolean has(EventKind kind) {
            return events.stream()
                    .anyMatch(event -> event.kind() == kind);
        }

        @Nullable
        LocalDate lastDate(EventKind kind) {
            LocalDate last = null;
            for (EventView event : events) {
                if (event.kind() == kind) {
                    last = event.occurredOn();
                }
            }
            return last;
        }

        /** 그 사건이 있은 날 가운데 가장 늦은 날(적은 순서와 다를 수 있다). */
        @Nullable
        LocalDate latestDate(EventKind kind) {
            return events.stream()
                    .filter(event -> event.kind() == kind)
                    .map(EventView::occurredOn)
                    .max(Comparator.naturalOrder())
                    .orElse(null);
        }

        /** 마지막으로 받은 재개 요청을 판단했는지. */
        boolean lastResumeDecided() {
            boolean decided = false;
            for (EventView event : events) {
                if (event.kind() == EventKind.RESUME_REQUESTED) {
                    decided = false;
                } else if (event.kind() == EventKind.RESUME_ACCEPTED || event.kind() == EventKind.RESUME_REJECTED) {
                    decided = true;
                }
            }
            return decided;
        }

        @Override
        public String subjectRef() {
            return SUBJECT_TYPE + ":" + id;
        }
    }

    /**
     * 정보 제공 명령에 낼 작성자의 정보.
     */
    public record AuthorInfoView(String targetType, long targetId, @Nullable String name, @Nullable String address,
            @Nullable String contact, String subjectRef) implements PersonalDataView {
    }

    /**
     * 권리주장자·재개 요청자의 연락처.
     */
    public record ContactView(long requestId, ContactKind kind, String name, @Nullable String phone,
            @Nullable String email, @Nullable String address) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return SUBJECT_TYPE + ":" + requestId;
        }
    }

    /**
     * 공개 페이지의 수령인 정보.
     *
     * @param configured
     *            수령인을 다 적었는지
     * @param resumeRequestDays
     *            중단 통보를 받은 날부터 재개를 요청할 수 있는 날수(시행령 제42조 ①, 안내 문구에 쓴다)
     */
    public record CopyrightAgentView(@Nullable String name, @Nullable String department, @Nullable String phone,
            @Nullable String fax, @Nullable String faxNoneReason, @Nullable String email, @Nullable String address,
            boolean configured, int resumeRequestDays) {
    }

    /**
     * 점검 알림의 수.
     *
     * @param today
     *            센 날(한국 시간)
     * @param due
     *            사이트가 지킬 기한이 3일 안인 요청과 가장 이른 권장 처리일
     * @param overdue
     *            그 기한이 지난 요청과 가장 이른 권장 처리일
     * @param electionDeleteTomorrow
     *            이의신청 기간이 오늘로 끝나 내일 지워질 선관위 요청
     * @param electionRestored
     *            백업에서 복원해 이의신청 기간을 새로 재는 선관위 요청과 가장 이른 기한
     * @param objectionWaiting
     *            이의신청 결과를 7일 넘게 기다리는 선관위 요청
     * @param resumeDecision
     *            재개 판단을 기다리는 게시중단과 가장 이른 권장 처리일
     * @param resumeTomorrow
     *            내일 재개하는 게시중단
     * @param resumeRestored
     *            백업에서 복원해 재개하기 전에 소송 제기 통보를 확인해야 하는 게시중단과 가장 이른 재개할 날
     * @param disposition
     *            삭제할지 유지할지 정할 게시중단(다시 확인할 날이 된 것 포함)
     * @param agentUnset
     *            수령인을 공지하지 않음
     * @param holdReview
     *            붙잡아 둔 요청 가운데 다시 확인할 날이 된 것
     * @param holdRestored
     *            백업에서 복원해 보류를 다시 확인해야 하는 요청과 보류를 다시 설정할 마지막 날
     */
    public record Alerts(LocalDate today, DueCount due, DueCount overdue, int electionDeleteTomorrow,
            DueCount electionRestored,
            int objectionWaiting, DueCount resumeDecision,
            int resumeTomorrow, DueCount resumeRestored, int disposition, boolean agentUnset, int holdReview,
            DueCount holdRestored) {
    }

    /**
     * 기관 요청 기록의 보관 기간.
     *
     * @param recordsYears
     *            처리 경과 기록을 요청이 끝난 뒤 두는 해 수(처리 기록의 기간)
     * @param documentsMonths
     *            요청자 연락처와 요청서 사본을 요청이 끝난 뒤 두는 달 수. 좁은 테스트 구성에서는 {@code null}(지우지 않는다)
     */
    public record RetentionView(int recordsYears, @Nullable Integer documentsMonths) {
    }
}
