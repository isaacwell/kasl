package org.example.demo.shop;

import java.util.List;
import java.util.Locale;
import org.example.demo.shop.ShopDtos.ShopProductDetail;
import org.example.demo.shop.ShopDtos.ShopProductFact;
import org.example.demo.shop.ShopDtos.ShopProductItem;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 상품의 문구({@code messages/site/shop.properties})를 채운 응답을 만든다. */
@Component
@Profile(ShopFeature.SELLING)
class ShopTexts {

    private static final String FACT = "site.shop.fact.";

    private final MessageSource messages;

    ShopTexts(MessageSource messages) {
        this.messages = messages;
    }

    String text(String key, Locale locale) {
        return messages.getMessage(key, null, locale);
    }

    String name(ShopProduct product, Locale locale) {
        return text(product.messageKey("name"), locale);
    }

    String supply(ShopProduct product, Locale locale) {
        return text(product.messageKey("supply"), locale);
    }

    /** 상품 정보의 이름을 표시하는 문구 키. */
    static String factLabelKey(String fact) {
        return FACT + fact;
    }

    String factValue(ShopProduct product, String fact, Locale locale) {
        return text(product.messageKey("fact." + fact), locale);
    }

    ShopProductItem item(ShopProduct product, Locale locale) {
        return new ShopProductItem(product.id(), product.kind(), product.method(), name(product, locale), text(product
                .messageKey("summary"), locale), product.method() == ShopSaleMethod.QUOTE ? null : product.priceWon(),
                product.shippingWon(), product.cycle());
    }

    ShopProductDetail detail(ShopProduct product, Locale locale) {
        List<ShopProductFact> facts = product.facts()
                .stream()
                .map(fact -> new ShopProductFact(text(factLabelKey(fact), locale), factValue(product, fact, locale)))
                .toList();
        String noticeKey = product.withdrawal()
                .noticeKey();
        return new ShopProductDetail(item(product, locale), text(product.messageKey("description"), locale), supply(
                product, locale), facts, noticeKey == null ? null : text(noticeKey, locale),
                product
                        .withdrawal()
                        .trial() == null ? null : text(product.messageKey("preview"), locale),
                product.maxQuantity(), product.engraved(), product.companions()
                        .stream()
                        .map(companion -> item(companion, locale))
                        .toList());
    }
}
