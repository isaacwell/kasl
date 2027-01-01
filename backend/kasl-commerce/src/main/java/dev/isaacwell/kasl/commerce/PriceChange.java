package dev.isaacwell.kasl.commerce;

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 정기 결제의 금액 변경. 인상하면 구매자가 동의한 정기 결제에만 새 금액을 적용한다(전자상거래법 제13조 제6항). 내리면 동의 없이 다음 회차부터 적용한다.
 */
public final class PriceChange {

    private static final int MAX_TARGETS = 100_000;

    private final List<Long> subscriptionIds;

    private final @Nullable String siteItemReference;

    private final long newPriceWon;

    private final LocalDate effectiveOn;

    private final NoConsentAction withoutConsent;

    private final String reason;

    private PriceChange(List<Long> subscriptionIds, @Nullable String siteItemReference, long newPriceWon,
            LocalDate effectiveOn, NoConsentAction withoutConsent, String reason) {
        if (newPriceWon < 0) {
            throw new IllegalArgumentException("정기 결제의 금액은 0원 이상이어야 합니다");
        }
        this.subscriptionIds = List.copyOf(subscriptionIds);
        this.siteItemReference = siteItemReference;
        this.newPriceWon = newPriceWon;
        this.effectiveOn = effectiveOn;
        this.withoutConsent = withoutConsent;
        this.reason = InputTexts.required("금액을 변경하는 이유", reason, RefundRequest.MAX_REASON);
    }

    /**
     * 정기 결제의 번호로 대상을 지정한다.
     *
     * @param subscriptionIds
     *            대상
     * @param newPriceWon
     *            한 회차의 새 금액(원)
     * @param effectiveOn
     *            적용 시작일(대한민국 시간). 이날 이후에 결제하는 첫 회차부터 적용한다
     * @param withoutConsent
     *            구매자가 인상에 동의하지 않을 때의 처리
     * @param reason
     *            구매자에게 알릴 이유
     */
    public static PriceChange forSubscriptions(List<Long> subscriptionIds, long newPriceWon, LocalDate effectiveOn,
            NoConsentAction withoutConsent, String reason) {
        if (subscriptionIds.isEmpty() || subscriptionIds.size() > MAX_TARGETS) {
            throw new IllegalArgumentException("금액을 변경할 정기 결제를 1건부터 " + MAX_TARGETS + "건까지 지정해야 합니다");
        }
        return new PriceChange(subscriptionIds, null, newPriceWon, effectiveOn, withoutConsent, reason);
    }

    /**
     * 첫 주문의 {@link OrderLine.Builder#siteItemReference}가 같은 정기 결제 전체를 대상으로 지정한다. 나머지는 {@link #forSubscriptions}와 같다.
     */
    public static PriceChange forItem(String siteItemReference, long newPriceWon, LocalDate effectiveOn,
            NoConsentAction withoutConsent, String reason) {
        return new PriceChange(List.of(), InputTexts.required("사이트의 상품 참조값", siteItemReference, 200), newPriceWon,
                effectiveOn, withoutConsent, reason);
    }

    /** 대상의 번호. 상품으로 지정했으면 비어 있다. */
    public List<Long> subscriptionIds() {
        return subscriptionIds;
    }

    /** 대상의 상품. 번호로 지정했으면 {@code null}. */
    public @Nullable String siteItemReference() {
        return siteItemReference;
    }

    /** 한 회차의 새 금액(원). */
    public long newPriceWon() {
        return newPriceWon;
    }

    /** 적용 시작일. */
    public LocalDate effectiveOn() {
        return effectiveOn;
    }

    /** 구매자가 인상에 동의하지 않을 때의 처리. */
    public NoConsentAction withoutConsent() {
        return withoutConsent;
    }

    /** 이유. */
    public String reason() {
        return reason;
    }
}
