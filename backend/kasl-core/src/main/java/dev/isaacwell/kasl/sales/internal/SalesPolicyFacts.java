package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.legal.SiteSales;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.sales.TradeRecordItem;
import dev.isaacwell.kasl.sales.TradeRecordKind;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 약관, 개인정보 처리방침, 내부 관리계획이 쓸 판매의 사실: 파는 것, 주문할 수 있는 사람, 정기 결제, 보존하는 거래 기록의 종류와 항목, 구매안전서비스, 구매자의 문의를 받는 연락처. 파는 사이트에만
 * 등록한다.
 */
public class SalesPolicyFacts implements PolicyFactProvider {

    /** 파는 것의 종류. 쉼표로 이은 {@code goods}, {@code digital}, {@code service}. */
    public static final String KINDS = "sales.kinds";

    /** 주문할 수 있는 사람: {@code members}, {@code anyone}. */
    public static final String BUYERS = "sales.buyers";

    /** 정기 결제: {@code none}, {@code prorated-refund}, {@code period-end-or-refund}. */
    public static final String RECURRING = "sales.recurring";

    /** 보존하는 거래 기록의 종류. 쉼표로 이은 {@link TradeRecordKind#code()}. */
    public static final String RECORDS = "sales.records";

    /** 거래 기록에 든 개인정보 항목. 폼의 항목과 같은 모양이다: 쉼표로 이은 {@code <메시지 키>:required} 또는 {@code :optional}. */
    public static final String ITEMS = "sales.items";

    /**
     * 구매안전서비스: {@code deposit}, {@code insurance}, {@code not-applicable}. 아직 적지 않았으면 {@code unset}. 배송하는 물건을 팔 때만 있다.
     */
    public static final String ESCROW = "sales.escrow";

    /** 구매자의 문의와 불만을 받는 연락처: 사업자 정보의 전화번호와 전자우편주소를 쉼표로 이은 것. 사업자 정보를 다 적지 않았으면 {@code unset}. */
    public static final String BUYER_CONTACT = "sales.contact";

    private static final String UNSET = "unset";

    private final SiteSales sales;

    private final List<TradeRecordSource> sources;

    private final BusinessInfo info;

    /**
     * @param sales
     *            판매 설정
     * @param sources
     *            등록된 거래 기록
     * @param info
     *            사업자 정보
     */
    public SalesPolicyFacts(SiteSales sales, List<TradeRecordSource> sources, BusinessInfo info) {
        this.sales = sales;
        this.sources = List.copyOf(sources);
        this.info = info;
    }

    @Override
    public List<PolicyFact> facts() {
        List<PolicyFact> facts = new ArrayList<>();
        facts.add(PolicyFact.of(KINDS, sales.kindCodes()));
        facts.add(PolicyFact.of(BUYERS, sales.guestBuyers() ? "anyone" : "members"));
        facts.add(PolicyFact.of(RECURRING, sales.recurring()
                .code()));
        facts.add(PolicyFact.of(RECORDS, sources.stream()
                .flatMap(source -> source.kinds()
                        .stream())
                .distinct()
                .sorted()
                .map(TradeRecordKind::code)
                .collect(Collectors.joining(","))));
        facts.add(PolicyFact.of(ITEMS, items()));
        if (sales.sellsGoods()) {
            PurchaseSafety safety = info.purchaseSafety();
            facts.add(PolicyFact.of(ESCROW, safety == null
                    ? UNSET
                    : safety.name()
                            .toLowerCase(Locale.ROOT)
                            .replace('_', '-')));
        }
        facts.add(PolicyFact.of(BUYER_CONTACT, info.notice()
                .map(notice -> notice.phone() + ", " + notice.email())
                .orElse(UNSET)));
        return facts;
    }

    /** 기록마다의 항목을 합친다. 한 기록이라도 꼭 받는 항목이면 필수다. */
    private String items() {
        Map<String, Boolean> items = new LinkedHashMap<>();
        for (TradeRecordSource source : sources) {
            for (TradeRecordItem item : source.items()) {
                items.merge(item.labelKey(), item.required(), Boolean::logicalOr);
            }
        }
        return items.entrySet()
                .stream()
                .map(item -> item.getKey() + (item.getValue() ? ":required" : ":optional"))
                .collect(Collectors.joining(","));
    }
}
