package dev.isaacwell.kasl.html;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import dev.isaacwell.kasl.html.internal.ColorContrast;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 글자 색의 대비 계산과 테마용 보정. 값은 프론트의 {@code contrast.ts}와 같아야 한다.
 */
class ColorContrastTest {

    @Nested
    @DisplayName("contrast 테스트")
    class ContrastTest {

        @Test
        @DisplayName("검정과 흰색의 대비는 21:1이다")
        void contrast_blackOnWhite_is21() {
            // Given
            String black = "#000000";

            // When
            double contrast = ColorContrast.contrast(black, "#ffffff");

            // Then
            assertThat(contrast).isCloseTo(21.0, within(0.001));
        }

        @Test
        @DisplayName("#767676은 흰 배경에서 4.5:1을 겨우 넘는다")
        void contrast_boundaryGray_passesTextThreshold() {
            // Given
            String gray = "#767676";

            // When
            double contrast = ColorContrast.contrast(gray, "#ffffff");

            // Then
            assertThat(contrast).isBetween(ColorContrast.TEXT, 4.6);
        }

        @Test
        @DisplayName("색상 값의 형식이 아니면 예외다")
        void contrast_invalidHex_throws() {
            // Given
            String invalid = "red";

            // When, Then
            assertThatThrownBy(() -> ColorContrast.contrast(invalid, "#ffffff"))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("adjustForDark 테스트")
    class AdjustForDarkTest {

        @Test
        @DisplayName("어두운 배경에서 기준에 못 미치는 색은 밝기를 올려 기준을 넘긴다")
        void adjustForDark_darkColor_meetsThresholdOnDarkBackground() {
            // Given
            String darkRed = "#7a0010";

            // When
            String adjusted = ColorContrast.adjustForDark(darkRed, ColorContrast.TEXT,
                    ColorContrast.DEFAULT_DARK_BACKGROUND);

            // Then
            assertThat(ColorContrast.contrast(adjusted, ColorContrast.DEFAULT_DARK_BACKGROUND))
                    .isGreaterThanOrEqualTo(ColorContrast.TEXT);
        }

        @Test
        @DisplayName("이미 기준을 넘는 색은 그대로 둔다")
        void adjustForDark_alreadyReadable_isUnchanged() {
            // Given
            String lightYellow = "#ffee88";

            // When
            String adjusted = ColorContrast.adjustForDark(lightYellow, ColorContrast.TEXT,
                    ColorContrast.DEFAULT_DARK_BACKGROUND);

            // Then
            assertThat(adjusted).isEqualTo(lightYellow);
        }

        @Test
        @DisplayName("보정한 값도 #rrggbb 형식이다")
        void adjustForDark_darkColor_returnsHex() {
            // Given
            String navy = "#000080";

            // When
            String adjusted = ColorContrast.adjustForDark(navy, ColorContrast.TEXT,
                    ColorContrast.DEFAULT_DARK_BACKGROUND);

            // Then
            assertThat(ColorContrast.isHex(adjusted)).isTrue();
        }

        @ParameterizedTest
        @CsvSource({"#000000,#868686", "#b42318,#e65545", "#1a3c8f,#5881db", "#7a0010,#d6615c", "#000080,#4a7ef6"})
        @DisplayName("OKLCH 밝기만 올린 값이 에디터(contrast.ts)와 같다")
        void adjustForDark_samples_matchEditor(String color, String expected) {
            // When: 같은 표를 프론트의 editor-rules.test.ts가 비교한다
            String adjusted = ColorContrast.adjustForDark(color, ColorContrast.TEXT,
                    ColorContrast.DEFAULT_DARK_BACKGROUND);

            // Then
            assertThat(adjusted).isEqualTo(expected);
        }

        @Test
        @DisplayName("바탕이 여럿이면 가장 낮은 대비가 기준을 넘을 때까지 올린다")
        void adjustForDark_severalBackgrounds_meetsAll() {
            // When
            String adjusted = ColorContrast.adjustForDark("#b3261e", ColorContrast.TEXT, "#1b1c1f", "#26272c",
                    "#131417", "#3b1f1e");

            // Then
            assertThat(adjusted).isEqualTo("#ef6152");
        }
    }

    @Nested
    @DisplayName("adjustForLight 테스트")
    class AdjustForLightTest {

        @Test
        @DisplayName("밝은 바탕과 기준에 못 미치는 색은 밝기를 내려 기준을 넘긴다")
        void adjustForLight_paleColor_meetsThreshold() {
            // When
            String adjusted = ColorContrast.adjustForLight("#6fcf97", ColorContrast.TEXT, "#ffffff", "#f1f3f6");

            // Then
            assertThat(ColorContrast.contrast(adjusted, "#f1f3f6")).isGreaterThanOrEqualTo(ColorContrast.TEXT);
            assertThat(ColorContrast.contrast(adjusted, "#ffffff")).isGreaterThanOrEqualTo(ColorContrast.TEXT);
        }
    }

    @Nested
    @DisplayName("fillFor 테스트")
    class FillForTest {

        @ParameterizedTest
        @CsvSource({"#177245,#2f8456", "#b3261e,#cf4337", "#1d5fd1,#2f70e4"})
        @DisplayName("흰 글자와 4.5:1을 지키는 가장 밝은 값이다")
        void fillFor_white_brightestReadable(String color, String expected) {
            // When
            String fill = ColorContrast.fillFor(color, "#ffffff", ColorContrast.TEXT);

            // Then
            assertThat(fill).isEqualTo(expected);
            assertThat(ColorContrast.contrast(fill, "#ffffff")).isGreaterThanOrEqualTo(ColorContrast.TEXT);
            assertThat(ColorContrast.contrast(ColorContrast.shiftLightness(fill, 0.01), "#ffffff"))
                    .isLessThan(ColorContrast.TEXT);
        }
    }

    @Nested
    @DisplayName("difference 테스트")
    class DifferenceTest {

        @Test
        @DisplayName("같은 색은 0이고 거의 같은 색은 작고 다른 색은 크다")
        void difference_sameSimilarDifferent_growsWithDistance() {
            // When / Then
            assertThat(ColorContrast.difference("#177245", "#177245")).isZero();
            assertThat(ColorContrast.difference("#177245", "#187346")).isLessThan(0.1);
            assertThat(ColorContrast.difference("#177245", "#c2410c")).isGreaterThan(0.1);
        }
    }
}
