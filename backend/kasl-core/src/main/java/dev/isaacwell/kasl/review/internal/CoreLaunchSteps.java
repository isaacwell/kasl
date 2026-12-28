package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.policy.PolicyMissingSetting;
import dev.isaacwell.kasl.policy.PolicyStatus;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDocumentDetail;
import dev.isaacwell.kasl.policy.PolicyViews.PolicyDocumentSummary;
import dev.isaacwell.kasl.policy.PrivacyPolicyGap;
import dev.isaacwell.kasl.policy.TermsPurpose;
import dev.isaacwell.kasl.policy.internal.InternalPlanOmission;
import dev.isaacwell.kasl.policy.internal.InternalPlanOmissions;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepCheck;
import dev.isaacwell.kasl.review.LaunchStepDuty;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import dev.isaacwell.kasl.review.LaunchStepState;
import dev.isaacwell.kasl.review.LaunchStepStatus;
import dev.isaacwell.kasl.review.ReviewAlertType;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.HostJobState;
import dev.isaacwell.kasl.status.internal.HostJobStatus;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 코어의 사이트 공개 준비 단계. 판정은 점검 알림과 같은 메소드를 부른다: 처리방침·이용약관·아동용 안내·내부 관리계획은 {@link PolicyDocuments}, 연락처는
 * {@link PolicyContacts#missingRequired()}(법정 최소. 작성지침의 권장은 단계로 두지 않고 연락처 화면의 상태 줄이 알린다), 초안을 막는 설정은
 * {@link PolicyDocuments#missing(PolicyKind)}, 내부 관리계획의 생략은 {@link InternalPlanOmissions}.
 *
 * <p>
 * 신고 모듈의 저작권 수령인(차례 800)은 그 모듈이 더한다.
 */
public class CoreLaunchSteps implements LaunchStepProvider {

    /** 단계 문구의 메시지 키 앞부분. */
    public static final String MESSAGE_PREFIX = "kasl.launch.step.";

    /** 첫 백업을 맡는 역할의 이름({@code kasl.status.external-roles}). */
    public static final String BACKUP_ROLE = "backup";

    /** 백업 작업의 결과 파일 이름. */
    static final String BACKUP_JOB = "backup";

    /** 처리방침과 이용약관 문서를 찾을 때 볼 최근 버전 수. 시행 예정과 초안은 한 번에 하나뿐이라 앞의 몇 개에 있다. */
    private static final int RECENT_VERSIONS = 5;

    private final AdminAccounts accounts;

    private final Settings settings;

    private final PolicyContacts contacts;

    private final PolicyDocuments documents;

    private final InternalPlanOmissions omissions;

    private final PrivacyTrainings trainings;

    private final HostJobStatusReader statusReader;

    private final boolean siteBackup;

    /**
     * @param accounts
     *            관리자 계정
     * @param settings
     *            설정 저장소(사이트 이름)
     * @param contacts
     *            처리방침에 적는 연락처
     * @param documents
     *            처리방침·이용약관·아동용 안내·내부 관리계획
     * @param omissions
     *            내부 관리계획의 생략 기록
     * @param trainings
     *            개인정보취급자 교육
     * @param statusReader
     *            서버 작업 결과 파일
     * @param siteBackup
     *            첫 백업 단계를 넣는지: 결과 파일 폴더가 있고 백업 역할이 사이트 것일 때(기관 것으로 바꿨으면 결과 파일이 없는 것이 정상이다)
     */
    public CoreLaunchSteps(AdminAccounts accounts, Settings settings,
            PolicyContacts contacts, PolicyDocuments documents, InternalPlanOmissions omissions,
            PrivacyTrainings trainings, HostJobStatusReader statusReader, boolean siteBackup) {
        this.accounts = accounts;
        this.settings = settings;
        this.contacts = contacts;
        this.documents = documents;
        this.omissions = omissions;
        this.trainings = trainings;
        this.statusReader = statusReader;
        this.siteBackup = siteBackup;
    }

    @Override
    public List<LaunchStep> launchSteps() {
        List<LaunchStep> steps = new ArrayList<>();
        steps.add(step("mail-check", 100, LaunchStepDuty.RECOMMENDED, null, "account", List.of(), this::mailCheck));
        steps.add(step("site-name", 200, LaunchStepDuty.RECOMMENDED, null, "site-settings-basic", List.of(),
                () -> settings.get(SiteSettings.SITE_NAME)
                        .isBlank() ? LaunchStepStatus.open() : LaunchStepStatus.done()));
        steps.add(policyContacts());
        steps.add(step("privacy-policy-draft", 500, LaunchStepDuty.REQUIRED, "kasl.launch.basis.pipa-30-1",
                "policy-documents", List.of(), () -> draft(PolicyKind.PRIVACY_POLICY, "privacy-policy-draft")));
        LaunchStep privacyEffect = step("privacy-policy-effect", 600, LaunchStepDuty.REQUIRED,
                "kasl.launch.basis.pipa-30-1-2", "policy-documents",
                List.of(CoreReviewAlertType.PRIVACY_POLICY_MISSING), this::privacyEffect);
        Set<PrivacyPolicyGap> gaps = documents.privacyGaps();
        steps.add(gaps.isEmpty() ? privacyEffect : privacyEffect.withReason(privacyUncovered(gaps)));
        documents.termsPurpose()
                .ifPresent(purpose -> {
                    // 이유는 시행하기 전에 막혀 있는 것(회원 가입, 비회원 댓글)과 물건이나 유료 서비스를 파는지에 따라 다르다
                    String basis = purpose == TermsPurpose.SALES
                            ? "kasl.launch.basis.terms-sales"
                            : "kasl.launch.basis.terms";
                    steps.add(step("terms-draft", 620, LaunchStepDuty.REQUIRED, basis,
                            "terms-documents", List.of(),
                            () -> draft(PolicyKind.TERMS, "terms-draft")).withReason(purpose.suffix()));
                    steps.add(step("terms-effect", 640, LaunchStepDuty.REQUIRED, basis,
                            "terms-documents",
                            List.of(CoreReviewAlertType.TERMS_MISSING), this::termsEffect)
                            .withReason(documents.termsGuestsUncovered() ? guestsUncovered() : purpose.suffix()));
                });
        if (documents.available(PolicyKind.CHILD_PRIVACY)) {
            steps.add(step("child-privacy", 700, LaunchStepDuty.RECOMMENDED, null, "policy-documents",
                    List.of(CoreReviewAlertType.CHILD_PRIVACY_MISSING),
                    this::childPrivacy));
        }
        // 공개한 사이트의 교육 기록이 보관 기간이 지나 모두 파기되었으면 끝낸 단계를 다시 할 일로 되돌리지 않는다: 단계를 빼면
        // 점검 알림이 교육할 관리자를 알린다. 기록이 없는데 완료라고 하지도 않는다
        if (!documents.hasCurrent(PolicyKind.PRIVACY_POLICY) || !trainings.recordsMayBePurged()) {
            steps.add(privacyTraining());
        }
        steps.add(step("internal-plan", 900, LaunchStepDuty.REQUIRED_UNLESS_EXEMPT, "kasl.launch.basis.safety-4-1",
                "internal-plan-documents", List.of(CoreReviewAlertType.INTERNAL_PLAN_MISSING), this::internalPlan));
        if (siteBackup) {
            steps.add(step("first-backup", 1000, LaunchStepDuty.RECOMMENDED, null, null, List.of(),
                    this::firstBackup));
        }
        return steps;
    }

    /**
     * 처리방침에 적는 정보. 연락처와 함께 열람 요구에 답변할 때 넣는 안내 문구를 누구에게 안내할지까지 정해야 완료다: 정하지 않으면 다음 단계에서 도우미로 초안을 만들 수 없다. 남은 것이 그 선택뿐이면
     * 이유와 갈 곳이 다르다. 처리방침을 시행한 뒤에는 연락처만 본다(직접 써서 시행한 사이트에 법이 요구하지 않는 선택을 법정 단계로 되돌리지 않는다).
     */
    private LaunchStep policyContacts() {
        boolean contactsMissing = !contacts.missingRequired()
                .isEmpty();
        if (contactsMissing || documents.hasCurrent(PolicyKind.PRIVACY_POLICY)
                || !documents.missing(PolicyKind.PRIVACY_POLICY)
                        .settings()
                        .contains(PolicyMissingSetting.ACCESS_NOTICE)) {
            return policyContacts("policy-contacts", contactsMissing);
        }
        return policyContacts("access-response-notice", true).withReason("access-notice");
    }

    private static LaunchStep policyContacts(String link, boolean open) {
        return step("policy-contacts", 400, LaunchStepDuty.REQUIRED, "kasl.launch.basis.pipa-30-1-6", link, List.of(),
                () -> open ? LaunchStepStatus.open() : LaunchStepStatus.done());
    }

    /**
     * 개인정보취급자 교육. 기록이 하나라도 있으면 완료이고, 그 뒤 새로 더한 관리자와 정기 교육은 점검 알림이 맡는다. 직원 없이 대표자 혼자 운영하는 곳에는 교육할 취급자가 없으므로 구분과 이유가 다르다.
     */
    private LaunchStep privacyTraining() {
        PrivacyTrainingDuty found = trainings.duty();
        LaunchStepDuty duty = switch (found) {
            case REQUIRED -> LaunchStepDuty.REQUIRED;
            case DEPENDS -> LaunchStepDuty.REQUIRED_UNLESS_EXEMPT;
            case RECOMMENDED -> LaunchStepDuty.RECOMMENDED;
        };
        return step("privacy-training", 850, duty, duty.statutory() ? "kasl.launch.basis.pipa-28-2" : null,
                "privacy-training", List.of(CoreReviewAlertType.PRIVACY_TRAINING_DUE),
                () -> trainings.recorded() ? LaunchStepStatus.done() : LaunchStepStatus.open())
                .withReason(found.name()
                        .toLowerCase(Locale.ROOT))
                .withAlertsOutsideList();
    }

    private static LaunchStep step(String code, int order, LaunchStepDuty duty, @Nullable String basisKey,
            @Nullable String link, List<ReviewAlertType> alertKinds, LaunchStepCheck check) {
        return new LaunchStep(code, order, duty, MESSAGE_PREFIX + code, basisKey, link, alertKinds, check);
    }

    /** 이메일을 확인한 최고관리자가 1명 이상: 확인 링크를 눌렀다는 것은 이 사이트의 메일이 도착했다는 뜻이다. */
    private LaunchStepStatus mailCheck() {
        return accounts.activeSuperAdmins()
                .stream()
                .anyMatch(AdminAccount::emailVerified) ? LaunchStepStatus.done() : LaunchStepStatus.open();
    }

    /** 그 문서가 있고(초안·시행 예정·시행 중) 초안이면 본문을 썼고 작성할 자리가 0. 만들기만 한 빈 초안은 할 일이다. */
    private LaunchStepStatus draft(PolicyKind kind, String code) {
        if (documents.hasCurrent(kind)) {
            return LaunchStepStatus.done();
        }
        Optional<PolicyDocumentSummary> scheduled = recent(kind, PolicyStatus.SCHEDULED);
        if (scheduled.isPresent()) {
            return LaunchStepStatus.done()
                    .withLinkId(scheduled.get()
                            .id());
        }
        Optional<PolicyDocumentSummary> draft = recent(kind, PolicyStatus.DRAFT);
        if (draft.isEmpty()) {
            return LaunchStepStatus.open();
        }
        long id = draft.get()
                .id();
        PolicyDocumentDetail document = documents.get(id);
        if (PolicyDocuments.emptyBody(document.bodyHtml())) {
            return LaunchStepStatus.open()
                    .withLinkId(id);
        }
        int placeholders = document.placeholders();
        if (placeholders == 0) {
            return LaunchStepStatus.done()
                    .withLinkId(id);
        }
        return LaunchStepStatus.of(LaunchStepState.OPEN, MESSAGE_PREFIX + code + ".note.placeholders",
                placeholders)
                .withLinkId(id);
    }

    /** 그 문서가 시행 중. 시행 예정이면 완료가 아니라 기다림이다. */
    private LaunchStepStatus effect(PolicyKind kind, String code) {
        if (documents.hasCurrent(kind)) {
            return LaunchStepStatus.done();
        }
        Optional<PolicyDocumentSummary> scheduled = recent(kind, PolicyStatus.SCHEDULED);
        if (scheduled.isPresent()) {
            return scheduled(scheduled.get(), code);
        }
        return LaunchStepStatus.open()
                .withLinkId(recent(kind, PolicyStatus.DRAFT).map(PolicyDocumentSummary::id)
                        .orElse(null));
    }

    /**
     * 처리방침이 시행 중. 켠 기능(비회원 댓글, 방문자 AI)을 시행 중인 버전이 다루지 않아 받지 않고 있으면 다시 할 일이다: 이 단계가 처리방침의 점검 알림을 대신하므로, 끝난 것으로 보이면
     * 최고관리자가 알 길이 없다. 모두 다루는 새 버전이 시행 예정이면 기다림이다.
     */
    private LaunchStepStatus privacyEffect() {
        if (documents.privacyGaps()
                .isEmpty()) {
            return effect(PolicyKind.PRIVACY_POLICY, "privacy-policy-effect");
        }
        Optional<PolicyDocumentSummary> scheduled = recent(PolicyKind.PRIVACY_POLICY, PolicyStatus.SCHEDULED);
        if (scheduled.isPresent()) {
            long id = scheduled.get()
                    .id();
            return documents.privacyGaps(id)
                    .isEmpty()
                            ? scheduled(scheduled.get(), "privacy-policy-effect")
                            : LaunchStepStatus.of(LaunchStepState.OPEN, MESSAGE_PREFIX
                                    + "privacy-policy-effect.note.uncovered",
                                    scheduled.get()
                                            .version())
                                    .withLinkId(id);
        }
        return LaunchStepStatus.open()
                .withLinkId(recent(PolicyKind.PRIVACY_POLICY, PolicyStatus.DRAFT).map(PolicyDocumentSummary::id)
                        .orElse(null));
    }

    /** 켠 기능을 다루지 않는 처리방침이 시행 중일 때의 이유: 시행할 초안이 없으면 새 버전을 만드는 일이 먼저다. */
    private String privacyUncovered(Set<PrivacyPolicyGap> gaps) {
        String reason = gapReason(gaps);
        return recent(PolicyKind.PRIVACY_POLICY, PolicyStatus.DRAFT).isPresent() ? reason + "-draft" : reason;
    }

    /** 처리방침이 다루지 않는 기능에 맞는 문구의 이름. 점검 알림도 같은 이름을 쓴다. */
    static String gapReason(Set<PrivacyPolicyGap> gaps) {
        if (gaps.size() > 1) {
            return "guest-and-ai-uncovered";
        }
        return gaps.contains(PrivacyPolicyGap.GUEST_COMMENTS) ? "guest-uncovered" : "visitor-ai-uncovered";
    }

    /**
     * 이용약관이 시행 중. 시행 중인 버전이 비회원이 쓴 댓글을 다루지 않아 비회원 댓글을 받지 않고 있으면 다시 할 일이다: 이 단계가 약관의 점검 알림을 대신하므로, 끝난 것으로 보이면 최고관리자가 알
     * 길이 없다. 비회원을 다루는 새 버전이 시행 예정이면 기다림이다.
     */
    private LaunchStepStatus termsEffect() {
        if (!documents.termsGuestsUncovered()) {
            return effect(PolicyKind.TERMS, "terms-effect");
        }
        Optional<PolicyDocumentSummary> scheduled = recent(PolicyKind.TERMS, PolicyStatus.SCHEDULED);
        if (scheduled.isPresent()) {
            long id = scheduled.get()
                    .id();
            return documents.termsCoverGuests(id)
                    ? scheduled(scheduled.get(), "terms-effect")
                    : LaunchStepStatus.of(LaunchStepState.OPEN, MESSAGE_PREFIX + "terms-effect.note.guest-uncovered",
                            scheduled.get()
                                    .version())
                            .withLinkId(id);
        }
        return LaunchStepStatus.open()
                .withLinkId(recent(PolicyKind.TERMS, PolicyStatus.DRAFT).map(PolicyDocumentSummary::id)
                        .orElse(null));
    }

    /** 비회원 댓글을 다루지 않는 약관이 시행 중일 때의 이유: 시행할 초안이 없으면 새 버전을 만드는 일이 먼저다. */
    private String guestsUncovered() {
        return recent(PolicyKind.TERMS, PolicyStatus.DRAFT).isPresent() ? "guest-uncovered-draft" : "guest-uncovered";
    }

    private static LaunchStepStatus scheduled(PolicyDocumentSummary document, String code) {
        return LaunchStepStatus.of(LaunchStepState.WAITING, MESSAGE_PREFIX + code + ".note.scheduled",
                KstTime.toDate(Objects.requireNonNull(document.effectiveFrom())))
                .withLinkId(document.id());
    }

    /** 아동용 개인정보 안내가 시행 중. 시행 예정이면 기다림이다. */
    private LaunchStepStatus childPrivacy() {
        return documents.hasCurrent(PolicyKind.CHILD_PRIVACY)
                ? LaunchStepStatus.done()
                : scheduledOrOpen(PolicyKind.CHILD_PRIVACY, "child-privacy");
    }

    private LaunchStepStatus scheduledOrOpen(PolicyKind kind, String code) {
        return recent(kind, PolicyStatus.SCHEDULED).map(document -> scheduled(document, code))
                .orElseGet(LaunchStepStatus::open);
    }

    /** 내부 관리계획이 시행 중이거나, 제4조 ① 단서로 생략한다고 기록했다. 시행 예정이면 기다림이다. */
    private LaunchStepStatus internalPlan() {
        if (documents.hasCurrent(PolicyKind.INTERNAL_PLAN)) {
            return LaunchStepStatus.done();
        }
        Optional<InternalPlanOmission> omission = omissions.current();
        if (omission.isPresent()) {
            return LaunchStepStatus.of(LaunchStepState.DONE, MESSAGE_PREFIX + "internal-plan.note.omitted",
                    KstTime.toDate(omission.get()
                            .recordedAt()),
                    omission.get()
                            .recordedByName());
        }
        LaunchStepStatus status = scheduledOrOpen(PolicyKind.INTERNAL_PLAN, "internal-plan");
        // 처리방침에는 담당부서만 적어도 되지만 내부 관리계획의 초안에는 보호책임자의 성명이 있어야 한다
        if (status.state() == LaunchStepState.OPEN && contacts.missingRequired()
                .isEmpty()
                && recent(PolicyKind.INTERNAL_PLAN, PolicyStatus.DRAFT).isEmpty()
                && documents.missing(PolicyKind.INTERNAL_PLAN)
                        .settings()
                        .contains(PolicyMissingSetting.OFFICER_NAME)) {
            return LaunchStepStatus.of(LaunchStepState.OPEN, MESSAGE_PREFIX + "internal-plan.note.officer-name");
        }
        return status;
    }

    /** 백업 작업이 한 번 성공했다. 결과 파일이 없거나 성공하지 않았으면 기다림이다(실패는 서버 작업 알림이 따로 알린다). */
    private LaunchStepStatus firstBackup() {
        Optional<HostJobStatus> backup = statusReader.read(BACKUP_JOB);
        if (backup.isPresent() && backup.get()
                .state() == HostJobState.OK) {
            return LaunchStepStatus.done();
        }
        // "기다림" 배지와 이유가 이미 첫 백업을 기다린다고 말하므로 상태 글을 따로 두지 않는다
        return LaunchStepStatus.waiting();
    }

    private Optional<PolicyDocumentSummary> recent(PolicyKind kind, PolicyStatus status) {
        return documents.list(kind, new PageRequestParams(1, RECENT_VERSIONS))
                .items()
                .stream()
                .filter(document -> document.status() == status)
                .findFirst();
    }
}
