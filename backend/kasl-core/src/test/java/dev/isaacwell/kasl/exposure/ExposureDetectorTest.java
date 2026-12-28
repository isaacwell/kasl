package dev.isaacwell.kasl.exposure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 개인정보 노출 후보의 형식 검증과 등급. 값은 모두 지어낸 것이다(형식만 맞춘 번호, 테스트용 카드 번호, 가짜 계좌).
 */
class ExposureDetectorTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC);

    private final ExposureDetector detector = new ExposureDetector(CLOCK);

    private List<ExposureFinding> detect(String text) {
        return detector.detect("body", text, Set.of());
    }

    private static ExposureFinding finding(ExposureKind kind, ExposureGrade grade, int count) {
        return new ExposureFinding("body", kind, grade, count, false);
    }

    @Nested
    @DisplayName("detect 테스트")
    class DetectTest {

        @Test
        @DisplayName("하이픈으로 적은 주민등록번호는 확실이다")
        void detect_hyphenatedResidentNumber_returnsCertain() {
            // Given, When
            List<ExposureFinding> findings = detect("신청자 900101-1234560 입니다");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.RESIDENT_NUMBER, ExposureGrade.CERTAIN, 1));
        }

        @ParameterizedTest(name = "[{index}]")
        @CsvSource({"번호 900101 - 1234560 확인,SUSPECT", "주민번호 900101 - 1234560,CERTAIN",
                "번호 900101 - 1234568 확인,CERTAIN"})
        @DisplayName("붙임표 옆에 공백이 있으면 문맥어나 검증 숫자가 맞을 때만 확실로 본다(날짜와 금액을 줄표로 이은 글일 수 있다)")
        void detect_spacedHyphen_gradesByContext(String text, ExposureGrade expected) {
            // Given, When
            List<ExposureFinding> findings = detect(text);

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.RESIDENT_NUMBER, expected, 1));
        }

        @Test
        @DisplayName("검증숫자가 맞지 않아도 날짜가 맞는 13자리는 의심으로 남긴다(2020년 10월 뒤 번호)")
        void detect_bareNumberWithWrongCheckDigit_returnsSuspect() {
            // Given, When
            List<ExposureFinding> findings = detect("번호 9001011234560 확인");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.RESIDENT_NUMBER, ExposureGrade.SUSPECT, 1));
        }

        @Test
        @DisplayName("하이픈이 없어도 검증숫자가 맞으면 확실로 올린다")
        void detect_bareNumberWithValidCheckDigit_returnsCertain() {
            // Given, When
            List<ExposureFinding> findings = detect("번호 9001011234568 확인");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.RESIDENT_NUMBER, ExposureGrade.CERTAIN, 1));
        }

        @Test
        @DisplayName("앞뒤의 문맥어가 있으면 확실이다")
        void detect_bareNumberWithContext_returnsCertain() {
            // Given, When
            List<ExposureFinding> findings = detect("주민번호 9001011234560");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.RESIDENT_NUMBER, ExposureGrade.CERTAIN, 1));
        }

        @Test
        @DisplayName("외국인등록번호는 따로 센다")
        void detect_foreignerNumber_returnsForeignerKind() {
            // Given, When
            List<ExposureFinding> findings = detect("등록 920505-5123453");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.FOREIGNER_NUMBER, ExposureGrade.CERTAIN, 1));
        }

        @ParameterizedTest
        @ValueSource(strings = {"900230-1234560", "991231-3234560", "900101-1******", "111111-1111111",
                "카드 4111 1111 1111 1111", "주문번호 110-123-456789", "M70412893 모델", "11-23-456789-01 부품",
                "문의 010-1234-5678", "someone@example.com 으로", "2026-12-10 행사"})
        @DisplayName("없는 날짜, 뒤의 날짜, 가린 값, 견본 값, 문맥어 없는 계좌·여권·면허, 하나뿐인 연락처는 올리지 않는다")
        void detect_notExposure_returnsEmpty(String text) {
            // Given, When
            List<ExposureFinding> findings = detect(text);

            // Then
            assertThat(findings).isEmpty();
        }

        @Test
        @DisplayName("발급사 앞자리가 맞는 카드번호는 확실, 모르는 앞자리는 의심이다")
        void detect_cardNumbers_gradesByIssuer() {
            // Given, When
            List<ExposureFinding> findings = detect("결제 4532-0151-1283-0366, 참고 1234567812345670");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.CARD_NUMBER, ExposureGrade.CERTAIN, 1),
                    finding(ExposureKind.CARD_NUMBER, ExposureGrade.SUSPECT, 1));
        }

        @Test
        @DisplayName("아메리칸 익스프레스의 4-6-5 표기(15자리)도 카드번호로 찾는다")
        void detect_amexFourSixFive_returnsCard() {
            // Given, When
            List<ExposureFinding> findings = detect("결제 카드 3745-281093-61723");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.CARD_NUMBER, ExposureGrade.CERTAIN, 1));
        }

        @Test
        @DisplayName("1MB 본문에 후보가 수만 개여도 넉넉한 시간 안에 끝난다(줄 번호·겹침을 후보마다 처음부터 세지 않는다)")
        void detect_largeBodyWithManyCandidates_finishesInTime() {
            // Given
            StringBuilder text = new StringBuilder();
            for (int index = 0; text.length() < 1_000_000; index++) {
                text.append("담당 010-")
                        .append(3000 + index % 6000)
                        .append('-')
                        .append(7000 + index % 2000)
                        .append(" 계좌 ")
                        .append(110_000_000_000L + index * 7L)
                        .append('\n');
            }
            String body = text.toString();

            // When
            List<ExposureFinding> findings = assertTimeout(Duration.ofSeconds(30), () -> detect(body));

            // Then
            assertThat(findings).extracting(ExposureFinding::kind)
                    .contains(ExposureKind.PHONE, ExposureKind.ACCOUNT_NUMBER);
        }

        @Test
        @DisplayName("은행 이름과 그 은행의 자리 수가 맞는 계좌번호는 확실이다")
        void detect_accountWithBankName_returnsCertain() {
            // Given, When
            List<ExposureFinding> findings = detect("후원 계좌: 신한은행 110-123-456789");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.ACCOUNT_NUMBER, ExposureGrade.CERTAIN, 1));
        }

        @Test
        @DisplayName("은행 이름 없이 입금 같은 문맥어만 있으면 의심이다")
        void detect_accountWithWordOnly_returnsSuspect() {
            // Given, When
            List<ExposureFinding> findings = detect("아래로 입금해 주세요 3333-01-2345678");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.ACCOUNT_NUMBER, ExposureGrade.SUSPECT, 1));
        }

        @Test
        @DisplayName("허용 값으로 등록한 계좌는 올리지 않는다")
        void detect_allowedAccount_returnsEmpty() {
            // Given
            Set<String> allowed = Set.of(ExposureDetector.allowKey("110-123-456789"));

            // When
            List<ExposureFinding> findings = detector.detect("body", "후원 계좌: 신한은행 110-123-456789", allowed);

            // Then
            assertThat(findings).isEmpty();
        }

        @Test
        @DisplayName("여권번호와 운전면허번호는 문맥어가 있을 때 확실이다")
        void detect_passportAndLicenseWithContext_returnsCertain() {
            // Given, When
            List<ExposureFinding> findings = detect("여권번호 M70412893<p>운전면허 11-23-456789-01</p>");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.PASSPORT_NUMBER, ExposureGrade.CERTAIN, 1),
                    finding(ExposureKind.DRIVER_LICENSE, ExposureGrade.CERTAIN, 1));
        }

        @Test
        @DisplayName("태그 사이에 쪼개진 번호도 찾는다")
        void detect_numberSplitByTags_returnsFinding() {
            // Given, When
            List<ExposureFinding> findings = detect("<p><span>900101</span>-<b>1234560</b></p>");

            // Then
            assertThat(findings).containsExactly(finding(ExposureKind.RESIDENT_NUMBER, ExposureGrade.CERTAIN, 1));
        }

        @Test
        @DisplayName("같은 종류가 다섯 줄에 되풀이되면 명단으로 보고 의심을 확실로 올린다")
        void detect_listOfBareNumbers_returnsCertainList() {
            // Given
            String table = "<table><tr><td>가</td><td>9001011234560</td></tr><tr><td>나</td><td>8503152345670</td></tr>"
                    + "<tr><td>다</td><td>8808081122330</td></tr><tr><td>라</td><td>7707072121210</td></tr>"
                    + "<tr><td>마</td><td>9512311987650</td></tr></table>";

            // When
            List<ExposureFinding> findings = detect(table);

            // Then
            assertThat(findings).containsExactly(
                    new ExposureFinding("body", ExposureKind.RESIDENT_NUMBER, ExposureGrade.CERTAIN, 5, true));
        }

        @Test
        @DisplayName("전화번호는 명단일 때만 의심으로 올린다")
        void detect_phoneList_returnsSuspectList() {
            // Given
            String text = "가 010-1234-5670\n나 010-2345-6781\n다 010-3456-7892\n라 010-4567-8903\n마 010-5678-9014";

            // When
            List<ExposureFinding> findings = detect(text);

            // Then
            assertThat(findings)
                    .containsExactly(new ExposureFinding("body", ExposureKind.PHONE, ExposureGrade.SUSPECT, 5, true));
        }
    }

    @Nested
    @DisplayName("mask 테스트")
    class MaskTest {

        @ParameterizedTest(name = "[{index}]")
        @CsvSource(delimiter = '|', value = {"신청자 900101-1234560|900101-1234560", "여권 M70412893|M70412893",
                "면허 11-23-456789-01|11-23-456789-01", "카드 4532-0151-1283-0366|4532-0151-1283-0366",
                "후원 110-123-456789|110-123-456789", "결제 3745-281093-61723|3745-281093-61723"})
        @DisplayName("주민등록번호·여권·운전면허·카드·계좌번호의 자리는 등급·문맥과 관계없이 모두 가린다")
        void mask_eachKind_hidesValue(String text, String value) {
            // Given, When
            String masked = detector.mask(text);

            // Then
            assertThat(List.of(masked.contains(value), masked.replaceAll("[^0-9]", "")
                    .contains(value.replaceAll("[^0-9]", "")), masked.startsWith(text.substring(0, 2))))
                    .containsExactly(false, false, true);
        }
    }

    @Nested
    @DisplayName("neverAllowed 테스트")
    class NeverAllowedTest {

        @ParameterizedTest(name = "[{index}]")
        @ValueSource(strings = {"900101-1234560", "900101 - 1234560", "9001011234560", "m70412893", "11-23-456789-01",
                "4532-0151-1283-0366"})
        @DisplayName("주민·외국인등록번호, 여권·운전면허·카드번호로 보이는 값은 허용 값으로 받지 않는다")
        void neverAllowed_sensitiveValue_returnsTrue(String value) {
            // Given, When
            boolean never = detector.neverAllowed(value);

            // Then
            assertThat(never).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"02-0000-1234", "110-123-456789", "office@example.org"})
        @DisplayName("대표번호·후원 계좌·대표 이메일은 허용 값으로 받는다")
        void neverAllowed_publicValue_returnsFalse(String value) {
            // Given, When
            boolean never = detector.neverAllowed(value);

            // Then
            assertThat(never).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = {"2026-12-25에 02-0000-1234로 전화해 확인", "12월 25일 010-0000-1234로 건 전화에서 가입한 이메일을 확인",
                "20261225 10:30 방문, 신분증 확인 뒤 돌려줌", "251225 - 1차 통화, 251226 - 2차 통화", "접수 번호 S 202 612 25로 확인",
                "접수 번호 251 225 100 000 1로 확인", "접수 번호 411 111 111 111 111 1로 확인"})
        @DisplayName("전화번호와 날짜가 든 문장, 오류 문구가 알려 주는 대로 세 자리씩 띄어 적은 접수 번호는 신분증의 번호로 보지 않는다")
        void neverAllowed_ordinarySentence_returnsFalse(String value) {
            // Given, When
            boolean never = detector.neverAllowed(value);

            // Then
            assertThat(never).isFalse();
        }
    }

    @Nested
    @DisplayName("allowKey 테스트")
    class AllowKeyTest {

        @Test
        @DisplayName("숫자만 남기고 이메일은 소문자로 둔다")
        void allowKey_values_normalizes() {
            // Given, When
            List<String> keys = List.of(ExposureDetector.allowKey("02-1234-5678"),
                    ExposureDetector.allowKey(" Office@Example.org "));

            // Then
            assertThat(keys).containsExactly("0212345678", "office@example.org");
        }
    }
}
