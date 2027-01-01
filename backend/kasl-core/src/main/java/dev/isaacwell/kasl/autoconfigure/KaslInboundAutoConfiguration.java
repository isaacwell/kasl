package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.internal.InboundCallAdvice;
import dev.isaacwell.kasl.inbound.internal.InboundCallFilter;
import dev.isaacwell.kasl.inbound.internal.InboundEndpoints;
import dev.isaacwell.kasl.inbound.internal.InboundEventRepository;
import dev.isaacwell.kasl.inbound.internal.InboundFailureAlerts;
import dev.isaacwell.kasl.inbound.internal.InboundMessageArgumentResolver;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.KaslHttpSecurityCustomizer;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.internal.ApiPathRuleFilter;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import jakarta.validation.Validator;
import java.time.Clock;
import java.util.List;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.json.JsonMapper;

/**
 * 외부 서버가 호출하는 주소({@link InboundCall})의 자동 구성. 웹 서버가 실행되는 앱 모드에서만 활성화된다. 선언한 주소가 없으면 {@code /api/inbound/**}는 404다.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, KaslWebAutoConfiguration.class,
        KaslRateLimitAutoConfiguration.class, KaslStatusAutoConfiguration.class}, before = {
                KaslSecurityAutoConfiguration.class, KaslSchedulingAutoConfiguration.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBean(RateLimiter.class)
class KaslInboundAutoConfiguration {

    @Bean
    InboundEventRepository inboundEventRepository(JdbcClient jdbcClient) {
        return new InboundEventRepository(jdbcClient);
    }

    /**
     * 외부 서버가 호출하는 주소. 시작 검사가 채운다.
     */
    @Bean
    InboundEndpoints inboundEndpoints(PublicEndpointRegistry registry, KaslProperties properties,
            ListableBeanFactory beans) {
        return new InboundEndpoints(registry, properties.inbound()
                .callers(), properties.environment() == KaslEnvironment.PRODUCTION, beans);
    }

    /**
     * {@link InboundCall} 처리 메소드를 감싼다. 다른 것보다 바깥에서 확인 여부를 보고 트랜잭션을 시작한다.
     */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor inboundCallAdvisor(ObjectProvider<InboundEventRepository> events,
            ObjectProvider<PlatformTransactionManager> transactions) {
        DefaultPointcutAdvisor advisor = new DefaultPointcutAdvisor(
                new AnnotationMatchingPointcut(null, InboundCall.class, true),
                new InboundCallAdvice(events, transactions));
        advisor.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return advisor;
    }

    /**
     * 경로 규칙의 바로 뒤에 받는 필터를 둔다. IP 접근 제어는 그 앞이고, 세션과 로그인 정보를 읽는 필터는 그 뒤다.
     */
    @Bean
    KaslHttpSecurityCustomizer inboundHttpSecurityCustomizer(InboundEndpoints endpoints, KaslProperties properties,
            RateLimiter rateLimiter, ClientIpResolver clientIpResolver, ProblemResponseWriter problems,
            JsonMapper json, ObjectProvider<Validator> validator, Clock clock) {
        boolean limited = properties.security()
                .rateLimit()
                .enabled();
        InboundCallFilter filter = new InboundCallFilter(endpoints, limited ? rateLimiter : null, clientIpResolver,
                problems, json, validator.getIfAvailable(), clock);
        return http -> http.addFilterAfter(filter, ApiPathRuleFilter.class);
    }

    @Bean
    WebMvcConfigurer inboundWebMvcConfigurer() {
        return new WebMvcConfigurer() {

            @Override
            public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                resolvers.add(new InboundMessageArgumentResolver());
            }
        };
    }

    @Bean
    InboundFailureAlerts inboundFailureAlerts(InboundEndpoints endpoints, InboundEventRepository events,
            RateLimiter rateLimiter, ObjectProvider<RepeatedOpsAlerts> alerts, Clock clock) {
        return new InboundFailureAlerts(endpoints, events, rateLimiter, alerts.getIfAvailable(), clock);
    }
}
