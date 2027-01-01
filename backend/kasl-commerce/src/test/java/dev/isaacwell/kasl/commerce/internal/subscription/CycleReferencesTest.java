package dev.isaacwell.kasl.commerce.internal.subscription;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 회차 결제의 참조 번호: 복원한 DB도 같은 번호를 계산하고, 다른 정기 결제의 번호와 겹치지 않는다. */
class CycleReferencesTest {

    @Test
    @DisplayName("같은 시드 값, 회차, 순번이면 같은 번호이고 형식이 다른 결제의 참조 번호와 같다")
    void of_sameInput_returnsSameReference() {
        // Given
        String seed = CycleReferences.newSeed();

        // When
        String reference = CycleReferences.of(seed, 3, 2);

        // Then
        assertThat(CycleReferences.of(seed, 3, 2)).isEqualTo(reference);
        assertThat(reference).matches("[A-Z0-9]{24}");
    }

    @Test
    @DisplayName("시드 값, 회차, 순번 가운데 하나라도 다르면 번호가 다르다")
    void of_differentInput_returnsDifferentReferences() {
        // Given
        Set<String> references = new HashSet<>();
        String seed = CycleReferences.newSeed();
        String other = CycleReferences.newSeed();

        // When
        for (int cycleNo = 1; cycleNo <= 20; cycleNo++) {
            for (int number = 1; number <= CycleReferences.MAX_ATTEMPTS; number++) {
                references.add(CycleReferences.of(seed, cycleNo, number));
                references.add(CycleReferences.of(other, cycleNo, number));
            }
        }

        // Then
        assertThat(references).hasSize(2 * 20 * CycleReferences.MAX_ATTEMPTS);
    }
}
