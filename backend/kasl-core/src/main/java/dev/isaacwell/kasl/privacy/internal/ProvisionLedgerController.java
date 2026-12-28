package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.audit.ExportPeriod;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.BasisArticle;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.PrivacyFeature;
import dev.isaacwell.kasl.privacy.PrivacyProvision;
import dev.isaacwell.kasl.privacy.PrivacyProvision.RequestType;
import dev.isaacwell.kasl.privacy.PrivacyProvision.ProvisionStatus;
import dev.isaacwell.kasl.privacy.PrivacyProvision.UseType;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Visibility;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.privacy.ProvisionRecipient;
import dev.isaacwell.kasl.privacy.ProvisionRecipient.ConsentSource;
import dev.isaacwell.kasl.privacy.ProvisionRecipient.Delivery;
import dev.isaacwell.kasl.privacy.ProvisionRecipients;
import dev.isaacwell.kasl.review.internal.Csv;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개인정보 제공 기록·대장 API ({@code /api/admin/privacy-provisions}). 최고관리자 전용이고 재인증이 필요하다. 자동 삭제 보류 화면에서 넘긴 자료도 여기에 함께 적힌다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class ProvisionLedgerController {

    /** API의 주소. */
    public static final String BASE = "/api/admin/privacy-provisions";

    private static final String LABEL = "kasl.privacy.provision.";

    private final ProvisionLedger ledger;

    private final MessageSource messages;

    /**
     * @param ledger
     *            제공 대장
     * @param messages
     *            내려받기 머리글의 문구
     */
    public ProvisionLedgerController(ProvisionLedger ledger, MessageSource messages) {
        this.ledger = ledger;
        this.messages = messages;
    }

    /**
     * 화면이 기대는 값: 근거(조문과 호)와 고를 수 있는지(공공기관 전용인 호는 늘 고를 수 없다), 목록에서만 고르는지, 근거 조문·판단 글이 꼭 있는지, 제공 동의를 이 사이트에서 받을 수 있는 정보주체
     * 종류.
     */
    @GetMapping(BASE + "/profile")
    ProvisionProfile profile() {
        List<ProvisionBasisView> bases = new ArrayList<>();
        for (BasisArticle article : BasisArticle.values()) {
            if (!article.hasItem()) {
                bases.add(new ProvisionBasisView(article, null, false, false, true, article.article17(), false, article
                        .judgementFields(null)));
                continue;
            }
            for (Integer item : article.items()) {
                boolean publicOnly = article.publicOnly(item);
                bases.add(new ProvisionBasisView(article, item, publicOnly, false, !publicOnly, article.article17(),
                        article
                                .requiresNote(item),
                        article.judgementFields(item)));
                if (article == BasisArticle.A17_1_2 && item == ComplianceDefaults.COLLECTION_CONTRACT_ITEM - 1) {
                    // 제15조 ① 4호(계약)로 모은 정보는 동의 없이 제공할 수 없다(통합 안내서). 고를 수 없는 줄로 보여 화면이 그 이유를 알린다
                    bases.add(new ProvisionBasisView(article, ComplianceDefaults.COLLECTION_CONTRACT_ITEM, false, true,
                            false,
                            true, false, List.of()));
                }
            }
        }
        List<String> consentKinds = ledger.subjects()
                .kinds()
                .stream()
                .filter(kind -> kind.consents()
                        .isPresent())
                .map(DataSubjectKind::type)
                .toList();
        return new ProvisionProfile(bases, consentKinds, ledger.today(), ledger.retentionYears());
    }

    // ---- 제공받는 자 목록 ----

    /** 제공받는 자 목록(쓰는 중인 것 먼저). */
    @GetMapping(BASE + "/recipients")
    List<ProvisionRecipient> recipients() {
        return ledger.recipients()
                .list();
    }

    /** 목록 항목 하나. */
    @GetMapping(BASE + "/recipients/{id}")
    ProvisionRecipient recipient(@PathVariable long id) {
        return ledger.recipients()
                .find(id)
                .orElseThrow(NotFoundException::new);
    }

    /** 목록에 적는다. */
    @PostMapping(BASE + "/recipients")
    ResponseEntity<ProvisionRecipient> registerRecipient(@Valid @RequestBody RecipientRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ledger.recipients()
                        .register(body.toForm()));
    }

    /** 목록 항목을 고친다. 사유가 꼭 있다. 제17조 ② 1~5호의 사항이 바뀌면 버전이 오른다. */
    @PutMapping(BASE + "/recipients/{id}")
    ProvisionRecipient updateRecipient(@PathVariable long id, @Valid @RequestBody RecipientRequest body) {
        return ledger.recipients()
                .update(id, body.toForm(), body.version(), body.reason());
    }

    /** 목록 항목을 끝낸다(끝난 날과 사유). */
    @PostMapping(BASE + "/recipients/{id}/end")
    ProvisionRecipient endRecipient(@PathVariable long id, @Valid @RequestBody RecipientEndRequest body) {
        return ledger.recipients()
                .end(id, body.endedOn(), body.reason(), body.version());
    }

    /**
     * 이용·제공 내역 통지의 점검 표: 기간의 제3자 제공을 근거별로 묶고 통지에서 뺄 수 있는 후보를 표시한다.
     *
     * @param from
     *            첫날. 없으면 끝날부터 1년
     * @param to
     *            끝날. 없으면 오늘
     */
    @GetMapping(BASE + "/notice-review")
    ProvisionLedger.NoticeReview noticeReview(@RequestParam(required = false) @Nullable LocalDate from,
            @RequestParam(required = false) @Nullable LocalDate to) {
        LocalDate end = to == null ? ledger.today() : to;
        LocalDate first = from == null
                ? end.minusYears(1)
                        .plusDays(1)
                : from;
        if (first.isAfter(end)) {
            throw InvalidInputException.of("from", "kasl.privacy.error.export-period");
        }
        return ledger.noticeReview(first, end);
    }

    /** 대장(최근 것부터). */
    @GetMapping(BASE)
    PageResponse<PrivacyProvision> list(PageRequestParams page) {
        return PageResponse.of(ledger.list(page.offset(), page.size()), page, ledger.count());
    }

    /** 한 줄. */
    @GetMapping(BASE + "/{id}")
    PrivacyProvision get(@PathVariable long id) {
        return ledger.find(id)
                .orElseThrow(NotFoundException::new);
    }

    /** 적는다. */
    @PostMapping(BASE)
    ResponseEntity<PrivacyProvision> record(@Valid @RequestBody ProvisionRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ledger.record(body.toForm(), null));
    }

    /** 고친다. 사유가 꼭 있다. */
    @PutMapping(BASE + "/{id}")
    PrivacyProvision update(@PathVariable long id, @Valid @RequestBody ProvisionRequest body) {
        return ledger.update(id, body.toForm(), body.version(), body.reason());
    }

    /** 같은 정기 제공의 회차들(제공한 날 순서). 회차가 하나뿐이면 그 행 하나다. */
    @GetMapping(BASE + "/{id}/series")
    SeriesView series(@PathVariable long id) {
        PrivacyProvision found = ledger.find(id)
                .orElseThrow(NotFoundException::new);
        return new SeriesView(ledger.series(found)
                .stream()
                .map(entry -> new SeriesItem(entry.id(), entry.providedOn()))
                .toList());
    }

    /**
     * "이 기록으로 다음 회차 적기"의 입력. 받은 곳, 목적, 근거, 항목, 제한 요청, 대상 구역을 복사하고 제공한 날과 묶음의 기준일·확인한 인원은 비운다. 저장하지 않는다. 화면이 고쳐
     * {@code POST}로 적는다({@code seriesOf}가 이어 준다).
     */
    @GetMapping(BASE + "/{id}/next")
    ProvisionRequest next(@PathVariable long id) {
        return ProvisionRequest.of(ledger.nextDraft(id));
    }

    /**
     * 묶음 구역의 명단을 다시 만든다. 같은 조건이나 새 조건과 새 기준일, 확인한 인원, 사유를 받는다.
     */
    @PostMapping(BASE + "/{id}/scopes/{scopeId}/rebuild")
    PrivacyProvision rebuild(@PathVariable long id, @PathVariable long scopeId,
            @Valid @RequestBody RebuildRequest body) {
        return ledger.rebuild(id, scopeId, body.condition(), body.asOf(), body.confirmedCount(), body.reason(), body
                .version());
    }

    /**
     * 기간의 대장을 CSV(UTF-8 BOM)로 내려받는다. 내려받은 사실이 사유와 함께 감사 로그에 남는다.
     *
     * @param from
     *            첫날(적은 날 기준, 포함). 없으면 끝날부터 1년
     * @param to
     *            끝날(포함). 없으면 오늘. 한 번에 1년까지다 ({@link ExportPeriod})
     * @param reason
     *            내려받는 사유
     */
    @GetMapping(BASE + "/export")
    ResponseEntity<ByteArrayResource> export(@RequestParam(required = false) @Nullable LocalDate from,
            @RequestParam(required = false) @Nullable LocalDate to,
            @RequestParam(required = false) @Nullable String reason) {
        LocalDate end = to == null ? ledger.today() : to;
        LocalDate first = from == null
                ? end.minus(ExportPeriod.MAX_LENGTH)
                        .plusDays(1)
                : from;
        if (first.isAfter(end)) {
            throw InvalidInputException.of("from", "kasl.privacy.error.export-period");
        }
        ExportPeriod period = ExportPeriod.of(first, end);
        LocalDate start = period.from();
        List<PrivacyProvision> rows = ledger.between(start, end);
        Csv csv = new Csv();
        csv.row(Arrays.stream(COLUMNS)
                .map(column -> (Object) text(LABEL + "column." + column))
                .toArray());
        for (PrivacyProvision row : rows) {
            csv.row(row.id(), text(LABEL + "use-type." + row.useType()), text(LABEL + "status." + row.status()), row
                    .requestedOn(), row.requester(), label("request-type.", row.requestType()),
                    row
                            .recipientOrg(),
                    row.recipientContact(), row.purpose(), basisLabel(row),
                    row.legalBasisNote(), row.items(), row.providedOn(), row
                            .periodNote(),
                    row.form(), row.limitationRequest(), subjects(row), label("visibility.", row
                            .visibility()),
                    row.createdByName(), KstTime.toDateTime(row.createdAt())
                            .format(CREATED_AT));
        }
        ledger.recordExport(reason, start, end, rows.size());
        String name = "privacy-provisions-" + start + "-" + end + ".csv";
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .cacheControl(CacheControl.noStore()
                        .cachePrivate())
                .header("Content-Disposition", ContentDisposition.attachment()
                        .filename(name)
                        .build()
                        .toString())
                .body(new ByteArrayResource(csv.bytes()));
    }

    /** "기록한 시각" 칸의 한국 시간. 표 계산 프로그램이 날짜와 시각으로 읽는 형식이다. */
    private static final DateTimeFormatter CREATED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String[] COLUMNS = {"id", "use-type", "status", "requested-on", "requester", "request-type",
            "recipient-org", "recipient-contact", "purpose", "legal-basis", "legal-basis-note", "items",
            "provided-on", "period-note", "form", "limitation-request", "subjects", "visibility",
            "created-by", "created-at"};

    /** 대상 구역을 한 칸의 글로: "회원 3명 / 회원 · 전체 (2026-01-01 기준 120명, 지금 118명) / 기록 밖: 설명 (원본: 위치)". */
    private String subjects(PrivacyProvision row) {
        List<String> parts = new ArrayList<>();
        for (PrivacyProvision.Scope scope : row.scopes()) {
            String type = scope.subjectType();
            String kind = type == null
                    ? ""
                    : ledger.subjects()
                            .find(type)
                            .map(found -> ledger.subjects()
                                    .label(found))
                            .orElse(type);
            parts.add(switch (scope.method()) {
                case PICKED -> text(LABEL + "subjects.picked", kind, scope.countNow());
                case GROUP -> text(LABEL + "subjects.group", String.valueOf(scope.conditionSummary()), String.valueOf(
                        scope.asOf()), String.valueOf(scope.countAtRecord()), scope.countNow());
                case UNLISTED -> text(LABEL + "subjects.unlisted", String.valueOf(scope.description()), String.valueOf(
                        scope.sourceLocation()));
            });
        }
        return String.join(" / ", parts);
    }

    private String basisLabel(PrivacyProvision row) {
        BasisArticle article = row.basisArticle();
        Integer item = row.basisItem();
        if (article == null) {
            return text(LABEL + "basis.none");
        }
        return item == null
                ? text(LABEL + "basis." + article.name())
                : text(LABEL + "basis." + article.name(), item);
    }

    private String text(String key, Object... arguments) {
        return Objects.requireNonNullElse(messages.getMessage(key, arguments, key, KaslLocales.ADMIN_LOCALE), key);
    }

    private @Nullable String label(String prefix, @Nullable Enum<?> value) {
        return value == null ? null : text(LABEL + prefix + value.name());
    }

    private String text(String key) {
        return Objects.requireNonNullElse(messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE), key);
    }

    /**
     * 화면이 기대는 값.
     *
     * @param bases
     *            근거(조문과 호). 공공기관 전용인 호는 {@code selectable}이 거짓이다(공공기관은 지원 대상이 아니다)
     * @param consentKinds
     *            제공 동의를 이 사이트에서 받을 수 있는 정보주체 종류(동의 확인이 붙은 종류)
     * @param today
     *            오늘(한국 날짜)
     * @param retentionYears
     *            제공 기록을 제공한 날부터 두는 해 수(사이트가 고른 값). 지나면 자동으로 파기된다
     */
    public record ProvisionProfile(List<ProvisionBasisView> bases, List<String> consentKinds, LocalDate today,
            int retentionYears) {
    }

    /**
     * 근거 하나.
     *
     * @param article
     *            근거 조문
     * @param item
     *            호(제17조 ① 2호면 제15조 ①의 호, 제18조 ②면 그 항의 호). 호가 없는 조문은 {@code null}
     * @param publicOnly
     *            공공기관만 쓸 수 있는지
     * @param contract
     *            제15조 ① 4호(계약)라 동의 없이 제공할 수 없는 줄인지(제17조 ① 2호에만 있다)
     * @param selectable
     *            고를 수 있는지(공공기관 전용이거나 계약이면 거짓)
     * @param listOnly
     *            제공받는 자 목록에서만 고르는지(제17조)
     * @param noteRequired
     *            근거 조문(다른 법률의 조문)이 꼭 있는지
     * @param judgementFields
     *            꼭 있는 판단 글의 칸
     */
    public record ProvisionBasisView(BasisArticle article, @Nullable Integer item, boolean publicOnly, boolean contract,
            boolean selectable, boolean listOnly, boolean noteRequired, List<String> judgementFields) {
    }

    /**
     * 목록 항목의 적기·고치기 요청. 각 값의 뜻은 {@link ProvisionRecipients.RecipientForm}.
     *
     * @param thirdPartyConfirmed
     *            위탁이 아닌 제3자 제공임을 확인했는지
     * @param name
     *            제공받는 자
     * @param contact
     *            연락처
     * @param purpose
     *            이용 목적
     * @param items
     *            제공 항목
     * @param recipientRetention
     *            보유·이용 기간
     * @param basisArticle
     *            근거 조문
     * @param basisItem
     *            근거의 호
     * @param legalBasisNote
     *            근거 조문(다른 법률)
     * @param basisJudgement
     *            판단 글
     * @param basisReason
     *            근거를 고른 사유
     * @param consentSource
     *            동의를 받는 곳
     * @param consentOutsideNote
     *            동의서가 있는 곳
     * @param refusalDisadvantageExists
     *            거부에 따른 불이익이 있는지
     * @param refusalDisadvantage
     *            불이익의 내용
     * @param subjectType
     *            대상 종류(비우면 사이트 기록 밖의 사람)
     * @param delivery
     *            제공 방식
     * @param deliveryReason
     *            제공 방식을 고른 사유
     * @param overseas
     *            국외 제공인지
     * @param visibility
     *            본인 열람에서 보일지
     * @param hiddenBasis
     *            숨기는 근거
     * @param startedOn
     *            시작일
     * @param reason
     *            고치는 사유(고칠 때 꼭 있다)
     * @param version
     *            행의 버전(고칠 때)
     */
    public record RecipientRequest(@Nullable Boolean thirdPartyConfirmed, @Nullable @Size(max = 200) String name,
            @Nullable @Size(max = 200) String contact, @Nullable @Size(max = 500) String purpose,
            @Nullable @Size(max = 500) String items, @Nullable @Size(max = 200) String recipientRetention,
            @Nullable BasisArticle basisArticle, @Nullable Integer basisItem,
            @Nullable @Size(max = 500) String legalBasisNote,
            @Nullable @Size(max = 4) Map<String, String> basisJudgement,
            @Nullable @Size(max = 500) String basisReason, @Nullable ConsentSource consentSource,
            @Nullable @Size(max = 500) String consentOutsideNote, @Nullable Boolean refusalDisadvantageExists,
            @Nullable @Size(max = 500) String refusalDisadvantage, @Nullable @Size(max = 50) String subjectType,
            @Nullable Delivery delivery, @Nullable @Size(max = 500) String deliveryReason, @Nullable Boolean overseas,
            @Nullable Visibility visibility, @Nullable @Size(max = 500) String hiddenBasis,
            @Nullable LocalDate startedOn, @Nullable @Size(max = 500) String reason, long version) {

        ProvisionRecipients.RecipientForm toForm() {
            return new ProvisionRecipients.RecipientForm(thirdPartyConfirmed, name, contact, purpose, items,
                    recipientRetention, basisArticle, basisItem, legalBasisNote, basisJudgement, basisReason,
                    consentSource, consentOutsideNote, refusalDisadvantageExists, refusalDisadvantage, subjectType,
                    delivery, deliveryReason, overseas, visibility, hiddenBasis, startedOn);
        }
    }

    /**
     * 목록 항목을 끝내는 요청.
     *
     * @param endedOn
     *            끝난 날(시작일부터 오늘까지)
     * @param reason
     *            사유
     * @param version
     *            행의 버전
     */
    public record RecipientEndRequest(@Nullable LocalDate endedOn, @Nullable @Size(max = 500) String reason,
            long version) {
    }

    /**
     * 적기·고치기 요청. 각 값의 뜻은 {@link ProvisionLedger.ProvisionForm}.
     *
     * @param requestedOn
     *            요청을 받은 날
     * @param requester
     *            요청한 곳
     * @param useType
     *            목적 외 이용·제3자 제공
     * @param status
     *            제공함·영장 요구·거절
     * @param requestType
     *            영장·임의제출
     * @param recipientOrg
     *            받은 기관
     * @param recipientContact
     *            받은 기관의 담당자
     * @param purpose
     *            목적
     * @param basisArticle
     *            근거 조문(영장 또는 제18조 ②. 제17조는 목록 항목에서)
     * @param basisItem
     *            근거의 호
     * @param legalBasisNote
     *            근거 조문
     * @param items
     *            항목과 범위
     * @param providedOn
     *            제공한 날
     * @param periodNote
     *            주기·기간
     * @param form
     *            제공 형태
     * @param limitationRequest
     *            받는 자에게 요청한 제한·안전 조치
     * @param scopes
     *            대상 구역(하나 이상)
     * @param seriesOf
     *            정기 제공의 앞 회차(적을 때만)
     * @param visibility
     *            본인 열람에서 보일지
     * @param hiddenBasis
     *            숨기는 법적 근거
     * @param choiceReason
     *            고른 까닭
     * @param recipientId
     *            제공받는 자 목록의 회차이면 그 항목. 받는 자·목적·항목·근거·열람 표시는 목록에서 복사한다
     * @param reason
     *            고치는 사유(고칠 때 꼭 있다)
     * @param version
     *            버전(고칠 때)
     */
    public record ProvisionRequest(@Nullable LocalDate requestedOn, @Nullable @Size(max = 200) String requester,
            @Nullable UseType useType, @Nullable ProvisionStatus status, @Nullable RequestType requestType,
            @Nullable @Size(max = 200) String recipientOrg,
            @Nullable @Size(max = 200) String recipientContact, @Nullable @Size(max = 500) String purpose,
            @Nullable BasisArticle basisArticle, @Nullable Integer basisItem,
            @Nullable @Size(max = 500) String legalBasisNote, @Nullable @Size(max = 500) String items,
            @Nullable LocalDate providedOn,
            @Nullable @Size(max = 200) String periodNote, @Nullable @Size(max = 200) String form,
            @Nullable @Size(max = 500) String limitationRequest,
            @Nullable @Size(max = PrivacyFeature.PROVISION_MAX_SCOPES) List<@Valid ScopeRequest> scopes,
            @Nullable Long seriesOf, @Nullable Visibility visibility, @Nullable @Size(max = 500) String hiddenBasis,
            @Nullable @Size(max = 500) String choiceReason, @Nullable Long recipientId,
            @Nullable @Size(max = 500) String reason, long version) {

        ProvisionLedger.ProvisionForm toForm() {
            return new ProvisionLedger.ProvisionForm(requestedOn, requester, useType, status, requestType,
                    recipientOrg, recipientContact, purpose, basisArticle, basisItem, legalBasisNote, items,
                    providedOn, periodNote, form, limitationRequest, scopes == null
                            ? null
                            : scopes.stream()
                                    .map(ScopeRequest::toForm)
                                    .toList(),
                    seriesOf, visibility, hiddenBasis, choiceReason, recipientId);
        }

        static ProvisionRequest of(ProvisionLedger.ProvisionForm form) {
            List<ProvisionLedger.ScopeForm> given = form.scopes();
            return new ProvisionRequest(form.requestedOn(), form.requester(), form.useType(), form.status(), form
                    .requestType(), form.recipientOrg(), form.recipientContact(), form.purpose(),
                    form.basisArticle(), form.basisItem(), form.legalBasisNote(), form.items(), form.providedOn(),
                    form.periodNote(), form.form(), form.limitationRequest(), given == null
                            ? null
                            : given.stream()
                                    .map(ScopeRequest::of)
                                    .toList(),
                    form.seriesOf(), form.visibility(), form.hiddenBasis(), form.choiceReason(), form.recipientId(),
                    null, 0);
        }
    }

    /**
     * 대상 구역 하나. 각 값의 뜻은 {@link ProvisionLedger.ScopeForm}.
     *
     * @param id
     *            고칠 때 있던 구역의 id
     * @param method
     *            고르는 방법(PICKED / GROUP / UNLISTED, 기본값 없음)
     * @param subjectType
     *            정보주체 종류
     * @param subjectRefs
     *            고른 사람의 참조
     * @param condition
     *            묶음의 조건 값
     * @param asOf
     *            묶음 명단의 기준일
     * @param confirmedCount
     *            묶음: 확인한 인원
     * @param description
     *            기록 밖의 사람: 누구인지
     * @param sourceLocation
     *            기록 밖의 사람: 원본 명단이 있는 곳
     * @param approxCount
     *            기록 밖의 사람: 대략의 인원
     */
    public record ScopeRequest(@Nullable Long id, PrivacyProvision.@Nullable ScopeMethod method,
            @Nullable @Size(max = 50) String subjectType,
            @Nullable @Size(max = PrivacyFeature.PROVISION_MAX_PICKED) List<String> subjectRefs,
            @Nullable @Size(max = 20) Map<String, String> condition, @Nullable LocalDate asOf,
            @Nullable Integer confirmedCount, @Nullable @Size(max = 500) String description,
            @Nullable @Size(max = 500) String sourceLocation, @Nullable Integer approxCount) {

        ProvisionLedger.ScopeForm toForm() {
            return new ProvisionLedger.ScopeForm(id, method, subjectType, subjectRefs, condition, asOf, confirmedCount,
                    description, sourceLocation, approxCount);
        }

        static ScopeRequest of(ProvisionLedger.ScopeForm form) {
            return new ScopeRequest(form.id(), form.method(), form.subjectType(), form.subjectRefs(), form.condition(),
                    form.asOf(), form.confirmedCount(), form.description(), form.sourceLocation(), form
                            .approxCount());
        }
    }

    /**
     * 명단 다시 만들기.
     *
     * @param condition
     *            새 조건(비우면 지금 조건)
     * @param asOf
     *            새 기준일
     * @param confirmedCount
     *            확인한 인원
     * @param reason
     *            사유
     * @param version
     *            버전
     */
    public record RebuildRequest(@Nullable @Size(max = 20) Map<String, String> condition, @Nullable LocalDate asOf,
            @Nullable Integer confirmedCount, @Nullable @Size(max = 500) String reason, long version) {
    }

    /**
     * 정기 제공의 회차들.
     *
     * @param items
     *            회차(제공한 날 순서)
     */
    public record SeriesView(List<SeriesItem> items) {
    }

    /**
     * 회차 하나.
     *
     * @param id
     *            대장 행 id
     * @param providedOn
     *            제공한 날
     */
    public record SeriesItem(long id, @Nullable LocalDate providedOn) {
    }

}
