package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.autoconfigure.KaslProperties.ImageSlotSettings;
import dev.isaacwell.kasl.core.ModuleApi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 이 사이트의 이미지 슬롯: 코어의 기본 슬롯에 사이트 설정({@code kasl.image-slots.*})을 적용한 것.
 *
 * <p>
 * 기본 슬롯은 {@code hero}, {@code content}, {@code gallery}, {@code portrait}, {@code logo} 다섯이다. 사이트는 값을 바꾸거나, 끄거나, 새 슬롯을
 * 더할 수 있다. {@code content}(본문 에디터)와 {@code logo}(관리자 로고, 사이트 설정)는 코어가 쓰므로 끌 수 없다. 값이 규칙을 어기면 앱이 시작하지 않는다.
 *
 * <p>
 * 슬롯은 설정 파일에서만 정한다(관리자는 바꿀 수 없다). 프론트 빌드도 같은 값을 쓰므로({@link #siteConfigSummary()}) 환경별 설정으로 바꾸지 않는다.
 */
@ModuleApi
public final class ImageSlots {

    /** 본문 에디터의 이미지 슬롯. 끌 수 없다. */
    public static final String CONTENT = "content";

    /** 로고와 그림의 슬롯. 끌 수 없다. */
    public static final String LOGO = "logo";

    private static final Set<String> REQUIRED = Set.of(CONTENT, LOGO);

    private final Map<String, ImageSlot> slots;

    private ImageSlots(Map<String, ImageSlot> slots) {
        this.slots = Collections.unmodifiableMap(new LinkedHashMap<>(slots));
    }

    /**
     * 코어의 기본 슬롯(PC 폭 1280, 콘텐츠 최대 폭 1160 기준).
     */
    public static List<ImageSlot> defaults() {
        return List.of(ImageSlot.ofAspect("hero", 1280, "16:9~3:1", ImageFormat.JPEG, List.of(960, 1440, 1920, 2560)),
                ImageSlot.ofMaxHeight(CONTENT, 760, ImageSlot.MAX_STORE_HEIGHT, ImageFormat.JPEG, null),
                ImageSlot.ofFit("gallery", 1024, 2048, 2048, ImageFormat.JPEG, null),
                ImageSlot.ofAspect("portrait", 320, "3:4", ImageFormat.JPEG, null),
                ImageSlot.ofFit(LOGO, 400, 800, 800, ImageFormat.PNG, null));
    }

    /**
     * 기본 슬롯에 사이트 설정을 적용한다.
     *
     * @param settings
     *            {@code kasl.image-slots}의 값(슬롯 이름 → 변경)
     * @throws IllegalStateException
     *             값이 규칙을 어길 때. 앱이 시작하지 않는다
     */
    public static ImageSlots resolve(Map<String, ImageSlotSettings> settings) {
        Map<String, ImageSlot> resolved = new LinkedHashMap<>();
        for (ImageSlot slot : defaults()) {
            resolved.put(slot.name(), slot);
        }
        for (Map.Entry<String, ImageSlotSettings> entry : settings.entrySet()) {
            String name = entry.getKey();
            ImageSlotSettings change = entry.getValue();
            if (Boolean.FALSE.equals(change.enabled())) {
                if (REQUIRED.contains(name)) {
                    throw new IllegalStateException(
                            "이미지 슬롯 " + name + "은 코어가 사용하므로 비활성화할 수 없습니다(kasl.image-slots." + name + ".enabled)");
                }
                resolved.remove(name);
                continue;
            }
            try {
                resolved.put(name, apply(name, resolved.get(name), change));
            } catch (IllegalArgumentException e) {
                throw new IllegalStateException("kasl.image-slots." + name + " 설정이 잘못됐습니다: " + e.getMessage(), e);
            }
        }
        return new ImageSlots(resolved);
    }

    private static ImageSlot apply(String name, @Nullable ImageSlot base, ImageSlotSettings change) {
        Integer configuredWidth = change.displayWidth();
        if (base == null && configuredWidth == null) {
            throw new IllegalArgumentException("새 슬롯에는 display-width가 있어야 합니다");
        }
        int displayWidth = configuredWidth != null ? configuredWidth : requireBase(base).displayWidth();
        ImageFormat format = format(change.format(), base);
        List<Integer> variants = change.variants();
        int rules = (change.aspect() == null ? 0 : 1) + (change.fit() == null ? 0 : 1)
                + (change.maxHeight() == null ? 0 : 1);
        if (rules > 1) {
            throw new IllegalArgumentException("세로 규칙은 aspect, fit, max-height 가운데 하나만 지정하세요");
        }
        String aspect = change.aspect();
        String fit = change.fit();
        Integer maxHeight = change.maxHeight();
        if (rules == 0) {
            if (base == null) {
                throw new IllegalArgumentException(
                        "새 슬롯에는 세로 규칙(aspect, fit, max-height 가운데 하나)이 있어야 합니다");
            }
            // 기본 슬롯의 규칙을 그대로 쓴다.
            switch (base.rule()) {
                case ASPECT -> {
                    String fixed = base.aspect();
                    aspect = fixed != null ? fixed : base.aspectMin() + "~" + base.aspectMax();
                }
                case FIT -> fit = fitBoxOf(base);
                case MAX_HEIGHT -> maxHeight = base.maxHeight();
            }
        }
        ImageSlot built = build(name, displayWidth, aspect, fit, maxHeight, format, variants);
        if (variants != null || base == null || base.variantWidths()
                .isEmpty()) {
            return built;
        }
        // 사본 폭을 적지 않은 기본 슬롯은 그 슬롯의 가장 작은 사본 폭을 지킨다(hero는 480을 만들지 않는다).
        int smallest = base.variantWidths()
                .get(0);
        List<Integer> kept = built.variantWidths()
                .stream()
                .filter(width -> width >= smallest)
                .toList();
        return new ImageSlot(built.name(), built.displayWidth(), built.rule(), built.aspect(), built.aspectMin(),
                built.aspectMax(), built.storeWidth(), built.storeHeight(), built.maxHeight(), built.format(), kept);
    }

    private static ImageSlot build(String name, int displayWidth, @Nullable String aspect, @Nullable String fit,
            @Nullable Integer maxHeight, ImageFormat format, @Nullable List<Integer> variants) {
        if (aspect != null) {
            return ImageSlot.ofAspect(name, displayWidth, aspect, format, variants);
        }
        if (fit != null) {
            int cross = fit.indexOf('x');
            return ImageSlot.ofFit(name, displayWidth, Integer.parseInt(fit.substring(0, cross)),
                    Integer.parseInt(fit.substring(cross + 1)), format, variants);
        }
        if (maxHeight == null) {
            throw new IllegalArgumentException("세로 규칙이 없습니다");
        }
        return ImageSlot.ofMaxHeight(name, displayWidth, maxHeight, format, variants);
    }

    /** 기본 슬롯에서 이어받는 상자({@code 가로x세로}). 가로는 기본 슬롯의 보관 폭이다: 사이트가 표시 폭을 키워도 기본 슬롯보다 크게 보관하지 않는다. */
    private static String fitBoxOf(ImageSlot base) {
        return base.storeWidth() + "x" + base.storeHeight();
    }

    private static ImageSlot requireBase(@Nullable ImageSlot base) {
        if (base == null) {
            throw new IllegalArgumentException("새 슬롯에는 display-width가 있어야 합니다");
        }
        return base;
    }

    private static ImageFormat format(@Nullable String configured, @Nullable ImageSlot base) {
        if (configured == null) {
            return base == null ? ImageFormat.JPEG : base.format();
        }
        return configured.toLowerCase(Locale.ROOT)
                .equals("png") ? ImageFormat.PNG : ImageFormat.JPEG;
    }

    /**
     * 켜진 슬롯 전부(기본 슬롯, 그다음 사이트가 더한 슬롯 순서).
     */
    public List<ImageSlot> all() {
        return new ArrayList<>(slots.values());
    }

    /**
     * 이름으로 슬롯을 찾는다. 없거나 끈 슬롯이면 빈 값이다.
     */
    public Optional<ImageSlot> find(String name) {
        return Optional.ofNullable(slots.get(name));
    }

    /**
     * 이름으로 슬롯을 찾는다.
     *
     * @throws IllegalArgumentException
     *             없거나 끈 슬롯일 때
     */
    public ImageSlot require(String name) {
        ImageSlot slot = slots.get(name);
        if (slot == null) {
            throw new IllegalArgumentException("등록되지 않은 이미지 슬롯입니다: " + name);
        }
        return slot;
    }

    /**
     * 프론트 빌드 설정 파일({@code build-settings.ts}의 {@code imageSlots})에 들어갈 슬롯 요약: 이름 →
     * {@code { displayWidth, variants, aspect }}. Gradle 플러그인이 이 값으로 파일을 만들고, 앱은 시작할 때 빌드 산출물의 값과 실행 설정의 값이 같은지 확인한다.
     * 공개 화면의 {@code <Image>}가 기본 {@code sizes}와 비율을 정하는 데 쓴다.
     *
     * @return 이름 순서가 정해진 맵. {@code aspect}는 고정 비율이 없으면 {@code null}
     */
    public Map<String, Map<String, @Nullable Object>> siteConfigSummary() {
        return siteConfigSummary(all());
    }

    /**
     * 슬롯 목록을 프론트 빌드용 요약으로 바꾼다. 상태 없이 값만 계산한다(Gradle 플러그인이 쓴다).
     */
    public static Map<String, Map<String, @Nullable Object>> siteConfigSummary(List<ImageSlot> slots) {
        Map<String, Map<String, @Nullable Object>> summary = new LinkedHashMap<>();
        for (ImageSlot slot : slots) {
            Map<String, @Nullable Object> values = new LinkedHashMap<>();
            values.put("displayWidth", slot.displayWidth());
            values.put("variants", slot.variantWidths());
            values.put("aspect", slot.aspect());
            summary.put(slot.name(), Collections.unmodifiableMap(values));
        }
        return Collections.unmodifiableMap(summary);
    }
}
