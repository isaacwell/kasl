package dev.isaacwell.kasl.review.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CSV 만들기: BOM, 따옴표 처리, 수식 주입 방지.
 */
class CsvTest {

    @Nested
    @DisplayName("cell 테스트")
    class CellTest {

        @ParameterizedTest
        @ValueSource(strings = {"=1+1", "+82", "-1", "@SUM(A1)"})
        @DisplayName("수식으로 읽힐 수 있는 글자로 시작하는 값에는 작은따옴표를 붙인다")
        void cell_formulaLikeValue_isPrefixed(String value) {
            // Given
            String raw = value;

            // When
            String cell = Csv.cell(raw);

            // Then
            assertThat(cell).isEqualTo("'" + value);
        }

        @Test
        @DisplayName("쉼표나 따옴표가 든 값은 따옴표로 감싸고 안의 따옴표는 두 번 쓴다")
        void cell_commaAndQuote_isQuoted() {
            // Given
            String raw = "이상 없음, \"확인\"";

            // When
            String cell = Csv.cell(raw);

            // Then
            assertThat(cell).isEqualTo("\"이상 없음, \"\"확인\"\"\"");
        }

        @Test
        @DisplayName("숫자는 음수여도 그대로 쓴다")
        void cell_negativeNumber_isUnchanged() {
            // Given
            long value = -3;

            // When
            String cell = Csv.cell(value);

            // Then
            assertThat(cell).isEqualTo("-3");
        }

        @Test
        @DisplayName("값이 없으면 빈 칸이다")
        void cell_null_isEmpty() {
            // Given
            Object value = null;

            // When
            String cell = Csv.cell(value);

            // Then
            assertThat(cell).isEmpty();
        }
    }

    @Nested
    @DisplayName("bytes 테스트")
    class BytesTest {

        @Test
        @DisplayName("UTF-8 BOM으로 시작한다")
        void bytes_content_startsWithBom() {
            // Given
            Csv csv = new Csv().row("제목");

            // When
            byte[] bytes = csv.bytes();

            // Then
            assertThat(bytes).startsWith(0xEF, 0xBB, 0xBF);
        }

        @Test
        @DisplayName("줄마다 CRLF로 끝난다")
        void bytes_rows_endWithCrLf() {
            // Given
            Csv csv = new Csv().row("가", 1)
                    .row("나", 2);

            // When
            String text = new String(csv.bytes(), StandardCharsets.UTF_8);

            // Then
            assertThat(text).endsWith("가,1\r\n나,2\r\n");
        }
    }
}
