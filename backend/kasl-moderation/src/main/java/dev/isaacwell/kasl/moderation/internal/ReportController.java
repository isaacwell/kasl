package dev.isaacwell.kasl.moderation.internal;

import java.time.Duration;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.bind.annotation.ResponseStatus;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportMemberObjectionRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportObjectionRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportObjectionAnswerRequest;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import org.springframework.context.MessageSource;
import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportAgencyRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportOptionsView;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportFormalReceipt;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportFormalRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportFormalView;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportHandleRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportHeldContentView;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportNoticeExtensionRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportOperatorRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportRegistrationView;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportPreviewView;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportReceipt;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportRequest;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportView;
import dev.isaacwell.kasl.moderation.internal.ReportTransfers.ReportTransfersView;
import dev.isaacwell.kasl.moderation.internal.Reports.ReportStatus;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.ReportParticipants;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 신고 API: 누구나 부르는 신고 접수와 정식 신고, {@code reports} 메뉴 권한으로 하는 처리. {@code reports}는 개인정보 처리 메뉴라 조회는 열람 기록이 남고, 정식 신고서 보기와
 * 신고 기록 내려받기는 재인증을 받는다.
 */
@RestController
public class ReportController {

    /** 신고 접수 주소. 로그인 없이 부른다(CSRF, IP별 횟수 제한). */
    public static final String PUBLIC_PATH = ReportLookup.PUBLIC_PATH;

    /** 정식 신고·삭제요청서 접수 주소. 신고 접수 응답의 일회용 값으로 낸다. */
    public static final String FORMAL_PATH = "/api/public/reports/formal";

    /** 종류마다 받는 신고 사유의 주소. */
    public static final String OPTIONS_PATH = "/api/public/reports/options";

    /** 연락처를 받는 신고 화면에 보일 국외 이전 안내의 주소. */
    public static final String TRANSFERS_PATH = "/api/public/reports/overseas-transfers";

    /** 메일의 링크로 게시자의 의견을 제출하는 주소. 로그인 없이 부른다(CSRF, IP별 횟수 제한). */
    public static final String OBJECTION_PATH = "/api/public/report-objections";

    /** 로그인한 회원 게시자가 의견을 제출하는 주소. */
    public static final String MEMBER_OBJECTION_PATH = "/api/member/report-objections";

    /** 신고 처리 주소. */
    public static final String ADMIN_BASE = "/api/admin/reports";

    /** 회원마다 의견을 제출하는 횟수의 제한. */
    private static final RateLimitPolicy MEMBER_OBJECTION_POLICY = RateLimitPolicy.of("report-objection-member", 5,
            Duration.ofMinutes(10));

    private final Reports reports;

    private final ReportRecords records;

    private final ReportTransfers transfers;

    private final ClientIpResolver clientIpResolver;

    private final @Nullable ReportParticipants participants;

    private final ReportTargetSearches targetSearches;

    private final MessageSource messages;

    private final RateLimiter rateLimiter;

    /**
     * @param reports
     *            신고
     * @param records
     *            신고 기록 내려받기
     * @param transfers
     *            신고 화면의 국외 이전 안내
     * @param clientIpResolver
     *            방문자 IP
     * @param participants
     *            로그인한 회원을 아는 곳(회원 모듈). 없으면 {@code null}이고 모든 신고인이 비회원이다
     * @param targetSearches
     *            대신 등록하는 요청의 대상 글 찾기
     * @param messages
     *            글의 상태 이름
     * @param rateLimiter
     *            회원마다 의견을 제출하는 횟수의 제한
     */
    public ReportController(Reports reports, ReportRecords records, ReportTransfers transfers,
            ClientIpResolver clientIpResolver, @Nullable ReportParticipants participants,
            ReportTargetSearches targetSearches, MessageSource messages, RateLimiter rateLimiter) {
        this.reports = reports;
        this.rateLimiter = rateLimiter;
        this.records = records;
        this.transfers = transfers;
        this.clientIpResolver = clientIpResolver;
        this.participants = participants;
        this.targetSearches = targetSearches;
        this.messages = messages;
    }

    @PostMapping(PUBLIC_PATH)
    ResponseEntity<ReportReceipt> report(@Valid @RequestBody ReportRequest body, HttpServletRequest request) {
        Long reporterId = participants == null ? null : participants.currentMemberId(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reports.report(body, reporterId, clientIpResolver.resolve(request)
                        .ip()));
    }

    /** 신고 화면이 표시할 신고 사유. 글의 번호는 받지 않으므로 글이 있는지 드러나지 않는다. */
    @GetMapping(OPTIONS_PATH)
    ReportOptionsView options(@RequestParam String targetType) {
        return reports.options(targetType);
    }

    @PostMapping(FORMAL_PATH)
    ResponseEntity<ReportFormalReceipt> formal(@Valid @RequestBody ReportFormalRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reports.submitFormal(body));
    }

    @GetMapping(TRANSFERS_PATH)
    ReportTransfersView overseasTransfers(Locale locale) {
        return transfers.view(locale);
    }

    @GetMapping(ADMIN_BASE + "/target-types")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @NotPersonalData("기능이 등록한 콘텐츠 종류의 이름뿐이다")
    List<String> targetTypes() {
        return reports.targetTypes();
    }

    /**
     * 처리를 마친 신고 기록의 보관 햇수: 사이트가 고른 처리 기록의 값({@code kasl.legal.records-retention-years})과 불법촬영물등 신고에 적용하는 값 (사전조치의무사업자면
     * 3년 하한). 신고 목록 화면이 기록이 언제 자동으로 파기되는지 알린다.
     */
    @GetMapping(ADMIN_BASE + "/retention")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @NotPersonalData("사이트 구성의 보관 햇수뿐이다")
    ReportRetentionView retention() {
        return new ReportRetentionView(reports.recordRetention()
                .getYears(),
                reports.illegalFilmingRecordRetention()
                        .getYears());
    }

    /**
     * 기관·개인 요청과 법적 요청의 대상 글을 찾는다. 제목·닉네임 같은 말로, 숫자만이면 번호로도 찾는다. 최근 것부터 20개까지다. 등록 화면의 권한(수정)이 있어야 하고, 결과는 개인정보일 수 있어 열람
     * 기록(참조 {@code <종류>:<id>})을 남긴다. 찾은 말은 남기지 않는다.
     *
     * @param type
     *            신고 대상의 종류
     * @param q
     *            찾는 말
     */
    @GetMapping(ADMIN_BASE + "/targets/{type}")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    @PersonalDataMenu(ReportLookup.MENU)
    PageResponse<ReportTargetCandidateView> searchTargets(@PathVariable String type, @RequestParam String q,
            PageRequestParams page) {
        return targetSearches.search(type, q, page)
                .map(found -> ReportTargetCandidateView.of(type, found, messages));
    }

    /** 관리자가 대신 등록하는 요청과 직접 조치의 화면이 알아야 하는 것. */
    @GetMapping(ADMIN_BASE + "/registration")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @NotPersonalData("사이트의 상태와 상한뿐이다")
    ReportRegistrationView registration() {
        return reports.registration();
    }

    @GetMapping(ADMIN_BASE + "/export")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.EXPORT)
    @RequiresReauth
    PersonalDataExport export(@RequestParam(required = false) @Nullable LocalDate from,
            @RequestParam(required = false) @Nullable LocalDate to) {
        return records.export(from, to);
    }

    @PostMapping(ADMIN_BASE + "/agency")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    ResponseEntity<ReportView> agency(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ReportAgencyRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reports.shown(reports.registerAgency(body, admin)));
    }

    /** 신고나 요청 없이 운영자가 직접 하는 조치. 신고 처리 기록에 출처가 "운영자 직접"인 신고로 남는다. */
    @PostMapping(ADMIN_BASE + "/operator")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    ResponseEntity<ReportView> operator(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ReportOperatorRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reports.shown(reports.registerOperator(body, admin)));
    }

    @GetMapping(ADMIN_BASE)
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    PageResponse<ReportView> list(@RequestParam(required = false) @Nullable ReportStatus status,
            @RequestParam(defaultValue = "false") boolean held, @RequestParam(defaultValue = "false") boolean overdue,
            @RequestParam(defaultValue = "false") boolean objection, PageRequestParams page) {
        return reports.shown(reports.list(status, held, overdue, objection, page));
    }

    @GetMapping(ADMIN_BASE + "/{id}")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    ReportView get(@PathVariable long id) {
        return reports.shown(reports.get(id));
    }

    @GetMapping(ADMIN_BASE + "/{id}/formal")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @RequiresReauth
    ReportFormalView formalView(@PathVariable long id) {
        return reports.formal(id);
    }

    /** 삭제가 요청됐지만 신고 처리가 끝날 때까지 잠가 둔 내용과, 댓글이면 그 원본 글의 남겨 둔 내용. 이 화면에서만 나간다. */
    @GetMapping(ADMIN_BASE + "/{id}/held-content")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    ReportHeldContentView heldContent(@PathVariable long id) {
        return reports.heldContent(id);
    }

    /**
     * 신고된 글의 본문 미리보기: 글자만, 이미지·첨부는 이름과 종류만. 미리 볼 수 없는 글이면 404. 접어 둔 미리보기(상세의 {@code targetPreview}가 {@code FOLDED})는
     * [내용 보기]를 눌렀을 때만 부르고, 열면 감사 로그에 남는다. 응답은 저장하지 않는다.
     */
    @GetMapping(ADMIN_BASE + "/{id}/preview")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    ResponseEntity<ReportPreviewView> preview(@PathVariable long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(reports.preview(id));
    }

    /**
     * 신고된 글의 이미지와 같은 이미지(SHA-256)를 쓰는 다른 글. 불법촬영물등으로 확인해 삭제하면 함께 격리되고, 그 밖의 삭제에서는 관리자가 이 목록을 보고 그 글들을 어떻게 할지 고른다.
     */
    @GetMapping(ADMIN_BASE + "/{id}/same-images")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @NotPersonalData("같은 이미지를 쓰는 글의 종류와 번호뿐이다")
    Reports.ReportSameImagesView sameImages(@PathVariable long id) {
        return reports.sameImages(id);
    }

    @PostMapping(ADMIN_BASE + "/{id}/notice-extension")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    ReportView extendNotice(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ReportNoticeExtensionRequest body) {
        return reports.shown(reports.extendNotice(id, body, admin));
    }

    @PostMapping(ADMIN_BASE + "/{id}/handle")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    ReportView handle(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ReportHandleRequest body) {
        return reports.shown(reports.handle(id, body, admin));
    }

    /** 조치를 유지하면서 게시자의 의견에 회신한다. 해제하거나 삭제할 때의 회신은 처리 요청에 함께 싣는다. */
    @PostMapping(ADMIN_BASE + "/{id}/objection-answer")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    ReportView answerObjection(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ReportObjectionAnswerRequest body) {
        return reports.shown(reports.answerObjection(id, body, admin));
    }

    /** 조치를 알린 메일의 링크로 게시자의 의견을 받는다. 회원 게시자이면 그 회원의 로그인도 확인한다. */
    @PostMapping(OBJECTION_PATH)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void objection(@Valid @RequestBody ReportObjectionRequest body, HttpServletRequest request) {
        reports.submitObjection(body.token(), body.body(), participants == null
                ? null
                : participants.currentMemberId(request), LocaleContextHolder.getLocale());
    }

    /** 사이트의 화면에서 로그인한 회원 게시자의 의견을 받는다. 그 회원이 작성한 글이 아니면 없는 글과 같다. */
    @PostMapping(MEMBER_OBJECTION_PATH)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void memberObjection(@Valid @RequestBody ReportMemberObjectionRequest body, HttpServletRequest request) {
        Long memberId = participants == null ? null : participants.currentMemberId(request);
        if (memberId == null) {
            throw new NotFoundException();
        }
        RateLimitResult limit = rateLimiter.hit(MEMBER_OBJECTION_POLICY, Long.toString(memberId));
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        reports.submitObjection(body.targetType(), body.targetId(), body.body(), memberId, LocaleContextHolder
                .getLocale());
    }

    /**
     * 신고 기록의 보관 기간.
     *
     * @param years
     *            처리를 마친 신고 기록을 두는 햇수(사이트가 고른 처리 기록의 값)
     * @param illegalFilmingYears
     *            불법촬영물등 신고에 적용하는 햇수. 사전조치의무사업자면 고른 값이 짧아도 3년이고, 아니면 {@code years}와 같다
     */
    public record ReportRetentionView(int years, int illegalFilmingYears) {
    }

    /**
     * 찾은 대상 글 하나.
     *
     * @param type
     *            신고 대상의 종류
     * @param id
     *            글의 id(요청의 {@code targetId})
     * @param label
     *            글을 알아볼 이름(제목, 닉네임 등). 없으면 빈 문자열
     * @param author
     *            글쓴이. 없으면 {@code null}
     * @param date
     *            작성한 날. 없으면 {@code null}
     * @param status
     *            상태의 이름. 없으면 {@code null}
     * @param detail
     *            그 밖에 함께 보일 것. 없으면 {@code null}
     * @param publicPath
     *            글을 보는 공개 화면의 경로(언어 접두어 없이). 없으면 {@code null}
     */
    public record ReportTargetCandidateView(String type, long id, String label, @Nullable String author,
            @Nullable LocalDate date, @Nullable String status, @Nullable String detail, @Nullable String publicPath)
            implements
                PersonalDataView {

        static ReportTargetCandidateView of(String type, ReportTargetSearches.Found found, MessageSource messages) {
            RetentionHoldCandidate candidate = found.candidate();
            return new ReportTargetCandidateView(type, candidate.id(), candidate.label(), candidate.author(), candidate
                    .date(), candidate.status(messages), candidate.detail(), found.publicPath());
        }

        @Override
        public String subjectRef() {
            return type + ":" + id;
        }
    }
}
