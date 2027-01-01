package dev.isaacwell.kasl.commerce;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 공급의 기록. 청약철회 기간과 거래 기록의 보존 기간을 계산하는 기준이다.
 *
 * <ul>
 * <li>물건: 발송하면 {@link #started}, 구매자가 받으면 {@link #completed}
 * <li>용역과 디지털 콘텐츠: 제공을 시작하면 {@link #started}, 제공을 마치면 {@link #completed}
 * </ul>
 */
public final class SupplyReport {

    private final long orderId;

    private final Instant at;

    private final boolean completed;

    private final @Nullable Integer line;

    private SupplyReport(long orderId, Instant at, boolean completed, @Nullable Integer line) {
        this.orderId = orderId;
        this.at = at;
        this.completed = completed;
        this.line = line;
    }

    /** 공급을 시작했다. 상품을 지정하지 않으면 주문의 모든 상품이 대상이다. */
    public static SupplyReport started(long orderId, Instant at) {
        return new SupplyReport(orderId, at, false, null);
    }

    /** 공급이 끝났다. 시작을 기록하지 않은 상품은 시작도 같은 때로 기록한다. */
    public static SupplyReport completed(long orderId, Instant at) {
        return new SupplyReport(orderId, at, true, null);
    }

    /**
     * 상품 하나만 지정한 값.
     *
     * @param seq
     *            {@link OrderLineView#seq()}
     */
    public SupplyReport line(int seq) {
        return new SupplyReport(orderId, at, completed, seq);
    }

    /** 주문. */
    public long orderId() {
        return orderId;
    }

    /** 시작하거나 끝난 때. */
    public Instant at() {
        return at;
    }

    /** 끝난 기록이면 {@code true}, 시작한 기록이면 {@code false}. */
    public boolean completed() {
        return completed;
    }

    /** 지정한 상품. 주문의 모든 상품이면 {@code null}. */
    public @Nullable Integer line() {
        return line;
    }
}
