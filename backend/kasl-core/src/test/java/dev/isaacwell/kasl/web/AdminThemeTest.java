package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.html.internal.ColorContrast;
import dev.isaacwell.kasl.web.internal.AdminTheme;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 관리자 화면의 대표 색 계산: 두 테마에서 버튼 글자 4.5:1, 대표 색과 바탕 3:1, 선택 바탕 위의 글자 4.5:1, 링크 4.5:1, 초점 3:1을 지키고, 못 지키는 색은 이유와 제안 색을 준다.
 */
class AdminThemeTest {

    @Nested
    @DisplayName("palette 테스트")
    class PaletteTest {

        @Test
        @DisplayName("기본 녹색은 문제가 없고 밝은 테마의 대표 색은 고른 색 그대로다")
        void palette_defaultGreen_noProblem() {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY);

            // Then
            assertThat(palette.problems()).isEmpty();
            assertThat(palette.suggestion()).isNull();
            assertThat(palette.light()
                    .primary()).isEqualTo(AdminTheme.DEFAULT_PRIMARY);
            assertThat(palette.light()
                    .onPrimary()).isEqualTo("#ffffff");
        }

        @ParameterizedTest
        @ValueSource(strings = {"#177245", "#0b57d0", "#7a1fa2", "#b3261e", "#000000", "#4f674f", "#8a5a00",
                "#005f73"})
        @DisplayName("쓸 수 있는 색이면 두 테마 모두 대비 기준을 지킨다")
        void palette_usableColor_meetsContrastInBothThemes(String color) {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(color);

            // Then
            assertThat(palette.problems()).as("문제")
                    .isEmpty();
            assertContrast(palette.light(), AdminTheme.LIGHT);
            assertContrast(palette.dark(), AdminTheme.DARK);
        }

        @ParameterizedTest
        @ValueSource(strings = {"#a0d0a0", "#ffd400", "#ffffff", "#8ab4f8"})
        @DisplayName("밝은 바탕과 3:1에 못 미치면 이유와 같은 색상의 더 진한 제안 색을 준다. 제안 색은 쓸 수 있다")
        void palette_paleColor_reportsProblemAndUsableSuggestion(String color) {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(color);

            // Then
            assertThat(palette.problems()).extracting(AdminTheme.Problem::code)
                    .containsExactly(AdminTheme.Problem.LIGHT_BACKGROUND);
            assertThat(palette.problems()
                    .get(0)
                    .ratio()).isLessThan(AdminTheme.UI);
            String suggestion = palette.suggestion();
            assertThat(suggestion != null && AdminTheme.usable(suggestion)).as("쓸 수 있는 제안 색")
                    .isTrue();
        }

        @Test
        @DisplayName("어두운 테마의 기본 녹색은 채움과 표시로 나뉜다(채움 #2f8456 + 흰 글자, 표시 #3c9061)")
        void palette_defaultGreen_splitsDarkFillAndDisplay() {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY);

            // Then
            assertThat(palette.dark()
                    .fill() + " "
                    + palette.dark()
                            .onFill()
                    + " "
                    + palette.dark()
                            .primary())
                    .isEqualTo("#2f8456 #ffffff #3c9061");
            assertThat(palette.light()
                    .fill()).isEqualTo(palette.light()
                            .primary());
        }

        @Test
        @DisplayName("링크와 초점의 기본값은 대표 색이다")
        void palette_default_linkAndFocusFollowPrimary() {
            // When
            AdminTheme.Palette palette = AdminTheme.palette("#1d5fd1");

            // Then
            assertThat(palette.light()
                    .link() + " "
                    + palette.light()
                            .focus()
                    + " "
                    + palette.dark()
                            .focus())
                    .isEqualTo("#1d5fd1 #1d5fd1 " + palette.dark()
                            .primary());
        }

        @ParameterizedTest
        @ValueSource(strings = {"#6fcf97", "#0b2a18", "#ffffff", "#7a1fa2"})
        @DisplayName("어두운 테마 대표 색을 따로 고르면 그 색에서 계산하고 대비 기준을 지킨다. 밝은 테마는 바뀌지 않는다")
        void palette_darkOverride_computedFromOverride(String dark) {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY, dark, null);

            // Then
            assertThat(palette.darkColor()).isEqualTo(dark);
            assertThat(palette.light()).isEqualTo(AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY)
                    .light());
            assertContrast(palette.dark(), AdminTheme.DARK);
        }

        @ParameterizedTest
        @ValueSource(strings = {"#c2410c", "#0b57d0", "#7a1fa2", "#000000"})
        @DisplayName("초점 색을 따로 고르면 두 테마에서 쓰이고 선택 바탕을 다시 골라 대비 기준을 지킨다")
        void palette_focusOverride_usedAndContrastKept(String focus) {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY, null, focus);

            // Then
            assertThat(palette.problems()).isEmpty();
            assertThat(palette.light()
                    .focus()).isEqualTo(focus);
            assertContrast(palette.light(), AdminTheme.LIGHT);
            assertContrast(palette.dark(), AdminTheme.DARK);
        }

        @Test
        @DisplayName("밝은 바탕과 3:1에 못 미치는 초점 색은 이유와 쓸 수 있는 제안 색을 준다")
        void palette_paleFocus_problemAndSuggestion() {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY, null, "#ffd400");

            // Then
            assertThat(palette.problems()).extracting(AdminTheme.Problem::code)
                    .containsExactly(AdminTheme.Problem.FOCUS_BACKGROUND);
            assertThat(palette.suggestion()).isNull();
            String suggestion = palette.focusSuggestion();
            assertThat(suggestion != null && AdminTheme.focusUsable(suggestion)).as("쓸 수 있는 제안 색")
                    .isTrue();
        }

        @Test
        @DisplayName("대표 색과 거의 같은 초점 색은 저장할 수 있지만 따로 고를 까닭이 없다고 알린다")
        void palette_focusLikePrimary_note() {
            // When
            AdminTheme.Palette palette = AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY, null, "#187346");

            // Then
            assertThat(palette.problems()).isEmpty();
            assertThat(palette.notes()).containsExactly(AdminTheme.Palette.FOCUS_LIKE_PRIMARY);
        }

        @Test
        @DisplayName("밝은 색 위에는 진한 글자를 쓴다")
        void palette_brightButUsable_usesDarkText() {
            // When: 바탕과 3:1은 넘지만 흰 글자와는 4.5:1에 못 미치는 주황
            AdminTheme.Palette palette = AdminTheme.palette("#c2410c");

            // Then
            assertThat(ColorContrast.contrast(palette.light()
                    .onPrimary(),
                    palette.light()
                            .primary()))
                    .isGreaterThanOrEqualTo(AdminTheme.TEXT);
        }

        @Test
        @DisplayName("대문자로 적어도 소문자로 다룬다")
        void palette_upperCase_normalized() {
            // When
            AdminTheme.Palette palette = AdminTheme.palette("#0B57D0");

            // Then
            assertThat(palette.color()).isEqualTo("#0b57d0");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "177245", "#17724", "#1772456", "#zzzzzz", "rgb(0,0,0)"})
        @DisplayName("#rrggbb 모양이 아니면 받지 않는다")
        void palette_invalid_throws(String value) {
            // When / Then
            assertThat(AdminTheme.isColor(value)).isFalse();
            assertThatThrownBy(() -> AdminTheme.palette(value)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    private static void assertContrast(AdminTheme.Colors colors, AdminTheme.Tokens tokens) {
        assertThat(ColorContrast.contrast(colors.onPrimary(), colors.primary())).as("표시 색 위의 글자")
                .isGreaterThanOrEqualTo(AdminTheme.TEXT);
        assertThat(ColorContrast.contrast(colors.onFill(), colors.fill())).as("채움 위의 글자")
                .isGreaterThanOrEqualTo(AdminTheme.TEXT);
        List<String> backgrounds = List.of(tokens.surface(), tokens.raised(), tokens.canvas(), tokens.track());
        for (String background : backgrounds) {
            assertThat(ColorContrast.contrast(colors.primary(), background)).as("표시 색과 바탕 " + background)
                    .isGreaterThanOrEqualTo(AdminTheme.UI);
        }
        for (String background : List.of(tokens.surface(), tokens.raised(), tokens.canvas())) {
            assertThat(ColorContrast.contrast(colors.fill(), background)).as("채움과 바탕 " + background)
                    .isGreaterThanOrEqualTo(AdminTheme.UI);
        }
        for (String text : List.of(tokens.text(), tokens.muted(), tokens.mutedMore(), colors.link())) {
            assertThat(ColorContrast.contrast(text, colors.selected())).as("선택 바탕 위의 글자 " + text)
                    .isGreaterThanOrEqualTo(AdminTheme.TEXT);
        }
        List<String> linkBackgrounds = new ArrayList<>(List.of(tokens.surface(), tokens.raised(), tokens.canvas()));
        linkBackgrounds.addAll(tokens.alerts());
        for (String background : linkBackgrounds) {
            assertThat(ColorContrast.contrast(colors.link(), background)).as("링크와 바탕 " + background)
                    .isGreaterThanOrEqualTo(AdminTheme.TEXT);
            assertThat(ColorContrast.contrast(colors.focus(), background)).as("초점과 바탕 " + background)
                    .isGreaterThanOrEqualTo(AdminTheme.UI);
        }
        assertThat(ColorContrast.contrast(colors.focus(), colors.selected())).as("선택 바탕 위의 초점 표시")
                .isGreaterThanOrEqualTo(AdminTheme.UI);
        assertThat(ColorContrast.contrast(colors.primary(), colors.selected())).as("선택 바탕 위의 표시 색")
                .isGreaterThanOrEqualTo(AdminTheme.UI);
    }
}
