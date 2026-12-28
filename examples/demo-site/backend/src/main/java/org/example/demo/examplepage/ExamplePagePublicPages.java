package org.example.demo.examplepage;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.example.demo.examplepage.ExamplePageDtos.ExamplePageView;
import org.springframework.stereotype.Component;

/**
 * 견본 페이지의 첫 HTML과 sitemap. 레코드가 언어마다 하나라, 그 언어판을 아직 저장하지 않았으면 그 언어의 주소는 404이고 sitemap에도 넣지 않는다.
 */
@Component
class ExamplePagePublicPages implements PublicPageProvider {

    /** 화면의 주소. */
    static final String PATH = "/example-page";

    private final ExamplePageService service;

    ExamplePagePublicPages(ExamplePageService service) {
        this.service = service;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        // 그 언어판이 없으면 NotFoundException이고 코어가 404로 답한다.
        ExamplePageView page = service.getPublic(request.locale());
        return Optional.of(PublicPage.of(PageMeta.titled(page.title()), PageBody.titled(page.title())
                .withHtml(page.renderedHtml()))
                .withData(request.apiUrl(ExamplePagePublicController.BASE), page));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        try {
            return List.of(SitemapEntry.of(PATH, service.getPublic(locale)
                    .updatedAt()));
        } catch (NotFoundException e) {
            return List.of();
        }
    }
}
