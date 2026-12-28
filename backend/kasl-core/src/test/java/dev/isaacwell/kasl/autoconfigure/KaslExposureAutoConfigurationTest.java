package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.exposure.ExposureSource;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.testapp.TestExposureSources;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class KaslExposureAutoConfigurationTest {

    @Nested
    @DisplayName("requireDistinctTypes 테스트")
    class RequireDistinctTypesTest {

        @Test
        @DisplayName("노출 점검 종류의 이름이 겹치면 거부하고 이름을 알린다")
        void requireDistinctTypes_duplicate_throws() {
            // Given
            List<ExposureSource> sources = List.of(new TestExposureSources.Notes(), new TestExposureSources.Notes());

            // When, Then
            assertThatThrownBy(() -> KaslExposureAutoConfiguration.requireDistinctTypes(new ContentTypes(List.of()),
                    sources)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(TestExposureSources.Notes.TYPE);
        }

        @Test
        @DisplayName("이름이 다르면 통과한다")
        void requireDistinctTypes_distinct_passes() {
            // Given
            List<ExposureSource> sources = List.of(new TestExposureSources.Notes());

            // When, Then
            assertThatCode(() -> KaslExposureAutoConfiguration.requireDistinctTypes(new ContentTypes(List.of()),
                    sources)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("requireNames 테스트")
    class RequireNamesTest {

        private final StaticMessageSource messages = new StaticMessageSource();

        @Test
        @DisplayName("표시 이름의 문구가 없으면 거부하고 종류와 없는 키를 알린다")
        void requireNames_missingMessage_throws() {
            // Given
            ExposureSource source = new TestExposureSources.Notes();

            // When, Then
            assertThatThrownBy(() -> KaslExposureAutoConfiguration.requireNames(List.of(source), messages))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining(TestExposureSources.Notes.TYPE)
                    .hasMessageContaining(source.nameKey());
        }

        @Test
        @DisplayName("종류의 이름이 규칙에 맞지 않으면 거부한다")
        void requireNames_invalidType_throws() {
            // Given
            ExposureSource source = mock();
            when(source.type()).thenReturn("Club_Post");

            // When, Then
            assertThatThrownBy(() -> KaslExposureAutoConfiguration.requireNames(List.of(source), messages))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("Club_Post");
        }

        @Test
        @DisplayName("이름이 규칙에 맞고 문구가 있으면 통과한다")
        void requireNames_valid_passes() {
            // Given
            ExposureSource source = new TestExposureSources.Notes();
            messages.addMessage(source.nameKey(), KaslLocales.ADMIN_LOCALE, "메모");

            // When, Then
            assertThatCode(() -> KaslExposureAutoConfiguration.requireNames(List.of(source), messages))
                    .doesNotThrowAnyException();
        }
    }
}
