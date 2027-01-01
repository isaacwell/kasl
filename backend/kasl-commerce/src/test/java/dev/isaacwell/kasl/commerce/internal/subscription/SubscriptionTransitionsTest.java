package dev.isaacwell.kasl.commerce.internal.subscription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 정기 결제의 상태를 변경하는 표. */
class SubscriptionTransitionsTest {

    @ParameterizedTest(name = "{0} → {1}: {2}")
    @CsvSource({"ACTIVE, ACTIVE, true", "ACTIVE, PAYMENT_FAILED, true", "ACTIVE, CANCEL_SCHEDULED, true",
            "ACTIVE, ENDED, true", "PAYMENT_FAILED, ACTIVE, true", "PAYMENT_FAILED, PAYMENT_FAILED, true",
            "PAYMENT_FAILED, CANCEL_SCHEDULED, true", "PAYMENT_FAILED, ENDED, true", "CANCEL_SCHEDULED, ACTIVE, true",
            "CANCEL_SCHEDULED, PAYMENT_FAILED, false", "CANCEL_SCHEDULED, CANCEL_SCHEDULED, true",
            "CANCEL_SCHEDULED, ENDED, true", "ENDED, ACTIVE, false", "ENDED, PAYMENT_FAILED, false",
            "ENDED, CANCEL_SCHEDULED, false", "ENDED, ENDED, false"})
    @DisplayName("종료된 정기 결제는 어떤 상태로도 변경하지 않고, 해지를 예약한 동안에는 결제에 실패할 수 없다")
    void allowed_pair_followsTable(SubscriptionStatus from, SubscriptionStatus to, boolean expected) {
        assertThat(SubscriptionTransitions.allowed(from, to)).isEqualTo(expected);
    }

    @Test
    @DisplayName("허용하지 않는 변경을 요청하면 예외가 발생한다")
    void require_endedToActive_throws() {
        assertThatThrownBy(() -> SubscriptionTransitions.require(SubscriptionStatus.ENDED, SubscriptionStatus.ACTIVE))
                .isInstanceOf(IllegalStateException.class);
    }
}
