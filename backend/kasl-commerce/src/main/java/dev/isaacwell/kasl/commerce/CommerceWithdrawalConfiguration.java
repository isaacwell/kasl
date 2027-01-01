package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderViews;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.withdrawal.RefundCompletion;
import dev.isaacwell.kasl.commerce.internal.withdrawal.RefundDeadlines;
import dev.isaacwell.kasl.commerce.internal.withdrawal.SubscriptionLink;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalAlertType;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalAlerts;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalCorrections;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalDelivery;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalJobs;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalMails;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalPeriods;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalRules;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalScreens;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalService;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalStore;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/** 청약철회의 접수와 처리, 환급 기한. */
@Configuration(proxyBeanMethods = false)
class CommerceWithdrawalConfiguration {

    @Bean
    WithdrawalStore withdrawalStore(JdbcClient jdbcClient, OrderStore orders) {
        return new WithdrawalStore(jdbcClient, orders);
    }

    @Bean
    WithdrawalPeriods withdrawalPeriods(BusinessDays businessDays) {
        return new WithdrawalPeriods(businessDays);
    }

    @Bean
    WithdrawalRules withdrawalRules(WithdrawalPeriods periods) {
        return new WithdrawalRules(periods);
    }

    @Bean
    RefundDeadlines refundDeadlines(BusinessDays businessDays, ObjectProvider<SalesBusinessDays> choice) {
        return new RefundDeadlines(businessDays, choice::getIfAvailable);
    }

    @Bean
    WithdrawalMails withdrawalMails(MailComposer composer, MailOutbox outbox, MessageSource messages,
            KaslProperties properties, KaslLocales locales) {
        return new WithdrawalMails(composer, outbox, messages, CommerceUrls.of(properties, locales));
    }

    @Bean
    WithdrawalDelivery withdrawalDelivery(WithdrawalStore store, OrderHandlers handlers, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new WithdrawalDelivery(store, handlers, auditLog, transactionManager, clock);
    }

    @Bean
    WithdrawalJobs withdrawalJobs(WithdrawalDelivery delivery) {
        return new WithdrawalJobs(delivery);
    }

    @Bean
    WithdrawalService withdrawals(WithdrawalStore store, OrderStore orders, WithdrawalPeriods periods,
            RefundDeadlines deadlines, WithdrawalRules rules, WithdrawalDelivery delivery, WithdrawalMails mails,
            OrderHandlers handlers, OrderActors actors, ObjectProvider<RefundOperations> refunds,
            ObjectProvider<SubscriptionLink> subscriptions, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new WithdrawalService(store, orders, periods, deadlines, rules, delivery, mails, handlers, actors,
                refunds::getIfAvailable, subscriptions::getIfAvailable, auditLog, transactionManager, clock);
    }

    /** 끝난 환급을 청약철회에 반영한다. */
    @Bean
    WithdrawalCorrections withdrawalCorrections(WithdrawalStore store, OrderStore orders, WithdrawalMails mails,
            ObjectProvider<SubscriptionLink> subscriptions) {
        return new WithdrawalCorrections(store, orders, mails, subscriptions::getIfAvailable);
    }

    @Bean
    RefundCompletion withdrawalRefundCompletion(WithdrawalStore store, OrderStore orders, WithdrawalMails mails,
            ObjectProvider<RefundOperations> refunds, Clock clock) {
        return new RefundCompletion(store, orders, mails, refunds::getIfAvailable, clock);
    }

    @Bean
    ReviewAlertProvider withdrawalReviewAlerts(WithdrawalStore store, RefundDeadlines deadlines, Clock clock) {
        return ReviewAlertProvider.of(WithdrawalAlertType.class, new WithdrawalAlerts(store, deadlines,
                clock)::current);
    }

    /** 화면이 사용하는 처리. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        WithdrawalScreens withdrawalScreens(WithdrawalService service, WithdrawalStore store, OrderStore orders,
                WithdrawalRules rules, RefundDeadlines deadlines, ObjectProvider<OrderViews> views,
                ObjectProvider<RefundOperations> refunds, MessageSource messages, Clock clock) {
            return new WithdrawalScreens(service, store, orders, rules, deadlines, views::getObject,
                    refunds::getIfAvailable, messages, clock);
        }
    }
}
