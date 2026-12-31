package dev.isaacwell.kasl.moderation.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jspecify.annotations.Nullable;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 신고 기능의 예약 작업. 테스트에서는 스케줄러가 꺼져 있어 {@link Reports}의 메소드를 직접 부른다.
 */
public class ReportJobs {

    private final Reports reports;

    private final ReportDeadlineAlerts deadlineAlerts;

    private final LegalRequests legalRequests;

    private final @Nullable ReportAutoBlockAlerts autoBlockAlerts;

    /**
     * @param reports
     *            신고
     * @param deadlineAlerts
     *            늦어지는 신고의 알림
     * @param legalRequests
     *            기관 등의 요청과 저작권 게시중단
     * @param autoBlockAlerts
     *            접수하면서 바로 차단한 신고의 알림. 운영 알림이 없는 구성이면 {@code null}
     */
    public ReportJobs(Reports reports, ReportDeadlineAlerts deadlineAlerts, LegalRequests legalRequests,
            @Nullable ReportAutoBlockAlerts autoBlockAlerts) {
        this.reports = reports;
        this.deadlineAlerts = deadlineAlerts;
        this.legalRequests = legalRequests;
        this.autoBlockAlerts = autoBlockAlerts;
    }

    /**
     * 5분마다: 불법촬영물 등 신고를 접수하면서 바로 차단한 것을 운영 알림 메일 한 통으로 묶어 알린다. 간격은 업로드 차단의 알림과 같고 설정이 아니라 고정이다.
     */
    @Scheduled(cron = "40 */5 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.report.auto-block-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void sendAutoBlockAlerts() {
        ReportAutoBlockAlerts alerts = autoBlockAlerts;
        if (alerts != null) {
            alerts.sendPending();
        }
    }

    /**
     * 매시 45분: 이의신청 기간이 지난 선관위 "삭제" 요청의 글을 지우고, 재개 요청 기간이 지난 저작권 게시중단을 "처리 대기"로 넘기고, 재개예정일이 된 게시중단을 재개하고, 보관 기간이 지난 요청자
     * 연락처·서류와 처리 기록을 지운다. 날짜는 한국 시간이다.
     */
    @Scheduled(cron = "0 45 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.legal-request", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runLegalRequests() {
        legalRequests.runScheduled();
    }

    /**
     * 매시 40분: 관리자가 처리한 신고에서 신고인의 IP 해시를 비우고(처리 뒤 5일), 보유 기간이 지난 신고인 연락처를 지우고, 처리 완료일부터 사이트가 고른 보관 기간이 지난 신고 행을
     * 지운다({@link Reports#purgeRecords()}). 실행 간격만큼 앞당겨 지워 기한을 넘기지 않는다. 작성자가 삭제를 요청해 잠가 둔 내용은 신고 처리가 끝나기 전에는 비우지 않는다: 요청
     * 뒤 7일이 지나도록 처리하지 않은 신고가 있으면 운영 알림 메일로 주에 한 번 알린다. 바로 막지 않은 불법촬영물 등 신고는 새로 들어올 때마다 다음 실행에서 운영 알림 메일로 알린다. 판단을 기다린 지
     * 오래된 신고(불법촬영물 등 24시간, 그 밖의 사유 3일)와 결과 통지 기한이 2일 안으로 닥친 정식 신고는 운영 알림 메일로 하루에 한 번 알린다. ShedLock은 값을 돌려주는 메소드를 잠그지
     * 못하므로 예약 진입점은 돌려주는 값이 없다.
     */
    @Scheduled(cron = "0 40 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.report.purge", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runPurge() {
        reports.purgeIpHashes();
        reports.purgeContacts();
        reports.purgeRecords();
        reports.alertStaleHolds();
        deadlineAlerts.alert();
    }

    /**
     * 매일 04:50: 신고 처리가 끝났는데 마무리되지 않고 남은 잠가 둔 삭제를 찾아 마무리한다. 보통은 할 일이 없다: 찾으면 운영 알림 메일로 알린다.
     */
    @Scheduled(cron = "0 50 4 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.report.hold-sweep", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void runFinishMissedDeletions() {
        reports.finishMissedDeletions();
    }
}
