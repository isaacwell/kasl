package dev.isaacwell.kasl.commerce.internal.withdrawal;

import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.goods;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.line;
import static dev.isaacwell.kasl.commerce.internal.withdrawal.SampleOrders.numbered;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.RefundDueRule;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.compliance.BusinessDays.Saturday;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 대금을 환급하는 기한과 지연배상금(전자상거래법 제15조 제2항, 제18조 제2항, 시행령 제21조의3). */
class RefundDeadlinesTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 3, 9);

    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 3, 11);

    private final RefundDeadlines weekdays = with(Saturday.DAY_OFF);

    private static RefundDeadlines with(Saturday saturday) {
        BusinessDays days = new BusinessDays(year -> List.of());
        return new RefundDeadlines(days, () -> new SalesBusinessDays() {

            @Override
            public Optional<Saturday> saturday() {
                return Optional.of(saturday);
            }

            @Override
            public Optional<LocalDate> add(LocalDate start, int count) {
                return Optional.of(days.add(start, count, saturday));
            }
        });
    }

    @Nested
    @DisplayName("ofWithdrawal 테스트")
    class OfWithdrawalTest {

        @Test
        @DisplayName("발송한 물건은 돌려받은 날부터 3영업일이고, 돌려받기 전에는 기한이 없다")
        void ofWithdrawal_shippedGoods_countsFromReturn() {
            // Given
            List<StoredOrder.Line> shipped = List.of(goods(MONDAY, MONDAY));

            // When & Then
            assertThat(weekdays.ofWithdrawal(shipped, MONDAY, null).dueOn()).isNull();
            assertThat(weekdays.ofWithdrawal(shipped, MONDAY, LocalDate.of(2026, 3, 16)).dueOn())
                    .isEqualTo(LocalDate.of(2026,
                            3, 19));
        }

        @Test
        @DisplayName("발송하지 않은 물건은 청약철회를 한 날부터 3영업일이다")
        void ofWithdrawal_unshippedGoods_countsFromDeclaration() {
            assertThat(weekdays.ofWithdrawal(List.of(goods(null, null)), MONDAY, null).dueOn())
                    .isEqualTo(LocalDate.of(2026,
                            3, 12));
        }

        @Test
        @DisplayName("용역과 디지털 콘텐츠는 제공을 시작했어도 청약철회를 한 날부터 3영업일이다")
        void ofWithdrawal_serviceOrDigital_countsFromDeclaration() {
            for (SalesKind kind : List.of(SalesKind.SERVICE, SalesKind.DIGITAL)) {
                assertThat(weekdays.ofWithdrawal(List.of(line(kind, WithdrawalTerms.unrestricted(), 7, MONDAY,
                        MONDAY)), MONDAY, null).dueOn()).as(kind.name())
                        .isEqualTo(LocalDate.of(2026, 3, 12));
            }
        }

        @Test
        @DisplayName("토요일을 영업일로 계산하는지에 따라 기한이 달라진다")
        void ofWithdrawal_overSaturday_followsChoice() {
            // Given
            List<StoredOrder.Line> order = List.of(goods(null, null));

            // When & Then
            assertThat(with(Saturday.BUSINESS_DAY).ofWithdrawal(order, WEDNESDAY, null).dueOn())
                    .isEqualTo(LocalDate.of(2026, 3,
                            14));
            assertThat(weekdays.ofWithdrawal(order, WEDNESDAY, null).dueOn()).isEqualTo(LocalDate.of(2026, 3, 16));
        }

        @Test
        @DisplayName("공휴일과 대체공휴일은 영업일로 세지 않는다")
        void ofWithdrawal_overHoliday_skipsHoliday() {
            // 2026년 3월 1일은 일요일이라 3월 2일이 대체공휴일이다
            assertThat(weekdays.ofWithdrawal(List.of(goods(null, null)), LocalDate.of(2026, 2, 27), null).dueOn())
                    .isEqualTo(
                            LocalDate.of(2026, 3, 5));
        }
    }

    @Test
    @DisplayName("물건과 용역을 함께 철회하면 용역의 기한은 청약철회를 한 날부터, 물건의 기한은 돌려받은 날부터 따로 계산한다")
    void ofWithdrawal_mixedLines_keepsBothDeadlines() {
        // Given
        List<StoredOrder.Line> mixed = List.of(numbered(goods(MONDAY, MONDAY), 1, 10_000, 0), numbered(line(
                SalesKind.SERVICE, WithdrawalTerms.unrestricted(), 7, MONDAY, null), 2, 5_000, 0));

        // When
        RefundDeadlines.Due waiting = weekdays.ofWithdrawal(mixed, MONDAY, null);
        RefundDeadlines.Due returned = weekdays.ofWithdrawal(mixed, MONDAY, LocalDate.of(2026, 3, 16));

        // Then
        assertThat(RefundDeadlines.rule(mixed)).isEqualTo(RefundDueRule.MIXED);
        assertThat(waiting).isEqualTo(new RefundDeadlines.Due(LocalDate.of(2026, 3, 12), null));
        assertThat(returned).isEqualTo(new RefundDeadlines.Due(LocalDate.of(2026, 3, 12), LocalDate.of(2026, 3, 19)));
    }

    @Test
    @DisplayName("함께 철회한 0원 상품은 환급할 대금이 없으므로 기한의 기준에서 제외한다")
    void rule_freeLine_isNotCounted() {
        assertThat(RefundDeadlines.rule(List.of(numbered(goods(MONDAY, MONDAY), 1, 10_000, 0), numbered(line(
                SalesKind.SERVICE, WithdrawalTerms.unrestricted(), 7, MONDAY, null), 2, 0, 0)))).isEqualTo(
                        RefundDueRule.FROM_RETURN);
    }

    @Test
    @DisplayName("공휴일을 알 수 없는 해의 기한은 예외 없이 정할 수 없는 것으로 한다")
    void ofWithdrawal_afterLastKnownYear_isUndecided() {
        // Given
        LocalDate lastDay = LocalDate.of(SampleOrders.lastKnownYear(), 12, 30);

        // When & Then
        assertThat(weekdays.ofWithdrawal(List.of(goods(null, null)), lastDay, null)
                .dueOn()).isNull();
        assertThat(weekdays.ofUnavailable(lastDay)).isEmpty();
        assertThat(weekdays.daysLeft(lastDay, lastDay.plusDays(5))).isEmpty();
        assertThat(weekdays.daysLeft(lastDay.plusDays(5), lastDay)).contains(-5);
    }

    @Test
    @DisplayName("공급할 수 없게 된 주문은 대금을 받은 날부터 3영업일이다")
    void ofUnavailable_paidOn_countsFromPayment() {
        assertThat(weekdays.ofUnavailable(WEDNESDAY)).contains(LocalDate.of(2026, 3, 16));
    }

    @Test
    @DisplayName("지연배상금은 기한의 다음 날부터 연 15%로 계산하고 1원 미만은 올린다")
    void delayInterest_afterDeadline_isFifteenPercentPerYear() {
        // When & Then: 100,000원 × 15% × 10일 ÷ 365일 = 410.95…원
        assertThat(RefundDeadlines.delayInterest(100_000, MONDAY, MONDAY)).isZero();
        assertThat(RefundDeadlines.delayInterest(100_000, MONDAY, MONDAY.plusDays(10))).isEqualTo(411);
        assertThat(RefundDeadlines.delayInterest(100_000, MONDAY, MONDAY.plusDays(365))).isEqualTo(15_000);
    }

    @Test
    @DisplayName("남은 날은 영업일로 세고, 기한이 지나면 지난 날수를 음수로 돌려준다")
    void daysLeft_aroundDeadline_countsBusinessDays() {
        assertThat(weekdays.daysLeft(LocalDate.of(2026, 3, 13), LocalDate.of(2026, 3, 16))).contains(1);
        assertThat(weekdays.daysLeft(MONDAY, MONDAY)).contains(0);
        assertThat(weekdays.daysLeft(WEDNESDAY, MONDAY)).contains(-2);
    }
}
