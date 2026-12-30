package dev.isaacwell.kasl.moderation.internal;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.moderation.internal.LegalRequestFiles.FileContent;
import dev.isaacwell.kasl.moderation.internal.LegalRequestFiles.Kind;
import dev.isaacwell.kasl.moderation.internal.LegalRequestFiles.Upload;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.AuthorInfoView;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.BasisView;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.ContactView;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.CopyrightAgentView;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalActionRequest;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalRequestCreate;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalRequestCreated;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalRequestView;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalRetentionHold;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalSplitRequest;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.LegalSuspensionRequest;
import dev.isaacwell.kasl.moderation.internal.LegalRequests.Status;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 기관 등의 게시물 삭제 요청과 저작권 게시중단 API. 신고 처리 메뉴({@code reports})의 권한으로 한다. 작성자 정보와 연락처를 보는 것은 재인증을 받고 감사 로그에 남는다. 수령인 정보는 공개
 * 페이지 "저작권 보호 안내"가 로그인 없이 읽는다.
 */
@RestController
public class LegalRequestController {

    /** 관리 주소. */
    public static final String ADMIN_BASE = "/api/admin/legal-requests";

    /** 공개 페이지 "저작권 보호 안내"의 수령인 정보 주소. */
    public static final String PUBLIC_AGENT = "/api/public/copyright-agent";

    private static final int MAX_REASON = 500;

    /** 보관 기간의 근거 목록 문구(줄마다 한 근거). */
    static final String RETENTION_BASIS = "kasl.legal-request.retention.basis";

    private final LegalRequests requests;

    private final LegalRequestFiles files;

    private final LegalRequestRecords records;

    private final MessageSource messages;

    /**
     * @param requests
     *            기관 등의 요청
     * @param files
     *            받은 서류
     * @param records
     *            처리 기록 내려받기
     * @param messages
     *            보관 기간의 근거 목록 문구
     */
    public LegalRequestController(LegalRequests requests, LegalRequestFiles files, LegalRequestRecords records,
            MessageSource messages) {
        this.requests = requests;
        this.files = files;
        this.records = records;
        this.messages = messages;
    }

    @GetMapping(PUBLIC_AGENT)
    ResponseEntity<CopyrightAgentView> agent() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noCache())
                .body(requests.agent());
    }

    /**
     * 기관 요청 기록의 보관 기간: 처리 경과 기록의 해 수, 연락처·서류의 달 수, 기간을 고를 때 참고한 시효와 기한의 목록. 값은 설정 파일에만 있어 바꾸는 API는 없다. 기관 요청 기록 화면이 기록이
     * 언제 자동으로 파기되는지 알린다.
     */
    @GetMapping(ADMIN_BASE + "/retention")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @NotPersonalData("사이트 구성의 보관 기간과 근거 문구뿐이다")
    LegalRetentionView retention() {
        LegalRequests.RetentionView retention = requests.retention();
        return new LegalRetentionView(retention.recordsYears(), retention.documentsMonths(), messages.getMessage(
                RETENTION_BASIS, null, LocaleContextHolder.getLocale()));
    }

    @GetMapping(ADMIN_BASE + "/bases")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @NotPersonalData("근거와 요청 내용의 목록뿐이다")
    List<BasisView> bases() {
        return requests.bases();
    }

    @GetMapping(ADMIN_BASE)
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @PersonalDataMenu(value = ReportLookup.MENU, auditTarget = LegalRequests.SUBJECT_TYPE)
    PageResponse<LegalRequestView> list(@RequestParam(required = false) @Nullable Status status,
            PageRequestParams page) {
        return requests.list(status, page);
    }

    @PostMapping(ADMIN_BASE)
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    ResponseEntity<LegalRequestCreated> create(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody LegalRequestCreate body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requests.create(body, admin));
    }

    /**
     * 받은 서류와 함께 등록한다(multipart: {@code request}는 JSON, {@code requestDocuments}는 요청서·명령서, {@code attachments}는 소명·본인 확인
     * 자료). 저작권 게시중단이면 작성자에게 보내는 통보에 요청서 사본이 붙는다.
     */
    @PostMapping(path = ADMIN_BASE + "/with-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    ResponseEntity<LegalRequestCreated> createWithFiles(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestPart("request") LegalRequestCreate body,
            @RequestPart(name = "requestDocuments", required = false) @Nullable List<MultipartFile> requestDocuments,
            @RequestPart(name = "attachments", required = false) @Nullable List<MultipartFile> attachments) {
        List<Upload> uploads = new ArrayList<>(uploads(Kind.REQUEST, requestDocuments, admin));
        uploads.addAll(uploads(Kind.ATTACHMENT, attachments, admin));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requests.create(body, uploads, admin));
    }

    /** 처리 기록 내려받기(CSV, 근거 열). 받은 날로 기간을 정한다. */
    @GetMapping(ADMIN_BASE + "/export")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.EXPORT)
    @PersonalDataMenu(value = ReportLookup.MENU, action = PermissionAction.EXPORT, auditTarget = LegalRequests.SUBJECT_TYPE)
    @RequiresReauth
    PersonalDataExport export(@RequestParam(required = false) @Nullable LocalDate from,
            @RequestParam(required = false) @Nullable LocalDate to) {
        return records.export(from, to);
    }

    @GetMapping(ADMIN_BASE + "/{id}")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @PersonalDataMenu(value = ReportLookup.MENU, auditTarget = LegalRequests.SUBJECT_TYPE)
    LegalRequestView get(@PathVariable long id) {
        return requests.shown(requests.get(id));
    }

    @PostMapping(ADMIN_BASE + "/{id}/actions")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    LegalRequestView act(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody LegalActionRequest body) {
        return requests.shown(requests.act(id, body, admin));
    }

    /** 요청의 글 일부를 새 요청으로 옮긴다. 응답은 원래 요청이고 새 요청은 {@code siblings}에 있다. */
    @PostMapping(ADMIN_BASE + "/{id}/split")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    LegalRequestView split(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody LegalSplitRequest body) {
        return requests.shown(requests.split(id, body.targetIds(), body.version(), admin));
    }

    /** 계정 정지를 통지하고 예약한다(저작권법 제133조의2 ③). */
    @PostMapping(ADMIN_BASE + "/{id}/suspension")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    LegalRequestView suspend(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody LegalSuspensionRequest body) {
        return requests.shown(requests.suspend(id, body, admin));
    }

    /** 정보 제공 명령에 낼 작성자의 정보(저작권법 제103조의3). 재인증과 사유가 필요하다. */
    @GetMapping(ADMIN_BASE + "/{id}/author-info")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @PersonalDataMenu(value = ReportLookup.MENU, auditTarget = LegalRequests.SUBJECT_TYPE)
    @RequiresReauth
    ResponseEntity<List<AuthorInfoView>> authorInfo(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @RequestParam String reason) {
        String given = reason.strip();
        if (given.isEmpty() || given.length() > MAX_REASON) {
            throw InvalidInputException.of("reason", "kasl.legal-request.error.view-reason");
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(requests.authorInfo(id, given, admin));
    }

    /** 권리주장자·재개 요청자의 연락처. 재인증이 필요하다. */
    @GetMapping(ADMIN_BASE + "/{id}/contacts")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @PersonalDataMenu(value = ReportLookup.MENU, auditTarget = LegalRequests.SUBJECT_TYPE)
    @RequiresReauth
    ResponseEntity<List<ContactView>> contacts(@PathVariable long id, @CurrentAdmin AdminPrincipal admin) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(requests.contacts(id, admin));
    }

    /** 처리 중인 요청에 받은 서류를 더한다(재개 요청서, 늦게 받은 요청서, 소명 자료). */
    @PostMapping(path = ADMIN_BASE + "/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    LegalRequestView addFiles(@PathVariable long id, @CurrentAdmin AdminPrincipal admin, @RequestParam Kind kind,
            @RequestPart("files") List<MultipartFile> uploaded) {
        return requests.shown(requests.addFiles(id, uploads(kind, uploaded, admin), admin));
    }

    /** 받은 서류 하나를 풀어 본다. 재인증이 필요하고 열 때마다 감사 로그에 남는다. 응답은 저장하지 않는다. */
    @GetMapping(ADMIN_BASE + "/{id}/files/{fileId}")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.VIEW)
    @PersonalDataMenu(value = ReportLookup.MENU, auditTarget = LegalRequests.SUBJECT_TYPE)
    @RequiresReauth
    ResponseEntity<FileContent> file(@PathVariable long id, @PathVariable long fileId) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(files.open(id, fileId));
    }

    /** 요청서(작성자에게)나 재개 요청서(권리주장자에게)의 사본을 메일로 보낸다(시행령 제41조, 제43조 ②). */
    @PostMapping(ADMIN_BASE + "/{id}/copies")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    LegalRequestView sendCopy(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody LegalCopyRequest body) {
        return requests.shown(requests.sendCopy(id, body.kind(), body.version(), admin));
    }

    /** 분쟁·소송 중이라 보관 기간이 지나도 지우지 않게 붙잡아 둔다(이유, 1년 안의 다시 확인할 날). */
    @PostMapping(ADMIN_BASE + "/{id}/retention-hold")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    LegalRequestView holdRetention(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody LegalRetentionHold body) {
        return requests.shown(requests.holdRetention(id, body, admin));
    }

    /** 붙잡아 둔 것을 푼다. */
    @DeleteMapping(ADMIN_BASE + "/{id}/retention-hold")
    @RequiresPermission(menu = ReportLookup.MENU, action = PermissionAction.UPDATE)
    LegalRequestView releaseRetention(@PathVariable long id, @CurrentAdmin AdminPrincipal admin,
            @RequestParam long version) {
        return requests.shown(requests.releaseRetention(id, version, admin));
    }

    /**
     * 사본 보내기.
     *
     * @param kind
     *            보낼 서류의 종류({@code REQUEST}, {@code RESUME_REQUEST})
     * @param version
     *            동시 수정을 막는 값
     */
    record LegalCopyRequest(@NotNull Kind kind, long version) {
    }

    private static List<Upload> uploads(Kind kind, @Nullable List<MultipartFile> parts, AdminPrincipal admin) {
        List<Upload> uploads = new ArrayList<>();
        if (parts == null) {
            return uploads;
        }
        for (MultipartFile part : parts) {
            if (part.isEmpty() && part.getOriginalFilename() == null) {
                continue;
            }
            uploads.add(new Upload(kind, FileUploads.Upload.of(part, admin.id())));
        }
        return uploads;
    }

    /**
     * 기관 요청 기록의 보관 기간.
     *
     * @param recordsYears
     *            처리 경과 기록을 요청이 끝난 뒤 두는 해 수(처리 기록의 기간)
     * @param documentsMonths
     *            요청자 연락처와 요청서 사본을 요청이 끝난 뒤 두는 달 수. 운영 주체의 법적 성격의 구성이 없는 좁은 테스트 구성에서는 {@code null}
     * @param basis
     *            기간을 고를 때 참고한 시효와 기한(줄마다 한 근거)
     */
    public record LegalRetentionView(int recordsYears, @Nullable Integer documentsMonths, String basis) {
    }
}
