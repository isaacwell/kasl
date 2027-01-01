package dev.isaacwell.kasl.legal.internal;

import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesBuyers;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.legal.SiteSales;
import java.util.Optional;
import java.util.Set;

/**
 * 설정 파일의 판매 선언으로 답하는 {@link SalesLookup}.
 *
 * @param sales
 *            판매 선언
 */
public record DeclaredSales(SiteSales sales) implements SalesLookup {

    @Override
    public Set<SalesKind> kinds() {
        return Set.copyOf(sales.kinds());
    }

    @Override
    public Optional<SalesBuyers> buyers() {
        return Optional.ofNullable(sales.buyers());
    }

    @Override
    public RecurringPayment recurring() {
        return sales.recurring();
    }
}
