package dev.isaacwell.kasl.files.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

/**
 * 서명된 임시 주소의 키에 코드의 개발용 값을 적었을 때의 시작 검사.
 */
class FileSettingsDevelopmentKeyTest {

    @TempDir
    private Path root;

    private MockEnvironment createEnvironment(String kaslEnvironment) {
        return new MockEnvironment().withProperty("kasl.environment", kaslEnvironment)
                .withProperty("kasl.site.code", "demo")
                .withProperty("kasl.site.base-url", "https://www.example.org")
                .withProperty("kasl.files.dir", root.toString())
                .withProperty("kasl.media.base-url", "https://media.example.org")
                .withProperty(FileSettings.SIGNING_KEY_PROPERTY, FileSettings.DEVELOPMENT_SIGNING_KEY);
    }

    private static KaslProperties createProperties(MockEnvironment environment) {
        return Binder.get(environment)
                .bindOrCreate("kasl", KaslProperties.class);
    }

    @Nested
    @DisplayName("from 테스트")
    class FromTest {

        @Test
        @DisplayName("운영 환경에서 서명 키가 개발용 값이면 시작을 거부하고 오류 문장에 값을 넣지 않는다")
        void from_productionWithDevelopmentSigningKey_fails() {
            // Given
            MockEnvironment environment = createEnvironment("production");
            KaslProperties properties = createProperties(environment);

            // When & Then
            assertThatThrownBy(() -> FileSettings.from(properties, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(FileSettings.SIGNING_KEY_PROPERTY)
                    .hasMessageNotContaining(FileSettings.DEVELOPMENT_SIGNING_KEY);
        }

        @Test
        @DisplayName("개발 환경에서는 서명 키가 개발용 값이어도 뜬다")
        void from_developmentWithDevelopmentSigningKey_creates() {
            // Given
            MockEnvironment environment = createEnvironment("development");
            KaslProperties properties = createProperties(environment);

            // When
            FileSettings settings = FileSettings.from(properties, environment);

            // Then
            assertThat(settings).isNotNull();
        }
    }
}
