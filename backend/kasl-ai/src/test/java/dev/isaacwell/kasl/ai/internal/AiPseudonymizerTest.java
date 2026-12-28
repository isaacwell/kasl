package dev.isaacwell.kasl.ai.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 가명 처리: 값을 임시 기호로 바꾸고 되돌린다.
 */
class AiPseudonymizerTest {

    @Nested
    @DisplayName("apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("값을 임시 기호로 바꾼다(긴 값부터 바꿔 일부가 겹쳐도 통째로 가린다)")
        void apply_overlappingValues_replacesLongestFirst() {
            // Given
            AiPseudonymizer pseudonymizer = new AiPseudonymizer(List.of("홍길동", "홍길동전", "192.0.2.10"));

            // When
            String applied = pseudonymizer.apply("홍길동전을 쓴 홍길동이 192.0.2.10에서 접속");

            // Then
            assertThat(applied).isEqualTo("[[P2]]을 쓴 [[P3]]이 [[P1]]에서 접속");
        }
    }

    @Nested
    @DisplayName("restore 테스트")
    class RestoreTest {

        @Test
        @DisplayName("임시 기호를 원래 값으로 되돌린다")
        void restore_textWithTokens_returnsOriginalValues() {
            // Given
            AiPseudonymizer pseudonymizer = new AiPseudonymizer(List.of("홍길동", "192.0.2.10"));
            String answer = "[[P2]]이 [[P1]]에서 세 번 접속했습니다.";

            // When
            String restored = pseudonymizer.restore(answer);

            // Then
            assertThat(restored).isEqualTo("홍길동이 192.0.2.10에서 세 번 접속했습니다.");
        }
    }
}
