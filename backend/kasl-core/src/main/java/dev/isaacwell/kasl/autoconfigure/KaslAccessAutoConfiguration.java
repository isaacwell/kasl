package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.access.internal.AccessRuleController;
import dev.isaacwell.kasl.access.internal.AccessSettings;
import dev.isaacwell.kasl.access.internal.AllowIpOpsCommand;
import dev.isaacwell.kasl.access.internal.AllowOnlyAlerts;
import dev.isaacwell.kasl.access.internal.ClearIpRulesOpsCommand;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpAccessFilter;
import dev.isaacwell.kasl.access.internal.IpAccessRuleRepository;
import dev.isaacwell.kasl.access.internal.IpBlockReplayHandlers;
import dev.isaacwell.kasl.access.internal.KrIpListAlerts;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.access.internal.ListIpRulesOpsCommand;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.KaslHttpSecurityCustomizer;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.internal.ApiPathRuleFilter;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.internal.HealthController;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * IP 접근 제어의 자동 구성: 규칙과 판정, 국내 IP 목록, 다시 적용 처리기, 서버 명령, 필터와 관리 API.
 *
 * <p>
 * 규칙 서비스와 서버 명령({@code list-ip-rules}, {@code allow-ip}, {@code clear-ip-rules}), 다시 적용 처리기는 DB가 있는 모든 모드에서 켜진다. 필터와 관리
 * API는 웹 서버가 뜨는 앱 모드에서만 켜진다. 필터는 {@link KaslHttpSecurityCustomizer}로 코어의 필터 체인에 끼운다.
 */
@AutoConfiguration(after = {KaslSettingsAutoConfiguration.class, KaslAuditAutoConfiguration.class,
        KaslReplayAutoConfiguration.class, KaslRateLimitAutoConfiguration.class, KaslMailAutoConfiguration.class,
        KaslAuthAutoConfiguration.class, KaslWebAutoConfiguration.class,
        KaslStatusAutoConfiguration.class}, before = {KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({Settings.class, AuditLog.class, ReplayLog.class, RateLimiter.class, MailOutbox.class})
class KaslAccessAutoConfiguration {

    /**
     * "관리자 접속은 국내 IP만" 설정 키.
     */
    @Bean
    SettingDefinitions kaslAccessSettingDefinitions() {
        return AccessSettings::all;
    }

    /**
     * 국내 IP 목록. 운영 환경에서 파일 경로 설정이 없으면 여기서 시작을 막는다: 설정을 빠뜨린 채 뜨면 "관리자 접속은 국내 IP만"이 적용되지 않는 것을 아무도 모른다. 파일은 없어도 된다(서버의 첫
     * 갱신 전).
     */
    @Bean
    KrIpRanges krIpRanges(KaslProperties properties, Clock clock) {
        Path file = properties.access()
                .krIpRangesFile();
        if (file == null && properties.environment() == KaslEnvironment.PRODUCTION) {
            throw new IllegalStateException("kasl.access.kr-ip-ranges-file이 없습니다. 운영 환경에서는 꼭 있어야 합니다"
                    + "(서버 작업이 갱신하는 국내 IP 대역 목록 파일의 앱에서 본 경로. 개발 PC와 테스트는 kasl.environment=development로 두세요, "
                    + KaslFilesAutoConfiguration.ENVIRONMENT_DOC + ")");
        }
        return new KrIpRanges(file, clock);
    }

    @Bean
    IpAccessRuleRepository ipAccessRuleRepository(JdbcClient jdbcClient) {
        return new IpAccessRuleRepository(jdbcClient);
    }

    @Bean
    IpAccess ipAccess(IpAccessRuleRepository repository, KrIpRanges krIpRanges, Settings settings, AuditLog auditLog,
            AuditContextProvider contextProvider, ReplayLog replayLog, RateLimiter rateLimiter, Clock clock) {
        return new IpAccess(repository, krIpRanges, settings, auditLog, contextProvider, replayLog, rateLimiter,
                clock);
    }

    /**
     * 처리방침 사실: "관리자 접속은 국내 IP만" 설정과 관리자 화면의 전용 허용 규칙이 있는지. 내부 관리계획 6호의 지금 설정으로 미리 채우고, 바뀌면 시행 중인 계획에 "갱신 필요"가 뜬다.
     */
    @Bean
    PolicyFactProvider accessPolicyFacts(IpAccess ipAccess) {
        return () -> List.of(PolicyFact.of(PolicyImports.FACT_ADMIN_DOMESTIC_ONLY, Boolean.toString(ipAccess
                .domesticOnly())), PolicyFact.of(PolicyImports.FACT_ADMIN_ALLOW_ONLY, Boolean.toString(
                        ipAccess
                                .adminAllowOnly())));
    }

    @Bean
    KrIpListAlerts krIpListAlerts(KrIpRanges krIpRanges, IpAccess ipAccess, HostJobStatusReader statusReader,
            OpsAlerts opsAlerts, AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        return new KrIpListAlerts(krIpRanges, ipAccess, statusReader, opsAlerts, auditLog, transactionManager, clock);
    }

    /** 관리자 화면의 전용 허용이 만료로 풀리는 것을 알린다. */
    @Bean
    AllowOnlyAlerts allowOnlyAlerts(IpAccess ipAccess, OpsAlerts opsAlerts, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new AllowOnlyAlerts(ipAccess, opsAlerts, auditLog, transactionManager, clock);
    }

    @Bean
    ReplayHandler ipBlockAddReplayHandler(IpAccess ipAccess) {
        return IpBlockReplayHandlers.add(ipAccess);
    }

    @Bean
    ReplayHandler ipBlockRemoveReplayHandler(IpAccess ipAccess) {
        return IpBlockReplayHandlers.remove(ipAccess);
    }

    @Bean
    ListIpRulesOpsCommand listIpRulesOpsCommand(IpAccess ipAccess, KrIpRanges krIpRanges, Clock clock) {
        return new ListIpRulesOpsCommand(ipAccess, krIpRanges, clock);
    }

    @Bean
    AllowIpOpsCommand allowIpOpsCommand(IpAccess ipAccess, Clock clock) {
        return new AllowIpOpsCommand(ipAccess, clock);
    }

    @Bean
    ClearIpRulesOpsCommand clearIpRulesOpsCommand(IpAccess ipAccess) {
        return new ClearIpRulesOpsCommand(ipAccess);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 구성: 필터와 관리 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        AccessRuleController accessRuleController(IpAccess ipAccess, KrIpRanges krIpRanges,
                HostJobStatusReader statusReader, ClientIpResolver clientIpResolver, Clock clock) {
            return new AccessRuleController(ipAccess, krIpRanges, statusReader, clientIpResolver, clock);
        }

        /**
         * IP 접근 제어 필터를 경로 규칙과 횟수 제한보다 앞에 끼운다. 막힌 IP의 요청은 횟수를 세지도 않고 어떤 API가 있는지도 알 수 없다.
         */
        @Bean
        KaslHttpSecurityCustomizer ipAccessHttpSecurityCustomizer(IpAccess ipAccess, ClientIpResolver clientIpResolver,
                ProblemResponseWriter problems, KaslProperties properties) {
            IpAccessFilter filter = new IpAccessFilter(ipAccess, clientIpResolver, problems,
                    KaslPagesAutoConfiguration.adminPath(properties), HealthController.PATH);
            return http -> http.addFilterBefore(filter, ApiPathRuleFilter.class);
        }
    }
}
