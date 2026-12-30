package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * 이미지 슬롯 하나: 이미지가 들어가는 자리의 크기 규칙.
 *
 * <p>
 * 슬롯이 정하는 것은 최대 표시 폭과 세로 규칙뿐이고, 나머지는 코어가 계산한다.
 *
 * <ul>
 * <li>보관 최대 폭 = 최대 표시 폭 × 2(고해상도 화면), 상한 {@value #MAX_STORE_WIDTH}.
 * <li>보관 최대 세로는 {@value #MAX_STORE_HEIGHT}(코어 고정)이고 슬롯은 이보다 작게만 정한다.
 * <li>보관 최대 폭 × 보관 최대 세로는 {@value #MAX_STORE_PIXELS} 화소 이하여야 한다(아이폰 Safari의 canvas 한도). 넘는 슬롯은 만들 수 없다(앱이 시작하지 않는다).
 * <li>사본 폭은 코어가 정한 {@link #CORE_VARIANT_WIDTHS} 가운데 보관 최대 폭 이하인 것이다.
 * </ul>
 *
 * <p>
 * 세로 규칙은 셋 중 하나다. 서버는 자르지 않는다: 비율이 다른 이미지는 화면이 CSS와 기준점으로 잘라 보여 준다.
 *
 * @param name
 *            슬롯 이름
 * @param displayWidth
 *            최대 표시 폭(PC에서 가장 넓게 보일 때의 CSS 폭)
 * @param rule
 *            세로 규칙의 종류
 * @param aspect
 *            고정 비율({@code 3:4}). 비율 규칙이 범위이거나 다른 규칙이면 {@code null}
 * @param aspectMin
 *            비율 범위의 한쪽 끝({@code 16:9}). 범위가 아니면 {@code null}
 * @param aspectMax
 *            비율 범위의 다른 쪽 끝({@code 3:1})
 * @param storeWidth
 *            보관 최대 폭(px). 넘는 원본은 이 폭으로 줄인다. 관리자에게 안내하는 권장 폭이고, 이보다 좁은 원본은 흐리게 보일 수 있다고 알린다
 * @param storeHeight
 *            보관 최대 세로(px). imaging이 이 상자 안에 들어가게 줄인다
 * @param maxHeight
 *            세로 상한(px). 보관 폭으로 줄인 뒤의 세로가 이보다 길면 <b>거부한다</b>(줄이면 읽을 수 없는 긴 캡처). 세로 상한 규칙이 아니면 {@code null}
 * @param format
 *            저장 형식
 * @param variantWidths
 *            만들어 두는 사본의 폭(오름차순). 보관본의 폭 이상인 사본은 만들지 않는다
 */
@ModuleApi
public record ImageSlot(String name, int displayWidth, HeightRule rule, @Nullable String aspect,
        @Nullable String aspectMin, @Nullable String aspectMax, int storeWidth, int storeHeight,
        @Nullable Integer maxHeight, ImageFormat format, List<Integer> variantWidths) {

    /** 보관 최대 폭의 상한(px). */
    public static final int MAX_STORE_WIDTH = 2560;

    /** 보관 최대 세로(px). 코어 고정. */
    public static final int MAX_STORE_HEIGHT = 4096;

    /** 보관본의 최대 화소 수. */
    public static final long MAX_STORE_PIXELS = 16_000_000L;

    /** 사본 폭의 단계. 코어 고정. */
    public static final List<Integer> CORE_VARIANT_WIDTHS = List.of(480, 960, 1440, 1920, 2560);

    private static final Pattern NAME = Pattern.compile("[a-z][a-z0-9-]{0,39}");

    private static final Pattern RATIO = Pattern.compile("([1-9][0-9]{0,2}):([1-9][0-9]{0,2})");

    /**
     * 세로 규칙의 종류.
     */
    public enum HeightRule {

        /** 비율(고정 또는 범위). 비율이 달라도 거부하지 않고 기준점으로 잘라 보여 준다. */
        ASPECT,

        /** 상자 안에 맞춤. 가로와 세로 모두 상자에 들어가게 줄인다. */
        FIT,

        /** 세로 상한. 넘으면 거부한다. */
        MAX_HEIGHT
    }

    /**
     * 값을 검증한다.
     *
     * @throws IllegalArgumentException
     *             규칙을 어긴 슬롯일 때. 앱이 시작하지 않는다
     */
    public ImageSlot {
        variantWidths = List.copyOf(variantWidths);
        if (!NAME.matcher(name)
                .matches()) {
            throw new IllegalArgumentException("이미지 슬롯 이름은 소문자로 시작하고 소문자, 숫자, 붙임표만 사용할 수 있습니다: " + name);
        }
        if (displayWidth < 1 || displayWidth > MAX_STORE_WIDTH) {
            throw new IllegalArgumentException(
                    "이미지 슬롯 " + name + "의 display-width는 1~" + MAX_STORE_WIDTH + "이어야 합니다: " + displayWidth);
        }
        if (storeWidth < 1 || storeWidth > MAX_STORE_WIDTH || storeHeight < 1 || storeHeight > MAX_STORE_HEIGHT) {
            throw new IllegalArgumentException("이미지 슬롯 " + name + "의 보관 크기가 코어 상한(" + MAX_STORE_WIDTH + "×"
                    + MAX_STORE_HEIGHT + ")을 넘습니다: " + storeWidth + "×" + storeHeight);
        }
        requireStorePixels(name, storeWidth, storeHeight);
        if ((rule == HeightRule.MAX_HEIGHT) != (maxHeight != null)) {
            throw new IllegalArgumentException(
                    "이미지 슬롯 " + name + "의 세로 상한(maxHeight)은 세로 상한 규칙(MAX_HEIGHT)에만, 그리고 그 규칙에는 꼭 지정해야 합니다");
        }
        if ((aspect != null || aspectMin != null || aspectMax != null) && rule != HeightRule.ASPECT) {
            throw new IllegalArgumentException("이미지 슬롯 " + name + "의 비율은 비율 규칙(ASPECT)에만 지정할 수 있습니다");
        }
        if (rule == HeightRule.ASPECT && (aspect == null) == (aspectMin == null || aspectMax == null)) {
            throw new IllegalArgumentException("이미지 슬롯 " + name + "의 비율 규칙에는 고정 비율이나 비율 범위 가운데 하나만 지정해야 합니다");
        }
        for (String ratio : new String[]{aspect, aspectMin, aspectMax}) {
            if (ratio != null && !RATIO.matcher(ratio)
                    .matches()) {
                throw new IllegalArgumentException("이미지 슬롯 " + name + "의 비율은 가로:세로 형식이어야 합니다(예: 16:9): " + ratio);
            }
        }
        int previous = 0;
        for (int width : variantWidths) {
            if (!CORE_VARIANT_WIDTHS.contains(width) || width > storeWidth || width <= previous) {
                throw new IllegalArgumentException("이미지 슬롯 " + name + "의 사본 너비는 " + CORE_VARIANT_WIDTHS
                        + " 가운데 보관 최대 너비(" + storeWidth + ") 이하인 값을 오름차순으로 지정하세요: " + variantWidths);
            }
            previous = width;
        }
    }

    /**
     * 보관본의 최대 화소 수가 한도 안인지 확인한다. 코어 상한이나 슬롯 규칙이 바뀌어도 아이폰 canvas 한도를 넘는 슬롯이 생기지 않게 한다.
     *
     * @throws IllegalArgumentException
     *             넘을 때
     */
    static void requireStorePixels(String name, int storeWidth, int storeHeight) {
        long pixels = (long) storeWidth * storeHeight;
        if (pixels > MAX_STORE_PIXELS) {
            throw new IllegalArgumentException(
                    "이미지 슬롯 " + name + "의 보관 최대 화소 수(" + storeWidth + "×" + storeHeight + " = "
                            + pixels + ")가 한도(" + MAX_STORE_PIXELS + ")를 넘습니다");
        }
    }

    /**
     * 비율 규칙의 슬롯. 보관본은 보관 최대 폭 × {@value #MAX_STORE_HEIGHT} 안에 들어가게 줄인다.
     *
     * @param aspect
     *            고정 비율({@code 3:4})이나 범위({@code 16:9~3:1})
     * @param variantWidths
     *            사본 폭. {@code null}이면 코어 단계 가운데 보관 최대 폭 이하인 것 모두
     */
    public static ImageSlot ofAspect(String name, int displayWidth, String aspect, ImageFormat format,
            @Nullable List<Integer> variantWidths) {
        int storeWidth = storeWidthOf(displayWidth);
        int tilde = aspect.indexOf('~');
        String fixed = tilde < 0 ? aspect : null;
        String min = tilde < 0 ? null : aspect.substring(0, tilde);
        String max = tilde < 0 ? null : aspect.substring(tilde + 1);
        return new ImageSlot(name, displayWidth, HeightRule.ASPECT, fixed, min, max, storeWidth, MAX_STORE_HEIGHT,
                null, format, variantsOrDefault(variantWidths, storeWidth));
    }

    /**
     * 상자 안에 맞추는 슬롯. 보관 최대 폭은 표시 폭의 두 배와 상자의 가로 가운데 작은 쪽이다.
     */
    public static ImageSlot ofFit(String name, int displayWidth, int boxWidth, int boxHeight, ImageFormat format,
            @Nullable List<Integer> variantWidths) {
        if (boxWidth < 1 || boxHeight < 1 || boxHeight > MAX_STORE_HEIGHT) {
            throw new IllegalArgumentException("이미지 슬롯 " + name + "의 상자(fit)는 가로 1 이상, 세로 1~" + MAX_STORE_HEIGHT
                    + "이어야 합니다: " + boxWidth + "x" + boxHeight);
        }
        int storeWidth = Math.min(storeWidthOf(displayWidth), boxWidth);
        return new ImageSlot(name, displayWidth, HeightRule.FIT, null, null, null, storeWidth, boxHeight, null, format,
                variantsOrDefault(variantWidths, storeWidth));
    }

    /**
     * 세로 상한 규칙의 슬롯. 보관 폭으로 줄인 뒤의 세로가 상한을 넘으면 거부한다.
     */
    public static ImageSlot ofMaxHeight(String name, int displayWidth, int maxHeight, ImageFormat format,
            @Nullable List<Integer> variantWidths) {
        if (maxHeight < 1 || maxHeight > MAX_STORE_HEIGHT) {
            throw new IllegalArgumentException(
                    "이미지 슬롯 " + name + "의 max-height는 1~" + MAX_STORE_HEIGHT + "이어야 합니다: " + maxHeight);
        }
        int storeWidth = storeWidthOf(displayWidth);
        return new ImageSlot(name, displayWidth, HeightRule.MAX_HEIGHT, null, null, null, storeWidth, maxHeight,
                maxHeight, format, variantsOrDefault(variantWidths, storeWidth));
    }

    /**
     * 그 크기의 원본을 보관 폭으로 줄인 뒤의 세로. 폭이 보관 폭보다 좁으면 그대로다. 화면(프론트)의 사전 검사와 같은 계산이다.
     *
     * @param width
     *            방향을 바로잡은 뒤의 가로
     * @param height
     *            방향을 바로잡은 뒤의 세로
     */
    public int storedHeight(int width, int height) {
        return width > storeWidth ? (int) Math.round((double) height * storeWidth / width) : height;
    }

    /**
     * 그 크기의 원본이 이 슬롯의 세로 상한을 넘는지. 세로 상한 규칙이 아닌 슬롯은 넘지 않는다(상자 안에 줄인다).
     */
    public boolean tooTall(int width, int height) {
        return maxHeight != null && storedHeight(width, height) > maxHeight;
    }

    /**
     * 원본을 보관본으로 만드는 변환: 보관 상자 안에 들어가게 줄이고(확대하지 않음) 슬롯의 형식으로 다시 인코딩한다.
     */
    public ImageTransform archiveTransform() {
        return ImageTransform.fit(storeWidth, storeHeight, format);
    }

    /**
     * 그 폭의 보관본에서 만들 사본의 폭. 보관본과 같거나 넓은 사본은 만들지 않는다(보관본이 그 자리를 맡는다).
     */
    public List<Integer> variantWidthsFor(int archiveWidth) {
        return variantWidths.stream()
                .filter(width -> width < archiveWidth)
                .toList();
    }

    /**
     * 저장 결과에 영향을 주는 값(보관 크기, 형식, 사본 폭)을 한 줄로 적은 것. 직전 실행의 값과 비교해 사본을 다시 만들어야 하는 슬롯을 찾는다.
     */
    public String storageDefinition() {
        StringBuilder text = new StringBuilder();
        text.append(storeWidth)
                .append('x')
                .append(storeHeight)
                .append(';')
                .append(maxHeight == null ? "-" : maxHeight.toString())
                .append(';')
                .append(format.extension())
                .append(';');
        for (int index = 0; index < variantWidths.size(); index++) {
            text.append(index == 0 ? "" : ",")
                    .append(variantWidths.get(index));
        }
        return text.toString();
    }

    /**
     * 비율 글자({@code 16:9})를 가로 ÷ 세로 값으로 바꾼다.
     *
     * @throws IllegalArgumentException
     *             모양이 틀렸을 때
     */
    public static double ratioValue(String ratio) {
        Matcher matcher = RATIO.matcher(ratio);
        if (!matcher.matches()) {
            throw new IllegalArgumentException("비율은 가로:세로 형식이어야 합니다(예: 16:9): " + ratio);
        }
        return Double.parseDouble(matcher.group(1)) / Double.parseDouble(matcher.group(2));
    }

    private static int storeWidthOf(int displayWidth) {
        return (int) Math.min((long) displayWidth * 2, MAX_STORE_WIDTH);
    }

    private static List<Integer> variantsOrDefault(@Nullable List<Integer> variantWidths, int storeWidth) {
        if (variantWidths != null) {
            return variantWidths;
        }
        return CORE_VARIANT_WIDTHS.stream()
                .filter(width -> width <= storeWidth)
                .toList();
    }
}
