package dev.isaacwell.kasl.repotools.checkpins;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RedirectsTest {

    /** 인증 값이 든 주소(가짜 값). */
    private static final String TARGET = "https://api.example/search?key=fake-key";

    @Nested
    @DisplayName("next 테스트")
    class NextTest {

        @Test
        @DisplayName("절대 주소와 상대 주소를 따라가고, http에서 http나 https로 가는 이동은 받는다")
        void next_valid_resolves() {
            // When, Then
            assertThat(Redirects.next(TARGET, "https://store.example/a?b=1")).isEqualTo("https://store.example/a?b=1");
            assertThat(Redirects.next(TARGET, "/login")).isEqualTo("https://api.example/login");
            assertThat(Redirects.next("http://a.example/x", "http://a.example/y")).isEqualTo("http://a.example/y");
            assertThat(Redirects.next("http://a.example/x", "https://a.example/x")).isEqualTo("https://a.example/x");
        }

        @Test
        @DisplayName("잘못된 이동 주소는 확인하지 못한 것으로 알리고, 메시지에 호스트만 적어 인증 값을 남기지 않는다")
        void next_malformed_unreachableWithoutAddress() {
            // When, Then
            for (String location : List.of("https://api.example/a b?key=fake-key", "https:///a?key=fake-key",
                    "ftp://api.example/?key=fake-key", "mailto:fake-key", "https://under_score/?key=fake-key")) {
                assertThatThrownBy(() -> Redirects.next(TARGET, location)).as(location)
                        .isInstanceOf(Http.Unreachable.class)
                        .hasNoCause()
                        .hasMessageContaining("api.example")
                        .hasMessageNotContaining("fake-key");
            }
        }

        @Test
        @DisplayName("https에서 http로 내려가는 이동은 거절한다")
        void next_downgrade_refused() {
            // When, Then
            for (String location : List.of("http://api.example/search?key=fake-key", "HTTP://store.example/")) {
                assertThatThrownBy(() -> Redirects.next(TARGET, location)).as(location)
                        .isInstanceOf(Http.Unreachable.class)
                        .hasMessageContaining("http로")
                        .hasMessageNotContaining("fake-key");
            }
        }
    }
}
