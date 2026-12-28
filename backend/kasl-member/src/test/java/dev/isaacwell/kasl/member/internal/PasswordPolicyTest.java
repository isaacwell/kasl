package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * 회원 비밀번호의 작성 규칙.
 */
class PasswordPolicyTest {

    private static final String EMAIL = "gildong@example.org";

    private static PasswordPolicy createPolicy() {
        return new PasswordPolicy(15, "mysite.example.org");
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("15자 이상이고 두 종류를 섞은 ASCII 비밀번호는 통과한다")
        void check_longMixedAsciiPassword_passes() {
            // Given
            PasswordPolicy policy = createPolicy();

            // When
            Optional<PasswordPolicy.Violation> violation = policy.check("quiet river 9 lamps", EMAIL);

            // Then
            assertThat(violation).isEmpty();
        }

        @ParameterizedTest(name = "{1}")
        @CsvSource(delimiter = '|', value = {"Short-pw-12345|too-short", "onlylowercaseletters|needs-two-kinds",
                "한글이들어간비밀번호abc123|not-ascii", "good-words-here-1234|sequence", "good-words-heeeere-19|sequence",
                "my-gildong-secret-71|contains-identifier", "welcome-to-mysite-site-7|contains-identifier",
                "PasswordPassword1|too-common", "PasswordStandard|too-common", "PerAsperaAdAstra|too-common",
                "MailCreated5240|too-common"})
        @DisplayName("규칙을 어긴 비밀번호는 어긴 규칙의 메시지 키를 돌려준다")
        void check_violatingPassword_returnsMessageKey(String password, String expected) {
            // Given
            PasswordPolicy policy = createPolicy();

            // When
            Optional<PasswordPolicy.Violation> violation = policy.check(password, EMAIL);

            // Then
            assertThat(violation).map(PasswordPolicy.Violation::messageKey)
                    .contains("kasl.member.password." + expected);
        }

        @Test
        @DisplayName("유출 목록은 앞뒤 공백을 자르지 않고 비교한다: 공백을 붙인 비밀번호는 목록의 것과 다르다")
        void check_breachedPasswordWithSpace_isNotCommon() {
            // Given
            PasswordPolicy policy = createPolicy();

            // When
            Optional<PasswordPolicy.Violation> violation = policy.check(" PerAsperaAdAstra", EMAIL);

            // Then
            assertThat(violation).isEmpty();
        }

        @Test
        @DisplayName("128자를 넘는 비밀번호는 받지 않는다")
        void check_tooLongPassword_isRejected() {
            // Given
            PasswordPolicy policy = createPolicy();
            String password = "ab1-".repeat(33);

            // When
            Optional<PasswordPolicy.Violation> violation = policy.check(password, EMAIL);

            // Then
            assertThat(violation).map(PasswordPolicy.Violation::messageKey)
                    .contains("kasl.member.password.too-long");
        }
    }

    @Nested
    @DisplayName("유출 비밀번호 목록 테스트")
    class BreachedListTest {

        @Test
        @DisplayName("해시는 목록을 만드는 도구(PasswordListCommand)와 같은 값이다: 소문자의 UTF-8 SHA-256 앞 8바이트")
        void hash_knownPassword_matchesToolValue() {
            // When
            long hash = PasswordPolicy.hash("passwordstandard");

            // Then
            assertThat(hash).isEqualTo(0xb51d7bea6d0269aaL);
        }

        @Test
        @DisplayName("내장한 해시 목록을 읽는다(10만 개 넘게)")
        void breachedCount_bundledList_isLoaded() {
            // When
            int count = PasswordPolicy.breachedCount();

            // Then
            assertThat(count).isGreaterThan(100_000);
        }
    }
}
