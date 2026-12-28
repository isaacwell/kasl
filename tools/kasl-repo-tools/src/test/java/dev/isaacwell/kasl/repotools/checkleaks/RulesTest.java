package dev.isaacwell.kasl.repotools.checkleaks;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.regex.MatchResult;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 내부 설계 기록의 참조를 찾는 정규식({@link Rules#INTERNAL_REF_PATTERN}). 견본의 번호는 지어낸 것이다. */
class RulesTest {

    private static List<String> found(String text) {
        return Rules.INTERNAL_REF_PATTERN.matcher(text)
                .results()
                .map(MatchResult::group)
                .toList();
    }

    @Nested
    @DisplayName("INTERNAL_REF_PATTERN 테스트")
    class InternalRefTest {

        @ParameterizedTest(name = "{0} → {1}")
        @DisplayName("결정 번호를 항목 표시·범위·나열까지 한 덩어리로 찾는다")
        @CsvSource(delimiter = '|', textBlock = """
                가린다(L117).                 | L117
                가린다(L117 ②)               | L117 ②
                가린다(L117 ②·③)             | L117 ②·③
                가린다(L117 ⑤⑥ 보완)         | L117 ⑤⑥
                가린다(L58 바뀜)              | L58 바뀜
                묶음 (U1~U9)                  | U1~U9
                묶음 (D21·O41)                | D21·O41
                시작 점검(Q5)                 | Q5
                T50: 불안정한 테스트          | T50
                """)
        void internalRef_numbers_foundAsOneChunk(String text, String expected) {
            assertThat(found(text)).containsExactly(expected);
        }

        @Test
        @DisplayName("조사가 바로 붙은 번호도 찾는다")
        void internalRef_particleAttached_found() {
            assertThat(found("L117이 L102를 바꾸고 W100의 짝")).containsExactly("L117", "L102", "W100");
        }

        @ParameterizedTest
        @DisplayName("결정의 경위와 작업 묶음, 설계의 절, 내부 검토의 회차를 찾는다")
        @ValueSource(strings = {"사용자 결정 9.7", "사용자 결정", "사용자 지적", "에이전트 결정", "사용자 확인 2026-12", "2026-12-05 결정",
                "2026-12-04 보안 검토", "결정 5·13", "묶음 D", "묶음 B2", "보완 ⓒ", "보완 2 ⓔ", "설계 9.0 안 A", "사용성 검토 3회차", "사용성 검토",
                "5회차 검토",
                "G-7 ④", "WP3b", "OPS-8"})
        void internalRef_decisionHistory_found(String text) {
            assertThat(found("그대로 둔다(" + text + ")")).containsExactly(text);
        }

        @Test
        @DisplayName("설계 문서의 이름과 번호로 줄여 적은 절, 내부 문서 폴더의 경로를 찾는다")
        void internalRef_designDocuments_found() {
            // 문서의 이름은 이어 붙여 만든다: 이 파일이 check leaks의 private-doc 규칙에 걸리지 않게
            String decisions = "decisions" + ".md";
            assertThat(found("20-implementation.md \"DB\", " + decisions + ", internal-docs/x")).containsExactly(
                    "20-implementation.md", decisions, "internal-docs/");
            assertThat(found("비밀번호 규칙 (15-member \"비밀번호\")")).containsExactly("15-member \"");
            assertThat(found("점검 중 확인 (13 \"메모리 상한\")")).containsExactly("13 \"");
        }

        @ParameterizedTest
        @DisplayName("공개 근거와 모양이 같은 다른 글은 찾지 않는다")
        @ValueSource(strings = {"개인정보 보호법 제17조 ② 1호", "시행령 제34조의2 ①", "KWCAG 6.2.1, WCAG 1.4.5",
                "버전 1.4.3, v1.65, E2E, H2O",
                "2026-01-01T00:00:00Z", "'T00:00:00+09:00'", "Alt+F9, Insert+F7", "%EB%B4%A0",
                "UTF-8, SHA-256, ISO-8601",
                "<path d=\"M12 4l-9 9\"/>", "M4 6h10M18 6h2", "'H2'", "\"F10\"", "<H3>", "사용자 확인(UV) 표시",
                "npm 오류 E401·E404, E503",
                "WCAG 기법 G203, G173", "사용자 지시문",
                "번역 묶음 API",
                "신고 결정 3건", "docs/environment/roles/01-proxy.md", "name-01.md", "배포 04 단계"})
        void internalRef_publicReferences_notFound(String text) {
            assertThat(found(text)).isEmpty();
        }
    }
}
