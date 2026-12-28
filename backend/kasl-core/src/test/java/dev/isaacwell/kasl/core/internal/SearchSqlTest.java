package dev.isaacwell.kasl.core.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 찾기 SQL의 페이지·정렬·건수와 시작할 때의 열 확인. */
class SearchSqlTest {

    private static final Map<String, Object> PARAMS = Map.of("id", 0L);

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static SearchSql createSql(SqlFragment sql) {
        return new SearchSql(db(), sql, Set.of("author"));
    }

    @Nested
    @DisplayName("page 테스트")
    class PageTest {

        /** 날짜가 같은 세 행과 최근 한 행, 날짜가 없는 한 행. */
        private static final SqlFragment ROWS = SqlFragment.of("""
                SELECT * FROM (VALUES
                    (1, '가', DATE '2026-01-01'), (2, '나', DATE '2026-01-01'), (3, '다', DATE '2026-01-01'),
                    (4, '라', DATE '2026-02-01'), (5, '마', CAST(NULL AS date))) AS rows (id, label, date)
                 WHERE :id = 0 OR id = :id
                """);

        @Test
        @DisplayName("최근 날짜부터, 같은 날짜는 번호가 큰 것부터, 날짜가 없는 것은 끝에 준다")
        void page_sameDate_ordersById() {
            // When
            PageResponse<Long> first = createSql(ROWS).page(PARAMS, new PageRequestParams(1, 2),
                    (row, n) -> row.getLong(
                            "id"));
            PageResponse<Long> second = createSql(ROWS).page(PARAMS, new PageRequestParams(2, 2), (row, n) -> row
                    .getLong("id"));
            PageResponse<Long> third = createSql(ROWS).page(PARAMS, new PageRequestParams(3, 2),
                    (row, n) -> row.getLong(
                            "id"));

            // Then
            assertThat(first.items()).containsExactly(4L, 3L);
            assertThat(second.items()).containsExactly(2L, 1L);
            assertThat(third.items()).containsExactly(5L);
            assertThat(third.totalItems() + " " + third.totalPages()).isEqualTo("5 3");
        }

        @Test
        @DisplayName("끝을 넘은 페이지는 비어 있고 전체 건수는 그대로다")
        void page_pastEnd_isEmpty() {
            // When
            PageResponse<Long> page = createSql(ROWS).page(PARAMS, new PageRequestParams(9, 20),
                    (row, n) -> row.getLong(
                            "id"));

            // Then
            assertThat(page.items()
                    .size() + " " + page.totalItems()).isEqualTo("0 5");
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("필수 열과 아는 열만 읽으면 통과한다")
        void verify_knownColumns_passes() {
            assertThatCode(() -> createSql(
                    SqlFragment.of("SELECT 1 AS id, 'a' AS label, current_date AS date, 'b' AS author WHERE :id = 1"))
                    .verify(PARAMS))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("필수 열이 없으면 그 이름을 밝히며 멈춘다")
        void verify_missingColumn_namesIt() {
            assertThatThrownBy(
                    () -> createSql(SqlFragment.of("SELECT 1 AS id, 'a' AS label WHERE :id = 1")).verify(PARAMS))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("읽지 않는 필수 열: date");
        }

        @Test
        @DisplayName("모르는 열이 있으면 그 이름을 밝히며 멈춘다: 이름을 잘못 적은 열이 조용히 비지 않는다")
        void verify_unknownColumn_namesIt() {
            assertThatThrownBy(() -> createSql(
                    SqlFragment.of("SELECT 1 AS id, 'a' AS label, current_date AS date, 'b' AS writer WHERE :id = 1"))
                    .verify(PARAMS))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("모르는 열: writer");
        }

        @Test
        @DisplayName("실행되지 않는 SQL이면 그 SQL을 보이며 멈춘다")
        void verify_brokenSql_showsIt() {
            assertThatThrownBy(
                    () -> createSql(SqlFragment.of("SELECT id FROM no_such_table WHERE id = :id")).verify(PARAMS))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("no_such_table");
        }

        @Test
        @DisplayName("번호 조건이 없는 SQL은 받지 않는다")
        void create_withoutId_refuses() {
            assertThatThrownBy(() -> createSql(SqlFragment.of("SELECT 1 AS id")))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("id = :id");
        }
    }
}
