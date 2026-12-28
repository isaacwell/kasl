package dev.isaacwell.kasl.repotools.doctor;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VersionRangeTest {

    @Nested
    @DisplayName("satisfies 테스트")
    class SatisfiesTest {

        @ParameterizedTest
        @CsvSource({"v24.23.0, >=22.12.0 <25, true", "v22.12.0, >=22.12.0 <25, true", "v22.11.9, >=22.12.0 <25, false",
                "v25.0.0, >=22.12.0 <25, false", "11.21.3, >=10, true", "9.8.1, >=10, false",
                "v24.1.0, 22 || 24, true", "v23.1.0, 22 || 24, false", "v24.23.0, 24.23.0, true"})
        @DisplayName("package.json engines의 비교·대안·버전 하나를 비교한다")
        void satisfies_engineRanges(String version, String range, boolean expected) {
            // When
            Boolean result = VersionRange.satisfies(version, range);

            // Then
            assertThat(result).isEqualTo(expected);
        }

        @ParameterizedTest
        @CsvSource({"nightly, >=10", "v24.1.0, ^24", "v24.1.0, 24.x"})
        @DisplayName("버전이나 조건을 읽지 못하면 판단하지 않는다(null)")
        void satisfies_unknown_null(String version, String range) {
            // When, Then
            assertThat(VersionRange.satisfies(version, range)).isNull();
        }
    }
}
