package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorProvider;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuProvider;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.auth.PasskeyRelyingParty;
import dev.isaacwell.kasl.auth.internal.AdminAccountController;
import dev.isaacwell.kasl.auth.internal.AdminAuthController;
import dev.isaacwell.kasl.auth.internal.AdminAuthentication;
import dev.isaacwell.kasl.auth.internal.AdminBootstrap;
import dev.isaacwell.kasl.auth.internal.AdminCredentialRepository;
import dev.isaacwell.kasl.auth.internal.AdminDashboardController;
import dev.isaacwell.kasl.auth.internal.AdminDeviceController;
import dev.isaacwell.kasl.auth.internal.AdminLoginIps;
import dev.isaacwell.kasl.auth.internal.AdminLoginSessions;
import dev.isaacwell.kasl.auth.internal.AdminMails;
import dev.isaacwell.kasl.auth.internal.AdminMeController;
import dev.isaacwell.kasl.auth.internal.AdminMenuLabels;
import dev.isaacwell.kasl.auth.internal.AdminPasskeys;
import dev.isaacwell.kasl.auth.internal.AdminRecovery;
import dev.isaacwell.kasl.auth.internal.AdminRecoveryCodes;
import dev.isaacwell.kasl.auth.internal.AdminRecoveryController;
import dev.isaacwell.kasl.auth.internal.AdminRoleController;
import dev.isaacwell.kasl.auth.internal.AdminRolePermissionRepository;
import dev.isaacwell.kasl.auth.internal.AdminRoleRepository;
import dev.isaacwell.kasl.auth.internal.AdminSelfService;
import dev.isaacwell.kasl.auth.internal.AdminSessionViews;
import dev.isaacwell.kasl.auth.internal.AdminSessions;
import dev.isaacwell.kasl.auth.internal.AdminSetupController;
import dev.isaacwell.kasl.auth.internal.AdminTokenRepository;
import dev.isaacwell.kasl.auth.internal.AdminTokens;
import dev.isaacwell.kasl.auth.internal.AdminUserRepository;
import dev.isaacwell.kasl.auth.internal.AuthReplayHandlers;
import dev.isaacwell.kasl.auth.internal.AuthSettings;
import dev.isaacwell.kasl.auth.internal.AuthSupport;
import dev.isaacwell.kasl.auth.internal.CurrentAdminArgumentResolver;
import dev.isaacwell.kasl.auth.internal.CurrentAdmins;
import dev.isaacwell.kasl.auth.internal.IssueResetLinkOpsCommand;
import dev.isaacwell.kasl.auth.internal.LoginGuard;
import dev.isaacwell.kasl.auth.internal.PasskeyCeremonies;
import dev.isaacwell.kasl.auth.internal.PasskeyChallenges;
import dev.isaacwell.kasl.auth.internal.PasskeyVerifier;
import dev.isaacwell.kasl.auth.internal.PersonalDataAccessAdvice;
import dev.isaacwell.kasl.auth.internal.PersonalDataApiValidator;
import dev.isaacwell.kasl.auth.internal.PersonalDataExportInterceptor;
import dev.isaacwell.kasl.auth.internal.SessionActivityFilter;
import dev.isaacwell.kasl.auth.internal.SessionAdminPermissionEvaluator;
import dev.isaacwell.kasl.auth.internal.SuperAdminFeature;
import dev.isaacwell.kasl.auth.internal.SuperAdminOnlyMenus;
import dev.isaacwell.kasl.auth.internal.WebAuthn4jPasskeyVerifier;
import dev.isaacwell.kasl.compliance.ComplianceCheck;
import dev.isaacwell.kasl.compliance.ComplianceCheckProvider;
import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.core.internal.CurrentActorIdProvider;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.release.internal.ReleaseInfo;
import dev.isaacwell.kasl.release.internal.SoftwareInventory;
import dev.isaacwell.kasl.release.internal.SystemInfoController;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.internal.ReplayReview;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.Argon2Hashing;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.CsrfTokenIssuer;
import dev.isaacwell.kasl.security.KaslHttpSecurityCustomizer;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.ServerKeys;
import jakarta.persistence.EntityManagerFactory;
import dev.isaacwell.kasl.autoconfigure.internal.OnSellingSiteCondition;
import org.springframework.core.env.Environment;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import dev.isaacwell.kasl.i18n.TypeNameSource;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/**
 * 관리자 인증의 자동 구성: 계정·역할·권한, 패스키, 세션, 재인증.
 *
 * <p>
 * 계정과 역할의 서비스, 세션 종료 도구, 다시 적용 처리기, 서버 명령 {@code issue-reset-link}, 첫 관리자 만들기는 DB가 있는 모든 모드에서 켜진다(서버 명령도 쓴다). 패스키 절차와
 * HTTP API, 세션 활동 필터, 권한 판정은 웹 서버가 뜨는 앱 모드에서만 켜진다. 필터 체인에는 {@link KaslHttpSecurityCustomizer}로 끼우고, 로그인 없이 부르는 API는
 * {@link PublicEndpointProvider}로 등록한다.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, KaslI18nAutoConfiguration.class,
        KaslWebAutoConfiguration.class, KaslAuditAutoConfiguration.class, KaslReplayAutoConfiguration.class,
        KaslRateLimitAutoConfiguration.class, KaslMailAutoConfiguration.class,
        HibernateJpaAutoConfiguration.class}, before = KaslSecurityAutoConfiguration.class)
@ConditionalOnBean({AuditLog.class, ReplayLog.class, RateLimiter.class, EntityManagerFactory.class,
        MailOutbox.class})
public class KaslAuthAutoConfiguration {

    /** 로그인 시작과 완료를 합쳐 IP 하나가 1분에 부를 수 있는 횟수. */
    static final RateLimitPolicy LOGIN_POLICY = RateLimitPolicy.of("admin-login", 60, Duration.ofMinutes(1));

    /** 링크로 설정하는 API를 IP 하나가 1분에 부를 수 있는 횟수. 토큰을 넣어 보는 시도를 늦춘다. */
    static final RateLimitPolicy SETUP_POLICY = RateLimitPolicy.of("admin-setup", 30, Duration.ofMinutes(1));

    /** 복구 API를 IP 하나가 1분에 부를 수 있는 횟수. 복구 코드 실패는 이와 별개로 아이디 + IP 단위로 센다. */
    static final RateLimitPolicy RECOVERY_POLICY = RateLimitPolicy.of("admin-recovery", 20, Duration.ofMinutes(1));

    /** 이메일 확인 API를 IP 하나가 1분에 부를 수 있는 횟수. */
    static final RateLimitPolicy EMAIL_VERIFY_POLICY = RateLimitPolicy.of("admin-email-verify", 30,
            Duration.ofMinutes(1));

    /** 로그인 잠금의 근거. 법령은 방향만 정하고 숫자는 KASL이 정했다. */
    private static final String LOGIN_LOCK_BASIS = "KASL 보안 기준(방향: R-SAFE 제5조 ⑥, 숫자는 KASL)";

    /** 세션 만료의 근거. 법령은 방향만 정하고 숫자는 KASL이 정했다. */
    private static final String SESSION_BASIS = "KASL 보안 기준(방향: R-SAFE 제6조 ④, 숫자는 KASL)";

    @Bean
    AuthSettings authSettings(KaslProperties properties) {
        return AuthSettings.from(properties);
    }

    /**
     * 인증 설정의 KASL 보안 기준 검사: 실패 허용 횟수, 잠금 시간, 비활동 만료, 최대 유지 시간. 법령은 방향만 정하고 숫자는 KASL이 정했다. 느슨하면 앱이 시작하지 않는다.
     */
    @Bean
    ComplianceCheckProvider authComplianceChecks(AuthSettings settings) {
        return () -> List.of(
                ComplianceCheck.atMost("kasl.auth.login-failure-limit", LOGIN_LOCK_BASIS, settings.loginFailureLimit(),
                        SecurityBaseline.LOGIN_FAILURE_LIMIT)
                        .securityBaseline(),
                ComplianceCheck.atLeast("kasl.auth.login-lock-duration", LOGIN_LOCK_BASIS, settings.loginLockDuration(),
                        SecurityBaseline.LOGIN_LOCK_DURATION)
                        .securityBaseline(),
                ComplianceCheck.atMost("kasl.auth.session-idle-timeout", SESSION_BASIS, settings.sessionIdleTimeout(),
                        SecurityBaseline.SESSION_IDLE_TIMEOUT)
                        .securityBaseline(),
                ComplianceCheck.atMost("kasl.auth.session-max-lifetime", SESSION_BASIS, settings.sessionMaxLifetime(),
                        SecurityBaseline.SESSION_MAX_LIFETIME)
                        .securityBaseline());
    }

    /**
     * 등록된 관리자 메뉴. 코어, 선택 모듈, 사이트 기능이 {@link AdminMenu} 빈으로 등록한 것을 모은다.
     */
    @Bean
    AdminMenus adminMenus(ObjectProvider<AdminMenu> menus, ObjectProvider<AdminMenuProvider> providers) {
        List<AdminMenu> all = new ArrayList<>(menus.orderedStream()
                .toList());
        Set<String> withheld = new HashSet<>();
        providers.orderedStream()
                .forEach(provider -> {
                    all.addAll(provider.adminMenus());
                    withheld.addAll(provider.withheldMenuKeys());
                });
        return new AdminMenus(all, withheld);
    }

    /**
     * 관리자 메뉴의 이름을 공용 도우미에 알린다. 감사 기록의 대상이 메뉴 키(목록 열람의 {@code reports} 등)일 때 이 이름이 보인다. 최고관리자 전용 메뉴(계정 관리의
     * {@code accounts} 등)도 함께 알린다. 다른 출처가 같은 키를 알면 그쪽이 먼저다.
     */
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    TypeNameSource adminMenuTypeNames(ObjectProvider<AdminMenus> menus) {
        return () -> {
            Map<String, String> keys = new LinkedHashMap<>();
            menus.getObject()
                    .all()
                    .forEach(menu -> keys.put(menu.key(), menu.labelKey()));
            // 파는 사이트에만 있는 화면도 넣는다. 판매를 그만둔 뒤에도 앞서 남은 기록에 이름이 보여야 한다
            for (SuperAdminFeature feature : SuperAdminFeature.values()) {
                keys.putIfAbsent(feature.key(), feature.labelKey());
            }
            // 메뉴 키가 아닌 이름으로 접속기록에 남는 최고관리자 화면(@PersonalDataMenu). 접속기록 점검의 표에 이름이 보이게 한다
            for (String screen : List.of("retention-hold", "audit-log")) {
                keys.putIfAbsent(screen, TypeNames.MESSAGE_PREFIX + screen);
            }
            return keys;
        };
    }

    @Bean
    AdminSessions adminSessions(JdbcClient jdbcClient) {
        return new AdminSessions(jdbcClient);
    }

    @Bean
    AdminTokens adminTokens(AdminTokenRepository repository, Clock clock) {
        return new AdminTokens(repository, clock);
    }

    @Bean
    AdminRoles adminRoles(AdminRoleRepository roles, AdminRolePermissionRepository permissions,
            AdminUserRepository users, AdminMenus menus, AdminSessions sessions, AuditLog auditLog,
            ReplayLog replayLog, JdbcClient jdbcClient, MessageSource messages) {
        return new AdminRoles(roles, permissions, users, menus, sessions, auditLog, replayLog,
                new SuperAdminOnlyMenus(jdbcClient), new AdminMenuLabels(messages));
    }

    @Bean
    AdminAccounts adminAccounts(AdminUserRepository users, AdminRoleRepository roles,
            AdminCredentialRepository credentials, AdminTokens tokens, AdminSessions sessions, AuditLog auditLog,
            ReplayLog replayLog, ApplicationEventPublisher events, Clock clock, AuthSettings settings,
            AdminRecoveryCodes recoveryCodes) {
        return new AdminAccounts(users, roles, credentials, tokens, sessions, auditLog, replayLog, events, clock,
                settings, recoveryCodes);
    }

    /** 복구 코드. */
    @Bean
    AdminRecoveryCodes adminRecoveryCodes(JdbcClient jdbcClient, AuditLog auditLog, ReplayLog replayLog,
            ApplicationEventPublisher events, Clock clock, ServerKeys keys) {
        return new AdminRecoveryCodes(jdbcClient, auditLog, replayLog, events, clock, AdminRecoveryCodes.sealer(keys));
    }

    /** 마스터 키를 변경해도 발급해 둔 복구 코드를 계속 쓴다. */
    @Bean
    RekeyTargetProvider recoveryCodeRekeyTargets(ServerKeys keys, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        RekeyTarget target = SealedColumn.of(AdminRecoveryCodes.sealer(keys),
                "kasl.rekey.target.recovery-code")
                .column("kasl.admin_recovery_code", "code_sealed")
                .contextColumns("admin_user_id", "batch_id")
                .context(row -> AdminRecoveryCodes.context(row.get("admin_user_id"), row.get("batch_id")))
                .build(jdbcClient, transactionManager);
        return () -> List.of(target);
    }

    /**
     * Argon2id 해시와 동시 계산 상한. 회원 비밀번호와 비회원 댓글 비밀번호가 같은 빈을 나눠 써 상한이 사이트 전체에 걸린다
     * ({@code kasl.security.password-hash-concurrency}).
     */
    @Bean
    Argon2Hashing argon2Hashing(KaslProperties properties) {
        return new Argon2Hashing(properties.security()
                .passwordHashConcurrency());
    }

    @Bean
    AdminLoginIps adminLoginIps(JdbcClient jdbcClient, Clock clock) {
        return new AdminLoginIps(jdbcClient, clock);
    }

    /**
     * 관리자 인증의 메일. 보안 알림 이벤트를 받아 알림 메일을 발송 대기에 넣는다. 서버 명령 모드에서도 켜진다({@code issue-reset-link}의 최고관리자 전체 알림).
     */
    @Bean
    AdminMails adminMails(MailComposer composer, MailOutbox outbox, AdminUserRepository users,
            AdminRoleRepository roles, AdminTokens tokens, AdminRecoveryCodes recoveryCodes, AdminLoginIps loginIps,
            ReplayLog replayLog, JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        return new AdminMails(composer, outbox, users, roles, tokens, recoveryCodes, loginIps, replayLog, jdbcClient,
                transactionManager);
    }

    @Bean
    AdminSelfService adminSelfService(AdminUserRepository users, AdminTokens tokens, AdminMails mails,
            AuditLog auditLog, Clock clock, AuthSettings settings) {
        return new AdminSelfService(users, tokens, mails, auditLog, clock, settings);
    }

    @Bean
    AdminPasskeys adminPasskeys(AdminCredentialRepository credentials, AdminSessions sessions, AuditLog auditLog,
            ReplayLog replayLog, ApplicationEventPublisher events, Clock clock) {
        return new AdminPasskeys(credentials, sessions, auditLog, replayLog, events, clock);
    }

    /**
     * 관리자가 없는 상태로 기동하면 첫 관리자와 기본 역할을 만든다. 흔한 이름이면 여기서 시작을 막는다. 앱 모드에서만 한다: 살펴보기만 하는 서버 명령과 조건 보고가 계정과 감사 기록을 만들지 않게 한다.
     */
    @Bean
    @ConditionalOnAppMode
    AdminBootstrap adminBootstrap(AdminUserRepository users, AdminRoleRepository roleRepository,
            AdminRolePermissionRepository permissions, AdminRoles roles, AdminMenus menus, AuditLog auditLog,
            PlatformTransactionManager transactionManager, KaslProperties properties) {
        return new AdminBootstrap(users, roleRepository, permissions, roles, menus, auditLog, transactionManager,
                properties.admin()
                        .bootstrapUsername(),
                properties.environment() == KaslEnvironment.PRODUCTION);
    }

    @Bean
    IssueResetLinkOpsCommand issueResetLinkOpsCommand(AdminAccounts accounts) {
        return new IssueResetLinkOpsCommand(accounts);
    }

    /**
     * 감사 기록의 행위자: 로그인한 관리자.
     */
    @Bean
    AuditActorProvider adminAuditActorProvider() {
        return () -> {
            AdminAuthentication authentication = AuthSupport.currentAuthentication();
            return authentication == null
                    ? null
                    : AuditActor.admin(authentication.adminUserId(), authentication.username());
        };
    }

    /**
     * 엔티티의 생성·수정자: 로그인한 관리자.
     */
    @Bean
    CurrentActorIdProvider adminCurrentActorIdProvider() {
        return AuthSupport::currentAdminId;
    }

    // ---- 다시 적용 처리기 ----

    @Bean
    AuthReplayHandlers authReplayHandlers(AdminUserRepository users, AdminRoleRepository roles,
            AdminRolePermissionRepository permissions, AdminCredentialRepository credentials, AdminTokens tokens,
            AdminSessions sessions, Clock clock, JdbcClient jdbcClient) {
        return new AuthReplayHandlers(users, roles, permissions, credentials, tokens, sessions, clock, jdbcClient);
    }

    @Bean
    ReplayReview superAdminReplayReview(AuthReplayHandlers handlers) {
        return handlers.superAdminReview();
    }

    @Bean
    ReplayHandler adminTokenRevokeReplayHandler(AuthReplayHandlers handlers) {
        return handlers.tokenRevoke();
    }

    @Bean
    ReplayHandler adminRecoveryCodeUseReplayHandler(AuthReplayHandlers handlers) {
        return handlers.recoveryCodeUse();
    }

    @Bean
    ReplayHandler adminRecoveryCodeRevokeReplayHandler(AuthReplayHandlers handlers) {
        return handlers.recoveryCodeRevoke();
    }

    @Bean
    ReplayHandler adminAccountSuspendReplayHandler(AuthReplayHandlers handlers) {
        return handlers.accountSuspend();
    }

    @Bean
    ReplayHandler adminAccountRoleChangeReplayHandler(AuthReplayHandlers handlers) {
        return handlers.accountRoleChange();
    }

    @Bean
    ReplayHandler adminAccountExpiryReplayHandler(AuthReplayHandlers handlers) {
        return handlers.accountExpiry();
    }

    @Bean
    ReplayHandler adminAccountResetReplayHandler(AuthReplayHandlers handlers) {
        return handlers.accountReset();
    }

    @Bean
    ReplayHandler adminRolePermissionRevokeReplayHandler(AuthReplayHandlers handlers) {
        return handlers.rolePermissionRevoke();
    }

    @Bean
    ReplayHandler adminCredentialDeleteReplayHandler(AuthReplayHandlers handlers) {
        return handlers.credentialDelete();
    }

    @Bean
    ReplayHandler adminCredentialSuspendReplayHandler(AuthReplayHandlers handlers) {
        return handlers.credentialSuspend();
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 구성: 패스키 절차, HTTP API, 세션 활동 필터, 권한 판정.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        /**
         * 패스키 응답의 검증. WebAuthn4J를 직접 쓴다.
         */
        @Bean
        @ConditionalOnMissingBean
        PasskeyVerifier passkeyVerifier(AuthSettings settings) {
            return new WebAuthn4jPasskeyVerifier(settings.rpId(), settings.origins());
        }

        /** 선택 모듈이 같은 검증기로 패스키를 쓰는 자리(회원의 선택 패스키). */
        @Bean
        PasskeyRelyingParty passkeyRelyingParty(PasskeyVerifier verifier, AuthSettings settings) {
            return new PasskeyRelyingParty(verifier, settings.rpId());
        }

        @Bean
        PasskeyChallenges passkeyChallenges(Clock clock) {
            return new PasskeyChallenges(clock);
        }

        @Bean
        LoginGuard loginGuard(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
                RateLimiter rateLimiter, ApplicationEventPublisher events, Clock clock, AuthSettings settings) {
            return new LoginGuard(jdbcClient, transactionManager, auditLog, rateLimiter, events, clock, settings);
        }

        @Bean
        PasskeyCeremonies passkeyCeremonies(PasskeyVerifier verifier, PasskeyChallenges challenges,
                AdminUserRepository users, AdminCredentialRepository credentials, AdminTokens tokens, LoginGuard guard,
                AuditLog auditLog, ClientIpResolver clientIpResolver, ApplicationEventPublisher events,
                PlatformTransactionManager transactionManager, Clock clock, AuthSettings settings,
                AdminRecoveryCodes recoveryCodes) {
            return new PasskeyCeremonies(verifier, challenges, users, credentials, tokens, guard, auditLog,
                    clientIpResolver, events, transactionManager, clock, settings, recoveryCodes);
        }

        @Bean
        AdminRecovery adminRecovery(AdminUserRepository users, AdminCredentialRepository credentials,
                AdminSessions sessions, AdminTokens tokens, AdminRecoveryCodes recoveryCodes,
                PasskeyCeremonies ceremonies, AdminMails mails, MailHealth mailHealth, RateLimiter rateLimiter,
                AuditLog auditLog, ReplayLog replayLog, ApplicationEventPublisher events,
                PlatformTransactionManager transactionManager, Clock clock, AuthSettings settings) {
            return new AdminRecovery(users, credentials, sessions, tokens, recoveryCodes, ceremonies, mails,
                    mailHealth, rateLimiter, auditLog, replayLog, events, transactionManager, clock, settings);
        }

        @Bean
        CurrentAdmins currentAdmins(AdminUserRepository users, AdminRoleRepository roles,
                AdminRolePermissionRepository permissions, AdminCredentialRepository credentials, AdminMenus menus,
                Clock clock) {
            return new CurrentAdmins(users, roles, permissions, credentials, menus, clock);
        }

        /**
         * 권한 판정. 코어의 기본 구현(모두 거부)을 대신한다.
         */
        @Bean
        AdminPermissionEvaluator adminPermissionEvaluator(CurrentAdmins currentAdmins, AuditLog auditLog,
                Clock clock) {
            return new SessionAdminPermissionEvaluator(currentAdmins, auditLog, clock);
        }

        /**
         * 인증 정보를 세션에 둔다.
         */
        @Bean
        @ConditionalOnMissingBean
        SecurityContextRepository securityContextRepository() {
            return new HttpSessionSecurityContextRepository();
        }

        @Bean
        AdminLoginSessions adminLoginSessions(SecurityContextRepository contextRepository,
                CsrfTokenIssuer csrfTokenIssuer, Clock clock) {
            return new AdminLoginSessions(contextRepository, csrfTokenIssuer, clock);
        }

        @Bean
        AdminSessionViews adminSessionViews(AdminMenus menus, AdminUserRepository users,
                AdminCredentialRepository credentials, MessageSource messages, Clock clock, AuthSettings settings,
                AdminRecoveryCodes recoveryCodes, Environment environment, ObjectProvider<TrashOperations> trash) {
            return new AdminSessionViews(menus, users, credentials, messages, clock, settings, recoveryCodes,
                    OnSellingSiteCondition.sells(environment), admin -> {
                        TrashOperations found = trash.getIfAvailable();
                        return found != null && found.usable(admin);
                    });
        }

        /**
         * 필터 체인에 인증 정보 저장소와 세션 활동 필터를 끼운다. 활동 필터는 인가 판정 바로 앞에 둔다: 만료된 세션은 권한 검사에 닿기 전에 401이 된다(로그인 없이 부르는 주소는 로그인하지 않은
         * 요청으로 이어진다).
         */
        @Bean
        KaslHttpSecurityCustomizer adminAuthHttpSecurityCustomizer(SecurityContextRepository contextRepository,
                CurrentAdmins currentAdmins, PublicEndpointRegistry publicEndpoints, ProblemResponseWriter problems,
                Clock clock, AuthSettings settings) {
            return http -> {
                http.securityContext(context -> context.securityContextRepository(contextRepository));
                http.addFilterBefore(new SessionActivityFilter(currentAdmins, publicEndpoints, problems, clock,
                        settings),
                        AuthorizationFilter.class);
            };
        }

        /**
         * 로그인 없이 부르는 인증 API. 모두 CSRF 검사와 IP별 횟수 제한을 받는다.
         */
        @Bean
        PublicEndpointProvider adminAuthPublicEndpoints() {
            return () -> List.of(
                    PublicEndpoint.of(HttpMethod.POST, AdminAuthController.LOGIN_OPTIONS_PATH, LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminAuthController.LOGIN_VERIFY_PATH, LOGIN_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminSetupController.OPTIONS_PATH, SETUP_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminSetupController.REGISTER_PATH, SETUP_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminDeviceController.OPTIONS_PATH, SETUP_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminDeviceController.REGISTER_PATH, SETUP_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminRecoveryController.REQUEST_PATH, RECOVERY_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminRecoveryController.CONFIRM_PATH, RECOVERY_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminRecoveryController.EXTEND_PATH, RECOVERY_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminRecoveryController.OPTIONS_PATH, RECOVERY_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminRecoveryController.REGISTER_PATH, RECOVERY_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, AdminRecoveryController.EMAIL_VERIFY_PATH,
                            EMAIL_VERIFY_POLICY));
        }

        @Bean
        AdminAuthController adminAuthController(PasskeyCeremonies ceremonies, AdminLoginSessions loginSessions,
                CurrentAdmins currentAdmins, AdminSessionViews views, AuditLog auditLog, Clock clock) {
            return new AdminAuthController(ceremonies, loginSessions, currentAdmins, views, auditLog, clock);
        }

        @Bean
        AdminSetupController adminSetupController(PasskeyCeremonies ceremonies, AdminMails mails,
                ClientIpResolver clientIpResolver, Clock clock) {
            return new AdminSetupController(ceremonies, mails, clientIpResolver, clock);
        }

        @Bean
        AdminDeviceController adminDeviceController(PasskeyCeremonies ceremonies) {
            return new AdminDeviceController(ceremonies);
        }

        @Bean
        AdminRecoveryController adminRecoveryController(AdminRecovery recovery, AdminSelfService selfService,
                ClientIpResolver clientIpResolver, AdminLoginSessions loginSessions, Clock clock) {
            return new AdminRecoveryController(recovery, selfService, clientIpResolver, loginSessions, clock);
        }

        @Bean
        AdminAccountController adminAccountController(AdminAccounts accounts, AdminSelfService selfService,
                AdminMails mails, ClientIpResolver clientIpResolver, PlatformTransactionManager transactionManager,
                Clock clock) {
            return new AdminAccountController(accounts, selfService, mails, clientIpResolver, transactionManager,
                    clock);
        }

        @Bean
        AdminRoleController adminRoleController(AdminRoles roles, AdminMenus menus, MessageSource messages,
                PlatformTransactionManager transactionManager) {
            return new AdminRoleController(roles, menus, new AdminMenuLabels(messages), transactionManager);
        }

        @Bean
        AdminDashboardController adminDashboardController(AdminRoles roles, MessageSource messages) {
            return new AdminDashboardController(roles, new AdminMenuLabels(messages));
        }

        @Bean
        SystemInfoController systemInfoController(SoftwareInventory inventory, ReleaseInfo release) {
            return new SystemInfoController(inventory, release);
        }

        @Bean
        AdminMeController adminMeController(AdminPasskeys passkeys, PasskeyCeremonies ceremonies,
                AdminSessions sessions, AdminLoginSessions loginSessions,
                PlatformTransactionManager transactionManager, AdminSelfService selfService,
                AdminRecoveryCodes recoveryCodes, AdminMails mails, ClientIpResolver clientIpResolver,
                RateLimiter rateLimiter, Clock clock) {
            return new AdminMeController(passkeys, ceremonies, sessions, loginSessions, transactionManager,
                    selfService, recoveryCodes, mails, clientIpResolver, rateLimiter, clock);
        }

        /**
         * 개인정보 처리 메뉴의 조회·내려받기 응답을 쓰기 직전에 열람 기록을 남긴다.
         */
        @Bean
        PersonalDataAccessAdvice personalDataAccessAdvice(AuditLog auditLog, AdminMenus menus) {
            return new PersonalDataAccessAdvice(auditLog, menus);
        }

        /**
         * 개인정보 처리 메뉴의 조회 API가 정보주체 참조를 내놓는 응답을 쓰는지 시작할 때 확인한다.
         */
        @Bean
        PersonalDataApiValidator personalDataApiValidator(
                ObjectProvider<RequestMappingHandlerMapping> handlerMappings, AdminMenus menus) {
            return new PersonalDataApiValidator(handlerMappings, menus);
        }

        /**
         * 컨트롤러가 {@code @CurrentAdmin AdminPrincipal}을 인자로 받을 수 있게 하고, 개인정보 내려받기의 사유 검사를 끼운다.
         */
        @Bean
        WebMvcConfigurer kaslAuthWebMvcConfigurer(CurrentAdmins currentAdmins, AdminMenus menus) {
            return new WebMvcConfigurer() {

                @Override
                public void addInterceptors(InterceptorRegistry registry) {
                    // 권한 검사(순서 0) 뒤에 돈다: 권한 없는 계정에는 사유를 묻기 전에 403이다.
                    registry.addInterceptor(new PersonalDataExportInterceptor(menus))
                            .addPathPatterns("/api/admin/**")
                            .order(100);
                }

                @Override
                public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                    resolvers.add(new CurrentAdminArgumentResolver(currentAdmins));
                }
            };
        }
    }
}
