package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.internal.OrderNotices;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.document.ContractAlertType;
import dev.isaacwell.kasl.commerce.internal.document.ContractDocumentJobs;
import dev.isaacwell.kasl.commerce.internal.document.ContractDocumentService;
import dev.isaacwell.kasl.commerce.internal.record.OrderHoldSnapshots;
import dev.isaacwell.kasl.commerce.internal.record.OrderTradeRecords;
import dev.isaacwell.kasl.commerce.internal.record.SaturdayLaunchStep;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalStore;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.sales.BusinessInfoLookup;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/** 계약 내용을 적은 문서와 거래 기록의 보존. */
@Configuration(proxyBeanMethods = false)
class CommerceRecordConfiguration {

    @Bean
    ContractDocumentService contractDocuments(JdbcClient jdbcClient, OrderStore orders, MessageSource messages,
            OrderNotices notices, ObjectProvider<BusinessInfoLookup> businessInfo, MailComposer composer,
            MailOutbox outbox, KaslProperties properties, KaslLocales locales, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new ContractDocumentService(jdbcClient, orders, messages, notices, businessInfo::getIfAvailable,
                composer, outbox, CommerceUrls.of(properties, locales), auditLog, transactionManager, clock);
    }

    @Bean
    ContractDocumentJobs contractDocumentJobs(ContractDocumentService documents) {
        return new ContractDocumentJobs(documents);
    }

    @Bean
    ReviewAlertProvider contractReviewAlerts(ContractDocumentService documents) {
        return ReviewAlertProvider.of(ContractAlertType.class, documents::alerts);
    }

    @Bean
    RetentionHoldType commerceOrderHoldType(JdbcClient jdbcClient, OrderStore orders, WithdrawalStore withdrawals,
            MessageSource messages) {
        return OrderHoldSnapshots.type(jdbcClient, orders, withdrawals, messages);
    }

    /** 계약과 대금결제·공급의 거래 기록. 사이트가 따로 등록하지 않는다. */
    @Bean
    OrderTradeRecords commerceTradeRecords(JdbcClient jdbcClient, OrderStore orders, WithdrawalStore withdrawals,
            OrderVoids voids, MessageSource messages, RetentionHoldType commerceOrderHoldType,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new OrderTradeRecords(jdbcClient, orders, withdrawals, voids, messages, commerceOrderHoldType,
                transactionManager, clock);
    }

    /** 청약철회의 처리. 주문과 거래 기록의 항목은 판매를 선언한 사이트의 처리방침에 코어가 표시한다. */
    @Bean
    PersonalDataProcessing withdrawalProcessing() {
        return PersonalDataProcessing.of("commerce-withdrawal", ProcessingBasis.LEGAL_OBLIGATION,
                ProcessingSubjects.SITE_USERS, MemberNickname.NOT_SHOWN, "kasl.commerce.policy.withdrawal")
                .withEmails();
    }

    @Bean
    LaunchStepProvider commerceLaunchSteps(ObjectProvider<SalesBusinessDays> businessDays) {
        return () -> List.of(SaturdayLaunchStep.of(businessDays::getIfAvailable));
    }
}
