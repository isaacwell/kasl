package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 첫 HTML의 표시: 스타일이 읽는 이름만 받고 HTML을 깨뜨릴 수 있는 값은 거절하는지.
 */
class PublicPageTest {

    @Nested
    @DisplayName("withFlag 테스트")
    class WithFlagTest {

        @Test
        @DisplayName("추가한 순서로 한 번씩 남고, 뒤에 초기 데이터를 추가해도 그대로다")
        void withFlag_repeated_keepsOrderOnce() {
            // When
            PublicPage page = PublicPage.dataOnly()
                    .withFlag("notice")
                    .withFlag("popup-zone-content")
                    .withFlag("notice")
                    .withData("/api/public/notice", "글");

            // Then
            assertThat(page.flags()).containsExactly("notice", "popup-zone-content");
        }

        @ParameterizedTest(name = "[{0}]")
        @ValueSource(strings = {"", "Notice", "1notice", "-notice", "no tice", "notice\"", "a>b", "공지", "notice\n",
                "a23456789012345678901234567890123"})
        @DisplayName("형식이 어긋난 표시는 거절하고 받은 값을 메시지에 넣지 않는다")
        void withFlag_invalidName_throws(String flag) {
            // Given
            PublicPage page = PublicPage.dataOnly();

            // When & Then
            assertThatIllegalArgumentException().isThrownBy(() -> page.withFlag(flag))
                    .withMessageStartingWith("첫 HTML의 표시는 영문 소문자로 시작하고")
                    .withMessageEndingWith("넣지 마세요.");
        }

        @Test
        @DisplayName("표시는 32자까지, 한 페이지에 8개까지 추가할 수 있다")
        void withFlag_limits() {
            // Given
            PublicPage page = PublicPage.dataOnly()
                    .withFlag("a2345678901234567890123456789012");
            for (int index = 1; index < 8; index++) {
                page = page.withFlag("flag-" + index);
            }
            PublicPage full = page;

            // When & Then
            assertThat(full.flags()).hasSize(8);
            assertThatIllegalArgumentException().isThrownBy(() -> full.withFlag("one-more"))
                    .withMessageContaining("8개까지");
        }
    }
}
