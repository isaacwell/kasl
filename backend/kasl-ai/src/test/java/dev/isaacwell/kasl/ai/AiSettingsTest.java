package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Period;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.util.unit.DataSize;

/**
 * 사이트 설정의 AI 값: 횟수 한도는 정해 둔 범위 안에서만 바꾸고, 설정 파일의 값이 처음 값이다.
 */
class AiSettingsTest {

    private static AiProperties createProperties(int adminDaily, int ipPerMinute) {
        return new AiProperties(true, "fake", "m", null, Duration.ofSeconds(60), 2, adminDaily, Period.ofMonths(13),
                DataSize.ofMegabytes(3), Map.of(), false, false,
                new AiProperties.Translation(List.of(new AiProperties.GlossaryTerm("교회",
                        Map.of("en", "church"))), List.of("기관")),
                new AiProperties.AdminAssistant(false, null, null, 6,
                        40, 2000, 3000, Duration.ofMinutes(30), Duration.ofMinutes(10)),
                new AiProperties.VisitorAssistant(false, null, null, null, null, null, null, null, null, null, 3, 10,
                        500, 800, Duration.ofMinutes(15), ipPerMinute, 30, 20, 300),
                new AiProperties.Transfer(null, null, null, null, null, null, null, null, null));
    }

    @Nested
    @DisplayName("생성 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("설정 파일의 값이 각 한도 키의 처음 값이다")
        void constructor_properties_becomeDefaults() {
            // Given
            AiProperties properties = createProperties(50, 5);

            // When
            AiSettings settings = new AiSettings(properties);

            // Then
            assertThat(List.of(settings.adminDailyRequests()
                    .defaultValue(),
                    settings.visitorPerMinute()
                            .defaultValue(),
                    settings.adminMaxMessages()
                            .defaultValue()))
                    .containsExactly(50L, 5L, 40L);
        }

        @Test
        @DisplayName("설정 파일의 값이 정해 둔 범위 밖이면 시작하지 않는다")
        void constructor_outOfRange_throws() {
            // Given
            AiProperties properties = createProperties(50, 500);

            // When, Then
            assertThatThrownBy(() -> new AiSettings(properties)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("한도 키는 최고관리자만 사유와 함께 바꾸고, 범위 밖의 값은 거부한다")
        void limitKeys_superAdminWithReason_rejectOutOfRange() {
            // Given
            AiSettings settings = new AiSettings(createProperties(50, 5));

            // When
            String tooMany = settings.visitorPerMinute()
                    .validate(61L);
            String fine = settings.visitorPerMinute()
                    .validate(60L);

            // Then
            assertThat(List.of(String.valueOf(settings.visitorPerMinute()
                    .access()
                    .superAdminOnly()), String.valueOf(
                            settings.visitorPerMinute()
                                    .requiresReason()),
                    String.valueOf(tooMany), String.valueOf(fine))).containsExactly("true",
                            "true", "kasl.ai.error.limit-range.1-60", "null");
        }

        @Test
        @DisplayName("용어집의 처음 값은 설정 파일이고, 고치는 권한은 용어집 메뉴의 UPDATE다")
        void glossary_defaultsAndAccess_comeFromPropertiesAndMenu() {
            // Given
            AiSettings settings = new AiSettings(createProperties(50, 5));

            // When
            AiGlossary glossary = settings.glossary()
                    .defaultValue();

            // Then
            assertThat(List.of(glossary.terms()
                    .getFirst()
                    .term(), String.valueOf(glossary.keep()),
                    String.valueOf(settings.glossary()
                            .access()
                            .permission())))
                    .containsExactly("교회", "[기관]", "ai-glossary:UPDATE");
        }
    }

    @Nested
    @DisplayName("AiGlossary.TYPE 테스트")
    class GlossaryTypeTest {

        @Test
        @DisplayName("용어집은 JSON으로 저장했다가 그대로 읽는다")
        void type_roundTrip_keepsTermsAndKeep() {
            // Given
            AiGlossary glossary = new AiGlossary(List.of(new AiGlossary.Term("예배", Map.of("en", "worship"))), List
                    .of("회사 이름"));

            // When
            AiGlossary read = AiGlossary.TYPE.fromJson(AiGlossary.TYPE.toJson(glossary));

            // Then
            assertThat(read).isEqualTo(glossary);
        }

        @Test
        @DisplayName("언어 코드가 틀렸거나 너무 긴 말은 거부한다")
        void problem_badEntries_returnsMessageKey() {
            // Given
            AiGlossary badLocale = new AiGlossary(List.of(new AiGlossary.Term("예배", Map.of("English", "worship"))),
                    List.of());
            AiGlossary longKeep = new AiGlossary(List.of(), List.of("가".repeat(101)));

            // When, Then
            assertThat(List.of(String.valueOf(badLocale.problem()), String.valueOf(longKeep.problem())))
                    .containsExactly("kasl.ai.error.glossary.translation", "kasl.ai.error.glossary.keep");
        }
    }

    @Nested
    @DisplayName("이미지 크기 한도 테스트")
    class ImageMaxSizeTest {

        private static AiProperties bind(Map<String, String> values) {
            return new Binder(new MapConfigurationPropertySource(values)).bindOrCreate("kasl.ai", AiProperties.class);
        }

        @Test
        @DisplayName("적지 않으면 3MB다")
        void imageMaxSize_default_isThreeMegabytes() {
            // Given
            Map<String, String> values = Map.of();

            // When
            AiProperties properties = bind(values);

            // Then
            assertThat(properties.imageMaxSize()).isEqualTo(DataSize.ofMegabytes(3));
        }

        @Test
        @DisplayName("상한인 5MB는 받는다")
        void imageMaxSize_atLimit_isAccepted() {
            // Given
            Map<String, String> values = Map.of("kasl.ai.image-max-size", "5MB");

            // When
            AiProperties properties = bind(values);

            // Then
            assertThat(properties.imageMaxSize()).isEqualTo(DataSize.ofMegabytes(5));
        }

        @ParameterizedTest
        @ValueSource(strings = {"0B", "6MB"})
        @DisplayName("0이거나 5MB보다 크면 받지 않는다")
        void imageMaxSize_outOfRange_fails(String size) {
            // Given
            Map<String, String> values = Map.of("kasl.ai.image-max-size", size);

            // When & Then
            assertThatThrownBy(() -> bind(values)).rootCause()
                    .hasMessageContaining("kasl.ai.image-max-size");
        }
    }
}
