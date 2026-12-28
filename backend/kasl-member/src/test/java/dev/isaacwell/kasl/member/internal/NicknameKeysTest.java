package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 닉네임을 비교하는 키.
 */
class NicknameKeysTest {

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @ParameterizedTest(name = "{2}")
        @CsvSource({"Badminton,badminton,대소문자", "홍 길동,홍길동,띄어쓰기", "'홍\u00A0길\u3000동',홍길동,줄 바꿈 없는 공백과 전각 공백",
                "ｂａｄ１,bad1,전각 글자", "'ba\u200Bd\uFEFF',bad,폭 없는 글자", "'홍\u3164길동',홍길동,한글 채움 문자",
                "'\u1112\u1169\u11BC',홍,나뉜 자모", "'\u1112\u200B\u1169\u11BC',홍,보이지 않는 글자가 낀 나뉜 자모"})
        @DisplayName("보기에 같은 닉네임은 같은 키가 된다")
        void of_sameLookingNicknames_areEqual(String nickname, String plain, String difference) {
            // When
            String key = NicknameKeys.of(nickname);

            // Then
            assertThat(key).as(difference)
                    .isEqualTo(plain);
        }

        @Test
        @DisplayName("구두점, 기호, 숫자는 남긴다")
        void of_punctuationAndDigits_areKept() {
            // When
            String key = NicknameKeys.of("Kim_1-♥");

            // Then
            assertThat(key).isEqualTo("kim_1-♥");
        }

        @ParameterizedTest
        @ValueSource(strings = {"\u200B\u200B", "\u3164", "\uFFA0", "\u2800", " \u00AD "})
        @DisplayName("보이는 글자가 없으면 빈 문자열이다")
        void of_onlyInvisible_isEmpty(String nickname) {
            // When
            String key = NicknameKeys.of(nickname);

            // Then
            assertThat(key).isEmpty();
        }
    }
}
