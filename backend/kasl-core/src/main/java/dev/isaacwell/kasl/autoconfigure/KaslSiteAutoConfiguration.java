package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.retention.RetentionSchedule;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.settings.internal.SettingController;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.web.Redirects;
import dev.isaacwell.kasl.web.ReservedNameSource;
import dev.isaacwell.kasl.web.ReservedNames;
import dev.isaacwell.kasl.web.internal.AiCrawlerController;
import dev.isaacwell.kasl.web.internal.AiCrawlerSync;
import dev.isaacwell.kasl.web.internal.LivePaths;
import dev.isaacwell.kasl.web.internal.RedirectAdminController;
import dev.isaacwell.kasl.web.internal.RedirectRepository;
import dev.isaacwell.kasl.web.internal.SiteReviewAlertType;
import java.net.URI;
import java.time.Clock;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 사이트 설정과 주소 관리의 자동 구성: 사이트 설정 API, AI 크롤러 설정의 앞단 반영 대기, 옛 주소 리다이렉트.
 *
 * <p>
 * 서비스는 DB가 있는 모든 모드에서 만든다: 서버 명령이 설정을 바꿔도 운영 알림이 나가고, 선택 모듈의 서비스가 {@link Redirects}를 주입받는다. API는 웹 서버가 뜨는 앱 모드에서만 등록한다.
 */
@AutoConfiguration(after = {KaslI18nAutoConfiguration.class, KaslAuditAutoConfiguration.class,
        KaslSettingsAutoConfiguration.class, KaslMailAutoConfiguration.class,
        KaslAuthAutoConfiguration.class}, before = {KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({Settings.class, AuditLog.class, OpsAlerts.class})
public class KaslSiteAutoConfiguration {

    /** 관리자 메뉴 "옛 주소 리다이렉트"의 순서. */
    static final int REDIRECT_MENU_ORDER = 800;

    /** 점검 알림의 순서: 코어의 정기 점검과 시스템 상태 알림 뒤에 둔다. */
    private static final int AI_CRAWLER_ALERT_ORDER = 1000;

    /**
     * AI 크롤러 설정의 변경을 듣고 운영자에게 알린다. 설정 저장소에 변경 알림을 여기서 건다.
     */
    @Bean
    AiCrawlerSync aiCrawlerSync(Settings settings, OpsAlerts opsAlerts, AuditLog auditLog, KaslProperties properties,
            Clock clock) {
        KaslProperties.Seo seo = properties.seo();
        AiCrawlerSync sync = new AiCrawlerSync(settings, opsAlerts, auditLog, clock, seo.aiCrawlersEdgeSync());
        settings.addChangeListener(sync::onSettingChanged);
        return sync;
    }

    @Bean
    @Order(AI_CRAWLER_ALERT_ORDER)
    ReviewAlertProvider aiCrawlerReviewAlertProvider(AiCrawlerSync sync) {
        return ReviewAlertProvider.of(SiteReviewAlertType.class, sync::alerts);
    }

    /** 닉네임으로 쓸 수 없는 낱말. 회원과 비회원 댓글이 함께 쓰고 사이트 기능도 주입받는다. */
    @Bean
    ReservedNames reservedNames(Settings settings, KaslLocales locales, KaslProperties properties,
            ObjectProvider<ReservedNameSource> sources) {
        URI baseUrl = properties.site()
                .baseUrl();
        String host = baseUrl == null || baseUrl.getHost() == null ? "" : baseUrl.getHost();
        return new ReservedNames(settings, locales, host, sources.orderedStream()
                .toList());
    }

    @Bean
    RedirectRepository redirectRepository(JdbcClient jdbcClient) {
        return new RedirectRepository(jdbcClient);
    }

    @Bean
    Redirects redirects(RedirectRepository repository, AuditLog auditLog, AuditContextProvider contextProvider,
            KaslLocales locales, KaslProperties properties, ObjectProvider<LivePaths> livePaths, Clock clock) {
        return new Redirects(repository, auditLog, contextProvider, locales,
                KaslPagesAutoConfiguration.adminPath(properties),
                () -> livePaths.getIfAvailable(() -> LivePaths.UNKNOWN), clock);
    }

    /**
     * 옛 주소 리다이렉트의 메뉴. 사이트의 주소 구조를 바꾸는 일이라 설정 분류에 둔다(기본 역할 "콘텐츠 담당자"에 들어가지 않는다).
     */
    @Bean
    AdminMenu redirectMenu() {
        return AdminMenu
                .core(Redirects.MENU, "kasl.redirect.menu", AdminMenuGroup.SETTINGS, PermissionAction.VIEW,
                        PermissionAction.CREATE, PermissionAction.DELETE)
                .withOrder(REDIRECT_MENU_ORDER);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        SettingController settingController(Settings settings, AdminPermissionEvaluator evaluator,
                KaslLocales locales, MessageSource messages, ObjectProvider<RetentionSchedule> schedules) {
            Set<String> retentionKeys = schedules.stream()
                    .map(schedule -> schedule.keep()
                            .days())
                    .filter(Objects::nonNull)
                    .map(SettingKey::name)
                    .collect(Collectors.toSet());
            return new SettingController(settings, evaluator, locales, messages, retentionKeys);
        }

        @Bean
        AiCrawlerController aiCrawlerController(AiCrawlerSync sync) {
            return new AiCrawlerController(sync);
        }

        @Bean
        RedirectAdminController redirectAdminController(Redirects redirects) {
            return new RedirectAdminController(redirects);
        }
    }
}
