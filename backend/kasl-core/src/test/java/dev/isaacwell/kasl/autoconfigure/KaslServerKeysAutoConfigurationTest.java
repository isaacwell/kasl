package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.security.ServerKeys;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.env.ConfigTreePropertySource;
import org.springframework.boot.env.ConfigTreePropertySource.Option;
import org.springframework.core.env.MutablePropertySources;

/**
 * 마스터 키와 예전 마스터 키의 시작 검사. 오류 문장에는 설정 이름만 나온다.
 */
class KaslServerKeysAutoConfigurationTest {

    private static final String CURRENT = "test-master-key-current-0123456789abcdef";

    private static final String OLD = "test-master-key-old-0123456789abcdef";

    private static final String OLDER = "test-master-key-older-0123456789abcdef";

    private static final String PREVIOUS = KaslServerKeysAutoConfiguration.PREVIOUS_MASTER_KEYS_PROPERTY + ".";

    private static ServerKeys createKeys(String environment, String... pairs) {
        Map<String, String> values = new HashMap<>(Map.of("kasl.environment", environment));
        for (int i = 0; i < pairs.length; i += 2) {
            values.put(pairs[i], pairs[i + 1]);
        }
        KaslProperties properties = new Binder(new MapConfigurationPropertySource(values)).bindOrCreate("kasl",
                KaslProperties.class);
        return new KaslServerKeysAutoConfiguration().serverKeys(properties);
    }

    @Nested
    @DisplayName("serverKeys 테스트")
    class ServerKeysTest {

        @Test
        @DisplayName("운영 환경에서 마스터 키가 개발용 값이면 시작을 거부하고 오류 문장에 값을 넣지 않는다")
        void serverKeys_productionWithDevelopmentKey_throws() {

            // When & Then
            assertThatThrownBy(() -> createKeys("production", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY,
                    KaslServerKeysAutoConfiguration.DEVELOPMENT_MASTER_KEY)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY)
                    .hasMessageNotContaining(KaslServerKeysAutoConfiguration.DEVELOPMENT_MASTER_KEY);
        }

        @Test
        @DisplayName("운영 환경에서 마스터 키가 없거나 32자보다 짧으면 시작을 거부한다")
        void serverKeys_productionWithoutUsableKey_throws() {

            // When & Then
            assertThatThrownBy(() -> createKeys("production")).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY);
            assertThatThrownBy(() -> createKeys("production", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY,
                    "too-short-value")).isInstanceOf(IllegalStateException.class)
                    .hasMessageNotContaining("too-short-value");
        }

        @Test
        @DisplayName("개발 환경에서는 개발용 값을 적어도, 아무것도 적지 않아도 뜬다")
        void serverKeys_development_creates() {

            // When
            ServerKeys written = createKeys("development", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY,
                    KaslServerKeysAutoConfiguration.DEVELOPMENT_MASTER_KEY);
            ServerKeys defaulted = createKeys("development");

            // Then
            assertThat(written.keyId()).isEqualTo(defaulted.keyId());
        }

        @Test
        @DisplayName("예전 키를 라벨마다 받고, 지금 키의 지문이 맨 앞이다")
        void serverKeys_previousKeys_areAdded() {

            // When
            ServerKeys keys = createKeys("production", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY, CURRENT,
                    PREVIOUS + "20261224", OLD, PREVIOUS + "20250101", OLDER);

            // Then
            assertThat(keys.keyIds()).startsWith(ServerKeys.keyIdOf(CURRENT))
                    .containsExactlyInAnyOrder(ServerKeys.keyIdOf(CURRENT), ServerKeys.keyIdOf(OLD), ServerKeys.keyIdOf(
                            OLDER));
        }

        @Test
        @DisplayName("예전 키가 비었거나(모든 환경) 운영에서 짧거나 개발용 값이면 시작을 거부하고 설정 이름만 알린다")
        void serverKeys_unusablePreviousKey_throws() {

            // When & Then
            assertThatThrownBy(() -> createKeys("development", PREVIOUS + "a", " ")).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining(PREVIOUS + "a");
            assertThatThrownBy(() -> createKeys("production", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY,
                    CURRENT, PREVIOUS + "a", "short-previous")).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(PREVIOUS + "a")
                    .hasMessageNotContaining("short-previous");
            assertThatThrownBy(() -> createKeys("production", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY,
                    CURRENT, PREVIOUS + "a", KaslServerKeysAutoConfiguration.DEVELOPMENT_MASTER_KEY)).isInstanceOf(
                            IllegalStateException.class)
                    .hasMessageContaining(PREVIOUS + "a")
                    .hasMessageNotContaining(KaslServerKeysAutoConfiguration.DEVELOPMENT_MASTER_KEY);
        }

        @Test
        @DisplayName("예전 키가 지금 키나 다른 예전 키와 같으면 시작을 거부하고 두 설정 이름만 알린다")
        void serverKeys_duplicatedKey_throws() {

            // When & Then
            assertThatThrownBy(() -> createKeys("production", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY,
                    CURRENT, PREVIOUS + "a", CURRENT)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(PREVIOUS + "a")
                    .hasMessageContaining(KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY)
                    .hasMessageNotContaining(CURRENT);
            assertThatThrownBy(() -> createKeys("production", KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY,
                    CURRENT, PREVIOUS + "a", OLD, PREVIOUS + "b", OLD)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(PREVIOUS + "a")
                    .hasMessageContaining(PREVIOUS + "b")
                    .hasMessageNotContaining(OLD);
        }

        @Test
        @DisplayName("비밀 값 폴더의 파일 이름 kasl.security.previous-master-keys.<라벨>이 라벨마다의 예전 키로 묶이고, 끝의 줄바꿈은 빠진다")
        void previousMasterKeys_secretFiles_areBound(@TempDir Path secrets) throws Exception {
            // Given
            Files.writeString(secrets.resolve("kasl.security.master-key"), CURRENT + "\n");
            Files.writeString(secrets.resolve("kasl.security.previous-master-keys.20261224"), OLD + "\n");
            MutablePropertySources sources = new MutablePropertySources();
            sources.addFirst(new ConfigTreePropertySource("secrets", secrets, Option.AUTO_TRIM_TRAILING_NEW_LINE));

            // When
            KaslProperties properties = new Binder(ConfigurationPropertySources.from(sources)).bindOrCreate("kasl",
                    KaslProperties.class);

            // Then
            assertThat(properties.security()
                    .masterKey()).isEqualTo(CURRENT);
            assertThat(properties.security()
                    .previousMasterKeys()).containsExactly(Map.entry("20261224", OLD));
        }

        @Test
        @DisplayName("설정의 문자열 표현에 마스터 키와 예전 키의 값이 나오지 않는다")
        void toString_keys_areHidden() {
            // Given
            KaslProperties properties = new Binder(new MapConfigurationPropertySource(Map.of(
                    KaslServerKeysAutoConfiguration.MASTER_KEY_PROPERTY, CURRENT, PREVIOUS + "20261224", OLD)))
                    .bindOrCreate("kasl", KaslProperties.class);

            // When
            String text = properties.toString();

            // Then
            assertThat(text).contains("20261224")
                    .doesNotContain(CURRENT)
                    .doesNotContain(OLD);
        }
    }
}
