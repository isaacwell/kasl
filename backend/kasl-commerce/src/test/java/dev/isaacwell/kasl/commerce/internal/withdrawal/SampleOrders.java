package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.compliance.PublicHolidays;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** 상품과 공급한 날만 지정한 확인된 주문. */
final class SampleOrders {

    static final LocalDate CONFIRMED_ON = LocalDate.of(2026, 3, 2);

    private SampleOrders() {
    }

    static StoredOrder confirmed(StoredOrder.Line... lines) {
        return new StoredOrder(1, "20260302-SAMPLE", OrderStatus.CONFIRMED, 10_000, 10_000, 0, List.of(lines), List
                .of(), new StoredOrder.Person(null, "buyer@example.com", null, null, null, null), Locale.KOREAN, null,
                null, null, null, null, null, null, null, null, null, null, null, noonOf(CONFIRMED_ON), "member",
                noonOf(CONFIRMED_ON), null, 1L, false, null, null, new StoredOrder.Followup(0, null, null, null, null));
    }

    static StoredOrder.Line line(SalesKind kind, WithdrawalTerms terms, int days, @Nullable LocalDate startedOn,
            @Nullable LocalDate suppliedOn) {
        return new StoredOrder.Line(7, 1, kind, "상품", null, 10_000, 1, null, null, List.of(), terms, days, noon(
                startedOn), noon(suppliedOn), 0);
    }

    /** 주문 안의 순서와 단가, 청약철회를 수락한 수량을 지정한 상품. 상품이 여럿인 주문에 사용한다. */
    static StoredOrder.Line numbered(StoredOrder.Line line, int seq, long unitPriceWon, int withdrawnQuantity) {
        return new StoredOrder.Line(seq, seq, line.kind(), line.name(), line.optionOrNull(), unitPriceWon, line
                .quantity(), line.siteItemReferenceOrNull(), line.supplyTermsOrNull(), line.info(),
                line
                        .withdrawalTerms(),
                line.withdrawalDays(), line.supplyStartedAtOrNull(), line
                        .suppliedAtOrNull(),
                withdrawnQuantity);
    }

    /** 제한이 없고 기간이 7일인 물건. */
    static StoredOrder.Line goods(@Nullable LocalDate shippedOn, @Nullable LocalDate arrivedOn) {
        return line(SalesKind.GOODS, WithdrawalTerms.unrestricted(), 7, shippedOn, arrivedOn);
    }

    /** 공휴일을 아는 마지막 해. */
    static int lastKnownYear() {
        int year = CONFIRMED_ON.getYear();
        while (PublicHolidays.covers(year + 1)) {
            year++;
        }
        return year;
    }

    static WithdrawalPeriods.Document sentOn(LocalDate date) {
        return new WithdrawalPeriods.Document(noonOf(date), true);
    }

    private static @Nullable Instant noon(@Nullable LocalDate date) {
        return date == null ? null : noonOf(date);
    }

    private static Instant noonOf(LocalDate date) {
        return KstTime.startOfDay(date)
                .plus(Duration.ofHours(12));
    }
}
