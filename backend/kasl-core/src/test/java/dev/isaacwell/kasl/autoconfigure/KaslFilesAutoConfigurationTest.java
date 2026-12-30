package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.files.EicarOnlyScanner;
import dev.isaacwell.kasl.files.ImageFormat;
import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.ImageTransform;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.ScanResult;
import dev.isaacwell.kasl.files.internal.ClamdScanner;
import dev.isaacwell.kasl.files.internal.ImageLimits;
import dev.isaacwell.kasl.files.internal.ImgproxyImageProcessor;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.mock.env.MockEnvironment;

/**
 * 악성프로그램 검사기의 선택과 운영 환경의 시작 검사.
 */
class KaslFilesAutoConfigurationTest {

    private static KaslProperties createProperties(String kaslEnvironment, String... extra) {
        MockEnvironment environment = new MockEnvironment().withProperty("kasl.environment", kaslEnvironment)
                .withProperty("kasl.site.code", "demo");
        for (int i = 0; i < extra.length; i += 2) {
            environment.setProperty(extra[i], extra[i + 1]);
        }
        return Binder.get(environment)
                .bindOrCreate("kasl", KaslProperties.class);
    }

    @Nested
    @DisplayName("malwareScanner 테스트")
    class MalwareScannerTest {

        @Test
        @DisplayName("유닉스 소켓 설정이 있으면 clamd 검사기를 쓴다")
        void malwareScanner_socketConfigured_usesClamd() {
            // Given
            KaslProperties properties = createProperties("production", "kasl.files.clamd.socket",
                    "/run/clamav/clamd.ctl");

            // When
            MalwareScanner scanner = new KaslFilesAutoConfiguration().malwareScanner(properties);

            // Then
            assertThat(scanner).isInstanceOf(ClamdScanner.class);
        }

        @Test
        @DisplayName("TCP 설정이 있으면 clamd 검사기를 쓴다")
        void malwareScanner_hostConfigured_usesClamd() {
            // Given
            KaslProperties properties = createProperties("development", "kasl.files.clamd.host", "127.0.0.1");

            // When
            MalwareScanner scanner = new KaslFilesAutoConfiguration().malwareScanner(properties);

            // Then
            assertThat(scanner).isInstanceOf(ClamdScanner.class);
        }

        @Test
        @DisplayName("개발 환경에서 clamd 설정이 없으면 EICAR만 잡는 테스트용 검사기를 쓴다")
        void malwareScanner_developmentWithoutClamd_usesEicarOnly() {
            // Given
            KaslProperties properties = createProperties("development");

            // When
            MalwareScanner scanner = new KaslFilesAutoConfiguration().malwareScanner(properties);

            // Then
            assertThat(scanner).isInstanceOf(EicarOnlyScanner.class);
        }

        @Test
        @DisplayName("운영 환경에서 clamd 설정이 없으면 시작을 거부한다")
        void malwareScanner_productionWithoutClamd_fails() {
            // Given
            KaslProperties properties = createProperties("production");

            // When & Then
            assertThatThrownBy(() -> new KaslFilesAutoConfiguration().malwareScanner(properties))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.files.clamd.socket");
        }

        @Test
        @DisplayName("소켓과 TCP를 함께 적으면 시작을 거부한다")
        void malwareScanner_socketAndHost_fails() {
            // Given
            KaslProperties properties = createProperties("production", "kasl.files.clamd.socket",
                    "/run/clamav/clamd.ctl", "kasl.files.clamd.host", "127.0.0.1");

            // When & Then
            assertThatThrownBy(() -> new KaslFilesAutoConfiguration().malwareScanner(properties))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("malwareScannerValidator 테스트")
    class MalwareScannerValidatorTest {

        @Test
        @DisplayName("운영 환경에 테스트용 검사기 빈이 등록돼 있으면 시작을 거부한다")
        void malwareScannerValidator_productionWithFakeScanner_fails() {
            // Given
            KaslProperties properties = createProperties("production");
            SmartInitializingSingleton validator = new KaslFilesAutoConfiguration()
                    .malwareScannerValidator(new FakeMalwareScanner(), properties);

            // When & Then
            assertThatThrownBy(validator::afterSingletonsInstantiated).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("테스트 전용");
        }

        @Test
        @DisplayName("운영 환경에 사이트가 만든 다른 검사기(테스트 전용이라고 밝히지 않음)가 등록돼 있으면 받는다")
        void malwareScannerValidator_productionWithSiteScanner_passes() {
            // Given
            KaslProperties properties = createProperties("production");
            MalwareScanner siteScanner = content -> ScanResult.unavailable("시험: 자체 백신에 닿지 않음");
            SmartInitializingSingleton validator = new KaslFilesAutoConfiguration()
                    .malwareScannerValidator(siteScanner, properties);

            // When & Then
            assertThatCode(validator::afterSingletonsInstantiated).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("개발 환경에서는 테스트용 검사기로 시작한다")
        void malwareScannerValidator_developmentWithFakeScanner_passes() {
            // Given
            KaslProperties properties = createProperties("development");
            FakeMalwareScanner scanner = new FakeMalwareScanner();
            SmartInitializingSingleton validator = new KaslFilesAutoConfiguration().malwareScannerValidator(scanner,
                    properties);

            // When
            validator.afterSingletonsInstantiated();

            // Then
            assertThat(scanner.scanned()).isZero();
        }
    }

    @Nested
    @DisplayName("imageProcessor 테스트")
    class ImageProcessorTest {

        @Test
        @DisplayName("운영 환경에서 imaging 주소가 없으면 시작을 거부한다")
        void imageProcessor_productionWithoutBaseUrl_fails() {
            // Given
            KaslProperties properties = createProperties("production");

            // When & Then
            assertThatThrownBy(
                    () -> new KaslFilesAutoConfiguration().imageProcessor(properties, new SimpleDriverDataSource(),
                            Clock.systemUTC()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.imaging.base-url");
        }

        @Test
        @DisplayName("운영 환경에서 원본을 가지러 올 앱 주소가 없으면 시작을 거부한다")
        void imageProcessor_productionWithoutSourceBaseUrl_fails() {
            // Given
            KaslProperties properties = createProperties("production", "kasl.imaging.base-url",
                    "http://imaging:8080");

            // When & Then
            assertThatThrownBy(
                    () -> new KaslFilesAutoConfiguration().imageProcessor(properties, new SimpleDriverDataSource(),
                            Clock.systemUTC()))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.imaging.source-base-url");
        }

        @Test
        @DisplayName("개발 환경에서 imaging 주소가 없으면 쓸 수 없는 처리기로 시작한다")
        void imageProcessor_developmentWithoutBaseUrl_isUnavailable() {
            // Given
            KaslProperties properties = createProperties("development");

            // When
            ImageProcessor processor = new KaslFilesAutoConfiguration().imageProcessor(properties,
                    new SimpleDriverDataSource(), Clock.systemUTC());

            // Then
            assertThat(processor.available()).isFalse();
        }

        @Test
        @DisplayName("개발 환경에서 이미지 처리기 설정이 없을 때 쓰는 처리기는 테스트 전용이다(운영에는 나갈 수 없다)")
        void imageProcessor_developmentWithoutBaseUrl_isTestOnly() {
            // Given
            KaslProperties properties = createProperties("development");

            // When
            ImageProcessor processor = new KaslFilesAutoConfiguration().imageProcessor(properties,
                    new SimpleDriverDataSource(), Clock.systemUTC());

            // Then
            assertThat(processor.testOnly()).isTrue();
        }

        @Test
        @DisplayName("imaging 주소가 있으면 imgproxy 처리기를 쓴다")
        void imageProcessor_baseUrlConfigured_usesImgproxy() {
            // Given
            KaslProperties properties = createProperties("production", "kasl.imaging.base-url",
                    "http://imaging:8080", "kasl.imaging.source-base-url", "http://app:8081");

            // When
            ImageProcessor processor = new KaslFilesAutoConfiguration().imageProcessor(properties,
                    new SimpleDriverDataSource(), Clock.systemUTC());

            // Then
            assertThat(processor).isInstanceOf(ImgproxyImageProcessor.class);
        }
    }

    @Nested
    @DisplayName("imageProcessorValidator 테스트")
    class ImageProcessorValidatorTest {

        @Test
        @DisplayName("운영 환경에 테스트용 처리기 빈이 등록돼 있으면 시작을 거부한다")
        void imageProcessorValidator_productionWithFakeProcessor_fails() {
            // Given
            KaslProperties properties = createProperties("production");
            SmartInitializingSingleton validator = new KaslFilesAutoConfiguration()
                    .imageProcessorValidator(new FakeImageProcessor(), properties);

            // When & Then
            assertThatThrownBy(validator::afterSingletonsInstantiated).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("테스트 전용");
        }

        @Test
        @DisplayName("운영 환경에 사이트가 만든 다른 처리기(테스트 전용이라고 밝히지 않음)가 등록돼 있으면 받는다")
        void imageProcessorValidator_productionWithSiteProcessor_passes() {
            // Given
            KaslProperties properties = createProperties("production");
            ImageProcessor siteProcessor = new ImageProcessor() {

                @Override
                public boolean available() {
                    return true;
                }

                @Override
                public Rendered render(Source source, ImageTransform transform, Path target) {
                    throw new ImageProcessingException(ImageProcessingException.Reason.UNAVAILABLE, "시험: 처리하지 않음");
                }
            };
            SmartInitializingSingleton validator = new KaslFilesAutoConfiguration()
                    .imageProcessorValidator(siteProcessor, properties);

            // When & Then
            assertThatCode(validator::afterSingletonsInstantiated).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("imageSlots 테스트")
    class ImageSlotsTest {

        @Test
        @DisplayName("yaml의 슬롯 변경(값 변경, 끄기, 추가)을 읽어 슬롯을 만든다")
        void imageSlots_configured_appliesChanges() {
            // Given
            KaslProperties properties = createProperties("development", "kasl.image-slots.hero.display-width", "1440",
                    "kasl.image-slots.portrait.enabled", "false", "kasl.image-slots.program-logo.display-width", "320",
                    "kasl.image-slots.program-logo.aspect", "1:1", "kasl.image-slots.program-logo.format", "png");

            // When
            ImageSlots slots = new KaslFilesAutoConfiguration().imageSlots(properties);

            // Then
            assertThat(slots.all()).extracting(ImageSlot::name, ImageSlot::displayWidth, ImageSlot::format)
                    .containsExactly(tuple("hero", 1440, ImageFormat.JPEG), tuple("content", 760, ImageFormat.JPEG),
                            tuple("gallery", 1024, ImageFormat.JPEG), tuple("logo", 400, ImageFormat.PNG),
                            tuple("program-logo", 320, ImageFormat.PNG));
        }

        @Test
        @DisplayName("content 슬롯을 끄는 설정이면 시작을 거부한다")
        void imageSlots_contentDisabled_fails() {
            // Given
            KaslProperties properties = createProperties("development", "kasl.image-slots.content.enabled", "false");

            // When & Then
            assertThatThrownBy(() -> new KaslFilesAutoConfiguration().imageSlots(properties))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("imageLimits 테스트")
    class ImageLimitsTest {

        @Test
        @DisplayName("한도를 적지 않으면 standard 기준값이다")
        void imageLimits_default_isStandard() {
            // Given
            KaslProperties properties = createProperties("development");

            // When
            ImageLimits limits = new KaslFilesAutoConfiguration().imageLimits(properties);

            // Then
            assertThat(limits).isEqualTo(ImageLimits.STANDARD);
        }

        @Test
        @DisplayName("large 서버는 점진적 JPEG 한도를 설정으로 올린다")
        void imageLimits_progressiveRaised_usesConfiguredValue() {
            // Given
            KaslProperties properties = createProperties("development",
                    "kasl.imaging.limits.progressive-jpeg-pixels", "32000000");

            // When
            ImageLimits limits = new KaslFilesAutoConfiguration().imageLimits(properties);

            // Then
            assertThat(limits.progressiveJpegPixels()).isEqualTo(32_000_000L);
        }
    }
}
