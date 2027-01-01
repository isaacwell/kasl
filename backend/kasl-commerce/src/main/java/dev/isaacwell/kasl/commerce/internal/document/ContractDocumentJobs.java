package dev.isaacwell.kasl.commerce.internal.document;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/** 계약 문서의 주기 작업. */
public class ContractDocumentJobs {

    private final ContractDocumentService documents;

    /**
     * @param documents
     *            계약 문서
     */
    public ContractDocumentJobs(ContractDocumentService documents) {
        this.documents = documents;
    }

    /** 계약 문서의 발송 결과를 1분마다 반영한다. */
    @Scheduled(cron = "50 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.commerce.contract-delivery", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void runDeliveries() {
        documents.applyDeliveries();
    }
}
