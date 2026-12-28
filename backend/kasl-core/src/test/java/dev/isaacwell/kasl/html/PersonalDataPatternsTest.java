package dev.isaacwell.kasl.html;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 보내기 전의 개인정보 패턴 검사. 값은 모두 지어낸 것이다(문서용 번호와 예시 도메인).
 */
class PersonalDataPatternsTest {

    private final PersonalDataPatterns detector = new PersonalDataPatterns();

    @Nested
    @DisplayName("find 테스트")
    class FindTest {

        @ParameterizedTest
        @CsvSource({"연락처는 010-0000-0000입니다,PHONE", "전화 01000000000 으로,PHONE", "+82 10-0000-0000,PHONE",
                "사무실 02-000-0000,PHONE", "문의 031) 000-0000,PHONE", "메일 someone@example.com 로,EMAIL",
                "주민번호 900101-1000000,RESIDENT_NUMBER", "9001011000000,RESIDENT_NUMBER",
                "등록번호 900101-5000000,FOREIGNER_NUMBER", "카드 4111 1111 1111 1111,CARD_NUMBER",
                "4111-1111-1111-1111,CARD_NUMBER", "여권 M12345678 입니다,PASSPORT_NUMBER",
                "면허 11-00-000000-00,DRIVER_LICENSE"})
        @DisplayName("개인정보 패턴을 종류별로 찾는다")
        void find_textWithPersonalData_returnsKind(String text, PersonalDataKind expected) {
            // Given, When
            Set<PersonalDataKind> kinds = detector.find(text);

            // Then
            assertThat(kinds).containsExactly(expected);
        }

        @ParameterizedTest
        @ValueSource(strings = {"2026년 11월 28일 오전 10시 30분", "행사 참가비는 15,000원입니다", "우편번호 04524, 3층 301호",
                "주문번호 1234 5678 9012 3456", "총 20261128123명 중", "버전 1.2.3-rc.1", "사업자등록번호 000-00-00000"})
        @DisplayName("날짜, 금액, 검증 숫자가 맞지 않는 긴 숫자는 개인정보로 잡지 않는다")
        void find_textWithoutPersonalData_returnsEmpty(String text) {
            // Given, When
            Set<PersonalDataKind> kinds = detector.find(text);

            // Then
            assertThat(kinds).isEmpty();
        }

        @Test
        @DisplayName("한 글에 여러 종류가 있으면 모두 돌려준다")
        void find_textWithSeveralKinds_returnsAll() {
            // Given
            String text = "담당 010-0000-0000, someone@example.com";

            // When
            Set<PersonalDataKind> kinds = detector.find(text);

            // Then
            assertThat(kinds).containsExactlyInAnyOrder(PersonalDataKind.PHONE, PersonalDataKind.EMAIL);
        }

        @ParameterizedTest
        @ValueSource(strings = {"<span>900101</span>-<b>1000000</b>", "９００１０１－１００００００", "900101–1000000",
                "900101—1000000", "900101‐1000000", "900101&#45;1000000", "900101&ndash;1000000",
                "9001&#48;1-1000000", "900101-<!-- 주석 -->1000000", "900101\u200B-1000000",
                "900101 - 1000000", "900101- 1000000", "900101 -1000000", "900101&nbsp;–&nbsp;1000000"})
        @DisplayName("HTML에 쪼개 넣거나 전각 숫자·다른 붙임표로 쓴 주민등록번호도 찾는다")
        void find_obfuscatedResidentNumber_returnsKind(String text) {
            // Given, When
            Set<PersonalDataKind> kinds = detector.find(text);

            // Then
            assertThat(kinds).containsExactly(PersonalDataKind.RESIDENT_NUMBER);
        }

        @Test
        @DisplayName("표의 칸처럼 블록 요소로 나뉜 숫자는 한 번호로 이어 붙이지 않는다")
        void find_digitsInSeparateBlocks_returnsEmpty() {
            // Given
            String text = "<table><tr><td>900101</td><td>참석</td><td>1000000</td></tr></table><p>2026</p><p>1128</p>"
                    + "<table><tr><td>900101</td><td>-</td><td>1000000</td></tr></table>";

            // When
            Set<PersonalDataKind> kinds = detector.find(text);

            // Then
            assertThat(kinds).isEmpty();
        }
    }

    @Nested
    @DisplayName("mask 테스트")
    class MaskTest {

        @Test
        @DisplayName("찾은 자리만 종류 기호로 바꾸고 나머지 글은 그대로 둔다")
        void mask_textWithPersonalData_replacesOnlyMatches() {
            // Given
            String text = "문의: 010-0000-0000 (someone@example.com) 평일 9시~18시";

            // When
            String masked = detector.mask(text);

            // Then
            assertThat(masked).isEqualTo("문의: [PHONE] ([EMAIL]) 평일 9시~18시");
        }

        @Test
        @DisplayName("주민등록번호는 전화번호로 나눠 잡히지 않고 통째로 가려진다")
        void mask_residentNumber_masksWhole() {
            // Given
            String text = "번호 900101-1000000 확인";

            // When
            String masked = detector.mask(text);

            // Then
            assertThat(masked).isEqualTo("번호 [RESIDENT_NUMBER] 확인");
        }

        @Test
        @DisplayName("붙임표 옆에 공백이 있는 주민등록번호도 통째로 가려진다")
        void mask_residentNumberWithSpacedHyphen_masksWhole() {
            // Given
            String text = "번호 900101 - 1000000 확인";

            // When
            String masked = detector.mask(text);

            // Then
            assertThat(masked).isEqualTo("번호 [RESIDENT_NUMBER] 확인");
        }

        @Test
        @DisplayName("태그 사이에 쪼개 넣은 주민등록번호는 꾸밈을 걷어 낸 글에서 가린다(번호가 남지 않는다)")
        void mask_residentNumberSplitByTags_leavesNoDigits() {
            // Given
            String text = "<p>번호 <span>900101</span>-<b>1000000</b> 확인</p>";

            // When
            String masked = detector.mask(text);

            // Then
            assertThat(masked).contains("[RESIDENT_NUMBER]")
                    .doesNotContain("900101", "1000000");
        }

        @Test
        @DisplayName("전각 숫자로 쓴 전화번호도 가린다")
        void mask_fullWidthPhone_masks() {
            // Given
            String text = "연락처 ０１０－００００－００００ 입니다";

            // When
            String masked = detector.mask(text);

            // Then
            assertThat(masked).isEqualTo("연락처 [PHONE] 입니다");
        }
    }
}
