package org.example.demo.shop;

import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import jakarta.validation.Valid;
import java.util.Locale;
import org.example.demo.shop.ShopDtos.ShopQuotePriceRequest;
import org.example.demo.shop.ShopDtos.ShopQuoteView;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 맞춤 견적의 관리자 API. */
@RestController
@Profile(ShopFeature.SELLING)
public class ShopQuoteAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/shop-quotes";

    private final ShopQuoteService service;

    ShopQuoteAdminController(ShopQuoteService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    @RequiresPermission(menu = ShopFeature.QUOTE_MENU, action = PermissionAction.VIEW)
    PageResponse<ShopQuoteView> list(PageRequestParams page, Locale locale) {
        return service.list(page, locale);
    }

    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = ShopFeature.QUOTE_MENU, action = PermissionAction.VIEW)
    ShopQuoteView get(@PathVariable long id, Locale locale) {
        return service.get(id, locale);
    }

    /** 금액을 확정하거나 변경한다. */
    @PutMapping(BASE + "/{id}/price")
    @RequiresPermission(menu = ShopFeature.QUOTE_MENU, action = PermissionAction.UPDATE)
    ShopQuoteView price(@PathVariable long id, @Valid @RequestBody ShopQuotePriceRequest request, Locale locale) {
        return service.price(id, request, locale);
    }
}
