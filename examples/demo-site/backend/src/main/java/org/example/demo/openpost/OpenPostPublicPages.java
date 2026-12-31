package org.example.demo.openpost;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.example.demo.openpost.OpenPostDtos.OpenPostDetail;
import org.example.demo.openpost.OpenPostDtos.OpenPostItem;
import org.example.demo.openpost.OpenPostDtos.OpenPostMeasure;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * 회원 이야기의 첫 HTML과 sitemap. 공개 API와 같은 서비스 메소드를 사용하므로 숨긴 글의 내용은 여기에도 나가지 않는다. 숨긴 글의 화면은 검색 결과에 남지 않게 색인을 제한한다.
 */
@Component
class OpenPostPublicPages implements PublicPageProvider {

    private static final String DETAIL_PATTERN = OpenPostFeature.PAGE + "/:id";

    private final OpenPostService service;

    private final StoredFiles files;

    private final MessageSource messages;

    private final KaslLocales locales;

    OpenPostPublicPages(OpenPostService service, StoredFiles files, MessageSource messages, KaslLocales locales) {
        this.service = service;
        this.files = files;
        this.messages = messages;
        this.locales = locales;
    }

    @Override
    public List<String> patterns() {
        return List.of(OpenPostFeature.PAGE, DETAIL_PATTERN);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        if (request.pattern()
                .equals(OpenPostFeature.PAGE)) {
            return Optional.of(list(request));
        }
        return request.longParam("id")
                .map(id -> detail(request, id));
    }

    /** 글에 언어가 없어 모든 언어의 화면에 같은 글이 나온다: 같은 묶음으로 두어 서로의 대체 주소로 알린다. */
    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        List<SitemapEntry> entries = new ArrayList<>();
        entries.add(SitemapEntry.of(OpenPostFeature.PAGE, null));
        for (OpenPostService.SitemapItem item : service.sitemap()) {
            entries.add(new SitemapEntry(OpenPostFeature.PAGE + "/" + item.id(), item.updatedAt(),
                    OpenPostFeature.TYPE + "-" + item.id()));
        }
        return entries;
    }

    private PublicPage list(PublicPageRequest request) {
        PageRequestParams params = new PageRequestParams(request.pageNumber(), PageRequestParams.DEFAULT_SIZE);
        PageResponse<OpenPostItem> found = service.list(params);
        String title = message("site.open-post.title", request.locale());
        PageBody body = PageBody.titled(title);
        for (OpenPostItem post : found.items()) {
            if (post.title() != null) {
                body = body.withLink(OpenPostFeature.PAGE + "/" + post.id(), post.title());
            }
        }
        return PublicPage.of(PageMeta.titled(title), body)
                .withData(request.apiUrl(OpenPostPublicController.BASE, "page", Integer.toString(params.page())),
                        found);
    }

    private PublicPage detail(PublicPageRequest request, long id) {
        OpenPostDetail post = service.get(id, request.locale());
        String listTitle = message("site.open-post.title", request.locale());
        PageMeta meta;
        PageBody body;
        if (post.title() == null) {
            // 공유 이미지(og:image)도 넣지 않는다: 파일은 차단되어도 숨긴 글의 이미지 주소가 HTML에 남는다
            String place = message(post.measure() == OpenPostMeasure.REMOVED
                    ? "site.open-post.place.removed"
                    : "site.open-post.place.hidden", request.locale());
            meta = PageMeta.titled(place)
                    .withNoindex();
            body = PageBody.titled(place);
        } else {
            meta = PageMeta.article(post.title(), post.createdAt(), post.editedAt())
                    .withImage(files.ogImage(OpenPostContents.owner(id))
                            .orElse(null));
            for (Locale locale : locales.locales()) {
                meta = meta.withAlternate(locale, OpenPostFeature.PAGE + "/" + id);
            }
            body = PageBody.titled(post.title())
                    .withDate(post.createdAt())
                    .withHtml(post.renderedHtml());
        }
        return PublicPage.of(meta.withBreadcrumb(OpenPostFeature.PAGE, listTitle), body)
                .withData(request.apiUrl(OpenPostPublicController.BASE + "/" + id), post);
    }

    private String message(String key, Locale locale) {
        String text = messages.getMessage(key, null, key, locale);
        return text == null ? "" : text;
    }
}
