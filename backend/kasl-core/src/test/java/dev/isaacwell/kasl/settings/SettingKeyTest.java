package dev.isaacwell.kasl.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.compliance.ComplianceCheck;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SettingKeyTest {

    private enum Color {
        RED, BLUE
    }

    @Nested
    @DisplayName("builder 테스트")
    class BuilderTest {

        @Test
        @DisplayName("키 이름에 대문자나 공백이 있으면 만들 수 없다")
        void builder_invalidName_throws() {
            // Given
            String name = "Test Key";

            // When & Then
            assertThatThrownBy(() -> SettingKey.builder(name, SettingTypes.STRING, ""))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("설정 화면이 그릴 수 없는 형식은 고치는 화면을 적거나 내부용이어야 만들 수 있다")
        void builder_jsonFormatWithoutScreen_throws() {
            // Given
            SettingType<String> custom = new SettingType<>() {

                @Override
                public Object toJson(String value) {
                    return value;
                }

                @Override
                public String fromJson(Object json) {
                    return String.valueOf(json);
                }
            };

            // When & Then
            assertThatThrownBy(() -> SettingKey.builder("site.custom", custom, "")
                    .build()).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("site.custom")
                    .hasMessageContaining("screen(");
            assertThat(SettingKey.builder("site.custom", custom, "")
                    .screen("/custom")
                    .build()
                    .screen()).isEqualTo("/custom");
        }

        @Test
        @DisplayName("권한을 적지 않으면 최고관리자 전용이다")
        void builder_noAccess_defaultsToSuperAdminOnly() {
            // Given
            SettingKey<String> key = SettingKey.builder("test.key", SettingTypes.STRING, "")
                    .build();

            // When
            SettingAccess access = key.access();

            // Then
            assertThat(access.superAdminOnly()).isTrue();
        }

        @Test
        @DisplayName("기본값이 법정 기준보다 느슨한 키는 만들 수 없다")
        void builder_defaultViolatesCompliance_throws() {
            // Given
            SettingKey.Builder<Duration> builder = SettingKey
                    .builder("test.idle-timeout", SettingTypes.DURATION, Duration.ofHours(1))
                    .compliance(value -> List.of(ComplianceCheck.atMost("test.idle-timeout", "R-SAFE 제6조 ④", value,
                            Duration.ofMinutes(15))));

            // When & Then
            assertThatThrownBy(builder::build).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("SettingTypes 테스트")
    class SettingTypesTest {

        @Test
        @DisplayName("시간은 ISO 8601 글자로 저장하고 다시 읽는다")
        void duration_roundTrip_returnsSameValue() {
            // Given
            Object json = SettingTypes.DURATION.toJson(Duration.ofMinutes(15));

            // When
            Duration value = SettingTypes.DURATION.fromJson(json);

            // Then
            assertThat(json).isEqualTo("PT15M");
            assertThat(value).isEqualTo(Duration.ofMinutes(15));
        }

        @Test
        @DisplayName("enum은 이름으로 저장하고 다시 읽는다")
        void enumOf_roundTrip_returnsSameValue() {
            // Given
            SettingType<Color> type = SettingTypes.enumOf(Color.class);

            // When
            Color value = type.fromJson(type.toJson(Color.BLUE));

            // Then
            assertThat(value).isEqualTo(Color.BLUE);
        }

        @Test
        @DisplayName("목록은 항목마다 형식을 적용해 저장하고 다시 읽는다")
        void listOf_roundTrip_returnsSameValue() {
            // Given
            SettingType<List<Long>> type = SettingTypes.listOf(SettingTypes.LONG);

            // When
            List<Long> value = type.fromJson(List.of(1, 2L));

            // Then
            assertThat(value).containsExactly(1L, 2L);
        }

        @Test
        @DisplayName("형식에 맞지 않는 저장 값은 읽기를 거부한다")
        void fromJson_wrongJsonType_throws() {
            // Given
            Object json = "글자";

            // When & Then
            assertThatThrownBy(() -> SettingTypes.BOOLEAN.fromJson(json)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
