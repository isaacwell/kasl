package dev.isaacwell.kasl.commerce;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * 구매자가 청약철회로 물건을 반환할 때의 비용(전자상거래법 시행령 제20조 제1호). 소비자가 추가로 부담하는 항목은 내용과 금액을 계약 전에 표시해야 하므로 주문할 때 지정하고, 주문 확인 화면과 계약 내용을
 * 적은 문서에 표시한다.
 *
 * <p>
 * 단순 변심으로 하는 청약철회에만 적용된다. 상품이 표시·광고나 계약의 내용과 다르면 지정한 값과 관계없이 판매자가 부담한다(전자상거래법 제18조 제10항).
 */
public final class ReturnCost {

    private static final int MAX_METHOD = 500;

    /** 부담하는 방법. 값이 추가될 수 있다. */
    public enum Kind {

        /** 구매자가 정해진 금액을 부담한다. */
        BUYER_AMOUNT,

        /** 구매자가 부담하고, 금액을 미리 정할 수 없어 산정하는 방법을 표시한다. */
        BUYER_METHOD,

        /** 판매자가 부담한다. */
        SELLER
    }

    private static final ReturnCost SELLER = new ReturnCost(Kind.SELLER, null, null);

    private final Kind kind;

    private final @Nullable Long amountWon;

    private final @Nullable String method;

    private ReturnCost(Kind kind, @Nullable Long amountWon, @Nullable String method) {
        this.kind = kind;
        this.amountWon = amountWon;
        this.method = method;
    }

    /**
     * 구매자가 부담하는 금액.
     *
     * @param amountWon
     *            주문한 물건을 모두 반환할 때의 금액(원). 1 이상
     */
    public static ReturnCost buyerPays(long amountWon) {
        if (amountWon < 1) {
            throw new IllegalArgumentException("구매자가 부담하는 반환 비용은 1원 이상이어야 합니다. 판매자가 부담하면 sellerPays()를 사용하세요");
        }
        return new ReturnCost(Kind.BUYER_AMOUNT, amountWon, null);
    }

    /**
     * 구매자가 부담하지만 금액을 미리 정할 수 없을 때(배송지나 부피에 따라 달라지는 물건 등) 산정하는 방법.
     *
     * @param method
     *            구매자가 금액을 예상할 수 있는 설명. 주문의 언어로 작성한다. 500자까지
     */
    public static ReturnCost buyerPaysBy(String method) {
        return new ReturnCost(Kind.BUYER_METHOD, null, InputTexts.required("반환 비용을 산정하는 방법", method, MAX_METHOD));
    }

    /** 단순 변심으로 하는 청약철회에서도 판매자가 부담한다. */
    public static ReturnCost sellerPays() {
        return SELLER;
    }

    /** 부담하는 방법. */
    public Kind kind() {
        return kind;
    }

    /** 구매자가 부담하는 금액(원). {@link Kind#BUYER_AMOUNT}에만 있다. */
    public @Nullable Long amountWon() {
        return amountWon;
    }

    /** 산정하는 방법. {@link Kind#BUYER_METHOD}에만 있다. */
    public @Nullable String method() {
        return method;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof ReturnCost cost && kind == cost.kind && Objects.equals(amountWon, cost.amountWon)
                && Objects.equals(method, cost.method);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, amountWon, method);
    }

    @Override
    public String toString() {
        return "ReturnCost[" + kind + "]";
    }
}
