package dev.isaacwell.kasl.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 설정 묶음(사이트 설정 화면의 탭): 이름 모양, 기본 묶음, 같은 id의 다른 정의.
 */
class SettingGroupTest {

    @Nested
    @DisplayName("new 테스트")
    class NewTest {

        @Test
        @DisplayName("묶음 이름에 대문자나 점이 있으면 만들 수 없다")
        void new_invalidId_throws() {
            // When & Then
            assertThatThrownBy(() -> new SettingGroup("Site.extra", "site.settings.group.extra", 600))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("제목 키가 비면 만들 수 없다")
        void new_blankTitleKey_throws() {
            // When & Then
            assertThatThrownBy(() -> new SettingGroup("extra", " ", 600)).isInstanceOf(IllegalArgumentException.class);
        }

    }

    @Nested
    @DisplayName("group 테스트")
    class GroupTest {

        @Test
        @DisplayName("묶음을 붙이지 않은 키는 \"기타\" 묶음에 들어간다")
        void group_notGiven_returnsOther() {
            // Given
            SettingKey<String> key = SettingKey.builder("test.key", SettingTypes.STRING, "")
                    .build();

            // When
            SettingGroup group = key.group();

            // Then
            assertThat(group).isEqualTo(SettingGroup.OTHER);
        }
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("같은 묶음을 여러 곳에서 써도 등록된다")
        void register_sameGroupTwice_succeeds() {
            // Given
            SettingGroup group = new SettingGroup("extra", "site.settings.group.extra", 600);
            SettingKey<String> first = SettingKey.builder("site.first", SettingTypes.STRING, "")
                    .group(group)
                    .build();
            SettingKey<String> second = SettingKey.builder("site.second", SettingTypes.STRING, "")
                    .group(new SettingGroup("extra", "site.settings.group.extra", 600))
                    .build();

            // When
            int count = Settings.register(List.of(() -> List.of(first), () -> List.of(second)))
                    .size();

            // Then
            assertThat(count).isEqualTo(2);
        }

        @Test
        @DisplayName("같은 id에 다른 순서가 오면 시작하지 않는다")
        void register_sameIdDifferentOrder_throws() {
            // Given
            SettingKey<String> first = SettingKey.builder("site.first", SettingTypes.STRING, "")
                    .group(new SettingGroup("extra", "site.settings.group.extra", 600))
                    .build();
            SettingKey<String> second = SettingKey.builder("site.second", SettingTypes.STRING, "")
                    .group(new SettingGroup("extra", "site.settings.group.extra", 700))
                    .build();
            List<SettingDefinitions> definitions = List.of(() -> List.of(first, second));

            // When & Then
            assertThatThrownBy(() -> Settings.register(definitions)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("extra");
        }

        @Test
        @DisplayName("코어 묶음의 id를 다른 제목으로 쓰면 시작하지 않는다")
        void register_coreIdDifferentTitle_throws() {
            // Given
            SettingKey<String> core = SettingKey.builder("site.first", SettingTypes.STRING, "")
                    .group(SettingGroup.BASIC)
                    .build();
            SettingKey<String> site = SettingKey.builder("site.second", SettingTypes.STRING, "")
                    .group(new SettingGroup("basic", "site.settings.group.basic", SettingGroup.BASIC.order()))
                    .build();
            List<SettingDefinitions> definitions = List.of(() -> List.of(core), () -> List.of(site));

            // When & Then
            assertThatThrownBy(() -> Settings.register(definitions)).isInstanceOf(IllegalStateException.class);
        }
    }
}
