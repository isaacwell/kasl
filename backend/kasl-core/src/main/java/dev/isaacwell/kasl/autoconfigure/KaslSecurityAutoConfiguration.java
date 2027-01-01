package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.autoconfigure.internal.OnSellingSiteCondition;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.inbound.internal.InboundEndpoints;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.CsrfTokenIssuer;
import dev.isaacwell.kasl.security.KaslHttpSecurityCustomizer;
import dev.isaacwell.kasl.security.MemberApiAccess;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import dev.isaacwell.kasl.security.internal.ApiCallers;
import dev.isaacwell.kasl.security.internal.ApiPathRuleFilter;
import dev.isaacwell.kasl.security.internal.ContentSecurityPolicy;
import dev.isaacwell.kasl.security.internal.CsrfTokenController;
import dev.isaacwell.kasl.security.internal.EncodedPathRejections;
import dev.isaacwell.kasl.security.internal.HeaderCsrfTokenRequestHandler;
import dev.isaacwell.kasl.security.internal.NulRejectingHttpFirewall;
import dev.isaacwell.kasl.security.internal.NulRejectingInterceptor;
import dev.isaacwell.kasl.security.internal.PermissionInterceptor;
import dev.isaacwell.kasl.security.internal.ProblemSecurityHandlers;
import dev.isaacwell.kasl.security.internal.PublicWriteAdvice;
import dev.isaacwell.kasl.security.internal.PublicApiCors;
import dev.isaacwell.kasl.security.internal.PublicApiCorsFilter;
import dev.isaacwell.kasl.security.internal.PublicWriteEndpoints;
import dev.isaacwell.kasl.security.internal.PublicWriteFilter;
import dev.isaacwell.kasl.security.internal.RateLimitFilter;
import dev.isaacwell.kasl.security.internal.RequiredSecrets;
import dev.isaacwell.kasl.security.internal.SecurityHeaderWriter;
import dev.isaacwell.kasl.security.internal.SecurityStartupValidator;
import dev.isaacwell.kasl.security.internal.SessionCsrfTokenRepository;
import dev.isaacwell.kasl.status.internal.HealthController;
import dev.isaacwell.kasl.web.internal.FrontendManifest;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.session.autoconfigure.SessionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.firewall.HttpFirewall;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 웹 보안의 자동 구성: 경로 규칙과 예외 목록, CSRF, 세션 쿠키, 보안 헤더와 CSP, 횟수 제한, 비밀 값 검사.
 *
 * <p>
 * {@code SecurityFilterChain}은 여기서 만드는 하나뿐이다. 사이트에는 보안 설정 클래스가 없고, 사이트가 따로 두면 시작하지 않는다. 인증(계정, 패스키, 세션 활동)은 인증 영역이
 * {@link KaslHttpSecurityCustomizer}, {@link AdminPermissionEvaluator}로 끼운다.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, KaslI18nAutoConfiguration.class,
        KaslWebAutoConfiguration.class,
        KaslRateLimitAutoConfiguration.class, KaslInboundAutoConfiguration.class}, before = {
                ServletWebSecurityAutoConfiguration.class,
                UserDetailsServiceAutoConfiguration.class,
                SessionAutoConfiguration.class})
public class KaslSecurityAutoConfiguration {

    /** 운영 환경의 세션 쿠키 이름. */
    static final String SECURE_SESSION_COOKIE = "__Host-KASL-SESSION";

    /** 개발 환경(http://localhost)의 세션 쿠키 이름. */
    static final String PLAIN_SESSION_COOKIE = "KASL-SESSION";

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    /** 검색의 정책. 공개 API와 공개 페이지가 한 몫으로 센다({@link KaslPagesAutoConfiguration}). */
    static RateLimitPolicy searchPolicy(KaslProperties.RateLimit rateLimit) {
        return RateLimitPolicy.of("search", rateLimit.searchLimit(), rateLimit.searchWindow());
    }

    /**
     * 경로 규칙의 예외 목록. 사이트 코드가 등록했으면 여기서 시작을 막는다.
     */
    @Bean
    PublicEndpointRegistry publicEndpointRegistry(ObjectProvider<PublicEndpointProvider> providers) {
        return new PublicEndpointRegistry(providers.orderedStream()
                .toList());
    }

    /**
     * 운영 환경에서 꼭 있어야 하는 비밀 값이 빠졌으면 시작을 막는다.
     */
    @Bean
    SmartInitializingSingleton requiredSecretsValidator(ObjectProvider<RequiredSecretProvider> providers,
            Environment environment, KaslProperties properties) {
        return () -> RequiredSecrets.verify(environment, properties.environment(), providers.orderedStream()
                .flatMap(provider -> provider.requiredSecrets()
                        .stream())
                .toList());
    }

    /**
     * 프론트 빌드 산출물. 운영 환경에서 없으면 시작을 막는다. 빌드 때의 언어 설정이 실행 설정과 다르면 시작을 막는다.
     */
    @Bean
    FrontendManifest frontendManifest(KaslProperties properties, ResourceLoader resourceLoader, KaslLocales locales,
            Environment environment) {
        String location = properties.frontend()
                .manifest();
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            if (properties.environment() == KaslEnvironment.PRODUCTION) {
                throw new IllegalStateException("프론트 빌드 산출물이 없습니다: " + location
                        + " (kasl.frontend.manifest). 운영 환경에서는 인라인 스크립트 해시를 읽어야 하므로 꼭 있어야 합니다");
            }
            return FrontendManifest.absent();
        }
        FrontendManifest manifest;
        try (InputStream input = resource.getInputStream()) {
            manifest = FrontendManifest.parse(new String(input.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("프론트 빌드 산출물을 읽을 수 없습니다: " + location, e);
        }
        manifest.requireSameLocales(locales.defaultLocale()
                .toLanguageTag(), locales.tags());
        manifest.requireSameThemeDark(properties.theme()
                .dark()
                .configValue());
        manifest.requireSells(OnSellingSiteCondition.sells(environment));
        return manifest;
    }

    /**
     * 프론트를 빌드할 때의 이미지 슬롯이 실행 설정과 다르면 시작을 막는다.
     */
    @Bean
    SmartInitializingSingleton frontendImageSlotValidator(FrontendManifest manifest,
            ObjectProvider<ImageSlots> imageSlots) {
        return () -> imageSlots.ifAvailable(slots -> manifest.requireSameImageSlots(slots.siteConfigSummary()));
    }

    /**
     * 프론트를 빌드할 때의 선택 모듈 설정(게시판 목록 등)이 실행 설정과 다르면 시작을 막는다.
     */
    @Bean
    SmartInitializingSingleton frontendSectionValidator(FrontendManifest manifest, Environment environment,
            KaslLocales locales) {
        return () -> {
            Binder binder = Binder.get(environment);
            for (BuildSettingsSection section : BuildSettingsSection.discover()) {
                manifest.requireSameSection(section.name(), section.settingName(), section.value(binder, locales));
            }
        };
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 보안 구성.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnBean(RateLimiter.class)
    static class WebSecurityConfiguration {

        /**
         * 쿠키에 {@code __Host-} 접두어와 {@code Secure}를 붙일지. 운영 환경에서는 끌 수 없다.
         */
        private static boolean secureCookies(KaslProperties properties) {
            Boolean configured = properties.security()
                    .secureCookies();
            boolean production = properties.environment() == KaslEnvironment.PRODUCTION;
            boolean secure = configured == null ? production : configured;
            if (production && !secure) {
                throw new IllegalStateException("운영 환경에서는 kasl.security.secure-cookies를 비활성화할 수 없습니다");
            }
            return secure;
        }

        @Bean
        SessionCsrfTokenRepository sessionCsrfTokenRepository(KaslProperties properties) {
            return new SessionCsrfTokenRepository(secureCookies(properties));
        }

        @Bean
        CsrfTokenIssuer csrfTokenIssuer(SessionCsrfTokenRepository repository) {
            return new CsrfTokenIssuer(repository);
        }

        @Bean
        CsrfTokenController csrfTokenController(CsrfTokenIssuer issuer) {
            return new CsrfTokenController(issuer);
        }

        /**
         * 세션 쿠키: {@code __Host-} 접두어, {@code Secure}, {@code HttpOnly}, {@code SameSite=Lax}, 만료 시각 없음(브라우저를 닫으면 사라진다).
         * 세션 자체는 DB({@code kasl.spring_session})에 있다.
         */
        @Bean
        @ConditionalOnMissingBean
        CookieSerializer cookieSerializer(KaslProperties properties) {
            boolean secure = secureCookies(properties);
            DefaultCookieSerializer serializer = new DefaultCookieSerializer();
            serializer.setCookieName(secure ? SECURE_SESSION_COOKIE : PLAIN_SESSION_COOKIE);
            serializer.setUseSecureCookie(secure);
            serializer.setUseHttpOnlyCookie(true);
            serializer.setSameSite("Lax");
            serializer.setCookiePath("/");
            return serializer;
        }

        /**
         * 보안 헤더. CSP 설정에 받을 수 없는 값이 있으면 여기서 시작을 막는다.
         */
        @Bean
        SecurityHeaderWriter securityHeaderWriter(KaslProperties properties, FrontendManifest manifest) {
            boolean production = properties.environment() == KaslEnvironment.PRODUCTION;
            KaslProperties.Csp csp = properties.security()
                    .csp();
            boolean developmentPolicy = csp.mode() == KaslProperties.CspMode.DEVELOPMENT;
            if (developmentPolicy && production) {
                throw new IllegalStateException(
                        "kasl.security.csp.mode=development는 개발 환경에서만 사용할 수 있습니다(kasl.environment=development)");
            }
            URI mediaBaseUrl = properties.media()
                    .baseUrl();
            ContentSecurityPolicy.Settings settings = new ContentSecurityPolicy.Settings(developmentPolicy, !production,
                    new ContentSecurityPolicy.Sources(csp.scriptSrc(), csp.styleSrc(), csp.imgSrc(), csp.fontSrc(),
                            csp.connectSrc(), csp.frameSrc()),
                    mediaBaseUrl == null ? null : ContentSecurityPolicy.originOf(mediaBaseUrl), properties.html()
                            .embedOrigins(),
                    properties.analytics()
                            .cloudflareWebAnalytics());
            return new SecurityHeaderWriter(ContentSecurityPolicy.build(settings, manifest.publicInlineScriptHash()),
                    ContentSecurityPolicy.build(settings, manifest.adminInlineScriptHash()), production,
                    properties.admin()
                            .path());
        }

        @Bean
        ProblemSecurityHandlers problemSecurityHandlers(ProblemResponseWriter problems,
                PublicEndpointRegistry registry, ObjectProvider<MemberApiAccess> memberApiAccess) {
            return new ProblemSecurityHandlers(problems, registry, memberApiAccess);
        }

        /**
         * 필터 체인의 방화벽: Spring Security의 기본 규칙에 쿼리 문자열의 U+0000 거부를 더한다. 방화벽은 보안 설정이라 사이트가 바꾸지 못한다(조건 없는 빈).
         */
        @Bean
        HttpFirewall kaslHttpFirewall() {
            return new NulRejectingHttpFirewall();
        }

        /**
         * 인코딩한 API 경로로 400을 받은 요청의 원래 경로를 감사 로그에 남긴다.
         */
        @Bean
        EncodedPathRejections encodedPathRejections(AuditLog auditLog, RateLimiter rateLimiter,
                ClientIpResolver clientIpResolver, Clock clock) {
            return new EncodedPathRejections(auditLog, rateLimiter, clientIpResolver, clock);
        }

        /**
         * 인증 영역이 구현을 등록하기 전의 기본값: 모든 권한 판정을 거부한다.
         */
        @Bean
        @ConditionalOnMissingBean
        AdminPermissionEvaluator adminPermissionEvaluator() {
            return AdminPermissionEvaluator.denyAll();
        }

        /**
         * Spring Boot가 기본 사용자와 임시 비밀번호를 만들지 않게 한다. 이 앱은 비밀번호 로그인을 쓰지 않는다(패스키).
         */
        @Bean
        @ConditionalOnMissingBean
        AuthenticationManager authenticationManager() {
            return authentication -> {
                throw new ProviderNotFoundException("비밀번호 인증은 쓰지 않습니다");
            };
        }

        /**
         * 상태 확인 주소는 로그인 없이 부른다. API 영역 밖이라 경로 규칙에 걸리지 않지만, 로그인 없이 열린 주소를 한 목록에서 볼 수 있게 등록해 둔다.
         */
        @Bean
        PublicEndpointProvider corePublicEndpoints() {
            return () -> List.of(PublicEndpoint.get(HealthController.PATH, null));
        }

        /**
         * 사이트가 {@link PublicWrite}로 연 주소. 시작 검사가 채운다.
         */
        @Bean
        PublicWriteEndpoints publicWriteEndpoints(PublicEndpointRegistry registry) {
            return new PublicWriteEndpoints(registry);
        }

        /**
         * {@link PublicWrite} 처리기를 감싼다. 트랜잭션보다 바깥이라 트랜잭션이 끝날 때의 쓰기도 막는다.
         */
        @Bean
        @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
        static Advisor publicWriteAdvisor() {
            DefaultPointcutAdvisor advisor = new DefaultPointcutAdvisor(
                    new AnnotationMatchingPointcut(null, PublicWrite.class, true), new PublicWriteAdvice());
            advisor.setOrder(Ordered.HIGHEST_PRECEDENCE);
            return advisor;
        }

        /**
         * 따로 세는 서버 호출자. 비밀 값이 짧거나 겹치거나 한도가 없으면 여기서 시작을 막는다.
         */
        @Bean
        ApiCallers apiCallers(KaslProperties properties, Clock clock) {
            KaslProperties.RateLimit rateLimit = properties.security()
                    .rateLimit();
            return new ApiCallers(rateLimit.callers(), rateLimit.searchLimit(), clock);
        }

        /**
         * 다른 출처에 허용하는 공개 조회 API. 설정이 틀리면 여기서 시작을 막는다.
         */
        @Bean
        PublicApiCors publicApiCors(KaslProperties properties,
                ObjectProvider<RequestMappingHandlerMapping> handlerMappings) {
            KaslProperties.Cors cors = properties.security()
                    .cors();
            return new PublicApiCors(cors.allowedOrigins(), cors.paths(),
                    properties.environment() == KaslEnvironment.PRODUCTION, handlerMappings);
        }

        /**
         * 등록한 서버 호출자의 비밀 값은 운영 환경에서 꼭 있어야 한다: 없으면 그 서버의 호출이 조용히 IP 하나의 한도로 세어진다.
         */
        @Bean
        RequiredSecretProvider apiCallerRequiredSecrets(KaslProperties properties) {
            return () -> properties.security()
                    .rateLimit()
                    .callers()
                    .keySet()
                    .stream()
                    .map(name -> new RequiredSecret(ApiCallers.PROPERTY + "." + name + ".secret",
                            "공개 API를 호출하는 서버(" + name + ")의 비밀 값"))
                    .toList();
        }

        /**
         * 코어의 필터 체인. 규칙은 {@link ApiPathRuleFilter}를 본다.
         */
        @Bean
        SecurityFilterChain kaslSecurityFilterChain(HttpSecurity http, KaslProperties properties,
                PublicEndpointRegistry registry, ObjectProvider<MemberApiAccess> memberApiAccess,
                ObjectProvider<KaslHttpSecurityCustomizer> customizers, SessionCsrfTokenRepository csrfTokenRepository,
                SecurityHeaderWriter headerWriter, ProblemSecurityHandlers handlers, ProblemResponseWriter problems,
                RateLimiter rateLimiter, ClientIpResolver clientIpResolver,
                EncodedPathRejections encodedPathRejections, PublicWriteEndpoints publicWrites, PublicApiCors cors,
                ApiCallers apiCallers) throws Exception {
            MemberApiAccess member = memberApiAccess.getIfAvailable();
            PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
            RequestMatcher publicEndpoint = request -> registry.find(request)
                    .isPresent();
            http.authorizeHttpRequests(authorize -> {
                authorize.requestMatchers(publicEndpoint)
                        .permitAll();
                authorize.requestMatchers(paths.matcher("/api/admin/**"))
                        .authenticated();
                if (member == null) {
                    authorize.requestMatchers(paths.matcher("/api/member/**"))
                            .denyAll();
                } else {
                    authorize.requestMatchers(paths.matcher("/api/member/**"))
                            .access(member.authorizationManager());
                }
                authorize
                        .requestMatchers(paths.matcher(HttpMethod.GET, "/api/public/**"),
                                paths.matcher(HttpMethod.HEAD, "/api/public/**"))
                        .permitAll();
                // 필터가 먼저 404·405로 답하지만, 필터가 빠져도 열리지 않게 인가 규칙도 닫아 둔다.
                authorize.requestMatchers(paths.matcher("/api/**"))
                        .denyAll();
                authorize.anyRequest()
                        .permitAll();
            });
            http.csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository)
                    .csrfTokenRequestHandler(new HeaderCsrfTokenRequestHandler())
                    .requireCsrfProtectionMatcher(request -> !SAFE_METHODS.contains(request.getMethod())
                            && registry.find(request)
                                    .map(PublicEndpoint::csrf)
                                    .orElse(true)));
            http.exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(handlers)
                    .accessDeniedHandler(handlers));
            http.headers(headers -> headers.defaultsDisabled()
                    .addHeaderWriter(headerWriter));
            // 폼 로그인, HTTP Basic, 기본 로그아웃 주소, 로그인 뒤 돌아갈 주소 저장은 쓰지 않는다.
            http.formLogin(AbstractHttpConfigurer::disable);
            http.httpBasic(AbstractHttpConfigurer::disable);
            http.logout(AbstractHttpConfigurer::disable);
            http.requestCache(AbstractHttpConfigurer::disable);

            ApiPathRuleFilter pathRuleFilter = new ApiPathRuleFilter(registry, member != null, problems,
                    encodedPathRejections);
            http.addFilterBefore(pathRuleFilter, CsrfFilter.class);
            // 셋 다 CSRF 검사 앞의 같은 자리에 추가한 순서대로 둔다. addFilterAfter를 이어서 사용하면 순서가 하나씩 밀려, 횟수 제한이 CSRF 검사
            // 뒤로 가고 CSRF에서 거부한 로그인 시도를 집계하지 못한다
            http.addFilterBefore(new PublicApiCorsFilter(cors), CsrfFilter.class);
            KaslProperties.RateLimit rateLimit = properties.security()
                    .rateLimit();
            if (rateLimit.enabled()) {
                http.addFilterBefore(new RateLimitFilter(registry, rateLimiter, clientIpResolver,
                        RateLimitPolicy.of("public-api", rateLimit.publicApiLimit(), rateLimit.publicApiWindow()),
                        searchPolicy(rateLimit), apiCallers, problems),
                        CsrfFilter.class);
            } else if (properties.environment() == KaslEnvironment.PRODUCTION) {
                throw new IllegalStateException("운영 환경에서는 kasl.security.rate-limit.enabled를 비활성화할 수 없습니다");
            }
            http.addFilterAfter(new PublicWriteFilter(publicWrites, rateLimit.enabled() ? rateLimiter : null,
                    clientIpResolver, problems), AuthorizationFilter.class);
            for (KaslHttpSecurityCustomizer customizer : customizers.orderedStream()
                    .toList()) {
                requireCorePackage(customizer);
                customizer.customize(http);
            }
            return http.build();
        }

        @Bean
        PermissionInterceptor permissionInterceptor(AdminPermissionEvaluator evaluator) {
            return new PermissionInterceptor(evaluator);
        }

        @Bean
        WebMvcConfigurer kaslSecurityWebMvcConfigurer(PermissionInterceptor interceptor) {
            return new WebMvcConfigurer() {

                @Override
                public void addInterceptors(InterceptorRegistry registry) {
                    // 본문으로 온 값의 U+0000은 API가 아닌 처리기 앞에서도 본다
                    registry.addInterceptor(new NulRejectingInterceptor());
                    registry.addInterceptor(interceptor)
                            .addPathPatterns("/api/**");
                }
            };
        }

        /**
         * 필터 체인이 하나뿐인지, 모든 관리자 API에 권한 선언이 있는지, 권한 선언의 메뉴 키가 등록된 메뉴인지 시작할 때 확인한다.
         */
        @Bean
        SecurityStartupValidator securityStartupValidator(ObjectProvider<SecurityFilterChain> filterChains,
                ObjectProvider<WebSecurityCustomizer> webSecurityCustomizers,
                ObjectProvider<RequestMappingHandlerMapping> handlerMappings, PublicEndpointRegistry registry,
                PublicWriteEndpoints publicWrites, InboundEndpoints inboundCalls, ObjectProvider<AdminMenus> menus) {
            return new SecurityStartupValidator(filterChains, webSecurityCustomizers, handlerMappings, registry,
                    publicWrites, inboundCalls, () -> {
                        AdminMenus found = menus.getIfAvailable();
                        return found == null ? null : found.actionsByKey();
                    });
        }

        private static void requireCorePackage(KaslHttpSecurityCustomizer customizer) {
            String packageName = customizer.getClass()
                    .getPackageName();
            if (!packageName.equals(PublicEndpointRegistry.ALLOWED_PACKAGE)
                    && !packageName.startsWith(PublicEndpointRegistry.ALLOWED_PACKAGE + ".")) {
                throw new IllegalStateException("필터 체인은 코어와 선택 모듈만 변경할 수 있습니다. 사이트 코드가 등록했습니다: " + customizer.getClass()
                        .getName());
            }
        }
    }
}
