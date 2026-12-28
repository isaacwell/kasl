package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.security.Argon2Hashing;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 회원 비밀번호의 해시: Argon2id + 페퍼, 페퍼 변경.
 */
class PasswordHasherTest {

    private static final String PEPPER_ONE = "test-pepper-number-one-0123456789abcdef";

    private static final String PEPPER_TWO = "test-pepper-number-two-0123456789abcdef";

    private static final String PASSWORD = "quiet river 9 lamps";

    @Nested
    @DisplayName("hash 테스트")
    class HashTest {

        @Test
        @DisplayName("해시는 Argon2id이고 페퍼의 지문이 앞에 붙으며 비밀번호 원문이 들어 있지 않다")
        void hash_password_producesPrefixedArgon2idHash() {
            // Given
            PasswordHasher hasher = new PasswordHasher(PEPPER_ONE, List.of(), new Argon2Hashing(2));

            // When
            String hash = hasher.hash(PASSWORD);

            // Then
            assertThat(hash).startsWith("{argon2id-p" + PasswordHasher.pepperIdOf(PEPPER_ONE)
                    + "}$argon2id$v=19$m=19456,t=2,p=1$")
                    .doesNotContain(PASSWORD);
        }

        @Test
        @DisplayName("같은 비밀번호도 해시할 때마다 값이 다르다(솔트)")
        void hash_samePasswordTwice_producesDifferentHashes() {
            // Given
            PasswordHasher hasher = new PasswordHasher(PEPPER_ONE, List.of(), new Argon2Hashing(2));

            // When
            String first = hasher.hash(PASSWORD);
            String second = hasher.hash(PASSWORD);

            // Then
            assertThat(first).isNotEqualTo(second);
        }
    }

    @Nested
    @DisplayName("matches 테스트")
    class MatchesTest {

        @Test
        @DisplayName("맞는 비밀번호만 통과한다")
        void matches_correctAndWrongPassword_onlyCorrectPasses() {
            // Given
            PasswordHasher hasher = new PasswordHasher(PEPPER_ONE, List.of(), new Argon2Hashing(2));
            String hash = hasher.hash(PASSWORD);

            // When
            boolean correct = hasher.matches(PASSWORD, hash);
            boolean wrong = hasher.matches(PASSWORD + "!", hash);

            // Then
            assertThat(new boolean[]{correct, wrong}).containsExactly(true, false);
        }

        @Test
        @DisplayName("페퍼가 다르면 같은 비밀번호도 통과하지 못한다")
        void matches_differentPepper_fails() {
            // Given
            String hash = new PasswordHasher(PEPPER_ONE, List.of(), new Argon2Hashing(2)).hash(PASSWORD);
            PasswordHasher other = new PasswordHasher(PEPPER_TWO, List.of(), new Argon2Hashing(2));

            // When
            boolean matches = other.matches(PASSWORD, hash);

            // Then
            assertThat(matches).isFalse();
        }

        @Test
        @DisplayName("페퍼를 바꾼 뒤에도 예전 페퍼의 해시를 확인할 수 있고 다시 저장해야 한다고 알린다")
        void matches_hashOfPreviousPepper_passesAndNeedsRehash() {
            // Given
            String oldHash = new PasswordHasher(PEPPER_ONE, List.of(), new Argon2Hashing(2)).hash(PASSWORD);
            PasswordHasher rotated = new PasswordHasher(PEPPER_TWO, List.of(PEPPER_ONE), new Argon2Hashing(2));

            // When
            boolean matches = rotated.matches(PASSWORD, oldHash);
            boolean needsRehash = rotated.needsRehash(oldHash);

            // Then
            assertThat(new boolean[]{matches, needsRehash}).containsExactly(true, true);
        }

        @Test
        @DisplayName("모르는 형식의 값과는 어떤 비밀번호도 맞지 않는다")
        void matches_unknownFormat_fails() {
            // Given
            PasswordHasher hasher = new PasswordHasher(PEPPER_ONE, List.of(), new Argon2Hashing(2));

            // When
            boolean matches = hasher.matches(PASSWORD, "plain:" + PASSWORD);

            // Then
            assertThat(matches).isFalse();
        }
    }

    @Nested
    @DisplayName("pepperIdOf 테스트")
    class PepperIdOfTest {

        @Test
        @DisplayName("지문은 16진수 8자이고 같은 페퍼는 늘 같은 지문, 다른 페퍼는 다른 지문이다")
        void pepperIdOf_twoPeppers_isStableAndDistinct() {
            // When
            String first = PasswordHasher.pepperIdOf(PEPPER_ONE);
            String again = PasswordHasher.pepperIdOf(PEPPER_ONE);
            String other = PasswordHasher.pepperIdOf(PEPPER_TWO);

            // Then
            assertThat(first).matches("[0-9a-f]{8}")
                    .isEqualTo(again)
                    .isNotEqualTo(other);
        }

        @Test
        @DisplayName("같은 페퍼를 두 번 주면 거부하고 오류 문장에 값을 넣지 않는다")
        void passwordHasher_samePepperTwice_throwsWithoutValue() {
            // When & Then
            assertThatThrownBy(() -> new PasswordHasher(PEPPER_ONE, List.of(PEPPER_ONE), new Argon2Hashing(2)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining(PasswordHasher.pepperIdOf(PEPPER_ONE))
                    .hasMessageNotContaining(PEPPER_ONE);
        }
    }
}
