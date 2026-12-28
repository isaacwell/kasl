package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpAccessRule;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyContactsView;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions.PlanOperation;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.privacy.PrivacyIncident;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.review.MalwareScanKind;
import dev.isaacwell.kasl.review.ReviewViews.MalwareScanRecord;
import dev.isaacwell.kasl.review.ReviewViews.PlanAccountView;
import dev.isaacwell.kasl.status.HostJobState;
import dev.isaacwell.kasl.status.internal.HostJobStatus;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.status.internal.OperatorTasks;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 이행 점검의 확인할 것 옆에 보일 이 사이트의 지금 값을 모은다. 읽기만 하고 판단하지 않는다.
 */
public class PlanReviewSiteReader {

    /** 한 번에 읽는 유출 사고의 수. 한 해의 사고가 이보다 많은 사이트는 없다고 본다. */
    private static final int INCIDENT_LIMIT = 1000;

    private final ReviewRecordRepository repository;

    private final AdminRoles roles;

    private final AdminMenus menus;

    private final PolicyContacts contacts;

    private final PolicyQuestions questions;

    private final DormantAccounts dormant;

    private final IpAccess ipAccess;

    private final Duration idleTimeout;

    private final HostJobStatusReader statusReader;

    private final boolean statusConfigured;

    private final MalwareScanLog scans;

    private final RetentionHoldOperations holds;

    private final AccessReviews accessReviews;

    private final PrivacyIncidents incidents;

    private final PrivacyTrainings trainings;

    private final Clock clock;

    /**
     * @param repository
     *            계정과 감사 로그의 수
     * @param roles
     *            역할의 권한
     * @param menus
     *            개인정보를 다루는 메뉴
     * @param contacts
     *            처리방침 연락처
     * @param questions
     *            초안 작성 도우미의 답
     * @param dormant
     *            장기 미사용 계정
     * @param ipAccess
     *            IP 접근 제어
     * @param idleTimeout
     *            자동 로그아웃까지의 시간
     * @param statusReader
     *            서버 작업의 결과
     * @param statusConfigured
     *            서버 작업의 결과 파일을 받는지
     * @param scans
     *            악성프로그램 검사
     * @param holds
     *            자동 삭제 보류
     * @param incidents
     *            유출 사고 기록
     * @param accessReviews
     *            접속기록 점검
     * @param trainings
     *            개인정보취급자 교육
     * @param clock
     *            현재 시각의 출처
     */
    public PlanReviewSiteReader(ReviewRecordRepository repository, AdminRoles roles, AdminMenus menus,
            PolicyContacts contacts, PolicyQuestions questions, DormantAccounts dormant, IpAccess ipAccess,
            Duration idleTimeout, HostJobStatusReader statusReader, boolean statusConfigured, MalwareScanLog scans,
            RetentionHoldOperations holds, PrivacyIncidents incidents, AccessReviews accessReviews,
            PrivacyTrainings trainings, Clock clock) {
        this.repository = repository;
        this.roles = roles;
        this.menus = menus;
        this.contacts = contacts;
        this.questions = questions;
        this.dormant = dormant;
        this.ipAccess = ipAccess;
        this.idleTimeout = idleTimeout;
        this.statusReader = statusReader;
        this.statusConfigured = statusConfigured;
        this.scans = scans;
        this.holds = holds;
        this.incidents = incidents;
        this.accessReviews = accessReviews;
        this.trainings = trainings;
        this.clock = clock;
    }

    /**
     * 이 사이트의 지금 값을 읽는다.
     *
     * @param since
     *            기준일의 0시. 이 뒤의 것을 센다
     */
    public PlanReviewSite read(Instant since) {
        PolicyContactsView contact = contacts.view();
        PlanOperation operation = questions.planOperation();
        List<IpAccessRule> rules = ipAccess.allRules();
        HostJobStatus serverReview = job(OperatorTasks.SERVER_ACCESS_REVIEW);
        HostJobStatus backup = job(CoreLaunchSteps.BACKUP_JOB);
        HostJobStatus scan = job(MalwareScanKind.FULL_SCAN.job());
        List<PrivacyIncident> found = incidents.list(0, INCIDENT_LIMIT);
        return new PlanReviewSite(contact.officerName(), contact.officerTitle(), contact.officerPhone(),
                contact.officerEmail(), operation.solo(), operation.ownServerRoom(), operation.trustees(), accounts(),
                repository.countAudit(List.of("auth.account.role-change"), since),
                repository.countAudit(List.of("auth.account.suspend"), since), dormant.list()
                        .items()
                        .size(),
                ipAccess.domesticOnly(), rules.stream()
                        .filter(rule -> rule.kind() != IpRuleKind.BLOCK)
                        .count(),
                rules.stream()
                        .filter(rule -> rule.kind() == IpRuleKind.BLOCK)
                        .count(),
                idleTimeout.toMinutes(), statusConfigured, finishedOn(serverReview), ok(serverReview),
                repository.countAudit(List.of("personal-data.export"), since), finishedOn(backup), ok(backup),
                holds.count(false), finishedOn(scan), detections(since), scans.alerts()
                        .stream()
                        .anyMatch(alert -> alert.type() == CoreReviewAlertType.MALWARE_SCAN_STALE),
                found.stream()
                        .filter(incident -> !incident.knownAt()
                                .isBefore(since))
                        .count(),
                found.stream()
                        .filter(incident -> incident.closedAt() == null)
                        .count(),
                accessReviews.unreviewedMonths(), trainings.untrainedCount());
    }

    private List<PlanAccountView> accounts() {
        Set<String> personal = menus.all()
                .stream()
                .filter(AdminMenu::personalData)
                .map(AdminMenu::key)
                .collect(Collectors.toSet());
        Map<Long, Boolean> byRole = new HashMap<>();
        return repository.accounts()
                .stream()
                .filter(account -> account.status() != AdminAccountStatus.DISABLED)
                .map(account -> new PlanAccountView(account.displayName(), account.roleName(), account.superAdmin()
                        || byRole.computeIfAbsent(account.roleId(), id -> handlesPersonalData(id, personal)),
                        account
                                .lastLoginAt(),
                        account.createdAt()))
                .toList();
    }

    private boolean handlesPersonalData(long roleId, Set<String> personal) {
        return roles.get(roleId)
                .permissions()
                .stream()
                .anyMatch(permission -> personal.contains(permission.menu()));
    }

    private long detections(Instant since) {
        return repository.malwareScansBetween(since, clock.instant())
                .stream()
                .map(MalwareScanRecord::detections)
                .mapToLong(count -> count == null ? 0 : count)
                .sum();
    }

    private @Nullable HostJobStatus job(String name) {
        return statusConfigured
                ? statusReader.read(name)
                        .orElse(null)
                : null;
    }

    private static @Nullable LocalDate finishedOn(@Nullable HostJobStatus status) {
        return status == null || status.finishedAt() == null ? null : KstTime.toDate(status.finishedAt());
    }

    private static boolean ok(@Nullable HostJobStatus status) {
        return status != null && status.state() == HostJobState.OK;
    }
}
