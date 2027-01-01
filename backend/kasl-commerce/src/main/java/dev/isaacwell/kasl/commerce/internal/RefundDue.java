package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.internal.withdrawal.RefundDeadlines;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 환급 금액에 적용하는 법정 기한. 물건과 그 밖의 상품을 함께 철회하면 물건의 대금만 돌려받은 날부터 세므로 기한이 둘이다. 지연배상금의 예상 금액과 확정 금액을 모두 이 계산으로 구한다.
 *
 * @param dueOn
 *            기한. 기한이 둘이면 물건이 아닌 상품의 기한이다. 시작하지 않았으면 {@code null}
 * @param goodsWon
 *            별도의 기한을 적용하는 물건의 대금. 기한이 하나이면 0
 * @param goodsDueOn
 *            물건의 대금의 기한. 물건을 돌려받지 않아 시작하지 않았으면 {@code null}
 */
public record RefundDue(@Nullable LocalDate dueOn, long goodsWon, @Nullable LocalDate goodsDueOn) {

    /** 법정 기한이 없는 환급. */
    public static final RefundDue NONE = new RefundDue(null, 0, null);

    public RefundDue {
        if (goodsWon <= 0) {
            goodsWon = 0;
            goodsDueOn = null;
        }
    }

    /** 기한이 하나인 환급. */
    public static RefundDue single(@Nullable LocalDate dueOn) {
        return new RefundDue(dueOn, 0, null);
    }

    /**
     * 물건과 그 밖의 상품을 함께 환급한다. 환급액이 상품의 합계와 다르면 기한이 먼저인 물건이 아닌 상품의 대금부터 채우고 나머지를 물건의 대금으로 본다.
     *
     * @param amountWon
     *            환급하는 금액
     * @param otherWon
     *            물건이 아닌 상품의 대금
     */
    public static RefundDue mixed(long amountWon, long otherWon, @Nullable LocalDate dueOn,
            @Nullable LocalDate goodsDueOn) {
        return new RefundDue(dueOn, amountWon - otherWon, goodsDueOn);
    }

    /** 이 환급의 일부를 이미 환급해 남은 금액에 적용하는 기한. 먼저 환급한 금액은 물건이 아닌 상품의 대금부터 채웠다. */
    public RefundDue remaining(long owedWon) {
        return new RefundDue(dueOn, Math.min(goodsWon, owedWon), goodsDueOn);
    }

    /**
     * 남은 금액 가운데 일부를 환급할 때 그 금액에 적용하는 기한.
     *
     * @param amountWon
     *            이번에 환급하는 금액
     * @param owedWon
     *            남은 금액
     */
    public RefundDue part(long amountWon, long owedWon) {
        return mixed(amountWon, owedWon - remaining(owedWon).goodsWon(), dueOn, goodsDueOn);
    }

    /**
     * 남은 금액을 정정해 줄였을 때의 기한. 줄인 금액은 기한이 늦은 물건의 대금에서 먼저 제외한다: 기한이 먼저인 금액이 남으므로 지연배상금이 적어지지 않는다.
     *
     * @param amountWon
     *            정정한 금액
     * @param owedWon
     *            정정하기 전의 남은 금액
     */
    public RefundDue reduced(long amountWon, long owedWon) {
        return part(amountWon, owedWon);
    }

    /** 저장하는 물건의 대금. 기한이 하나이면 {@code null}이다. */
    public @Nullable Long goodsOrNull() {
        return goodsWon == 0 ? null : goodsWon;
    }

    /**
     * 이날 환급할 때의 지연배상금(전자상거래법 제18조 제2항). 늦지 않았으면 {@code null}이다.
     *
     * @param amountWon
     *            환급하는 금액
     * @param refundedOn
     *            환급하는 날
     */
    public @Nullable Long interest(long amountWon, LocalDate refundedOn) {
        long goods = Math.min(goodsWon, amountWon);
        long interest = (dueOn == null ? 0 : RefundDeadlines.delayInterest(amountWon - goods, dueOn, refundedOn))
                + (goodsDueOn == null ? 0 : RefundDeadlines.delayInterest(goods, goodsDueOn, refundedOn));
        return interest == 0 ? null : interest;
    }
}
