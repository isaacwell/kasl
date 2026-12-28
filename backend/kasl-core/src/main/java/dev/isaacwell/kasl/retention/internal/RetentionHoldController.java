package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.privacy.BasisArticle;
import dev.isaacwell.kasl.privacy.PrivacyProvision.RequestType;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Visibility;
import dev.isaacwell.kasl.privacy.PrivacyProvision;
import dev.isaacwell.kasl.privacy.PrivacyRequest;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.retention.RetainedField;
import dev.isaacwell.kasl.retention.RetainedSnapshot;
import dev.isaacwell.kasl.retention.RetentionConsentItem;
import dev.isaacwell.kasl.retention.RetentionConsentNotice;
import dev.isaacwell.kasl.retention.RetentionDisclosure;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldBasis;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldReasonType;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RetentionSiteProfile;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 자동 삭제 보류의 관리 API.
 *
 * <p>
 * 최고관리자 전용이고 조회까지 재인증이 필요하다(누구의 무엇을 왜 붙잡고 있는지가 드러난다). 등록·연장·해제는 사유가 필수이고 감사 로그에 남는다. 보류 목록에는 대상의 내용이 나가지 않는다: 종류와 id,
 * 근거, 까닭, 근거 번호, 만료일뿐이다.
 *
 * <p>
 * 근거가 영장·법원 명령이나 법령상 보존 의무인 보류는 등록할 때 대상의 사본을 보존 스키마에 뜬다. 본인의 삭제·탈퇴는 미루지 않는다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class RetentionHoldController {

    /** 자동 삭제 보류 API의 주소. */
    public static final String BASE = "/api/admin/retention-holds";

    private static final Pattern SCOPE_FIELD = Pattern.compile("scopes\\[(\\d+)](.*)");

    private final RetentionHoldOperations holds;

    private final @Nullable RetentionHoldNotices notices;

    private final MessageSource messages;

    private final PrivacyRequests requests;

    private final ProvisionLedger ledger;

    private final RetentionHoldTargets targets;

    /**
     * @param holds
     *            자동 삭제 보류
     * @param notices
     *            보류 대상 본인에게 보내는 통지. 메일이 없는 구성에서는 {@code null}이고 통지 API가 404다
     * @param messages
     *            문구
     * @param requests
     *            정보주체 요구(보류 중에 받은 열람 요구를 여기에 적는다)
     * @param ledger
     *            제공 대장(넘긴 자료를 여기에 적는다)
     * @param targets
     *            보류 대상 찾기
     */
    public RetentionHoldController(RetentionHoldOperations holds, @Nullable RetentionHoldNotices notices,
            MessageSource messages, PrivacyRequests requests, ProvisionLedger ledger,
            RetentionHoldTargets targets) {
        this.holds = holds;
        this.notices = notices;
        this.messages = messages;
        this.requests = requests;
        this.ledger = ledger;
        this.targets = targets;
    }

    /**
     * 수사기관에 자료를 넘긴 기록을 제공 대장에 더한다. 해제한 보류에도 적을 수 있다(해제 뒤에 넘긴 기록을 남긴다). 대상은 대장과 같은 대상 구역이다: 보류 대상이 정보주체 종류의 기록(회원, 폼 제출,
     * 비회원 댓글 등)이면 그 기록을 "고른 사람"으로 저절로 넣고, 요청의 {@code scopes}를 더한다. 글 같은 콘텐츠 보류는 글이 정보주체가 아니므로 요청의 {@code scopes}가 꼭 있다.
     */
    @PostMapping(BASE + "/{id}/provisions")
    ResponseEntity<RetentionHoldView> provision(@PathVariable long id,
            @Valid @RequestBody RetentionProvisionRequest body) {
        RetentionHold hold = holds.find(id)
                .orElseThrow(NotFoundException::new);
        RequestType requestType = body.requestType();
        if (requestType == null) {
            throw InvalidInputException.of("requestType", "kasl.retention.error.request-type");
        }
        List<ProvisionLedger.ScopeForm> scopes = new ArrayList<>();
        if (ledger.subjects()
                .find(hold.targetType())
                .isPresent()
                && !ledger.subjects()
                        .existing(ledger.subjects()
                                .require(hold.targetType(), "scopes"), List.of(hold.targetId()))
                        .isEmpty()) {
            scopes.add(new ProvisionLedger.ScopeForm(null, PrivacyProvision.ScopeMethod.PICKED, hold.targetType(),
                    List.of(hold.targetType() + ":" + hold.targetId()), null, null, null, null, null, null));
        }
        int prepended = scopes.size();
        List<ProvisionLedger.ScopeForm> given = body.scopes();
        if (given != null) {
            scopes.addAll(given);
        }
        ProvisionLedger.ProvisionForm form = new ProvisionLedger.ProvisionForm(null, body.recipient(),
                PrivacyProvision.UseType.THIRD_PARTY,
                PrivacyProvision.ProvisionStatus.PROVIDED, requestType, body.recipient(), body.recipientContact(),
                body
                        .purpose(),
                requestType == RequestType.WARRANT ? BasisArticle.WARRANT : BasisArticle.A18_2,
                requestType == RequestType.WARRANT ? null : body.basisItem(), body.legalBasisNote(), body.items(),
                body.providedOn(), null, null, body.limitationRequest(), scopes, null, body.visibility(), body
                        .hiddenBasis(),
                body.choiceReason(), null);
        try {
            ledger.record(form, id);
        } catch (InvalidInputException e) {
            throw atRequestScopes(e, prepended);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toView(hold));
    }

    /**
     * 대장의 오류에 적힌 구역 번호를 요청의 {@code scopes} 번호로 바꾼다. 앞에 저절로 넣은 구역만큼 밀려 있어, 그대로 주면 화면이 다른 구역에 오류를 보인다. 저절로 넣은 구역의 오류는 목록
     * 전체의 오류({@code scopes})로 준다.
     */
    private static InvalidInputException atRequestScopes(InvalidInputException e, int prepended) {
        if (prepended == 0) {
            return e;
        }
        return new InvalidInputException(e.fieldMessages()
                .stream()
                .map(message -> {
                    Matcher scope = SCOPE_FIELD.matcher(message.field());
                    if (!scope.matches()) {
                        return message;
                    }
                    int index = Integer.parseInt(scope.group(1)) - prepended;
                    return new FieldMessage(index < 0 ? "scopes" : "scopes[" + index + "]" + scope.group(2), message
                            .messageKey(), message.arguments());
                })
                .toList());
    }

    /**
     * 화면의 안내가 기대는 사이트의 운영 주체. 모르면 {@code UNKNOWN}이고 화면은 경우마다 다른 안내를 모두 보인다.
     */
    @GetMapping(BASE + "/profile")
    RetentionProfileView profile() {
        RetentionSiteProfile.OperatorKind kind = holds.operatorKind();
        LocalDate today = holds.today();
        return new RetentionProfileView(kind, kind.mayNotReceivePreservationRequest(), today
                .plus(RetentionHoldOperations.OTHER_DEFAULT_PERIOD), today.plus(RetentionHoldOperations.MAX_PERIOD));
    }

    /**
     * 보류 목록. 살아 있는 것 먼저, 만료일이 이른 것부터.
     *
     * @param includeEnded
     *            해제했거나 만료된 보류도 볼지
     */
    @GetMapping(BASE)
    PageResponse<RetentionHoldView> list(@RequestParam(defaultValue = "false") boolean includeEnded,
            PageRequestParams page) {
        LocalDate today = holds.today();
        Map<String, String> labels = types().stream()
                .collect(Collectors.toMap(RetentionHoldTypeView::type, RetentionHoldTypeView::label));
        List<RetentionHold> found = holds.list(includeEnded, page.offset(), page.size());
        Set<Long> extendable = holds.extendable(found);
        List<Long> ids = found.stream()
                .map(RetentionHold::id)
                .toList();
        Map<Long, List<PrivacyProvision>> provisions = ledger.ofHolds(ids)
                .stream()
                .collect(Collectors.groupingBy(PrivacyProvision::holdId, Collectors.toCollection(ArrayList::new)));
        Map<Long, List<PrivacyRequest>> accessRequests = requests.ofHolds(ids)
                .stream()
                .collect(Collectors.groupingBy(PrivacyRequest::holdId, Collectors.toCollection(ArrayList::new)));
        List<RetentionHoldView> items = found.stream()
                .map(hold -> toView(hold, today, extendable, labels, provisions.getOrDefault(hold.id(), List.of()),
                        accessRequests
                                .getOrDefault(hold.id(), List.of())))
                .toList();
        return PageResponse.of(items, page, holds.count(includeEnded));
    }

    /**
     * 보류 하나. 해제했거나 만료된 보류도 준다. 목록의 행과 같은 내용이다.
     */
    @GetMapping(BASE + "/{id}")
    RetentionHoldView retentionHold(@PathVariable long id) {
        return toView(holds.find(id)
                .orElseThrow(NotFoundException::new));
    }

    /**
     * 보류를 걸 수 있는 대상의 종류.
     */
    @GetMapping(BASE + "/types")
    List<RetentionHoldTypeView> types() {
        return holds.types()
                .stream()
                .map(this::toView)
                .toList();
    }

    /**
     * 보류를 걸 대상을 찾는다. 제목·닉네임·이메일 같은 말로, 숫자만이면 번호로도 찾는다. 최근 것부터 한 페이지와 전체 건수를 돌려준다. 결과는 개인정보일 수 있으므로 열람 기록(대상 종류
     * {@code retention-hold}, 참조 {@code <종류>:<id>})을 페이지마다 남긴다. 찾은 말은 기록하지 않는다.
     *
     * @param type
     *            대상의 종류
     * @param q
     *            찾는 말
     * @param page
     *            페이지와 한 페이지의 행 수
     */
    @GetMapping(BASE + "/targets/{type}")
    @PersonalDataMenu(value = "retention-hold", superAdminScreen = true)
    PageResponse<RetentionHoldCandidateView> searchTargets(@PathVariable String type, @RequestParam String q,
            PageRequestParams page) {
        return targets.search(type, q, page)
                .map(found -> RetentionHoldCandidateView.of(type, found, messages));
    }

    /**
     * 번호로 들어온 대상 하나를 다시 보인다(대상의 상세 화면에서 보류 등록으로 온 때). 없으면 404다.
     */
    @GetMapping(BASE + "/targets/{type}/{id}")
    @PersonalDataMenu(value = "retention-hold", superAdminScreen = true)
    RetentionHoldCandidateView target(@PathVariable String type, @PathVariable long id) {
        return targets.find(type, id)
                .map(found -> RetentionHoldCandidateView.of(type, found, messages))
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 보류를 등록한다.
     */
    @PostMapping(BASE)
    ResponseEntity<RetentionHoldView> register(@Valid @RequestBody RetentionHoldRequest body) {
        List<RetentionConsentItem> consentItems = body.consentItems();
        RetentionHold.Legal legal = new RetentionHold.Legal(body.reasonType(), body.legalBasis(), body.issuedOn(),
                body.secrecy(), consentItems == null ? Set.of() : Set.copyOf(consentItems));
        RetentionHold.Notice notice = new RetentionHold.Notice(body.noticeAnswer(), Boolean.TRUE.equals(body
                .noticePermitted()), body.noticeRecord(), null, null);
        Instant logFrom = body.logFrom();
        Instant logTo = body.logTo();
        RetentionHold.LogScope logScope = logFrom == null && logTo == null
                ? null
                : new RetentionHold.LogScope(logFrom == null ? Instant.EPOCH : logFrom, logTo == null
                        ? Instant.EPOCH
                        : logTo, body.logIp());
        Long targetId = body.targetId();
        RetentionHold hold = holds
                .register(new RetentionHoldOperations.Draft(body.targetType(), targetId == null ? 0 : targetId,
                        body.periodFrom(), body.periodTo(), body.basis(), body.reason(), body.reference(),
                        body.expiresOn(),
                        legal, notice, logScope, new RetentionHold.Investigation(body.scope(), body.accessHandling(),
                                body
                                        .noticePlan(),
                                Boolean.TRUE.equals(body.releaseContactRequested()), body.disclosure(),
                                body
                                        .consentNotice(),
                                body.choiceReason())));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toView(hold));
    }

    /**
     * 등록하면 따로 보관할 내용의 수와 크기를 미리 센다. 등록 화면의 확인 단계가 부른다. 아무것도 남기지 않는다. 근거가 "기타"이거나 접속 로그 보전이면 {@code snapshots}가 거짓이다.
     */
    @PostMapping(BASE + "/preview")
    RetentionSnapshotPreview preview(@Valid @RequestBody RetentionHoldRequest body) {
        Long targetId = body.targetId();
        RetentionHoldOperations.SnapshotPreview preview = holds.previewSnapshots(body.targetType(), targetId == null
                ? 0
                : targetId, body.periodFrom(), body.periodTo(), body.basis());
        Map<String, String> labels = typeLabels();
        List<RetentionSnapshotCount> counts = preview.counts()
                .entrySet()
                .stream()
                .map(each -> new RetentionSnapshotCount(each.getKey(), labels.getOrDefault(each.getKey(), each
                        .getKey()), each.getValue()))
                .toList();
        return new RetentionSnapshotPreview(preview.snapshots(), counts, preview.files(), preview.bytes());
    }

    /**
     * 보류를 걸 때 따로 보관한 사본의 목록. 내용은 없다: 종류, 대상 번호, 뜬 시각, 칸 수, 파일 수, 열람 제한 표시. 보류가 끝나 파기했으면 비어 있다.
     */
    @GetMapping(BASE + "/{id}/snapshots")
    List<RetentionSnapshotView> snapshots(@PathVariable long id) {
        if (holds.find(id)
                .isEmpty()) {
            throw new NotFoundException();
        }
        Map<String, String> labels = typeLabels();
        return holds.snapshots(id)
                .stream()
                .map(snapshot -> toView(snapshot, labels))
                .toList();
    }

    /**
     * 사본 하나를 연다. 열 때마다 감사 로그 {@code retention.hold.view-snapshot}와 개인정보 열람 기록에 남는다. 열람 제한 사본은 사유({@code reason})가 꼭 있다.
     * 응답은 저장하지 않는다.
     */
    @GetMapping(BASE + "/{id}/snapshots/{snapshotId}")
    @PersonalDataMenu(value = RetentionHoldOperations.TARGET, superAdminScreen = true)
    ResponseEntity<RetentionSnapshotContent> snapshot(@PathVariable long id, @PathVariable long snapshotId,
            @RequestParam(required = false) @Nullable String reason) {
        RetainedSnapshot.Content content = holds.openSnapshot(id, snapshotId, reason);
        List<RetentionSnapshotField> fields = new ArrayList<>();
        for (RetainedField field : content.fields()) {
            fields.add(new RetentionSnapshotField(text(field.labelKey()), field.value()));
        }
        List<RetentionSnapshotFileView> files = content.files()
                .stream()
                .map(file -> new RetentionSnapshotFileView(file.id(), file.originalName(), file.contentType(), file
                        .sizeBytes(), file.sha256()))
                .toList();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RetentionSnapshotContent(toView(content.snapshot(), typeLabels()), fields, files));
    }

    /**
     * 사본의 파일 하나를 풀어 준다. 감사 로그 {@code retention.hold.view-snapshot-file}과 개인정보 열람 기록에 남는다. 열람 제한 사본은 사유가 꼭 있고 화면은 먼저 흐리게
     * 보인다({@code blurFirst}). 응답은 저장하지 않는다.
     */
    @GetMapping(BASE + "/{id}/snapshots/{snapshotId}/files/{fileId}")
    @PersonalDataMenu(value = RetentionHoldOperations.TARGET, superAdminScreen = true)
    ResponseEntity<RetentionSnapshotFileContent> snapshotFile(@PathVariable long id, @PathVariable long snapshotId,
            @PathVariable long fileId, @RequestParam(required = false) @Nullable String reason) {
        RetentionHoldOperations.OpenedSnapshotFile opened = holds.openSnapshotFile(id, snapshotId, fileId, reason);
        RetainedSnapshot snapshot = opened.snapshot();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RetentionSnapshotFileContent(snapshot.targetType(), snapshot.targetId(), opened.file()
                        .id(),
                        opened.file()
                                .originalName(),
                        opened.file()
                                .contentType(),
                        snapshot.restricted(), Base64.getEncoder()
                                .encodeToString(opened.content())));
    }

    /**
     * 수사기관 제출용 내보내기: 보류의 사본 전체(칸과 풀어 낸 파일)와 목록({@code manifest.json}: SHA-256, 뜬 시각, 보류 번호·근거 번호, 내보낸 사람·사유)을 ZIP 하나로
     * 준다. 사유({@code reason})가 꼭 있고, 감사 로그 {@code retention.hold.export-snapshot}과 개인정보 내려받기 기록에 남는다.
     */
    @GetMapping(BASE + "/{id}/snapshots/export")
    @PersonalDataMenu(value = RetentionHoldOperations.TARGET, action = PermissionAction.EXPORT, superAdminScreen = true)
    PersonalDataExport exportSnapshots(@PathVariable long id, @RequestParam String reason,
            @CurrentAdmin AdminPrincipal admin) {
        RetentionHoldOperations.SnapshotExport export = holds.exportSnapshots(id, reason);
        Map<String, String> labels = typeLabels();
        byte[] zip = HoldSnapshotZip.write(export, reason, admin.username(), this::text, type -> labels
                .getOrDefault(type, type));
        List<String> refs = export.snapshots()
                .stream()
                .map(each -> each.snapshot()
                        .targetType() + ":"
                        + each.snapshot()
                                .targetId())
                .distinct()
                .toList();
        return new PersonalDataExport("hold-" + id + "-snapshots.zip", MediaType.parseMediaType("application/zip"),
                zip, refs);
    }

    private Map<String, String> typeLabels() {
        return types().stream()
                .collect(Collectors.toMap(RetentionHoldTypeView::type, RetentionHoldTypeView::label));
    }

    private static RetentionSnapshotView toView(RetainedSnapshot snapshot, Map<String, String> labels) {
        return new RetentionSnapshotView(snapshot.id(), snapshot.targetType(), labels.getOrDefault(snapshot
                .targetType(), snapshot.targetType()), snapshot.targetId(), snapshot.via(), snapshot.memberId(),
                snapshot.writtenAt(), snapshot.capturedAt(), snapshot.fieldCount(), snapshot.fileCount(), snapshot
                        .fileBytes(),
                snapshot.restricted());
    }

    /**
     * 만료일을 바꾼다(연장).
     */
    @PostMapping(BASE + "/{id}/extend")
    RetentionHoldView extend(@PathVariable long id, @Valid @RequestBody RetentionHoldExtendRequest body) {
        return toView(holds.extend(id, body.expiresOn(), body.reason(), body.version()));
    }

    /**
     * 보류를 해제한다.
     */
    @PostMapping(BASE + "/{id}/release")
    RetentionHoldView release(@PathVariable long id, @Valid @RequestBody RetentionHoldReleaseRequest body) {
        return toView(holds.release(id, body.reason(), body.version()));
    }

    /**
     * 본인 통지의 기록을 고친다: 수사기관의 답, "수사기관이 통지해도 된다고 확인함", 통지 기록.
     */
    @PostMapping(BASE + "/{id}/notice")
    RetentionHoldView notice(@PathVariable long id, @Valid @RequestBody RetentionNoticeRequest body) {
        return toView(holds.recordNotice(id, body.answer(), body.permitted(), body.record(), body.version()));
    }

    /**
     * 보전조치의 결과를 수사기관에 통보한 날과 메모를 적는다(형사소송법 제215조의2 ⑤). 근거가 법령상 보존 의무인 보류만 받는다.
     */
    @PostMapping(BASE + "/{id}/agency-notice")
    RetentionHoldView agencyNotice(@PathVariable long id, @Valid @RequestBody RetentionAgencyNoticeRequest body) {
        return toView(holds.recordAgencyNotice(id, body.agencyNotifiedOn(), body.agencyNote(), body.version()));
    }

    /**
     * 본인에게 보낼 통지 메일을 미리 본다. 글은 메시지 키로 고정돼 있다.
     */
    @GetMapping(BASE + "/{id}/notice/preview")
    RetentionNoticePreview noticePreview(@PathVariable long id) {
        MailMessage message = notices().preview(id);
        return new RetentionNoticePreview(message.to(), message.subject(), message.text());
    }

    /**
     * 본인에게 통지 메일을 보낸다. 보낸 시각과 관리자가 보류에 적히고 감사 로그에 남는다.
     */
    @PostMapping(BASE + "/{id}/notice/send")
    RetentionHoldView noticeSend(@PathVariable long id, @Valid @RequestBody RetentionVersionRequest body) {
        return toView(notices().send(id, body.version()));
    }

    /**
     * 보류 대상 본인의 열람 요구를 받은 날, 받은 경로, 처리 메모, 답한 날을 정보주체 요구 기록에 적는다. 응답의 기한은 받은 날부터 10일이다. 그 보류의 가장 최근 요구가 열려 있으면 그것을 고치고,
     * 해제한 보류에는 새 요구를 적지 않는다.
     */
    @PostMapping(BASE + "/{id}/access-request")
    RetentionHoldView accessRequest(@PathVariable long id, @Valid @RequestBody RetentionAccessRequest body) {
        RetentionHold hold = holds.find(id)
                .orElseThrow(NotFoundException::new);
        requests.recordForHold(id, subjectRef(hold), body.requestedOn(), body.channel(), body.note(), body
                .answeredOn(), hold.releasedAt() == null);
        return toView(hold);
    }

    private RetentionHoldView toView(RetentionHold hold) {
        Map<String, String> labels = types().stream()
                .collect(Collectors.toMap(RetentionHoldTypeView::type, RetentionHoldTypeView::label));
        return toView(hold, holds.today(), holds.extendable(List.of(hold)), labels, ledger.ofHolds(List.of(hold.id())),
                requests.ofHolds(List.of(
                        hold.id())));
    }

    /** 보류 대상 본인의 참조. 회원이면 {@code member:<id>}, 접속 로그 보전은 사람이 아니라 없다. */
    private static @Nullable String subjectRef(RetentionHold hold) {
        if (RetentionHoldOperations.ACCESS_LOG_TYPE.equals(hold.targetType())) {
            return null;
        }
        return hold.targetType() + ":" + hold.targetId();
    }

    private RetentionHoldNotices notices() {
        RetentionHoldNotices found = notices;
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    private RetentionHoldView toView(RetentionHold hold, LocalDate today, Set<Long> extendable,
            Map<String, String> labels,
            List<PrivacyProvision> provisions, List<PrivacyRequest> accessRequests) {
        RetentionHold.Legal legal = hold.legal();
        RetentionHold.Notice notice = hold.notice();
        RetentionHold.LogScope logScope = hold.logScope();
        return new RetentionHoldView(hold.id(), hold.targetType(), labels.getOrDefault(hold.targetType(),
                hold.targetType()), hold.targetId(), hold.periodFrom(), hold.periodTo(), hold.basis(),
                text(hold
                        .basis()
                        .labelKey()),
                hold.reason(),
                hold.reference(), hold.expiresOn(), hold.activeOn(today), extendable.contains(hold.id()),
                hold.createdByName(), hold.createdAt(),
                hold.extendedAt(), hold.releasedAt(), hold.releasedByName(), hold.version(), legal.reasonType(),
                legal.legalBasis(), legal.issuedOn(), legal.secrecy(), legal.consentItems()
                        .stream()
                        .sorted()
                        .toList(),
                notice.answer(), notice.permitted(), notice.record(), notice.sentAt(), notice.sentByName(), hold
                        .noticeMissing() || hold.noticeMissingAfterEnd(today),
                RetentionHoldNotices.allowed(hold, today) && notices != null && notices.supports(hold
                        .targetType()),
                accessRequests.stream()
                        .map(RetentionHoldController::toAccessView)
                        .toList(),
                hold.noticeExpectedAfterEnd(),
                logScope == null ? null : logScope.from(), logScope == null
                        ? null
                        : logScope.to(),
                logScope == null ? null : logScope.ip(), hold.investigation(), List.copyOf(provisions),
                hold.agencyNotice()
                        .notifiedOn(),
                hold.agencyNotice()
                        .note());
    }

    private static HoldAccessRequestView toAccessView(PrivacyRequest request) {
        return new HoldAccessRequestView(request.id(), request.receivedOn(), request.channel(), request.dueOn(),
                request.requestDetail(), request.notifiedOn(), request.closed(),
                !request.closed() || PrivacyRequests.HOLD_NOTICE_METHOD.equals(request
                        .noticeMethod()));
    }

    private String text(String key) {
        String value = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return value == null ? key : value;
    }

    private RetentionHoldTypeView toView(RetentionHoldType type) {
        String label = messages.getMessage(type.labelKey(), null, type.labelKey(), KaslLocales.ADMIN_LOCALE);
        return new RetentionHoldTypeView(type.type(), label == null ? type.labelKey() : label, type.memberScope());
    }

    /**
     * 보류 등록 요청.
     *
     * @param targetType
     *            대상의 종류
     * @param targetId
     *            대상의 id
     * @param periodFrom
     *            회원 보류의 기간 시작(포함)
     * @param periodTo
     *            회원 보류의 기간 끝(포함)
     * @param basis
     *            근거(필수). 영장·법원 명령과 법령상 보존 의무는 걸 때 사본을 뜬다
     * @param reason
     *            까닭
     * @param reference
     *            근거 문서의 번호
     * @param expiresOn
     *            만료일
     */
    public record RetentionHoldRequest(@NotBlank @Size(max = 50) String targetType, @Nullable @Positive Long targetId,
            @Nullable LocalDate periodFrom, @Nullable LocalDate periodTo, @NotNull RetentionHoldBasis basis,
            @NotBlank @Size(max = 500) String reason,
            @Nullable @Size(max = 200) String reference, @NotNull LocalDate expiresOn,
            @Nullable RetentionHoldReasonType reasonType, @Nullable @Size(max = 200) String legalBasis,
            @Nullable LocalDate issuedOn, @Nullable Boolean secrecy,
            @Nullable List<@NotNull RetentionConsentItem> consentItems, @Nullable @Size(max = 500) String noticeAnswer,
            @Nullable Boolean noticePermitted, @Nullable @Size(max = 500) String noticeRecord,
            @Nullable Instant logFrom,
            @Nullable Instant logTo, @Nullable @Size(max = 45) String logIp, @Nullable @Size(max = 500) String scope,
            @Nullable @Size(max = 500) String accessHandling, @Nullable @Size(max = 200) String noticePlan,
            @Nullable Boolean releaseContactRequested, @Nullable RetentionDisclosure disclosure,
            @Nullable RetentionConsentNotice consentNotice, @Nullable @Size(max = 500) String choiceReason) {
    }

    /**
     * 본인 통지의 기록.
     *
     * @param answer
     *            본인에게 알려도 되는지에 대한 수사기관의 답
     * @param permitted
     *            "수사기관이 통지해도 된다고 확인함"
     * @param record
     *            통지의 기록(보냈는지, 보내지 않은 까닭)
     * @param version
     *            읽었을 때의 버전
     */
    public record RetentionNoticeRequest(@Nullable @Size(max = 500) String answer, boolean permitted,
            @Nullable @Size(max = 500) String record, @NotNull Long version) {
    }

    /**
     * 보전조치의 결과를 수사기관에 통보한 기록의 요청.
     *
     * @param agencyNotifiedOn
     *            통보한 날(한국 시간)
     * @param agencyNote
     *            통보 방법과 받은 기관 같은 짧은 메모. 비워도 된다
     * @param version
     *            읽었을 때의 버전
     */
    public record RetentionAgencyNoticeRequest(@NotNull LocalDate agencyNotifiedOn,
            @Nullable @Size(max = 500) String agencyNote, @NotNull Long version) {
    }

    /**
     * 버전만 받는 요청(통지 보내기).
     *
     * @param version
     *            읽었을 때의 버전
     */
    public record RetentionVersionRequest(@NotNull Long version) {
    }

    /**
     * 본인의 열람 요구.
     *
     * @param requestedOn
     *            요구를 받은 날(한국 시간)
     * @param note
     *            처리 메모
     * @param answeredOn
     *            답한 날. 아직 답하지 않았으면 비운다
     * @param channel
     *            받은 경로. 비우면 "기록하지 않음"
     */
    public record RetentionAccessRequest(@NotNull LocalDate requestedOn, @Nullable @Size(max = 500) String note,
            @Nullable LocalDate answeredOn, PrivacyRequest.@Nullable Channel channel) {
    }

    /**
     * 본인에게 보낼 통지 메일의 미리 보기.
     *
     * @param to
     *            받는 주소
     * @param subject
     *            제목
     * @param text
     *            글(평문)
     */
    public record RetentionNoticePreview(String to, String subject, String text) {
    }

    /**
     * 사이트의 운영 주체와 그에 따른 화면의 구성.
     *
     * @param operatorKind
     *            운영 주체. 모르면 {@code UNKNOWN}
     * @param preservationRequestWarning
     *            법령상 보존 의무(보전요청)를 고를 때 "보전요청 대상이 아닐 수 있다"를 경고할지(영리가 아니거나 모른다)
     * @param otherDefaultExpiresOn
     *            근거가 "기타"인 보류의 기본 만료일(오늘 + 90일)
     * @param maxExpiresOn
     *            고를 수 있는 가장 늦은 만료일(오늘 + 1년, 다시 확인하는 주기)
     */
    public record RetentionProfileView(RetentionSiteProfile.OperatorKind operatorKind,
            boolean preservationRequestWarning, LocalDate otherDefaultExpiresOn, LocalDate maxExpiresOn) {
    }

    /**
     * 만료일 변경 요청.
     *
     * @param expiresOn
     *            새 만료일
     * @param reason
     *            사유
     * @param version
     *            읽었을 때의 버전
     */
    public record RetentionHoldExtendRequest(@NotNull LocalDate expiresOn, @NotBlank @Size(max = 500) String reason,
            @NotNull Long version) {
    }

    /**
     * 해제 요청.
     *
     * @param reason
     *            사유
     * @param version
     *            읽었을 때의 버전
     */
    public record RetentionHoldReleaseRequest(@NotBlank @Size(max = 500) String reason, @NotNull Long version) {
    }

    /**
     * 보류 하나.
     *
     * @param id
     *            보류의 id
     * @param targetType
     *            대상의 종류
     * @param targetTypeLabel
     *            종류의 표시 이름
     * @param targetId
     *            대상의 id
     * @param periodFrom
     *            회원 보류의 기간 시작
     * @param periodTo
     *            회원 보류의 기간 끝
     * @param basis
     *            근거
     * @param basisLabel
     *            근거의 표시 이름
     * @param reason
     *            까닭
     * @param reference
     *            근거 문서의 번호
     * @param expiresOn
     *            만료일
     * @param active
     *            지금 살아 있는지(해제하지 않았고 만료되지 않았다)
     * @param extendable
     *            만료일을 바꿀 수 있는지. 살아 있는 보류이거나, 백업에서 복원한 뒤 며칠 동안은 만료된 보류도
     * @param createdByName
     *            등록한 관리자
     * @param createdAt
     *            등록한 시각
     * @param extendedAt
     *            마지막으로 만료일을 바꾼 시각
     * @param releasedAt
     *            해제한 시각
     * @param releasedByName
     *            해제한 관리자
     * @param version
     *            버전
     * @param reasonType
     *            근거가 "기타"일 때의 사유 유형
     * @param legalBasis
     *            근거 법령
     * @param issuedOn
     *            영장·법원 명령의 발부일
     * @param secrecy
     *            비밀유지 요청이 있는지(영장·법원 명령, 법령상 보존 의무)
     * @param consentItems
     *            영장·요청서에 포함됐다고 표시한 동의 기반 항목
     * @param noticeAnswer
     *            본인 통지에 대한 수사기관의 답
     * @param noticePermitted
     *            수사기관이 통지해도 된다고 확인했는지
     * @param noticeRecord
     *            통지 기록
     * @param noticeSentAt
     *            화면에서 통지를 보낸 시각
     * @param noticeSentByName
     *            통지를 보낸 관리자
     * @param noticeMissing
     *            비밀유지 요청이 없는데 통지 기록이 비어 있는지, 또는 끝난 보류인데 알릴 것으로 정했고 통지 기록이 없는지(목록이 표시한다)
     * @param noticeSendable
     *            지금 "본인에게 통지 보내기"를 할 수 있는지
     * @param accessRequests
     *            보류 중에 받은 본인의 열람 요구(정보주체 요구 기록, 받은 날 순서)
     * @param noticeExpectedAfterEnd
     *            끝난 뒤에 본인에게 알릴 것으로 정한 보류인지. 해제 대화상자와 끝난 보류의 통지 기록이 쓴다
     * @param logFrom
     *            접속 로그 보전의 시작(포함)
     * @param logTo
     *            접속 로그 보전의 끝(제외)
     * @param logIp
     *            접속 로그 보전의 IP
     * @param investigation
     *            수사기관과 맞춘 것과 운영자의 선택
     * @param provisions
     *            수사기관에 넘긴 자료의 기록
     * @param agencyNotifiedOn
     *            보전조치의 결과를 수사기관에 통보한 날(법령상 보존 의무). 적지 않았으면 {@code null}
     * @param agencyNoticeNote
     *            그 통보의 메모. 없으면 {@code null}
     */
    public record RetentionHoldView(long id, String targetType, String targetTypeLabel, long targetId,
            @Nullable LocalDate periodFrom, @Nullable LocalDate periodTo, RetentionHoldBasis basis, String basisLabel,
            String reason, @Nullable String reference,
            LocalDate expiresOn, boolean active, boolean extendable, String createdByName, Instant createdAt,
            @Nullable Instant extendedAt, @Nullable Instant releasedAt, @Nullable String releasedByName,
            long version, @Nullable RetentionHoldReasonType reasonType, @Nullable String legalBasis,
            @Nullable LocalDate issuedOn, @Nullable Boolean secrecy, List<RetentionConsentItem> consentItems,
            @Nullable String noticeAnswer, boolean noticePermitted, @Nullable String noticeRecord,
            @Nullable Instant noticeSentAt, @Nullable String noticeSentByName, boolean noticeMissing,
            boolean noticeSendable, List<HoldAccessRequestView> accessRequests, boolean noticeExpectedAfterEnd,
            @Nullable Instant logFrom, @Nullable Instant logTo, @Nullable String logIp,
            RetentionHold.Investigation investigation, List<PrivacyProvision> provisions,
            @Nullable LocalDate agencyNotifiedOn, @Nullable String agencyNoticeNote) {
    }

    /**
     * 보류에 이어진 열람 요구 하나.
     *
     * @param id
     *            정보주체 요구의 id
     * @param requestedOn
     *            받은 날
     * @param channel
     *            받은 경로
     * @param deadline
     *            열람하게 하거나 그 사유를 알려야 하는 마지막 날(받은 날 + 10일)
     * @param note
     *            처리 메모
     * @param answeredOn
     *            답한 날. 답하지 않았으면 {@code null}
     * @param closed
     *            종결했는지
     * @param editableHere
     *            이 화면에서 고칠 수 있는지(요구 기록 화면에서 결과를 알린 요구는 그 화면에서만 본다)
     */
    public record HoldAccessRequestView(long id, LocalDate requestedOn, PrivacyRequest.Channel channel,
            LocalDate deadline, @Nullable String note, @Nullable LocalDate answeredOn, boolean closed,
            boolean editableHere) {
    }

    /**
     * 수사기관에 자료를 넘긴 기록의 요청. 고르는 값은 기본값이 없다. 제공 대장의 한 행(제3자 제공, 제공함)이 된다.
     *
     * @param providedOn
     *            넘긴 날
     * @param recipient
     *            받은 기관
     * @param recipientContact
     *            받은 기관의 담당자(소속·이름·전화)
     * @param purpose
     *            목적(예: 범죄 수사)
     * @param items
     *            넘긴 항목과 범위
     * @param requestType
     *            영장, 임의제출
     * @param basisItem
     *            임의제출의 근거(개인정보 보호법 제18조 ②의 호). 영장이면 비운다
     * @param legalBasisNote
     *            근거 조문. 임의제출이면 꼭 있다
     * @param limitationRequest
     *            받는 자에게 요청한 이용 제한·안전 조치(제18조 ⑤). 임의제출이면 꼭 있다
     * @param visibility
     *            본인의 열람에서 보일지
     * @param hiddenBasis
     *            숨기는 법적 근거
     * @param choiceReason
     *            고른 까닭
     * @param scopes
     *            더할 대상 구역. 보류 대상이 정보주체 기록이면 그 기록은 저절로 들어간다
     */
    public record RetentionProvisionRequest(@Nullable LocalDate providedOn, @Nullable @Size(max = 200) String recipient,
            @Nullable @Size(max = 200) String recipientContact, @Nullable @Size(max = 500) String purpose,
            @Nullable @Size(max = 500) String items, @Nullable RequestType requestType,
            @Nullable Integer basisItem, @Nullable @Size(max = 500) String legalBasisNote,
            @Nullable @Size(max = 500) String limitationRequest, @Nullable Visibility visibility,
            @Nullable @Size(max = 500) String hiddenBasis, @Nullable @Size(max = 500) String choiceReason,
            @Nullable @Size(max = 9) List<ProvisionLedger.ScopeForm> scopes) {
    }

    /**
     * 보류를 걸 수 있는 대상의 종류 하나.
     *
     * @param type
     *            종류의 이름
     * @param label
     *            표시 이름
     * @param memberScope
     *            회원을 가리키는 종류인지(기간을 둘 수 있다)
     */
    public record RetentionHoldTypeView(String type, String label, boolean memberScope) {
    }

    /**
     * 보류 대상을 찾은 결과 하나.
     *
     * @param type
     *            대상의 종류
     * @param id
     *            대상의 id
     * @param label
     *            대상을 알아볼 이름. 없으면 빈 문자열
     * @param author
     *            글쓴이. 없으면 {@code null}
     * @param date
     *            작성·가입·접수한 날. 없으면 {@code null}
     * @param status
     *            상태의 이름. 없으면 {@code null}
     * @param detail
     *            함께 보일 것. 없으면 {@code null}
     */
    public record RetentionHoldCandidateView(String type, long id, String label, @Nullable String author,
            @Nullable LocalDate date, @Nullable String status, @Nullable String detail)
            implements
                PersonalDataView {

        static RetentionHoldCandidateView of(String type, RetentionHoldCandidate found, MessageSource messages) {
            return new RetentionHoldCandidateView(type, found.id(), found.label(), found.author(), found.date(), found
                    .status(messages), found.detail());
        }

        @Override
        public String subjectRef() {
            return type + ":" + id;
        }
    }

    /**
     * 등록하면 따로 보관할 내용의 미리 보기.
     *
     * @param snapshots
     *            보관하는 보류인지(근거가 영장·법원 명령이나 법령상 보존 의무)
     * @param counts
     *            종류별 수
     * @param files
     *            함께 보관할 파일 수
     * @param bytes
     *            그 크기의 합
     */
    public record RetentionSnapshotPreview(boolean snapshots, List<RetentionSnapshotCount> counts, int files,
            long bytes) {
    }

    /**
     * 종류 하나의 사본 수.
     *
     * @param type
     *            종류
     * @param label
     *            종류의 표시 이름
     * @param count
     *            수
     */
    public record RetentionSnapshotCount(String type, String label, long count) {
    }

    /**
     * 보류의 사본 하나(내용 없이).
     *
     * @param id
     *            사본의 id
     * @param targetType
     *            대상의 종류
     * @param targetTypeLabel
     *            종류의 표시 이름
     * @param targetId
     *            대상의 번호
     * @param via
     *            대상에 직접 건 보류로 떴는지, 회원 보류가 함께 떴는지
     * @param memberId
     *            쓴 회원. 없으면 {@code null}
     * @param writtenAt
     *            쓴 시각. 모르면 {@code null}
     * @param capturedAt
     *            뜬 시각
     * @param fieldCount
     *            칸 수
     * @param fileCount
     *            파일 수
     * @param fileBytes
     *            파일 크기의 합
     * @param restricted
     *            열람 제한(불법촬영물 등 신고로 지운 대상): 사유를 적어야 열리고 그림은 먼저 흐리게 보인다
     */
    public record RetentionSnapshotView(long id, String targetType, String targetTypeLabel, long targetId,
            RetainedSnapshot.Via via, @Nullable Long memberId, @Nullable Instant writtenAt, Instant capturedAt,
            int fieldCount, int fileCount, long fileBytes, boolean restricted) {
    }

    /**
     * 연 사본.
     *
     * @param snapshot
     *            요약
     * @param fields
     *            칸
     * @param files
     *            파일(내용 없이)
     */
    public record RetentionSnapshotContent(RetentionSnapshotView snapshot, List<RetentionSnapshotField> fields,
            List<RetentionSnapshotFileView> files) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return snapshot.targetType() + ":" + snapshot.targetId();
        }
    }

    /**
     * 사본의 칸 하나.
     *
     * @param label
     *            칸 이름
     * @param value
     *            값
     */
    public record RetentionSnapshotField(String label, String value) {
    }

    /**
     * 사본의 파일 하나(내용 없이).
     *
     * @param id
     *            사본 파일의 id
     * @param name
     *            원래 파일 이름
     * @param contentType
     *            형식
     * @param sizeBytes
     *            크기
     * @param sha256
     *            원본의 SHA-256
     */
    public record RetentionSnapshotFileView(long id, String name, String contentType, long sizeBytes, String sha256) {
    }

    /**
     * 풀어 낸 사본 파일 하나. 응답은 저장하지 않는다({@code no-store}).
     *
     * @param targetType
     *            대상의 종류
     * @param targetId
     *            대상의 번호
     * @param id
     *            사본 파일의 id
     * @param name
     *            원래 파일 이름
     * @param contentType
     *            형식
     * @param blurFirst
     *            화면이 먼저 흐리게 보이고 한 번 더 눌러야 원본을 보인다(열람 제한 사본)
     * @param content
     *            원본(Base64)
     */
    public record RetentionSnapshotFileContent(String targetType, long targetId, long id, String name,
            String contentType, boolean blurFirst, String content) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return targetType + ":" + targetId;
        }
    }
}
