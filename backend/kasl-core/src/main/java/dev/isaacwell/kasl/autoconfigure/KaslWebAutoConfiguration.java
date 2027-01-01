package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditActorProvider;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.autoconfigure.internal.ResponseSendingGuard;
import dev.isaacwell.kasl.core.internal.KaslErrorController;
import dev.isaacwell.kasl.core.internal.KaslExceptionHandler;
import dev.isaacwell.kasl.core.internal.NulRejectingStringDeserializer;
import dev.isaacwell.kasl.core.internal.PageRequestParamsArgumentResolver;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.internal.KaslLocaleResolver;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.internal.IpRange;
import dev.isaacwell.kasl.security.internal.RequestAuditContextProvider;
import dev.isaacwell.kasl.security.internal.TrustedProxyOnlyFilter;
import dev.isaacwell.kasl.status.internal.HealthController;
import java.util.List;
import java.util.TimeZone;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.module.SimpleModule;

/**
 * 웹 공통 도구의 자동 구성: 오류 응답, 요청의 언어, 방문자 IP, API의 JSON 규칙, 웹 요청의 감사 정보.
 *
 * <p>
 * 웹 서버가 뜨는 앱 모드에서만 켜진다. 서버 명령 모드({@code --kasl.ops=…})와 {@code migrate} 모드에는 웹 계층이 없다.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, KaslI18nAutoConfiguration.class}, before = {
        KaslAuditAutoConfiguration.class, WebMvcAutoConfiguration.class, ErrorMvcAutoConfiguration.class,
        JacksonAutoConfiguration.class})
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class KaslWebAutoConfiguration {

    /**
     * 방문자 IP 판정. 운영 환경에서 신뢰 프록시 주소가 없으면 시작을 막는다: 앱은 앞단 프록시 뒤에 있어서, 이 설정이 없으면 모든 방문자가 프록시의 주소 하나로 보여 횟수 제한과 IP 접근 제어가
     * 엉뚱하게 동작한다. 방문자 IP를 읽는 헤더는 {@code kasl.proxy.client-ip-header}다.
     */
    @Bean
    ClientIpResolver clientIpResolver(KaslProperties properties) {
        List<IpRange> trusted = properties.proxy()
                .trustedAddresses()
                .stream()
                .map(IpRange::parse)
                .toList();
        if (trusted.isEmpty() && properties.environment() == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException("kasl.proxy.trusted-addresses가 없습니다. 운영 환경에서는 앞단 프록시의 고정 주소를 지정해야 합니다"
                    + "(개발 PC와 테스트는 kasl.environment=development로 두세요, " + KaslFilesAutoConfiguration.ENVIRONMENT_DOC
                    + ")");
        }
        return new ClientIpResolver(trusted, properties.proxy()
                .clientIpHeader());
    }

    /**
     * 운영 환경의 웹 포트는 신뢰 프록시(앞단 프록시)에서 온 연결만 받는다. 서블릿 필터 체인의 맨 앞(세션·보안 필터보다 앞)에 둔다. 예외는 루프백에서 온 상태 확인
     * ({@code /health})뿐이다. 개발 환경(앞단 프록시가 없다)에서는 등록하지 않는다. 신뢰 프록시 주소가 비면 {@link #clientIpResolver}가 시작을 막는다.
     */
    @Bean
    FilterRegistrationBean<TrustedProxyOnlyFilter> trustedProxyOnlyFilter(ClientIpResolver clientIpResolver,
            KaslProperties properties) {
        FilterRegistrationBean<TrustedProxyOnlyFilter> registration = new FilterRegistrationBean<>(
                new TrustedProxyOnlyFilter(clientIpResolver, HealthController.PATH));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.setEnabled(properties.environment() == KaslEnvironment.PRODUCTION);
        registration.addUrlPatterns("/*");
        return registration;
    }

    /**
     * 앱을 종료할 때 처리를 마친 요청의 응답이 전송된 뒤에 웹 서버를 중지한다. 정상 종료를 사용하지 않는 앱({@code server.shutdown=immediate})에서는 기다리지 않는다.
     */
    @Bean
    @ConditionalOnProperty(name = "server.shutdown", havingValue = "graceful", matchIfMissing = true)
    ResponseSendingGuard responseSendingGuard(ApplicationContext context) {
        return new ResponseSendingGuard(context);
    }

    /**
     * 웹 요청의 감사 정보(방문자 IP, User-Agent, 경로). 행위자는 인증 영역의 {@link AuditActorProvider}가 채운다.
     */
    @Bean
    @ConditionalOnMissingBean
    AuditContextProvider requestAuditContextProvider(ClientIpResolver clientIpResolver,
            ObjectProvider<AuditActorProvider> actorProvider) {
        return new RequestAuditContextProvider(clientIpResolver, actorProvider);
    }

    @Bean
    ProblemResponseWriter problemResponseWriter(MessageSource messageSource, KaslLocales locales) {
        return new ProblemResponseWriter(messageSource, locales);
    }

    @Bean
    KaslExceptionHandler kaslExceptionHandler(ProblemResponseWriter problems, MessageSource messageSource,
            KaslLocales locales) {
        return new KaslExceptionHandler(problems, messageSource, locales);
    }

    /**
     * Spring Boot의 기본 오류 화면과 기본 오류 JSON을 대신한다.
     */
    @Bean
    KaslErrorController kaslErrorController(ProblemResponseWriter problems) {
        return new KaslErrorController(problems);
    }

    /**
     * 요청의 언어는 주소가 정한다. 빈 이름이 {@code localeResolver}여야 Spring MVC가 쓴다.
     */
    @Bean
    LocaleResolver localeResolver(KaslLocales locales) {
        return new KaslLocaleResolver(locales);
    }

    /**
     * 컨트롤러가 {@code PageRequestParams}를 인자로 받을 수 있게 한다.
     */
    @Bean
    WebMvcConfigurer kaslWebMvcConfigurer() {
        return new WebMvcConfigurer() {

            @Override
            public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                resolvers.add(new PageRequestParamsArgumentResolver());
            }
        };
    }

    /**
     * API의 JSON 공통 규칙. 사이트의 {@code spring.jackson.*} 설정보다 나중에 적용해 이 규칙이 이긴다.
     *
     * <ul>
     * <li>시각은 숫자가 아니라 ISO-8601 글자로 쓰고({@code 2026-11-27T06:00:00Z}), 시간대를 서버 설정에 따라 바꾸지 않는다(UTC). 한국 시간으로 바꾸는 일은 화면이
     * 한다.
     * <li>요청 본문에 모르는 속성이 있으면 400이다. 프론트의 타입은 OpenAPI에서 만들므로 모르는 속성은 양쪽이 어긋났다는 뜻이고, 조용히 버리면 "저장했는데 반영되지 않는" 버그가 된다.
     * <li>글자 값에 U+0000이 있으면 400이다(PostgreSQL에 넣을 수 없어 DB 오류가 나고 그 값이 DB 오류 로그에 실린다).
     * </ul>
     */
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    JsonMapperBuilderCustomizer kaslJsonMapperBuilderCustomizer() {
        return builder -> builder.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DateTimeFeature.WRITE_DURATIONS_AS_TIMESTAMPS)
                .disable(DateTimeFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .defaultTimeZone(TimeZone.getTimeZone("UTC"))
                .addModule(new SimpleModule("kasl-reject-nul").addDeserializer(String.class,
                        NulRejectingStringDeserializer.INSTANCE));
    }
}
