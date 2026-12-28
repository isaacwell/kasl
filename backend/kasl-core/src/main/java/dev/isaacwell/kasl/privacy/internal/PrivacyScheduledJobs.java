package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import java.util.ArrayList;
import java.util.List;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 개인정보 처리자의 기록의 예약 작업: 보관 기간이 지난 기록의 자동 파기, 유출 사고 신고를 하지 않은 동안과 정보주체 요구를 받거나 기한이 닥쳤을 때의 운영 알림 메일.
 */
public class PrivacyScheduledJobs {

    private static final Logger log = LoggerFactory.getLogger(PrivacyScheduledJobs.class);

    private static final String ZONE = "Asia/Seoul";

    private final PrivacyRequests requests;

    private final PrivacyRequestAlerts requestAlerts;

    private final PrivacyIncidents incidents;

    private final ProvisionLedger ledger;

    /**
     * @param requests
     *            정보주체 요구
     * @param requestAlerts
     *            정보주체 요구의 운영 알림
     * @param incidents
     *            유출 사고
     * @param ledger
     *            제공 대장
     */
    public PrivacyScheduledJobs(PrivacyRequests requests, PrivacyRequestAlerts requestAlerts,
            PrivacyIncidents incidents,
            ProvisionLedger ledger) {
        this.requests = requests;
        this.requestAlerts = requestAlerts;
        this.incidents = incidents;
        this.ledger = ledger;
    }

    /**
     * 매일 00:55(한국 시간): 처리를 마친 뒤 사이트가 고른 보관 기간이 지난 요구·사고·대장의 행을 지운다. 보류가 덮는 것은 남는다. 이어서 원천 기록이 파기된 대상 연결(대장의 명단, 요구의
     * 정보주체 기록)을 지운다. 끝난 날 뒤 기록 보관 기간이 지났고 회차가 남지 않은 제공받는 자 목록 항목도 지운다. 하나가 실패해도 나머지를 모두 하고, 끝에서 첫 실패를 던져 작업의 실패로 남긴다.
     */
    @Scheduled(cron = "0 55 0 * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.privacy.purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        List<RuntimeException> failures = new ArrayList<>();
        attempt("정보주체 요구", requests::purgeExpired, failures);
        attempt("유출 사고", incidents::purgeExpired, failures);
        attempt("제공 대장", ledger::purgeExpired, failures);
        // 회차가 먼저 지워져야 끝난 목록 항목을 지울 수 있다
        attempt("제공받는 자 목록", () -> ledger.recipients()
                .purgeExpired(), failures);
        attempt("원천이 파기된 대상 연결", ledger::purgeMissingSubjects, failures);
        if (!failures.isEmpty()) {
            RuntimeException first = failures.get(0);
            failures.stream()
                    .skip(1)
                    .forEach(first::addSuppressed);
            throw first;
        }
    }

    /** 하나가 실패해도 나머지의 파기가 밀리지 않게 실패를 모아 둔다. */
    private static void attempt(String name, Runnable purge, List<RuntimeException> failures) {
        try {
            purge.run();
        } catch (RuntimeException e) {
            log.warn("{} 기록의 파기에 실패했습니다. 나머지 파기는 계속합니다. 다음 날 다시 시도합니다.", name, e);
            failures.add(e);
        }
    }

    /**
     * 매시 5분: 신고가 필요한데 하지 않은 유출 사고가 있으면 운영 알림 메일을 보낸다(남아 있는 동안 6시간마다).
     */
    @Scheduled(cron = "0 5 * * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.privacy.incident-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertIncidents() {
        incidents.alert();
    }

    /**
     * 매시 25분: 홈페이지로 새 정보주체 요구를 받았거나 답할 기한이 닥친 요구가 있으면 운영 알림 메일을 보낸다.
     */
    @Scheduled(cron = "0 25 * * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.privacy.request-alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void alertRequests() {
        requestAlerts.alert();
    }
}
