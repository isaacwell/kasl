package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.board.BoardProperties.BoardSetting;
import dev.isaacwell.kasl.board.DeclaredBoards.BoardName;
import dev.isaacwell.kasl.board.DeclaredBoards.DeclaredBoard;
import dev.isaacwell.kasl.board.internal.BoardBuildSettings;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/**
 * 사이트 설정에 적은 게시판 목록의 검사와 이름.
 */
class DeclaredBoardsTest {

    private static final Map<String, String> NAMES = Map.of("ko", "공지사항", "en", "Notices");

    private static KaslLocales createLocales() {
        return new KaslLocales("ko", List.of("ko", "en"));
    }

    private static BoardSetting createSetting(String slug, String... formerSlugs) {
        return new BoardSetting(slug, NAMES, List.of(formerSlugs));
    }

    private static DeclaredBoards createBoards(BoardSetting... settings) {
        return DeclaredBoards.of(new BoardProperties(List.of(settings)), createLocales());
    }

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @Test
        @DisplayName("적은 순서대로 게시판이 된다")
        void of_settings_keepsOrder() {
            // Given
            BoardSetting notice = createSetting("notice");
            BoardSetting archive = createSetting("archive");

            // When
            DeclaredBoards boards = createBoards(notice, archive);

            // Then
            assertThat(boards.all()).extracting(DeclaredBoard::slug)
                    .containsExactly("notice", "archive");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Notice", "1notice", "공지", "no_tice", "-notice", "no tice",
                "a12345678901234567890123456789012345678901234567890"})
        @DisplayName("주소 이름이 규칙(소문자로 시작, 소문자·숫자·붙임표, 50자까지)에 맞지 않으면 시작을 막는다")
        void of_invalidSlug_isRejected(String slug) {
            // Given
            BoardSetting setting = createSetting(slug);

            // When & Then
            assertThatThrownBy(() -> createBoards(setting)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.board.boards");
        }

        @Test
        @DisplayName("같은 주소 이름을 두 번 적으면 시작을 막는다")
        void of_duplicateSlug_isRejected() {
            // Given
            BoardSetting setting = createSetting("notice");

            // When & Then
            assertThatThrownBy(() -> createBoards(setting, setting)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("notice");
        }

        @Test
        @DisplayName("옛 주소 이름이 지금 쓰는 게시판의 주소 이름과 겹치면 시작을 막는다")
        void of_formerSlugInUse_isRejected() {
            // Given
            BoardSetting notice = createSetting("notice");
            BoardSetting news = createSetting("news", "notice");

            // When & Then
            assertThatThrownBy(() -> createBoards(notice, news)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("former-slugs");
        }

        @Test
        @DisplayName("켠 언어의 이름이 빠지면 시작을 막고 빠진 언어를 알린다")
        void of_missingName_isRejected() {
            // Given
            BoardSetting setting = new BoardSetting("notice", Map.of("ko", "공지사항"), List.of());

            // When & Then
            assertThatThrownBy(() -> createBoards(setting)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("name.en");
        }

        @Test
        @DisplayName("켜지 않은 언어의 이름이 있으면 시작을 막는다")
        void of_unknownLocaleName_isRejected() {
            // Given
            BoardSetting setting = new BoardSetting("notice", Map.of("ko", "공지사항", "en", "Notices", "ja", "お知らせ"), List
                    .of());

            // When & Then
            assertThatThrownBy(() -> createBoards(setting)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ja");
        }
    }

    @Nested
    @DisplayName("nameOf 테스트")
    class NameOfTest {

        @Test
        @DisplayName("그 언어의 이름을 준다")
        void nameOf_enabledLocale_returnsItsName() {
            // Given
            DeclaredBoards boards = createBoards(createSetting("notice"));

            // When
            BoardName name = boards.nameOf("notice", "en");

            // Then
            assertThat(name).isEqualTo(new BoardName("Notices", "en"));
        }

        @Test
        @DisplayName("사이트에서 끈 언어면 기본 언어의 이름과 그 언어를 준다")
        void nameOf_disabledLocale_fallsBackToDefault() {
            // Given
            DeclaredBoards boards = createBoards(createSetting("notice"));

            // When
            BoardName name = boards.nameOf("notice", "ja");

            // Then
            assertThat(name).isEqualTo(new BoardName("공지사항", "ko"));
        }

        @Test
        @DisplayName("설정에 없는 게시판이면 주소 이름을 준다")
        void nameOf_undeclaredBoard_returnsSlug() {
            // Given
            DeclaredBoards boards = createBoards(createSetting("notice"));

            // When
            String name = boards.defaultNameOf("closed");

            // Then
            assertThat(name).isEqualTo("closed");
        }
    }

    @Nested
    @DisplayName("BoardBuildSettings.value 테스트")
    class BuildSettingsValueTest {

        @Test
        @DisplayName("프론트 빌드 설정에는 주소 이름과 언어별 이름만 적은 순서대로 넣는다")
        void value_boards_listsSlugAndNames() {
            // Given
            Binder binder = new Binder(new MapConfigurationPropertySource(Map.of("kasl.board.boards[0].slug", "notice",
                    "kasl.board.boards[0].name.ko", "공지사항", "kasl.board.boards[0].name.en", "Notices",
                    "kasl.board.boards[0].former-slugs[0]", "news")));

            // When
            Object value = new BoardBuildSettings().value(binder, createLocales());

            // Then
            assertThat(value).isEqualTo(List.of(Map.of("slug", "notice", "name", NAMES)));
        }

        @Test
        @DisplayName("게시판을 적지 않으면 빈 목록이다")
        void value_noBoards_isEmpty() {
            // Given
            Binder binder = new Binder(new MapConfigurationPropertySource(Map.of()));

            // When
            Object value = new BoardBuildSettings().value(binder, createLocales());

            // Then
            assertThat(value).isEqualTo(List.of());
        }
    }
}
