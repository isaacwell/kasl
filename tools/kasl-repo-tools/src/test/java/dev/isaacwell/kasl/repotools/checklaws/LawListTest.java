package dev.isaacwell.kasl.repotools.checklaws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LawListTest {

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("자료 줄과 그 아래 시행 예정을 읽고, -는 값 없음으로 읽는다")
        void parse_rowsAndNext() {
            // When
            List<LawList.Row> rows = LawFixtures.rows(LawFixtures.LAWS);
            List<LawList.Row> numberless = LawFixtures.rows(LawFixtures.LAWS.replace("no=21445 todo", "no=- todo"));

            // Then
            assertThat(numberless.getFirst()
                    .nexts()).extracting(LawList.Next::number)
                    .containsOnlyNulls();
            assertThat(rows).hasSize(2);
            LawList.Row law = rows.getFirst();
            assertThat(law.label()).isEqualTo("R-PIPA law 개인정보 보호법");
            assertThat(law.effective()).isEqualTo(LocalDate.of(2026, 9, 11));
            assertThat(law.deadline()).isEqualTo(LocalDate.of(2027, 7, 12));
            assertThat(law.nexts()).containsExactly(new LawList.Next(LocalDate.of(2027, 3, 9), "21445", "제2조를 봅니다"));
            LawList.Row guide = rows.get(1);
            assertThat(guide.id()).isNull();
            assertThat(guide.cites()).containsExactly("작성지침(");
        }

        @Test
        @DisplayName("also의 번호를 쉼표로 나눠 읽고, 대조한 날이 -이면 기한이 없다")
        void parse_alsoAndUnchecked() {
            // When
            LawList.Row row = LawFixtures.rows(
                    "R-SAFE admrul id=73493 no=2026-9 ef=2026-07-01 checked=- also=2025-9,2023-6 at=README.md name=기준")
                    .getFirst();

            // Then
            assertThat(row.also()).containsExactly("2025-9", "2023-6");
            assertThat(row.deadline()).isNull();
        }

        @ParameterizedTest
        @DisplayName("형식이 다르면 줄 번호와 이유를 알린다")
        @CsvSource(delimiter = '|', textBlock = """
                R-A law id=1 no=2 ef=2026-01-01 at=x name=n                                | checked의 값이 없습니다
                R-A law id=1 no=2 ef=2026-13-01 checked=- at=x name=n                      | ef의 날짜가 yyyy-MM-dd가 아닙니다
                R-A law id=1 no=2 ef=- checked=- at=x name=n                               | id, no, ef의 값이 있어야
                R-A law id=1 no=002 ef=2026-01-01 checked=- at=x name=n                    | 앞의 0 없이
                R-A bill id=1 no=2 ef=2026-01-01 checked=- at=x name=n                     | 모르는 종류입니다: bill
                r-a law id=1 no=2 ef=2026-01-01 checked=- at=x name=n                      | 식별자의 모양이 다릅니다
                R-A law id=1 no=2 ef=2026-01-01 checked=- on=x name=n                      | 모르는 값입니다: on
                R-A law id=1 id=1 no=2 ef=2026-01-01 checked=- at=x name=n                 | id가 두 번
                R-A guide id=1 no=2 ef=- checked=- at=x name=n                             | id와 ef는 -입니다
                R-A guide id=- no=- ef=- checked=- cite=지침( at=x name=n                    | cite를 쓰려면
                R-A guide id=- no=- ef=- checked=- name=n                                  | at에 반영한 파일이 없습니다
                next ef=2027-01-01 no=- todo=봅니다                                          | next 앞에 자료 줄이 없습니다
                """)
        void parse_malformed(String line, String reason) {
            // When, Then
            assertThatThrownBy(() -> LawFixtures.rows("# 머리말\n" + line)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageStartingWith("scripts/laws.txt:2: ")
                    .hasMessageContaining(reason);
        }

        @Test
        @DisplayName("식별자와 종류가 같은 줄이 둘이거나 자료가 없으면 거부한다")
        void parse_duplicateOrEmpty() {
            // Given
            String row = "R-A law id=1 no=2 ef=2026-01-01 checked=- at=x name=n\n";

            // When, Then
            assertThatThrownBy(() -> LawFixtures.rows(row + row)).hasMessageContaining("R-A law이 두 번 나옵니다");
            assertThatThrownBy(() -> LawFixtures.rows("# 없음")).hasMessageContaining("자료가 없습니다");
        }
    }
}
