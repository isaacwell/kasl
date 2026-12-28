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
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.DataSubjectGroups.GroupCondition;
import dev.isaacwell.kasl.privacy.PrivacyProvision.ProvisionStatus;
import dev.isaacwell.kasl.privacy.PrivacyProvision.RequestType;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Scope;
import dev.isaacwell.kasl.privacy.PrivacyProvision.ScopeMethod;
import dev.isaacwell.kasl.privacy.PrivacyProvision.UseType;
import dev.isaacwell.kasl.privacy.PrivacyProvision.Visibility;
import dev.isaacwell.kasl.privacy.internal.HoldLinkedRow;
import dev.isaacwell.kasl.privacy.internal.PrivacyAuditAction;
import dev.isaacwell.kasl.privacy.internal.ProvisionLedgerRepository.ProvisionValues;
import dev.isaacwell.kasl.privacy.internal.ProvisionLedgerRepository.ScopeValues;
import dev.isaacwell.kasl.privacy.internal.ProvisionLedgerRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 제공 기록·대장 (개인정보 보호법 제18조, 시행령 제15조, 표준지침 제59조 별지 제6호).
 *
 * <p>
 * 수사기관 요청(영장·임의제출, 제공·거절·영장 요구)과 제18조 ②의 목적 외 이용·제3자 제공을 한 대장에 적는다. 자동 삭제 보류의 "넘긴 자료"도 이 대장의 행이다(보류 id로 잇는다). 공공기관만 쓸 수
 * 있는 ② 5~9호는 고를 수 없다(공공기관은 KASL의 지원 대상이 아니다).
 *
 * <p>
 * 대상 정보주체는 대상 구역으로 적는다: 정보주체 종류({@link DataSubjectKind}) × {고른 사람, 묶음, 사이트 기록 밖의 사람}이고 한 행에 여럿 둘 수 있다. 묶음은 기준일의 명단을
 * 고정한다. 원천 기록이 파기되면 밤 작업({@link #purgeMissingSubjects()})이 연결을 지우고 인원은 남는다. 본인 열람(시행령 제41조 ① 4호)은
 * {@link #accessProvisionsOf(List)} 하나가 준다.
 */
@ModuleApi
public class ProvisionLedger {

    private final ProvisionLedgerRepository repository;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final TransactionTemplate transaction;

    private final Supplier<PrivacyHoldLinks> holds;

    private final DataSubjects subjects;

    private final ProvisionRecipients recipients;

    private final Clock clock;

    /** 처리를 마친 기록을 두는 기간: 사이트가 고른 값 ({@code kasl.legal.records-retention-years}). */
    private final Period retention;

    /**
     * @param repository
     *            대장의 저장소
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금 요청의 행위자
     * @param transaction
     *            트랜잭션
     * @param holds
     *            보류에 묻는 자리. 쓸 때마다 꺼낸다
     * @param subjects
     *            등록된 정보주체 종류
     * @param recipients
     *            제공받는 자 목록. 제17조 제공의 회차는 목록 항목에서 값을 복사한다
     * @param retention
     *            처리를 마친 기록을 두는 기간(사이트가 고른 값)
     * @param clock
     *            현재 시각의 출처
     */
    public ProvisionLedger(ProvisionLedgerRepository repository, AuditLog auditLog,
            AuditContextProvider contextProvider, TransactionTemplate transaction, Supplier<PrivacyHoldLinks> holds,
            DataSubjects subjects, ProvisionRecipients recipients, Period retention, Clock clock) {
        this.repository = repository;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.transaction = transaction;
        this.holds = holds;
        this.subjects = subjects;
        this.recipients = recipients;
        this.retention = retention;
        this.clock = clock;
    }

    /** 제공 기록을 제공한 날부터 두는 해 수: 사이트가 고른 값. 화면이 자동 파기까지의 기간을 보인다. */
    public int retentionYears() {
        return retention.getYears();
    }

    /** 오늘(한국 날짜). */
    public LocalDate today() {
        return KstTime.today(clock);
    }

    /** 등록된 정보주체 종류. */
    public DataSubjects subjects() {
        return subjects;
    }

    /** 제공받는 자 목록. */
    public ProvisionRecipients recipients() {
        return recipients;
    }

    // ---- 조회 ----

    /** 대장의 한 행. */
    public Optional<PrivacyProvision> find(long id) {
        return repository.find(id);
    }

    /** 대장(최근에 적은 것부터). */
    public List<PrivacyProvision> list(long offset, int limit) {
        return repository.list(offset, limit);
    }

    /** 대장의 전체 수. */
    public long count() {
        return repository.count();
    }

    /** 적은 날(한국 날짜)이 그 기간에 드는 행(내려받기). */
    public List<PrivacyProvision> between(LocalDate from, LocalDate to) {
        return repository.createdBetween(KstTime.startOfDay(from), KstTime.startOfDay(to.plusDays(1)));
    }

    /**
     * 이용·제공 내역 통지의 점검 표 (보호법 제20조의2, 시행령 제15조의3): 그 기간에 제3자에게 제공한 대장의 행을 근거별로 묶고, 그 기간에 쓰던 계속 제공 목록 항목을 더한다. 숨김 행도
     * 센다(최고관리자만 본다). 통지에서 뺄 수 있는 후보를 따로 표시한다: 수사기관 요청(통신비밀보호법·전기통신사업법에 따른 제공이면 ③ 2호 단서로 통지 항목에서 빠진다)과 법률의 특별한 규정·법령상
     * 의무의 제공(② 4호, 범위가 빈틈이다). 넣을지는 관리자가 고르고 사유를 남긴다({@link #checkNoticeDecisions}).
     */
    public NoticeReview noticeReview(LocalDate from, LocalDate to) {
        Map<String, NoticeGroupBuilder> groups = new LinkedHashMap<>();
        for (ProvisionLedgerRepository.NoticeRow row : repository.noticeRows(from, to)) {
            String key = row.basisArticle()
                    .name() + (row.basisItem() == null ? "" : "." + row.basisItem())
                    + (row.request()
                            ? ":request"
                            : "");
            NoticeExemption candidate = row.request()
                    ? NoticeExemption.INVESTIGATION
                    : row.basisArticle()
                            .legalDutyCandidate(row.basisItem()) ? NoticeExemption.LEGAL_DUTY : null;
            groups.computeIfAbsent(key, ignored -> new NoticeGroupBuilder(key, row.basisArticle(), row.basisItem(),
                    null, candidate))
                    .add(row.recipientOrg(), row.count());
        }
        List<NoticeGroup> result = new ArrayList<>();
        groups.values()
                .forEach(builder -> result.add(builder.build()));
        for (ProvisionRecipient recipient : recipients.list()) {
            LocalDate ended = recipient.endedOn();
            boolean during = !recipient.startedOn()
                    .isAfter(to) && (ended == null || !ended.isBefore(from));
            if (recipient.delivery() != ProvisionRecipient.Delivery.CONTINUOUS || !during) {
                continue;
            }
            String key = "recipient:" + recipient.id();
            result.add(new NoticeGroup(key, recipient.basisArticle(), recipient.basisItem(), recipient.id(), 0, List
                    .of(recipient.name()),
                    recipient.basisArticle()
                            .legalDutyCandidate(recipient.basisItem()) ? NoticeExemption.LEGAL_DUTY : null));
        }
        return new NoticeReview(from, to, result);
    }

    /**
     * 점검 표의 후보마다 관리자가 고른 것(넣을지, 사유)이 있는지 본다. 후보가 아닌 묶음의 답은 버린다.
     *
     * @throws InvalidInputException
     *             후보에 답이 없거나 사유가 없을 때(400 {@code provisionChecks})
     * @return 후보마다 검사를 마친 답(점검 표의 순서)
     */
    public static List<NoticeDecision> checkNoticeDecisions(NoticeReview review,
            @Nullable List<NoticeDecision> given) {
        Map<String, NoticeDecision> byKey = new LinkedHashMap<>();
        if (given != null) {
            for (NoticeDecision decision : given) {
                if (decision != null) {
                    byKey.put(decision.key(), decision);
                }
            }
        }
        List<NoticeDecision> checked = new ArrayList<>();
        for (NoticeGroup group : review.groups()) {
            if (group.candidate() == null) {
                continue;
            }
            NoticeDecision decision = byKey.get(group.key());
            if (decision == null || decision.include() == null) {
                throw InvalidInputException.of("provisionChecks", "kasl.privacy.error.notice-checks");
            }
            checked.add(new NoticeDecision(group.key(), decision.include(), requireText(decision.reason(),
                    "provisionChecks", 500)));
        }
        return checked;
    }

    /** 그 보류들에 이어진 행(제공한 날 순서). 보류 상세의 "넘긴 자료"가 쓴다. */
    public List<PrivacyProvision> ofHolds(List<Long> holdIds) {
        if (holdIds.isEmpty()) {
            return List.of();
        }
        return repository.ofHolds(holdIds);
    }

    /** 그 정보주체 기록이 대상인 행(최근 것부터 50개). 상세끼리 잇는 링크에 쓴다. */
    public List<PrivacyProvision> ofSubject(String subjectType, long subjectId) {
        return repository.ofSubject(subjectType, subjectId);
    }

    /** 같은 정기 제공의 회차들(제공한 날 순서). 회차가 하나뿐이면 그 행 하나다. */
    public List<ProvisionSeriesEntry> series(PrivacyProvision provision) {
        Long root = provision.seriesOf();
        return repository.series(root == null ? provision.id() : root);
    }

    /**
     * 본인 열람에 보일 제공 기록 (시행령 제41조 ①). 그 정보주체 기록들 가운데 하나라도 대상인 행 가운데 운영자가 "보임"으로 고른 것만 준다. 숨김으로 고른 행과 보류가 있다는 사실은 드러내지
     * 않는다. 제3자 제공(4호 "제3자 제공 현황")과 목적 외 이용(2호 "수집·이용의 목적"의 "추가로 이용한 목적")으로 나눈다({@link AccessProvisions#of}).
     *
     * @param subjectRefs
     *            정보주체 참조({@code member:42})들. 모양이 맞지 않는 것은 건너뛴다
     */
    public AccessProvisions accessProvisionsOf(List<String> subjectRefs) {
        List<DataSubjects.Ref> refs = new ArrayList<>();
        for (String ref : subjectRefs) {
            if (DataSubjects.REF.matcher(ref)
                    .matches()) {
                refs.add(DataSubjects.parse(ref, "subjectRefs"));
            }
        }
        return AccessProvisions.of(repository.shownProvisionsOf(refs), continuousOf(refs));
    }

    /**
     * 계속 제공(회차를 적지 않는 목록 항목) 가운데 그 정보주체 기록들에 해당하는 "보임" 항목. 동의를 이 사이트에서 받는 항목은 그 사람의 동의 기록이 있을 때만이고 동의 기간을 함께 준다. 동의 없는
     * 근거는 대상 종류가 맞으면 준다. 사이트 밖에서 동의를 받았거나 대상이 사이트 기록 밖의 사람인 항목은 여기에 없고, 정보주체 요구 처리에서 원본을 확인한다
     * ({@link #shownOutsideContinuous()}).
     */
    private List<ContinuousProvision> continuousOf(List<DataSubjects.Ref> refs) {
        List<ContinuousProvision> lines = new ArrayList<>();
        for (ProvisionRecipient recipient : shownContinuous()) {
            String type = recipient.subjectType();
            if (type == null || recipient.consentSource() == ProvisionRecipient.ConsentSource.OUTSIDE) {
                continue;
            }
            List<DataSubjects.Ref> mine = refs.stream()
                    .filter(ref -> ref.type()
                            .equals(type))
                    .toList();
            if (mine.isEmpty()) {
                continue;
            }
            if (!recipient.siteConsent()) {
                lines.add(ContinuousProvision.of(recipient, List.of()));
                continue;
            }
            Optional<ProvisionConsentCheck> consents = subjects.find(type)
                    .flatMap(DataSubjectKind::consents);
            if (consents.isEmpty()) {
                continue;
            }
            List<ProvisionConsentCheck.ConsentPeriod> periods = new ArrayList<>();
            for (DataSubjects.Ref ref : mine) {
                periods.addAll(consents.get()
                        .periods(ref.id(), recipient.consentItem()));
            }
            if (!periods.isEmpty()) {
                lines.add(ContinuousProvision.of(recipient, periods));
            }
        }
        return lines;
    }

    private List<ProvisionRecipient> shownContinuous() {
        return recipients.list()
                .stream()
                .filter(recipient -> recipient.delivery() == ProvisionRecipient.Delivery.CONTINUOUS)
                .filter(recipient -> recipient.visibility() == Visibility.SHOWN)
                .sorted((left, right) -> left.startedOn()
                        .compareTo(right.startedOn()))
                .toList();
    }

    /**
     * 계속 제공 가운데 원본에서 확인해야 하는 "보임" 항목(대장의 사이트 기록 밖의 사람 행과 같은 방식): 사이트 밖에서 동의를 받았거나 대상이 사이트 기록 밖의 사람이다. 열람 요구를 결정할 때 항목마다
     * 포함·불포함을 받는다. 숨김 항목은 주지 않는다.
     */
    public List<ProvisionRecipient> shownOutsideContinuous() {
        return shownContinuous().stream()
                .filter(recipient -> recipient.subjectType() == null
                        || recipient.consentSource() == ProvisionRecipient.ConsentSource.OUTSIDE)
                .toList();
    }

    /**
     * 사이트 기록 밖의 사람 구역이 있고 "보임"으로 고른 행(제공한 날 순서). 열람 요구를 결정할 때 행마다 원본 명단에서 확인한 결과를 받는다. 숨김 행은 건수도 주지 않는다.
     */
    public List<PrivacyProvision> shownUnlisted() {
        return repository.shownUnlisted();
    }

    // ---- 적기 ----

    /**
     * 대장에 적는다. 감사 로그 {@code privacy.provision.register}(보류에서 적었으면 상세에 보류 id, 대상 구역의 요약과 참조 100개). 참조가 더 있으면
     * {@code privacy.provision.subjects}에 100개씩 남긴다.
     *
     * @param holdId
     *            이어진 보류. 보류 화면에서 적거나 대장에서 보류를 골랐을 때
     * @throws InvalidInputException
     *             빠진 값, 앞날, 공공기관 전용인 호, 목록을 거치지 않은 제17조 근거, 제18조 ②의 제3자 제공에 제한 요청 없음, 숨김에 근거 없음, 없는 보류, 대상 구역 없음, 없는
     *             기록, 동의 근거 목록 항목의 회차에서 그날 동의하지 않은 사람을 고름({@code kasl.privacy.error.subject-consent})(400)
     * @throws ConflictException
     *             묶음의 확인한 인원이 지금 명단과 다를 때(409)
     */
    public PrivacyProvision record(ProvisionForm form, @Nullable Long holdId) {
        Checked result = check(form, null);
        ProvisionValues checked = result.values();
        List<PlannedScope> planned = checkScopes(form.scopes(), Map.of(), result.rule());
        Long seriesOf = form.seriesOf() == null
                ? null
                : repository.seriesRoot(form.seriesOf())
                        .orElseThrow(() -> InvalidInputException.of("seriesOf", "kasl.privacy.error.seriesOf"));
        AuditActor actor = contextProvider.current()
                .actor();
        Instant now = clock.instant();
        Long id;
        try {
            id = transaction.execute(status -> {
                long created = repository.insert(checked, holdId, seriesOf, PrivacyInputs.adminId(actor), repository
                        .recorderName(actor), now);
                List<String> refs = new ArrayList<>();
                int position = 0;
                for (PlannedScope scope : planned) {
                    long scopeId = repository.insertScope(created, position++, scope.values());
                    addSubjects(scopeId, scope, scope.ids(), refs);
                }
                recordWithSubjects(entry(PrivacyAuditAction.PROVISION_REGISTER, created, checked).detail("hold_id",
                        holdId)
                        .detail("series_of", seriesOf)
                        .detail("scopes", scopeSummaries(planned)), created, refs);
                return created;
            });
        } catch (DataIntegrityViolationException e) {
            throw InvalidInputException.of("holdId", "kasl.privacy.error.holdId");
        }
        return find(require(id, "id")).orElseThrow();
    }

    /**
     * 대장의 행을 고친다. 보류와의 연결과 회차는 바꾸지 않는다. 사유가 꼭 있다. 대상 구역은 이렇게 고친다: 고른 사람은 더하고 뺄 수 있고, 묶음의 조건과 명단은 그대로 두며(잘못 적었으면
     * {@link #rebuild}), 기록 밖의 사람은 글과 인원을 고칠 수 있다. 구역을 더하거나 지울 수도 있다. 감사 로그 {@code privacy.provision.update}(사유, 더한 참조
     * 다음에 뺀 참조).
     *
     * @throws ConflictException
     *             버전이 맞지 않을 때(409)
     */
    public PrivacyProvision update(long id, ProvisionForm form, long version, @Nullable String reason) {
        PrivacyProvision existing = find(id).orElseThrow(NotFoundException::new);
        String checkedReason = requireText(reason, "reason", 500);
        Checked result = check(form, existing);
        ProvisionValues checked = result.values();
        Map<Long, Scope> before = new LinkedHashMap<>();
        existing.scopes()
                .forEach(scope -> before.put(scope.id(), scope));
        List<PlannedScope> planned = checkScopes(form.scopes(), before, result.rule());
        AuditActor actor = contextProvider.current()
                .actor();
        transaction.executeWithoutResult(status -> {
            int updated = repository.update(id, version, checked, repository.recorderName(actor), clock.instant());
            if (updated == 0) {
                throw new ConflictException();
            }
            Set<Long> kept = new HashSet<>();
            List<String> added = new ArrayList<>();
            List<String> removed = new ArrayList<>();
            int position = 0;
            for (PlannedScope scope : planned) {
                Long scopeId = scope.existingId();
                if (scopeId == null) {
                    long created = repository.insertScope(id, position++, scope.values());
                    addSubjects(created, scope, scope.ids(), added);
                    continue;
                }
                kept.add(scopeId);
                repository.updateScope(scopeId, position++, scope.values());
                if (scope.values()
                        .method() == ScopeMethod.PICKED) {
                    String type = require(scope.values()
                            .subjectType(), "subjectType");
                    List<Long> current = repository.subjectIds(scopeId);
                    List<Long> toAdd = scope.ids()
                            .stream()
                            .filter(candidate -> !current.contains(candidate))
                            .toList();
                    List<Long> toRemove = current.stream()
                            .filter(candidate -> !scope.ids()
                                    .contains(candidate))
                            .toList();
                    repository.addSubjects(scopeId, type, toAdd);
                    repository.removeSubjects(scopeId, toRemove);
                    repository.resetPickedCount(scopeId);
                    toAdd.forEach(candidate -> added.add(type + ":" + candidate));
                    toRemove.forEach(candidate -> removed.add(type + ":" + candidate));
                }
            }
            for (Scope old : before.values()) {
                if (!kept.contains(old.id())) {
                    String type = old.subjectType();
                    if (type != null) {
                        repository.subjectIds(old.id())
                                .forEach(candidate -> removed.add(type + ":" + candidate));
                    }
                    repository.deleteScope(old.id());
                }
            }
            List<String> refs = new ArrayList<>(added);
            refs.addAll(removed);
            recordWithSubjects(entry(PrivacyAuditAction.PROVISION_UPDATE, id, checked).detail("reason", checkedReason)
                    .detail("added_count", added.size())
                    .detail("removed_count", removed.size())
                    .detail("scopes", scopeSummaries(planned)), id, refs);
        });
        return find(id).orElseThrow();
    }

    /**
     * 묶음 구역의 명단을 다시 만든다. 같은 조건이나 새 조건과 새 기준일로 명단을 다시 고정한다. 사유가 꼭 있고 감사 로그 {@code privacy.provision.rebuild}에 옛 인원과 새
     * 인원, 새 명단의 참조를 남긴다.
     *
     * @param condition
     *            새 조건. {@code null}이면 지금 조건
     * @param confirmedCount
     *            화면이 보이고 확인받은 인원
     * @throws ConflictException
     *             버전이 맞지 않거나 확인한 인원이 지금 명단과 다를 때(409)
     */
    public PrivacyProvision rebuild(long id, long scopeId, @Nullable Map<String, String> condition,
            @Nullable LocalDate asOf, @Nullable Integer confirmedCount, @Nullable String reason, long version) {
        PrivacyProvision existing = find(id).orElseThrow(NotFoundException::new);
        Scope scope = existing.scopes()
                .stream()
                .filter(candidate -> candidate.id() == scopeId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        if (scope.method() != ScopeMethod.GROUP) {
            throw InvalidInputException.of("scopeId", "kasl.privacy.error.scope-not-group");
        }
        String checkedReason = requireText(reason, "reason", 500);
        ScopeRule rule = new ScopeRule(existing.recipientId() == null
                ? null
                : recipients.find(existing.recipientId())
                        .orElse(null),
                existing.providedOn());
        PlannedScope planned = checkScope(new ScopeForm(null, ScopeMethod.GROUP, scope.subjectType(), null,
                condition == null ? scope.condition() : condition, asOf, confirmedCount, null, null, null), "",
                rule);
        AuditActor actor = contextProvider.current()
                .actor();
        transaction.executeWithoutResult(status -> {
            if (repository.touch(id, version, repository.recorderName(actor), clock.instant()) == 0) {
                throw new ConflictException();
            }
            repository.rebuildGroup(scopeId, planned.values());
            List<String> refs = new ArrayList<>();
            addSubjects(scopeId, planned, planned.ids(), refs);
            recordWithSubjects(AuditEntry.builder(PrivacyAuditAction.PROVISION_REBUILD)
                    .target(PrivacyFeature.PROVISION_TYPE, id)
                    .detail("scope_id", scopeId)
                    .detail("reason", checkedReason)
                    .detail("old_summary", scope.conditionSummary())
                    .detail("old_as_of", scope.asOf() == null
                            ? null
                            : scope.asOf()
                                    .toString())
                    .detail("old_count", scope.countAtRecord())
                    .detail("scopes", scopeSummaries(List.of(planned))), id, refs);
        });
        return find(id).orElseThrow();
    }

    /**
     * 묶음의 인원과 요약을 미리 본다. 화면이 "이 N명의 정보를 제공했습니다"를 확인받는다. 명단은 돌려주지 않는다(개인정보가 아니다).
     */
    public GroupPreview previewGroup(@Nullable String subjectType, @Nullable Map<String, String> condition,
            @Nullable LocalDate asOf) {
        return previewGroup(subjectType, condition, asOf, null);
    }

    /**
     * 묶음의 인원과 요약을 미리 본다. 제공받는 자 목록의 항목으로 적는 회차이면 그 항목의 규칙을 함께 건다: 동의를 이 사이트에서 받는 항목은 기준일에 그날의 버전에 동의한 상태였던 사람만 남고, 요약에
     * 그 조건이 붙는다.
     *
     * @param recipientId
     *            목록 항목의 id. 없으면 규칙을 걸지 않는다
     */
    public GroupPreview previewGroup(@Nullable String subjectType, @Nullable Map<String, String> condition,
            @Nullable LocalDate asOf, @Nullable Long recipientId) {
        ProvisionRecipient recipient = recipientId == null
                ? null
                : recipients.find(recipientId)
                        .orElseThrow(() -> InvalidInputException.of("recipientId", "kasl.privacy.error.recipientId"));
        DataSubjectKind kind = subjects.require(subjectType, "type");
        requireRecipientType(recipient, kind, "type");
        DataSubjectGroups groups = kind.groups()
                .orElseThrow(() -> InvalidInputException.of("type", "kasl.privacy.error.scope-no-group"));
        GroupCondition checked = subjects.checkCondition(groups, condition, "condition");
        LocalDate day = requirePastDate(asOf, "asOf", today());
        List<Long> ids = consenting(recipient, kind, groups.snapshot(checked, day)
                .stream()
                .distinct()
                .toList(), day);
        return new GroupPreview(ids.size(), groupSummary(recipient, kind, groups, checked));
    }

    /**
     * 이 행을 본떠 다음 회차를 적을 입력: 받은 곳, 목적, 근거, 항목, 제한 요청, 대상 구역을 복사하고 제공한 날·묶음의 기준일·확인한 인원은 비운다. 고른 사람은 지금 남은 사람만 담는다. 제공받는
     * 자 목록의 회차이면 목록 항목을 그대로 잇는다(받는 자·목적·항목·근거는 저장할 때 목록의 지금 버전에서 복사한다). 저장하지 않는다.
     */
    public ProvisionForm nextDraft(long id) {
        PrivacyProvision found = find(id).orElseThrow(NotFoundException::new);
        Long root = found.seriesOf();
        List<ScopeForm> scopes = found.scopes()
                .stream()
                .map(scope -> new ScopeForm(null, scope.method(), scope.subjectType(),
                        scope.method() == ScopeMethod.PICKED
                                ? scope.subjectRefs()
                                : null,
                        scope.method() == ScopeMethod.GROUP ? scope.condition() : null, null, null, scope
                                .description(),
                        scope.sourceLocation(), scope.method() == ScopeMethod.UNLISTED ? scope.countAtRecord() : null))
                .toList();
        return new ProvisionForm(null, found.requester(), found.useType(), ProvisionStatus.PROVIDED, found
                .requestType(), found.recipientOrg(), found.recipientContact(), found.purpose(),
                found.basisArticle(), found.basisItem(), found
                        .legalBasisNote(),
                found.items(), null, found.periodNote(), found.form(), found.limitationRequest(), scopes, root == null
                        ? found.id()
                        : root,
                found.visibility(), found.hiddenBasis(), found.choiceReason(), found.recipientId());
    }

    /**
     * 대장을 내려받았다고 감사 로그 {@code privacy.provision.export}에 남긴다. 사유가 꼭 있다.
     */
    public void recordExport(@Nullable String reason, LocalDate from, LocalDate to, int rows) {
        String checked = requireText(reason, "reason", 500);
        transaction.executeWithoutResult(status -> auditLog.record(AuditEntry.builder(
                PrivacyAuditAction.PROVISION_EXPORT)
                .target(PrivacyFeature.PROVISION_TYPE, null)
                .detail("reason", checked)
                .detail("from", from.toString())
                .detail("to", to.toString())
                .detail("rows", rows)
                .build()));
    }

    // ---- 파기 ----

    /**
     * 기준일이 그 날보다 앞선 행을 지운다. 보류가 덮는 것은 건너뛴다. 감사 로그는 부르는 쪽이 남긴다. 대상 구역과 명단도 함께 지워진다.
     *
     * @return 지운 수
     */
    public long destroyClosedBefore(LocalDate closedBefore) {
        List<Long> ids = candidates(closedBefore);
        if (ids.isEmpty()) {
            return 0;
        }
        return repository.delete(ids);
    }

    /**
     * 자동 파기: 기준일 뒤 사이트가 고른 기간이 지난 행을 지우고 감사 로그 {@code privacy.provision.purge}에 건수를 남긴다.
     */
    public long purgeExpired() {
        if (holds.get()
                .autoDeletionPaused()) {
            // 백업에서 복원한 뒤 며칠: 사라진 보류를 다시 등록할 때까지 쉰다
            return 0;
        }
        LocalDate cutoff = ZonedDateTime.ofInstant(clock.instant(), KstTime.ZONE)
                .minus(retention)
                .toLocalDate();
        Long deleted = transaction.execute(status -> {
            long count = destroyClosedBefore(cutoff);
            if (count > 0) {
                auditLog.record(AuditEntry.builder(PrivacyAuditAction.PROVISION_PURGE)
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

    /**
     * 원천 기록(회원 행, 폼 제출, 댓글, 사이트 기록)이 파기된 연결을 지운다. 종류마다 이어진 id를 {@link #EXISTENCE_BATCH}개씩
     * {@link SubjectExistence#missing}에 묻는다. 제공 대장의 명단과 정보주체 요구의 기록을 함께 정리한다. 지운 건수만 종류별로 감사 로그
     * {@code privacy.provision.subject-purge}에 남긴다(참조는 남기지 않는다). 대상 구역의 등록 때 인원은 그대로다.
     *
     * @return 지운 연결의 수
     */
    public long purgeMissingSubjects() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (DataSubjectKind kind : subjects.kinds()) {
            long after = 0;
            while (true) {
                List<Long> ids = repository.linkedIds(kind.type(), after, EXISTENCE_BATCH);
                if (ids.isEmpty()) {
                    break;
                }
                Set<Long> missing = kind.existence()
                        .missing(ids);
                if (!missing.isEmpty()) {
                    Integer removed = transaction.execute(status -> repository.deleteLinks(kind.type(), List.copyOf(
                            missing)));
                    counts.merge(kind.type(), removed == null ? 0 : removed, Integer::sum);
                }
                after = ids.get(ids.size() - 1);
                if (ids.size() < EXISTENCE_BATCH) {
                    break;
                }
            }
        }
        long total = counts.values()
                .stream()
                .mapToLong(Integer::longValue)
                .sum();
        if (total > 0) {
            transaction.executeWithoutResult(status -> auditLog.record(AuditEntry.builder(
                    PrivacyAuditAction.PROVISION_SUBJECT_PURGE)
                    .actor(AuditActor.system("privacy-purge"))
                    .channel(AuditChannel.SYSTEM)
                    .detail("counts", counts)
                    .detail("count", total)
                    .build()));
        }
        return total;
    }

    /** 파기 확인에 한 번에 묻는 id의 수. */
    public static final int EXISTENCE_BATCH = 1_000;

    private List<Long> candidates(LocalDate closedBefore) {
        PrivacyHoldLinks links = holds.get();
        return repository.closedBefore(closedBefore)
                .stream()
                .filter(row -> !links.covers(PrivacyFeature.PROVISION_TYPE, row.id(), row.holdId()))
                .map(HoldLinkedRow::id)
                .toList();
    }

    // ---- 대상 구역 ----

    private List<PlannedScope> checkScopes(@Nullable List<ScopeForm> forms, Map<Long, Scope> existing,
            ScopeRule rule) {
        if (forms == null || forms.isEmpty()) {
            throw InvalidInputException.of("scopes", "kasl.privacy.error.scopes");
        }
        if (forms.size() > PrivacyFeature.PROVISION_MAX_SCOPES) {
            throw InvalidInputException.of("scopes", "kasl.privacy.error.scopes-limit",
                    PrivacyFeature.PROVISION_MAX_SCOPES);
        }
        List<PlannedScope> planned = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < forms.size(); i++) {
            ScopeForm form = forms.get(i);
            String field = "scopes[" + i + "].";
            if (form == null) {
                throw InvalidInputException.of("scopes", "kasl.privacy.error.scopes");
            }
            Long existingId = form.id();
            if (existingId == null) {
                planned.add(checkScope(form, field, rule));
                continue;
            }
            Scope old = existing.get(existingId);
            if (old == null || !seen.add(existingId) || (form.method() != null && form.method() != old.method())) {
                throw InvalidInputException.of(field + "id", "kasl.privacy.error.scope-id");
            }
            planned.add(switch (old.method()) {
                // 묶음은 고치지 않는다(명단 다시 만들기로만)
                case GROUP -> new PlannedScope(existingId, new ScopeValues(ScopeMethod.GROUP, old.subjectType(), old
                        .condition(), old.conditionSummary(), old.asOf(), null, null, old.countAtRecord()),
                        List.of(), null);
                case PICKED -> {
                    PlannedScope picked = checkPicked(form, old.subjectType(), field, old.subjectRefs(), rule);
                    yield new PlannedScope(existingId, picked.values(), picked.ids(), null);
                }
                case UNLISTED -> new PlannedScope(existingId, checkUnlisted(form, field).values(), List.of(), null);
            });
        }
        return planned;
    }

    private PlannedScope checkScope(ScopeForm form, String field, ScopeRule rule) {
        ScopeMethod method = form.method();
        if (method == null) {
            // 방법은 기본값 없이 고른다
            throw InvalidInputException.of(field + "method", "kasl.privacy.error.scope-method");
        }
        return switch (method) {
            case PICKED -> checkPicked(form, form.subjectType(), field, List.of(), rule);
            case UNLISTED -> {
                ProvisionRecipient recipient = rule.recipient();
                if (recipient != null && recipient.siteConsent()) {
                    // 동의 기록이 사이트에 있으므로 기록 밖의 사람으로 적을 수 없다
                    throw InvalidInputException.of(field + "method", "kasl.privacy.error.scope-consent-unlisted");
                }
                yield checkUnlisted(form, field);
            }
            case GROUP -> {
                DataSubjectKind kind = subjects.require(form.subjectType(), field + "subjectType");
                requireRecipientType(rule.recipient(), kind, field + "subjectType");
                DataSubjectGroups groups = kind.groups()
                        .orElseThrow(() -> InvalidInputException.of(field + "subjectType",
                                "kasl.privacy.error.scope-no-group"));
                GroupCondition condition = subjects.checkCondition(groups, form.condition(), field + "condition");
                LocalDate asOf = requirePastDate(form.asOf(), field + "asOf", today());
                Integer confirmed = form.confirmedCount();
                if (confirmed == null) {
                    throw InvalidInputException.of(field + "confirmedCount", "kasl.privacy.error.confirmedCount");
                }
                List<Long> ids = consenting(rule.recipient(), kind, groups.snapshot(condition, asOf)
                        .stream()
                        .distinct()
                        .toList(), asOf);
                if (ids.size() != confirmed) {
                    throw new GroupCountChangedException(ids.size());
                }
                yield new PlannedScope(null, new ScopeValues(ScopeMethod.GROUP, kind.type(), condition.values(),
                        groupSummary(rule.recipient(), kind, groups, condition), asOf, null, null, ids.size()), ids,
                        kind);
            }
        };
    }

    private PlannedScope checkPicked(ScopeForm form, @Nullable String fixedType, String field,
            List<String> alreadyLinked, ScopeRule rule) {
        DataSubjectKind kind = subjects.require(fixedType == null ? form.subjectType() : fixedType, field
                + "subjectType");
        requireRecipientType(rule.recipient(), kind, field + "subjectType");
        List<String> refs = form.subjectRefs();
        if (refs == null || refs.isEmpty()) {
            throw InvalidInputException.of(field + "subjectRefs", "kasl.privacy.error.subjectRefs");
        }
        Set<Long> ids = new java.util.LinkedHashSet<>();
        for (String ref : refs) {
            DataSubjects.Ref parsed = DataSubjects.parse(ref, field + "subjectRefs");
            if (!parsed.type()
                    .equals(kind.type())) {
                throw InvalidInputException.of(field + "subjectRefs", "kasl.privacy.error.subject-type");
            }
            ids.add(parsed.id());
        }
        if (ids.size() > PrivacyFeature.PROVISION_MAX_PICKED) {
            throw InvalidInputException.of(field + "subjectRefs", "kasl.privacy.error.subjectRefs-limit",
                    PrivacyFeature.PROVISION_MAX_PICKED);
        }
        // 이미 이어진 사람은 다시 확인하지 않는다. 새로 고른 사람만 지금 있는지 본다
        List<Long> fresh = ids.stream()
                .filter(id -> !alreadyLinked.contains(kind.ref(id)))
                .toList();
        if (!subjects.existing(kind, fresh)
                .containsAll(fresh)) {
            throw InvalidInputException.of(field + "subjectRefs", "kasl.privacy.error.subject-missing");
        }
        LocalDate providedOn = rule.providedOn();
        if (providedOn != null && !consenting(rule.recipient(), kind, fresh, providedOn).containsAll(fresh)) {
            // 동의 근거의 회차: 제공한 날 그 항목의 그날 버전에 동의한 상태가 아닌 사람은 고를 수 없다
            throw InvalidInputException.of(field + "subjectRefs", "kasl.privacy.error.subject-consent");
        }
        return new PlannedScope(null, new ScopeValues(ScopeMethod.PICKED, kind.type(), Map.of(), null, null, null,
                null, ids.size()), List.copyOf(ids), kind);
    }

    private static PlannedScope checkUnlisted(ScopeForm form, String field) {
        String description = requireText(form.description(), field + "description", 500);
        String source = requireText(form.sourceLocation(), field + "sourceLocation", 500);
        Integer approx = form.approxCount();
        if (approx != null && approx < 0) {
            throw InvalidInputException.of(field + "approxCount", "kasl.privacy.error.approxCount");
        }
        return new PlannedScope(null, new ScopeValues(ScopeMethod.UNLISTED, null, Map.of(), null, null, description,
                source, approx), List.of(), null);
    }

    /** 목록 항목의 회차이면 대상 종류가 그 항목의 종류여야 한다. 기록 밖의 사람이 대상인 항목은 기록 밖의 사람만 적는다. */
    private static void requireRecipientType(@Nullable ProvisionRecipient recipient, DataSubjectKind kind,
            String field) {
        if (recipient != null && !kind.type()
                .equals(recipient.subjectType())) {
            throw InvalidInputException.of(field, "kasl.privacy.error.scope-recipient-type");
        }
    }

    /**
     * 동의를 이 사이트에서 받는 목록 항목이면 그날 그날의 버전에 동의한 상태였던 사람만 남긴다. 다른 항목이나 목록 밖의 행은 그대로 둔다.
     */
    private List<Long> consenting(@Nullable ProvisionRecipient recipient, DataSubjectKind kind, List<Long> ids,
            LocalDate day) {
        if (recipient == null || !recipient.siteConsent() || ids.isEmpty()) {
            return ids;
        }
        ProvisionConsentCheck consents = kind.consents()
                .orElseThrow(() -> new IllegalStateException("정보주체 종류 " + kind.type()
                        + "에 제공 동의 확인(ProvisionConsentCheck)이 없습니다"));
        Set<Long> agreed = consents.agreedOn(recipient.consentItem(), recipients.consentVersionOn(recipient, day),
                ids, day);
        return ids.stream()
                .filter(agreed::contains)
                .toList();
    }

    /** 묶음의 요약. 동의 근거 목록 항목의 회차이면 "그 항목에 동의한 사람만" 조건을 붙인다(뺄 수 없는 조건이다). */
    private String groupSummary(@Nullable ProvisionRecipient recipient, DataSubjectKind kind,
            DataSubjectGroups groups, GroupCondition condition) {
        String summary = subjects.summary(kind, groups, condition);
        if (recipient == null || !recipient.siteConsent()) {
            return summary;
        }
        return subjects.text("kasl.privacy.provision.subjects.consent-lock", summary, recipient.name());
    }

    private void addSubjects(long scopeId, PlannedScope scope, List<Long> ids, List<String> refs) {
        String type = scope.values()
                .subjectType();
        if (type == null || ids.isEmpty()) {
            return;
        }
        repository.addSubjects(scopeId, type, ids);
        ids.forEach(id -> refs.add(type + ":" + id));
    }

    private static List<Map<String, @Nullable Object>> scopeSummaries(List<PlannedScope> planned) {
        List<Map<String, @Nullable Object>> summaries = new ArrayList<>();
        for (PlannedScope scope : planned) {
            ScopeValues values = scope.values();
            Map<String, @Nullable Object> summary = new LinkedHashMap<>();
            summary.put("method", values.method()
                    .name());
            summary.put("subject_type", values.subjectType());
            summary.put("summary", values.conditionSummary());
            summary.put("as_of", values.asOf() == null
                    ? null
                    : values.asOf()
                            .toString());
            summary.put("count", values.count());
            summaries.add(summary);
        }
        return summaries;
    }

    /**
     * 첫 행에 참조 {@link PrivacyFeature#SUBJECTS_PER_RECORD}개를 싣고, 나머지는 {@code privacy.provision.subjects}에 같은 수씩 남긴다(유출
     * 통지와 같은 방식).
     */
    private void recordWithSubjects(AuditEntry.Builder first, long provisionId, List<String> refs) {
        int size = PrivacyFeature.SUBJECTS_PER_RECORD;
        int parts = Math.max(1, (refs.size() + size - 1) / size);
        first.subjectRef(refs.isEmpty() ? null : String.join(",", refs.subList(0, Math.min(size, refs.size()))))
                .detail("subject_count", refs.size())
                .detail("subject_parts", parts);
        auditLog.record(first.build());
        for (int part = 1; part < parts; part++) {
            List<String> chunk = refs.subList(part * size, Math.min((part + 1) * size, refs.size()));
            auditLog.record(AuditEntry.builder(PrivacyAuditAction.PROVISION_SUBJECTS)
                    .target(PrivacyFeature.PROVISION_TYPE, provisionId)
                    .subjectRef(String.join(",", chunk))
                    .detail("part", part + 1)
                    .detail("parts", parts)
                    .build());
        }
    }

    // ---- 도우미 ----

    private AuditEntry.Builder entry(PrivacyAuditAction action, long id, ProvisionValues checked) {
        // 넘긴 항목의 내용(개인정보)은 남기지 않고 고른 값과 근거, 까닭을 남긴다
        return AuditEntry.builder(action)
                .target(PrivacyFeature.PROVISION_TYPE, id)
                .detail("use_type", checked.useType()
                        .name())
                .detail("status", checked.status()
                        .name())
                .detail("request_type", checked.requestType() == null
                        ? null
                        : checked.requestType()
                                .name())
                .detail("basis_article", checked.basisArticle() == null
                        ? null
                        : checked.basisArticle()
                                .name())
                .detail("basis_item", checked.basisItem())
                .detail("legal_basis_note", checked.legalBasisNote())
                .detail("recipient_id", checked.recipientId())
                .detail("recipient_revision", checked.recipientRevision())
                .detail("provided_on", checked.providedOn() == null
                        ? null
                        : checked.providedOn()
                                .toString())
                .detail("access_visibility", checked.visibility() == null
                        ? null
                        : checked.visibility()
                                .name())
                .detail("hidden_basis", checked.hiddenBasis())
                .detail("choice_reason", checked.choiceReason());
    }

    /**
     * 입력을 검사한다. 제공받는 자 목록의 회차(새 행은 {@code recipientId}, 고칠 때는 목록에서 적은 행)이면 받는 자·목적·항목·근거·열람 표시를 목록 항목(고칠 때는 있던 행)에서
     * 복사하고 회차의 칸(제공한 날, 제공 형태, 주기·메모, 파일 이름, 제한 요청, 대상 구역)만 받는다. 아니면 영장이나 제18조 ②만 고를 수 있다.
     */
    private Checked check(ProvisionForm form, @Nullable PrivacyProvision existing) {
        Long formRecipient = form.recipientId();
        if (existing != null && formRecipient != null && !formRecipient.equals(existing.recipientId())) {
            throw InvalidInputException.of("recipientId", "kasl.privacy.error.recipientId");
        }
        boolean listRow = existing == null ? formRecipient != null : existing.recipientRevision() != null;
        return listRow ? checkRound(form, existing) : new Checked(checkDirect(form), ScopeRule.NONE);
    }

    private Checked checkRound(ProvisionForm form, @Nullable PrivacyProvision existing) {
        LocalDate today = today();
        LocalDate providedOn = requirePastDate(form.providedOn(), "providedOn", today);
        String periodNote = optionalText(form.periodNote(), "periodNote", 200);
        String provisionForm = optionalText(form.form(), "form", 200);
        String limitation = optionalText(form.limitationRequest(), "limitationRequest", 500);
        String choiceReason = optionalText(form.choiceReason(), "choiceReason", 500);
        ProvisionRecipient recipient;
        ProvisionValues values;
        if (existing == null) {
            recipient = recipients.find(require(form.recipientId(), "recipientId"))
                    .orElseThrow(() -> InvalidInputException.of("recipientId", "kasl.privacy.error.recipientId"));
            LocalDate endedOn = recipient.endedOn();
            if (providedOn.isBefore(recipient.startedOn()) || (endedOn != null && providedOn.isAfter(endedOn))) {
                throw InvalidInputException.of("providedOn", "kasl.privacy.error.recipient-period");
            }
            values = new ProvisionValues(null, null, UseType.THIRD_PARTY, ProvisionStatus.PROVIDED, null,
                    recipient.name(), recipient.contact(), recipient.purpose(), recipient.basisArticle(), recipient
                            .basisItem(),
                    recipient.legalBasisNote(), recipient.basisJudgement(), recipient.items(), providedOn,
                    periodNote, provisionForm, limitation, recipient.visibility(), recipient.hiddenBasis(),
                    choiceReason, recipient.id(), recipient.revision());
        } else {
            // 고칠 때는 복사해 둔 값을 그대로 둔다: 목록을 뒤에 고쳐도 그날 준 것이 남아야 한다
            Long recipientId = existing.recipientId();
            recipient = recipientId == null
                    ? null
                    : recipients.find(recipientId)
                            .orElse(null);
            values = new ProvisionValues(null, null, existing.useType(), existing.status(), null, existing
                    .recipientOrg(), existing.recipientContact(), existing.purpose(), existing.basisArticle(),
                    existing.basisItem(), existing.legalBasisNote(), existing.basisJudgement(), existing.items(),
                    providedOn, periodNote, provisionForm, limitation, existing.visibility(), existing
                            .hiddenBasis(),
                    choiceReason, recipientId, existing.recipientRevision());
        }
        if (limitation == null && values.basisArticle() == BasisArticle.A18_2) {
            // 제18조 ⑤: 목적 외로 제3자에게 제공하면 받는 자에게 제한·안전 조치를 요청한다
            throw InvalidInputException.of("limitationRequest", "kasl.privacy.error.limitationRequest");
        }
        return new Checked(values, new ScopeRule(recipient, recipient != null && recipient.siteConsent()
                ? providedOn
                : null));
    }

    private ProvisionValues checkDirect(ProvisionForm form) {
        LocalDate today = today();
        LocalDate requestedOn = form.requestedOn();
        if (requestedOn != null && requestedOn.isAfter(today)) {
            throw InvalidInputException.of("requestedOn", "kasl.privacy.error.requestedOn");
        }
        String requester = optionalText(form.requester(), "requester", 200);
        UseType useType = require(form.useType(), "useType");
        ProvisionStatus status = require(form.status(), "status");
        RequestType requestType = form.requestType();
        if (status == ProvisionStatus.WARRANT_REQUESTED && requestType != RequestType.VOLUNTARY) {
            // 영장은 수사기관이 받는 것이고(형사소송법 제215조 ②), 영장 없이 온 임의제출 요청(제218조)에만 요구할 수 있다
            throw InvalidInputException.of("status", "kasl.privacy.error.warrant-requested");
        }
        String recipient = requireText(form.recipientOrg(), "recipientOrg", 200);
        String recipientContact = optionalText(form.recipientContact(), "recipientContact", 200);
        String purpose = requireText(form.purpose(), "purpose", 500);
        Basis basis = checkBasis(form, status, requestType);
        String items = requireText(form.items(), "items", 500);
        LocalDate providedOn = null;
        if (status == ProvisionStatus.PROVIDED) {
            providedOn = requirePastDate(form.providedOn(), "providedOn", today);
        } else if (form.providedOn() != null) {
            throw InvalidInputException.of("providedOn", "kasl.privacy.error.provided-on-not-provided");
        }
        String periodNote = optionalText(form.periodNote(), "periodNote", 200);
        String provisionForm = optionalText(form.form(), "form", 200);
        String limitation = optionalText(form.limitationRequest(), "limitationRequest", 500);
        if (status == ProvisionStatus.PROVIDED && basis.article() == BasisArticle.A18_2
                && useType == UseType.THIRD_PARTY
                && limitation == null) {
            // 제18조 ⑤는 제18조 ②에 따라 목적 외로 제3자에게 제공할 때만이다
            throw InvalidInputException.of("limitationRequest", "kasl.privacy.error.limitationRequest");
        }
        Visibility visibility = null;
        String hiddenBasis = null;
        String choiceReason = null;
        if (status == ProvisionStatus.PROVIDED) {
            visibility = require(form.visibility(), "visibility");
            if (visibility == Visibility.HIDDEN) {
                hiddenBasis = requireText(form.hiddenBasis(), "hiddenBasis", 500);
            } else if (form.hiddenBasis() != null && !form.hiddenBasis()
                    .isBlank()) {
                throw InvalidInputException.of("hiddenBasis", "kasl.retention.error.hidden-basis-not-allowed");
            }
            choiceReason = requireText(form.choiceReason(), "choiceReason", 500);
        }
        return new ProvisionValues(requestedOn, requester, useType, status, requestType, recipient,
                recipientContact, purpose, basis.article(), basis.item(), basis.note(), Map.of(), items, providedOn,
                periodNote,
                provisionForm, limitation, visibility, hiddenBasis, choiceReason, null, null);
    }

    /**
     * 대장에 바로 적는 행의 근거. 제18조 ②의 근거는 제공할 때의 것이라 제공했을 때만 받는다. 거절하거나 영장을 요구한 행에는 근거를 받지 않는다: 근거가 없어 주지 않은 것인데 고르게 하면 거짓 기록이
     * 된다.
     */
    private static Basis checkBasis(ProvisionForm form, ProvisionStatus status, @Nullable RequestType requestType) {
        String note = optionalText(form.legalBasisNote(), "legalBasisNote", 500);
        if (status != ProvisionStatus.PROVIDED) {
            if (form.basisArticle() != null || form.basisItem() != null || note != null) {
                throw InvalidInputException.of("basisArticle", "kasl.privacy.error.basis-not-provided");
            }
            return new Basis(null, null, null);
        }
        BasisArticle article = require(form.basisArticle(), "basisArticle");
        if (article.article17()) {
            // 제17조 제공은 제공받는 자 목록에서만 적는다: 처리방침과 동의 고지가 목록에서 나온다
            throw InvalidInputException.of("basisArticle", "kasl.privacy.error.basis-article17");
        }
        Integer item = ProvisionRecipients.checkItem(article, form.basisItem(), "basisItem");
        if ((article == BasisArticle.WARRANT) != (requestType == RequestType.WARRANT)) {
            throw InvalidInputException.of("basisArticle", "kasl.privacy.error.warrant-basis");
        }
        if (note == null && (requestType == RequestType.VOLUNTARY || article.requiresNote(item))) {
            throw InvalidInputException.of("legalBasisNote", "kasl.privacy.error.legalBasisNote");
        }
        return new Basis(article, item, note);
    }

    /**
     * 검사를 마친 근거. 제공하지 않은 행은 셋 다 {@code null}이다.
     *
     * @param article
     *            근거 조문
     * @param item
     *            근거의 호
     * @param note
     *            근거 조문의 글
     */
    private record Basis(@Nullable BasisArticle article, @Nullable Integer item, @Nullable String note) {
    }

    /**
     * 검사를 마친 입력과 대상 구역의 규칙.
     *
     * @param values
     *            저장할 값
     * @param rule
     *            대상 구역의 규칙
     */
    private record Checked(ProvisionValues values, ScopeRule rule) {
    }

    /**
     * 대상 구역의 규칙: 목록 항목의 회차이면 대상 종류가 그 항목의 종류여야 하고, 동의를 이 사이트에서 받는 항목이면 제공한 날(고른 사람)이나 기준일(묶음)에 동의한 상태였던 사람만이다.
     *
     * @param recipient
     *            목록 항목(목록 밖의 행이나 파기된 항목은 {@code null})
     * @param providedOn
     *            고른 사람의 동의를 볼 날(동의 근거가 아니면 {@code null})
     */
    private record ScopeRule(@Nullable ProvisionRecipient recipient, @Nullable LocalDate providedOn) {

        static final ScopeRule NONE = new ScopeRule(null, null);
    }

    /**
     * 검사를 마친 구역.
     *
     * @param existingId
     *            고치는 구역이면 그 id
     * @param values
     *            저장할 값
     * @param ids
     *            고른 사람이나 묶음의 명단
     * @param kind
     *            종류(새 구역만)
     */
    private record PlannedScope(@Nullable Long existingId, ScopeValues values, List<Long> ids,
            @Nullable DataSubjectKind kind) {
    }

    /**
     * 본인 열람에 보일 제공 기록 (시행령 제41조 ①). 제3자 제공은 4호 "제3자 제공 현황"에, 목적 외 이용은 2호 "개인정보의 수집·이용의 목적"의 "추가로 이용한 목적"에 보인다(목적 외 이용이
     * 어느 호에 드는지 법이 정하지 않았다: 해석). 어느 이용 구분을 어디에 보일지는 {@link #of(List, List)} 한 곳이 정한다.
     *
     * @param thirdParty
     *            제3자 제공(제공한 날 순서)
     * @param additionalUses
     *            목적 외 이용(제공한 날 순서)
     * @param continuous
     *            계속 제공(회차를 적지 않는 목록 항목, 시작일 순서). 제3자 제공 현황에 함께 보인다
     */
    public record AccessProvisions(List<PrivacyProvision> thirdParty, List<PrivacyProvision> additionalUses,
            List<ContinuousProvision> continuous) {

        /** 고칠 수 없게 복사한다. */
        public AccessProvisions {
            thirdParty = List.copyOf(thirdParty);
            additionalUses = List.copyOf(additionalUses);
            continuous = List.copyOf(continuous);
        }

        /** 아무것도 없다. */
        public static AccessProvisions empty() {
            return new AccessProvisions(List.of(), List.of(), List.of());
        }

        /** 보임 행을 이용 구분으로 나눈다. */
        public static AccessProvisions of(List<PrivacyProvision> shown, List<ContinuousProvision> continuous) {
            return new AccessProvisions(shown.stream()
                    .filter(row -> row.useType() == UseType.THIRD_PARTY)
                    .toList(),
                    shown.stream()
                            .filter(row -> row.useType() == UseType.PURPOSE_OUT_USE)
                            .toList(),
                    continuous);
        }
    }

    /**
     * 본인 열람의 계속 제공 줄 하나.
     *
     * @param recipientId
     *            목록 항목의 id
     * @param recipient
     *            제공받는 자
     * @param purpose
     *            제공받는 자의 이용 목적
     * @param items
     *            제공 항목
     * @param recipientRetention
     *            제공받는 자의 보유·이용 기간
     * @param basisArticle
     *            근거 조문
     * @param basisItem
     *            근거의 호
     * @param startedOn
     *            시작일
     * @param endedOn
     *            끝난 날(쓰는 중이면 {@code null})
     * @param consentPeriods
     *            동의 근거이면 그 사람의 동의 기간(동의한 때 ~ 철회한 때). 다른 근거는 빈 목록
     */
    public record ContinuousProvision(long recipientId, String recipient, String purpose, String items,
            @Nullable String recipientRetention, BasisArticle basisArticle, @Nullable Integer basisItem,
            LocalDate startedOn, @Nullable LocalDate endedOn,
            List<ProvisionConsentCheck.ConsentPeriod> consentPeriods) {

        /** 고칠 수 없게 복사한다. */
        public ContinuousProvision {
            consentPeriods = List.copyOf(consentPeriods);
        }

        static ContinuousProvision of(ProvisionRecipient recipient, List<ProvisionConsentCheck.ConsentPeriod> periods) {
            return new ContinuousProvision(recipient.id(), recipient.name(), recipient.purpose(), recipient.items(),
                    recipient.recipientRetention(), recipient.basisArticle(), recipient.basisItem(), recipient
                            .startedOn(),
                    recipient.endedOn(), periods);
        }
    }

    /** 이용·제공 내역 통지에서 뺄 수 있는 후보의 종류. */
    public enum NoticeExemption {

        /** 수사기관 요청: 통신비밀보호법 제13조·제13조의2·제13조의4, 전기통신사업법 제83조 ③에 따른 제공이면 통지 항목에서 빠진다(시행령 제15조의3 ③ 2호 단서). */
        INVESTIGATION,

        /** 법률의 특별한 규정·법령상 의무로 제공했다(시행령 제15조의3 ② 4호. 그 정보에 대해서만 빠지는지는 빈틈이다). */
        LEGAL_DUTY
    }

    /**
     * 이용·제공 내역 통지의 점검 표.
     *
     * @param from
     *            첫날
     * @param to
     *            끝날
     * @param groups
     *            근거별 묶음(대장의 회차)과 계속 제공 목록 항목
     */
    public record NoticeReview(LocalDate from, LocalDate to, List<NoticeGroup> groups) {

        /** 고칠 수 없게 복사한다. */
        public NoticeReview {
            groups = List.copyOf(groups);
        }
    }

    /**
     * 점검 표의 묶음 하나.
     *
     * @param key
     *            묶음의 이름({@code A18_2.2}, {@code WARRANT:request}, {@code recipient:3})
     * @param basisArticle
     *            근거 조문
     * @param basisItem
     *            근거의 호
     * @param recipientId
     *            계속 제공 목록 항목이면 그 id
     * @param rowCount
     *            대장의 행 수(계속 제공은 0)
     * @param recipients
     *            제공받는 자(서로 다른 것, 20개까지)
     * @param candidate
     *            통지에서 뺄 수 있는 후보이면 그 종류
     */
    public record NoticeGroup(String key, BasisArticle basisArticle, @Nullable Integer basisItem,
            @Nullable Long recipientId, int rowCount, List<String> recipients, @Nullable NoticeExemption candidate) {

        /** 고칠 수 없게 복사한다. */
        public NoticeGroup {
            recipients = List.copyOf(recipients);
        }
    }

    /**
     * 점검 표의 후보 하나에 관리자가 고른 것.
     *
     * @param key
     *            묶음의 이름
     * @param include
     *            통지 문안에 넣었는지(기본값 없이 고른다)
     * @param reason
     *            고른 사유
     */
    public record NoticeDecision(String key, @Nullable Boolean include, @Nullable String reason) {
    }

    private static final class NoticeGroupBuilder {

        private static final int RECIPIENTS_MAX = 20;

        private final String key;

        private final BasisArticle article;

        private final @Nullable Integer item;

        private final @Nullable Long recipientId;

        private final @Nullable NoticeExemption candidate;

        private final List<String> names = new ArrayList<>();

        private int count;

        NoticeGroupBuilder(String key, BasisArticle article, @Nullable Integer item, @Nullable Long recipientId,
                @Nullable NoticeExemption candidate) {
            this.key = key;
            this.article = article;
            this.item = item;
            this.recipientId = recipientId;
            this.candidate = candidate;
        }

        void add(String name, int rows) {
            count += rows;
            if (!names.contains(name) && names.size() < RECIPIENTS_MAX) {
                names.add(name);
            }
        }

        NoticeGroup build() {
            return new NoticeGroup(key, article, item, recipientId, count, names, candidate);
        }
    }

    /**
     * 묶음의 미리 보기.
     *
     * @param count
     *            기준일의 인원
     * @param summary
     *            사람이 읽는 조건의 요약
     */
    public record GroupPreview(int count, String summary) {
    }

    /**
     * 대상 구역의 입력. 방법마다 쓰는 칸이 다르다.
     *
     * @param id
     *            고칠 때 있던 구역의 id(새 구역은 {@code null})
     * @param method
     *            고르는 방법(기본값 없이 꼭 고른다)
     * @param subjectType
     *            정보주체 종류(기록 밖의 사람은 쓰지 않는다)
     * @param subjectRefs
     *            고른 사람: 참조({@code member:42}) 1~1,000개
     * @param condition
     *            묶음: 조건 칸의 값(비우면 전체)
     * @param asOf
     *            묶음: 명단 기준일(오늘이거나 그 전)
     * @param confirmedCount
     *            묶음: 화면이 보이고 확인받은 인원(지금 명단과 다르면 409)
     * @param description
     *            기록 밖의 사람: 누구인지(이름·연락처를 적지 않는다)
     * @param sourceLocation
     *            기록 밖의 사람: 원본 명단이 있는 곳
     * @param approxCount
     *            기록 밖의 사람: 대략의 인원(선택)
     */
    public record ScopeForm(@Nullable Long id, @Nullable ScopeMethod method, @Nullable String subjectType,
            @Nullable List<String> subjectRefs, @Nullable Map<String, String> condition, @Nullable LocalDate asOf,
            @Nullable Integer confirmedCount, @Nullable String description, @Nullable String sourceLocation,
            @Nullable Integer approxCount) {
    }

    /**
     * 대장에 적는 입력.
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
     *            수사기관 요청이면 영장·임의제출
     * @param recipientOrg
     *            받은 기관
     * @param recipientContact
     *            받은 기관의 담당자(소속·이름·전화)
     * @param purpose
     *            목적
     * @param basisArticle
     *            근거 조문(영장 또는 제18조 ②. 제17조는 목록 항목에서만)
     * @param basisItem
     *            제18조 ②의 호
     * @param legalBasisNote
     *            근거 조문(임의제출이거나 2호면 꼭 있다)
     * @param items
     *            항목과 범위
     * @param providedOn
     *            제공한 날(제공했을 때 꼭 있다)
     * @param periodNote
     *            주기·기간
     * @param form
     *            제공 형태
     * @param limitationRequest
     *            받는 자에게 요청한 제한·안전 조치(영장이 아닌 제공에 꼭 있다)
     * @param scopes
     *            대상 구역(하나 이상)
     * @param seriesOf
     *            정기 제공의 앞 회차(첫 회차는 {@code null}). 적으면 그 회차 묶음에 잇는다
     * @param visibility
     *            본인 열람에서 보일지(제공했을 때 꼭 고른다)
     * @param hiddenBasis
     *            숨기는 법적 근거
     * @param choiceReason
     *            고른 까닭(목록 항목의 회차는 선택)
     * @param recipientId
     *            제공받는 자 목록의 회차이면 그 항목(받는 자·목적·항목·근거·열람 표시를 복사한다)
     */
    public record ProvisionForm(@Nullable LocalDate requestedOn, @Nullable String requester, @Nullable UseType useType,
            @Nullable ProvisionStatus status, @Nullable RequestType requestType,
            @Nullable String recipientOrg, @Nullable String recipientContact, @Nullable String purpose,
            @Nullable BasisArticle basisArticle, @Nullable Integer basisItem, @Nullable String legalBasisNote,
            @Nullable String items, @Nullable LocalDate providedOn, @Nullable String periodNote,
            @Nullable String form, @Nullable String limitationRequest, @Nullable List<ScopeForm> scopes,
            @Nullable Long seriesOf, @Nullable Visibility visibility, @Nullable String hiddenBasis,
            @Nullable String choiceReason, @Nullable Long recipientId) {
    }

    /**
     * 묶음의 확인한 인원이 지금 명단과 다르다(409). 화면이 버전 충돌과 가려 "인원을 다시 미리 보기"를 안내하도록 {@code code}를 따로 준다.
     */
    public static final class GroupCountChangedException extends ConflictException {

        /** 응답의 {@code code}. */
        public static final String CODE = "group-count-changed";

        GroupCountChangedException(int count) {
            super(CODE, "kasl.privacy.error.group-count-changed", new Object[]{count});
        }
    }
}
