package dev.isaacwell.kasl.commerce.internal.withdrawal;

import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.confirmed;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.goods;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.line;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.numbered;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.sentOn;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalPeriods.Document;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalPeriods.State;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 청약철회를 할 수 있는 기간(전자상거래법 제17조 제1항·제3항). */
class WithdrawalPeriodsTest {

    private static final LocalDate MARCH_2 = LocalDate.of(2026, 3, 2);

    private static final LocalDate MARCH_10 = LocalDate.of(2026, 3, 10);

    private final WithdrawalPeriods periods = new WithdrawalPeriods(new BusinessDays(year -> List.of()));

    @Nested
    @DisplayName("until 테스트")
    class UntilTest {

        @Test
        @DisplayName("상품을 문서보다 늦게 받으면 받은 날의 다음 날부터 7일째가 마지막 날이다")
        void until_suppliedAfterDocument_countsFromNextDayOfSupply() {
            assertThat(periods.until(confirmed(goods(MARCH_2, MARCH_10)), sentOn(MARCH_2))).contains(LocalDate.of(2026,
                    3, 17));
        }

        @Test
        @DisplayName("계약 문서를 상품보다 늦게 받으면 문서를 받은 날부터 센다")
        void until_documentAfterSupply_countsFromDocument() {
            assertThat(periods.until(confirmed(goods(MARCH_2, MARCH_10)), sentOn(LocalDate.of(2026, 3, 12))))
                    .contains(LocalDate.of(2026, 3, 19));
        }

        @Test
        @DisplayName("7일보다 길게 약정한 기간은 약정한 날수로 센다")
        void until_agreedLongerPeriod_usesAgreedDays() {
            assertThat(periods.until(confirmed(line(SalesKind.GOODS, WithdrawalTerms.unrestricted(), 10, MARCH_2,
                    MARCH_10)), sentOn(MARCH_2))).contains(LocalDate.of(2026, 3, 20));
        }

        @Test
        @DisplayName("마지막 날이 토요일이나 공휴일이면 그다음 날에 끝난다")
        void until_endsOnSaturdayOrHoliday_isExtended() {
            // Given
            LocalDate saturday = LocalDate.of(2026, 3, 7);
            LocalDate beforeChildrensDay = LocalDate.of(2026, 4, 28);

            // When & Then
            assertThat(periods.until(confirmed(goods(MARCH_2, saturday)), sentOn(MARCH_2))).contains(LocalDate.of(
                    2026, 3, 16));
            assertThat(periods.until(confirmed(goods(MARCH_2, beforeChildrensDay)), sentOn(MARCH_2))).contains(
                    LocalDate.of(2026, 5, 6));
        }

        @Test
        @DisplayName("문서를 받지 못했거나 문서에 판매자의 주소가 없거나 상품을 받기 전이면 기간이 시작하지 않는다")
        void until_withoutDocumentAddressOrSupply_isEmpty() {
            // Given
            StoredOrder received = confirmed(goods(MARCH_2, MARCH_10));

            // When & Then
            assertThat(periods.until(received, Document.NONE)).isEmpty();
            assertThat(periods.until(received, new Document(Instant.parse("2026-03-02T03:00:00Z"), false))).isEmpty();
            assertThat(periods.until(confirmed(goods(MARCH_2, null)), sentOn(MARCH_2))).isEmpty();
        }

        @Test
        @DisplayName("용역과 디지털 콘텐츠는 제공을 시작한 날부터 센다")
        void until_service_countsFromSupplyStart() {
            assertThat(periods.until(confirmed(line(SalesKind.SERVICE, WithdrawalTerms.unrestricted(), 7, MARCH_10,
                    null)), sentOn(MARCH_2))).contains(LocalDate.of(2026, 3, 17));
        }

        @Test
        @DisplayName("상품이 여럿이면 마지막에 받은 상품의 기한까지 할 수 있고, 받지 않은 상품이 있으면 시작하지 않는다")
        void until_severalLines_usesLatest() {
            // Given
            StoredOrder.Line early = goods(MARCH_2, LocalDate.of(2026, 3, 4));

            // When & Then
            assertThat(periods.until(confirmed(early, goods(MARCH_2, MARCH_10)), sentOn(MARCH_2))).contains(LocalDate
                    .of(2026, 3, 17));
            assertThat(periods.until(confirmed(early, goods(MARCH_2, null)), sentOn(MARCH_2))).isEmpty();
        }
    }

    @Nested
    @DisplayName("표시·계약과 다를 때의 기간 테스트")
    class NotAsAgreedTest {

        @Test
        @DisplayName("공급받은 날부터 3개월은 역에 따라 계산한다")
        void untilNotAsAgreed_supplied_isThreeMonthsByCalendar() {
            assertThat(periods.untilNotAsAgreed(confirmed(goods(MARCH_2, MARCH_10)))).contains(LocalDate.of(2026, 6,
                    10));
            // 다음 날인 8월 31일에 해당하는 날이 11월에 없으면 11월의 마지막 날에 끝난다
            assertThat(periods.untilNotAsAgreed(confirmed(goods(MARCH_2, LocalDate.of(2026, 8, 30))))).contains(
                    LocalDate.of(2026, 11, 30));
        }

        @Test
        @DisplayName("다르다는 사실을 안 날부터 30일이 지나면 3개월 안이라도 지난 것이고, 안 날을 모르면 단정하지 않는다")
        void stateNotAsAgreed_knownOn_passesAfterThirtyDays() {
            // Given
            StoredOrder order = confirmed(goods(MARCH_10, MARCH_10));
            LocalDate thirtieth = LocalDate.of(2026, 4, 9);

            // When & Then
            assertThat(periods.stateNotAsAgreed(order, MARCH_10, thirtieth)).isEqualTo(State.OPEN);
            assertThat(periods.stateNotAsAgreed(order, MARCH_10, thirtieth.plusDays(1))).isEqualTo(State.PASSED);
            assertThat(periods.stateNotAsAgreed(order, null, thirtieth.plusDays(1))).isEqualTo(State.DEPENDS);
            assertThat(periods.stateNotAsAgreed(order, null, LocalDate.of(2026, 6, 11))).isEqualTo(State.PASSED);
        }
    }

    @Test
    @DisplayName("공급하기 전에 모두 철회한 상품은 나머지 상품의 기간을 늦추지 않는다")
    void until_unsuppliedWithdrawnLine_isIgnored() {
        assertThat(periods.until(confirmed(numbered(goods(MARCH_2, MARCH_10), 1, 10_000, 0), numbered(goods(null, null),
                2, 10_000, 1)), sentOn(MARCH_2))).contains(LocalDate.of(2026, 3, 17));
    }

    @Test
    @DisplayName("마지막 날이 공휴일을 알 수 없는 해이면 예외 없이 연장하지 않은 날을 알리고, 지났다고 단정하지 않는다")
    void state_afterLastKnownYear_depends() {
        // Given
        LocalDate supplied = LocalDate.of(SampleOrders.lastKnownYear(), 12, 28);
        StoredOrder order = confirmed(goods(MARCH_2, supplied));

        // When & Then
        assertThat(periods.until(order, sentOn(MARCH_2))).contains(supplied.plusDays(7));
        assertThat(periods.state(order, sentOn(MARCH_2), supplied.plusDays(7))).isEqualTo(State.OPEN);
        assertThat(periods.state(order, sentOn(MARCH_2), supplied.plusDays(8))).isEqualTo(State.DEPENDS);
    }

    @Nested
    @DisplayName("state 테스트")
    class StateTest {

        @Test
        @DisplayName("마지막 날까지는 기간 안이고 그다음 날부터 지난 것이다")
        void state_aroundLastDay_changesOnNextDay() {
            // Given
            StoredOrder order = confirmed(goods(MARCH_2, MARCH_10));

            // When & Then
            assertThat(periods.state(order, sentOn(MARCH_2), LocalDate.of(2026, 3, 17))).isEqualTo(State.OPEN);
            assertThat(periods.state(order, sentOn(MARCH_2), LocalDate.of(2026, 3, 18))).isEqualTo(State.PASSED);
        }

        @Test
        @DisplayName("문서를 받지 못한 주문은 오래 지나도 지났다고 단정하지 않는다")
        void state_withoutDocument_neverPasses() {
            assertThat(periods.state(confirmed(goods(MARCH_2, MARCH_10)), Document.NONE, LocalDate.of(2027, 3, 2)))
                    .isEqualTo(State.DEPENDS);
        }
    }
}
