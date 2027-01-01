package org.example.demo.shop;

import java.util.Locale;

/** 맞춤 견적으로 의뢰하는 작업. 회원이 자유롭게 작성하는 글을 받지 않게 목록에서 선택한다. */
public enum ShopQuoteWork {

    BUSINESS_CARD,

    BANNER,

    BOOKLET;

    /** 이름의 문구 키. */
    String labelKey() {
        return "site.shop.quote.work." + name().toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }
}
