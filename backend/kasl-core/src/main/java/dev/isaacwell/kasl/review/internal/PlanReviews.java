package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.policy.internal.InternalPlanOmission;
import dev.isaacwell.kasl.review.PlanActionKind;
import dev.isaacwell.kasl.review.PlanFollowUpState;
import dev.isaacwell.kasl.review.PlanFormState;
import dev.isaacwell.kasl.review.PlanItemStatus;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewViews.PlanCheckLast;
import dev.isaacwell.kasl.review.ReviewViews.PlanChecklistForm;
import dev.isaacwell.kasl.review.ReviewViews.PlanFollowUp;
import dev.isaacwell.kasl.review.ReviewViews.PlanOmissionView;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewDetail;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewItemView;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewRef;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.AccessReviewTally;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.PlanItemRow;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.function.Function;
import java.util.function.Supplier;
import java.time.Period;
import java.util.HashMap;
import java.util.Set;
import java.util.Map;
import java.util.stream.Collectors;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyDocument;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyStatus;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyPendingVersion;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyUpdate;
import dev.isaacwell.kasl.policy.PrivacyPolicyGap;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewRecord;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewForm;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내부 관리계획 이행 점검과 처리방침·내부 관리계획의 알림 (R-SAFE 제4조 ④).
 *
 * <p>
 * 이행 점검은 이 사이트의 지금 값을 보이고 확인할 것({@link PlanReviewCheck})을 다섯 묶음으로 물은 뒤, 고시 제4조 ①의 18개 호({@link InternalPlanItem})마다 지키고
 * 있음·미흡·해당 없음 한 줄로 펼쳐 {@code kasl_audit.plan_review}와 {@code plan_review_item}에 남긴다. 사실이 아닌 것에는 무엇이 다른지·어떻게
 * 고칠지·기한(점검일부터 1년 안)이 필수다. 시행 중인 내부 관리계획이 없으면 대조할 것이 없어 받지 않는다. 마지막 점검일부터
 * 1년({@link ComplianceDefaults#INTERNAL_PLAN_REVIEW_INTERVAL})이 지나면 알린다. 한 번도 점검하지 않았으면 내부 관리계획을 처음 시행한 날부터 센다. 계정이
 * 하나여도 알린다.
 */
public class PlanReviews {

    /** 미흡 항목의 조치 기한 상한: 점검일부터 1년. 다음 이행 점검이 그 항목을 다시 판단한다. 법정 값이 아니다. */
    static final Period ACTION_DUE_LIMIT = ComplianceDefaults.INTERNAL_PLAN_REVIEW_INTERVAL;

    /** 항목의 메모와 다음 조치, 조치 기록의 증빙이 있는 곳의 최대 길이. */
    private static final int MAX_ITEM_TEXT = 1000;

    /** 확인할 것마다 입력하는 글의 최대 길이. "해당 없음"의 사유를 앞에 붙여도 {@link #MAX_ITEM_TEXT}를 넘지 않게 그보다 짧다. */
    private static final int MAX_ITEM_INPUT = 900;

    /** 조치 기록의 한 일·사유의 최대 길이. */
    private static final int MAX_ACTION_NOTE = 2000;

    /** 조치 기록의 조치한 사람이나 부서의 최대 길이. */
    private static final int MAX_DONE_BY = 100;

    /** 미흡 항목의 조치 기한이 다가왔다고 알리기 시작하는 날 수: 기한 14일 전부터. 이 사이트의 값이고 법정 값이 아니다. */
    public static final int ACTION_ALERT_DAYS = 14;

    private final ReviewRecordRepository repository;

    private final PolicyDocuments documents;

    private final AuditLog auditLog;

    private final MessageSource messages;

    private final Supplier<Optional<InternalPlanOmission>> omission;

    private final Function<Instant, PlanReviewSite> site;

    private final Clock clock;

    /**
     * 생략 기록이 없는 구성. 테스트용.
     */
    public PlanReviews(ReviewRecordRepository repository, PolicyDocuments documents, AuditLog auditLog, Clock clock) {
        this(repository, documents, auditLog, new StaticMessageSource(), Optional::empty,
                since -> PlanReviewSite.EMPTY, clock);
    }

    /**
     * @param repository
     *            점검 기록 저장소
     * @param documents
     *            처리방침·내부 관리계획
     * @param auditLog
     *            감사 로그
     * @param messages
     *            항목 이름과 근거의 문구
     * @param omission
     *            내부 관리계획을 안전성 확보조치 기준 제4조 ① 단서로 생략한다는 기록({@code InternalPlanOmissions#current()}). 있으면 "시행 중인 내부 관리계획
     *            없음"을 알리지 않고 이행 점검도 묻지 않는다
     * @param site
     *            기준일의 0시를 받아 이 사이트의 지금 값을 모으는 것
     * @param clock
     *            현재 시각의 출처
     */
    public PlanReviews(ReviewRecordRepository repository, PolicyDocuments documents, AuditLog auditLog,
            MessageSource messages, Supplier<Optional<InternalPlanOmission>> omission,
            Function<Instant, PlanReviewSite> site, Clock clock) {
        this.repository = repository;
        this.documents = documents;
        this.auditLog = auditLog;
        this.messages = messages;
        this.omission = omission;
        this.site = site;
        this.clock = clock;
    }

    /**
     * 이행 점검 화면이 물을 것: 할 수 있는지, 묶음과 지금 값, 지난 점검에서 고치기로 한 것.
     */
    @Transactional(readOnly = true)
    public PlanReviewForm form() {
        Locale locale = LocaleContextHolder.getLocale();
        Optional<PlanReviewRecord> last = repository.lastPlanReview();
        List<PlanCheckLast> followUps = last.map(review -> lastNotTrue(review, locale))
                .orElse(List.of());
        PlanReviewRef lastReview = last.map(review -> new PlanReviewRef(review.id(), review.reviewedOn(), review
                .checklistRevision()))
                .orElse(null);
        Optional<PolicyDocument> plan = documents.current(PolicyKind.INTERNAL_PLAN);
        if (plan.isEmpty()) {
            Optional<InternalPlanOmission> omitted = omission.get();
            return new PlanReviewForm(omitted.isPresent() ? PlanFormState.OMITTED : PlanFormState.NO_PLAN,
                    omitted.map(record -> new PlanOmissionView(KstTime.toDate(record.recordedAt()), record
                            .recordedByName()))
                            .orElse(null),
                    null, lastReview, followUps, ACTION_DUE_LIMIT.getYears());
        }
        PlanReviewSheet.Material material = material(plan.get(), last, followUps);
        PlanReviewSheet sheet = new PlanReviewSheet(material, messages, locale);
        return new PlanReviewForm(PlanFormState.READY, null, new PlanChecklistForm(
                ComplianceDefaults.INTERNAL_PLAN_ITEMS_REVISION, plan.get()
                        .version(),
                sheet.fingerprint(), sheet.groups(), material.site()
                        .accounts()),
                lastReview, followUps, ACTION_DUE_LIMIT.getYears());
    }

    /** 확인할 것의 문장과 값을 만드는 재료. 기준일은 지난 이행 점검일이고, 처음이면 내부 관리계획을 처음 시행한 날이다. */
    private PlanReviewSheet.Material material(PolicyDocument plan, Optional<PlanReviewRecord> last,
            List<PlanCheckLast> followUps) {
        LocalDate today = KstTime.today(clock);
        LocalDate effectiveOn = plan.effectiveFrom() == null ? null : KstTime.toDate(plan.effectiveFrom());
        LocalDate baseOn = last.map(PlanReviewRecord::reviewedOn)
                .or(() -> repository.firstInternalPlanEffectiveFrom()
                        .map(KstTime::toDate))
                .orElse(today);
        Instant since = KstTime.startOfDay(baseOn);
        AccessReviewTally accessReviews = repository.accessReviewsSince(since);
        LocalDate lastTrainedOn = repository.lastPrivacyTrainedOn()
                .orElse(null);
        return new PlanReviewSheet.Material(plan.version(), effectiveOn, documents.changedFacts(
                PolicyKind.INTERNAL_PLAN)
                .size(), baseOn, last.isEmpty(), lastTrainedOn,
                repository.lastAccountReviewAt()
                        .map(KstTime::toDate)
                        .orElse(null),
                accessReviews.count(), accessReviews.lastAt() == null ? null : KstTime.toDate(accessReviews.lastAt()),
                site.apply(since), documents.internalPlanSections(), followUps.stream()
                        .collect(Collectors.toMap(PlanCheckLast::key, Function.identity())));
    }

    /** 그 점검에서 사실이 아니었던 것(확인할 것마다 하나)과 그 조치. */
    private List<PlanCheckLast> lastNotTrue(PlanReviewRecord review, Locale locale) {
        List<PlanItemRow> items = repository.planReviewItems(review.id());
        Map<Long, PlanFollowUp> followUps = followUps(items, review.id());
        List<PlanCheckLast> result = new ArrayList<>();
        for (PlanItemRow item : PlanFollowUps.onePerCheck(items)) {
            PlanFollowUp followUp = followUps.get(item.id());
            if (followUp != null) {
                result.add(new PlanCheckLast(item.id(), item.checkKey(), text("kasl.review.plan.check." + item
                        .checkKey() + ".title", locale), items.stream()
                                .filter(other -> other.checkKey()
                                        .equals(item.checkKey()))
                                .map(PlanItemRow::number)
                                .toList(),
                        review.reviewedOn(), item.memo(), item.action(), item.actionDueOn(), followUp));
            }
        }
        return result;
    }

    private String text(String key, Locale locale) {
        return Objects.requireNonNullElse(messages.getMessage(key, null, key, locale), key);
    }

    /**
     * 이행 점검을 저장한다. 빠지거나 틀린 칸은 한 번에 모두 돌려준다.
     *
     * @throws InvalidInputException
     *             묶음의 답이 빠졌거나, 사실이 아닌 것을 고르지 않았거나, 무엇이 다른지·어떻게 고칠지·기한이 규칙에 맞지 않거나, 점검일이 오늘보다 뒤이거나 지난 이행 점검일보다 앞일 때
     * @throws ConflictException
     *             시행 중인 내부 관리계획이 없거나, 화면이 받은 항목 목록이나 문장이 지금과 다를 때
     */
    @Transactional
    public PlanReviewRecord save(AdminPrincipal admin, PlanReviewRequest request) {
        if (!ComplianceDefaults.INTERNAL_PLAN_ITEMS_REVISION.equals(request.checklistRevision())) {
            throw new ConflictException("kasl.review.error.plan-revision");
        }
        PolicyDocument plan = documents.current(PolicyKind.INTERNAL_PLAN)
                .orElseThrow(() -> new ConflictException("kasl.review.error.plan-review-no-plan"));
        Locale locale = LocaleContextHolder.getLocale();
        Optional<PlanReviewRecord> last = repository.lastPlanReview();
        List<PlanCheckLast> lastNotTrue = last.map(review -> lastNotTrue(review, locale))
                .orElse(List.of());
        PlanReviewSheet sheet = new PlanReviewSheet(material(plan, last, lastNotTrue), messages, locale);
        if (!sheet.fingerprint()
                .equals(request.checkedText())) {
            throw new ConflictException("kasl.review.error.plan-checks-changed");
        }
        List<FieldMessage> errors = new ArrayList<>();
        LocalDate today = KstTime.today(clock);
        LocalDate reviewedOn = request.reviewedOn() == null ? today : request.reviewedOn();
        if (reviewedOn.isAfter(today)) {
            errors.add(FieldMessage.of("reviewedOn", "kasl.review.error.date-future"));
        } else if (reviewedOn.isBefore(today.minus(ReviewSettings.DATE_INPUT_MAX_AGE))) {
            errors.add(FieldMessage.of("reviewedOn", "kasl.review.error.period-too-old"));
        } else if (last.isPresent() && reviewedOn.isBefore(last.get()
                .reviewedOn())) {
            // 문장과 지난 답은 지난 점검의 뒤를 묻는다. 그 앞의 날짜로 저장하면 가장 최근 점검이 아니어서 미흡 항목의 조치를 기록할 수 없다
            errors.add(FieldMessage.of("reviewedOn", "kasl.review.error.plan-date-before-last", last.get()
                    .reviewedOn()
                    .toString()));
        }
        List<PlanItemRow> items = checkGroups(request.groups(), reviewedOn, sheet, openCheckKeys(lastNotTrue), errors);
        if (!errors.isEmpty()) {
            throw new InvalidInputException(errors);
        }
        Instant now = clock.instant();
        long id = repository.insertPlanReview(now, Reviewer.of(admin), reviewedOn, plan.version(),
                ComplianceDefaults.INTERNAL_PLAN_ITEMS_REVISION, blankToNull(request.summary()));
        for (PlanItemRow item : items) {
            repository.insertPlanReviewItem(id, item);
        }
        auditLog.record(AuditEntry.builder(ReviewAuditAction.PLAN_SAVE)
                .target("plan-review", id)
                .detail("reviewed_on", reviewedOn.toString())
                .detail("plan_version", plan.version())
                .detail("checklist_revision", ComplianceDefaults.INTERNAL_PLAN_ITEMS_REVISION)
                .detail("compliant", countOf(items, PlanItemStatus.COMPLIANT))
                .detail("insufficient", countOf(items, PlanItemStatus.INSUFFICIENT))
                .detail("not_applicable", countOf(items, PlanItemStatus.NOT_APPLICABLE))
                .detail("insufficient_items", numbersOf(items, PlanItemStatus.INSUFFICIENT))
                .detail("not_applicable_items", numbersOf(items, PlanItemStatus.NOT_APPLICABLE))
                .build());
        return withFollowUpCounts(repository.findPlanReview(id)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 점검 기록이 없습니다: " + id)));
    }

    /**
     * 가장 최근 점검에서 사실이 아니었고 아직 조치 완료가 아닌 것의 키. 새 점검에서 사실이라고 답하면 어떻게 고쳤는지가 필수다.
     */
    private static Set<String> openCheckKeys(List<PlanCheckLast> lastNotTrue) {
        return lastNotTrue.stream()
                .filter(last -> last.followUp()
                        .state() != PlanFollowUpState.DONE)
                .map(PlanCheckLast::key)
                .collect(Collectors.toSet());
    }

    /**
     * 미흡 항목마다 조치 상태를 계산한다. 미흡이 아닌 항목은 결과에 없다.
     *
     * @param latestReviewId
     *            가장 최근 점검의 id. 다른 점검의 항목은 완료가 아니면 "다음 점검에서 다시 판단함"이다
     */
    private Map<Long, PlanFollowUp> followUps(List<PlanItemRow> items, long latestReviewId) {
        return PlanFollowUps.of(items, repository.planActions(items.stream()
                .filter(item -> item.status() == PlanItemStatus.INSUFFICIENT)
                .map(PlanItemRow::id)
                .toList()), latestReviewId, KstTime.today(clock));
    }

    /** 점검 기록에 미흡 항목의 조치 상태별 수를 채운다. */
    private PlanReviewRecord withFollowUpCounts(PlanReviewRecord review) {
        if (review.counts()
                .insufficient() == 0) {
            return review;
        }
        long latestId = repository.lastPlanReview()
                .map(PlanReviewRecord::id)
                .orElse(0L);
        return review
                .withFollowUpCounts(PlanFollowUps.count(followUps(PlanFollowUps.onePerCheck(repository.planReviewItems(
                        review.id())), latestId).values()));
    }

    /**
     * 가장 최근 점검에서 사실이 아니었던 것에 조치 기록을 덧붙인다. 점검 기록은 고치지 않는다. 확인할 것 하나가 호 둘을 맡으면 두 줄 모두에 남긴다.
     *
     * @return 그 항목의 새 조치 상태
     * @throws InvalidInputException
     *             종류·한 일이나 사유가 없거나 길거나, 완료일·새 기한이 범위 밖이거나 새 기한이 지금 기한과 같을 때(한 번에 모두)
     * @throws NotFoundException
     *             없는 항목일 때
     * @throws ConflictException
     *             미흡 항목이 아니거나, 더 최근 점검이 있거나, 상태와 맞지 않는 종류일 때(완료에 완료·기한 변경, 완료가 아닌데 완료 취소)
     */
    @Transactional
    public PlanFollowUp recordAction(AdminPrincipal admin, long itemId, PlanActionRequest request) {
        repository.lockPlanActions();
        PlanItemRow item = repository.findPlanReviewItem(itemId)
                .orElseThrow(() -> new NotFoundException("kasl.review.error.plan-item-missing"));
        if (item.status() != PlanItemStatus.INSUFFICIENT) {
            throw new ConflictException("kasl.review.error.plan-action-not-insufficient");
        }
        PlanReviewRecord review = repository.findPlanReview(item.reviewId())
                .orElseThrow(() -> new NotFoundException("kasl.review.error.plan-item-missing"));
        long latestId = repository.lastPlanReview()
                .map(PlanReviewRecord::id)
                .orElse(0L);
        if (latestId != review.id()) {
            throw new ConflictException("kasl.review.error.plan-action-carried");
        }
        PlanActionKind kind = request.kind();
        if (kind == null) {
            throw InvalidInputException.of("kind", "kasl.review.error.required");
        }
        PlanFollowUp current = followUps(List.of(item), latestId).get(item.id());
        boolean done = current != null && current.state() == PlanFollowUpState.DONE;
        if (kind == PlanActionKind.REOPENED && !done) {
            throw new ConflictException("kasl.review.error.plan-action-not-done");
        }
        if (kind != PlanActionKind.REOPENED && done) {
            throw new ConflictException("kasl.review.error.plan-action-already-done");
        }
        LocalDate today = KstTime.today(clock);
        List<FieldMessage> errors = new ArrayList<>();
        String note = blankToNull(request.note());
        if (note == null) {
            errors.add(FieldMessage.of("note", kind == PlanActionKind.DONE
                    ? "kasl.review.error.plan-action-note-required"
                    : "kasl.review.error.reason-required"));
        } else if (note.length() > MAX_ACTION_NOTE) {
            errors.add(FieldMessage.of("note", "kasl.review.error.too-long", MAX_ACTION_NOTE));
        }
        // 종류에 맞지 않는 칸의 값은 버린다
        LocalDate doneOn = null;
        String doneBy = null;
        String evidence = null;
        LocalDate newDueOn = null;
        if (kind == PlanActionKind.DONE) {
            doneOn = request.doneOn() == null ? today : request.doneOn();
            if (doneOn.isAfter(today)) {
                errors.add(FieldMessage.of("doneOn", "kasl.review.error.date-future"));
            } else if (doneOn.isBefore(review.reviewedOn())) {
                errors.add(FieldMessage.of("doneOn", "kasl.review.error.plan-done-before-review"));
            }
            doneBy = blankToNull(request.doneBy());
            if (doneBy != null && doneBy.length() > MAX_DONE_BY) {
                errors.add(FieldMessage.of("doneBy", "kasl.review.error.too-long", MAX_DONE_BY));
            }
            evidence = blankToNull(request.evidence());
            if (evidence != null && evidence.length() > MAX_ITEM_TEXT) {
                errors.add(FieldMessage.of("evidence", "kasl.review.error.too-long", MAX_ITEM_TEXT));
            }
        } else if (kind == PlanActionKind.DUE_CHANGED) {
            newDueOn = request.newDueOn();
            if (newDueOn == null) {
                errors.add(FieldMessage.of("newDueOn", "kasl.review.error.plan-due-required"));
            } else if (newDueOn.isBefore(today)) {
                errors.add(FieldMessage.of("newDueOn", "kasl.review.error.plan-due-past"));
            } else if (newDueOn.isAfter(review.reviewedOn()
                    .plus(ACTION_DUE_LIMIT))) {
                errors.add(FieldMessage.of("newDueOn", "kasl.review.error.plan-due-too-late"));
            } else if (current != null && newDueOn.equals(current.dueOn())) {
                errors.add(FieldMessage.of("newDueOn", "kasl.review.error.plan-due-same"));
            }
        }
        if (!errors.isEmpty() || note == null) {
            throw new InvalidInputException(errors);
        }
        // 확인할 것 하나가 호 둘을 맡으면 답이 두 줄이다. 조치도 두 줄에 같이 남긴다
        Reviewer recorder = Reviewer.of(admin);
        List<PlanItemRow> rows = repository.planReviewItems(review.id())
                .stream()
                .filter(row -> row.checkKey()
                        .equals(item.checkKey()))
                .toList();
        for (PlanItemRow row : rows) {
            repository.insertPlanAction(row.id(), kind, doneOn, doneBy, note, evidence, newDueOn, recorder);
        }
        // 글(한 일, 사유, 증빙, 조치한 사람)은 감사 로그에 넣지 않는다. 기록 표에 있다
        auditLog.record(AuditEntry.builder(ReviewAuditAction.PLAN_ACTION_RECORD)
                .target("plan-review-item", item.id())
                .detail("plan_review_id", review.id())
                .detail("check", item.checkKey())
                .detail("item_no", rows.stream()
                        .map(row -> String.valueOf(row.number()))
                        .collect(Collectors.joining(",")))
                .detail("kind", kind.name())
                .detail("done_on", doneOn == null ? null : doneOn.toString())
                .detail("new_due_on", newDueOn == null ? null : newDueOn.toString())
                .build());
        return Objects.requireNonNull(followUps(List.of(item), latestId).get(item.id()));
    }

    /**
     * 묶음의 답을 검사해 호마다의 행(호 순서)으로 펼친다. 오류는 {@code groups.<묶음>.answer}·{@code groups.<묶음>.checks}와
     * {@code checks.<확인할 것>.<칸>}으로 모은다.
     */
    private List<PlanItemRow> checkGroups(@Nullable List<PlanGroupRequest> requested, LocalDate reviewedOn,
            PlanReviewSheet sheet, Set<String> openKeys, List<FieldMessage> errors) {
        Map<PlanReviewGroup, PlanGroupRequest> byGroup = new EnumMap<>(PlanReviewGroup.class);
        for (PlanGroupRequest group : requested == null ? List.<PlanGroupRequest>of() : requested) {
            PlanReviewGroup.byKey(group.key() == null ? "" : group.key())
                    .ifPresent(found -> byGroup.putIfAbsent(found, group));
        }
        List<PlanItemRow> rows = new ArrayList<>();
        for (PlanReviewGroup group : PlanReviewGroup.values()) {
            PlanGroupRequest request = byGroup.get(group);
            PlanGroupAnswer answer = request == null ? null : request.answer();
            if (request == null || answer == null) {
                errors.add(FieldMessage.of("groups." + group.key() + ".answer",
                        "kasl.review.error.plan-group-required"));
                continue;
            }
            Map<String, PlanCheckRequest> byCheck = new HashMap<>();
            for (PlanCheckRequest check : request.checks() == null ? List.<PlanCheckRequest>of() : request.checks()) {
                if (check.key() != null) {
                    byCheck.putIfAbsent(check.key(), check);
                }
            }
            boolean some = answer == PlanGroupAnswer.SOME_NOT;
            if (some && group.checks()
                    .stream()
                    .map(check -> byCheck.get(check.key()))
                    .noneMatch(check -> check != null && check.notTrue())) {
                errors.add(
                        FieldMessage.of("groups." + group.key() + ".checks", "kasl.review.error.plan-check-required"));
                continue;
            }
            for (PlanReviewCheck check : group.checks()) {
                PlanCheckRequest detail = byCheck.get(check.key());
                rows.addAll(some && detail != null && detail.notTrue()
                        ? notTrueRows(check, detail, reviewedOn, sheet, errors)
                        : trueRows(check, detail, sheet, openKeys.contains(check.key()), errors));
            }
        }
        rows.sort(Comparator.comparingInt(PlanItemRow::number));
        return rows;
    }

    /** 사실이 아니라고 답한 것: 무엇이 다른지, 어떻게 고칠지, 기한이 모두 필수다. */
    private List<PlanItemRow> notTrueRows(PlanReviewCheck check, PlanCheckRequest detail, LocalDate reviewedOn,
            PlanReviewSheet sheet, List<FieldMessage> errors) {
        String field = "checks." + check.key() + ".";
        String memo = requiredText(detail.memo(), field + "memo", "kasl.review.error.plan-memo-required", errors);
        String action = requiredText(detail.action(), field + "action", "kasl.review.error.plan-action-required",
                errors);
        LocalDate dueOn = detail.actionDueOn();
        if (dueOn == null) {
            errors.add(FieldMessage.of(field + "actionDueOn", "kasl.review.error.plan-due-required"));
        } else if (dueOn.isBefore(reviewedOn)) {
            errors.add(FieldMessage.of(field + "actionDueOn", "kasl.review.error.plan-due-before-review"));
        } else if (dueOn.isAfter(reviewedOn.plus(ACTION_DUE_LIMIT))) {
            errors.add(FieldMessage.of(field + "actionDueOn", "kasl.review.error.plan-due-too-late"));
        }
        return rows(check, sheet, PlanItemStatus.INSUFFICIENT, memo, action, dueOn);
    }

    /**
     * 사실이라고 답한 것. 지난 점검의 것을 조치 완료 기록 없이 넘기면 어떻게 고쳤는지 남긴다. 맡긴 업체가 없다는 문장이 사실이면 16호는 "해당 없음"이고 그 사유를 함께 적는다.
     */
    private List<PlanItemRow> trueRows(PlanReviewCheck check, @Nullable PlanCheckRequest detail, PlanReviewSheet sheet,
            boolean open, List<FieldMessage> errors) {
        String memo = open
                ? requiredText(detail == null ? null : detail.memo(), "checks." + check.key() + ".memo",
                        "kasl.review.error.plan-carried-memo", errors)
                : null;
        if (check == PlanReviewCheck.TRUSTEES && sheet.noTrustees()) {
            String reason = sheet.noTrusteesReason();
            return rows(check, sheet, PlanItemStatus.NOT_APPLICABLE, memo == null ? reason : reason + ". " + memo,
                    null, null);
        }
        return rows(check, sheet, PlanItemStatus.COMPLIANT, memo, null, null);
    }

    private List<PlanItemRow> rows(PlanReviewCheck check, PlanReviewSheet sheet, PlanItemStatus status,
            @Nullable String memo, @Nullable String action, @Nullable LocalDate dueOn) {
        Locale locale = LocaleContextHolder.getLocale();
        return check.items()
                .stream()
                .map(item -> new PlanItemRow(0, 0, item.key(), item.number(), text(item.titleKey(), locale), text(item
                        .basisKey(), locale), status, memo, action, dueOn, check.group()
                                .key(),
                        check.key(), sheet.recorded(check)))
                .toList();
    }

    /** 꼭 있어야 하는 글. 없거나 길면 오류를 더하고 {@code null}을 준다. */
    private static @Nullable String requiredText(@Nullable String value, String field, String missing,
            List<FieldMessage> errors) {
        String text = blankToNull(value);
        if (text == null) {
            errors.add(FieldMessage.of(field, missing));
        } else if (text.length() > MAX_ITEM_INPUT) {
            errors.add(FieldMessage.of(field, "kasl.review.error.too-long", MAX_ITEM_INPUT));
            return null;
        }
        return text;
    }

    private static int countOf(List<PlanItemRow> items, PlanItemStatus status) {
        return (int) items.stream()
                .filter(item -> item.status() == status)
                .count();
    }

    private static String numbersOf(List<PlanItemRow> items, PlanItemStatus status) {
        return items.stream()
                .filter(item -> item.status() == status)
                .map(item -> String.valueOf(item.number()))
                .collect(Collectors.joining(","));
    }

    /**
     * 이행 점검 기록 한 건과 항목, 항목마다 바로 앞 점검의 답.
     *
     * @throws NotFoundException
     *             없는 기록일 때
     */
    @Transactional(readOnly = true)
    public PlanReviewDetail detail(long id) {
        PlanReviewRecord review = repository.findPlanReview(id)
                .orElseThrow(() -> new NotFoundException("kasl.review.error.plan-review-missing"));
        Optional<PlanReviewRecord> previous = repository.previousPlanReview(review);
        Map<String, PlanItemStatus> previousStatus = new HashMap<>();
        previous.ifPresent(before -> repository.planReviewItems(before.id())
                .forEach(item -> previousStatus.put(item.key(), item.status())));
        List<PlanItemRow> rows = repository.planReviewItems(id);
        Map<Long, PlanFollowUp> followUps = followUps(rows, repository.lastPlanReview()
                .map(PlanReviewRecord::id)
                .orElse(0L));
        List<PlanReviewItemView> items = rows.stream()
                .map(item -> new PlanReviewItemView(item.id(), item.key(), item.number(), item.title(), item.basis(),
                        item.status(), item.memo(), item.action(), item.actionDueOn(), previousStatus.get(item.key()),
                        followUps.get(item.id()), item.checkKey(), item.checkText()))
                .toList();
        return new PlanReviewDetail(withFollowUpCounts(review), items,
                previous.map(PlanReviewRecord::reviewedOn)
                        .orElse(null));
    }

    /**
     * 이행 점검 기록(점검일이 최근인 것부터).
     */
    @Transactional(readOnly = true)
    public PageResponse<PlanReviewRecord> list(PageRequestParams page) {
        return PageResponse.of(repository.listPlanReviews(page.offset(), page.size())
                .stream()
                .map(this::withFollowUpCounts)
                .toList(), page, repository.countPlanReviews());
    }

    /**
     * 점검 알림: 시행 중이거나 시행 예정인 내부 관리계획·처리방침 없음, 갱신 필요, 아동용 개인정보 안내 없음·확인 필요, 이행 점검 1년 경과.
     */
    public List<ReviewAlert> alerts() {
        List<ReviewAlert> alerts = new ArrayList<>();
        if (documents.neitherCurrentNorScheduled(PolicyKind.PRIVACY_POLICY)) {
            alerts.add(ReviewAlert.of(CoreReviewAlertType.PRIVACY_POLICY_MISSING, "no-current"));
        }
        // 처리방침을 시행한 뒤 비회원 댓글이나 방문자 AI를 켰거나 AI 업체를 바꾼 사이트: 새 버전을 시행할 때까지 받지 않는다. 할 일(새 버전 시행)이 같아 갱신하라고 한 번 더 알리지 않는다
        if (!privacyGapAlert(alerts)) {
            outdatedAlert(alerts, PolicyKind.PRIVACY_POLICY, CoreReviewAlertType.PRIVACY_POLICY_OUTDATED);
        }
        // 아동용 개인정보 안내: 없음(14세 미만 가입을 켠 사이트만), 갱신 필요, 처리방침이 바뀐 뒤 확인 안 함
        if (documents.childPrivacyMissing()) {
            alerts.add(ReviewAlert.of(CoreReviewAlertType.CHILD_PRIVACY_MISSING, "no-current"));
        }
        outdatedAlert(alerts, PolicyKind.CHILD_PRIVACY, CoreReviewAlertType.CHILD_PRIVACY_OUTDATED);
        // 이용약관: 없음(회원 가입을 받거나 신고·임시조치를 하는 게시물을 받는 사이트만). 글은 시행하기 전에 막혀 있는 것을 알린다
        documents.termsMissing()
                .ifPresent(purpose -> alerts.add(ReviewAlert.of(CoreReviewAlertType.TERMS_MISSING,
                        "no-current-" + purpose.suffix())));
        // 회원용 약관만 시행한 뒤 비회원 댓글을 켠 사이트: 새 버전을 시행할 때까지 비회원 댓글을 받지 않는다
        if (!documents.termsGuestsUncovered() || !guestUncoveredAlert(alerts)) {
            outdatedAlert(alerts, PolicyKind.TERMS, CoreReviewAlertType.TERMS_OUTDATED);
        }
        // 초안 작성 도우미의 질문이 바뀜: 답이 공개 사실은 아니지만 법령 개정으로 기재 사항이 바뀐 경우라 알린다
        int questionChanges = documents.questionChanges();
        if (questionChanges > 0) {
            alerts.add(ReviewAlert.counted(CoreReviewAlertType.POLICY_QUESTIONS_CHANGED, "changed", questionChanges));
        }
        int termsQuestionChanges = documents.termsQuestionChanges();
        if (termsQuestionChanges > 0) {
            alerts.add(ReviewAlert.counted(CoreReviewAlertType.TERMS_QUESTIONS_CHANGED, "changed",
                    termsQuestionChanges));
        }
        int planQuestionChanges = documents.internalPlanQuestionChanges();
        if (planQuestionChanges > 0) {
            alerts.add(ReviewAlert.counted(CoreReviewAlertType.INTERNAL_PLAN_QUESTIONS_CHANGED, "changed",
                    planQuestionChanges));
        }
        documents.childPrivacyCheck()
                .ifPresent(check -> {
                    LocalDate effectiveOn = KstTime.toDate(check.privacyEffectiveFrom());
                    alerts.add(new ReviewAlert(CoreReviewAlertType.CHILD_PRIVACY_CHECK,
                            check.privacyStatus() == PolicyStatus.SCHEDULED ? "privacy-scheduled" : "privacy-changed",
                            null, effectiveOn, List.of(check.privacyVersion(), effectiveOn)));
                });
        // 미흡 항목의 조치 기한: 시행 중인 계획이 없어도 점검과 미흡이 생기므로 아래의 이른 return보다 앞에 둔다
        PlanActionDue due = actionDue();
        if (due.overdue() > 0) {
            alerts.add(new ReviewAlert(CoreReviewAlertType.PLAN_REVIEW_ACTION_DUE, "overdue", due.overdue(),
                    due.overdueEarliest(), List.of(due.overdue())));
        }
        if (due.soon() > 0) {
            alerts.add(new ReviewAlert(CoreReviewAlertType.PLAN_REVIEW_ACTION_DUE, "soon", due.soon(),
                    due.soonEarliest(), List.of(due.soon())));
        }
        outdatedAlert(alerts, PolicyKind.INTERNAL_PLAN, CoreReviewAlertType.INTERNAL_PLAN_OUTDATED);
        if (!documents.hasCurrent(PolicyKind.INTERNAL_PLAN)) {
            // 제4조 ① 단서로 생략한다고 기록했으면 알리지 않는다(사이트 공개 준비의 내부 관리계획 단계와 같은 판정)
            if (documents.neitherCurrentNorScheduled(PolicyKind.INTERNAL_PLAN) && omission.get()
                    .isEmpty()) {
                alerts.add(ReviewAlert.of(CoreReviewAlertType.INTERNAL_PLAN_MISSING, "no-current"));
            }
            return alerts;
        }
        Optional<LocalDate> last = repository.lastPlanReviewedOn();
        Optional<LocalDate> baseline = last.or(() -> repository.firstInternalPlanEffectiveFrom()
                .map(KstTime::toDate));
        if (baseline.isPresent()) {
            LocalDate dueOn = baseline.get()
                    .plus(ComplianceDefaults.INTERNAL_PLAN_REVIEW_INTERVAL);
            if (dueOn.isBefore(KstTime.today(clock))) {
                // 점검 기록은 보관 기간이 지나면 모두 파기한다. 기록이 없으면 앞선 점검이 있었는지 알 수 없으므로 첫 시행일부터 센 기한을 적지 않는다
                alerts.add(last.isPresent()
                        ? ReviewAlert.dated(CoreReviewAlertType.PLAN_REVIEW_DUE, "interval-passed", dueOn)
                        : ReviewAlert.of(CoreReviewAlertType.PLAN_REVIEW_DUE, "never-reviewed"));
            }
        }
        return alerts;
    }

    /**
     * 사이트 설정이 달라져 문서를 고쳐야 하면 알린다. 시행 예정인 버전이 지금의 설정과 맞으면 알리지 않는다({@link PolicyDocuments#update}). 초안이 있으면 새 버전을 만들 수
     * 없으므로 그 초안에 반영하라고 하고, 시행 예정인 버전이 다르면 그 버전의 예약을 취소하고 고치라고 한다.
     */
    private void outdatedAlert(List<ReviewAlert> alerts, PolicyKind kind, CoreReviewAlertType type) {
        PolicyUpdate update = documents.update(kind);
        if (!update.needed()) {
            return;
        }
        PolicyPendingVersion pending = update.pending();
        int changed = update.changedFacts();
        if (pending == null) {
            alerts.add(ReviewAlert.counted(type, "facts-changed", changed));
        } else if (pending.status() == PolicyStatus.SCHEDULED) {
            alerts.add(new ReviewAlert(type, "facts-changed-scheduled", changed, null,
                    List.of(changed, pending.version(), KstTime.toDate(Objects.requireNonNull(pending
                            .effectiveFrom())))));
        } else {
            alerts.add(new ReviewAlert(type, "facts-changed-draft", changed, null, List.of(changed, pending
                    .version())));
        }
    }

    /**
     * 켠 기능(비회원 댓글, 방문자 AI)을 시행 중인 처리방침이 다루지 않아 받지 않는다. 다루는 버전이 시행 예정이면 할 일이 끝났으므로 알리지 않고, 시행 예정인 버전도 다루지 않는 것이 있으면 그
     * 버전을 고치라고 한다. 초안이 있으면 새 버전을 만들 수 없으므로 그 초안에 반영하라고 한다.
     *
     * @return 알렸는지
     */
    private boolean privacyGapAlert(List<ReviewAlert> alerts) {
        Set<PrivacyPolicyGap> gaps = documents.privacyGaps();
        if (gaps.isEmpty()) {
            return false;
        }
        Optional<PolicyDocument> scheduled = documents.scheduled(PolicyKind.PRIVACY_POLICY);
        if (scheduled.isPresent()) {
            Set<PrivacyPolicyGap> remaining = documents.privacyGaps(scheduled.get()
                    .id());
            if (remaining.isEmpty()) {
                return false;
            }
            alerts.add(new ReviewAlert(CoreReviewAlertType.PRIVACY_POLICY_MISSING, CoreLaunchSteps.gapReason(remaining)
                    + "-scheduled", null, null,
                    List.of(scheduled.get()
                            .version(),
                            KstTime.toDate(Objects.requireNonNull(scheduled.get()
                                    .effectiveFrom())))));
            return true;
        }
        PolicyPendingVersion pending = documents.update(PolicyKind.PRIVACY_POLICY)
                .pending();
        String reason = CoreLaunchSteps.gapReason(gaps);
        alerts.add(pending == null
                ? ReviewAlert.of(CoreReviewAlertType.PRIVACY_POLICY_MISSING, reason)
                : new ReviewAlert(CoreReviewAlertType.PRIVACY_POLICY_MISSING, reason + "-draft", null, null, List.of(
                        pending.version())));
        return true;
    }

    /**
     * 비회원이 쓴 댓글을 다루는 약관이 시행 중이 아니라 비회원 댓글을 받지 않는다. 다루는 버전이 시행 예정이면 할 일이 끝났으므로 알리지 않고, 시행 예정인 버전도 다루지 않으면 그 버전을 고치라고 한다.
     * 초안이 있으면 새 버전을 만들 수 없으므로 그 초안에 반영하라고 한다.
     *
     * @return 알렸는지
     */
    private boolean guestUncoveredAlert(List<ReviewAlert> alerts) {
        Optional<PolicyDocument> scheduled = documents.scheduled(PolicyKind.TERMS);
        if (scheduled.isEmpty()) {
            PolicyPendingVersion pending = documents.update(PolicyKind.TERMS)
                    .pending();
            alerts.add(pending == null
                    ? ReviewAlert.of(CoreReviewAlertType.TERMS_MISSING, "guest-uncovered")
                    : new ReviewAlert(CoreReviewAlertType.TERMS_MISSING, "guest-uncovered-draft", null, null, List.of(
                            pending.version())));
            return true;
        }
        if (!documents.termsCoverGuests(scheduled.get()
                .id())) {
            alerts.add(new ReviewAlert(CoreReviewAlertType.TERMS_MISSING, "guest-uncovered-scheduled", null, null,
                    List.of(scheduled.get()
                            .version(),
                            KstTime.toDate(Objects.requireNonNull(scheduled.get()
                                    .effectiveFrom())))));
            return true;
        }
        return false;
    }

    /**
     * 가장 최근 점검의 미흡 항목 가운데 조치 기한이 지난 것과 {@value #ACTION_ALERT_DAYS}일 안으로 다가온 것의 수와 가장 이른 기한. 조치 완료와 다음 점검에서 다시 판단하는 항목은
     * 세지 않는다. 대시보드 알림과 메일({@link PlanActionAlerts})이 같은 판단을 쓴다.
     */
    public PlanActionDue actionDue() {
        Optional<PlanReviewRecord> latest = repository.lastPlanReview();
        if (latest.isEmpty() || latest.get()
                .counts()
                .insufficient() == 0) {
            return PlanActionDue.NONE;
        }
        LocalDate today = KstTime.today(clock);
        LocalDate soonLimit = today.plusDays(ACTION_ALERT_DAYS);
        int overdue = 0;
        int soon = 0;
        LocalDate overdueEarliest = null;
        LocalDate soonEarliest = null;
        long latestId = latest.get()
                .id();
        for (PlanFollowUp followUp : followUps(PlanFollowUps.onePerCheck(repository.planReviewItems(latestId)),
                latestId)
                .values()) {
            LocalDate dueOn = followUp.dueOn();
            if (followUp.state() == PlanFollowUpState.OVERDUE) {
                overdue++;
                overdueEarliest = overdueEarliest == null || dueOn.isBefore(overdueEarliest) ? dueOn : overdueEarliest;
            } else if (followUp.state() == PlanFollowUpState.IN_PROGRESS && !dueOn.isAfter(soonLimit)) {
                soon++;
                soonEarliest = soonEarliest == null || dueOn.isBefore(soonEarliest) ? dueOn : soonEarliest;
            }
        }
        return new PlanActionDue(overdue, soon, overdueEarliest, soonEarliest);
    }

    /**
     * 미흡 항목의 조치 기한 알림의 값.
     *
     * @param overdue
     *            기한이 지난 항목 수
     * @param soon
     *            기한이 {@value PlanReviews#ACTION_ALERT_DAYS}일 안인 항목 수
     * @param overdueEarliest
     *            기한이 지난 항목의 가장 이른 기한
     * @param soonEarliest
     *            다가온 항목의 가장 이른 기한
     */
    public record PlanActionDue(int overdue, int soon, @Nullable LocalDate overdueEarliest,
            @Nullable LocalDate soonEarliest) {

        /** 알릴 것이 없음. */
        public static final PlanActionDue NONE = new PlanActionDue(0, 0, null, null);

        /** 알릴 것이 있는지. */
        public boolean any() {
            return overdue > 0 || soon > 0;
        }
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
