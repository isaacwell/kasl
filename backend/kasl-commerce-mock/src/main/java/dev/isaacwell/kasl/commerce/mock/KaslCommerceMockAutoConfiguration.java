package dev.isaacwell.kasl.commerce.mock;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.commerce.mock.internal.MockNoticeController;
import dev.isaacwell.kasl.commerce.mock.internal.MockNoticeVerifier;
import dev.isaacwell.kasl.commerce.mock.internal.MockNotices;
import dev.isaacwell.kasl.commerce.mock.internal.MockPaymentProvider;
import dev.isaacwell.kasl.commerce.mock.internal.MockPaymentStore;
import dev.isaacwell.kasl.commerce.mock.internal.MockSiteFailure;
import dev.isaacwell.kasl.commerce.mock.internal.MockWindowController;
import dev.isaacwell.kasl.commerce.mock.internal.MockWindowPages;
import dev.isaacwell.kasl.commerce.mock.internal.recurring.MockEnrollmentController;
import dev.isaacwell.kasl.commerce.mock.internal.recurring.MockEnrollmentStore;
import dev.isaacwell.kasl.commerce.mock.internal.recurring.MockRecurringProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentChecks;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 모의 결제의 자동 구성. {@code kasl.commerce.payment.provider}에 {@code mock}을 지정하면 새 결제에 사용한다.
 */
@AutoConfiguration(beforeName = "dev.isaacwell.kasl.commerce.KaslCommerceAutoConfiguration")
class KaslCommerceMockAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KaslCommerceMockAutoConfiguration.class);

    /** 운영 환경에서는 대금을 받지 않은 주문이 결제된 것으로 처리되므로 시작하지 않는다. 설정에서 선택하지 않았어도 거부한다. */
    KaslCommerceMockAutoConfiguration(KaslProperties properties) {
        if (properties.environment() == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException("모의 결제 모듈(kasl-commerce-mock)은 운영 환경에서 사용할 수 없습니다. 대금을 받지 않은 주문이 결제된 것으로 "
                    + "처리됩니다. 운영에는 ./gradlew bootJar나 ./kasl release build로 만든 jar를 배포하고(개발용 jar인 "
                    + "build/dev-libs의 jar는 배포하지 않습니다), kasl.commerce.payment.provider에 결제대행 업체의 구현을 "
                    + "지정하세요. 개발 PC이면 kasl.environment를 development로 지정하세요");
        }
        log.info("모의 결제를 사용할 수 있습니다. 실제 대금은 결제되지 않습니다");
    }

    @Bean
    MessageBasenames commerceMockMessages() {
        return () -> List.of("messages/kasl-commerce-mock");
    }

    /** 선언하지 않으면 이 모듈을 사용하는 앱이 시작하지 않는다. */
    @Bean
    RetentionTables commerceMockTables() {
        return RetentionTables.notHeld("모의 결제가 기억하는 결제와 결제 수단: 개발 환경에서 만든 값이고 실제 결제나 구매자의 정보가 없다",
                "kasl.commerce_mock_payment", "kasl.commerce_mock_enrollment");
    }

    @Bean
    MockPaymentStore commerceMockPaymentStore(JdbcClient jdbcClient) {
        return new MockPaymentStore(jdbcClient);
    }

    @Bean(destroyMethod = "close")
    MockNotices commerceMockNotices(KaslProperties properties, Clock clock, Environment environment) {
        KaslProperties.InboundCaller caller = properties.inbound()
                .callers()
                .get(MockNoticeVerifier.CALLER);
        String secret = caller == null ? null : caller.secret();
        return new MockNotices(secret == null ? MockNoticeVerifier.DEVELOPMENT_SECRET : secret, clock,
                () -> environment.getProperty("local.server.port"));
    }

    @Bean
    MockEnrollmentStore commerceMockEnrollmentStore(JdbcClient jdbcClient) {
        return new MockEnrollmentStore(jdbcClient);
    }

    @Bean
    MockRecurringProvider commerceMockPaymentProvider(MockPaymentStore store, MockEnrollmentStore enrollments,
            MockNotices notices, PlatformTransactionManager transactionManager, Clock clock) {
        return new MockRecurringProvider(store, enrollments, notices, transactionManager, clock);
    }

    @Bean
    MockSiteFailure commerceMockSiteFailure(MockPaymentStore store, PlatformTransactionManager transactionManager) {
        return new MockSiteFailure(store, transactionManager);
    }

    @Bean
    MockNoticeVerifier commerceMockNoticeVerifier() {
        return new MockNoticeVerifier();
    }

    /** 모의 결제창과 통지를 받는 주소. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        private static final RateLimitPolicy WINDOW = RateLimitPolicy.of("commerce-mock-window", 300, Duration
                .ofMinutes(10));

        @Bean
        MockWindowController commerceMockWindowController(MockPaymentProvider provider, MockPaymentStore store,
                MessageSource messages) {
            return new MockWindowController(provider, store, new MockWindowPages(messages));
        }

        @Bean
        MockEnrollmentController commerceMockEnrollmentController(MockRecurringProvider provider,
                MockEnrollmentStore store, MessageSource messages) {
            return new MockEnrollmentController(provider, store, new MockWindowPages(messages));
        }

        @Bean
        MockNoticeController commerceMockNoticeController(PaymentChecks checks) {
            return new MockNoticeController(checks);
        }

        /** 결제대행 업체의 화면을 대신하므로 이 사이트의 세션과 CSRF 토큰을 사용하지 않는다. 주소의 무작위 값으로만 구분한다. */
        @Bean
        PublicEndpointProvider commerceMockEndpoints() {
            return () -> List.of(PublicEndpoint.get(MockWindowController.WINDOW, WINDOW), new PublicEndpoint(
                    HttpMethod.POST, MockWindowController.WINDOW, false, WINDOW),
                    PublicEndpoint.get(
                            MockEnrollmentController.WINDOW, WINDOW),
                    new PublicEndpoint(HttpMethod.POST,
                            MockEnrollmentController.WINDOW, false, WINDOW));
        }
    }
}
