package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

class SearchPatternTest {

    @Nested
    @DisplayName("contains 테스트")
    class ContainsTest {

        @Test
        @DisplayName("검색어의 %, _, \\는 와일드카드가 아니라 글자 그대로 찾도록 이스케이프한다")
        void contains_wildcards_areEscaped() {
            // Given
            String query = "100%_할인\\";

            // When
            Optional<String> pattern = SearchPattern.contains(query);

            // Then
            assertThat(pattern).contains("%100\\%\\_할인\\\\%");
        }

        @Test
        @DisplayName("앞뒤 공백을 떼고 이어진 공백을 하나로 줄인다")
        void contains_extraWhitespace_isNormalized() {
            // Given
            String query = "  총회   안내 ";

            // When
            Optional<String> pattern = SearchPattern.contains(query);

            // Then
            assertThat(pattern).contains("%총회 안내%");
        }

        @Test
        @DisplayName("공백뿐인 검색어는 조건 없음으로 본다")
        void contains_blank_returnsEmpty() {
            // Given
            String query = "   ";

            // When
            Optional<String> pattern = SearchPattern.contains(query);

            // Then
            assertThat(pattern).isEmpty();
        }

        @Test
        @DisplayName("길이 상한을 넘는 검색어는 잘라 낸다")
        void contains_tooLong_isTruncated() {
            // Given
            String query = "가".repeat(500);

            // When
            Optional<String> pattern = SearchPattern.contains(query);

            // Then
            assertThat(pattern).get()
                    .asString()
                    .hasSize(SearchPattern.MAX_LENGTH + 2);
        }
    }

    @Nested
    @DisplayName("PageRequestParams 테스트")
    class PageRequestParamsTest {

        @Test
        @DisplayName("1부터 세는 쪽 번호를 Spring Data의 0부터 세는 번호로 바꾼다")
        void toPageable_pageThree_isIndexTwo() {
            // Given
            PageRequestParams params = new PageRequestParams(3, 10);

            // When
            int index = params.toPageable(Sort.unsorted())
                    .getPageNumber();

            // Then
            assertThat(index).isEqualTo(2);
        }

        @Test
        @DisplayName("범위를 벗어난 번호와 크기는 범위 안으로 맞춘다")
        void constructor_outOfRange_isClamped() {
            // Given
            int page = -5;
            int size = 5000;

            // When
            PageRequestParams params = new PageRequestParams(page, size);

            // Then
            assertThat(params).isEqualTo(new PageRequestParams(1, PageRequestParams.MAX_SIZE));
        }

        @Test
        @DisplayName("건너뛸 행 수를 계산한다")
        void offset_pageThreeSizeTen_isTwenty() {
            // Given
            PageRequestParams params = new PageRequestParams(3, 10);

            // When
            long offset = params.offset();

            // Then
            assertThat(offset).isEqualTo(20);
        }
    }

    @Nested
    @DisplayName("PageResponse 테스트")
    class PageResponseTest {

        @Test
        @DisplayName("전체 수와 크기로 전체 쪽 수를 올림해 계산한다")
        void of_totalNotDivisible_roundsUpTotalPages() {
            // Given
            PageRequestParams params = new PageRequestParams(1, 10);

            // When
            PageResponse<String> response = PageResponse.of(List.of("a"), params, 21);

            // Then
            assertThat(response.totalPages()).isEqualTo(3);
        }

        @Test
        @DisplayName("항목을 바꿔도 쪽 정보는 그대로다")
        void map_items_keepsPageInfo() {
            // Given
            PageResponse<String> response = PageResponse.of(List.of("a", "bb"), new PageRequestParams(2, 10), 12);

            // When
            PageResponse<Integer> mapped = response.map(String::length);

            // Then
            assertThat(mapped).isEqualTo(new PageResponse<>(List.of(1, 2), 2, 10, 12, 2));
        }
    }

    @Nested
    @DisplayName("forTitle 테스트")
    class ForTitleTest {

        @Test
        @DisplayName("앞뒤 공백을 떼고 이어진 공백을 하나로 줄인다")
        void forTitle_whitespace_isNormalized() {
            assertThat(SearchPattern.forTitle("  총회   안내 ")).contains("총회 안내");
        }

        @Test
        @DisplayName("30자까지는 그대로, 넘으면 30자에서 잘라 …을 붙인다")
        void forTitle_longQuery_isCut() {
            assertThat(List.of(SearchPattern.forTitle("가".repeat(30)), SearchPattern.forTitle("가".repeat(31))))
                    .containsExactly(Optional.of("가".repeat(30)), Optional.of("가".repeat(30) + "…"));
        }

        @Test
        @DisplayName("자른 끝의 공백은 뗀다")
        void forTitle_cutAtSpace_stripsTrailingSpace() {
            assertThat(SearchPattern.forTitle("가".repeat(29) + " 나다")).contains("가".repeat(29) + "…");
        }

        @Test
        @DisplayName("글자 수는 코드 포인트로 센다")
        void forTitle_emoji_countsCodePoints() {
            assertThat(SearchPattern.forTitle("😀".repeat(31))).contains("😀".repeat(30) + "…");
        }

        @Test
        @DisplayName("제어 문자를 지우고, 남는 글자가 없으면 빈 값이다")
        void forTitle_controlCharacters_areRemoved() {
            assertThat(List.of(SearchPattern.forTitle("\u0001총회\u009f"), SearchPattern.forTitle("\u0001 \u0002"),
                    SearchPattern.forTitle("   "), SearchPattern.forTitle(null)))
                    .containsExactly(Optional.of("총회"), Optional.empty(), Optional.empty(), Optional.empty());
        }

        @Test
        @DisplayName("전각 공백은 떼고 줄바꿈하지 않는 공백은 남긴다(Java의 strip과 같다)")
        void forTitle_unicodeSpaces_followJavaStrip() {
            assertThat(List.of(SearchPattern.forTitle("\u3000총회\u3000"), SearchPattern.forTitle("\u00a0총회")))
                    .containsExactly(Optional.of("총회"), Optional.of("\u00a0총회"));
        }
    }
}
