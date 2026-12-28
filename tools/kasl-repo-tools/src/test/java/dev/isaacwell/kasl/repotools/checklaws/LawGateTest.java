package dev.isaacwell.kasl.repotools.checklaws;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class LawGateTest {

    private static final List<String> CHANGELOG = List.of("# 바뀐 것", "## 0.2.0 (2027-02-01)", "### 법령 반영", "- 없음",
            "- 법령 확인 기준일: 2027-01-12 (`scripts/laws.txt`)", "### 고친 것", "- 2027-01-31", "## 0.1.0", "- 첫 버전");

    /** 시행 예정이 없는 자료. 기한은 2027-07-12다. */
    private static final String PLAIN = "R-A law id=1 no=2 ef=2026-01-01 checked=2027-01-12 at=x name=법";

    private static List<String> problems(String laws, String version, String today) {
        return LawGate.problems(LawFixtures.rows(laws), CHANGELOG, version, LocalDate.parse(today));
    }

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("원문을 대조한 날에서 6개월이 되는 날까지 통과하고 다음 날부터 막는다")
        void problems_sixMonthBoundary() {
            // When, Then
            assertThat(problems(PLAIN, "0.2.0", "2027-07-12")).isEmpty();
            assertThat(problems(PLAIN, "0.2.0", "2027-07-13")).singleElement()
                    .asString()
                    .contains("R-A law 법", "대조한 날 2027-01-12", "기한 2027-07-12");
        }

        @Test
        @DisplayName("원문을 대조한 날이 없는 자료가 하나라도 있으면 막는다")
        void problems_uncheckedRow() {
            // When
            List<String> problems = problems(PLAIN + "\nT-B terms id=- no=- ef=- checked=- at=x name=약관", "0.2.0",
                    "2027-02-01");

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("T-B terms 약관", "대조한 날이 없습니다");
        }

        @Test
        @DisplayName("시행 예정은 시행일 전날까지 통과하고 시행일부터 막는다")
        void problems_nextInForce() {
            // When, Then
            assertThat(problems(LawFixtures.LAWS, "0.2.0", "2027-03-08")).isEmpty();
            assertThat(problems(LawFixtures.LAWS, "0.2.0", "2027-03-09")).singleElement()
                    .asString()
                    .contains("2027-03-09에 시행되었습니다", "제2조를 봅니다");
        }

        @Test
        @DisplayName("패치 버전도 보고, 그 버전의 구역에 법령 반영이 없으면(다른 버전에만 있어도) 막는다")
        void problems_changelogSection() {
            // When, Then
            for (String version : List.of("0.1.0", "0.2.1", "0.2.01")) {
                assertThat(problems(PLAIN, version, "2027-02-01")).as(version)
                        .singleElement()
                        .asString()
                        .contains(version + " 구역", "법령 반영");
            }
        }

        @Test
        @DisplayName("법령 반영에 기준일의 실제 날짜가 없으면 막는다: 날짜 자리의 안내 글, 없는 날짜, 다른 줄이나 다른 절의 날짜는 치지 않는다")
        void problems_changelogDate() {
            // When, Then
            for (String line : List.of("- 법령 확인 기준일: 릴리스할 때 적습니다.", "- 법령 확인 기준일: 2027-02-30", "- 없음(2027-01-12)")) {
                List<String> changelog = List.of("## 0.2.0", "### 법령 반영", line, "### 확인한 범위",
                        "- 법령 확인 기준일: 2027-01-12");
                assertThat(LawGate.problems(LawFixtures.rows(PLAIN), changelog, "0.2.0", LocalDate.parse(
                        "2027-02-01"))).as(line)
                        .singleElement()
                        .asString()
                        .contains("0.2.0 구역", "법령 확인 기준일");
            }
        }
    }
}
