package dev.isaacwell.kasl.policy.internal;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * 문서가 읽는 판매의 사실. 물건이나 유료 서비스를 파는 사이트에만 있다(판매 영역의 {@code SalesPolicyFacts}가 낸다). 없으면 문서에 판매에 관한 질문도 문장도 넣지 않는다.
 */
public final class SalesFacts {

    /** 파는 것의 종류. 쉼표로 이은 {@code goods}, {@code digital}, {@code service}. */
    public static final String KINDS = "sales.kinds";

    /** 주문할 수 있는 사람: {@code members}, {@code anyone}. */
    public static final String BUYERS = "sales.buyers";

    /** 정기 결제: {@code none}, {@code prorated-refund}, {@code period-end-or-refund}. */
    public static final String RECURRING = "sales.recurring";

    /** 구매자의 문의를 받는 연락처(사업자 정보의 전화번호와 전자우편주소). */
    public static final String BUYER_CONTACT = "sales.contact";

    /**
     * 보존하는 거래 기록의 종류. 쉼표로 이은 {@code advertisement}, {@code contract}, {@code payment-and-supply}, {@code complaint}.
     */
    public static final String RECORDS = "sales.records";

    /** 거래 기록에 든 개인정보 항목: 쉼표로 이은 {@code <이름의 메시지 키>:<required|optional>}. */
    public static final String ITEMS = "sales.items";

    /** 구매안전서비스: {@code deposit}, {@code insurance}, {@code not-applicable}, {@code unset}. 배송하는 물건을 팔 때만 있다. */
    public static final String ESCROW = "sales.escrow";

    /** 배송하는 물건. */
    static final String GOODS = "goods";

    /** 디지털 콘텐츠. */
    static final String DIGITAL = "digital";

    /** 용역·이용권. */
    static final String SERVICE = "service";

    /** 정기 결제가 없다. */
    static final String NO_RECURRING = "none";

    private static final String ANYONE = "anyone";

    private SalesFacts() {
    }

    /** 물건이나 유료 서비스를 파는 사이트인지. */
    public static boolean sells(Map<String, String> facts) {
        return facts.containsKey(KINDS);
    }

    /** 파는 것의 종류. 팔지 않으면 빈 목록. */
    static List<String> kinds(Map<String, String> facts) {
        return Stream.of(facts.getOrDefault(KINDS, "")
                .split(","))
                .filter(kind -> !kind.isBlank())
                .toList();
    }

    /** 그 종류를 파는지. */
    static boolean sells(Map<String, String> facts, String kind) {
        return kinds(facts).contains(kind);
    }

    /** 가입하지 않은 사람도 주문하는지. */
    static boolean guestBuyers(Map<String, String> facts) {
        return ANYONE.equals(facts.get(BUYERS));
    }

    /** 구매안전서비스(결제대금예치, 소비자피해보상보험)에 가입했는지. */
    static boolean escrow(Map<String, String> facts) {
        String escrow = facts.getOrDefault(ESCROW, "");
        return escrow.equals("deposit") || escrow.equals("insurance");
    }

    /** 구매자의 문의를 받는 연락처. 사업자 정보를 다 적지 않았으면 {@code null}. */
    public static @Nullable String buyerContact(Map<String, String> facts) {
        String contact = facts.get(BUYER_CONTACT);
        return contact == null || contact.equals("unset") ? null : contact;
    }
}
