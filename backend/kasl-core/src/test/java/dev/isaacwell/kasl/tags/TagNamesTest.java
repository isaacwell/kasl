package dev.isaacwell.kasl.tags;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.core.InvalidInputException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TagNamesTest {

    @Nested
    @DisplayName("normalize 테스트")
    class NormalizeTest {

        @Test
        @DisplayName("앞뒤 공백과 앞의 #을 떼고 이어진 공백을 하나로 줄이며 보이지 않는 서식 문자를 지운다")
        void normalize_messyName_isCleaned() {
            // Given
            String raw = "  #\u200B행사\t\u3000 안내  ";

            // When
            Optional<String> name = TagNames.normalize(raw, "tags");

            // Then
            assertThat(name).contains("행사 안내");
        }

        @Test
        @DisplayName("NFD로 들어온 한글도 NFC로 저장된다")
        void normalize_decomposedHangul_isComposed() {
            // Given
            String decomposed = "\u1112\u1162\u11BC\u1109\u1161";

            // When
            Optional<String> name = TagNames.normalize(decomposed, "tags");

            // Then
            assertThat(name).contains("행사");
        }

        @Test
        @DisplayName("공백과 #뿐인 이름은 버린다")
        void normalize_blank_isEmpty() {
            // When
            Optional<String> name = TagNames.normalize(" # ", "tags");

            // Then
            assertThat(name).isEmpty();
        }

        @Test
        @DisplayName("30자(코드 포인트)인 이름은 받는다: 이모지는 한 글자로 센다")
        void normalize_thirtyCodePoints_isAccepted() {
            // Given
            String thirty = "😀".repeat(TagNames.MAX_LENGTH);

            // When
            Optional<String> name = TagNames.normalize(thirty, "tags");

            // Then
            assertThat(name).contains(thirty);
        }

        @Test
        @DisplayName("30자를 넘는 이름은 거부한다")
        void normalize_tooLong_isRejected() {
            // Given
            String tooLong = "가".repeat(TagNames.MAX_LENGTH + 1);

            // When, Then
            assertThatThrownBy(() -> TagNames.normalize(tooLong, "tags")).isInstanceOf(InvalidInputException.class);
        }

        @ParameterizedTest
        @ValueSource(strings = {"가/나", "가?나", "가%나", "가,나", "가#나", "가\\나"})
        @DisplayName("주소를 깨거나 목록 구분으로 읽히는 글자(/ \\ ? # % ,)가 든 이름은 거부한다")
        void normalize_forbiddenCharacter_isRejected(String raw) {
            // When, Then
            assertThatThrownBy(() -> TagNames.normalize(raw, "tags")).isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("normalizeAll 테스트")
    class NormalizeAllTest {

        @Test
        @DisplayName("대소문자만 다른 이름은 처음 것만 남기고 빈 이름은 버리며 순서를 지킨다")
        void normalizeAll_caseVariants_keepFirst() {
            // When
            List<String> names = TagNames.normalizeAll(List.of("Java", "행사", "JAVA", " ", "java"), "tags");

            // Then
            assertThat(names).containsExactly("Java", "행사");
        }

        @Test
        @DisplayName("태그가 10개를 넘으면 거부한다")
        void normalizeAll_tooMany_isRejected() {
            // Given
            List<String> raw = new ArrayList<>();
            for (int index = 0; index <= TagNames.MAX_TAGS; index++) {
                raw.add("태그" + index);
            }

            // When, Then
            assertThatThrownBy(() -> TagNames.normalizeAll(raw, "tags")).isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("keyOf 테스트")
    class KeyOfTest {

        @Test
        @DisplayName("주소의 태그는 정규화한 뒤 소문자로 바꾼 비교하는 값이 된다")
        void keyOf_pathValue_isLowercaseKey() {
            // When
            Optional<String> key = TagNames.keyOf("#Java ");

            // Then
            assertThat(key).contains("java");
        }

        @Test
        @DisplayName("규칙에 어긋나는 주소의 태그는 예외 없이 빈 값이다")
        void keyOf_invalidValue_isEmpty() {
            // When
            Optional<String> key = TagNames.keyOf("a/b");

            // Then
            assertThat(key).isEmpty();
        }
    }
}
