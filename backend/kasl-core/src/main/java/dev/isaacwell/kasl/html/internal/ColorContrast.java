package dev.isaacwell.kasl.html.internal;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 글자 색의 대비 계산과 테마용 밝기 보정 (KWCAG 5.4.3).
 *
 * <p>
 * 에디터({@code frontend/packages/kasl/src/editor/contrast.ts})와 <b>같은 계산</b>이다. 화면이 통과시킨 색을 서버가 거부하는 일이 없도록 연산의 순서를 바꾸지
 * 않는다.
 */
public final class ColorContrast {

    /** 본문 글자의 기준 (4.5:1). */
    public static final double TEXT = 4.5;

    /** 큰 글자(제목 2·3)의 기준 (3:1). */
    public static final double LARGE_TEXT = 3.0;

    /** 밝은 테마의 기본 본문 배경. */
    public static final String DEFAULT_LIGHT_BACKGROUND = "#ffffff";

    /** 어두운 테마의 기본 본문 배경(관리자 화면의 바탕과 같은 값). */
    public static final String DEFAULT_DARK_BACKGROUND = "#1b1c1f";

    private static final Pattern HEX = Pattern.compile("#[0-9a-f]{6}");

    private ColorContrast() {
    }

    /**
     * 저장본에 적는 색상 값의 형식({@code #rrggbb}, 소문자)인지.
     */
    public static boolean isHex(String value) {
        return HEX.matcher(value)
                .matches();
    }

    /**
     * 두 색의 대비 (1~21).
     *
     * @throws IllegalArgumentException
     *             {@code #rrggbb} 형식이 아닐 때
     */
    public static double contrast(String first, String second) {
        double a = luminance(first);
        double b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    /**
     * 어두운 테마에서 보일 색. OKLCH의 색상(h)과 채도(C)는 그대로 두고 밝기(L)만 0.01씩 올려, 주어진 바탕 모두와의 대비가 기준을 넘는 첫 값을 고른다(sRGB 색역을 벗어나면 채도만 색역
     * 안에 드는 가장 큰 값으로 줄인다). 이미 넘으면 그대로 둔다.
     *
     * <p>
     * HSL 밝기와 달리 OKLCH 밝기는 사람이 느끼는 밝기에 가까워, 올린 색이 하얗게 바래지 않고 고른 색의 느낌이 남는다.
     *
     * @param hex
     *            관리자가 고른 색
     * @param threshold
     *            대비 기준
     * @param backgrounds
     *            어두운 테마의 바탕(하나 이상)
     */
    public static String adjustForDark(String hex, double threshold, String... backgrounds) {
        return adjustLightness(hex, threshold, 1, backgrounds);
    }

    /**
     * 밝은 테마에서 보일 색. {@link #adjustForDark}와 같은 방법으로 OKLCH 밝기만 0.01씩 내려, 주어진 바탕 모두와의 대비가 기준을 넘는 첫 값을 고른다.
     *
     * @param hex
     *            고른 색
     * @param threshold
     *            대비 기준
     * @param backgrounds
     *            밝은 테마의 바탕(하나 이상)
     */
    public static String adjustForLight(String hex, double threshold, String... backgrounds) {
        return adjustLightness(hex, threshold, -1, backgrounds);
    }

    /**
     * 글자 뒤에 까는 채움 색. 고른 색의 OKLCH 색상·채도를 두고, 그 위의 글자({@code text})와 대비가 기준을 넘는 가장 밝은 값이다(밝기 1.00부터 0.01씩 내린다). 어두운 테마의 주
     * 버튼처럼 흰 글자가 놓이는 바탕에 쓴다.
     *
     * @param hex
     *            고른 색
     * @param text
     *            채움 위의 글자 색
     * @param threshold
     *            대비 기준
     */
    public static String fillFor(String hex, String text, double threshold) {
        double[] lch = oklch(parse(hex));
        for (int step = 0; step <= 100; step++) {
            String next = oklchHex(1 - step / 100.0, lch[1], lch[2]);
            if (contrast(next, text) >= threshold) {
                return next;
            }
        }
        return luminance(text) > 0.5 ? "#000000" : "#ffffff";
    }

    /**
     * OKLCH 밝기만 {@code delta}만큼 옮긴 색(0~1 안으로 자른다). 색상·채도는 그대로이고, 색역을 벗어나면 채도만 줄인다.
     */
    public static String shiftLightness(String hex, double delta) {
        double[] lch = oklch(parse(hex));
        return oklchHex(Math.max(0, Math.min(1, lch[0] + delta)), lch[1], lch[2]);
    }

    /**
     * 두 색이 눈에 얼마나 달라 보이는지(OKLab 공간의 거리). 0이면 같고, 0.1 아래면 나란히 두어도 거의 같은 색으로 보인다.
     */
    public static double difference(String first, String second) {
        double[] a = oklab(parse(first));
        double[] b = oklab(parse(second));
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1])
                + (a[2] - b[2]) * (a[2] - b[2]));
    }

    private static String adjustLightness(String hex, double threshold, int direction, String... backgrounds) {
        if (backgrounds.length == 0) {
            throw new IllegalArgumentException("바탕색을 하나 이상 넘겨야 합니다");
        }
        if (minContrast(hex, backgrounds) >= threshold) {
            return hex.toLowerCase(Locale.ROOT);
        }
        double[] lch = oklch(parse(hex));
        for (int step = 1; step <= 100; step++) {
            double lightness = Math.max(0, Math.min(1, lch[0] + direction * step / 100.0));
            String next = oklchHex(lightness, lch[1], lch[2]);
            if (minContrast(next, backgrounds) >= threshold) {
                return next;
            }
        }
        return direction > 0 ? "#ffffff" : "#000000";
    }

    private static double minContrast(String color, String... backgrounds) {
        double min = Double.MAX_VALUE;
        for (String background : backgrounds) {
            min = Math.min(min, contrast(color, background));
        }
        return min;
    }

    /** sRGB → OKLab [L, a, b]. */
    private static double[] oklab(int[] rgb) {
        double red = channel(rgb[0]);
        double green = channel(rgb[1]);
        double blue = channel(rgb[2]);
        double l = Math.cbrt(0.4122214708 * red + 0.5363325363 * green + 0.0514459929 * blue);
        double m = Math.cbrt(0.2119034982 * red + 0.6806995451 * green + 0.1073969566 * blue);
        double s = Math.cbrt(0.0883024619 * red + 0.2817188376 * green + 0.6299787005 * blue);
        return new double[]{0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
                1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
                0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s};
    }

    /** sRGB → OKLCH [L, C, h(라디안)]. */
    private static double[] oklch(int[] rgb) {
        double[] lab = oklab(rgb);
        return new double[]{lab[0], Math.hypot(lab[1], lab[2]), Math.atan2(lab[2], lab[1])};
    }

    /** OKLCH → 선형 sRGB(색역 밖이면 0~1을 벗어난다). */
    private static double[] linear(double lightness, double chroma, double hue) {
        double a = chroma * Math.cos(hue);
        double b = chroma * Math.sin(hue);
        double l = Math.pow(lightness + 0.3963377774 * a + 0.2158037573 * b, 3);
        double m = Math.pow(lightness - 0.1055613458 * a - 0.0638541728 * b, 3);
        double s = Math.pow(lightness - 0.0894841775 * a - 1.291485548 * b, 3);
        return new double[]{4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
                -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
                -0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s};
    }

    private static boolean inGamut(double[] rgb) {
        for (double value : rgb) {
            if (value < -1e-6 || value > 1 + 1e-6) {
                return false;
            }
        }
        return true;
    }

    /** OKLCH의 색. 색역 밖이면 채도만 색역 안에 드는 가장 큰 값으로 줄인다(이분 탐색 30번). */
    private static String oklchHex(double lightness, double chroma, double hue) {
        double fitted = chroma;
        if (!inGamut(linear(lightness, fitted, hue))) {
            double low = 0;
            double high = fitted;
            for (int i = 0; i < 30; i++) {
                double middle = (low + high) / 2;
                if (inGamut(linear(lightness, middle, hue))) {
                    low = middle;
                } else {
                    high = middle;
                }
            }
            fitted = low;
        }
        double[] rgb = linear(lightness, fitted, hue);
        double[] encoded = new double[3];
        for (int i = 0; i < 3; i++) {
            encoded[i] = unchannel(Math.min(1, Math.max(0, rgb[i])));
        }
        return toHex(encoded);
    }

    /** 선형 값 → sRGB 0~255. */
    private static double unchannel(double value) {
        return (value <= 0.0031308 ? 12.92 * value : 1.055 * Math.pow(value, 1 / 2.4) - 0.055) * 255;
    }

    private static double luminance(String hex) {
        int[] rgb = parse(hex);
        return 0.2126 * channel(rgb[0]) + 0.7152 * channel(rgb[1]) + 0.0722 * channel(rgb[2]);
    }

    private static double channel(int value) {
        double scaled = value / 255.0;
        return scaled <= 0.04045 ? scaled / 12.92 : Math.pow((scaled + 0.055) / 1.055, 2.4);
    }

    private static int[] parse(String hex) {
        String lower = hex.toLowerCase(Locale.ROOT);
        if (!isHex(lower)) {
            throw new IllegalArgumentException("색상 값은 #rrggbb 형식이어야 합니다: " + hex);
        }
        return new int[]{Integer.parseInt(lower.substring(1, 3), 16), Integer.parseInt(lower.substring(3, 5), 16),
                Integer.parseInt(lower.substring(5, 7), 16)};
    }

    private static String toHex(double[] rgb) {
        StringBuilder hex = new StringBuilder("#");
        for (double value : rgb) {
            String part = Integer.toHexString((int) Math.round(value));
            if (part.length() < 2) {
                hex.append('0');
            }
            hex.append(part);
        }
        return hex.toString();
    }
}
