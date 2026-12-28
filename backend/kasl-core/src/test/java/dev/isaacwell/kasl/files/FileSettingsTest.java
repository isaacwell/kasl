package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.files.internal.FileSettings;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

/**
 * 파일 설정의 검증: 운영 환경에 꼭 있어야 하는 값과 한도끼리의 관계.
 */
class FileSettingsTest {

    @TempDir
    private Path root;

    private MockEnvironment createEnvironment(String kaslEnvironment) {
        return new MockEnvironment().withProperty("kasl.environment", kaslEnvironment)
                .withProperty("kasl.site.code", "demo")
                .withProperty("kasl.site.base-url", "https://www.example.org")
                .withProperty("kasl.files.dir", root.toString())
                .withProperty("kasl.media.base-url", "https://media.example.org")
                .withProperty("kasl.media.signing-key", "test-media-signing-key-0123456789abcdef");
    }

    private static KaslProperties createProperties(MockEnvironment environment) {
        return Binder.get(environment)
                .bindOrCreate("kasl", KaslProperties.class);
    }

    @Nested
    @DisplayName("from 테스트")
    class FromTest {

        @Test
        @DisplayName("기본 한도는 문서 20MB, 이미지 원본 25MB다")
        void from_defaults_usesDocumentAndImageLimits() {
            // Given
            MockEnvironment environment = createEnvironment("production");

            // When
            FileSettings settings = FileSettings.from(createProperties(environment), environment);

            // Then
            assertThat(new long[]{settings.documentMaxBytes(), settings.imageMaxBytes()})
                    .containsExactly(20L * 1024 * 1024, 25L * 1024 * 1024);
        }

        @Test
        @DisplayName("업로드 한도가 clamd의 StreamMaxLength 설정값보다 크면 시작을 거부한다")
        void from_uploadLimitAboveStreamMaxLength_fails() {
            // Given
            MockEnvironment environment = createEnvironment("production").withProperty("kasl.files.document-max-size",
                    "50MB");
            KaslProperties properties = createProperties(environment);

            // When & Then
            assertThatThrownBy(() -> FileSettings.from(properties, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.files.clamd.stream-max-length");
        }

        @Test
        @DisplayName("StreamMaxLength 설정값을 함께 올리면 큰 업로드 한도를 받는다")
        void from_uploadLimitWithRaisedStreamMaxLength_accepted() {
            // Given
            MockEnvironment environment = createEnvironment("production")
                    .withProperty("kasl.files.document-max-size", "50MB")
                    .withProperty("kasl.files.clamd.stream-max-length", "100MB");

            // When
            FileSettings settings = FileSettings.from(createProperties(environment), environment);

            // Then
            assertThat(settings.documentMaxBytes()).isEqualTo(50L * 1024 * 1024);
        }

        @Test
        @DisplayName("업로드 한도가 멀티파트 요청 한도보다 크면 시작을 거부한다(요청이 먼저 잘린다)")
        void from_uploadLimitAboveMultipartLimit_fails() {
            // Given
            MockEnvironment environment = createEnvironment("production")
                    .withProperty("spring.servlet.multipart.max-file-size", "10MB");
            KaslProperties properties = createProperties(environment);

            // When & Then
            assertThatThrownBy(() -> FileSettings.from(properties, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("spring.servlet.multipart.max-file-size");
        }

        @Test
        @DisplayName("운영 환경에 업로드 폴더 설정이 없으면 시작을 거부한다")
        void from_productionWithoutRoot_fails() {
            // Given
            MockEnvironment withoutRoot = new MockEnvironment().withProperty("kasl.environment", "production")
                    .withProperty("kasl.site.code", "demo")
                    .withProperty("kasl.media.base-url", "https://media.example.org");
            KaslProperties properties = createProperties(withoutRoot);

            // When & Then
            assertThatThrownBy(() -> FileSettings.from(properties, withoutRoot))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.files.dir");
        }

        @Test
        @DisplayName("운영 환경의 서명 키가 32자보다 짧으면 시작을 거부한다")
        void from_productionWithShortSigningKey_fails() {
            // Given
            MockEnvironment environment = createEnvironment("production").withProperty("kasl.media.signing-key",
                    "short-key");
            KaslProperties properties = createProperties(environment);

            // When & Then
            assertThatThrownBy(() -> FileSettings.from(properties, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.media.signing-key");
        }

        @Test
        @DisplayName("media 도메인이 사이트 주소와 같으면 시작을 거부한다")
        void from_mediaDomainSameAsSite_fails() {
            // Given
            MockEnvironment environment = createEnvironment("production").withProperty("kasl.media.base-url",
                    "https://www.example.org");
            KaslProperties properties = createProperties(environment);

            // When & Then
            assertThatThrownBy(() -> FileSettings.from(properties, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.media.base-url");
        }

        @Test
        @DisplayName("media 도메인에 경로를 적으면 시작을 거부한다(DB에는 도메인 없는 경로만 둔다)")
        void from_mediaDomainWithPath_fails() {
            // Given
            MockEnvironment environment = createEnvironment("production").withProperty("kasl.media.base-url",
                    "https://cdn.example.org/files");
            KaslProperties properties = createProperties(environment);

            // When & Then
            assertThatThrownBy(() -> FileSettings.from(properties, environment))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.media.base-url");
        }

        @Test
        @DisplayName("설정 값을 글자로 찍어도 서명 키는 나오지 않는다")
        void toString_withSigningKey_masksKey() {
            // Given
            MockEnvironment environment = createEnvironment("production");
            FileSettings settings = FileSettings.from(createProperties(environment), environment);

            // When
            String text = settings.toString() + createProperties(environment).media();

            // Then
            assertThat(text).doesNotContain("test-media-signing-key");
        }
    }
}
