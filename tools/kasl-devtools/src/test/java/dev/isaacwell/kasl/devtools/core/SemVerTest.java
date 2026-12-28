package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SemVerTest {

    @Nested
    @DisplayName("compareTo 테스트")
    class CompareToTest {

        @Test
        @DisplayName("SemVer 순서: 프리릴리스가 있는 버전이 앞이고, SNAPSHOT·rc·숫자 식별자·식별자 수를 규칙대로 비교한다")
        void compareTo_semverOrder() {
            // Given
            List<String> expected = List.of("0.1.0", "0.2.0-SNAPSHOT", "0.2.0-alpha", "0.2.0-alpha.1",
                    "0.2.0-alpha.beta",
                    "0.2.0-rc.1", "0.2.0-rc.2", "0.2.0-rc.10", "0.2.0", "0.2.1", "0.10.0", "1.0.0");
            List<String> shuffled = new ArrayList<>(expected);
            Collections.reverse(shuffled);

            // When
            shuffled.sort((a, b) -> SemVer.compare(a, b));

            // Then
            assertThat(shuffled).isEqualTo(expected);
        }

        @Test
        @DisplayName("빌드 정보(+…)는 순서에 쓰지 않는다")
        void compareTo_buildMetadata_ignored() {
            // When, Then
            assertThat(SemVer.compare("1.0.0+abc", "1.0.0")).isZero();
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @ParameterizedTest
        @ValueSource(strings = {"1.0", "01.0.0", "1.0.0-", "latest", "1.0.0-rc..1", "v1.0.0"})
        @DisplayName("SemVer가 아닌 버전은 거부한다")
        void parse_invalid_throws(String text) {
            // When, Then
            assertThat(SemVer.tryParse(text)).isNull();
            assertThatThrownBy(() -> SemVer.parse(text)).isInstanceOf(IllegalArgumentException.class);
        }
    }
}
