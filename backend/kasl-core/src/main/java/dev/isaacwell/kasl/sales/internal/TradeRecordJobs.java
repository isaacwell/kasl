package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.sales.TradeRecords;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/** 거래 기록의 예약 작업. 파는 사이트에만 등록한다. */
public class TradeRecordJobs {

    private final TradeRecords records;

    /**
     * @param records
     *            거래 기록의 보관
     */
    public TradeRecordJobs(TradeRecords records) {
        this.records = records;
    }

    /** 매일 01:15(한국 시간): 탈퇴한 회원과 가입하지 않은 사람의 끝난 거래를 분리하고, 보존 기간이 지난 거래 기록을 지운다. */
    @Scheduled(cron = "0 15 1 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.sales.trade-record-purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeExpired() {
        records.purgeExpired();
    }
}
