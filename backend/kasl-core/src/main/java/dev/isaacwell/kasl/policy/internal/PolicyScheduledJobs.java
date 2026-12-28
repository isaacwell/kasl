package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.policy.PolicyDocuments;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 처리방침·내부 관리계획의 예약 작업: 시행일이 된 버전의 시행.
 */
public class PolicyScheduledJobs {

    private final PolicyDocuments documents;

    /**
     * @param documents
     *            문서 서비스
     */
    public PolicyScheduledJobs(PolicyDocuments documents) {
        this.documents = documents;
    }

    /**
     * 매 분: 시행 시각(시행일의 한국 시간 0시)이 된 시행 예정 버전을 시행하고 앞의 버전을 이전 버전으로 돌린다. 앱이 자정에 꺼져 있었어도 다시 뜨면 바로 시행된다.
     */
    @Scheduled(cron = "20 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.policy.enforce-due", lockAtMostFor = "PT10M", lockAtLeastFor = "PT20S")
    public void enforceDue() {
        documents.enforceDue();
    }
}
