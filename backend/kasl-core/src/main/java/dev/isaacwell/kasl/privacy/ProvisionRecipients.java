package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.PrivacyInputs.optionalText;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.require;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.requirePastDate;
import static dev.isaacwell.kasl.privacy.PrivacyInputs.requireText;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyRecipient;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Visibility;
import dev.isaacwell.kasl.privacy.ProvisionRecipient.ConsentSource;
import dev.isaacwell.kasl.privacy.ProvisionRecipient.Delivery;
import dev.isaacwell.kasl.privacy.internal.PrivacyAuditAction;
import dev.isaacwell.kasl.privacy.internal.ProvisionRecipientRepository.RecipientValues;
import dev.isaacwell.kasl.privacy.internal.ProvisionRecipientRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 제공받는 자 목록 (개인정보 보호법 제17조). 정기·약정 제공을 한 번 적어 두면 처리방침의 "제3자 제공" 절 ({@link #facts()}로 "갱신 필요"), 회원 동의
 * 항목({@link #siteConsentTerms(String)}), 대장의 회차, 본인 열람이 함께 읽는다.
 *
 * <p>
 * 근거는 기본값 없이 고르고 사유를 받는다. 제17조 ① 2호는 제15조 ① 2·3·5·6·7호로 모은 정보만이고 4호(계약)로 모은 정보는 막는다(통합 안내서 68쪽). 6호와 제17조 ④는 판단 글이 꼭
 * 있다. 제공 방식(회차마다·계속)도 기본값 없이 고르고 사유를 받는다(법이 정밀도를 정하지 않은 빈틈). 항목을 지우지 않고 끝낸다. 끝난 항목은 끝난 날 + 기록 보관 해 수가 지나고 이어진 회차가 없을 때
 * 지운다.
 */
@ModuleApi
public class ProvisionRecipients {

    /** 처리방침 사실의 이름 앞부분({@code third-party.recipient.<id>}). 값은 행의 버전이라 고치거나 끝내면 "갱신 필요"가 뜬다. */
    public static final String FACT_PREFIX = "third-party.recipient.";

    private final ProvisionRecipientRepository repository;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final TransactionTemplate transaction;

    private final DataSubjects subjects;

    private final Period retention;

    private final Clock clock;

    /**
     * @param repository
     *            저장소
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금 요청의 행위자
     * @param transaction
     *            트랜잭션
     * @param subjects
     *            등록된 정보주체 종류
     * @param retention
     *            끝난 항목을 두는 기간(사이트가 고른 기록 보관 해 수)
     * @param clock
     *            현재 시각의 출처
     */
    public ProvisionRecipients(ProvisionRecipientRepository repository, AuditLog auditLog,
            AuditContextProvider contextProvider, TransactionTemplate transaction, DataSubjects subjects,
            Period retention, Clock clock) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.transaction = transaction;
        this.subjects = subjects;
        this.retention = retention;
        this.clock = clock;
    }

    // ---- 조회 ----

    /** 한 항목. */
    public Optional<ProvisionRecipient> find(long id) {
        return repository.find(id);
    }

    /** 목록(쓰는 중인 것 먼저). */
    public List<ProvisionRecipient> list() {
        return repository.list();
    }

    /** 쓰는 중인 항목(적은 순서). 처리방침 초안이 그린다. */
    public List<ProvisionRecipient> active() {
        List<ProvisionRecipient> active = new ArrayList<>(list().stream()
                .filter(ProvisionRecipient::active)
                .toList());
        active.sort((left, right) -> Long.compare(left.id(), right.id()));
        return active;
    }

    /**
     * 그 정보주체 종류에서 받는 제공 동의 항목: 쓰는 중이고 근거가 동의이며 동의를 이 사이트에서 받는 항목. 회원 모듈이 가입·내 정보의 동의 항목으로 더한다.
     */
    public List<ProvisionRecipient> siteConsentTerms(String subjectType) {
        return active().stream()
                .filter(ProvisionRecipient::siteConsent)
                .filter(recipient -> subjectType.equals(recipient.subjectType()))
                .toList();
    }

    /** 그 날(한국 날짜)에 쓰던 버전의 동의 항목 버전 이름. */
    public String consentVersionOn(ProvisionRecipient recipient, LocalDate day) {
        return ProvisionRecipient.consentVersion(repository.revisionAt(recipient.id(), KstTime.startOfDay(day
                .plusDays(1))));
    }

    /**
     * 처리방침에 적히는 사실: 쓰는 중인 항목마다 {@code third-party.recipient.<id>} = {@code v<행의 버전>}. 이름·연락처 같은 값은 넣지 않는다(사실에는 개인정보를 넣지
     * 않는다). 항목을 더하거나 고치거나 끝내면 시행 중인 처리방침에 "갱신 필요"가 뜬다(제30조 ① 3호를 놓치지 않게).
     */
    public List<PolicyFact> facts() {
        return active().stream()
                .map(recipient -> PolicyFact.of(FACT_PREFIX + recipient.id(), "v" + recipient.version()))
                .toList();
    }

    /**
     * 처리방침 초안에 적을 제공받는 자 (제30조 ① 3호): 쓰는 중인 항목. 동의를 받아 주는지(제17조 ① 1호, 제18조 ② 1호)와 계속 주는지를 함께 넘긴다.
     */
    public List<PolicyRecipient> policyRecipients() {
        return active().stream()
                .map(recipient -> new PolicyRecipient(recipient.id(), recipient.name(), recipient.contact(),
                        recipient.purpose(), recipient.items(), recipient.recipientRetention(),
                        recipient.basisArticle()
                                .name(),
                        recipient.basisItem(), recipient.legalBasisNote(), consentBased(recipient),
                        recipient.delivery() == ProvisionRecipient.Delivery.CONTINUOUS, recipient.overseas(),
                        recipient.basisJudgement()))
                .toList();
    }

    private static boolean consentBased(ProvisionRecipient recipient) {
        return recipient.basisArticle() == BasisArticle.A17_1_1
                || (recipient.basisArticle() == BasisArticle.A18_2 && Integer.valueOf(1)
                        .equals(recipient.basisItem()));
    }

    /**
     * 앱 시작 때의 검사: 쓰는 중이고 동의를 이 사이트에서 받는 항목의 정보주체 종류가 등록돼 있고 동의 확인({@link ProvisionConsentCheck})이 붙어 있어야 한다. 없으면 동의 기록을
     * 확인하지 못한 채 대장의 회차를 적게 되므로 시작하지 않는다.
     *
     * @throws IllegalStateException
     *             그런 항목이 있을 때
     */
    public void requireConsentKinds() {
        List<String> problems = new ArrayList<>();
        for (ProvisionRecipient recipient : active()) {
            if (!recipient.siteConsent()) {
                continue;
            }
            String type = Objects.requireNonNull(recipient.subjectType());
            boolean ok = subjects.find(type)
                    .flatMap(DataSubjectKind::consents)
                    .isPresent();
            if (!ok) {
                problems.add(recipient.id() + "(" + type + ")");
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("제공받는 자 목록에 동의를 이 사이트에서 받는 항목 " + problems
                    + "이 있지만 그 정보주체 종류가 등록되지 않았거나 동의 확인(ProvisionConsentCheck)이 붙어 있지 않습니다. "
                    + "동의를 받는 모듈(회원 모듈)을 제거한 것이면 그 모듈을 다시 추가하고 관리자 화면에서 항목을 끝내세요.");
        }
    }

    // ---- 적기 ----

    /**
     * 목록에 적는다. 감사 로그 {@code privacy.recipient.register}(근거, 제공 방식과 사유, 동의를 받는 곳).
     *
     * @throws InvalidInputException
     *             빠진 값이나 맞지 않는 근거(400). 계약(제15조 ① 4호)으로 모은 정보의 제17조 ① 2호 제공도 여기서 막는다
     */
    public ProvisionRecipient register(RecipientForm form) {
        if (!Boolean.TRUE.equals(form.thirdPartyConfirmed())) {
            // 위탁(제26조)은 제3자 제공이 아니다(표준지침 제7조 ②): 먼저 확인받는다
            throw InvalidInputException.of("thirdPartyConfirmed", "kasl.privacy.error.recipient-third-party");
        }
        RecipientValues values = check(form);
        AuditActor actor = contextProvider.current()
                .actor();
        Instant now = clock.instant();
        Long id = transaction.execute(status -> {
            long created = repository.insert(values, repository.recorderName(actor), now);
            auditLog.record(entry(PrivacyAuditAction.RECIPIENT_REGISTER, created, values).detail("revision", 1)
                    .build());
            return created;
        });
        return find(require(id, "id")).orElseThrow();
    }

    /**
     * 고친다. 끝난 항목은 고칠 수 없다. 조문·동의를 받는 곳·대상 종류는 바꾸지 않는다(끝내고 새로 적는다). 제17조 ② 1~5호의 사항이 바뀌면 버전이 오르고(회원은 다시 동의한다) 감사 로그
     * {@code privacy.recipient.update}에 바뀐 칸 이름과 사유를 남긴다.
     *
     * @throws ConflictException
     *             버전이 맞지 않거나 끝난 항목일 때(409)
     */
    public ProvisionRecipient update(long id, RecipientForm form, long version, @Nullable String reason) {
        ProvisionRecipient existing = find(id).orElseThrow(NotFoundException::new);
        if (!existing.active()) {
            throw new ConflictException("kasl.privacy.error.recipient-ended");
        }
        String checkedReason = requireText(reason, "reason", 500);
        RecipientValues values = check(form);
        if (values.basisArticle() != existing.basisArticle()) {
            throw InvalidInputException.of("basisArticle", "kasl.privacy.error.recipient-fixed");
        }
        if (values.consentSource() != existing.consentSource()) {
            throw InvalidInputException.of("consentSource", "kasl.privacy.error.recipient-fixed");
        }
        if (!Objects.equals(values.subjectType(), existing.subjectType())) {
            throw InvalidInputException.of("subjectType", "kasl.privacy.error.recipient-fixed");
        }
        List<String> changed = changedFields(existing, values);
        boolean noticeChanged = changed.stream()
                .anyMatch(NOTICE_FIELDS::contains);
        int revision = noticeChanged ? existing.revision() + 1 : existing.revision();
        AuditActor actor = contextProvider.current()
                .actor();
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            if (repository.update(id, version, revision, values, repository.recorderName(actor), now) == 0) {
                throw new ConflictException();
            }
            if (noticeChanged) {
                repository.insertRevision(id, revision, now);
            }
            auditLog.record(entry(PrivacyAuditAction.RECIPIENT_UPDATE, id, values).detail("reason", checkedReason)
                    .detail("changed", changed)
                    .detail("revision", revision)
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 끝낸다(지우지 않는다). 가입·내 정보에서 더 동의를 받지 않고, 처리방침에서 빠지므로 "갱신 필요"가 뜬다. 감사 로그 {@code privacy.recipient.end}.
     *
     * @throws InvalidInputException
     *             끝난 날이 없거나 오늘 뒤이거나 시작일 앞일 때, 사유가 없을 때(400)
     * @throws ConflictException
     *             버전이 맞지 않거나 이미 끝났을 때(409)
     */
    public ProvisionRecipient end(long id, @Nullable LocalDate endedOn, @Nullable String reason, long version) {
        ProvisionRecipient existing = find(id).orElseThrow(NotFoundException::new);
        LocalDate day = requirePastDate(endedOn, "endedOn", today());
        if (day.isBefore(existing.startedOn())) {
            throw InvalidInputException.of("endedOn", "kasl.privacy.error.recipient-ended-on");
        }
        String checkedReason = requireText(reason, "reason", 500);
        AuditActor actor = contextProvider.current()
                .actor();
        transaction.executeWithoutResult(status -> {
            if (repository.end(id, version, day, checkedReason, repository.recorderName(actor), clock
                    .instant()) == 0) {
                throw new ConflictException();
            }
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.RECIPIENT_END)
                    .target(PrivacyFeature.RECIPIENT_TYPE, id)
                    .detail("ended_on", day.toString())
                    .detail("reason", checkedReason)
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 자동 파기: 끝난 날 뒤 사이트가 고른 기간이 지났고 이어진 대장의 회차가 없는 항목을 지운다. 회차는 값을 복사해 두므로 목록이 지워져도 남는다. 감사 로그
     * {@code privacy.recipient.purge}에 건수를 남긴다.
     *
     * @return 지운 수
     */
    public int purgeExpired() {
        LocalDate cutoff = ZonedDateTime.ofInstant(clock.instant(), KstTime.ZONE)
                .minus(retention)
                .toLocalDate();
        Integer deleted = transaction.execute(status -> {
            int count = repository.deleteEndedBefore(cutoff);
            if (count > 0) {
                auditLog.record(AuditEntry.builder(PrivacyAuditAction.RECIPIENT_PURGE)
                        .actor(AuditActor.system("privacy-purge"))
                        .channel(AuditChannel.SYSTEM)
                        .detail("count", count)
                        .detail("retention", retention.toString())
                        .build());
            }
            return count;
        });
        return deleted == null ? 0 : deleted;
    }

    private LocalDate today() {
        return KstTime.today(clock);
    }

    // ---- 검사 ----

    /** 제17조 ② 1~5호의 칸: 바뀌면 버전이 오르고 다시 동의를 받는다. */
    private static final List<String> NOTICE_FIELDS = List.of("name", "contact", "purpose", "items",
            "recipientRetention", "refusalDisadvantage");

    private static List<String> changedFields(ProvisionRecipient existing, RecipientValues values) {
        Map<String, Boolean> same = new LinkedHashMap<>();
        same.put("name", existing.name()
                .equals(values.name()));
        same.put("contact", Objects.equals(existing.contact(), values.contact()));
        same.put("purpose", existing.purpose()
                .equals(values.purpose()));
        same.put("items", existing.items()
                .equals(values.items()));
        same.put("recipientRetention", Objects.equals(existing.recipientRetention(), values.recipientRetention()));
        same.put("refusalDisadvantage", Objects.equals(existing.refusalDisadvantage(), values
                .refusalDisadvantage()));
        same.put("basisItem", Objects.equals(existing.basisItem(), values.basisItem()));
        same.put("legalBasisNote", Objects.equals(existing.legalBasisNote(), values.legalBasisNote()));
        same.put("basisJudgement", existing.basisJudgement()
                .equals(values.basisJudgement()));
        same.put("basisReason", existing.basisReason()
                .equals(values.basisReason()));
        same.put("consentOutsideNote", Objects.equals(existing.consentOutsideNote(), values.consentOutsideNote()));
        same.put("delivery", existing.delivery() == values.delivery() && existing.deliveryReason()
                .equals(values.deliveryReason()));
        same.put("overseas", existing.overseas() == values.overseas());
        same.put("visibility", existing.visibility() == values.visibility() && Objects.equals(existing
                .hiddenBasis(), values.hiddenBasis()));
        same.put("startedOn", existing.startedOn()
                .equals(values.startedOn()));
        return same.entrySet()
                .stream()
                .filter(entry -> !entry.getValue())
                .map(Map.Entry::getKey)
                .toList();
    }

    private RecipientValues check(RecipientForm form) {
        String name = requireText(form.name(), "name", 200);
        String contact = optionalText(form.contact(), "contact", 200);
        String purpose = requireText(form.purpose(), "purpose", 500);
        String items = requireText(form.items(), "items", 500);
        String retentionText = optionalText(form.recipientRetention(), "recipientRetention", 200);
        BasisArticle article = require(form.basisArticle(), "basisArticle");
        if (article == BasisArticle.WARRANT) {
            throw InvalidInputException.of("basisArticle", "kasl.privacy.error.recipient-basis");
        }
        Integer item = checkItem(article, form.basisItem(), "basisItem");
        String note = optionalText(form.legalBasisNote(), "legalBasisNote", 500);
        if (note == null && article.requiresNote(item)) {
            throw InvalidInputException.of("legalBasisNote", "kasl.privacy.error.legalBasisNote");
        }
        Map<String, String> judgement = checkJudgement(article, item, form.basisJudgement());
        String basisReason = requireText(form.basisReason(), "basisReason", 500);
        String subjectType = form.subjectType() == null || form.subjectType()
                .isBlank()
                        ? null
                        : subjects.require(form.subjectType(), "subjectType")
                                .type();
        ConsentSource consent = null;
        String outsideNote = null;
        String disadvantage = null;
        if (article == BasisArticle.A17_1_1) {
            consent = require(form.consentSource(), "consentSource");
            if (consent == ConsentSource.MEMBER_ITEM) {
                boolean consentKind = subjectType != null && subjects.find(subjectType)
                        .flatMap(DataSubjectKind::consents)
                        .isPresent();
                if (!consentKind) {
                    throw InvalidInputException.of("consentSource", "kasl.privacy.error.recipient-consent-kind");
                }
            } else {
                outsideNote = requireText(form.consentOutsideNote(), "consentOutsideNote", 500);
            }
            // 동의 고지의 다섯 사항(제17조 ② 1~5호): 연락처(표준지침 제7조 ③)와 보유 기간이 꼭 있고, 거부에 따른 불이익은 기본값 없이 고른다
            if (contact == null) {
                throw InvalidInputException.of("contact", "kasl.privacy.error.recipient-contact");
            }
            if (retentionText == null) {
                throw InvalidInputException.of("recipientRetention", "kasl.privacy.error.recipient-retention");
            }
            Boolean hasDisadvantage = form.refusalDisadvantageExists();
            if (hasDisadvantage == null) {
                throw InvalidInputException.of("refusalDisadvantageExists",
                        "kasl.privacy.error.recipient-disadvantage");
            }
            if (hasDisadvantage) {
                disadvantage = requireText(form.refusalDisadvantage(), "refusalDisadvantage", 500);
            }
        }
        Delivery delivery = require(form.delivery(), "delivery");
        String deliveryReason = requireText(form.deliveryReason(), "deliveryReason", 500);
        Boolean overseas = require(form.overseas(), "overseas");
        Visibility visibility = require(form.visibility(), "visibility");
        String hiddenBasis = null;
        if (visibility == Visibility.HIDDEN) {
            hiddenBasis = requireText(form.hiddenBasis(), "hiddenBasis", 500);
        }
        LocalDate startedOn = require(form.startedOn(), "startedOn");
        return new RecipientValues(name, contact, purpose, items, retentionText, article, item, note, judgement,
                basisReason, consent, outsideNote, disadvantage, subjectType, delivery, deliveryReason, overseas,
                visibility, hiddenBasis, startedOn);
    }

    /**
     * 근거의 호를 검사한다. 호가 없는 조문에 호가 오면 400, 호가 있는 조문은 꼭 있다. 계약(제15조 ① 4호)은 제17조 ① 2호로 줄 수 없다는 까닭을 따로 알린다. 공공기관만 쓰는 호는 고를 수
     * 없다.
     */
    static @Nullable Integer checkItem(BasisArticle article, @Nullable Integer item, String field) {
        if (!article.hasItem()) {
            if (item != null) {
                throw InvalidInputException.of(field, "kasl.privacy.error.basis-item");
            }
            return null;
        }
        if (item == null) {
            throw InvalidInputException.of(field, "kasl.privacy.error.basisItem");
        }
        if (article == BasisArticle.A17_1_2 && item == ComplianceDefaults.COLLECTION_CONTRACT_ITEM) {
            throw InvalidInputException.of(field, "kasl.privacy.error.basis-contract");
        }
        if (!article.accepts(item)) {
            throw InvalidInputException.of(field, "kasl.privacy.error.basis-item");
        }
        if (article.publicOnly(item)) {
            throw InvalidInputException.of(field, "kasl.privacy.error.legal-basis-public-only");
        }
        return item;
    }

    /** 판단 글을 검사한다: 그 근거가 받는 칸만 두고, 칸마다 꼭 있다(1,000자까지). */
    static Map<String, String> checkJudgement(BasisArticle article, @Nullable Integer item,
            @Nullable Map<String, String> given) {
        Map<String, String> checked = new LinkedHashMap<>();
        for (String name : article.judgementFields(item)) {
            String value = given == null ? null : given.get(name);
            checked.put(name, requireText(value, "basisJudgement." + name, BasisArticle.JUDGEMENT_MAX));
        }
        return checked;
    }

    private static AuditEntry.Builder entry(PrivacyAuditAction action, long id, RecipientValues values) {
        // 받는 자의 연락처(담당자)는 남기지 않고 고른 값과 사유를 남긴다
        return AuditEntry.builder(action)
                .target(PrivacyFeature.RECIPIENT_TYPE, id)
                .detail("name", values.name())
                .detail("basis_article", values.basisArticle()
                        .name())
                .detail("basis_item", values.basisItem())
                .detail("legal_basis_note", values.legalBasisNote())
                .detail("basis_reason", values.basisReason())
                .detail("consent_source", values.consentSource() == null
                        ? null
                        : values.consentSource()
                                .name())
                .detail("subject_type", values.subjectType())
                .detail("delivery", values.delivery()
                        .name())
                .detail("delivery_reason", values.deliveryReason())
                .detail("overseas", values.overseas())
                .detail("access_visibility", values.visibility()
                        .name())
                .detail("hidden_basis", values.hiddenBasis());
    }

    /**
     * 목록 항목의 입력.
     *
     * @param thirdPartyConfirmed
     *            받는 자가 자기 목적으로 쓰는 이전이고 위탁이 아님을 확인했는지(꼭 참)
     * @param name
     *            제공받는 자
     * @param contact
     *            연락처(동의 근거면 꼭 있다)
     * @param purpose
     *            제공받는 자의 이용 목적
     * @param items
     *            제공 항목
     * @param recipientRetention
     *            제공받는 자의 보유·이용 기간(동의 근거면 꼭 있다)
     * @param basisArticle
     *            근거 조문(기본값 없음)
     * @param basisItem
     *            근거의 호
     * @param legalBasisNote
     *            근거 조문(다른 법률)
     * @param basisJudgement
     *            판단 글(칸 이름 → 글)
     * @param basisReason
     *            근거를 고른 사유
     * @param consentSource
     *            동의를 받는 곳(동의 근거면 꼭 고른다)
     * @param consentOutsideNote
     *            사이트 밖이면 동의서가 있는 곳
     * @param refusalDisadvantageExists
     *            동의를 거부하면 불이익이 있는지(동의 근거면 기본값 없이 꼭 고른다)
     * @param refusalDisadvantage
     *            불이익의 내용(있으면 꼭 있다)
     * @param subjectType
     *            대상 정보주체 종류. 비우면 사이트 기록 밖의 사람
     * @param delivery
     *            제공 방식(기본값 없음)
     * @param deliveryReason
     *            제공 방식을 고른 사유
     * @param overseas
     *            국외 제공인지(꼭 고른다)
     * @param visibility
     *            본인 열람에서 보일지(꼭 고른다)
     * @param hiddenBasis
     *            숨기는 법적 근거
     * @param startedOn
     *            시작일
     */
    public record RecipientForm(@Nullable Boolean thirdPartyConfirmed, @Nullable String name,
            @Nullable String contact, @Nullable String purpose, @Nullable String items,
            @Nullable String recipientRetention, @Nullable BasisArticle basisArticle, @Nullable Integer basisItem,
            @Nullable String legalBasisNote, @Nullable Map<String, String> basisJudgement,
            @Nullable String basisReason, @Nullable ConsentSource consentSource, @Nullable String consentOutsideNote,
            @Nullable Boolean refusalDisadvantageExists, @Nullable String refusalDisadvantage,
            @Nullable String subjectType, @Nullable Delivery delivery, @Nullable String deliveryReason,
            @Nullable Boolean overseas, @Nullable Visibility visibility, @Nullable String hiddenBasis,
            @Nullable LocalDate startedOn) {
    }
}
