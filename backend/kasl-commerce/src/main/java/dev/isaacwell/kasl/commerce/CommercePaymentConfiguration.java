package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.autoconfigure.ConditionalOnAppMode;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.commerce.internal.CommerceProperties;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderGuards;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.RestoreOperations;
import dev.isaacwell.kasl.commerce.internal.SubscriptionOperations;
import dev.isaacwell.kasl.commerce.internal.refund.BuyerCancelMails;
import dev.isaacwell.kasl.commerce.internal.refund.RefundCorrections;
import dev.isaacwell.kasl.commerce.internal.refund.RefundLedger;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.commerce.internal.refund.RefundService;
import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import dev.isaacwell.kasl.commerce.internal.refund.RestoredRefunds;
import dev.isaacwell.kasl.commerce.internal.refund.StoredMemberEmails;
import dev.isaacwell.kasl.commerce.internal.refund.UnappliedRefunds;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.internal.withdrawal.RefundDeadlines;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalCorrections;
import dev.isaacwell.kasl.commerce.payment.PaymentChecks;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.internal.AttemptStore;
import dev.isaacwell.kasl.commerce.payment.internal.CredentialSeal;
import dev.isaacwell.kasl.commerce.payment.internal.OneTimeCheckout;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentAlerts;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentCheckRequests;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentConnections;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentExecution;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentGateway;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentJobs;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentPages;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentReconciler;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentReviewAlertType;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTitles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/** 결제와 환급의 실행: 결제 시도, 결제창의 연결, 업체와의 대조, 환급. */
@Configuration(proxyBeanMethods = false)
class CommercePaymentConfiguration {

    /** 사이트의 주소를 정하지 않은 개발 환경의 주소. */
    private static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    @Bean
    AttemptStore commerceAttemptStore(JdbcClient jdbcClient, CommerceReplay replay) {
        return new AttemptStore(jdbcClient, replay);
    }

    @Bean
    PaymentGateway commercePaymentGateway(ObjectProvider<PaymentProvider> providers, CommerceProperties properties) {
        return new PaymentGateway(() -> providers.orderedStream()
                .toList(), properties.connected() ? properties.provider() : null);
    }

    @Bean
    @ConditionalOnAppMode
    PaymentTasks commercePaymentTasks() {
        return new PaymentTasks(true);
    }

    /** 서버 명령에서는 업체를 호출하지 않는다. 미룬 일은 앱의 주기 작업이 처리한다. */
    @Bean
    @ConditionalOnMissingBean(PaymentTasks.class)
    PaymentTasks commerceDeferredPaymentTasks() {
        return new PaymentTasks(false);
    }

    @Bean
    PaymentTitles commercePaymentTitles(MessageSource messages) {
        return new PaymentTitles(messages);
    }

    @Bean
    CredentialSeal commerceCredentialSeal(ServerKeys keys) {
        return new CredentialSeal(keys);
    }

    /** 마스터 키를 변경해도 저장한 결제 수단으로 계속 결제할 수 있게 한다. */
    @Bean
    RekeyTargetProvider commerceRekeyTargets(CredentialSeal seal, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        List<RekeyTarget> targets = List.of(seal.rekeyTarget(jdbcClient, transactionManager));
        return () -> targets;
    }

    @Bean
    RefundStore commerceRefundStore(JdbcClient jdbcClient) {
        return new RefundStore(jdbcClient);
    }

    @Bean
    UnappliedRefunds commerceUnappliedRefunds(JdbcClient jdbcClient, RefundStore store, AttemptStore attempts,
            OrderStore orders, AuditLog auditLog, Clock clock) {
        return new UnappliedRefunds(jdbcClient, store, attempts, orders, auditLog, clock);
    }

    /** 환급 화면의 복원 안내. 정기 결제를 제공하면 정기 결제 화면에서 확인을 끝낸다. */
    @Bean
    RestoreOperations commerceRestoredRefunds(RestoreGuard guard, RefundStore store, UnappliedRefunds unapplied,
            OrderActors actors, ObjectProvider<SubscriptionOperations> subscriptions,
            PlatformTransactionManager transactionManager) {
        return new RestoredRefunds(guard, store, unapplied, actors, () -> subscriptions.getIfAvailable() != null,
                transactionManager);
    }

    @Bean
    RefundLedger commerceRefundLedger(RefundStore store, AttemptStore attempts, UnappliedRefunds unapplied,
            RestoreGuard guard, AuditLog auditLog, Clock clock) {
        return new RefundLedger(store, attempts, unapplied, guard, auditLog, clock);
    }

    @Bean
    BuyerCancelMails commerceBuyerCancelMails(MailComposer composer, MailOutbox outbox,
            ObjectProvider<BuyerCancelMails.MemberEmails> members) {
        return new BuyerCancelMails(composer, outbox, members::getIfAvailable);
    }

    @Bean
    RefundRunner commerceRefundRunner(RefundStore store, RefundLedger ledger, AttemptStore attempts,
            PaymentGateway gateway, OrderStore orders, OrderVoids voids, OrderHandlers handlers,
            BuyerCancelMails mails, UnappliedRefunds unapplied, RestoreGuard guard, CommerceReplay replay,
            AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new RefundRunner(store, ledger, attempts, gateway, orders, voids, handlers, mails, unapplied,
                guard, replay, auditLog,
                transactionManager, clock);
    }

    @Bean
    RefundService refunds(RefundStore store, RefundRunner runner, AttemptStore attempts, PaymentGateway gateway,
            OrderStore orders, OrderActors actors, RefundDeadlines deadlines, PaymentTasks tasks, CommerceReplay replay,
            AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        return new RefundService(store, runner, attempts, gateway, orders, actors, deadlines, tasks, replay, auditLog,
                transactionManager, clock);
    }

    @Bean
    RefundCorrections refundCorrections(RefundStore store, RefundService refunds, RefundRunner runner,
            AttemptStore attempts, OrderStore orders, OrderActors actors, WithdrawalCorrections withdrawals,
            PaymentTasks tasks, CommerceReplay replay, AuditLog auditLog, MessageSource messages,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new RefundCorrections(store, refunds, runner, attempts, orders, actors, withdrawals, tasks, replay,
                auditLog,
                messages, transactionManager, clock);
    }

    @Bean
    PaymentReconciler commercePaymentReconciler(AttemptStore attempts, OrderStore orders, RefundLedger refunds,
            AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        return new PaymentReconciler(attempts, orders, refunds, auditLog, transactionManager, clock);
    }

    @Bean
    PaymentExecution commercePaymentExecution(AttemptStore attempts, PaymentGateway gateway,
            PaymentReconciler reconciler, OrderStore orders, OrderCompletion completion, RefundRunner refunds,
            PaymentTasks tasks, PaymentTitles titles, CredentialSeal credentials, AuditLog auditLog,
            JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
        return new PaymentExecution(attempts, gateway, reconciler, orders, completion, refunds, tasks, titles,
                credentials, auditLog, jdbcClient, transactionManager, clock);
    }

    @Bean
    PaymentChecks commercePaymentChecks(AttemptStore attempts, PaymentExecution execution, PaymentTasks tasks,
            AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        return new PaymentCheckRequests(attempts, execution, tasks, auditLog, transactionManager, clock);
    }

    @Bean
    OneTimeCheckout commerceOneTimeCheckout(AttemptStore attempts, PaymentGateway gateway, Clock clock) {
        return new OneTimeCheckout(attempts, gateway, clock);
    }

    @Bean
    PaymentAlerts commercePaymentAlerts(AttemptStore attempts, RefundStore refunds, RestoreOperations restores,
            AuditLog auditLog, ObjectProvider<RepeatedOpsAlerts> mails, Clock clock) {
        return new PaymentAlerts(attempts, refunds, restores, auditLog, mails::getIfAvailable, clock);
    }

    @Bean
    PaymentJobs commercePaymentJobs(PaymentExecution payments, RefundRunner refunds, PaymentAlerts alerts) {
        return new PaymentJobs(payments, refunds, alerts);
    }

    /** 점검 알림: 담당자가 확인해야 하는 결제와 환급. */
    @Bean
    ReviewAlertProvider commercePaymentReviewAlerts(PaymentAlerts alerts) {
        return ReviewAlertProvider.of(PaymentReviewAlertType.class, alerts::reviewAlerts);
    }

    /** 개인정보 처리방침에 기재할 사실: 결제에 필요해 결제대행 업체에 제공하는 구매자의 항목. */
    @Bean
    PolicyFactProvider commercePaymentPolicyFacts(PaymentGateway gateway) {
        return () -> gateway.current()
                .map(PaymentProvider::buyerFields)
                .filter(fields -> !fields.isEmpty())
                .map(fields -> List.of(PolicyFact.of("commerce.payment.buyer-fields", fields.stream()
                        .sorted()
                        .map(field -> field.name()
                                .toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining(",")))))
                .orElse(List.of());
    }

    /** 결제창을 오가는 주소의 처리. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        PaymentPages commercePaymentPages(KaslProperties properties, MessageSource messages, KaslLocales locales) {
            URI configured = properties.site()
                    .baseUrl();
            String baseUrl = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
            return new PaymentPages(baseUrl.endsWith("/")
                    ? baseUrl.substring(0, baseUrl.length() - 1)
                    : baseUrl, messages, locales);
        }

        @Bean
        PaymentConnections commercePaymentConnections(AttemptStore attempts, PaymentGateway gateway,
                PaymentReconciler reconciler, PaymentExecution execution, OrderStore orders, OrderGuards guards,
                PaymentTitles titles, PaymentPages pages, MessageSource messages,
                PlatformTransactionManager transactionManager, Clock clock) {
            return new PaymentConnections(attempts, gateway, reconciler, execution, orders, guards, titles, pages,
                    messages, transactionManager, clock);
        }
    }

    /** 회원 모듈이 있을 때만: 구매자의 정보를 비운 주문에서 연락할 주소. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    @ConditionalOnBean(type = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    static class MemberConfiguration {

        @Bean
        BuyerCancelMails.MemberEmails commerceMemberEmails(JdbcClient jdbcClient) {
            return new StoredMemberEmails(jdbcClient);
        }
    }
}
