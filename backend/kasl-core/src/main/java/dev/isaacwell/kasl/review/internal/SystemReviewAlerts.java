package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.access.internal.AllowOnlyAlerts;
import dev.isaacwell.kasl.access.internal.IpRuleExpiry;
import dev.isaacwell.kasl.access.internal.KrIpListStatus;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.files.internal.FilePurgeAlerts;
import dev.isaacwell.kasl.files.internal.FilePurgeJobs;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.status.internal.HostJobAlerts;
import dev.isaacwell.kasl.status.internal.HostJobIssue;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.status.internal.OperatorTaskStatus;
import dev.isaacwell.kasl.status.internal.OperatorTasks;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.context.MessageSource;

/**
 * 다른 영역의 상태에서 나오는 점검 알림: 역할에 배정되지 않은 메뉴, 예약 공개 실패, 이미지 슬롯 변경, 국내 IP 목록 지연, 전용 허용의 만료, 지우지 못한 파일, 권장 값보다 느슨한 설정. 알림에는
 * 건수만 싣고 목록은 각 조회 API가 준다(느슨한 설정은 조회 API가 없어 알림의 글에 싣는다).
 */
public final class SystemReviewAlerts {

    /** 국내 IP 목록 갱신 작업의 이름({@code status/kr-ip-ranges.json}). */
    static final String KR_IP_JOB = "kr-ip-ranges";

    /** 서버 작업의 문제 하나를 적는 글의 메시지 키: 작업 이름, 문제. */
    static final String HOST_JOB_ITEM = "kasl.review.alert.host-job-problem.item";

    /** 운영자 정기 작업의 문제 하나를 적는 글의 메시지 키: 작업 이름, 문제. */
    static final String OPERATOR_TASK_ITEM = "kasl.review.alert.operator-task-due.item";

    /** 느슨한 설정 하나를 적는 글의 메시지 키: 이름, 지금 값, 권장 값. */
    static final String LOOSE_SETTING_ITEM = "kasl.review.alert.loose-settings.item";

    private SystemReviewAlerts() {
    }

    /** 예약 작업이 어디서도 돌지 않는다. */
    public static List<ReviewAlert> scheduling(ScheduledJobRunRepository runs) {
        return runs.stopped()
                ? List.of(ReviewAlert.of(CoreReviewAlertType.SCHEDULING_STOPPED, "found"))
                : List.of();
    }

    /** 역할에 배정되지 않은 메뉴. 최고관리자가 아닌 관리자가 있을 때만. */
    public static List<ReviewAlert> unassignedMenus(AdminRoles roles) {
        int count = roles.menusToAssign()
                .size();
        return count == 0
                ? List.of()
                : List.of(ReviewAlert.counted(CoreReviewAlertType.UNASSIGNED_MENUS, "found",
                        count));
    }

    /** 예약 시각이 됐지만 공개하지 못한 글. */
    public static List<ReviewAlert> blockedSchedules(Publishing publishing) {
        int count = publishing.blockedSchedules()
                .size();
        return count == 0
                ? List.of()
                : List.of(ReviewAlert.counted(CoreReviewAlertType.SCHEDULED_PUBLISH_BLOCKED, "found", count));
    }

    /** 정의가 바뀐 이미지 슬롯. */
    public static List<ReviewAlert> imageSlots(ImageSlotChanges changes) {
        int count = changes.current()
                .size();
        return count == 0
                ? List.of()
                : List.of(ReviewAlert.counted(CoreReviewAlertType.IMAGE_SLOTS_CHANGED, "found",
                        count));
    }

    /**
     * 국내 IP 목록: 경로를 설정했는데 쓸 목록이 없거나, 갱신 작업이 실패·거부·지연 상태면 알린다. 경로를 설정하지 않은 개발 환경에서는 알리지 않는다.
     */
    public static List<ReviewAlert> krIpList(KrIpRanges krIpRanges, HostJobStatusReader statusReader, Clock clock) {
        KrIpListStatus status = krIpRanges.status();
        if (!status.configured()) {
            return List.of();
        }
        if (!status.available()) {
            return List.of(ReviewAlert.of(CoreReviewAlertType.KR_IP_LIST_DELAYED, "unavailable"));
        }
        boolean delayed = statusReader.read(KR_IP_JOB)
                .map(job -> job.needsAttention(clock.instant()))
                .orElse(false);
        return delayed ? List.of(ReviewAlert.of(CoreReviewAlertType.KR_IP_LIST_DELAYED, "update-delayed")) : List.of();
    }

    /**
     * 관리자 화면의 전용 허용이 만료로 곧 풀리거나({@code soon}) 풀렸다({@code ended}). 글의 값은 규칙을 적용하는 마지막 날(시각까지 정한 규칙이면 그 시각)이다.
     */
    public static List<ReviewAlert> allowOnly(AllowOnlyAlerts alerts) {
        return alerts.notice()
                .map(notice -> List.of(new ReviewAlert(CoreReviewAlertType.ADMIN_ALLOW_ONLY_ENDING, notice.ended()
                        ? "ended"
                        : "soon", null, null,
                        List.of(IpRuleExpiry.lastDayOrTime(notice.at(), KaslLocales.ADMIN_LOCALE)))))
                .orElseGet(List::of);
    }

    /** 삭제했거나 비공개로 바꾼 파일을 캐시({@code cache})나 디스크({@code disk})에서 오래 지우지 못하고 있다. 캐시의 것이 먼저다: 밖으로 나가고 있다. */
    public static List<ReviewAlert> stuckFilePurges(FilePurgeAlerts alerts) {
        FilePurgeJobs.Stuck stuck = alerts.stuck();
        if (stuck.cache() > 0) {
            return List.of(ReviewAlert.counted(CoreReviewAlertType.FILE_PURGE_STUCK, "cache", stuck.cache()));
        }
        return stuck.diskOnly() > 0
                ? List.of(ReviewAlert.counted(CoreReviewAlertType.FILE_PURGE_STUCK, "disk", stuck.diskOnly()))
                : List.of();
    }

    /**
     * 서버 작업의 문제: 백업·감사 반출·서버 접속기록 내보내기의 실패·지연·읽을 수 없음·결과 없음, {@code clamd} 복구 실패. 하나의 알림에 작업마다 "작업 이름: 문제"를 적는다.
     */
    public static List<ReviewAlert> hostJobs(HostJobAlerts alerts, MessageSource messages) {
        List<HostJobIssue> issues = alerts.issues();
        if (issues.isEmpty()) {
            return List.of();
        }
        String items = issues.stream()
                .map(issue -> messages.getMessage(HOST_JOB_ITEM, new Object[]{messages.getMessage(issue
                        .jobLabelKey(), null, KaslLocales.ADMIN_LOCALE), messages.getMessage(issue.problemLabelKey(),
                                null, KaslLocales.ADMIN_LOCALE)},
                        KaslLocales.ADMIN_LOCALE))
                .collect(Collectors.joining("; "));
        return List.of(new ReviewAlert(CoreReviewAlertType.HOST_JOB_PROBLEM, "found", issues.size(), null, List.of(
                issues.size(), items)));
    }

    /**
     * 운영자 정기 작업의 밀림: 다음 기한이 지났거나, 마지막 결과가 "문제 있음"이거나, 한 주기가 지나도록 기록이 없거나, 결과 파일을 읽을 수 없다. 하나의 알림에 작업마다 "작업 이름: 문제"를
     * 적는다. 서버에서 하는 일이라 바로 갈 화면이 없고, 대시보드의 "운영자 정기 작업"에 마지막 실시일이 보인다.
     */
    public static List<ReviewAlert> operatorTasks(OperatorTasks tasks, MessageSource messages) {
        List<OperatorTaskStatus> issues = tasks.issues();
        if (issues.isEmpty()) {
            return List.of();
        }
        String items = issues.stream()
                .map(issue -> messages.getMessage(OPERATOR_TASK_ITEM, new Object[]{messages.getMessage(issue
                        .jobLabelKey(), null, KaslLocales.ADMIN_LOCALE), messages.getMessage(
                                Objects.requireNonNull(
                                        issue.problemLabelKey()),
                                null, KaslLocales.ADMIN_LOCALE)},
                        KaslLocales.ADMIN_LOCALE))
                .collect(Collectors.joining("; "));
        return List.of(new ReviewAlert(CoreReviewAlertType.OPERATOR_TASK_DUE, "found", issues.size(), null, List.of(
                issues.size(), items)));
    }

    /**
     * 권장 값보다 느슨한 설정. 하나의 알림에 설정마다 "이름, 지금 값, 권장 값"을 적는다. 설정은 앱이 떠 있는 동안 바뀌지 않으므로 시작 로그의 경고와 같은 목록이다.
     */
    public static List<ReviewAlert> looseSettings(ComplianceValidator validator, MessageSource messages) {
        List<ComplianceCheck> loose = validator.looseRecommendations();
        if (loose.isEmpty()) {
            return List.of();
        }
        String items = loose.stream()
                .map(check -> messages.getMessage(LOOSE_SETTING_ITEM, new Object[]{check.property(),
                        check.configured(), check.limit()}, KaslLocales.ADMIN_LOCALE))
                .collect(Collectors.joining("; "));
        return List.of(new ReviewAlert(CoreReviewAlertType.LOOSE_SETTINGS, "found", loose.size(), null, List.of(loose
                .size(), items)));
    }
}
