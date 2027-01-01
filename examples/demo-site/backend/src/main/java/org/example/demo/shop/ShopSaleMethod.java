package org.example.demo.shop;

/** 상품을 판매하는 방법. */
public enum ShopSaleMethod {

    /** 정해진 금액으로 바로 주문한다. */
    ORDER,

    /** 회원이 요청하고 관리자가 금액을 확정하면 주문이 만들어진다. */
    QUOTE,

    /** 정해진 주기마다 결제한다. */
    RECURRING
}
