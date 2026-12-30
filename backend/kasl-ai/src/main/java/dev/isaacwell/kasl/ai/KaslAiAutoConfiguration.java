package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.ai.internal.AiAssistance;
import dev.isaacwell.kasl.ai.internal.AiFeature;
import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Objects;
import dev.isaacwell.kasl.ai.internal.AiActionNonces;
import dev.isaacwell.kasl.ai.internal.AiAdminController;
import dev.isaacwell.kasl.ai.internal.AiAssistantController;
import dev.isaacwell.kasl.ai.internal.AiChatEngine;
import dev.isaacwell.kasl.ai.internal.AiConversationStates;
import dev.isaacwell.kasl.ai.internal.AiJobs;
import dev.isaacwell.kasl.ai.internal.AiReviewAlertType;
import dev.isaacwell.kasl.ai.internal.AiToolRegistry;
import dev.isaacwell.kasl.ai.internal.AiTransferFacts;
import dev.isaacwell.kasl.ai.internal.AiTranslations;
import dev.isaacwell.kasl.ai.internal.AiUsageReports;
import dev.isaacwell.kasl.ai.internal.AiUsageRepository;
import dev.isaacwell.kasl.ai.internal.AiVisitorController;
import dev.isaacwell.kasl.ai.internal.AiVisitorLayoutData;
import dev.isaacwell.kasl.ai.internal.AiVisitorLimits;
import dev.isaacwell.kasl.ai.internal.AltTexts;
import dev.isaacwell.kasl.ai.internal.BuiltinTasks;
import dev.isaacwell.kasl.ai.internal.CoreAiTools;
import dev.isaacwell.kasl.ai.internal.DefaultAiAssistance;
import dev.isaacwell.kasl.ai.internal.DefaultAiGateway;
import dev.isaacwell.kasl.ai.internal.FakeAiProvider;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenuProvider;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.autoconfigure.KaslAuditAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslAuthAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslContentAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslFilesAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslPolicyAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.autoconfigure.KaslRateLimitAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslReviewAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSchedulingAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSecurityAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSettingsAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KnownSettingPrefixes;
import dev.isaacwell.kasl.files.FileAccess;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import dev.isaacwell.kasl.html.PersonalDataPatterns;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.outbound.OutboundTarget;
import dev.isaacwell.kasl.outbound.OutboundTargetProvider;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.publishing.PublicContentSearch;
import dev.isaacwell.kasl.publishing.Translations;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.security.AdminMenuKeys;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.StreamUtils;
import dev.isaacwell.kasl.i18n.TypeNames;

/**
 * AI 모듈의 자동 구성. 사이트가 {@code kasl-ai}를 의존성에 넣으면 켜진다. {@code kasl.ai.enabled}가 꺼져 있으면(기본) 공급자를 만들지 않아 바깥으로 나가는 길이 없고, 관리자
 * API는 "쓸 수 없음"으로 답한다.
 *
 * <p>
 * 공급자의 구현은 공급자 모듈({@code kasl-ai-anthropic}, {@code kasl-ai-openai})의 {@link AiProviderFactory}다. AI를 켠 사이트의 설정이 빠졌거나
 * 틀리면 앱이 시작하지 않는다: 공급자 이름과 들어 있는 모듈이 다를 때, 모델이나 관리자 키가 없을 때, 방문자 AI를 켰는데 방문자 키가 없거나 관리자 키와 같을 때, 모르는 작업이 있을 때, KASL이
 * 지원하지 않는 금액 예산·단가표 설정이 있을 때, 운영 환경에서 처리방침에 적을 위탁·국외 이전 사실({@code kasl.ai.transfer.*})이 비어 있을 때.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslAuthAutoConfiguration.class,
        KaslFilesAutoConfiguration.class, KaslContentAutoConfiguration.class, KaslSettingsAutoConfiguration.class,
        KaslPolicyAutoConfiguration.class, KaslRateLimitAutoConfiguration.class}, before = {
                KaslSecurityAutoConfiguration.class, KaslReviewAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({AuditLog.class, Settings.class, HtmlSanitizer.class, ServerKeys.class, RateLimiter.class})
@EnableConfigurationProperties(AiProperties.class)
@ModuleApi
public class KaslAiAutoConfiguration {

    /** 앱 시작 점검의 쓰임 이름. */
    static final String OUTBOUND_LABEL = "kasl.review.alert.outbound-unreachable.target.ai";

    /** 문구 사전의 기본 이름. */
    public static final String MESSAGE_BASENAME = "messages/kasl-ai";

    /** 설정 이름의 공급자 자리에 올 수 없는 이름(다른 설정과 겹친다). */
    private static final Set<String> RESERVED_PROVIDER_NAMES = Set.of("tasks", "translation", "admin-assistant",
            "visitor-assistant", "alt-text");

    /** 공급자마다의 키와 주소({@code kasl.ai.<공급자>.*})는 {@link AiProperties}로 묶지 않으므로 모르는 이름 검사에서 뺀다. */
    @Bean
    KnownSettingPrefixes aiProviderSettingPrefixes(ObjectProvider<AiProviderFactory> factories) {
        return () -> factories.orderedStream()
                .map(factory -> "kasl.ai." + factory.key())
                .toList();
    }

    @Bean
    MessageBasenames aiMessageBasenames() {
        return () -> List.of(MESSAGE_BASENAME);
    }

    /**
     * AI 모듈 테이블의 보관 성격. 대화 내용은 개인정보가 섞일 수 있어 저장하지 않는다.
     */
    @Bean
    RetentionTables aiUsageRetentionTables() {
        // 보류를 묻지 않는 자동 삭제
        return RetentionTables.notHeld("AI 호출 수·사용량과 대화 엔진의 하루 통계: 대화 내용 없는 집계이고 보류를 묻지 않는 자동 삭제다",
                "kasl.ai_usage", "kasl.ai_assistant_stat");
    }

    /** AI 도움 표시와 일회용 번호의 보관 성격. */
    @Bean
    RetentionTables aiMarkRetentionTables() {
        return RetentionTables.notHeld("글마다의 AI 도움 여부 표시(글이 영구 삭제될 때 함께 지운다)와 변경 카드의 일회용 번호: 개인정보·글이 없다",
                "kasl.ai_assist", "kasl.ai_action_nonce");
    }

    /** 사이트 설정의 AI 값(끄기 스위치, 이미지 전송, 횟수 한도, 용어집). 처음 값은 설정 파일에서 온다. */
    @Bean
    AiSettings aiSettings(AiProperties properties) {
        return new AiSettings(properties);
    }

    /**
     * AI의 설정 키. AI를 켜지 않은 사이트의 사이트 설정에는 하나도 나오지 않는다. 켠 사이트에서도 쓰지 않는 기능(대체 텍스트, 번역, 관리자 챗봇)의 키는 나오지 않는다. 방문자 한도는 방문자 AI를
     * 꺼도 "꺼져 있습니다"로 보인다({@link AiSettings#visitorLimitsForm(boolean)}).
     */
    @Bean
    SettingDefinitions aiSettingDefinitions(AiSettings aiSettings, AiProperties properties, KaslLocales locales) {
        return SettingDefinitions.of(aiSettings.all(), key -> {
            if (!properties.enabled()) {
                return false;
            }
            return switch (key.name()) {
                case AiSettings.ALT_TEXT_IMAGES_NAME -> enabledTasks(properties).contains(AiFeature.TASK_ALT_TEXT);
                case AiSettings.GLOSSARY_NAME -> translates(properties, locales);
                case AiSettings.ADMIN_MAX_MESSAGES -> properties.adminAssistant()
                        .enabled();
                default -> true;
            };
        });
    }

    /**
     * 번역 용어집 메뉴. 용어집을 고치는 권한은 이 메뉴의 {@code UPDATE}다. AI 번역 초안을 쓰지 않는 사이트에는 내놓지 않는다: 메뉴와 역할의 권한 표, 배정되지 않은 메뉴의 안내에서 함께
     * 빠진다.
     */
    @Bean
    AdminMenuProvider aiGlossaryMenu(AiProperties properties, KaslLocales locales) {
        boolean used = translates(properties, locales);
        return new AdminMenuProvider() {

            @Override
            public List<AdminMenu> adminMenus() {
                return used
                        ? List.of(AdminMenu.core(AiSettings.GLOSSARY_MENU, "kasl.ai.menu.glossary",
                                AdminMenuGroup.SETTINGS, PermissionAction.VIEW, PermissionAction.UPDATE))
                        : List.of();
            }

            // 메뉴를 내지 않을 때도 용어집 API는 이 메뉴 키로 선언돼 있다
            @Override
            public List<String> withheldMenuKeys() {
                return used ? List.of() : List.of(AiSettings.GLOSSARY_MENU);
            }
        };
    }

    /**
     * 운영 환경에서 꼭 있어야 하는 비밀 값: 켠 공급자의 관리자 키, 방문자 AI를 켰으면 방문자 키. AI를 켜지 않았거나 개발용 공급자면 없다.
     */
    @Bean
    RequiredSecretProvider aiRequiredSecrets(AiProperties properties) {
        return () -> {
            String provider = properties.provider();
            if (!properties.enabled() || provider == null || FakeAiProvider.KEY.equals(provider)) {
                return List.of();
            }
            List<RequiredSecret> secrets = new ArrayList<>();
            secrets.add(new RequiredSecret(AiKeyScope.ADMIN.property(provider),
                    "AI 공급자의 관리자 기능용 API 키 (고객 명의)"));
            if (properties.visitorAssistant()
                    .enabled()) {
                secrets.add(new RequiredSecret(AiKeyScope.VISITOR.property(provider),
                        "AI 공급자의 방문자 AI용 API 키 (관리자 키와 다른 키)"));
            }
            return secrets;
        };
    }

    /** AI에 입력한 것을 어디로 보내는지의 사실: 공급자와 위탁·국외 이전의 칸. 설정 파일에서만 오므로 앱이 떠 있는 동안 바뀌지 않는다. */
    private static List<PolicyFact> transferFacts(AiProperties properties,
            ObjectProvider<AiProviderFactory> factories) {
        List<PolicyFact> facts = new ArrayList<>();
        String provider = properties.provider();
        if (provider != null) {
            facts.add(PolicyFact.of("ai.provider", provider));
        }
        facts.addAll(AiTransferFacts.facts(properties, AiTransferFacts.recipient(properties, factories
                .orderedStream()
                .toList())));
        return facts;
    }

    /**
     * 처리방침에 적히는 사실: 켠 공급자와 작업. 켠 사이트에서만 낸다: 공급자는 처리위탁·국외 이전 항목에 들어간다. 대체 텍스트 제안이 이미지를 보내는지는 사이트 설정이다. 위탁·국외 이전의 칸(이전받는
     * 자, 국가, 보유 기간, 학습 사용 등)은 사이트가 {@code kasl.ai.transfer.*}로 적은 값이다.
     */
    @Bean
    PolicyFactProvider aiPolicyFacts(AiProperties properties, Settings settings,
            ObjectProvider<AiProviderFactory> factories) {
        PolicyFactProvider enabledFacts = () -> {
            String provider = properties.provider();
            if (!properties.enabled() || provider == null) {
                return List.of();
            }
            List<PolicyFact> facts = new ArrayList<>();
            facts.addAll(transferFacts(properties, factories));
            facts.add(PolicyFact.of("ai.tasks", String.join(",", enabledTasks(properties))));
            // 켠 대화 프로필: 챗봇의 질문은 공급자로 나가고(관리자), 방문자 AI는 방문자의 입력이 공급자로 나간다(국외 이전 고지가 따로 필요하다).
            facts.add(PolicyFact.of("ai.admin-assistant", String.valueOf(properties.adminAssistant()
                    .enabled())));
            facts.add(PolicyFact.of("ai.visitor-assistant", String.valueOf(properties.visitorAssistant()
                    .enabled())));
            // 대체 텍스트 제안이 이미지(사진 속 얼굴·문서 포함)를 공급자로 보내는지.
            facts.add(PolicyFact.of("ai.alt-text-images", String.valueOf(enabledTasks(properties).contains(
                    AiFeature.TASK_ALT_TEXT) && settings.get(AiSettings.ALT_TEXT_IMAGES))));
            return facts;
        };
        return new PolicyFactProvider() {

            @Override
            public List<PolicyFact> facts() {
                return enabledFacts.facts();
            }

            @Override
            public List<String> disabledModules() {
                return properties.enabled() ? List.of() : List.of("ai");
            }
        };
    }

    /**
     * 앱 시작 점검의 목적지: 켠 공급자의 API 주소({@code kasl.ai.<공급자>.base-url}, 없으면 공급자 모듈의 공식 주소). 꺼졌거나 테스트용 공급자면 없다.
     */
    @Bean
    OutboundTargetProvider aiOutboundTargets(AiProperties properties, ObjectProvider<AiProviderFactory> factories,
            Environment environment) {
        return () -> {
            String name = properties.provider();
            if (!properties.enabled() || name == null || FakeAiProvider.KEY.equals(name)) {
                return List.of();
            }
            URI configured = Binder.get(environment)
                    .bind("kasl.ai." + name + ".base-url", URI.class)
                    .orElse(null);
            URI base = configured;
            if (base == null) {
                base = factories.orderedStream()
                        .filter(factory -> factory.key()
                                .equals(name))
                        .map(AiProviderFactory::defaultBaseUrl)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(null);
            }
            return base == null ? List.of() : List.of(OutboundTarget.of(OUTBOUND_LABEL, base));
        };
    }

    @Bean
    AiUsageRepository aiUsageRepository(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            Clock clock) {
        return new AiUsageRepository(jdbcClient, transactionManager, clock);
    }

    @Bean
    AiAssistance aiAssistance(JdbcClient jdbcClient, Clock clock, AiProperties properties) {
        return new DefaultAiAssistance(jdbcClient, clock, properties.discloseWriting(),
                properties.discloseTranslation());
    }

    /**
     * 게이트웨이. 켠 사이트의 설정을 여기서 검사하고 공급자를 만든다. 사이트가 등록한 {@link AiTask} 빈과 공급자 모듈의 {@link AiProviderFactory} 빈을 함께 받는다.
     */
    @Bean
    AiGateway aiGateway(AiProperties properties, KaslProperties kaslProperties, ObjectProvider<AiTask> siteTasks,
            ObjectProvider<AiProviderFactory> factories, Settings settings, AiSettings aiSettings,
            AiUsageRepository usage, HtmlSanitizer sanitizer, AuditLog auditLog, Environment environment,
            KaslLocales locales) {
        List<AiTask> tasks = allTasks(siteTasks);
        List<AiProviderFactory> installed = factories.orderedStream()
                .toList();
        AiProvider provider = properties.enabled()
                ? selectProvider(properties, kaslProperties.environment(), installed, tasks, Binder.get(environment))
                : null;
        // 처리방침에 적을 위탁·국외 이전 사실: 운영 환경에서 비면 시작하지 않는다.
        AiTransferFacts.check(properties, kaslProperties.environment(), installed);
        return new DefaultAiGateway(properties, availableTasks(tasks, locales), provider, settings, aiSettings, usage,
                new PersonalDataPatterns(), sanitizer, auditLog);
    }

    @Bean
    AiUsageReports aiUsageReports(AiUsageRepository usage, ObjectProvider<AiTask> siteTasks, MessageSource messages,
            Clock clock) {
        return new AiUsageReports(usage, allTasks(siteTasks), messages, clock);
    }

    // ---- 대화 엔진 ----

    @Bean
    AiToolRegistry aiToolRegistry(ObjectProvider<AiTool> tools) {
        return new AiToolRegistry(tools.orderedStream()
                .toList());
    }

    /**
     * 작업({@link AiTask})과 도구({@link AiTool})에 적은 문구 키와 메뉴 키가 있는지 시작할 때 확인한다. 문구 키가 없으면 화면에 키가 그대로 보이고, 메뉴 키가 틀리면 최고관리자만
     * 쓸 수 있게 되는데 최고관리자로는 드러나지 않으므로 시작을 막는다. AI를 켜지 않은 사이트에서도 본다. 관리자 인증이 없는 구성이면 메뉴 키는 보지 않는다.
     */
    @Bean
    SmartInitializingSingleton aiDeclarationValidator(ObjectProvider<AiTask> siteTasks, AiToolRegistry tools,
            ObjectProvider<AdminMenus> adminMenus, MessageSource messages) {
        return () -> {
            AdminMenus menus = adminMenus.getIfAvailable();
            requireDeclarations(allTasks(siteTasks), tools.all(), menus == null ? null : menus.actionsByKey(),
                    messages);
        };
    }

    static void requireDeclarations(List<AiTask> tasks, List<AiTool> tools,
            @Nullable Map<String, Set<PermissionAction>> menus, MessageSource messages) {
        List<String> problems = new ArrayList<>();
        for (AiTask task : tasks) {
            checkDeclaration("AI 작업(AiTask) " + task.key(), task.labelKey(), task.permission(), menus, messages,
                    problems);
        }
        for (AiTool tool : tools) {
            checkDeclaration("AI 도구(AiTool) " + tool.name(), tool.labelKey(), tool.permission(), menus, messages,
                    problems);
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("AI 작업이나 도구의 등록이 잘못됐습니다:\n  " + String.join("\n  ", problems));
        }
    }

    private static void checkDeclaration(String declaration, String labelKey, AiTaskPermission permission,
            @Nullable Map<String, Set<PermissionAction>> menus, MessageSource messages, List<String> problems) {
        if (messages.getMessage(labelKey, null, null, KaslLocales.ADMIN_LOCALE) == null) {
            problems.add(declaration + "의 표시 이름 '" + labelKey
                    + "'가 문구 파일에 없습니다. 화면에 키가 그대로 보입니다. 사이트의 문구 파일(messages/site/<기능>.properties)에 더하거나 키를 고치세요");
        }
        String menu = permission.menu();
        if (menu != null && menus != null) {
            AdminMenuKeys.problem(declaration, menu, permission.action(), menus)
                    .ifPresent(problems::add);
        }
    }

    @Bean
    AiConversationStates aiConversationStates(ServerKeys keys, Clock clock) {
        return new AiConversationStates(keys, clock);
    }

    @Bean
    AiActionNonces aiActionNonces(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
        return new AiActionNonces(jdbcClient, transactionManager, clock);
    }

    @Bean
    AiVisitorLimits aiVisitorLimits(RateLimiter limiter, Settings settings, AiSettings aiSettings, ServerKeys keys,
            ObjectProvider<OpsAlerts> opsAlerts,
            Clock clock) {
        return new AiVisitorLimits(limiter, settings, aiSettings, keys, opsAlerts.getIfAvailable(), clock);
    }

    @Bean
    AiChatEngine aiChatEngine(AiGateway gateway, AiProperties properties, Settings settings, AiSettings aiSettings,
            AiToolRegistry tools, AiConversationStates states, AiActionNonces nonces, AiUsageRepository usage,
            AiVisitorLimits visitorLimits, AuditLog auditLog, MessageSource messages, Clock clock,
            ObjectProvider<AiGuide> guides, ObjectProvider<PolicyDocuments> policyDocuments,
            ObjectProvider<AiProviderFactory> factories) throws IOException {
        StringBuilder guide = new StringBuilder(StreamUtils.copyToString(new ClassPathResource(
                "ai/admin-guide.md").getInputStream(), StandardCharsets.UTF_8));
        for (AiGuide extra : guides.orderedStream()
                .toList()) {
            guide.append("\n\n")
                    .append(extra.text());
        }
        List<PolicyFact> destination = transferFacts(properties, factories);
        return new AiChatEngine(gateway, properties, settings, aiSettings, tools, states, nonces,
                new PersonalDataPatterns(), usage, visitorLimits, auditLog, messages, clock, guide.toString(),
                () -> {
                    // 처리방침 기능이 없는 앱이면 시행 중인 처리방침도 없다: 방문자의 질문을 받지 않는다
                    PolicyDocuments documents = policyDocuments.getIfAvailable();
                    return documents == null ? null : documents.privacyVersionForVisitorAi(destination);
                });
    }

    /** 코어가 주는 도구. 사이트의 도구는 {@link AiTool} 빈으로 더한다. */
    @Bean
    AiTool aiUsageSummaryTool(AiUsageReports reports) {
        return CoreAiTools.usageSummary(reports);
    }

    @Bean
    @ConditionalOnBean(PublicContentSearch.class)
    AiTool aiSearchPublicContentTool(PublicContentSearch search) {
        return CoreAiTools.searchPublicContent(search);
    }

    @Bean
    @ConditionalOnBean(Translations.class)
    AiTool aiTranslationStatusTool(Translations translations) {
        return CoreAiTools.translationStatus(translations);
    }

    @Bean
    @ConditionalOnBean(Translations.class)
    AiTool aiCreateTranslationDraftTool(Translations translations, TypeNames typeNames) {
        return CoreAiTools.createTranslationDraft(translations, typeNames);
    }

    @Bean
    @ConditionalOnBean(Translations.class)
    AiTranslations aiTranslations(AiGateway gateway, Translations translations, Settings settings,
            AiSettings aiSettings, KaslLocales locales) {
        return new AiTranslations(gateway, translations, settings, aiSettings, locales);
    }

    /** 예약 작업. 테스트에서는 스케줄러가 꺼져 있어도 빈은 있고 테스트가 메소드를 직접 부른다. */
    @Bean
    AiJobs aiJobs(AiUsageRepository usage, AiActionNonces nonces, AiProperties properties, Clock clock) {
        return new AiJobs(usage, nonces, properties, clock);
    }

    /**
     * 점검 알림: 끄기 스위치로 멈춰 둔 동안, 어느 키가 공급자의 사용 한도에 닿아 그 쪽의 AI가 멈췄을 때, 방문자 AI가 오늘 사이트 전체 하루 질문 수에 닿았을 때. 켜지 않은 사이트에는 없다.
     */
    @Bean
    ReviewAlertProvider aiReviewAlerts(AiProperties properties, AiUsageReports reports, Settings settings,
            AiVisitorLimits visitorLimits) {
        return ReviewAlertProvider.of(AiReviewAlertType.class, () -> {
            if (!properties.enabled()) {
                return List.of();
            }
            List<ReviewAlert> alerts = new ArrayList<>();
            if (settings.get(AiSettings.PAUSED)) {
                alerts.add(ReviewAlert.of(AiReviewAlertType.PAUSED, "on"));
            }
            reports.quota()
                    .forEach(quota -> alerts.add(ReviewAlert.of(AiReviewAlertType.QUOTA, quota.key()
                            .toLowerCase(Locale.ROOT))));
            if (properties.visitorAssistant()
                    .enabled() && visitorLimits.siteLimitReached()) {
                alerts.add(ReviewAlert.of(AiReviewAlertType.VISITOR_SITE_LIMIT, "reached"));
            }
            return alerts;
        });
    }

    private static List<AiTask> allTasks(ObjectProvider<AiTask> siteTasks) {
        List<AiTask> tasks = new ArrayList<>(BuiltinTasks.all());
        tasks.addAll(siteTasks.orderedStream()
                .toList());
        return tasks;
    }

    /**
     * 이 사이트에서 쓸 수 있는 작업. 사이트 언어가 하나뿐이면 번역할 대상 언어가 없으므로 번역 초안 작업을 뺀다: 관리자 화면에 번역 용어집 메뉴와 번역 작업이 남지 않는다. 설정의
     * 검사({@code kasl.ai.tasks}의 이름)는 모든 작업으로 한다(언어를 줄여도 설정 파일이 시작을 막지 않게).
     */
    static List<AiTask> availableTasks(List<AiTask> tasks, KaslLocales locales) {
        if (locales.locales()
                .size() > 1) {
            return tasks;
        }
        return tasks.stream()
                .filter(task -> !task.key()
                        .equals(AiFeature.TASK_TRANSLATE))
                .toList();
    }

    /** AI 번역 초안을 쓰는 사이트인지: AI와 번역 작업을 켰고 번역할 언어가 있다. */
    private static boolean translates(AiProperties properties, KaslLocales locales) {
        return properties.enabled() && enabledTasks(properties).contains(AiFeature.TASK_TRANSLATE) && locales.locales()
                .size() > 1;
    }

    private static List<String> enabledTasks(AiProperties properties) {
        Set<String> names = new TreeSet<>();
        Map<String, AiProperties.TaskSetting> tasks = properties.tasks();
        if (tasks != null) {
            tasks.forEach((name, setting) -> {
                if (setting.enabled()) {
                    names.add(name);
                }
            });
        }
        return List.copyOf(names);
    }

    /**
     * 켠 사이트의 설정을 검사하고 공급자를 만든다. 틀리면 예외다(앱이 시작하지 않는다).
     *
     * @param factories
     *            들어 있는 공급자 모듈
     * @param binder
     *            쓰임별 키({@code kasl.ai.<공급자>.api-key.*})와 주소({@code kasl.ai.<공급자>.base-url})를 읽는다
     */
    static AiProvider selectProvider(AiProperties properties, KaslEnvironment environment,
            List<AiProviderFactory> factories, List<AiTask> tasks, Binder binder) {
        String name = properties.provider();
        if (name == null) {
            throw new IllegalStateException("kasl.ai.enabled를 활성화했는데 kasl.ai.provider가 없습니다");
        }
        checkModelsAndTasks(properties, tasks);
        boolean production = environment == KaslEnvironment.PRODUCTION;
        if (FakeAiProvider.KEY.equals(name)) {
            if (production) {
                throw new IllegalStateException("kasl.ai.provider=fake는 개발 환경에서만 사용할 수 있습니다");
            }
            return new FakeAiProvider();
        }
        if (RESERVED_PROVIDER_NAMES.contains(name)) {
            throw new IllegalStateException("kasl.ai.provider에 사용할 수 없는 이름입니다: " + name);
        }
        Set<String> installed = new TreeSet<>();
        AiProviderFactory chosen = null;
        for (AiProviderFactory factory : factories) {
            installed.add(factory.key());
            if (factory.key()
                    .equals(name)) {
                chosen = factory;
            }
        }
        if (chosen == null || installed.size() > 1) {
            // 서버 설정(site.conf의 AI_PROVIDER, kasl.ai.provider)과 들어 있는 공급자 모듈이 다르다.
            throw new IllegalStateException("kasl.ai.provider=" + name + "인데 들어 있는 공급자 모듈은 " + (installed
                    .isEmpty() ? "없습니다" : String.join(", ", installed)) + ". 그 공급자의 모듈(kasl-ai-" + name
                    + ") 하나만 의존성에 추가하세요");
        }
        AiApiKeys keys = keys(properties, name, binder);
        URI baseUrl = baseUrl(binder, name, production);
        return chosen.create(new AiProviderSettings(baseUrl, keys, properties.maxRetries()));
    }

    /** 쓰임별 키를 읽고 검사한다. 값은 예외 메시지와 로그에 넣지 않는다. */
    private static AiApiKeys keys(AiProperties properties, String provider, Binder binder) {
        Map<AiKeyScope, String> found = new EnumMap<>(AiKeyScope.class);
        for (AiKeyScope scope : AiKeyScope.values()) {
            binder.bind(scope.property(provider), String.class)
                    .ifBound(value -> {
                        if (!value.isBlank()) {
                            found.put(scope, value.strip());
                        }
                    });
        }
        if (!found.containsKey(AiKeyScope.ADMIN)) {
            throw new IllegalStateException(AiKeyScope.ADMIN.property(provider)
                    + "가 없습니다. AI를 활성화하려면 공급자의 관리자 기능용 API 키(비밀 값)가 꼭 있어야 합니다");
        }
        if (properties.visitorAssistant()
                .enabled() && !found.containsKey(AiKeyScope.VISITOR)) {
            throw new IllegalStateException(AiKeyScope.VISITOR.property(provider)
                    + "가 없습니다. 방문자 AI를 활성화하려면 관리자 키와 다른 방문자용 API 키가 따로 있어야 합니다");
        }
        List<AiKeyScope> scopes = new ArrayList<>(found.keySet());
        for (int i = 0; i < scopes.size(); i++) {
            for (int j = i + 1; j < scopes.size(); j++) {
                if (sameKey(found.get(scopes.get(i)), found.get(scopes.get(j)))) {
                    throw new IllegalStateException(scopes.get(i)
                            .property(provider) + "와 "
                            + scopes.get(j)
                                    .property(provider)
                            + "가 같은 키입니다. 용도마다 다른 키를 등록하세요(한쪽이 한도에 이르러도 다른 쪽은 계속 사용할 수 있게)");
                }
            }
        }
        return AiApiKeys.of(found);
    }

    /** 두 키가 같은지: 값 대신 해시를 비교한다(값을 남기지 않는다). */
    private static boolean sameKey(@Nullable String left, @Nullable String right) {
        if (left == null || right == null) {
            return false;
        }
        try {
            MessageDigest first = MessageDigest.getInstance("SHA-256");
            MessageDigest second = MessageDigest.getInstance("SHA-256");
            return MessageDigest.isEqual(first.digest(left.getBytes(StandardCharsets.UTF_8)), second.digest(right
                    .getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    private static void checkModelsAndTasks(AiProperties properties, List<AiTask> tasks) {
        String model = properties.model();
        if (model == null || model.isBlank()) {
            throw new IllegalStateException("kasl.ai.enabled를 활성화했는데 kasl.ai.model이 없습니다(모델 이름은 코드에 기본값이 없습니다)");
        }
        Set<String> known = new TreeSet<>();
        for (AiTask task : tasks) {
            known.add(task.key());
        }
        Map<String, AiProperties.TaskSetting> settings = properties.tasks();
        if (settings != null) {
            for (String task : settings.keySet()) {
                if (!known.contains(task)) {
                    throw new IllegalStateException("kasl.ai.tasks에 모르는 작업이 있습니다: " + task + " (사용할 수 있는 것: "
                            + String.join(", ", known) + ")");
                }
            }
        }
    }

    private static @Nullable URI baseUrl(Binder binder, String provider, boolean production) {
        String property = "kasl.ai." + provider + ".base-url";
        URI configured = binder.bind(property, URI.class)
                .orElse(null);
        if (configured == null) {
            return null;
        }
        String scheme = configured.getScheme();
        boolean https = "https".equalsIgnoreCase(scheme);
        if (configured.getHost() == null || configured.getUserInfo() != null || configured.getQuery() != null
                || configured.getFragment() != null || (!https && !"http".equalsIgnoreCase(scheme))) {
            throw new IllegalStateException(property + "의 형식이 잘못됐습니다(https://호스트[:포트][/경로])");
        }
        if (production && !https) {
            throw new IllegalStateException(property + "는 운영 환경에서 https여야 합니다(키가 든 요청이 평문으로 나가지 않게)");
        }
        return configured;
    }

    /** 웹 서버가 뜨는 앱 모드에서만: 관리자 API. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        AltTexts aiAltTexts(AiGateway gateway, StoredFileOperations files, FileAccess fileAccess, FileStore store,
                AiProperties properties) {
            return new AltTexts(gateway, files, fileAccess, store, properties);
        }

        @Bean
        AiAdminController aiAdminController(AiGateway gateway, AltTexts altTexts, AiUsageReports reports,
                AiUsageRepository usage, AiProperties properties, Settings settings, AiSettings aiSettings,
                AiTranslations translations, KaslLocales locales, ObjectProvider<AiTask> siteTasks,
                AiChatEngine engine) {
            Set<String> internal = new TreeSet<>();
            for (AiTask task : allTasks(siteTasks)) {
                if (!task.adminApi()) {
                    internal.add(task.key());
                }
            }
            return new AiAdminController(gateway, altTexts, reports, usage, properties, settings, aiSettings,
                    translations, locales, internal, () -> properties.enabled() && properties.visitorAssistant()
                            .enabled() && engine.privacyPolicyPending());
        }

        @Bean
        AiAssistantController aiAssistantController(AiChatEngine engine, AiToolRegistry tools,
                AiProperties properties, MessageSource messages) {
            return new AiAssistantController(engine, tools, properties, messages);
        }

        @Bean
        AiVisitorController aiVisitorController(AiChatEngine engine, AiProperties properties, KaslLocales locales,
                ClientIpResolver ipResolver, MessageSource messages) {
            return new AiVisitorController(engine, properties, locales, ipResolver, messages);
        }

        /** 방문자 AI의 상태를 모든 공개 페이지의 첫 HTML에 싣는다(켠 사이트만). */
        @Bean
        AiVisitorLayoutData aiVisitorLayoutData(AiVisitorController controller, AiProperties properties) {
            return new AiVisitorLayoutData(controller, properties);
        }

        /** 방문자 AI의 질문: {@code /api/public}의 "GET만" 규칙의 예외. CSRF를 검사하고 IP별 횟수 제한을 건다(질문 폭주를 컨트롤러에 닿기 전에 막는다). */
        @Bean
        PublicEndpointProvider aiPublicEndpoints(AiProperties properties) {
            AiProperties.VisitorAssistant visitor = properties.visitorAssistant();
            return () -> List.of(PublicEndpoint.of(HttpMethod.POST, AiVisitorController.CHAT, RateLimitPolicy.of(
                    "ai-visitor-chat", Math.max(10, visitor.ipPerMinute() * 2), Duration.ofMinutes(1))));
        }
    }
}
