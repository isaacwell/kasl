package org.example.demo.shop;

import dev.isaacwell.kasl.core.NotFoundException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.example.demo.shop.ShopDtos.ShopProductDetail;
import org.example.demo.shop.ShopDtos.ShopProductItem;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** 진열한 상품의 공개 API. */
@RestController
@Profile(ShopFeature.SELLING)
public class ShopPublicController {

    /** 공개 API의 주소. */
    public static final String BASE = "/api/public/shop/products";

    private final ShopTexts texts;

    ShopPublicController(ShopTexts texts) {
        this.texts = texts;
    }

    @GetMapping(BASE)
    List<ShopProductItem> list(Locale locale) {
        return Arrays.stream(ShopProduct.values())
                .map(product -> texts.item(product, locale))
                .toList();
    }

    @GetMapping(BASE + "/{id}")
    ShopProductDetail get(@PathVariable String id, Locale locale) {
        return texts.detail(ShopProduct.find(id)
                .orElseThrow(NotFoundException::new), locale);
    }
}
