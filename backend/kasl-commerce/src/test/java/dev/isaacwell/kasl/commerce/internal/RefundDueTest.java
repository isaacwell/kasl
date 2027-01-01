package dev.isaacwell.kasl.commerce.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 물건과 그 밖의 상품을 함께 환급할 때의 기한. */
class RefundDueTest {

    private static final LocalDate DUE = LocalDate.of(2026, 1, 5);

    private static final LocalDate GOODS_DUE = LocalDate.of(2026, 1, 12);

    /** 물건 6,000원과 용역 4,000원의 환급. */
    private static final RefundDue MIXED = RefundDue.mixed(10_000, 4_000, DUE, GOODS_DUE);

    @Nested
    @DisplayName("reduced 테스트")
    class ReducedTest {

        @Test
        @DisplayName("줄인 금액을 물건의 대금에서 먼저 제외한다")
        void reduced_lessThanGoods_keepsOtherAmount() {
            assertThat(MIXED.reduced(7_000, 10_000)).isEqualTo(new RefundDue(DUE, 3_000, GOODS_DUE));
        }

        @Test
        @DisplayName("물건의 대금보다 많이 줄이면 그 밖의 상품의 기한만 남는다")
        void reduced_moreThanGoods_leavesSingleDeadline() {
            assertThat(MIXED.reduced(3_000, 10_000)).isEqualTo(RefundDue.single(DUE));
        }

        @Test
        @DisplayName("일부를 환급한 뒤이면 남은 물건의 대금에서 제외한다")
        void reduced_afterPartialRefund_usesRemainingGoods() {
            assertThat(MIXED.reduced(2_000, 5_000)).isEqualTo(new RefundDue(DUE, 2_000, GOODS_DUE));
        }
    }
}
