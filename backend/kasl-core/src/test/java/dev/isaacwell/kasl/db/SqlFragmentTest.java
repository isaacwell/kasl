package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 상수로만 만든 SQL 조각. */
class SqlFragmentTest {

    @Nested
    @DisplayName("join 테스트")
    class JoinTest {

        @Test
        @DisplayName("조각들을 구분자로 잇고 빈 목록이면 빈 조각이다")
        void join_parts_joinsWithSeparator() {
            // Given
            List<SqlFragment> parts = List.of(SqlFragment.of("a = :a"), SqlFragment.of("b = :b"));

            // When
            SqlFragment joined = SqlFragment.join(" AND ", parts);

            // Then
            assertThat(joined.sql()).isEqualTo("a = :a AND b = :b");
            assertThat(SqlFragment.join(" AND ", List.of())
                    .isEmpty()).isTrue();
        }

        @Test
        @DisplayName("빈 조각도 한 자리를 차지해 조각 사이마다 구분자를 둔다")
        void join_emptyParts_keepsSeparatorPerPosition() {
            // Given
            List<SqlFragment> parts = List.of(SqlFragment.empty(), SqlFragment.of("a"), SqlFragment.empty());

            // When
            SqlFragment joined = SqlFragment.join(",", parts);

            // Then
            assertThat(joined.sql()).isEqualTo(",a,");
        }
    }

    @Nested
    @DisplayName("append 테스트")
    class AppendTest {

        @Test
        @DisplayName("조각과 상수 글을 차례로 잇는다")
        void append_fragmentAndConstant_concatenates() {
            // When
            SqlFragment fragment = SqlFragment.of("(")
                    .append(SqlFragment.of("x"))
                    .append(")");

            // Then
            assertThat(fragment.sql()).isEqualTo("(x)");
        }
    }

    @Nested
    @DisplayName("parameter 테스트")
    class ParameterTest {

        @Test
        @DisplayName("이름 앞에 콜론을 붙인다")
        void parameter_validName_returnsPlaceholder() {
            // When
            SqlFragment parameter = SqlFragment.parameter("offHoursR1From");

            // Then
            assertThat(parameter.sql()).isEqualTo(":offHoursR1From");
        }

        @Test
        @DisplayName("영문자·숫자·밑줄이 아닌 글자가 든 이름은 받지 않는다")
        void parameter_invalidName_throws() {
            // When / Then
            assertThatThrownBy(() -> SqlFragment.parameter("a OR 1=1")).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> SqlFragment.parameter("1a")).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("number 테스트")
    class NumberTest {

        @Test
        @DisplayName("정수를 십진수 글로 넣는다")
        void number_value_returnsDecimal() {
            // When / Then
            assertThat(SqlFragment.number(-15)
                    .sql()).isEqualTo("-15");
        }
    }

    @Nested
    @DisplayName("quoteIdentifier 테스트")
    class QuoteIdentifierTest {

        @Test
        @DisplayName("큰따옴표로 감싸고 안의 큰따옴표는 두 번 적는다")
        void quoteIdentifier_embeddedQuote_doublesIt() {
            // When
            String quoted = SqlFragment.quoteIdentifier("a\"b");

            // Then
            assertThat(quoted).isEqualTo("\"a\"\"b\"");
        }
    }
}
