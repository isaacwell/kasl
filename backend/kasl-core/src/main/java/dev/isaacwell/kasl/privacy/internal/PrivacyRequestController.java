package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.privacy.BasisArticle;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyRequest;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Channel;
import dev.isaacwell.kasl.privacy.PrivacyRequest.ContactChannel;
import dev.isaacwell.kasl.privacy.PrivacyRequest.ContentResult;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Kind;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Outcome;
import dev.isaacwell.kasl.privacy.PrivacyRequest.RefusalBasis;
import dev.isaacwell.kasl.privacy.PrivacyRequest.Relation;
import dev.isaacwell.kasl.privacy.PrivacyRequest.RepresentativeProof;
import dev.isaacwell.kasl.privacy.PrivacyRequest.UnverifiedReason;
import dev.isaacwell.kasl.privacy.PrivacyRequest.UnverifiedRecord;
import dev.isaacwell.kasl.privacy.PrivacyRequest.VerificationRequest;
import dev.isaacwell.kasl.privacy.PrivacyRequest.WithdrawnChoice;
import dev.isaacwell.kasl.privacy.PrivacyRequest.WithdrawnRecord;
import dev.isaacwell.kasl.privacy.PrivacyProvision;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.privacy.PrivacyRequests.UnlistedCheckRecord;
import dev.isaacwell.kasl.privacy.PrivacyRequests.ContentRef;
import dev.isaacwell.kasl.privacy.PrivacyRequests.FoundContent;
import dev.isaacwell.kasl.privacy.WithdrawnContent;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 정보주체 요구 API ({@code /api/admin/privacy-requests}). 메뉴 권한으로 쓴다(개인정보 처리 메뉴라 조회가 열람 기록에 남는다). 자동 삭제 보류에 이어진 요구는 목록에서
 * 보이지만, 보류 id는 최고관리자에게만 싣고 결정·통지는 최고관리자만 한다.
 */
@RestController
public class PrivacyRequestController {

    /** API의 주소. */
    public static final String BASE = "/api/admin/privacy-requests";

    private static final String MENU = PrivacyFeature.REQUESTS_MENU;

    private final PrivacyRequests requests;

    private final MessageSource messages;

    private final TypeNames typeNames;

    /**
     * @param requests
     *            정보주체 요구
     * @param messages
     *            콘텐츠 종류 이름을 풀 문구 사전
     * @param typeNames
     *            기능의 이름 키가 없을 때 종류 이름을 찾는 공용 도우미
     */
    public PrivacyRequestController(PrivacyRequests requests, MessageSource messages, TypeNames typeNames) {
        this.requests = requests;
        this.messages = messages;
        this.typeNames = typeNames;
    }

    /**
     * 화면이 기대는 값: 기한 일수, 근거마다 쓸 수 있는 요구 종류, 탈퇴 회원 글을 지울 수 있는 종류.
     */
    @GetMapping(BASE + "/profile")
    @AuthenticatedOnly
    PrivacyRequestProfile profile() {
        return new PrivacyRequestProfile(ComplianceDefaults.DATA_SUBJECT_REQUEST_DEADLINE_DAYS,
                PrivacyFeature.REQUEST_ALERT_DAYS_BEFORE, Arrays.stream(RefusalBasis.values())
                        .filter(RefusalBasis::selectable)
                        .map(basis -> new RefusalBasisView(basis, basis.publicOnly(), List.copyOf(basis.kinds())))
                        .toList(),
                requests.today(), requests.withdrawnTypes()
                        .stream()
                        .map(type -> new WithdrawnTypeView(type.type(), label(type.type())))
                        .toList(),
                PrivacyRequests.CONTENT_LIMIT, requests.retentionYears(), PrivacyRequests.VERIFICATION_REQUESTS_MAX);
    }

    /**
     * 탈퇴한 회원이 남긴 글 하나. 종류와 id, 또는 공개 주소로 찾는다. 결정하기 전에 화면이 글이 맞는지와 자동 삭제 보류의 답을 보인다. 탈퇴한 회원의 글이 아니면 404다. 그 글을 다루는 메뉴의
     * 보기 권한이 있어야 한다(메뉴가 없는 기능의 글은 최고관리자만).
     */
    @GetMapping(BASE + "/withdrawn-content")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    WithdrawnContentView withdrawnContent(@CurrentAdmin AdminPrincipal admin,
            @RequestParam(required = false) @Nullable String type, @RequestParam(required = false) @Nullable Long id,
            @RequestParam(required = false) @Nullable @Size(max = 2000) String address) {
        Optional<FoundContent> found;
        if (address != null && !address.isBlank()) {
            found = requests.findWithdrawnByAddress(address);
        } else if (type != null && id != null) {
            found = requests.findWithdrawn(type, id);
        } else {
            throw InvalidInputException.of("address", "kasl.privacy.error.content-address");
        }
        FoundContent content = found.orElseThrow(NotFoundException::new);
        if (!allowed(admin, content.item()
                .menu(), PermissionAction.VIEW)) {
            throw new NotFoundException();
        }
        WithdrawnContent.Item item = content.item();
        String typeName = content.handler()
                .type();
        return new WithdrawnContentView(typeName, label(typeName), item.id(), item.title(), item.publicPath(), item
                .writtenAt(), item.erased(), content.check(), allowed(admin, item.menu(), PermissionAction.DELETE));
    }

    /**
     * 목록(받은 날 최근 것부터). 연락처 원문은 없다.
     *
     * @param state
     *            {@code open}(종결 전) / {@code closed}(종결) / 없으면 모두
     * @param subject
     *            그 정보주체의 요구만(상세끼리 잇는 링크)
     */
    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    PageResponse<PrivacyRequestSummary> list(@CurrentAdmin AdminPrincipal admin,
            @RequestParam(required = false) @Nullable String state,
            @RequestParam(required = false) @Nullable String subject, PageRequestParams page) {
        if (subject != null && !subject.isBlank()) {
            List<PrivacyRequestSummary> items = requests.ofSubject(subject)
                    .stream()
                    .map(request -> summary(request, admin))
                    .toList();
            return PageResponse.of(items, page, items.size());
        }
        Boolean open = "open".equals(state) ? Boolean.TRUE : "closed".equals(state) ? Boolean.FALSE : null;
        List<PrivacyRequestSummary> items = requests.list(open, page.offset(), page.size())
                .stream()
                .map(request -> summary(request, admin))
                .toList();
        return PageResponse.of(items, page, requests.count(open));
    }

    /**
     * 상세. 열람 기록이 저절로 남는다.
     */
    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    PrivacyRequestDetail get(@CurrentAdmin AdminPrincipal admin, @PathVariable long id) {
        return detail(requests.find(id)
                .orElseThrow(NotFoundException::new), admin);
    }

    /**
     * 열람 요구의 "제3자 제공 현황"(시행령 제41조 ①). 요구에 고른 정보주체 기록에 이어진 대장의 "보임" 행 가운데 열람 응답에 나갈 칸만 준다: 제3자 제공(4호)과 목적 외 이용(2호
     * "수집·이용의 목적"의 "추가로 이용한 목적")을 나눈다. 원본 명단에서 확인해야 하는 사이트 기록 밖의 사람 "보임" 행은 원본이 있는 곳과 결정 때 적은 확인 결과와 함께 준다. 숨김 행은 건수도
     * 주지 않는다. 대장 전체는 최고관리자 화면이다.
     */
    @GetMapping(BASE + "/{id}/provisions")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    AccessProvisionsView provisions(@PathVariable long id) {
        PrivacyRequests.AccessView view = requests.accessView(id);
        Map<Long, UnlistedCheckRecord> checks = new LinkedHashMap<>();
        requests.unlistedChecksOf(id)
                .forEach(check -> checks.put(check.provisionId(), check));
        Map<Long, PrivacyRequests.RecipientCheckRecord> recipientChecks = new LinkedHashMap<>();
        requests.recipientChecksOf(id)
                .forEach(check -> recipientChecks.put(check.recipientId(), check));
        return new AccessProvisionsView(id, view.provisions()
                .thirdParty()
                .stream()
                .map(PrivacyRequestController::item)
                .toList(),
                view.provisions()
                        .additionalUses()
                        .stream()
                        .map(PrivacyRequestController::item)
                        .toList(),
                view.unlisted()
                        .stream()
                        .map(row -> new UnlistedItem(row.id(), row.useType(), item(row), row.scopes()
                                .stream()
                                .filter(scope -> scope.method() == PrivacyProvision.ScopeMethod.UNLISTED)
                                .map(scope -> new UnlistedSource(String.valueOf(scope.description()), String.valueOf(
                                        scope.sourceLocation())))
                                .toList(), checks.get(row.id())))
                        .toList(),
                view.provisions()
                        .continuous(),
                view.outsideContinuous()
                        .stream()
                        .map(recipient -> new OutsideContinuousItem(recipient.id(), recipient.name(), recipient
                                .purpose(), recipient.items(), recipient.basisArticle(), recipient.basisItem(),
                                recipient.startedOn(), recipient.endedOn(), recipient.consentOutsideNote(),
                                recipientChecks.get(recipient.id())))
                        .toList());
    }

    private static ProvisionItem item(PrivacyProvision row) {
        return new ProvisionItem(row.providedOn(), row.recipientOrg(), row.purpose(), row.items(), row
                .providedBasis(), row.basisItem());
    }

    /** 접수. */
    @PostMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.CREATE)
    ResponseEntity<PrivacyRequestDetail> register(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody PrivacyRequestEntryRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(detail(requests.register(body.toForm()), admin));
    }

    /** 고치기(종결 전). */
    @PutMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    PrivacyRequestDetail update(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PrivacyRequestEntryRequest body) {
        return detail(requests.update(id, body.toForm(), body.version(), admin.superAdmin()), admin);
    }

    /** 열람 연기와 연기 통지. */
    @PostMapping(BASE + "/{id}/defer")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    PrivacyRequestDetail defer(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PrivacyDeferRequest body) {
        return detail(requests.defer(id, new PrivacyRequests.Deferral(body.reason(), body.notifiedOn(), body
                .objectionMethod()), body.version(), admin.superAdmin()), admin);
    }

    /** 결과·근거·이의제기 방법. */
    @PostMapping(BASE + "/{id}/decision")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    PrivacyRequestDetail decide(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PrivacyDecisionRequest body) {
        List<ContentRef> contents = body.contents() == null
                ? null
                : body.contents()
                        .stream()
                        .map(ref -> new ContentRef(ref.type(), ref.id()))
                        .toList();
        WithdrawnChoice choice = body.withdrawnChoice();
        if (choice != null && choice.erases() && contents != null) {
            // 지우는 글마다 그 글을 다루는 메뉴의 삭제 권한을 본다(메뉴가 없는 기능은 최고관리자만)
            for (ContentRef ref : contents) {
                requests.findWithdrawn(ref.type(), ref.id())
                        .filter(found -> !allowed(admin, found.item()
                                .menu(), PermissionAction.DELETE))
                        .ifPresent(found -> {
                            throw new ForbiddenException();
                        });
            }
        }
        return detail(requests.decide(id, new PrivacyRequests.Decision(body.identityCheck(), body
                .representativeProof(), body.representativeProofNote(), body.outcome(), body.refusalBasis(),
                body.refusalNote(), body.objectionMethod(), body.actionNote(), choice,
                body
                        .withdrawnReason(),
                contents, body.holdReason(), body.unlistedChecks() == null
                        ? null
                        : body.unlistedChecks()
                                .stream()
                                .map(check -> new PrivacyRequests.UnlistedCheck(check.provisionId(), check
                                        .included()))
                                .toList(),
                body.recipientChecks() == null
                        ? null
                        : body.recipientChecks()
                                .stream()
                                .map(check -> new PrivacyRequests.RecipientCheck(check.recipientId(), check
                                        .included()))
                                .toList()),
                body.version(), admin.superAdmin()), admin);
    }

    private static boolean allowed(AdminPrincipal admin, @Nullable String menu, PermissionAction action) {
        return menu == null ? admin.superAdmin() : admin.has(menu, action);
    }

    private String label(String type) {
        Optional<WithdrawnContent> handler = requests.withdrawnTypes()
                .stream()
                .filter(found -> found.type()
                        .equals(type))
                .findFirst();
        if (handler.isEmpty()) {
            return typeNames.name(type);
        }
        String label = messages.getMessage(handler.get()
                .labelKey(), null, null, KaslLocales.ADMIN_LOCALE);
        return label == null || label.isBlank() ? typeNames.name(type) : label;
    }

    /**
     * 홈페이지로 받은 제출이 요구가 아니면(광고, 장난, 빈 내용) 지운다. 본인 확인·결정 전에만 된다. 감사 로그에 사유가 남는다.
     */
    @PostMapping(BASE + "/{id}/dismiss")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ResponseEntity<Void> dismiss(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PrivacyDismissRequest body) {
        requests.dismiss(id, body.reason(), body.version(), admin.superAdmin());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 본인(대리인) 확인이 되지 않아 처리하지 못한 것으로 정하고 알려 종결한다. 거절이 아니고 거절 근거를 받지 않는다.
     */
    @PostMapping(BASE + "/{id}/close-unverified")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    PrivacyRequestDetail closeUnverified(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PrivacyUnverifiedRequest body) {
        return detail(requests.closeUnverified(id, new PrivacyRequests.UnverifiedClosing(body
                .verificationRequests() == null
                        ? null
                        : body.verificationRequests()
                                .stream()
                                .map(item -> new PrivacyRequests.VerificationEntry(item.requestedOn(), item
                                        .channel(), item.method()))
                                .toList(),
                body.reason(), body.objectionMethod(), body.closingNote(), body.acknowledged(), body.notifiedOn(),
                body.noticeMethod()), body.version(), admin.superAdmin()), admin);
    }

    /** 결과 통지와 종결. */
    @PostMapping(BASE + "/{id}/notice")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    PrivacyRequestDetail notice(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PrivacyNoticeRequest body) {
        return detail(requests.notify(id, new PrivacyRequests.Notice(body.notifiedOn(), body.method()), body
                .version(), admin.superAdmin()), admin);
    }

    private PrivacyRequestSummary summary(PrivacyRequest request, AdminPrincipal admin) {
        return new PrivacyRequestSummary(request.id(), request.receivedOn(), request.channel(), request.kinds(),
                request.relation(), request.dueOn(), state(request), request.outcome(), request.holdId() != null,
                admin.superAdmin() ? request.holdId() : null, onlineUnverified(request));
    }

    private PrivacyRequestDetail detail(PrivacyRequest request, AdminPrincipal admin) {
        WithdrawnRecord withdrawn = request.withdrawn();
        UnverifiedRecord unverified = request.unverified();
        return new PrivacyRequestDetail(request.id(), request.receivedOn(), request.channel(), request.kinds(), request
                .relation(), request.requestDetail(), request.identityCheck(), request.representativeProof(),
                request.representativeProofNote(), request.subjectRef(), request.requesterName(),
                request.requesterContact(), request.dueOn(), state(request), request
                        .deferredReason(),
                request.deferredNotifiedOn(), request.outcome(), request
                        .refusalBasis(),
                request.refusalNote(), request.objectionMethod(), request
                        .actionNote(),
                request.notifiedOn(), request.noticeMethod(), request
                        .closedAt(),
                request.holdId() != null, admin.superAdmin()
                        ? request.holdId()
                        : null,
                request.createdByName(), request
                        .createdAt(),
                request.updatedByName(), request
                        .updatedAt(),
                request.version(), withdrawn != null, withdrawn == null ? null : withdrawn.choice(), withdrawn == null
                        ? null
                        : withdrawn.reason(),
                withdrawn == null
                        ? List.of()
                        : withdrawn.contents()
                                .stream()
                                .map(entry -> new ContentEntryView(entry.type(), label(entry.type()), entry
                                        .contentId(), entry.result()))
                                .toList(),
                requests.subjectRefsOf(request.id()), requests.unlistedChecksOf(request.id()), requests
                        .recipientChecksOf(request.id()),
                onlineUnverified(request), requests.dismissible(request), unverified == null
                        ? null
                        : unverified.reason(),
                unverified == null
                        ? List.of()
                        : unverified.requests());
    }

    /** 홈페이지로 받고 본인 확인을 아직 적지 않은 열린 요구인지(목록·상세의 표시). */
    private static boolean onlineUnverified(PrivacyRequest request) {
        return request.channel() == Channel.ONLINE && request.identityCheck() == null && !request.closed()
                && request.outcome() == null;
    }

    private State state(PrivacyRequest request) {
        if (request.closed()) {
            return State.CLOSED;
        }
        if (request.deferred()) {
            return State.DEFERRED;
        }
        LocalDate today = requests.today();
        if (request.dueOn()
                .isBefore(today)) {
            return State.OVERDUE;
        }
        if (!request.dueOn()
                .isAfter(today.plusDays(PrivacyFeature.REQUEST_ALERT_DAYS_BEFORE))) {
            return State.DUE_SOON;
        }
        return State.OPEN;
    }

    /** 목록의 상태. */
    public enum State {

        /** 처리 중. */
        OPEN,

        /** 기한이 사흘 안. */
        DUE_SOON,

        /** 기한이 지남. */
        OVERDUE,

        /** 열람 연기 중(날짜 기한 없이 지체 없이). */
        DEFERRED,

        /** 종결. */
        CLOSED
    }

    /**
     * 화면이 기대는 값.
     *
     * @param deadlineDays
     *            기한 일수
     * @param alertDaysBefore
     *            기한 며칠 전부터 알리는지
     * @param refusalBases
     *            거절·일부 제한의 근거
     * @param today
     *            오늘(한국 날짜)
     * @param withdrawnContentTypes
     *            탈퇴한 회원이 남긴 글을 지울 수 있는 종류. 비어 있으면 그 요구를 받지 않는다
     * @param contentLimit
     *            한 결정에서 지정할 수 있는 글의 수
     * @param retentionYears
     *            처리를 마친 기록을 두는 해 수(사이트가 고른 값). 지나면 자동으로 파기된다
     * @param verificationRequestsMax
     *            확인되지 않아 닫을 때 적을 수 있는 확인 요청 기록의 수
     */
    public record PrivacyRequestProfile(int deadlineDays, int alertDaysBefore,
            List<RefusalBasisView> refusalBases, LocalDate today, List<WithdrawnTypeView> withdrawnContentTypes,
            int contentLimit, int retentionYears, int verificationRequestsMax) {
    }

    /**
     * 탈퇴한 회원이 남긴 글을 지울 수 있는 종류.
     *
     * @param type
     *            콘텐츠 종류
     * @param label
     *            종류 이름
     */
    public record WithdrawnTypeView(String type, String label) {
    }

    /**
     * 탈퇴한 회원이 남긴 글 하나.
     *
     * @param type
     *            콘텐츠 종류
     * @param label
     *            종류 이름
     * @param id
     *            글의 id
     * @param title
     *            제목이나 본문의 앞부분
     * @param publicPath
     *            공개 주소
     * @param writtenAt
     *            쓴 시각
     * @param erased
     *            이미 지웠는지
     * @param retention
     *            관리자 삭제의 자동 삭제 보류 답
     * @param erasable
     *            이 관리자가 지울 권한이 있는지
     */
    public record WithdrawnContentView(String type, String label, long id, String title, @Nullable String publicPath,
            Instant writtenAt, boolean erased, AdminPurgeCheck retention, boolean erasable) {
    }

    /**
     * 결정 때 지정한 글 하나.
     *
     * @param type
     *            콘텐츠 종류
     * @param label
     *            종류 이름
     * @param contentId
     *            글의 id
     * @param result
     *            처리 결과
     */
    public record ContentEntryView(String type, String label, long contentId, ContentResult result) {
    }

    /**
     * 근거 하나.
     *
     * @param basis
     *            근거
     * @param publicOnly
     *            공공기관만 쓸 수 있는지
     * @param kinds
     *            이 근거를 쓸 수 있는 요구 종류
     */
    public record RefusalBasisView(RefusalBasis basis, boolean publicOnly, List<Kind> kinds) {
    }

    /**
     * 목록의 한 줄.
     *
     * @param id
     *            id
     * @param receivedOn
     *            받은 날
     * @param channel
     *            받은 경로
     * @param kinds
     *            요구 종류
     * @param relation
     *            요구한 사람
     * @param dueOn
     *            기한
     * @param state
     *            상태
     * @param outcome
     *            결과
     * @param superAdminRequired
     *            결정·통지에 최고관리자가 필요한지
     * @param holdId
     *            이어진 보류(최고관리자에게만)
     * @param onlineUnverified
     *            홈페이지로 받고 본인 확인을 아직 적지 않은 열린 요구인지
     */
    public record PrivacyRequestSummary(long id, LocalDate receivedOn, Channel channel, List<Kind> kinds,
            Relation relation, LocalDate dueOn, State state, @Nullable Outcome outcome, boolean superAdminRequired,
            @Nullable Long holdId, boolean onlineUnverified) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return PrivacyFeature.requestRef(id);
        }
    }

    /**
     * 상세.
     *
     * @param id
     *            id
     * @param receivedOn
     *            받은 날
     * @param channel
     *            받은 경로
     * @param kinds
     *            요구 종류
     * @param relation
     *            요구한 사람
     * @param requestDetail
     *            무엇을 요구했는지
     * @param identityCheck
     *            본인 확인 방법
     * @param representativeProof
     *            대리권을 확인한 서류(본인이면 {@code null})
     * @param representativeProofNote
     *            그 서류가 "그 밖"이면 그 방법
     * @param subject
     *            정보주체 참조
     * @param requesterName
     *            결과를 알릴 이름(종결하면 비어 있다)
     * @param requesterContact
     *            결과를 알릴 연락처(같음)
     * @param dueOn
     *            기한
     * @param state
     *            상태
     * @param deferredReason
     *            연기 사유
     * @param deferredNotifiedOn
     *            연기를 알린 날
     * @param outcome
     *            결과
     * @param refusalBasis
     *            근거
     * @param refusalNote
     *            근거의 설명
     * @param objectionMethod
     *            이의제기 방법
     * @param actionNote
     *            한 조치
     * @param notifiedOn
     *            알린 날
     * @param noticeMethod
     *            알린 방법
     * @param closedAt
     *            종결 시각
     * @param superAdminRequired
     *            결정·통지에 최고관리자가 필요한지
     * @param holdId
     *            이어진 보류(최고관리자에게만)
     * @param createdByName
     *            적은 관리자
     * @param createdAt
     *            적은 시각
     * @param updatedByName
     *            고친 관리자
     * @param updatedAt
     *            고친 시각
     * @param version
     *            버전
     * @param withdrawnContent
     *            탈퇴한 회원이 남긴 글의 삭제 요구인지
     * @param withdrawnChoice
     *            고른 처리
     * @param withdrawnReason
     *            그 근거·까닭
     * @param contents
     *            지정한 글과 결과
     * @param subjectRefs
     *            이 요구의 정보주체 기록. 화면은 찾기 API의 {@code describe}로 이름을 붙인다
     * @param unlistedChecks
     *            결정 때 적은 원본 명단 확인 결과
     * @param recipientChecks
     *            결정 때 적은 계속 제공 목록 항목의 원본 확인 결과
     * @param onlineUnverified
     *            홈페이지로 받고 본인 확인을 아직 적지 않은 열린 요구인지
     * @param dismissible
     *            "요구가 아님"으로 지울 수 있는지
     * @param unverifiedReason
     *            확인되지 않아 닫았으면 그 까닭
     * @param verificationRequests
     *            확인되지 않아 닫았으면 확인을 요청한 기록. 아니면 비어 있다
     */
    public record PrivacyRequestDetail(long id, LocalDate receivedOn, Channel channel, List<Kind> kinds,
            Relation relation, @Nullable String requestDetail, @Nullable String identityCheck,
            @Nullable RepresentativeProof representativeProof, @Nullable String representativeProofNote,
            @Nullable String subject, @Nullable String requesterName, @Nullable String requesterContact,
            LocalDate dueOn, State state, @Nullable String deferredReason, @Nullable LocalDate deferredNotifiedOn,
            @Nullable Outcome outcome, @Nullable RefusalBasis refusalBasis, @Nullable String refusalNote,
            @Nullable String objectionMethod, @Nullable String actionNote, @Nullable LocalDate notifiedOn,
            @Nullable String noticeMethod, @Nullable Instant closedAt, boolean superAdminRequired,
            @Nullable Long holdId, String createdByName, Instant createdAt,
            @Nullable String updatedByName, @Nullable Instant updatedAt, long version, boolean withdrawnContent,
            @Nullable WithdrawnChoice withdrawnChoice, @Nullable String withdrawnReason,
            List<ContentEntryView> contents, List<String> subjectRefs, List<UnlistedCheckRecord> unlistedChecks,
            List<PrivacyRequests.RecipientCheckRecord> recipientChecks, boolean onlineUnverified,
            boolean dismissible, @Nullable UnverifiedReason unverifiedReason,
            List<VerificationRequest> verificationRequests)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return PrivacyFeature.requestRef(id);
        }
    }

    /**
     * 열람 요구의 "제3자 제공 현황".
     *
     * @param requestId
     *            요구
     * @param thirdParty
     *            제3자 제공(시행령 제41조 ① 4호, 제공한 날 순서)
     * @param additionalUses
     *            목적 외 이용: 열람 응답의 "수집·이용의 목적"에 "추가로 이용한 목적"으로 보인다(2호, 제공한 날 순서)
     * @param unlisted
     *            원본 명단에서 확인해야 하는 사이트 기록 밖의 사람 행. 결정 때 행마다 확인 결과가 꼭 있다
     */
    public record AccessProvisionsView(long requestId, List<ProvisionItem> thirdParty,
            List<ProvisionItem> additionalUses, List<UnlistedItem> unlisted,
            List<ProvisionLedger.ContinuousProvision> continuous, List<OutsideContinuousItem> outsideContinuous)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return PrivacyFeature.requestRef(requestId);
        }
    }

    /**
     * 열람 응답에 나갈 칸.
     *
     * @param providedOn
     *            이용·제공한 날
     * @param recipient
     *            받은 곳(목적 외 이용이면 이용한 부서)
     * @param purpose
     *            목적
     * @param items
     *            항목과 범위
     * @param basisArticle
     *            근거 조문
     * @param basisItem
     *            근거의 호
     */
    public record ProvisionItem(@Nullable LocalDate providedOn, String recipient, String purpose, String items,
            BasisArticle basisArticle, @Nullable Integer basisItem) {
    }

    /**
     * 원본에서 확인해야 하는 계속 제공 목록 항목 하나: 사이트 밖에서 동의를 받았거나 대상이 사이트 기록 밖의 사람이다.
     *
     * @param recipientId
     *            목록 항목(결정의 확인 결과에 쓴다)
     * @param recipient
     *            제공받는 자
     * @param purpose
     *            목적
     * @param items
     *            항목
     * @param basisArticle
     *            근거 조문
     * @param basisItem
     *            근거의 호
     * @param startedOn
     *            시작일
     * @param endedOn
     *            끝난 날
     * @param consentOutsideNote
     *            사이트 밖의 동의서가 있는 곳(동의 근거일 때)
     * @param check
     *            결정 때 적은 확인 결과(아직 없으면 {@code null})
     */
    public record OutsideContinuousItem(long recipientId, String recipient, String purpose, String items,
            BasisArticle basisArticle, @Nullable Integer basisItem, LocalDate startedOn, @Nullable LocalDate endedOn,
            @Nullable String consentOutsideNote, PrivacyRequests.@Nullable RecipientCheckRecord check) {
    }

    /**
     * 사이트 기록 밖의 사람 행 하나.
     *
     * @param provisionId
     *            대장 행(결정의 확인 결과에 쓴다)
     * @param useType
     *            이용 구분
     * @param provision
     *            열람 응답에 나갈 칸
     * @param sources
     *            누구인지와 원본 명단이 있는 곳
     * @param check
     *            결정 때 적은 확인 결과(아직 없으면 {@code null})
     */
    public record UnlistedItem(long provisionId, PrivacyProvision.UseType useType, ProvisionItem provision,
            List<UnlistedSource> sources, @Nullable UnlistedCheckRecord check) {
    }

    /**
     * 원본 명단.
     *
     * @param description
     *            누구인지
     * @param sourceLocation
     *            원본 명단이 있는 곳
     */
    public record UnlistedSource(String description, String sourceLocation) {
    }

    /**
     * 원본 명단 확인 결과 하나의 입력.
     *
     * @param provisionId
     *            대장 행
     * @param included
     *            원본 명단에 이 사람이 있었는지
     */
    public record UnlistedCheckRequest(long provisionId, @Nullable Boolean included) {
    }

    /**
     * 접수·고치기 요청.
     *
     * @param receivedOn
     *            받은 날
     * @param channel
     *            받은 경로
     * @param kinds
     *            요구 종류
     * @param relation
     *            요구한 사람
     * @param requestDetail
     *            무엇을 요구했는지
     * @param identityCheck
     *            본인 확인 방법
     * @param representativeProof
     *            대리권을 확인한 서류
     * @param representativeProofNote
     *            그 서류가 "그 밖"이면 그 방법
     * @param memberId
     *            회원의 요구이면 그 회원
     * @param requesterName
     *            결과를 알릴 이름
     * @param requesterContact
     *            결과를 알릴 연락처
     * @param actionNote
     *            한 조치
     * @param version
     *            버전(고칠 때)
     * @param withdrawnContent
     *            탈퇴한 회원이 남긴 글의 삭제 요구인지
     */
    public record PrivacyRequestEntryRequest(@Nullable LocalDate receivedOn, @Nullable Channel channel,
            @Nullable List<Kind> kinds, @Nullable Relation relation, @Nullable @Size(max = 1000) String requestDetail,
            @Nullable @Size(max = 500) String identityCheck, @Nullable RepresentativeProof representativeProof,
            @Nullable @Size(max = PrivacyRequests.REPRESENTATIVE_PROOF_NOTE_MAX) String representativeProofNote,
            @Nullable Long memberId,
            @Nullable @Size(max = 100) String requesterName, @Nullable @Size(max = 200) String requesterContact,
            @Nullable @Size(max = 500) String actionNote, long version, @Nullable Boolean withdrawnContent,
            @Nullable @Size(max = PrivacyFeature.REQUEST_MAX_SUBJECTS) List<String> subjectRefs) {

        PrivacyRequests.RequestForm toForm() {
            return new PrivacyRequests.RequestForm(receivedOn, channel, kinds, relation, requestDetail, identityCheck,
                    representativeProof, representativeProofNote, memberId, requesterName, requesterContact, actionNote,
                    withdrawnContent, subjectRefs);
        }
    }

    /**
     * 연기 요청.
     *
     * @param reason
     *            사유
     * @param notifiedOn
     *            연기를 알린 날
     * @param objectionMethod
     *            이의제기 방법
     * @param version
     *            버전
     */
    public record PrivacyDeferRequest(@Nullable @Size(max = 500) String reason, @Nullable LocalDate notifiedOn,
            @Nullable @Size(max = 500) String objectionMethod, long version) {
    }

    /**
     * 결정 요청.
     *
     * @param identityCheck
     *            본인 확인 방법
     * @param representativeProof
     *            대리권을 확인한 서류(접수 때 골랐으면 비워도 된다)
     * @param representativeProofNote
     *            그 서류가 "그 밖"이면 그 방법
     * @param outcome
     *            결과
     * @param refusalBasis
     *            근거
     * @param refusalNote
     *            근거의 설명
     * @param objectionMethod
     *            이의제기 방법
     * @param actionNote
     *            한 조치
     * @param version
     *            버전
     * @param withdrawnChoice
     *            탈퇴 회원 글의 요구에서 고른 처리
     * @param withdrawnReason
     *            그 근거·까닭
     * @param contents
     *            지정한 글
     * @param holdReason
     *            근거가 "기타"인 자동 삭제 보류가 덮는 글을 지울 때의 까닭
     * @param unlistedChecks
     *            사이트 기록 밖의 사람 행마다 원본 명단에서 확인한 결과
     * @param recipientChecks
     *            원본에서 확인해야 하는 계속 제공 목록 항목마다 확인한 결과
     */
    public record PrivacyDecisionRequest(@Nullable @Size(max = 500) String identityCheck,
            @Nullable RepresentativeProof representativeProof,
            @Nullable @Size(max = PrivacyRequests.REPRESENTATIVE_PROOF_NOTE_MAX) String representativeProofNote,
            @Nullable Outcome outcome,
            @Nullable RefusalBasis refusalBasis, @Nullable @Size(max = 500) String refusalNote,
            @Nullable @Size(max = 500) String objectionMethod, @Nullable @Size(max = 500) String actionNote,
            long version, @Nullable WithdrawnChoice withdrawnChoice, @Nullable @Size(max = 500) String withdrawnReason,
            @Nullable @Size(max = PrivacyRequests.CONTENT_LIMIT) List<@Valid ContentRefRequest> contents,
            @Nullable @Size(max = 500) String holdReason,
            @Nullable @Size(max = 1000) List<@Valid UnlistedCheckRequest> unlistedChecks,
            @Nullable @Size(max = 1000) List<@Valid RecipientCheckRequest> recipientChecks) {
    }

    /**
     * 계속 제공 목록 항목의 원본 확인 결과 하나의 입력.
     *
     * @param recipientId
     *            목록 항목
     * @param included
     *            이 사람이 대상이었는지
     */
    public record RecipientCheckRequest(long recipientId, @Nullable Boolean included) {
    }

    /**
     * 지정한 글.
     *
     * @param type
     *            콘텐츠 종류
     * @param id
     *            글의 id
     */
    public record ContentRefRequest(@NotBlank @Size(max = 50) String type, long id) {
    }

    /**
     * 통지 요청.
     *
     * @param notifiedOn
     *            알린 날
     * @param method
     *            알린 방법
     * @param version
     *            버전
     */
    public record PrivacyNoticeRequest(@Nullable LocalDate notifiedOn, @Nullable @Size(max = 200) String method,
            long version) {
    }

    /**
     * 본인(대리인) 확인을 요청한 기록 하나.
     *
     * @param requestedOn
     *            요청한 날
     * @param channel
     *            연락 경로
     * @param method
     *            요청한 확인 방법
     */
    public record VerificationRequestEntry(@Nullable LocalDate requestedOn, @Nullable ContactChannel channel,
            @Nullable @Size(max = 2000) String method) {
    }

    /**
     * 확인되지 않아 닫기.
     *
     * @param verificationRequests
     *            확인을 요청한 기록
     * @param reason
     *            확인되지 않은 까닭
     * @param objectionMethod
     *            이의제기 방법
     * @param closingNote
     *            지금 닫는 까닭
     * @param acknowledged
     *            수집 때 받지 않은 서류에 관한 안내를 읽었는지
     * @param notifiedOn
     *            결과를 알린 날
     * @param noticeMethod
     *            알린 방법
     * @param version
     *            버전
     */
    public record PrivacyUnverifiedRequest(
            @Nullable @Size(max = 50) List<@Valid VerificationRequestEntry> verificationRequests,
            @Nullable UnverifiedReason reason, @Nullable @Size(max = 2000) String objectionMethod,
            @Nullable @Size(max = 2000) String closingNote, @Nullable Boolean acknowledged,
            @Nullable LocalDate notifiedOn, @Nullable @Size(max = 2000) String noticeMethod, long version) {
    }

    /**
     * "요구가 아님"으로 지우기.
     *
     * @param reason
     *            요구가 아니라고 본 사유(500자)
     * @param version
     *            버전
     */
    public record PrivacyDismissRequest(@Nullable @Size(max = 2000) String reason, long version) {
    }
}
