package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.forms.FormReplies;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 공개 폼의 예약 작업: 보유 기간이 지난 제출의 파기와 기한이 지난 답변 링크 토큰의 정리.
 */
public class FormScheduledJobs {

    private final FormSubmissionService submissions;

    private final FormReplies replies;

    private final FormPurgeAlerts purgeAlerts;

    /**
     * @param submissions
     *            제출 서비스
     * @param replies
     *            답변 서비스
     * @param purgeAlerts
     *            처리하지 않은 제출의 파기 전 알림
     */
    public FormScheduledJobs(FormSubmissionService submissions, FormReplies replies, FormPurgeAlerts purgeAlerts) {
        this.submissions = submissions;
        this.replies = replies;
        this.purgeAlerts = purgeAlerts;
    }

    /**
     * 매일 00:50(한국 시간): 파기 예정 시각이 지난 제출을 지운다(답변과 링크 토큰도 함께). 기한이 지난 링크 토큰도 지운다. 감사 로그 봉인(00:10)·파기(00:40) 뒤, 새벽의 서버
     * 작업(백업)보다 앞이다. 지우기 전에, 파기가 7일 안으로 다가온 처리하지 않은 제출이 있으면 운영 알림 메일로 알린다.
     */
    @Scheduled(cron = "0 50 0 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.forms.purge-expired", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        purgeAlerts.alert();
        submissions.purgeExpired();
        replies.purgeExpiredLinks();
    }
}
