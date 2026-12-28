package dev.isaacwell.kasl.security.internal;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 마스터 키의 예약 작업: 예전 키로 잠근 값을 지금 키로 다시 잠근다.
 *
 * <p>
 * 운영자의 명령이 아니라 예약 작업이 한다: 명령은 잊을 수 있고, 시작할 때 하면 시작이 느려지며, {@code migrate}에는 마스터 키가 없다. 새로 쓰는 값은 다시 시작한 때부터 지금 키로 잠기므로 한
 * 시간 늦어도 보호 수준은 같다.
 */
public class MasterKeyScheduledJobs {

    private final MasterKeyRekeying rekeying;

    /**
     * @param rekeying
     *            다시 잠그기
     */
    public MasterKeyScheduledJobs(MasterKeyRekeying rekeying) {
        this.rekeying = rekeying;
    }

    /**
     * 매시 27분: 예전 키로 잠근 값을 다시 잠그고 예전 키를 지워도 되는지 알린다. 예전 키가 설정에 없으면 바로 끝난다.
     */
    @Scheduled(cron = "0 27 * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.security.rekey", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void rekey() {
        rekeying.rekey();
    }
}
