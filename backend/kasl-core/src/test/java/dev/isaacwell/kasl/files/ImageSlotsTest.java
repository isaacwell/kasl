package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties.ImageSlotSettings;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 기본 슬롯과 사이트별 변경({@code kasl.image-slots.*}), 시작할 때의 검증.
 */
class ImageSlotsTest {

    private static ImageSlotSettings createDisplayWidth(int displayWidth) {
        return new ImageSlotSettings(null, displayWidth, null, null, null, null, null);
    }

    private static ImageSlotSettings createDisabled() {
        return new ImageSlotSettings(false, null, null, null, null, null, null);
    }

    private static ImageSlotSettings createNew(@Nullable Integer displayWidth, @Nullable String aspect,
            @Nullable String fit, @Nullable Integer maxHeight, @Nullable String format) {
        return new ImageSlotSettings(null, displayWidth, aspect, fit, maxHeight, format, null);
    }

    /** {@code 이름 보관폭x보관세로 형식 사본폭} 모양의 한 줄. */
    private static List<String> describe(ImageSlots slots) {
        return slots.all()
                .stream()
                .map(slot -> slot.name() + " " + slot.storeWidth() + "x" + slot.storeHeight() + " " + slot.format()
                        .extension() + " " + slot.variantWidths())
                .toList();
    }

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("설정이 없으면 기본 슬롯 다섯 개가 정해진 값으로 켜진다")
        void resolve_noSettings_hasDefaultSlots() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of();

            // When
            ImageSlots slots = ImageSlots.resolve(settings);

            // Then
            assertThat(describe(slots)).containsExactly("hero 2560x4096 jpg [960, 1440, 1920, 2560]",
                    "content 1520x4096 jpg [480, 960, 1440]", "gallery 2048x2048 jpg [480, 960, 1440, 1920]",
                    "portrait 640x4096 jpg [480]", "logo 800x800 png [480]");
        }

        @Test
        @DisplayName("기본 슬롯 가운데 세로 상한으로 거부하는 것은 content뿐이다")
        void resolve_noSettings_onlyContentRejectsTallImages() {
            // Given
            ImageSlots slots = ImageSlots.resolve(Map.of());

            // When
            List<String> rejecting = slots.all()
                    .stream()
                    .filter(slot -> slot.maxHeight() != null)
                    .map(ImageSlot::name)
                    .toList();

            // Then
            assertThat(rejecting).containsExactly("content");
        }

        @Test
        @DisplayName("기본 슬롯의 표시 폭만 바꾸면 세로 규칙은 그대로이고 보관 폭이 다시 계산된다")
        void resolve_displayWidthChanged_recalculatesStoreWidth() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("portrait", createDisplayWidth(600));

            // When
            ImageSlot portrait = ImageSlots.resolve(settings)
                    .require("portrait");

            // Then
            assertThat(List.of(String.valueOf(portrait.storeWidth()), String.valueOf(portrait.aspect()),
                    portrait.variantWidths()
                            .toString()))
                    .containsExactly("1200", "3:4", "[480, 960]");
        }

        @Test
        @DisplayName("hero의 표시 폭을 바꿔도 480 사본은 만들지 않는다")
        void resolve_heroDisplayWidthChanged_keepsSmallestVariant() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("hero", createDisplayWidth(1440));

            // When
            ImageSlot hero = ImageSlots.resolve(settings)
                    .require("hero");

            // Then
            assertThat(hero.variantWidths()).containsExactly(960, 1440, 1920, 2560);
        }

        @Test
        @DisplayName("끈 슬롯은 목록에서 빠진다")
        void resolve_portraitDisabled_removesSlot() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("portrait", createDisabled());

            // When
            ImageSlots slots = ImageSlots.resolve(settings);

            // Then
            assertThat(slots.find("portrait")).isEmpty();
        }

        @Test
        @DisplayName("content 슬롯은 끌 수 없다")
        void resolve_contentDisabled_fails() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("content", createDisabled());

            // When & Then
            assertThatThrownBy(() -> ImageSlots.resolve(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("content");
        }

        @Test
        @DisplayName("logo 슬롯은 끌 수 없다")
        void resolve_logoDisabled_fails() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("logo", createDisabled());

            // When & Then
            assertThatThrownBy(() -> ImageSlots.resolve(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("logo");
        }

        @Test
        @DisplayName("새 슬롯을 더하면 기본 슬롯 뒤에 붙는다")
        void resolve_newSlot_isAppended() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("program-logo", createNew(320, "1:1", null, null, "png"));

            // When
            ImageSlots slots = ImageSlots.resolve(settings);

            // Then
            assertThat(describe(slots)).last()
                    .isEqualTo("program-logo 640x4096 png [480]");
        }

        @Test
        @DisplayName("세로 규칙이 없는 새 슬롯은 시작을 거부한다")
        void resolve_newSlotWithoutHeightRule_fails() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("banner", createNew(600, null, null, null, null));

            // When & Then
            assertThatThrownBy(() -> ImageSlots.resolve(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.image-slots.banner");
        }

        @Test
        @DisplayName("표시 폭이 없는 새 슬롯은 시작을 거부한다")
        void resolve_newSlotWithoutDisplayWidth_fails() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("banner", createNew(null, "2:1", null, null, null));

            // When & Then
            assertThatThrownBy(() -> ImageSlots.resolve(settings)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("세로 규칙을 둘 적은 슬롯은 시작을 거부한다")
        void resolve_twoHeightRules_fails() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("banner", createNew(600, "2:1", null, 1000, null));

            // When & Then
            assertThatThrownBy(() -> ImageSlots.resolve(settings)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("세로 상한이 4096을 넘는 슬롯은 시작을 거부한다")
        void resolve_maxHeightOverCoreLimit_fails() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("long", createNew(760, null, null, 8192, null));

            // When & Then
            assertThatThrownBy(() -> ImageSlots.resolve(settings)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("표시 폭이 2560을 넘는 슬롯은 시작을 거부한다")
        void resolve_displayWidthOverLimit_fails() {
            // Given
            Map<String, ImageSlotSettings> settings = Map.of("hero", createDisplayWidth(3000));

            // When & Then
            assertThatThrownBy(() -> ImageSlots.resolve(settings)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("siteConfigSummary 테스트")
    class SiteConfigSummaryTest {

        @Test
        @DisplayName("기본 슬롯의 요약은 프론트의 기본 슬롯 값과 같다")
        void siteConfigSummary_defaults_matchesFrontendDefaults() {
            // Given
            ImageSlots slots = ImageSlots.resolve(Map.of());
            Map<String, String> expected = new LinkedHashMap<>();
            expected.put("hero", "{displayWidth=1280, variants=[960, 1440, 1920, 2560], aspect=null}");
            expected.put("content", "{displayWidth=760, variants=[480, 960, 1440], aspect=null}");
            expected.put("gallery", "{displayWidth=1024, variants=[480, 960, 1440, 1920], aspect=null}");
            expected.put("portrait", "{displayWidth=320, variants=[480], aspect=3:4}");
            expected.put("logo", "{displayWidth=400, variants=[480], aspect=null}");

            // When
            Map<String, String> summary = new LinkedHashMap<>();
            slots.siteConfigSummary()
                    .forEach((name, values) -> summary.put(name, values.toString()));

            // Then
            assertThat(summary).containsExactlyEntriesOf(expected);
        }
    }
}
