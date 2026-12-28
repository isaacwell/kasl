package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.web.internal.RedirectRuleSet;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 옛 주소 리다이렉트 규칙의 판정: 똑같은 주소의 규칙, 접두 규칙, 끝까지 따라가기.
 */
class RedirectRuleSetTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    private static RedirectRule createExact(String oldPath, String newPath) {
        return new RedirectRule(0, oldPath, newPath, false, "admin", null, null, NOW);
    }

    private static RedirectRule createPrefix(String oldPath, String newPath) {
        return new RedirectRule(0, oldPath, newPath, true, "board", null, null, NOW);
    }

    @Nested
    @DisplayName("resolve 테스트")
    class ResolveTest {

        @Test
        @DisplayName("똑같은 주소의 규칙이 있으면 새 경로를 준다")
        void resolve_exactRule_returnsNewPath() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createExact("/old", "/new")));

            // When
            String target = rules.resolve("/old");

            // Then
            assertThat(target).isEqualTo("/new");
        }

        @Test
        @DisplayName("똑같은 주소의 규칙은 그 아래의 주소에는 맞지 않는다")
        void resolve_exactRule_doesNotMatchChildPath() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createExact("/old", "/new")));

            // When
            String target = rules.resolve("/old/12");

            // Then
            assertThat(target).isNull();
        }

        @Test
        @DisplayName("접두 규칙은 아래의 주소를 새 경로 아래의 같은 뒷부분으로 보낸다")
        void resolve_prefixRule_keepsRemainder() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createPrefix("/boards/old", "/boards/new")));

            // When
            String target = rules.resolve("/boards/old/12");

            // Then
            assertThat(target).isEqualTo("/boards/new/12");
        }

        @Test
        @DisplayName("접두 규칙은 앞 글자만 같은 다른 주소에는 맞지 않는다")
        void resolve_prefixRule_doesNotMatchSiblingWithSamePrefix() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createPrefix("/boards/old", "/boards/new")));

            // When
            String target = rules.resolve("/boards/older");

            // Then
            assertThat(target).isNull();
        }

        @Test
        @DisplayName("똑같은 주소의 규칙이 접두 규칙보다 먼저다")
        void resolve_exactAndPrefix_prefersExact() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createPrefix("/boards/old", "/boards/new"),
                    createExact("/boards/old/12", "/boards/other/12")));

            // When
            String target = rules.resolve("/boards/old/12");

            // Then
            assertThat(target).isEqualTo("/boards/other/12");
        }

        @Test
        @DisplayName("접두 규칙이 여럿 맞으면 옛 경로가 가장 긴 것을 쓴다")
        void resolve_nestedPrefixes_prefersLongest() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet
                    .of(List.of(createPrefix("/a", "/x"), createPrefix("/a/b", "/y")));

            // When
            String target = rules.resolve("/a/b/c");

            // Then
            assertThat(target).isEqualTo("/y/c");
        }

        @Test
        @DisplayName("새 경로가 첫 화면인 접두 규칙은 뒷부분을 첫 화면 바로 아래로 보낸다")
        void resolve_prefixRuleToRoot_joinsWithSingleSlash() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createPrefix("/old", "/")));

            // When
            List<String> targets = List.of(String.valueOf(rules.resolve("/old")), String.valueOf(rules.resolve(
                    "/old/about")));

            // Then
            assertThat(targets).containsExactly("/", "/about");
        }
    }

    @Nested
    @DisplayName("resolveFully 테스트")
    class ResolveFullyTest {

        @Test
        @DisplayName("맞는 규칙이 없으면 받은 경로 그대로다")
        void resolveFully_noRule_returnsSamePath() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of());

            // When
            String target = rules.resolveFully("/page");

            // Then
            assertThat(target).isEqualTo("/page");
        }

        @Test
        @DisplayName("규칙이 이어져 있으면 끝까지 따라간다")
        void resolveFully_chain_followsToEnd() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createExact("/a", "/b"), createExact("/b", "/c")));

            // When
            String target = rules.resolveFully("/a");

            // Then
            assertThat(target).isEqualTo("/c");
        }

        @Test
        @DisplayName("돌고 도는 규칙이면 null이다")
        void resolveFully_cycle_returnsNull() {
            // Given
            RedirectRuleSet rules = RedirectRuleSet.of(List.of(createExact("/a", "/b"), createExact("/b", "/a")));

            // When
            String target = rules.resolveFully("/a");

            // Then
            assertThat(target).isNull();
        }
    }
}
