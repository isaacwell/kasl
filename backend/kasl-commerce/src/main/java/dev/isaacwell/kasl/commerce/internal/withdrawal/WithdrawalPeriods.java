package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SalesKind;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.Optional;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * 청약철회를 할 수 있는 기간(전자상거래법 제17조 제1항, 제3항). 날짜는 대한민국 시간이다.
 *
 * <p>
 * 기간의 첫날은 세지 않고(민법 제157조), 마지막 날이 토요일이나 공휴일이면 그다음 날에 끝난다(민법 제161조). 이 토요일은 법이 정한 것이라 운영 주체가 환급 기한에서 선택한 토요일의 처리와 관계없다.
 */
public class WithdrawalPeriods {

    private final BusinessDays businessDays;

    /**
     * @param businessDays
     *            공휴일을 아는 달력
     */
    public WithdrawalPeriods(BusinessDays businessDays) {
        this.businessDays = businessDays;
    }

    /**
     * 구매자가 받은 계약 내용을 적은 문서.
     *
     * @param sentAt
     *            처음 발송된 때. 발송되지 않았으면 {@code null}
     * @param sellerAddressIncluded
     *            판매자의 주소가 있는지
     */
    public record Document(@Nullable Instant sentAt, boolean sellerAddressIncluded) {

        /** 문서가 없는 주문. */
        public static final Document NONE = new Document(null, false);
    }

    /** 기간이 지났는지. */
    public enum State {

        /** 기간 안이거나 기간이 시작하지 않았다. */
        OPEN,

        /** 기간이 지났다. */
        PASSED,

        /** 모듈이 기록하지 않는 사실(구매자가 판매자의 주소나 다른 사실을 안 날, 알 수 있었던 날)에 따라 달라진다. */
        DEPENDS
    }

    /**
     * 이유와 관계없이 할 수 있는 마지막 날(제1항 제1호, 약정한 기간은 7일 이상): 문서를 받은 날과 상품을 공급받은 날(용역이나 디지털 콘텐츠는 제공이 시작된 날) 가운데 늦은 날부터 약정한 기간.
     * 상품이 여럿이면 가장 늦은 날이다.
     *
     * <p>
     * 마지막 날이 공휴일을 알 수 없는 해이면 연장하지 않은 날을 돌려준다. 그날이 지났다고 거절하지는 않는다({@link State#DEPENDS}).
     *
     * @return 문서를 받지 못했거나 판매자의 주소가 없는 문서를 받았거나 공급받지 않은 상품이 있으면 기간이 시작하지 않아 비어 있다. 공급하기 전에 모두 철회한 상품은 제외한다
     */
    public Optional<LocalDate> until(StoredOrder order, Document document) {
        Instant sentAt = document.sentAt();
        if (sentAt == null || !document.sellerAddressIncluded()) {
            return Optional.empty();
        }
        LocalDate sentOn = KstTime.toDate(sentAt);
        return latest(order, line -> {
            LocalDate received = received(line);
            return received == null ? null : endOf(later(sentOn, received).plusDays(line.withdrawalDays()));
        });
    }

    /** 표시·광고나 계약의 내용과 다를 때 할 수 있는 마지막 날: 공급받은 날부터 3개월(제3항). 공급이 끝나지 않은 상품이 있으면 비어 있다. */
    public Optional<LocalDate> untilNotAsAgreed(StoredOrder order) {
        return latest(order, line -> {
            Instant supplied = line.suppliedAtOrNull();
            return supplied == null
                    ? null
                    : endOf(lastDayOf(KstTime.toDate(supplied),
                            ComplianceDefaults.PURCHASE_WITHDRAWAL_MISMATCH_FROM_SUPPLY));
        });
    }

    /** 다르다는 사실을 안 날부터 30일의 마지막 날(제3항). */
    public LocalDate untilKnown(LocalDate knownOn) {
        return endOf(knownOn.plusDays(ComplianceDefaults.PURCHASE_WITHDRAWAL_MISMATCH_FROM_KNOWN_DAYS));
    }

    /**
     * 그날의 청약철회가 제1항의 기간 안인지.
     *
     * @param on
     *            청약철회를 한 날
     */
    public State state(StoredOrder order, Document document, LocalDate on) {
        Optional<LocalDate> until = until(order, document);
        if (until.isPresent()) {
            return after(on, until.get());
        }
        LocalDate confirmedOn = order.confirmedAt()
                .map(KstTime::toDate)
                .orElse(null);
        // 문서를 받지 못했으면 판매자의 주소를 안 날부터 센다(제2호). 아무리 일러도 주문하고 공급받은 뒤다
        Optional<LocalDate> earliest = confirmedOn == null
                ? Optional.empty()
                : latest(order, line -> {
                    LocalDate received = received(line);
                    return received == null
                            ? null
                            : endOf(later(confirmedOn, received).plusDays(line.withdrawalDays()));
                });
        return earliest.isPresent() && on.isAfter(earliest.get()) ? State.DEPENDS : State.OPEN;
    }

    /**
     * 그날의 청약철회가 제3항의 기간 안인지.
     *
     * @param knownOn
     *            다르다는 사실을 안 날. 구매자가 알리지 않았으면 {@code null}
     * @param on
     *            청약철회를 한 날
     */
    public State stateNotAsAgreed(StoredOrder order, @Nullable LocalDate knownOn, LocalDate on) {
        State supplied = untilNotAsAgreed(order).map(last -> after(on, last))
                .orElse(State.OPEN);
        State known = knownOn == null ? State.OPEN : after(on, untilKnown(knownOn));
        if (supplied == State.PASSED || known == State.PASSED) {
            return State.PASSED;
        }
        if (supplied == State.DEPENDS || known == State.DEPENDS) {
            return State.DEPENDS;
        }
        // 공급받기 전에는 다르다는 것을 알 수 없으므로, 처음 공급받은 날부터 30일까지는 틀림없이 기간 안이다
        Optional<LocalDate> first = order.lines()
                .stream()
                .flatMap(line -> line.supplyStartedAt()
                        .stream())
                .min(Comparator.naturalOrder())
                .map(KstTime::toDate);
        return first.isPresent() && on.isAfter(untilKnown(first.get())) ? State.DEPENDS : State.OPEN;
    }

    /** 마지막 날이 지났는지. 그날이 공휴일인지 알 수 없으면 다음 영업일까지 연장될 수 있으므로 지났다고 하지 않는다. */
    private State after(LocalDate on, LocalDate last) {
        if (!on.isAfter(last)) {
            return State.OPEN;
        }
        return extended(last).isPresent() ? State.PASSED : State.DEPENDS;
    }

    /** 공급받은 날. 물건은 받은 날이고, 용역이나 디지털 콘텐츠는 제공이 시작된 날이다(제1항 제1호 단서). */
    private static @Nullable LocalDate received(StoredOrder.Line line) {
        Instant at = line.kind() == SalesKind.GOODS ? line.suppliedAtOrNull() : line.supplyStartedAtOrNull();
        return at == null ? null : KstTime.toDate(at);
    }

    private static LocalDate later(LocalDate one, LocalDate other) {
        return one.isAfter(other) ? one : other;
    }

    private static Optional<LocalDate> latest(StoredOrder order, Function<StoredOrder.Line, @Nullable LocalDate> last) {
        LocalDate latest = null;
        for (StoredOrder.Line line : order.lines()) {
            LocalDate day = last.apply(line);
            if (day == null) {
                if (line.remainingQuantity() == 0) {
                    // 공급하기 전에 모두 철회했다. 앞으로 공급받지 않으므로 나머지 상품의 기간을 늦추지 않는다
                    continue;
                }
                return Optional.empty();
            }
            latest = latest == null ? day : later(latest, day);
        }
        return Optional.ofNullable(latest);
    }

    /** 개월로 정한 기간의 마지막 날(민법 제160조): 다음 날부터 세어, 마지막 달에서 시작한 날에 해당하는 날의 전날이다. 그날이 없으면 그달의 마지막 날이다. */
    private static LocalDate lastDayOf(LocalDate from, Period months) {
        LocalDate start = from.plusDays(1);
        YearMonth month = YearMonth.from(start)
                .plusMonths(months.toTotalMonths());
        return start.getDayOfMonth() > month.lengthOfMonth()
                ? month.atEndOfMonth()
                : month.atDay(start.getDayOfMonth())
                        .minusDays(1);
    }

    /** 마지막 날이 토요일이나 공휴일이면 그다음 날. 공휴일을 알 수 없는 해이면 연장하지 않은 그날이다. */
    private LocalDate endOf(LocalDate last) {
        return extended(last).orElse(last);
    }

    private Optional<LocalDate> extended(LocalDate last) {
        return CoveredDays.add(businessDays, last.minusDays(1), 1, BusinessDays.Saturday.DAY_OFF);
    }
}
