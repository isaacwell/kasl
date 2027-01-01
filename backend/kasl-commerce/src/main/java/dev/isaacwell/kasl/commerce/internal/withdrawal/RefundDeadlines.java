package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.WithdrawalStatus;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.RefundDueRule;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.compliance.PublicHolidays;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 대금을 환급해야 하는 기한과 늦었을 때의 지연배상금(전자상거래법 제18조 제2항, 제15조 제2항).
 *
 * <p>
 * 토요일을 영업일로 세는지는 법령이 정하지 않아 운영 주체가 선택한다. 선택하기 전(개발 환경)에는 영업일로 센다: 기한이 더 이른 쪽이다.
 */
public class RefundDeadlines {

    private static final BigDecimal DAYS_PER_YEAR = BigDecimal.valueOf(365);

    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

    private final BusinessDays businessDays;

    private final Supplier<@Nullable SalesBusinessDays> choice;

    /**
     * @param businessDays
     *            공휴일을 아는 달력
     * @param choice
     *            운영 주체가 선택한 토요일의 처리
     */
    public RefundDeadlines(BusinessDays businessDays, Supplier<@Nullable SalesBusinessDays> choice) {
        this.businessDays = businessDays;
        this.choice = choice;
    }

    /**
     * 청약철회의 환급 기한.
     *
     * @param dueOn
     *            관리하는 기한. 물건과 그 밖의 상품이 함께 있으면 그 밖의 상품의 기한이다(더 이르다). 기한이 시작하지 않았거나 계산할 수 없으면 {@code null}
     * @param goodsDueOn
     *            보낸 물건의 기한. 돌려받지 않았거나 보낸 물건이 없거나 계산할 수 없으면 {@code null}
     */
    public record Due(@Nullable LocalDate dueOn, @Nullable LocalDate goodsDueOn) {
    }

    /**
     * 청약철회한 상품의 환급 기한.
     *
     * <ul>
     * <li>물건을 보냈으면 돌려받은 날부터 3영업일(제18조 제2항 제1호). 청약철회보다 먼저 돌려받았으면 청약철회를 한 날부터 센다
     * <li>용역이나 디지털 콘텐츠를 제공했거나(제2호) 아무것도 공급하지 않았으면(제3호) 청약철회를 한 날부터 3영업일
     * </ul>
     *
     * @param lines
     *            대금을 환급할 상품
     * @param declaredOn
     *            청약철회를 한 날
     * @param returnedOn
     *            물건을 돌려받은 날. 돌려받지 않았으면 {@code null}
     */
    public Due ofWithdrawal(List<StoredOrder.Line> lines, LocalDate declaredOn, @Nullable LocalDate returnedOn) {
        RefundDueRule rule = rule(lines);
        LocalDate declared = add(declaredOn).orElse(null);
        if (rule == RefundDueRule.FROM_DECLARATION) {
            return new Due(declared, null);
        }
        LocalDate goods = returnedOn == null
                ? null
                : add(returnedOn.isBefore(declaredOn) ? declaredOn : returnedOn).orElse(null);
        return new Due(rule == RefundDueRule.MIXED ? declared : goods, goods);
    }

    /**
     * 청약철회로 환급하는 금액에 적용하는 기한. 물건과 그 밖의 상품이 함께 있으면 그 밖의 상품의 가격까지 그 상품의 기한을, 나머지에 물건의 기한을 적용한다. 수락하기 전의 예상과 수락한 뒤의 환급이 모두
     * 이 계산을 사용한다.
     *
     * @param withdrawal
     *            청약철회. 수락하기 전이면 신청한 수량으로, 수락한 뒤이면 수락한 수량으로 계산한다
     * @param amountWon
     *            환급하는 금액
     */
    RefundDue ofRefund(StoredWithdrawal withdrawal, long amountWon) {
        List<StoredOrder.Line> lines = withdrawal.refundLines();
        if (rule(lines) != RefundDueRule.MIXED) {
            return RefundDue.single(withdrawal.refundDueOnOrNull());
        }
        long other = withdrawal.items()
                .stream()
                .filter(item -> !shipped(item.line()))
                .mapToLong(item -> item.line()
                        .unitPriceWon()
                        * (withdrawal.status() == WithdrawalStatus.ACCEPTED
                                ? item.acceptedQuantity()
                                : item.quantity()))
                .sum();
        return RefundDue.mixed(amountWon, other, withdrawal.refundDueOnOrNull(), ofWithdrawal(lines, withdrawal
                .declaredOn(), withdrawal.returnedOnOrNull())
                .goodsDueOn());
    }

    /** 기한을 계산하는 기준. 0원인 상품은 환급할 대금이 없으므로 대금이 있는 상품만 확인한다. */
    static RefundDueRule rule(List<StoredOrder.Line> lines) {
        List<StoredOrder.Line> priced = lines.stream()
                .filter(line -> line.unitPriceWon() > 0)
                .toList();
        List<StoredOrder.Line> counted = priced.isEmpty() ? lines : priced;
        long goods = counted.stream()
                .filter(RefundDeadlines::shipped)
                .count();
        return goods == 0
                ? RefundDueRule.FROM_DECLARATION
                : goods == counted.size() ? RefundDueRule.FROM_RETURN : RefundDueRule.MIXED;
    }

    /** 공급할 수 없게 된 주문의 환급 기한: 대금을 받은 날부터 3영업일(제15조 제2항). 공휴일을 알 수 없는 해이면 비어 있다. */
    public Optional<LocalDate> ofUnavailable(LocalDate paidOn) {
        return add(paidOn);
    }

    static boolean shipped(StoredOrder.Line line) {
        return line.kind() == SalesKind.GOODS && line.supplyStartedAtOrNull() != null;
    }

    /**
     * 지연배상금: 기한의 다음 날부터 환급하는 날까지 연 15%(제18조 제2항, 시행령 제21조의3). 1원 미만은 올린다. 덜 지급하지 않게 하기 위해서다.
     *
     * @param amountWon
     *            환급하는 금액
     * @param dueOn
     *            환급 기한
     * @param refundedOn
     *            환급하는 날
     * @return 늦지 않았으면 0
     */
    public static long delayInterest(long amountWon, LocalDate dueOn, LocalDate refundedOn) {
        long days = ChronoUnit.DAYS.between(dueOn, refundedOn);
        if (days <= 0) {
            return 0;
        }
        return BigDecimal.valueOf(amountWon)
                .multiply(BigDecimal.valueOf(ComplianceDefaults.REFUND_DELAY_INTEREST_PERCENT))
                .multiply(BigDecimal.valueOf(days))
                .divide(PERCENT.multiply(DAYS_PER_YEAR), 0, RoundingMode.CEILING)
                .longValueExact();
    }

    /** 오늘부터 기한까지 남은 영업일. 오늘이 기한이면 0이고, 지났으면 지난 날수를 음수로 돌려준다. 공휴일을 알 수 없는 해이면 비어 있다. */
    public Optional<Integer> daysLeft(LocalDate today, LocalDate dueOn) {
        if (!today.isBefore(dueOn)) {
            return Optional.of(Math.toIntExact(ChronoUnit.DAYS.between(today, dueOn)));
        }
        if (!PublicHolidays.covers(dueOn.getYear())) {
            return Optional.empty();
        }
        int days = 0;
        for (LocalDate day = today.plusDays(1); !day.isAfter(dueOn); day = day.plusDays(1)) {
            if (businessDays.isBusinessDay(day, saturday())) {
                days++;
            }
        }
        return Optional.of(days);
    }

    private Optional<LocalDate> add(LocalDate start) {
        return CoveredDays.add(businessDays, start, ComplianceDefaults.REFUND_BUSINESS_DAYS, saturday());
    }

    private BusinessDays.Saturday saturday() {
        SalesBusinessDays days = choice.get();
        return days == null
                ? BusinessDays.Saturday.BUSINESS_DAY
                : days.saturday()
                        .orElse(BusinessDays.Saturday.BUSINESS_DAY);
    }
}
