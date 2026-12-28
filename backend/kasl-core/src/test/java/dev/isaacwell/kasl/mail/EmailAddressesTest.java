package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 이메일 주소의 검사와 정규화: 받는 사람 하나의 addr-spec만 받는다.
 */
class EmailAddressesTest {

    @Nested
    @DisplayName("normalize 테스트")
    class NormalizeTest {

        @Test
        @DisplayName("앞뒤 공백을 떼고 도메인만 소문자로 바꾼다")
        void normalize_mixedCase_lowersDomainOnly() {
            // Given
            String raw = "  John.Doe+Tag@Example.ORG ";

            // When
            Optional<String> normalized = EmailAddresses.normalize(raw);

            // Then
            assertThat(normalized).contains("John.Doe+Tag@example.org");
        }

        @ParameterizedTest
        @DisplayName("표시 이름, 주석, 꺾쇠, 쉼표, 그룹 문법처럼 실제 받는 사람이 입력과 달라지는 값은 받지 않는다")
        @ValueSource(strings = {"1<victim@example.org>", "(3)victim@example.org", "victim@example.org(4)",
                "\"x\"<victim@example.org>", "<victim@example.org>", "victim@example.org,", "a:victim@example.org;",
                "victim@example.org, other@example.org", "victim @example.org", "victim@example .org",
                "vic\ttim@example.org", "victim@example.org\r\nBcc: x@example.org", "victim\u0000@example.org",
                "\"quoted\"@example.org", "victim@[127.0.0.1]", "victim@example", "@example.org", "victim@",
                "a@b@example.org", "victim@.example.org", "victim@example..org", "victim@example.org.",
                ".victim@example.org", "vic..tim@example.org", "victim@-example.org", "victim\\x@example.org"})
        void normalize_notSingleAddrSpec_isEmpty(String raw) {
            // When
            Optional<String> normalized = EmailAddresses.normalize(raw);

            // Then
            assertThat(normalized).isEmpty();
        }

        @Test
        @DisplayName("254자를 넘으면 받지 않는다")
        void normalize_tooLong_isEmpty() {
            // Given
            String raw = "a".repeat(64) + "@" + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63)
                    + ".org";

            // When
            Optional<String> normalized = EmailAddresses.normalize(raw);

            // Then
            assertThat(normalized).isEmpty();
        }

        @Test
        @DisplayName("null이나 빈 값은 받지 않는다")
        void normalize_blank_isEmpty() {
            // When
            Optional<String> normalized = EmailAddresses.normalize("  ");

            // Then
            assertThat(List.of(normalized, EmailAddresses.normalize(null))).containsOnly(Optional.empty());
        }
    }

    @Nested
    @DisplayName("isAddrSpec 테스트")
    class IsAddrSpecTest {

        @Test
        @DisplayName("다듬은 주소 하나는 받는다")
        void isAddrSpec_plainAddress_isTrue() {
            // When
            boolean valid = EmailAddresses.isAddrSpec("someone@example.org");

            // Then
            assertThat(valid).isTrue();
        }

        @Test
        @DisplayName("표시 이름이 붙은 받는 사람은 받지 않는다")
        void isAddrSpec_withDisplayName_isFalse() {
            // When
            boolean valid = EmailAddresses.isAddrSpec("Victim <victim@example.org>");

            // Then
            assertThat(valid).isFalse();
        }

        @Test
        @DisplayName("앞뒤에 공백이 있으면 받지 않는다(다듬기는 normalize가 한다)")
        void isAddrSpec_surroundingSpace_isFalse() {
            // When
            boolean valid = EmailAddresses.isAddrSpec(" someone@example.org");

            // Then
            assertThat(valid).isFalse();
        }
    }
}
