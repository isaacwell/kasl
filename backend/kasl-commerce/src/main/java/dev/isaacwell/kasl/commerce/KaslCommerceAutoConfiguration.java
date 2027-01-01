package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.audit.AuditActorProvider;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenuProvider;
import dev.isaacwell.kasl.autoconfigure.KaslAuditAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslAuthAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslContentAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslMailAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslPolicyAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslPrivacyAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.autoconfigure.KaslRateLimitAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslReviewAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSchedulingAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSecurityAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSiteAutoConfiguration;
import dev.isaacwell.kasl.commerce.internal.CheckoutStarter;
import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.CommerceProperties;
import dev.isaacwell.kasl.commerce.internal.CommerceReviewAlertType;
import dev.isaacwell.kasl.commerce.internal.CommerceStartupCheck;
import dev.isaacwell.kasl.commerce.internal.ContractDocuments;
import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.MemberOrders;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderAdmin;
import dev.isaacwell.kasl.commerce.internal.OrderAdminController;
import dev.isaacwell.kasl.commerce.internal.OrderBuyerController;
import dev.isaacwell.kasl.commerce.internal.OrderCheckout;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderGuards;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderJobs;
import dev.isaacwell.kasl.commerce.internal.OrderLifecycleStep;
import dev.isaacwell.kasl.commerce.internal.OrderListQueries;
import dev.isaacwell.kasl.commerce.internal.OrderMembers;
import dev.isaacwell.kasl.commerce.internal.OrderNotices;
import dev.isaacwell.kasl.commerce.internal.OrderNumbers;
import dev.isaacwell.kasl.commerce.internal.OrderPayments;
import dev.isaacwell.kasl.commerce.internal.OrderReadiness;
import dev.isaacwell.kasl.commerce.internal.OrderService;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderTerms;
import dev.isaacwell.kasl.commerce.internal.OrderViews;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.ProviderConnectionController;
import dev.isaacwell.kasl.commerce.internal.ProviderConnections;
import dev.isaacwell.kasl.commerce.internal.RecurringOrders;
import dev.isaacwell.kasl.commerce.internal.RecurringRefundSettings;
import dev.isaacwell.kasl.commerce.internal.RefundAdminController;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.RestoreOperations;
import dev.isaacwell.kasl.commerce.internal.SubscriptionAdminController;
import dev.isaacwell.kasl.commerce.internal.SubscriptionBuyerController;
import dev.isaacwell.kasl.commerce.internal.SubscriptionOperations;
import dev.isaacwell.kasl.commerce.internal.SubscriptionPages;
import dev.isaacwell.kasl.commerce.internal.WithdrawalAdminController;
import dev.isaacwell.kasl.commerce.internal.WithdrawalOperations;
import dev.isaacwell.kasl.commerce.internal.subscription.EnrollmentResults;
import dev.isaacwell.kasl.commerce.internal.withdrawal.SubscriptionLink;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.member.MemberOnlyPages;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.sales.BusinessInfoLookup;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.PublicPageProvider;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 주문·결제 모듈의 자동 구성. 의존성에 추가하고 {@code kasl.legal.sales}에 판매를 선언하면 활성화된다. 결제와 환급의 실행, 청약철회, 거래 기록, 정기 결제는 각각의 구성 클래스에 있다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslAuthAutoConfiguration.class,
        KaslContentAutoConfiguration.class, KaslMailAutoConfiguration.class,
        KaslPolicyAutoConfiguration.class, KaslPrivacyAutoConfiguration.class, KaslRateLimitAutoConfiguration.class,
        KaslSiteAutoConfiguration.class}, afterName = {
                "dev.isaacwell.kasl.autoconfigure.KaslLegalAutoConfiguration",
                "dev.isaacwell.kasl.autoconfigure.KaslRetentionAutoConfiguration",
                "dev.isaacwell.kasl.autoconfigure.KaslSalesAutoConfiguration",
                "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration"}, before = {KaslSecurityAutoConfiguration.class,
                        KaslReviewAutoConfiguration.class, KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, RateLimiter.class, SalesLookup.class, Settings.class})
@EnableConfigurationProperties(CommerceProperties.class)
@Import({CommerceRestoreConfiguration.class, CommercePaymentConfiguration.class, CommerceWithdrawalConfiguration.class,
        CommerceRecordConfiguration.class,
        CommerceSubscriptionConfiguration.class})
class KaslCommerceAutoConfiguration {

    /** 문구 사전: 주문, 결제와 환급, 청약철회와 계약 문서, 정기 결제. */
    static final List<String> MESSAGE_BASENAMES = List.of("messages/kasl-commerce", "messages/kasl-commerce-payment",
            "messages/kasl-commerce-withdrawal", "messages/kasl-commerce-subscription");

    private static final int MENU_ORDER = 300;

    private static final Logger log = LoggerFactory.getLogger(KaslCommerceAutoConfiguration.class);

    private static final RateLimitPolicy READ = RateLimitPolicy.of("commerce-read", 600, Duration.ofMinutes(10));

    /** 결제창을 오가는 주소. 제한에 걸린 복귀의 결과는 주기 작업이 조회해 반영한다. */
    private static final RateLimitPolicy CONNECTION = RateLimitPolicy.of("commerce-connection", 120, Duration.ofMinutes(
            10));

    private static boolean production(KaslProperties properties) {
        return properties.environment() == KaslEnvironment.PRODUCTION;
    }

    @Bean
    MessageBasenames commerceMessageBasenames() {
        return () -> MESSAGE_BASENAMES;
    }

    /** 판매의 선언, 결제대행 업체의 설정과 구현의 검사. 맞지 않으면 앱이 시작하지 않는다. */
    @Bean
    CommerceStartup commerceStartup(SalesLookup sales, CommerceProperties properties,
            ObjectProvider<PaymentProvider> providers, ListableBeanFactory beans) {
        List<PaymentProvider> registered = providers.orderedStream()
                .toList();
        List<String> problems = CommerceStartupCheck.problems(sales, properties.provider(), registered,
                // 등록되었는지만 확인한다. 여기서 만들면 정기 결제의 빈이 시작 검사보다 먼저 만들어진다
                beans.getBeanNamesForType(SubscriptionLink.class, true, false).length > 0);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("주문·결제 모듈의 설정이 잘못되었습니다:\n  " + String.join("\n  ", problems));
        }
        log.info("주문·결제: 새 결제에 사용하는 결제대행 업체의 구현 {}, 등록된 구현 {}", properties.provider(), registered.stream()
                .map(PaymentProvider::key)
                .toList());
        return new CommerceStartup();
    }

    /** 시작 검사를 통과했다는 표시. */
    static final class CommerceStartup {
    }

    @Bean
    AdminMenuProvider commerceMenus(SalesLookup sales) {
        List<AdminMenu> menus = new ArrayList<>();
        menus.add(menu(CommerceFeature.ORDERS_MENU, 0));
        menus.add(menu(CommerceFeature.REFUNDS_MENU, 1));
        AdminMenu subscriptions = menu(CommerceFeature.SUBSCRIPTIONS_MENU, 2);
        if (sales.recurring() == RecurringPayment.NONE) {
            List<AdminMenu> shown = List.copyOf(menus);
            return new AdminMenuProvider() {
                @Override
                public List<AdminMenu> adminMenus() {
                    return shown;
                }

                @Override
                public List<String> withheldMenuKeys() {
                    return List.of(subscriptions.key());
                }
            };
        }
        menus.add(subscriptions);
        return () -> List.copyOf(menus);
    }

    private static AdminMenu menu(String key, int offset) {
        return AdminMenu.core(key, "kasl.commerce.menu." + key, AdminMenuGroup.ENGAGEMENT, PermissionAction.VIEW,
                PermissionAction.UPDATE)
                .withPersonalData()
                .withOrder(MENU_ORDER + offset);
    }

    /** 정기 결제를 바로 종료할 때의 환급액 계산에서 법령이 정하지 않은 두 가지. 정기 결제를 제공하는 사이트에만 있다. */
    @Bean
    SettingDefinitions commerceSettingDefinitions(SalesLookup sales) {
        boolean used = sales.recurring() != RecurringPayment.NONE;
        return SettingDefinitions.of(RecurringRefundSettings.keys(), key -> used);
    }

    @Bean
    RecurringRefundSettings recurringRefundSettings(Settings settings) {
        return new RecurringRefundSettings(settings);
    }

    @Bean
    OrderStore orderStore(JdbcClient jdbcClient, ObjectProvider<OrderMembers> members,
            ObjectProvider<PolicyDocuments> policies) {
        return new OrderStore(jdbcClient, members::getIfAvailable, currentTerms(policies));
    }

    /** 지금 시행 중인 이용약관. 없으면 {@code null}을 돌려준다. */
    private static Supplier<@Nullable OrderTerms> currentTerms(ObjectProvider<PolicyDocuments> policies) {
        return () -> {
            PolicyDocuments documents = policies.getIfAvailable();
            return documents == null
                    ? null
                    : documents.current(PolicyKind.TERMS)
                            .map(terms -> new OrderTerms(terms.version(), Objects.requireNonNull(terms.effectiveFrom(),
                                    "시행 중인 이용약관의 시행한 때")))
                            .orElse(null);
        };
    }

    @Bean
    OrderNumbers orderNumbers() {
        return new OrderNumbers();
    }

    @Bean
    OrderActors orderActors(ObjectProvider<AuditActorProvider> providers) {
        return new OrderActors(providers::orderedStream);
    }

    @Bean
    OrderHandlers orderHandlers(ObjectProvider<OrderLifecycleStep> steps,
            ObjectProvider<OrderTransactionHandler> handlers, OrderStore store) {
        return new OrderHandlers(() -> steps.orderedStream()
                .toList(),
                () -> handlers.orderedStream()
                        .toList(),
                store);
    }

    @Bean
    OrderVoids orderVoids(OrderStore store, OrderHandlers handlers, Clock clock) {
        return new OrderVoids(store, handlers, clock);
    }

    @Bean
    OrderReadiness orderReadiness(KaslProperties properties, ObjectProvider<BusinessInfoLookup> businessInfo,
            ObjectProvider<SalesBusinessDays> businessDays, ObjectProvider<PolicyDocuments> policies,
            RecurringRefundSettings recurringRefund) {
        return new OrderReadiness(production(properties), businessInfo::getIfAvailable, businessDays::getIfAvailable,
                currentTerms(policies), recurringRefund);
    }

    @Bean
    OrderService orders(OrderStore store, OrderVoids voids, OrderHandlers handlers, OrderReadiness readiness,
            OrderNumbers numbers, OrderActors actors, ObjectProvider<OrderMembers> members,
            ObjectProvider<RecurringOrders> recurringOrders, SalesLookup sales, MessageSource messages,
            KaslLocales locales, AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        return new OrderService(store, voids, handlers, readiness, numbers, actors, members::getIfAvailable,
                recurringOrders::getIfAvailable, sales, messages, locales.defaultLocale(), auditLog, transactionManager,
                clock);
    }

    @Bean
    OrderGuards orderGuards(ObjectProvider<OrderGuard> guards, OrderStore store, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new OrderGuards(() -> guards.orderedStream()
                .toList(), store, auditLog, transactionManager, clock);
    }

    @Bean
    OrderCompletion orderCompletion(OrderStore store, OrderHandlers handlers, OrderVoids voids, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new OrderCompletion(store, handlers, voids, auditLog, transactionManager, clock);
    }

    @Bean
    OrderJobs orderJobs(OrderCompletion completion) {
        return new OrderJobs(completion);
    }

    @Bean
    OrderNotices orderNotices(MessageSource messages, SalesLookup sales, ObjectProvider<PolicyDocuments> policies,
            Clock clock) {
        return new OrderNotices(messages, sales, currentTerms(policies), clock);
    }

    @Bean
    OrderCheckout orderCheckout(OrderStore store, OrderNotices notices, OrderGuards guards, OrderReadiness readiness,
            OrderCompletion completion, ObjectProvider<CheckoutStarter> starters, RateLimiter rateLimiter,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new OrderCheckout(store, notices, guards, readiness, completion, () -> starters.orderedStream()
                .toList(), rateLimiter, transactionManager, clock);
    }

    @Bean
    OrderListQueries orderListQueries(JdbcClient jdbcClient) {
        return new OrderListQueries(jdbcClient);
    }

    /** 점검 알림: 담당자가 처리해야 하는 주문. */
    @Bean
    ReviewAlertProvider commerceReviewAlerts(OrderListQueries queries) {
        return ReviewAlertProvider.of(CommerceReviewAlertType.class, () -> {
            OrderListQueries.ReviewCounts counts = queries.reviewCounts();
            List<ReviewAlert> alerts = new ArrayList<>();
            if (counts.followup() > 0) {
                alerts.add(ReviewAlert.counted(CommerceReviewAlertType.ORDER_FOLLOWUP, "failed", counts.followup()));
            }
            if (counts.cancelFailed() > 0) {
                alerts.add(ReviewAlert.counted(CommerceReviewAlertType.ORDER_FOLLOWUP, "cancel-failed", counts
                        .cancelFailed()));
            }
            if (counts.guardFailed() > 0) {
                alerts.add(ReviewAlert.counted(CommerceReviewAlertType.ORDER_FOLLOWUP, "guard-failed", counts
                        .guardFailed()));
            }
            return alerts;
        });
    }

    /** 관리자의 API와 결제창을 오가는 주소. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        OrderViews orderViews(OrderStore store, JdbcClient jdbcClient, OrderListQueries queries,
                ObjectProvider<RefundOperations> refunds, ObjectProvider<WithdrawalOperations> withdrawals,
                ObjectProvider<EnrollmentResults> enrollments, ObjectProvider<SubscriptionOperations> subscriptions,
                MessageSource messages) {
            return new OrderViews(store, new OrderPayments(jdbcClient), queries, refunds::getIfAvailable,
                    withdrawals::getIfAvailable, enrollments::getIfAvailable, subscriptions::getIfAvailable, messages);
        }

        @Bean
        OrderAdminController orderAdminController(Orders orders, OrderStore store, OrderCompletion completion,
                OrderViews views, OrderListQueries queries, AuditLog auditLog,
                PlatformTransactionManager transactionManager, Clock clock, ObjectProvider<PaymentOperations> payments,
                ObjectProvider<RefundOperations> refunds, ObjectProvider<ContractDocuments> contracts) {
            return new OrderAdminController(new OrderAdmin(orders, store, completion, views, auditLog,
                    new TransactionTemplate(transactionManager), clock), views, queries, payments::getIfAvailable,
                    refunds::getIfAvailable, contracts::getIfAvailable);
        }

        @Bean
        RefundAdminController refundAdminController(ObjectProvider<Refunds> refunds,
                ObjectProvider<RefundOperations> operations, ObjectProvider<CorrectionOperations> corrections,
                ObjectProvider<RestoreOperations> restores) {
            return new RefundAdminController(refunds::getIfAvailable, operations::getIfAvailable,
                    corrections::getIfAvailable, restores::getIfAvailable);
        }

        @Bean
        WithdrawalAdminController withdrawalAdminController(ObjectProvider<WithdrawalOperations> operations) {
            return new WithdrawalAdminController(operations::getIfAvailable);
        }

        @Bean
        SubscriptionAdminController subscriptionAdminController(ObjectProvider<SubscriptionOperations> operations) {
            return new SubscriptionAdminController(operations::getIfAvailable);
        }

        @Bean
        ProviderConnectionController providerConnectionController(
                ObjectProvider<ProviderConnections.Payments> payments,
                ObjectProvider<ProviderConnections.Enrollments> enrollments) {
            return new ProviderConnectionController(payments::getIfAvailable, enrollments::getIfAvailable);
        }

        /** 결제창을 오가는 주소는 다른 사이트에서 오는 요청이라 세션과 CSRF 토큰이 없다. 주소의 토큰으로만 구분한다. */
        @Bean
        PublicEndpointProvider commerceConnectionEndpoints() {
            List<PublicEndpoint> endpoints = new ArrayList<>();
            for (String base : List.of(ProviderConnectionController.PAYMENTS,
                    ProviderConnectionController.ENROLLMENTS)) {
                endpoints.add(PublicEndpoint.get(base + "/launch", CONNECTION));
                for (String path : List.of("/return", "/cancel")) {
                    endpoints.add(PublicEndpoint.get(base + path, CONNECTION));
                    endpoints.add(new PublicEndpoint(HttpMethod.POST, base + path, false, CONNECTION));
                }
            }
            endpoints.add(PublicEndpoint.get(ProviderConnectionController.SCRIPTS, READ));
            return () -> List.copyOf(endpoints);
        }
    }

    /** 회원 모듈이 있을 때만: 주문과 회원의 연결, 구매자의 API와 화면의 주소. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    @ConditionalOnBean(type = "dev.isaacwell.kasl.member.KaslMemberAutoConfiguration")
    static class MemberConfiguration {

        @Bean
        OrderMembers orderMembers(JdbcClient jdbcClient) {
            return new OrderMembers(jdbcClient);
        }

        @Bean
        MemberOrders memberOrders(OrderMembers members) {
            return new MemberOrders(members);
        }

        @Configuration(proxyBeanMethods = false)
        @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
        static class MemberWebConfiguration {

            @Bean
            OrderBuyerController orderBuyerController(OrderViews views, OrderCheckout checkout, OrderStore store,
                    ObjectProvider<ContractDocuments> contracts, ObjectProvider<WithdrawalOperations> withdrawals) {
                return new OrderBuyerController(views, checkout, store, contracts::getIfAvailable,
                        withdrawals::getIfAvailable);
            }

            @Bean
            SubscriptionBuyerController subscriptionBuyerController(
                    ObjectProvider<SubscriptionOperations> operations) {
                return new SubscriptionBuyerController(operations::getIfAvailable);
            }

            /** 주문 화면의 주소. 프론트의 경로와 같아야 한다. */
            @Bean
            MemberOnlyPages commercePages() {
                String base = CommerceFeature.PAGES;
                String order = base + "/:orderNumber";
                return MemberOnlyPages.of(base, order, order + "/confirm", order + "/result", order + "/contract",
                        order + "/withdrawal")
                        .optional();
            }

            /** 정기 결제 화면의 주소. 제공하지 않는 사이트에서는 404다. */
            @Bean
            PublicPageProvider commerceSubscriptionPages(SalesLookup sales) {
                return sales.recurring() == RecurringPayment.NONE
                        ? new SubscriptionPages()
                        : MemberOnlyPages.of(SubscriptionPages.PATTERNS.toArray(String[]::new))
                                .optional();
            }
        }
    }
}
