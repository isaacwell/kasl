package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.web.internal.AdminTheme;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 서버의 대표 색 계산({@link AdminTheme})이 기대는 바탕·글자 값과 기본 대표 색으로 계산한 값이 프론트의 관리자 토큰({@code admin-tokens.css})과 같은지 비교한다. 토큰을
 * 바꾸고 이쪽을 잊으면 계산한 색이 실제 화면에서 대비를 지키지 못한다.
 */
class AdminThemeTokensTest {

    /** 토큰 파일. 빌드가 시스템 속성으로 알려 준다({@code build.gradle.kts}). */
    private static final Path TOKENS = Path.of(System.getProperty("kasl.admin-tokens",
            "../../frontend/packages/kasl/styles/admin-tokens.css"));

    private static final Pattern LIGHT_DARK = Pattern
            .compile("light-dark\\(\\s*(#[0-9a-fA-F]{3,6})\\s*,\\s*(#[0-9a-fA-F]{3,6})\\s*\\)");

    /** 그 변수의 선언들(나온 차례). 값마다 [밝은, 어두운]. */
    private static List<String[]> declarations(String css, String name) {
        Matcher matcher = Pattern.compile("--" + Pattern.quote(name) + ":\\s*([^;]+);")
                .matcher(css);
        List<String[]> found = new ArrayList<>();
        while (matcher.find()) {
            Matcher pair = LIGHT_DARK.matcher(matcher.group(1));
            if (pair.find()) {
                found.add(new String[]{full(pair.group(1)), full(pair.group(2))});
            }
        }
        return found;
    }

    /** {@code #fff} → {@code #ffffff}, 소문자. */
    private static String full(String hex) {
        String lower = hex.toLowerCase(Locale.ROOT);
        if (lower.length() == 4) {
            return "#" + lower.charAt(1) + lower.charAt(1) + lower.charAt(2) + lower.charAt(2) + lower.charAt(3)
                    + lower.charAt(3);
        }
        return lower;
    }

    private static String[] first(String css, String name) {
        return declarations(css, name).get(0);
    }

    private static String[] values(AdminTheme.Colors colors) {
        return new String[]{colors.primary(), colors.onPrimary(), colors.fill(), colors.onFill(), colors.selected(),
                colors.link(), colors.focus()};
    }

    private static String css() throws IOException {
        return Files.readString(TOKENS, StandardCharsets.UTF_8);
    }

    @Nested
    @DisplayName("Tokens 테스트")
    class TokensTest {

        @Test
        @DisplayName("바탕·진행 막대·글자·알림 바탕 값이 두 테마 모두 토큰 파일의 첫 선언과 같다")
        void tokens_baseValues_matchCss() throws IOException {
            // Given
            String css = css();

            // When
            String[] surface = first(css, "color-surface");
            String[] raised = first(css, "color-surface-raised");
            String[] canvas = first(css, "color-canvas");
            String[] track = first(css, "color-track");
            String[] text = first(css, "color-text");
            String[] muted = first(css, "color-text-muted");
            String[] info = first(css, "color-info-surface");
            String[] warning = first(css, "color-warning-surface");
            String[] danger = first(css, "color-danger-surface");
            String[] success = first(css, "color-success-surface");

            // Then
            assertThat(new AdminTheme.Tokens(surface[0], raised[0], canvas[0], track[0], text[0], muted[0],
                    AdminTheme.LIGHT.mutedMore(), List.of(info[0], warning[0], danger[0], success[0])))
                    .isEqualTo(AdminTheme.LIGHT);
            assertThat(new AdminTheme.Tokens(surface[1], raised[1], canvas[1], track[1], text[1], muted[1],
                    AdminTheme.DARK.mutedMore(), List.of(info[1], warning[1], danger[1], success[1])))
                    .isEqualTo(AdminTheme.DARK);
        }

        @Test
        @DisplayName("대표 색 묶음(링크·표시·채움·글자·선택 바탕·초점)의 기본값이 기본 대표 색으로 계산한 값과 같다")
        void tokens_primaryGroup_matchesDefaultPalette() throws IOException {
            // Given
            String css = css();
            AdminTheme.Palette palette = AdminTheme.palette(AdminTheme.DEFAULT_PRIMARY);

            // When
            List<String[]> declared = List.of(first(css, "color-primary"), first(css, "color-on-primary"),
                    first(css, "color-primary-fill"), first(css, "color-on-primary-fill"),
                    first(css, "color-selected"), first(css, "color-link"), first(css, "color-focus-ring"));

            // Then
            assertThat(declared).extracting(pair -> pair[0])
                    .containsExactly(values(palette.light()));
            assertThat(declared).extracting(pair -> pair[1])
                    .containsExactly(values(palette.dark()));
        }

        @Test
        @DisplayName("위험 색 묶음(글자·그 위 글자·채움·채움 위 글자)이 계산한 값과 같다")
        void tokens_dangerGroup_matchesComputed() throws IOException {
            // Given
            String css = css();

            // When
            List<String[]> declared = List.of(first(css, "color-danger"), first(css, "color-on-danger"),
                    first(css, "color-danger-fill"), first(css, "color-on-danger-fill"));

            // Then
            assertThat(declared).extracting(pair -> pair[0])
                    .containsExactly(AdminTheme.DANGER, "#ffffff", AdminTheme.DANGER, "#ffffff");
            assertThat(declared).extracting(pair -> pair[1])
                    .containsExactly(AdminTheme.darkDanger(), AdminTheme.onColor(AdminTheme.darkDanger()),
                            AdminTheme.darkDangerFill(), "#ffffff");
        }

        @Test
        @DisplayName("\"선명하게\"의 보조 글자 값이 토큰 파일의 두 번째 선언과 같다")
        void tokens_moreContrastMuted_matchesCss() throws IOException {
            // When
            String[] more = declarations(css(), "color-text-muted").get(1);

            // Then
            assertThat(more).containsExactly(AdminTheme.LIGHT.mutedMore(), AdminTheme.DARK.mutedMore());
        }

        @Test
        @DisplayName("기본 대표 색이 토큰 파일의 밝은 테마 대표 색과 같다")
        void defaultPrimary_matchesCss() throws IOException {
            // When
            String[] primary = declarations(css(), "color-primary").get(0);

            // Then
            assertThat(primary[0]).isEqualTo(AdminTheme.DEFAULT_PRIMARY);
        }
    }
}
