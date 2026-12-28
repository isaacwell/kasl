package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.ai.internal.BuiltinTasks;
import dev.isaacwell.kasl.autoconfigure.KaslCoreAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KnownSettingPrefixes;
import java.time.Duration;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.util.unit.DataSize;

/**
 * AI를 켠 사이트의 설정 검사: 빠졌거나 틀리면 앱이 시작하지 않는다. 키는 지어낸 값이고 어디에도 보내지 않는다.
 */
class AiStartupCheckTest {

    private static final String ADMIN_KEY = "test-admin-key-not-real";

    private static final String VISITOR_KEY = "test-visitor-key-not-real";

    private static AiProperties createProperties(@Nullable String provider, @Nullable String model,
            Map<String, AiProperties.TaskSetting> tasks, boolean visitorEnabled) {
        return new AiProperties(true, provider, model, null, Duration.ofSeconds(30), 2, 50, Period.ofMonths(13),
                DataSize.ofMegabytes(3), tasks, false, false, new AiProperties.Translation(null, null),
                new AiProperties.AdminAssistant(
                        false, null, null, 6, 40, 2000, 3000, Duration.ofMinutes(30), Duration.ofMinutes(10)),
                new AiProperties.VisitorAssistant(visitorEnabled, null, null, null, null, null, null, null, null, null,
                        3, 10, 500, 800, Duration.ofMinutes(15), 5, 30, 20, 300),
                new AiProperties.Transfer(null, null, null, null, null, null, null, null, null));
    }

    private static Binder createBinder(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values));
    }

    /** 받은 설정을 기억하는 공급자 모듈. 바깥으로 아무것도 보내지 않는다. */
    private static final class RecordingFactory implements AiProviderFactory {

        private final String key;

        private final List<AiProviderSettings> created = new ArrayList<>();

        RecordingFactory(String key) {
            this.key = key;
        }

        @Override
        public String key() {
            return key;
        }

        @Override
        public AiProvider create(AiProviderSettings settings) {
            created.add(settings);
            return new AiProvider() {

                @Override
                public String key() {
                    return key;
                }

                @Override
                public AiProviderResponse generate(AiProviderRequest request) {
                    throw new AiProviderException(AiProviderException.Kind.REJECTED, "시험");
                }
            };
        }
    }

    private static AiProvider select(AiProperties properties, KaslEnvironment environment,
            List<AiProviderFactory> factories, Map<String, String> secrets) {
        return KaslAiAutoConfiguration.selectProvider(properties, environment, factories, BuiltinTasks.all(),
                createBinder(secrets));
    }

    private static Map<String, String> createAdminKey(String provider) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("kasl.ai." + provider + ".api-key.admin", ADMIN_KEY);
        return values;
    }

    @Nested
    @DisplayName("selectProvider 테스트")
    class SelectProviderTest {

        @Test
        @DisplayName("공급자 모듈과 모델, 관리자 키가 있으면 그 모듈로 공급자를 만든다")
        void selectProvider_completeSettings_createsThroughModule() {
            // Given
            RecordingFactory factory = new RecordingFactory("anthropic");
            AiProperties properties = createProperties("anthropic", "model-a", Map.of(), false);

            // When
            AiProvider provider = select(properties, KaslEnvironment.PRODUCTION, List.of(factory), createAdminKey(
                    "anthropic"));

            // Then
            assertThat(List.of(provider.key(), factory.created.getFirst()
                    .keys()
                    .require(AiKeyScope.ADMIN))).containsExactly("anthropic", ADMIN_KEY);
        }

        @Test
        @DisplayName("서버 설정의 공급자와 들어 있는 공급자 모듈이 다르면 시작하지 않는다")
        void selectProvider_moduleMismatch_throws() {
            // Given
            AiProperties properties = createProperties("openai", "model-a", Map.of(), false);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "anthropic")), createAdminKey("openai"))).hasMessageContaining("kasl-ai-openai")
                    .hasMessageContaining("anthropic");
        }

        @Test
        @DisplayName("공급자 모듈이 하나도 없으면 시작하지 않는다")
        void selectProvider_noModule_throws() {
            // Given
            AiProperties properties = createProperties("anthropic", "model-a", Map.of(), false);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(), createAdminKey(
                    "anthropic"))).hasMessageContaining("없습니다");
        }

        @Test
        @DisplayName("공급자 모듈을 둘 넣으면 시작하지 않는다(사이트는 쓰는 모듈 하나만 넣는다)")
        void selectProvider_twoModules_throws() {
            // Given
            AiProperties properties = createProperties("anthropic", "model-a", Map.of(), false);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "anthropic"), new RecordingFactory("openai")), createAdminKey("anthropic"))).hasMessageContaining(
                            "하나만");
        }

        @Test
        @DisplayName("모델 이름이 없으면 시작하지 않는다(코드에 기본 모델이 없다)")
        void selectProvider_missingModel_throws() {
            // Given
            AiProperties properties = createProperties("anthropic", null, Map.of(), false);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "anthropic")), createAdminKey("anthropic"))).hasMessageContaining("kasl.ai.model");
        }

        @Test
        @DisplayName("모르는 작업을 켜면 시작하지 않는다")
        void selectProvider_unknownTask_throws() {
            // Given
            Map<String, AiProperties.TaskSetting> tasks = Map.of("sumarize", new AiProperties.TaskSetting(true, null,
                    null, null));
            AiProperties properties = createProperties("openai", "model-a", tasks, false);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "openai")), createAdminKey("openai"))).hasMessageContaining("sumarize");
        }

        @Test
        @DisplayName("관리자 키가 없으면 시작하지 않는다(값은 메시지에 나오지 않는다)")
        void selectProvider_missingAdminKey_throws() {
            // Given
            AiProperties properties = createProperties("openai", "model-a", Map.of(), false);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "openai")), Map.of("kasl.ai.openai.api-key.admin", " "))).hasMessageContaining(
                            "kasl.ai.openai.api-key.admin");
        }

        @Test
        @DisplayName("방문자 AI를 켰는데 방문자 키가 없으면 시작하지 않는다")
        void selectProvider_visitorWithoutVisitorKey_throws() {
            // Given
            AiProperties properties = createProperties("anthropic", "model-a", Map.of(), true);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "anthropic")), createAdminKey("anthropic"))).hasMessageContaining(
                            "kasl.ai.anthropic.api-key.visitor");
        }

        @Test
        @DisplayName("방문자 키가 관리자 키와 같으면 시작하지 않는다(해시로 비교하고 값은 남기지 않는다)")
        void selectProvider_visitorKeySameAsAdmin_throws() {
            // Given
            AiProperties properties = createProperties("anthropic", "model-a", Map.of(), true);
            Map<String, String> secrets = createAdminKey("anthropic");
            secrets.put("kasl.ai.anthropic.api-key.visitor", ADMIN_KEY);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "anthropic")), secrets)).hasMessageContaining("같은 키")
                    .hasMessageNotContaining(ADMIN_KEY);
        }

        @Test
        @DisplayName("방문자 키가 따로 있으면 방문자 AI를 켠 채로 시작한다")
        void selectProvider_visitorWithOwnKey_createsWithBothKeys() {
            // Given
            RecordingFactory factory = new RecordingFactory("anthropic");
            AiProperties properties = createProperties("anthropic", "model-a", Map.of(), true);
            Map<String, String> secrets = createAdminKey("anthropic");
            secrets.put("kasl.ai.anthropic.api-key.visitor", VISITOR_KEY);

            // When
            select(properties, KaslEnvironment.PRODUCTION, List.of(factory), secrets);

            // Then
            assertThat(factory.created.getFirst()
                    .keys()
                    .require(AiKeyScope.VISITOR)).isEqualTo(VISITOR_KEY);
        }

        @Test
        @DisplayName("가짜 공급자는 운영 환경에서 고를 수 없다")
        void selectProvider_fakeInProduction_throws() {
            // Given
            AiProperties properties = createProperties("fake", "model-a", Map.of(), false);

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(), Map.of()))
                    .hasMessageContaining("fake");
        }

        @Test
        @DisplayName("가짜 공급자는 개발 환경에서 키와 모듈 없이 고를 수 있다")
        void selectProvider_fakeInDevelopment_returnsFake() {
            // Given
            AiProperties properties = createProperties("fake", "model-a", Map.of(), true);

            // When
            AiProvider provider = select(properties, KaslEnvironment.DEVELOPMENT, List.of(), Map.of());

            // Then
            assertThat(provider.key()).isEqualTo("fake");
        }

        @Test
        @DisplayName("운영 환경에서 https가 아닌 API 주소는 받지 않는다(키가 평문으로 나가지 않게)")
        void selectProvider_plainHttpBaseUrlInProduction_throws() {
            // Given
            AiProperties properties = createProperties("anthropic", "model-a", Map.of(), false);
            Map<String, String> secrets = createAdminKey("anthropic");
            secrets.put("kasl.ai.anthropic.base-url", "http://proxy.example.net");

            // When, Then
            assertThatThrownBy(() -> select(properties, KaslEnvironment.PRODUCTION, List.of(new RecordingFactory(
                    "anthropic")), secrets)).hasMessageContaining("https");
        }
    }

    @Nested
    @DisplayName("aiProviderSettingPrefixes 테스트")
    class ProviderSettingPrefixesTest {

        private static ApplicationContextRunner createRunner(String... settings) {
            return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(
                    KaslCoreAutoConfiguration.class))
                    .withUserConfiguration(AiSettingNames.class)
                    .withPropertyValues("kasl.site.code=demo")
                    .withPropertyValues(settings);
        }

        @Test
        @DisplayName("들어 있는 공급자 모듈의 키와 주소는 아는 이름이다")
        void aiProviderSettingPrefixes_installedProvider_starts() {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.ai.anthropic.api-key.admin=" + ADMIN_KEY,
                    "kasl.ai.anthropic.base-url=https://ai.example.org");

            // When & Then
            runner.run(context -> assertThat(context).hasNotFailed());
        }

        @Test
        @DisplayName("설정에 없는 이름과 들어 있지 않은 공급자의 이름이 있으면 시작하지 않고, 키 값은 알리지 않는다")
        void aiProviderSettingPrefixes_unknownNames_fails() {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.ai.image-max-bytes=3000000",
                    "kasl.ai.openai.api-key.admin=" + ADMIN_KEY);

            // When & Then
            runner.run(context -> assertThat(context.getStartupFailure()).hasMessageContaining(
                    "kasl.ai.image-max-bytes")
                    .hasMessageContaining("kasl.ai.openai.api-key.admin")
                    .hasMessageNotContaining(ADMIN_KEY));
        }
    }

    /** 설정 이름의 검사만 보는 구성: AI 설정과 anthropic 공급자 모듈 하나. */
    @EnableConfigurationProperties(AiProperties.class)
    static class AiSettingNames {

        @Bean
        AiProviderFactory providerFactory() {
            return new RecordingFactory("anthropic");
        }

        @Bean
        KnownSettingPrefixes knownSettingPrefixes(ObjectProvider<AiProviderFactory> factories) {
            return new KaslAiAutoConfiguration().aiProviderSettingPrefixes(factories);
        }
    }

    @Nested
    @DisplayName("AiApiKeys 테스트")
    class ApiKeysTest {

        @Test
        @DisplayName("키 묶음의 글자 표현에 키 값이 나오지 않는다")
        void toString_keys_hidesValues() {
            // Given
            AiApiKeys keys = AiApiKeys.of(Map.of(AiKeyScope.ADMIN, ADMIN_KEY));

            // When
            String text = keys.toString();

            // Then
            assertThat(text).doesNotContain(ADMIN_KEY)
                    .contains("ADMIN");
        }
    }
}
