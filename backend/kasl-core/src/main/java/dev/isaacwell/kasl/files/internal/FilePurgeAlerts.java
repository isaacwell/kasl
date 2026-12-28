package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 삭제했거나 비공개로 바꾼 파일을 캐시나 디스크에서 오래 지우지 못하는 것을 알린다.
 *
 * <p>
 * 관리자 화면에서는 파일을 지우거나 글을 숨기는 일이 정상으로 끝난 것으로 보이지만, 캐시에서 지우지 못했으면 주소를 아는 사람에게 파일이 계속 나간다. {@link #STUCK_AFTER} 넘게 실패하면 점검
 * 알림이 뜨고, 남아 있는 동안 {@link #MAIL_INTERVAL}마다 운영 알림 메일을 보낸다. 건수, 가장 오래된 시각, 마지막 오류만 넣고 파일의 주소와 이름은 넣지 않는다.
 */
public class FilePurgeAlerts {

    /** 할 일을 넣은 뒤 이 시간이 지나도록 끝내지 못하면 알린다. 잠깐의 장애는 1분마다 다시 해서 저절로 끝난다. */
    public static final Duration STUCK_AFTER = Duration.ofHours(1);

    /** 남아 있는 동안 운영 알림 메일을 다시 보내는 간격. */
    public static final Duration MAIL_INTERVAL = Duration.ofDays(1);

    /** 운영 알림 메일의 종류. 메일 종류는 {@code ops.file-purge-stuck}이다. */
    public static final String ALERT_KIND = "file-purge-stuck";

    /** 알림을 살피는 예약 작업의 간격. */
    private static final Duration SLACK = Duration.ofMinutes(10);

    private static final String MAIL = "kasl.mail.ops.file-purge-stuck.";

    private final FilePurgeJobs jobs;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Clock clock;

    /**
     * @param jobs
     *            삭제·퍼지 대기열
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다(점검 알림은 뜬다)
     * @param clock
     *            현재 시각의 출처
     */
    public FilePurgeAlerts(FilePurgeJobs jobs, @Nullable RepeatedOpsAlerts opsAlerts, Clock clock) {
        this.jobs = jobs;
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /**
     * {@link #STUCK_AFTER} 넘게 끝내지 못한 것. 점검 알림과 운영 알림 메일이 쓴다.
     */
    public FilePurgeJobs.Stuck stuck() {
        return jobs.stuckSince(clock.instant()
                .minus(STUCK_AFTER));
    }

    /**
     * 오래 지우지 못한 것이 있으면 운영 알림 메일로 알린다. 예약 작업이 부른다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return false;
        }
        FilePurgeJobs.Stuck stuck = stuck();
        if (stuck.total() == 0 || stuck.oldest() == null) {
            return false;
        }
        MailTemplate.Builder template = MailTemplate.builder(MAIL + "subject")
                .paragraph(MAIL + (stuck.cache() > 0 ? "body-cache" : "body-disk"))
                .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                .fact(MAIL + "cache", String.valueOf(stuck.cache()))
                .fact(MAIL + "disk", String.valueOf(stuck.diskOnly()))
                .fact(MAIL + "oldest", KstTime.format(stuck.oldest(), Locale.KOREAN));
        if (stuck.lastError() != null) {
            template.fact(MAIL + "error", stuck.lastError());
        }
        return alerts.sendIfDue(FileAuditAction.PURGE_ALERT, "file-purge-alert", ALERT_KIND, MAIL_INTERVAL, SLACK,
                template.paragraph(MAIL + (stuck.cache() > 0 ? "action-cache" : "action-disk"))
                        .build(),
                Map.of("cache", stuck.cache(), "disk", stuck.diskOnly()));
    }
}
