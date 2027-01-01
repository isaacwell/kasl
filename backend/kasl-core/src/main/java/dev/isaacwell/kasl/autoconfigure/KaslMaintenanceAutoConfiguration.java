package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.auth.internal.AuthSettings;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.maintenance.internal.IssuePreviewLinkOpsCommand;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceNoticeController;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceNoticeLayoutData;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceScheduleController;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceScheduleRepository;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceSchedules;
import dev.isaacwell.kasl.maintenance.internal.MaintenanceState;
import dev.isaacwell.kasl.maintenance.internal.PreviewAccessFilter;
import dev.isaacwell.kasl.maintenance.internal.PreviewLinkController;
import dev.isaacwell.kasl.maintenance.internal.PreviewLinks;
import dev.isaacwell.kasl.maintenance.internal.RevokePreviewLinksOpsCommand;
import dev.isaacwell.kasl.security.KaslHttpSecurityCustomizer;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.internal.ApiPathRuleFilter;
import dev.isaacwell.kasl.status.internal.HealthController;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 점검 모드와 점검 중 확인 링크({@code docs/environment/roles/maintenance.md}), 시스템 점검 예정 안내의 자동 구성.
 *
 * <p>
 * 확인 링크 서비스와 서버 명령({@code issue-preview-link}, {@code revoke-preview-links})은 DB가 있는 모든 모드에서 켜진다. 필터와 화면·API는 웹 서버가 뜨는
 * 앱 모드에서만 켜진다. 운영 환경의 웹 앱은 점검 표시 파일의 경로({@code kasl.maintenance.marker})가 없으면 시작하지 않는다: 없으면 앱이 점검 중인지 몰라 확인 쿠키를 가를 수
 * 없다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslAuthAutoConfiguration.class,
        KaslWebAutoConfiguration.class, KaslRateLimitAutoConfiguration.class}, before = {
                KaslSecurityAutoConfiguration.class, KaslOpsAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, AuthSettings.class})
class KaslMaintenanceAutoConfiguration {

    /** 확인 링크 API의 IP별 횟수 제한: 10분에 20회. */
    static final RateLimitPolicy PREVIEW_POLICY = RateLimitPolicy.of("maintenance-preview", 20, Duration.ofMinutes(10));

    @Bean
    MaintenanceState maintenanceState(KaslProperties properties) {
        return new MaintenanceState(properties.maintenance()
                .marker());
    }

    @Bean
    PreviewLinks previewLinks(JdbcClient jdbcClient, TransactionTemplate transaction, AuditLog auditLog,
            MaintenanceState state, AuthSettings authSettings, Clock clock) {
        return new PreviewLinks(jdbcClient, transaction, auditLog, state, authSettings.baseUrl(), clock);
    }

    @Bean
    MaintenanceSchedules maintenanceSchedules(JdbcClient jdbcClient, AuditLog auditLog,
            AuditContextProvider contextProvider, KaslLocales locales, KaslProperties properties, Clock clock) {
        return new MaintenanceSchedules(new MaintenanceScheduleRepository(jdbcClient), auditLog, contextProvider,
                locales, properties.maintenance()
                        .noticeLeadTime(),
                clock);
    }

    @Bean
    IssuePreviewLinkOpsCommand issuePreviewLinkOpsCommand(PreviewLinks links) {
        return new IssuePreviewLinkOpsCommand(links);
    }

    @Bean
    RevokePreviewLinksOpsCommand revokePreviewLinksOpsCommand(PreviewLinks links) {
        return new RevokePreviewLinksOpsCommand(links);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 구성: 필터, 화면과 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        private static boolean secureCookies(KaslProperties properties) {
            Boolean configured = properties.security()
                    .secureCookies();
            return configured == null ? properties.environment() == KaslEnvironment.PRODUCTION : configured;
        }

        private static String cookieName(KaslProperties properties) {
            return secureCookies(properties) ? PreviewAccessFilter.SECURE_COOKIE : PreviewAccessFilter.PLAIN_COOKIE;
        }

        @Bean
        MaintenanceScheduleController maintenanceScheduleController(MaintenanceSchedules schedules) {
            return new MaintenanceScheduleController(schedules);
        }

        @Bean
        MaintenanceNoticeController maintenanceNoticeController(MaintenanceSchedules schedules) {
            return new MaintenanceNoticeController(schedules);
        }

        /** 시스템 점검 예정 안내를 모든 공개 페이지의 첫 HTML에 싣는다. */
        @Bean
        MaintenanceNoticeLayoutData maintenanceNoticeLayoutData(MaintenanceNoticeController controller) {
            return new MaintenanceNoticeLayoutData(controller);
        }

        @Bean
        PreviewLinkController previewLinkController(PreviewLinks links, KaslProperties properties,
                AuthSettings authSettings, MessageSource messageSource, KaslLocales locales, Clock clock) {
            URI base = URI.create(authSettings.baseUrl());
            String origin = base.getScheme() + "://" + base.getRawAuthority();
            return new PreviewLinkController(links, cookieName(properties), secureCookies(properties), origin,
                    messageSource, locales, clock);
        }

        /**
         * 점검 중 확인의 필터를 IP 접근 제어와 같은 자리(경로 규칙 앞)에 끼운다. 이 필터는 점검 모드만 가르므로 IP 접근 제어·횟수 제한과의 앞뒤는 결과를 바꾸지 않는다.
         */
        @Bean
        KaslHttpSecurityCustomizer previewAccessHttpSecurityCustomizer(MaintenanceState state, PreviewLinks links,
                KaslProperties properties, ProblemResponseWriter problems, MessageSource messageSource,
                KaslLocales locales) {
            if (!state.configured() && properties.environment() == KaslEnvironment.PRODUCTION) {
                throw new IllegalStateException("kasl.maintenance.marker가 없습니다. 운영 환경에서는 점검 표시 파일의 경로를 지정해야 합니다"
                        + "(앞단 프록시와 함께 보는 파일의 앱에서 본 경로. 개발 PC와 테스트는 kasl.environment=development로 두세요, "
                        + KaslFilesAutoConfiguration.ENVIRONMENT_DOC + ")");
            }
            PreviewAccessFilter filter = new PreviewAccessFilter(state, links, cookieName(properties),
                    HealthController.PATH, problems, messageSource, locales);
            return http -> http.addFilterBefore(filter, ApiPathRuleFilter.class);
        }

        /**
         * 확인 링크의 토큰을 쿠키로 바꾸는 API. 점검 중에는 CSRF 토큰을 받을 길이 없어 CSRF 검사의 예외로 둔다(컨트롤러가 JSON 본문과 출처를 본다).
         */
        @Bean
        PublicEndpointProvider maintenancePreviewPublicEndpoints() {
            return () -> List.of(new PublicEndpoint(HttpMethod.POST, PreviewLinks.API_PATH, false, PREVIEW_POLICY));
        }
    }
}
