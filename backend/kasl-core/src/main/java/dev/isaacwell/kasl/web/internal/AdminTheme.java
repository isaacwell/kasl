package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.html.internal.ColorContrast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 관리자 화면의 대표 색에서 두 테마의 색을 계산한다.
 *
 * <p>
 * 담당자는 대표 색 하나만 고르면 된다. 어두운 테마의 대표 색과 초점 색은 따로 고를 수 있지만 비워 두면 대표 색에서 계산한다. 코어가 밝은 테마와 어두운 테마 각각에서 다음을 정한다.
 * <ul>
 * <li><b>표시 색</b>({@code --color-primary}): 선·아이콘·진행 막대·확인 표시처럼 바탕 위에 놓이는 대표 색. 밝은 테마는 고른 색 그대로이고 바탕(흰 판, 한 단 올린 바탕,
 * 레이아웃의 바탕, 진행 막대의 빈 부분)과 3:1 이상이어야 한다(비텍스트 대비 1.4.11). 못 미치면 고쳐 쓰지 않고 이유와 더 진한 제안 색을 돌려준다(담당자가 브랜드 색이 바뀐 줄 모르게 되지
 * 않도록). 어두운 테마는 OKLCH 색상·채도를 두고 밝기만 올려 진행 막대의 빈 부분과 3:1, 선택 바탕과도 3:1을 넘긴 값이다.
 * <li><b>채움 색</b>({@code --color-primary-fill}): 흰 글자를 얹는 바탕(주 버튼, 누름 상태, 지금 메뉴, 체크박스·스위치 켜짐). 밝은 테마는 표시 색과 같다. 어두운 테마는
 * 같은 OKLCH 색상·채도에서 흰 글자와 4.5:1을 지키는 가장 밝은 값이다. 위의 글자는 {@code --color-on-primary-fill}.
 * <li><b>버튼 글자색</b>({@code --color-on-primary}): 표시 색 위의 글자. 흰색과 진한 글자 가운데 대비가 큰 쪽, 둘 다 4.5:1에 못 미치면 검정.
 * <li><b>선택 바탕</b>({@code --color-selected}): 표시 색을 바탕에 옅게 섞은 값. 그 위의 글자·보조 글자·"선명하게"의 보조 글자가 4.5:1, 초점 색과 표시 색이 3:1을
 * 넘는 가장 진한 섞음을 고른다.
 * <li><b>링크</b>({@code --color-link}): 표시 색과 같다. 링크가 놓이는 바탕(흰 판, 한 단 올린 바탕, 레이아웃의 바탕, 선택 바탕, 알림 상자 넷)과 4.5:1에 못 미치면 밝은
 * 테마는 OKLCH 밝기를 내리고 어두운 테마는 올린다.
 * <li><b>초점 색</b>({@code --color-focus-ring}): 기본은 표시 색과 같다. 따로 고르면 밝은 테마에서 초점이 놓이는 바탕과 3:1 이상이어야 하고, 어두운 테마는 밝기를 올려
 * 맞춘다.
 * </ul>
 * "선명하게"({@code data-contrast="more"})와 기기의 대비 증가는 보조 글자·테두리만 바꾸고 이 값과 바탕은 바꾸지 않는다. 그 보조 글자 값도 선택 바탕 위에서 함께 계산한다.
 * Windows 대비 테마에서는 이 값을 쓰지 않는다(시스템 색이 이긴다).
 *
 * <p>
 * 바탕·글자의 값과 기본 대표 색으로 계산한 값은 {@code frontend/packages/kasl/styles/admin-tokens.css}와 같아야
 * 한다({@code AdminThemeTokensTest}가 비교한다).
 */
public final class AdminTheme {

    /** 기본 대표 색(녹색). {@code admin-tokens.css}의 밝은 테마 {@code --color-primary}와 같다. */
    public static final String DEFAULT_PRIMARY = "#177245";

    /** 위험 색(밝은 테마). 어두운 테마의 위험 글자·채움은 이 색에서 대표 색과 같은 방법으로 계산한다. */
    public static final String DANGER = "#b3261e";

    /** 비텍스트(버튼 경계, 지금 위치, 초점 표시)의 기준. */
    public static final double UI = 3.0;

    /** 글자의 기준. */
    public static final double TEXT = ColorContrast.TEXT;

    /** 초점 색이 대표 색과 이보다 덜 다르면(OKLab 거리) 따로 고를 까닭이 없다고 알린다. */
    static final double SIMILAR = 0.1;

    /** 밝은 테마의 토큰 값. */
    public static final Tokens LIGHT = new Tokens("#ffffff", "#f5f6f8", "#f1f3f6", "#dde0e5", "#1a1c20", "#575c66",
            "#1a1a1a",
            List.of("#e8f0fe", "#fff3cd", "#fceeed", "#e9f6ec"));

    /** 어두운 테마의 토큰 값. */
    public static final Tokens DARK = new Tokens("#1b1c1f", "#26272c", "#131417", "#34363c", "#e6e7e9", "#a9abb1",
            "#f2f2f2",
            List.of("#1e2b44", "#3a2e0a", "#3b1f1e", "#1c3324"));

    private static final String WHITE = "#ffffff";

    private static final String BLACK = "#000000";

    /** 밝은 테마의 선택 바탕에 섞는 대표 색의 비율(진한 것부터). 0이면 흰 판 그대로다. */
    private static final double[] LIGHT_TINTS = {0.12, 0.1, 0.08, 0.06, 0.04, 0.02, 0};

    /** 어두운 테마의 선택 바탕에 섞는 대표 색의 비율. */
    private static final double[] DARK_TINTS = {0.2, 0.16, 0.12, 0.08, 0.04, 0};

    private AdminTheme() {
    }

    /**
     * 고른 색이 받을 수 있는 모양({@code #rrggbb}, 소문자)인지.
     */
    public static boolean isColor(String value) {
        return ColorContrast.isHex(value);
    }

    /**
     * 대표 색 하나로 두 테마의 색을 계산한다(어두운 테마 색과 초점 색은 대표 색에서).
     *
     * @param primary
     *            고른 대표 색({@code #rrggbb})
     * @throws IllegalArgumentException
     *             {@code #rrggbb} 모양이 아닐 때
     */
    public static Palette palette(String primary) {
        return palette(primary, null, null);
    }

    /**
     * 두 테마의 색을 계산한다.
     *
     * @param primary
     *            고른 대표 색({@code #rrggbb})
     * @param darkPrimary
     *            어두운 테마의 대표 색을 따로 고른 값. {@code null}이면 대표 색에서 계산한다
     * @param focus
     *            초점 색을 따로 고른 값. {@code null}이면 대표 색(표시 색)과 같다
     * @throws IllegalArgumentException
     *             {@code #rrggbb} 모양이 아닐 때
     */
    public static Palette palette(String primary, @Nullable String darkPrimary, @Nullable String focus) {
        String color = normalize(primary);
        String darkBase = darkPrimary == null ? null : normalize(darkPrimary);
        String focusColor = focus == null ? null : normalize(focus);
        List<Problem> problems = new ArrayList<>();
        double lightBackground = minContrast(color, LIGHT.surface(), LIGHT.raised(), LIGHT.canvas(), LIGHT.track());
        if (lightBackground < UI) {
            problems.add(new Problem(Problem.LIGHT_BACKGROUND, round(lightBackground), UI));
        }
        List<String> notes = new ArrayList<>();
        String focusSuggestion = null;
        if (focusColor != null) {
            double focusBackground = minContrast(focusColor, focusBackgrounds(LIGHT));
            if (focusBackground < UI) {
                problems.add(new Problem(Problem.FOCUS_BACKGROUND, round(focusBackground), UI));
                focusSuggestion = ColorContrast.adjustForLight(focusColor, UI, focusBackgrounds(LIGHT));
            }
            if (ColorContrast.difference(focusColor, color) < SIMILAR) {
                notes.add(Palette.FOCUS_LIKE_PRIMARY);
            }
        }
        Colors light = light(color, focusColor);
        Colors dark = dark(darkBase == null ? color : darkBase, focusColor);
        String suggestion = problems.stream()
                .anyMatch(problem -> Problem.LIGHT_BACKGROUND.equals(problem.code())) ? darker(color) : null;
        return new Palette(color, darkBase, focusColor, light, dark, List.copyOf(problems), suggestion,
                focusSuggestion, List.copyOf(notes));
    }

    /**
     * 고른 대표 색을 쓸 수 있는지(밝은 바탕과 3:1 이상인지).
     */
    public static boolean usable(String primary) {
        return isColor(primary) && palette(primary).problems()
                .isEmpty();
    }

    /**
     * 따로 고른 초점 색을 쓸 수 있는지(밝은 테마에서 초점이 놓이는 바탕과 3:1 이상인지).
     */
    public static boolean focusUsable(String focus) {
        return isColor(focus) && minContrast(focus, focusBackgrounds(LIGHT)) >= UI;
    }

    /** 어두운 테마의 위험 글자색. 위험 색이 놓이는 바탕(흰 판, 한 단 올린 바탕, 레이아웃의 바탕, 위험 알림 바탕)과 4.5:1. */
    public static String darkDanger() {
        return ColorContrast.adjustForDark(DANGER, TEXT, DARK.surface(), DARK.raised(), DARK.canvas(),
                DARK.alerts()
                        .get(2));
    }

    /** 어두운 테마의 위험 채움(흰 글자 4.5:1). */
    public static String darkDangerFill() {
        return ColorContrast.fillFor(DANGER, WHITE, TEXT);
    }

    /** 대표 색 위의 글자색. 흰색과 진한 글자 가운데 대비가 큰 쪽, 둘 다 모자라면 검정이다. */
    public static String onColor(String primary) {
        double white = ColorContrast.contrast(WHITE, primary);
        double dark = ColorContrast.contrast(LIGHT.text(), primary);
        String best = white >= dark ? WHITE : LIGHT.text();
        if (Math.max(white, dark) >= TEXT) {
            return best;
        }
        return ColorContrast.contrast(BLACK, primary) >= white ? BLACK : WHITE;
    }

    private static Colors light(String color, @Nullable String focus) {
        String focusColor = focus == null ? color : focus;
        String selected = LIGHT.surface();
        for (double tint : LIGHT_TINTS) {
            String candidate = mix(color, LIGHT.surface(), tint);
            if (readable(candidate, LIGHT) && minContrast(candidate, focusColor, color) >= UI) {
                selected = candidate;
                break;
            }
        }
        String link = ColorContrast.adjustForLight(color, TEXT, linkBackgrounds(LIGHT, selected));
        String on = onColor(color);
        return new Colors(color, on, color, on, selected, link, focusColor);
    }

    /**
     * 어두운 테마: 채움은 흰 글자 4.5:1의 가장 밝은 값, 표시는 진행 막대의 빈 부분과 3:1을 넘긴 값에서 선택 바탕과도 3:1이 될 때까지 밝기를 더 올린다. 선택 바탕은 표시 색을 따라 다시
     * 고른다(글자 조건을 지키는 가장 진한 섞음). 끝까지 못 넘으면 대표 색을 섞지 않은 바탕을 쓴다.
     */
    private static Colors dark(String base, @Nullable String focus) {
        String focusColor = focus == null ? null : ColorContrast.adjustForDark(focus, UI, focusBackgrounds(DARK));
        String start = ColorContrast.adjustForDark(base, UI, DARK.track());
        String display = start;
        String selected = DARK.surface();
        for (int step = 0; step <= 100; step++) {
            String candidate = step == 0 ? start : ColorContrast.shiftLightness(start, step / 100.0);
            String background = darkSelected(candidate, focusColor);
            if (ColorContrast.contrast(candidate, background) >= UI
                    && ColorContrast.contrast(candidate, DARK.track()) >= UI) {
                display = candidate;
                selected = background;
                break;
            }
        }
        String link = ColorContrast.adjustForDark(display, TEXT, linkBackgrounds(DARK, selected));
        return new Colors(display, onColor(display), ColorContrast.fillFor(base, WHITE, TEXT), WHITE, selected, link,
                focusColor == null ? display : focusColor);
    }

    /** 어두운 테마의 선택 바탕: 글자 조건과 (따로 고른) 초점 색 3:1을 지키는 가장 진한 섞음. */
    private static String darkSelected(String primary, @Nullable String focus) {
        for (double tint : DARK_TINTS) {
            String candidate = mix(primary, DARK.surface(), tint);
            if (readable(candidate, DARK) && (focus == null || ColorContrast.contrast(candidate, focus) >= UI)) {
                return candidate;
            }
        }
        return DARK.surface();
    }

    /** 선택 바탕 위의 글자·보조 글자·"선명하게"의 보조 글자가 4.5:1인지. */
    private static boolean readable(String background, Tokens tokens) {
        return minContrast(background, tokens.text(), tokens.muted(), tokens.mutedMore()) >= TEXT;
    }

    /** 초점 표시가 놓이는 바탕(선택 바탕은 초점 색을 따라 고르므로 빠진다). */
    private static String[] focusBackgrounds(Tokens tokens) {
        List<String> backgrounds = new ArrayList<>(List.of(tokens.surface(), tokens.raised(), tokens.canvas()));
        backgrounds.addAll(tokens.alerts());
        return backgrounds.toArray(String[]::new);
    }

    /** 링크가 놓이는 바탕. */
    private static String[] linkBackgrounds(Tokens tokens, String selected) {
        List<String> backgrounds = new ArrayList<>(
                List.of(tokens.surface(), tokens.raised(), tokens.canvas(), selected));
        backgrounds.addAll(tokens.alerts());
        return backgrounds.toArray(String[]::new);
    }

    /** 밝은 바탕들과 3:1을 넘을 때까지 검정을 조금씩 섞은 색(색상은 그대로). */
    private static String darker(String color) {
        for (int step = 1; step <= 100; step++) {
            String candidate = mix(BLACK, color, step / 100.0);
            if (minContrast(candidate, LIGHT.surface(), LIGHT.raised(), LIGHT.canvas(), LIGHT.track()) >= UI) {
                return candidate;
            }
        }
        return BLACK;
    }

    private static String normalize(String value) {
        String color = value.toLowerCase(Locale.ROOT);
        if (!isColor(color)) {
            throw new IllegalArgumentException("색은 #rrggbb 형식이어야 합니다: " + value);
        }
        return color;
    }

    private static double minContrast(String color, String... others) {
        double min = Double.MAX_VALUE;
        for (String other : others) {
            min = Math.min(min, ColorContrast.contrast(color, other));
        }
        return min;
    }

    /** {@code over}를 {@code weight}만큼 {@code base}에 섞는다(sRGB 값의 선형 섞음). */
    static String mix(String over, String base, double weight) {
        StringBuilder hex = new StringBuilder("#");
        for (int index = 1; index < 7; index += 2) {
            int top = Integer.parseInt(over.substring(index, index + 2), 16);
            int bottom = Integer.parseInt(base.substring(index, index + 2), 16);
            int value = (int) Math.round(bottom + (top - bottom) * weight);
            hex.append(String.format(Locale.ROOT, "%02x", value));
        }
        return hex.toString();
    }

    private static double round(double ratio) {
        return Math.floor(ratio * 100) / 100;
    }

    /**
     * 한 테마의 값.
     *
     * @param primary
     *            표시 색(선·아이콘·진행 막대·확인 표시)
     * @param onPrimary
     *            표시 색 위의 글자색
     * @param fill
     *            채움 색(주 버튼, 누름 상태, 지금 메뉴)
     * @param onFill
     *            채움 색 위의 글자색
     * @param selected
     *            선택한 행의 바탕
     * @param link
     *            링크 색
     * @param focus
     *            초점 표시의 색
     */
    public record Colors(String primary, String onPrimary, String fill, String onFill, String selected, String link,
            String focus) {
    }

    /**
     * 계산 결과.
     *
     * @param color
     *            고른 대표 색(소문자)
     * @param darkColor
     *            어두운 테마의 대표 색을 따로 고른 값. 대표 색에서 계산하면 {@code null}
     * @param focusColor
     *            초점 색을 따로 고른 값. 대표 색을 쓰면 {@code null}
     * @param light
     *            밝은 테마의 값
     * @param dark
     *            어두운 테마의 값
     * @param problems
     *            쓸 수 없는 이유. 비어 있으면 쓸 수 있다
     * @param suggestion
     *            대표 색에 문제가 있을 때 같은 색상에서 기준을 넘는 더 진한 색. 없으면 {@code null}
     * @param focusSuggestion
     *            초점 색에 문제가 있을 때 같은 색상에서 기준을 넘는 더 진한 색. 없으면 {@code null}
     * @param notes
     *            저장은 되지만 알려 줄 것({@link #FOCUS_LIKE_PRIMARY})
     */
    public record Palette(String color, @Nullable String darkColor, @Nullable String focusColor, Colors light,
            Colors dark, List<Problem> problems, @Nullable String suggestion, @Nullable String focusSuggestion,
            List<String> notes) {

        /** 따로 고른 초점 색이 대표 색과 거의 같다(비워 두면 대표 색을 따라간다). */
        public static final String FOCUS_LIKE_PRIMARY = "focus-like-primary";
    }

    /**
     * 대비가 모자란 곳.
     *
     * @param code
     *            무엇이 모자란지({@link #LIGHT_BACKGROUND}, {@link #FOCUS_BACKGROUND})
     * @param ratio
     *            지금 대비(소수 둘째 자리에서 버림)
     * @param required
     *            기준
     */
    public record Problem(String code, double ratio, double required) {

        /** 밝은 테마의 바탕(흰 판, 옅은 회색 바탕, 진행 막대의 빈 부분)과 대표 색의 대비가 3:1에 못 미친다. */
        public static final String LIGHT_BACKGROUND = "light-background";

        /** 밝은 테마에서 초점이 놓이는 바탕(흰 판, 옅은 회색 바탕, 레이아웃의 바탕, 알림 상자)과 따로 고른 초점 색의 대비가 3:1에 못 미친다. */
        public static final String FOCUS_BACKGROUND = "focus-background";
    }

    /**
     * 한 테마의 바탕과 글자 토큰. {@code track}은 진행 막대의 빈 부분, {@code alerts}는 알림 상자의 바탕(안내·경고·위험·완료 차례)이다.
     */
    public record Tokens(String surface, String raised, String canvas, String track, String text, String muted,
            String mutedMore, List<String> alerts) {
    }
}
