package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 정보주체 찾기의 결과에 넣는 값.
 */
class DataSubjectCandidateTest {

    @ParameterizedTest
    @CsvSource({
            "hong@example.org, ho***@example.org",
            "abc@example.org, a***@example.org",
            "ab@example.org, a***@example.org",
            "a@example.org, a***@example.org",
            "가나다라@example.org, 가나***@example.org",
            "@example.org, ***@example.org",
            "not-an-address, ***",
    })
    @DisplayName("이메일의 앞 두 글자만 보이고, @ 앞이 세 글자 이하면 한 글자만 보인다")
    void maskEmail_shortLocalPart_showsOneLetter(String email, String masked) {
        // Given / When
        String result = DataSubjectCandidate.maskEmail(email);

        // Then
        assertThat(result).isEqualTo(masked);
    }
}
