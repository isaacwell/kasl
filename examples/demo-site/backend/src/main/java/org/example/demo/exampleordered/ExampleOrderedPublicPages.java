package org.example.demo.exampleordered;

import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedView;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * 견본 정렬 목록의 첫 HTML과 sitemap. 상세 화면이 없는 유형이라 주소는 목록 하나다. 항목의 이름과 설명을 글자 문단으로 넘긴다(HTML이 아니므로 코어가 이스케이프한다).
 */
@Component
class ExampleOrderedPublicPages implements PublicPageProvider {

    /** 목록 화면의 주소. */
    static final String PATH = "/example-ordered";

    private final ExampleOrderedService service;

    private final MessageSource messages;

    ExampleOrderedPublicPages(ExampleOrderedService service, MessageSource messages) {
        this.service = service;
        this.messages = messages;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        List<ExampleOrderedView> items = service.findAllPublic();
        String title = messages.getMessage("site.example-ordered.title", null, "site.example-ordered.title",
                request.locale());
        String heading = title == null ? "" : title;
        PageBody body = PageBody.titled(heading);
        for (ExampleOrderedView item : items) {
            body = body.withText(item.description()
                    .isBlank() ? item.name() : item.name() + ": " + item.description());
        }
        return Optional.of(PublicPage.of(PageMeta.titled(heading), body)
                .withData(request.apiUrl(ExampleOrderedPublicController.BASE), items));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        return List.of(SitemapEntry.of(PATH, null));
    }
}
