package dev.isaacwell.kasl.moderation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.isaacwell.kasl.moderation.ReportTarget;
import dev.isaacwell.kasl.retention.RetentionHoldTargetFinder;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 찾는 방법이 없는 신고 대상이 등록되면 웹 앱이 시작하지 않는다.
 */
class ReportTargetSearchesTest {

    /** 신고 대상 셋: 자기 찾기가 있는 것, 보류 대상 찾기가 맡는 것, 아무 찾기도 없는 것 */
    private static ReportTargetSearches createSearches(@Nullable RetentionHoldTargetFinder finder) {
        ReportTarget own = mock(ReportTarget.class);
        when(own.targetSearch()).thenReturn(mock(RetentionHoldTargetSearch.class));
        ReportTarget shared = mock(ReportTarget.class);
        ReportTarget none = mock(ReportTarget.class);
        Reports reports = mock(Reports.class);
        when(reports.targetTypes()).thenReturn(List.of("own-post", "shared-post", "none-post"));
        when(reports.target("own-post")).thenReturn(own);
        when(reports.target("shared-post")).thenReturn(shared);
        when(reports.target("none-post")).thenReturn(none);
        return new ReportTargetSearches(reports, () -> finder);
    }

    private static RetentionHoldTargetFinder finderFor(String... types) {
        RetentionHoldTargetFinder finder = mock(RetentionHoldTargetFinder.class);
        for (String type : types) {
            when(finder.searchable(type)).thenReturn(true);
        }
        return finder;
    }

    @Nested
    @DisplayName("unsearchable 테스트")
    class UnsearchableTest {

        @Test
        @DisplayName("자기 찾기도 보류 대상 찾기도 없는 종류만 고른다")
        void unsearchable_someWithoutSearch_listsOnlyThose() {
            // Given
            ReportTargetSearches searches = createSearches(finderFor("shared-post"));

            // When
            List<String> missing = searches.unsearchable();

            // Then
            assertThat(missing).containsExactly("none-post");
        }

        @Test
        @DisplayName("원래 화면이 재인증을 요구하는 종류는 재인증이 없는 신고 메뉴의 찾기로 쓰지 않는다")
        void unsearchable_sharedRequiresReauth_isListed() {
            // Given
            RetentionHoldTargetFinder finder = finderFor("shared-post", "none-post");
            when(finder.requiresReauth("shared-post")).thenReturn(true);

            // When
            List<String> missing = createSearches(finder).unsearchable();

            // Then
            assertThat(missing).containsExactly("shared-post");
        }

        @Test
        @DisplayName("보류 대상 찾기가 없는 구성이면 자기 찾기가 없는 종류를 모두 고른다")
        void unsearchable_noFinder_listsAllWithoutOwnSearch() {
            // Given
            ReportTargetSearches searches = createSearches(null);

            // When
            List<String> missing = searches.unsearchable();

            // Then
            assertThat(missing).containsExactly("shared-post", "none-post");
        }
    }

    @Nested
    @DisplayName("requireSearches 테스트")
    class RequireSearchesTest {

        @Test
        @DisplayName("찾는 방법이 없는 종류가 있으면 그 종류를 밝히며 시작을 멈춘다")
        void requireSearches_unsearchableType_refusesToStart() {
            // Given
            ReportTargetSearches searches = createSearches(finderFor("shared-post"));

            // When & Then
            assertThatThrownBy(searches::requireSearches).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("none-post")
                    .hasMessageNotContaining("shared-post");
        }

        @Test
        @DisplayName("찾기가 실제 DB에서 돌지 않는 신고 대상이 있으면 그 종류를 밝히며 시작을 멈춘다")
        void requireSearches_brokenSearch_refusesToStart() {
            // Given
            RetentionHoldTargetSearch broken = mock(RetentionHoldTargetSearch.class);
            doThrow(new IllegalStateException("찾기 SQL이 읽지 않는 필수 열: date")).when(broken)
                    .verify();
            ReportTarget target = mock(ReportTarget.class);
            when(target.targetSearch()).thenReturn(broken);
            Reports reports = mock(Reports.class);
            when(reports.targetTypes()).thenReturn(List.of("own-post"));
            when(reports.target("own-post")).thenReturn(target);

            // When & Then
            assertThatThrownBy(new ReportTargetSearches(reports, () -> null)::requireSearches)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("own-post")
                    .hasMessageContaining("필수 열: date");
        }

        @Test
        @DisplayName("모든 종류를 찾을 수 있으면 시작한다")
        void requireSearches_allSearchable_passes() {
            // Given
            ReportTargetSearches searches = createSearches(finderFor("shared-post", "none-post"));

            // When & Then
            assertThatCode(searches::requireSearches).doesNotThrowAnyException();
        }
    }
}
