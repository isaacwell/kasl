package dev.isaacwell.kasl.moderation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 신고기록목록 CSV의 칸: 표 계산 프로그램이 수식으로 읽지 못하게 한다. */
class ReportRecordsTest {

    @Nested
    @DisplayName("quote 테스트")
    class QuoteTest {

        @ParameterizedTest
        @DisplayName("수식으로 읽힐 수 있는 글자나 줄바꿈으로 시작하는 칸은 앞에 작은따옴표를 붙인다")
        @ValueSource(strings = {"=1+1", "+1", "-1", "@SUM(1)", "\t=1", "\r=1", "\n=1"})
        void quote_formulaLikeStart_isPrefixed(String cell) {
            // When
            String quoted = ReportRecords.quote(cell);

            // Then
            assertThat(quoted).isEqualTo("\"'" + cell + "\"");
        }

        @Test
        @DisplayName("보통의 칸은 큰따옴표로만 감싸고 안의 큰따옴표는 두 번 쓴다")
        void quote_plainCell_isOnlyWrapped() {
            // When
            String quoted = ReportRecords.quote("가\n\"나\"");

            // Then
            assertThat(quoted).isEqualTo("\"가\n\"\"나\"\"\"");
        }
    }
}
