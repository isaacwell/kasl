package org.example.demo.shop;

import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.example.demo.shop.ShopDtos.ShopProductDetail;
import org.example.demo.shop.ShopDtos.ShopProductItem;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** 상품 목록과 상세의 첫 HTML과 sitemap. 공개 API와 같은 내용을 채운다. */
@Component
@Profile(ShopFeature.SELLING)
class ShopPublicPages implements PublicPageProvider {

    private static final String DETAIL_PATTERN = ShopFeature.PAGE + "/:id";

    private final ShopTexts texts;

    ShopPublicPages(ShopTexts texts) {
        this.texts = texts;
    }

    @Override
    public List<String> patterns() {
        return List.of(ShopFeature.PAGE, DETAIL_PATTERN);
    }

    /** 프론트를 판매하는 사이트로 빌드하지 않았으면 상점의 라우트가 없다. */
    @Override
    public boolean routeRequired() {
        return false;
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        if (request.pattern()
                .equals(ShopFeature.PAGE)) {
            return Optional.of(list(request));
        }
        return ShopProduct.find(request.param("id"))
                .map(product -> detail(request, product));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        List<SitemapEntry> entries = new ArrayList<>();
        entries.add(SitemapEntry.of(ShopFeature.PAGE, null));
        for (ShopProduct product : ShopProduct.values()) {
            entries.add(SitemapEntry.of(ShopFeature.PAGE + "/" + product.id(), null));
        }
        return entries;
    }

    private PublicPage list(PublicPageRequest request) {
        Locale locale = request.locale();
        String title = texts.text("site.shop.title", locale);
        PageBody body = PageBody.titled(title);
        List<ShopProductItem> items = Arrays.stream(ShopProduct.values())
                .map(product -> texts.item(product, locale))
                .toList();
        for (ShopProductItem item : items) {
            body = body.withLink(ShopFeature.PAGE + "/" + item.id(), item.name());
        }
        return PublicPage.of(PageMeta.titled(title), body)
                .withData(request.apiUrl(ShopPublicController.BASE), items);
    }

    private PublicPage detail(PublicPageRequest request, ShopProduct product) {
        ShopProductDetail detail = texts.detail(product, request.locale());
        return PublicPage.of(PageMeta.titled(detail.item()
                .name())
                .withDescription(detail.item()
                        .summary())
                .withBreadcrumb(ShopFeature.PAGE, texts.text("site.shop.title", request.locale())),
                PageBody.titled(
                        detail.item()
                                .name())
                        .withText(detail.description()))
                .withData(request.apiUrl(ShopPublicController.BASE + "/" + product.id()), detail);
    }
}
