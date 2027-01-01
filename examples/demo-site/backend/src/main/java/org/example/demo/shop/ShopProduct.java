package org.example.demo.shop;

import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.TrialMethod;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.legal.SalesKind;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 견본 상품. 판매하는 방법마다 하나씩이고 데이터를 미리 등록하지 않아도 주문해 볼 수 있게 코드에 둔다. 실제 사이트는 상품을 자기 테이블에서 관리한다.
 *
 * <p>
 * 이름과 설명의 문구 키는 {@code site.shop.product.<id>.*}다. 금액은 부가가치세를 포함한 금액(원)이다.
 */
public enum ShopProduct {

    /** 배송하는 물건. 배송비를 받는다. */
    MUG("mug", SalesKind.GOODS, 12_000, ShopSaleMethod.ORDER, null, WithdrawalTerms.unrestricted(), List.of("maker",
            "origin", "size")),

    /** 구매자가 지정한 이름을 새겨 만드는 물건. 다른 사람에게 다시 판매할 수 없어 청약철회를 제한한다. */
    ENGRAVED_MUG("engraved-mug", SalesKind.GOODS, 18_000, ShopSaleMethod.ORDER, null, WithdrawalTerms.madeToOrder(
            "site.shop.withdrawal.engraved", "site.shop.withdrawal.engraved.harm"), List.of("maker", "origin", "size")),

    /** 디지털 콘텐츠. 일부를 미리 볼 수 있고 열람을 시작하면 청약철회를 제한한다. */
    EBOOK("ebook", SalesKind.DIGITAL, 9_000, ShopSaleMethod.ORDER, null, WithdrawalTerms.digitalOnceStarted(
            "site.shop.withdrawal.ebook", TrialMethod.PARTIAL_USE), List.of("maker", "format")),

    /** 대금이 없는 디지털 콘텐츠. 결제 없이 주문 확인만 받는다. */
    FREE_GUIDE("free-guide", SalesKind.DIGITAL, 0, ShopSaleMethod.ORDER, null, WithdrawalTerms.unrestricted(), List.of(
            "maker", "format")),

    /** 회원이 요청하면 관리자가 금액을 확정하는 용역. 작업을 시작하면 청약철회를 제한한다. */
    CUSTOM_WORK("custom-work", SalesKind.SERVICE, 0, ShopSaleMethod.QUOTE, null, WithdrawalTerms.serviceOnceStarted(
            "site.shop.withdrawal.custom-work"), List.of("maker")),

    /** 매월 결제하는 이용권. */
    MONTHLY_PASS("monthly-pass", SalesKind.SERVICE, 9_900, ShopSaleMethod.RECURRING, CycleUnit.MONTH, WithdrawalTerms
            .serviceOnceStarted("site.shop.withdrawal.pass"), List.of("maker")),

    /** 매년 결제하는 이용권. */
    YEARLY_PASS("yearly-pass", SalesKind.SERVICE, 99_000, ShopSaleMethod.RECURRING, CycleUnit.YEAR, WithdrawalTerms
            .serviceOnceStarted("site.shop.withdrawal.pass"), List.of("maker"));

    /** 물건의 배송비. 주문마다 한 번 받는다. */
    static final long SHIPPING_WON = 3_000;

    /** 단순 변심으로 물건을 반환할 때 구매자가 부담하는 금액. 주문한 물건을 모두 반환할 때의 금액이다. */
    static final long RETURN_COST_WON = 3_000;

    /** 한 번에 주문할 수 있는 물건의 수량. */
    static final int MAX_GOODS_QUANTITY = 10;

    private final String id;

    private final SalesKind kind;

    private final long priceWon;

    private final ShopSaleMethod method;

    private final @Nullable CycleUnit cycle;

    // WithdrawalTerms는 값을 변경할 수 없는 타입이다
    @SuppressWarnings("ImmutableEnumChecker")
    private final WithdrawalTerms withdrawal;

    // 아래에서 List.of로만 만든다
    @SuppressWarnings("ImmutableEnumChecker")
    private final List<String> facts;

    ShopProduct(String id, SalesKind kind, long priceWon, ShopSaleMethod method, @Nullable CycleUnit cycle,
            WithdrawalTerms withdrawal, List<String> facts) {
        this.id = id;
        this.kind = kind;
        this.priceWon = priceWon;
        this.method = method;
        this.cycle = cycle;
        this.withdrawal = withdrawal;
        this.facts = facts;
    }

    /** 화면의 주소와 API에 사용하는 이름으로 찾는다. */
    static Optional<ShopProduct> find(String id) {
        return Arrays.stream(values())
                .filter(product -> product.id.equals(id))
                .findFirst();
    }

    /** 화면의 주소와 API에 사용하는 이름. */
    public String id() {
        return id;
    }

    /** 상품의 종류. */
    public SalesKind kind() {
        return kind;
    }

    /** 한 개의 금액(원). 관리자가 확정하는 상품은 0이다. */
    public long priceWon() {
        return priceWon;
    }

    /** 판매하는 방법. */
    public ShopSaleMethod method() {
        return method;
    }

    /** 결제하는 주기의 단위. 정기 결제가 아니면 null. */
    @Nullable
    CycleUnit cycle() {
        return cycle;
    }

    /** 주문마다 한 번 받는 배송비(원). */
    long shippingWon() {
        return kind == SalesKind.GOODS ? SHIPPING_WON : 0;
    }

    /** 한 번에 주문할 수 있는 수량. */
    int maxQuantity() {
        return kind == SalesKind.GOODS ? MAX_GOODS_QUANTITY : 1;
    }

    /**
     * 같은 주문에 하나씩 추가할 수 있는 상품. 물건과 디지털 콘텐츠를 한 주문에 담아, 구매자가 상품을 선택해 청약철회를 신청하는 화면을 확인하게 한다.
     */
    List<ShopProduct> companions() {
        return this == MUG ? List.of(EBOOK) : List.of();
    }

    /** 구매자가 새길 이름을 입력하는 상품인지. */
    boolean engraved() {
        return this == ENGRAVED_MUG;
    }

    /** 주문이 확정되면 사이트에서 이용 권한을 부여하는 상품인지. */
    boolean grantsEntitlement() {
        return kind == SalesKind.DIGITAL || method == ShopSaleMethod.RECURRING;
    }

    /** 청약철회 조건. */
    WithdrawalTerms withdrawal() {
        return withdrawal;
    }

    /** 계약 내용을 적은 문서에 기재하는 상품 정보의 이름. */
    List<String> facts() {
        return facts;
    }

    /** 상품마다 다른 문구의 키. */
    String messageKey(String name) {
        return "site.shop.product." + id + "." + name;
    }
}
