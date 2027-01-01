package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderGuards;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderMembers;
import dev.isaacwell.kasl.commerce.internal.OrderNumbers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RecurringRefundSettings;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.payment.internal.CredentialSeal;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentGateway;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentPages;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTitles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.MemberLookup;
import dev.isaacwell.kasl.policy.MemberNickname;
import dev.isaacwell.kasl.policy.PersonalDataProcessing;
import dev.isaacwell.kasl.policy.ProcessingBasis;
import dev.isaacwell.kasl.policy.ProcessingSubjects;
import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepDuty;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import dev.isaacwell.kasl.review.LaunchStepStatus;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** 정기 결제의 빈. */
@Configuration(proxyBeanMethods = false)
public class SubscriptionBeans {

    private static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    private static final String REFUND_STEP = "commerce-recurring-refund";

    private static final int REFUND_STEP_ORDER = 456;

    @Bean
    SubscriptionStore subscriptionStore(JdbcClient jdbcClient, ObjectProvider<OrderMembers> members) {
        return new SubscriptionStore(jdbcClient, members::getIfAvailable);
    }

    @Bean
    CredentialStore subscriptionCredentialStore(JdbcClient jdbcClient) {
        return new CredentialStore(jdbcClient);
    }

    @Bean
    PriceConsentStore priceConsentStore(JdbcClient jdbcClient) {
        return new PriceConsentStore(jdbcClient);
    }

    @Bean
    NoticeStore subscriptionNoticeStore(JdbcClient jdbcClient) {
        return new NoticeStore(jdbcClient);
    }

    @Bean
    CycleOrders cycleOrders(JdbcClient jdbcClient, OrderStore orders, OrderNumbers numbers,
            ObjectProvider<OrderMembers> members, MessageSource messages) {
        return new CycleOrders(jdbcClient, orders, numbers, members::getIfAvailable, messages);
    }

    @Bean
    RecurringProviders recurringProviders(PaymentGateway gateway) {
        return new RecurringProviders(gateway);
    }

    @Bean
    SubscriptionAddresses subscriptionAddresses(OrderStore orders, ObjectProvider<SubscriptionContacts> contacts) {
        return new SubscriptionAddresses(orders, contacts::getIfAvailable);
    }

    @Bean
    SubscriptionTexts subscriptionTexts(MessageSource messages, SalesLookup sales) {
        return new SubscriptionTexts(messages, sales);
    }

    @Bean
    ConsentTiming subscriptionConsentTiming(NoticeStore notices, PriceConsentStore consents,
            CredentialStore credentials, Clock clock) {
        return new ConsentTiming(notices, consents, credentials, clock);
    }

    @Bean
    SubscriptionNotices subscriptionNotices(SubscriptionStore store, NoticeStore notices, PriceConsentStore consents,
            CredentialStore credentials, ConsentTiming timing, SubscriptionAddresses addresses, SubscriptionTexts texts,
            MailComposer composer, MailOutbox outbox, KaslLocales locales, KaslProperties properties,
            PlatformTransactionManager transactionManager, Clock clock) {
        URI configured = properties.site()
                .baseUrl();
        String url = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
        SubscriptionMails mails = new SubscriptionMails(composer, outbox, locales, texts, url.endsWith("/")
                ? url.substring(0, url.length() - 1)
                : url);
        return new SubscriptionNotices(store, notices, consents, credentials, timing, addresses, mails, outbox,
                new TransactionTemplate(transactionManager), clock);
    }

    @Bean
    SubscriptionEnding subscriptionEnding(SubscriptionStore store, PriceConsentStore consents,
            CredentialStore credentials, SubscriptionNotices notices, OrderStore orders, OrderVoids voids,
            OrderHandlers handlers, OrderCompletion completion, ObjectProvider<RefundOperations> refunds,
            RecurringRefundSettings settings, ObjectProvider<SalesBusinessDays> businessDays, SalesLookup sales,
            PaymentTasks tasks, CommerceReplay replay, AuditLog auditLog, PlatformTransactionManager transactionManager,
            Clock clock) {
        return new SubscriptionEnding(store, consents, credentials, notices, orders, voids, handlers, completion,
                refunds::getObject, settings, businessDays::getIfAvailable, sales, tasks, replay, auditLog,
                new TransactionTemplate(transactionManager), clock);
    }

    @Bean
    CycleCharging cycleCharging(PriceConsentStore consents, CycleOrders cycles, ConsentTiming timing,
            SubscriptionAddresses addresses, Clock clock) {
        return new CycleCharging(consents, cycles, timing, addresses, clock);
    }

    @Bean
    CycleProbe cycleProbe(SubscriptionStore store, CredentialStore credentials, RecurringProviders providers,
            PaymentGateway gateway, CycleCharging charging, SubscriptionEnding ending, OrderStore orders,
            RestoreGuard guard, ObjectProvider<PaymentOperations> payments, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new CycleProbe(store, credentials, providers, gateway, charging, ending, orders, guard,
                payments::getObject, auditLog, new TransactionTemplate(transactionManager), clock);
    }

    @Bean
    SubscriptionCycles subscriptionCycles(SubscriptionStore store, CycleOrders cycles, CycleCharging charging,
            CycleProbe probe, RestoreGuard guard, ConsentTiming timing, SubscriptionNotices notices,
            SubscriptionEnding ending, OrderStore orders, OrderCompletion completion,
            ObjectProvider<PaymentOperations> payments, PlatformTransactionManager transactionManager, Clock clock) {
        return new SubscriptionCycles(store, cycles, charging, probe, guard, timing, notices, ending, orders,
                completion, payments::getObject, new TransactionTemplate(transactionManager), clock);
    }

    @Bean
    ReplayHandler subscriptionEndReplay(SubscriptionStore store, SubscriptionEnding ending) {
        return new SubscriptionReplayHandlers.End(store, ending);
    }

    @Bean
    ReplayHandler subscriptionCancelScheduleReplay(SubscriptionStore store, SubscriptionEnding ending) {
        return new SubscriptionReplayHandlers.CancelSchedule(store, ending);
    }

    @Bean
    ReplayHandler subscriptionCredentialReplay(SubscriptionStore store, SubscriptionEnding ending,
            CredentialStore credentials, Clock clock) {
        return new SubscriptionReplayHandlers.CredentialReplace(store, ending, credentials, clock);
    }

    @Bean
    ReplayHandler subscriptionConsentReplay(SubscriptionStore store, PriceConsentStore consents, AuditLog auditLog) {
        return new SubscriptionReplayHandlers.ConsentDecline(store, consents, auditLog);
    }

    @Bean
    SubscriptionLifecycle subscriptionLifecycle(SubscriptionStore store, CredentialStore credentials,
            PriceConsentStore consents, CycleOrders cycles, SubscriptionNotices notices, SubscriptionEnding ending,
            OrderStore orders, Clock clock) {
        return new SubscriptionLifecycle(store, credentials, consents, cycles, notices, ending, orders, clock);
    }

    @Bean
    Enrollments subscriptionEnrollments(CredentialStore credentials, SubscriptionStore store,
            PriceConsentStore consents, RecurringProviders providers, CredentialSeal seal,
            ObjectProvider<PaymentPages> pages, KaslLocales locales, PaymentTitles titles, SubscriptionCycles cycles,
            OrderStore orders, OrderNumbers numbers, OrderGuards guards, OrderCompletion completion,
            ObjectProvider<PaymentOperations> payments, PaymentTasks tasks, MessageSource messages,
            CommerceReplay replay,
            AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new Enrollments(credentials, store, consents, providers, seal, new EnrollmentPages(pages::getObject,
                locales), titles, cycles, orders, numbers, guards, completion, payments::getObject, tasks, messages,
                replay, auditLog, new TransactionTemplate(transactionManager), clock);
    }

    @Bean
    PriceChanges subscriptionPriceChanges(SubscriptionStore store, PriceConsentStore consents,
            CredentialStore credentials, ConsentTiming timing, SubscriptionNotices notices, SubscriptionTexts texts,
            RecurringProviders providers, Enrollments enrollments, SubscriptionCycles cycles, PaymentTasks tasks,
            OrderActors actors, CommerceReplay replay, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        // 대상을 조회하는 동안 다른 정기 결제가 변경되어도 건수가 서로 맞게 한 시점의 값을 읽는다
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        readOnly.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        return new PriceChanges(store, consents, credentials, timing, notices, texts, providers, enrollments, cycles,
                tasks, actors, replay, auditLog,
                new TransactionTemplate(transactionManager), readOnly, clock);
    }

    /** 다음 회차의 결제와 통지를 지금 실행하거나 날짜를 앞당기는 확인용 처리는 운영 환경에 없다. */
    static boolean developmentActions(KaslProperties properties) {
        return properties.environment() != KaslEnvironment.PRODUCTION;
    }

    @Bean
    DateAdvance subscriptionDateAdvance(SubscriptionStore store, PriceConsentStore consents,
            CredentialStore credentials, SubscriptionEnding ending, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new DateAdvance(store, consents, credentials, ending, auditLog, new TransactionTemplate(
                transactionManager), clock);
    }

    @Bean
    SubscriptionService subscriptions(SubscriptionStore store, JdbcClient jdbcClient, CredentialStore credentials,
            PriceConsentStore consents, PriceChanges changes, SubscriptionEnding ending, SubscriptionCycles cycles,
            CycleProbe probe, RestoreGuard guard, SubscriptionNotices notices, DateAdvance dates,
            Enrollments enrollments,
            RecurringRefundSettings settings, OrderActors actors,
            KaslProperties properties, Clock clock) {
        return new SubscriptionService(store, new SubscriptionQueries(jdbcClient, consents, clock), credentials,
                consents, changes,
                ending, cycles, probe, guard, notices, dates, enrollments, settings, actors,
                developmentActions(properties),
                clock);
    }

    @Bean
    SubscriptionJobs subscriptionJobs(SubscriptionStore store, PriceConsentStore consents, SubscriptionCycles cycles,
            SubscriptionEnding ending, SubscriptionNotices notices, Enrollments enrollments,
            RestoreGuard guard, ObjectProvider<RefundOperations> refunds, PlatformTransactionManager transactionManager,
            Clock clock) {
        return new SubscriptionJobs(store, consents, cycles, ending, notices, enrollments, guard, refunds::getObject,
                new TransactionTemplate(transactionManager), clock);
    }

    /** 점검 알림: 담당자가 확인해야 하는 정기 결제. */
    @Bean
    ReviewAlertProvider subscriptionReviewAlerts(SubscriptionStore store, CredentialStore credentials,
            NoticeStore notices, RestoreGuard guard, Clock clock) {
        return ReviewAlertProvider.of(SubscriptionReviewAlertType.class, new SubscriptionAlerts(store, credentials,
                notices, guard, clock)::alerts);
    }

    /** 사이트 공개 준비: 바로 종료할 때의 환급액 계산에서 법령이 정하지 않은 두 가지의 선택. */
    @Bean
    LaunchStepProvider subscriptionLaunchSteps(RecurringRefundSettings settings) {
        LaunchStep step = new LaunchStep(REFUND_STEP, REFUND_STEP_ORDER, LaunchStepDuty.REQUIRED, "kasl.launch.step."
                + REFUND_STEP, "kasl.launch.basis.door-32", "site-settings", List.of(),
                () -> settings.decided()
                        ? LaunchStepStatus.done()
                        : LaunchStepStatus.open());
        return () -> List.of(step);
    }

    /** 개인정보 처리방침에 표시할 처리: 결제 수단의 식별값. */
    @Bean
    PersonalDataProcessing subscriptionProcessing() {
        return PersonalDataProcessing.of("commerce-subscription", ProcessingBasis.CONTRACT,
                ProcessingSubjects.SITE_USERS, MemberNickname.NOT_SHOWN, "kasl.commerce.policy.subscription")
                .withTables("kasl.commerce_payment_credential")
                .withEmails();
    }

    /** 회원 모듈이 있을 때만: 회원의 지금 주소와 탈퇴의 처리. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    @ConditionalOnBean(type = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    static class MemberConfiguration {

        @Bean
        SubscriptionContacts subscriptionContacts(ObjectProvider<MemberLookup> members) {
            return memberId -> members.getObject()
                    .contact(memberId)
                    .map(contact -> new SubscriptionContacts.Contact(contact.email(), contact.locale()));
        }

        @Bean
        MemberSubscriptions memberSubscriptions(SubscriptionStore store, SubscriptionEnding ending, Clock clock) {
            return new MemberSubscriptions(store, ending, clock);
        }
    }
}
