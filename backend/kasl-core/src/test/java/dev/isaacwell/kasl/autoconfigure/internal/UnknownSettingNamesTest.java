package dev.isaacwell.kasl.autoconfigure.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.autoconfigure.KaslCoreAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KnownSettingPrefixes;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

@ExtendWith(OutputCaptureExtension.class)
class UnknownSettingNamesTest {

    private static ApplicationContextRunner createRunner(String... settings) {
        return new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(KaslCoreAutoConfiguration.class))
                .withPropertyValues("kasl.site.code=demo")
                .withPropertyValues(settings);
    }

    private static ApplicationContextInitializer<ConfigurableApplicationContext> environmentVariables(
            Map<String, Object> variables) {
        return context -> context.getEnvironment()
                .getPropertySources()
                .replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        new SystemEnvironmentPropertySource(
                                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables));
    }

    @Nested
    @DisplayName("afterSingletonsInstantiated 테스트")
    class AfterSingletonsInstantiatedTest {

        @Test
        @DisplayName("설정 record에 없는 이름이 있으면 시작하지 않고 이름과 적힌 곳을 한 번에 알린다")
        void afterSingletonsInstantiated_unknownNames_failsWithNamesAndOrigins() {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.replay.maintenance-marker=/run/marker-value",
                    "kasl.trash.retentoin=30d");

            // When & Then
            runner.run(context -> assertThat(context.getStartupFailure()).hasMessageContaining(
                    "모르는 설정 이름이 있습니다: kasl.replay.maintenance-marker (")
                    .hasMessageContaining("kasl.trash.retentoin (")
                    .hasMessageContaining("property source \"test\"")
                    .hasMessageNotContaining("marker-value"));
        }

        @Test
        @DisplayName("이름을 사이트가 정하는 맵(이미지 자리, 예전 마스터 키) 아래의 이름은 받아들인다")
        void afterSingletonsInstantiated_mapKeys_starts() {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.image-slots.staff-photo.enabled=true",
                    "kasl.security.previous-master-keys.y2026=test-master-key-0123456789abcdef-0123");

            // When & Then
            runner.run(context -> assertThat(context).hasNotFailed());
        }

        @Test
        @DisplayName("값을 비운 아는 이름은 받아들이고, 값을 비워도 모르는 이름은 거부한다")
        void afterSingletonsInstantiated_emptyValue_rejectsOnlyUnknownName() {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.media.base-url=");

            // When & Then
            runner.run(context -> assertThat(context).hasNotFailed());
            runner.withPropertyValues("kasl.media.base-urll=")
                    .run(context -> assertThat(context.getStartupFailure()).hasMessageContaining(
                            "모르는 설정 이름이 있습니다: kasl.media.base-urll ("));
        }

        @Test
        @DisplayName("운영 환경에서 모르는 KASL_ 환경 변수는 시작을 막지 않고 이름과 가까운 이름을 경고하며, 값은 알리지 않는다")
        void afterSingletonsInstantiated_unknownEnvironmentVariable_warnsWithoutValue(CapturedOutput output) {
            // Given
            ApplicationContextRunner runner = createRunner().withInitializer(environmentVariables(Map.of(
                    "KASL_REPLAY_KEEPDAY", "variable-value", "KASL_REPLAY_KEEPDAYS", "90")));

            // When & Then
            runner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(output).contains("KASL_REPLAY_KEEPDAY(가까운 이름: KASL_REPLAY_KEEPDAYS)")
                        .doesNotContain("variable-value", "KASL_REPLAY_KEEPDAYS(");
            });
        }

        @Test
        @DisplayName("개발 환경에서는 개발용 명령의 KASL_ 환경 변수가 함께 넘어오므로 경고하지 않는다")
        void afterSingletonsInstantiated_developmentToolVariable_doesNotWarn(CapturedOutput output) {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.environment=development").withInitializer(
                    environmentVariables(Map.of("KASL_DEV_ROOT", "/work")));

            // When & Then
            runner.run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(output).doesNotContain("KASL_DEV_ROOT");
            });
        }

        @Test
        @DisplayName("설치하지 않은 모듈의 이름이 있으면 시작하지 않는다")
        void afterSingletonsInstantiated_missingModule_fails() {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.nope.x=1");

            // When & Then
            runner.run(context -> assertThat(context.getStartupFailure()).hasMessageContaining("kasl.nope.x"));
        }

        @Test
        @DisplayName("KnownSettingPrefixes 빈이 알린 접두어 아래만 검사에서 뺀다")
        void afterSingletonsInstantiated_knownPrefix_skipsOnlyThatPrefix() {
            // Given
            ApplicationContextRunner runner = createRunner("kasl.nope.x=1").withBean(KnownSettingPrefixes.class,
                    () -> () -> List.of("kasl.nope"));

            // When & Then
            runner.run(context -> assertThat(context).hasNotFailed());
            runner.withPropertyValues("kasl.nopes.x=1")
                    .run(context -> assertThat(context.getStartupFailure()).hasMessageContaining("kasl.nopes.x")
                            .hasMessageNotContaining("kasl.nope.x"));
        }

        @Test
        @DisplayName("kasl. 밖의 이름은 보지 않는다")
        void afterSingletonsInstantiated_siteOwnPrefix_starts() {
            // Given
            ApplicationContextRunner runner = createRunner("demo.member.test-identity=true");

            // When & Then
            runner.run(context -> assertThat(context).hasNotFailed());
        }
    }
}
