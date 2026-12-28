package org.example.demo.examplepost;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import dev.isaacwell.kasl.tags.TagCount;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostDetail;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostSitemapItem;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostSummary;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostTagPage;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * 견본 게시물의 첫 HTML과 sitemap ({@code docs/recipes/README.md} "공개 화면의 첫 HTML"). 마크업은 쓰지 않고 데이터만 넘긴다.
 *
 * <p>
 * 공개 API와 <b>같은 서비스 메소드</b>를 부른다. 임시·예약·숨김·휴지통 글과 다른 언어의 글은 서비스가 "없음"으로 답하므로 첫 HTML도 404가 된다. 초기 데이터의 주소는 화면이 부르는 공개
 * API 주소와 같아야 한다(화면이 API를 다시 부르지 않는다).
 */
@Component
class ExamplePostPublicPages implements PublicPageProvider {

    /** 목록 화면의 주소(프론트 라우트의 {@code path}와 같다). */
    static final String LIST_PATH = "/example-posts";

    private static final String DETAIL_PATTERN = LIST_PATH + "/:id";

    /** 공개 태그 목록의 주소. */
    static final String TAGS_PATH = LIST_PATH + "/tags";

    private static final String TAG_PATTERN = TAGS_PATH + "/:tag";

    private final ExamplePostService service;

    private final StoredFiles files;

    private final MessageSource messages;

    private final ExamplePostEventTexts eventTexts;

    ExamplePostPublicPages(ExamplePostService service, StoredFiles files, MessageSource messages,
            ExamplePostEventTexts eventTexts) {
        this.eventTexts = eventTexts;
        this.service = service;
        this.files = files;
        this.messages = messages;
    }

    @Override
    public List<String> patterns() {
        return List.of(LIST_PATH, DETAIL_PATTERN, TAGS_PATH, TAG_PATTERN);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        if (request.pattern()
                .equals(LIST_PATH)) {
            return Optional.of(list(request));
        }
        if (request.pattern()
                .equals(TAGS_PATH)) {
            return Optional.of(tagList(request));
        }
        if (request.pattern()
                .equals(TAG_PATTERN)) {
            return Optional.of(tagged(request, request.param("tag")));
        }
        return request.longParam("id")
                .map(id -> detail(request, id));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        List<SitemapEntry> entries = new ArrayList<>();
        entries.add(SitemapEntry.of(LIST_PATH, null));
        // 태그 목록과 태그별 목록은 넣지 않는다: 글은 상세 주소로 이미 들어가 있고, 태그 화면은 공개 글이 바뀔 때마다 생기고 사라지는
        // 얇은 목록이라 noindex로 둔다(링크는 따라가게 둔다).
        for (ExamplePostSitemapItem item : service.findPublishedForSitemap(locale)) {
            UUID group = item.translationGroupId();
            entries.add(new SitemapEntry(LIST_PATH + "/" + item.id(), item.updatedAt(),
                    group == null ? null : group.toString()));
        }
        return entries;
    }

    private PublicPage list(PublicPageRequest request) {
        String query = request.queryValue("q")
                .orElse(null);
        PageRequestParams params = new PageRequestParams(request.pageNumber(), PageRequestParams.DEFAULT_SIZE);
        PageResponse<ExamplePostSummary> found = service.findPublished(request.locale(), query, params);
        String title = listTitle(request.locale());
        PageBody body = PageBody.titled(title);
        for (ExamplePostSummary post : found.items()) {
            body = body.withLink(LIST_PATH + "/" + post.id(), post.title());
        }
        PageMeta meta = PageMeta.titled(title);
        String apiUrl;
        if (query == null || query.isBlank()) {
            apiUrl = request.apiUrl(ExamplePostPublicController.BASE, "page", Integer.toString(params.page()));
        } else {
            // 검색 결과: 제목에 검색어를 넣고("'검색어' 검색 결과 - 목록") 색인하지 않는다(링크는 따라가게 둔다).
            meta = meta.withSearch(query);
            apiUrl = request.apiUrl(ExamplePostPublicController.BASE, "page", Integer.toString(params.page()), "q",
                    query);
        }
        return PublicPage.of(meta, body)
                .withData(apiUrl, found);
    }

    private PublicPage tagList(PublicPageRequest request) {
        String title = message("site.example-post.tags.title", request.locale());
        List<TagCount> tags = service.findPublishedTags(request.locale());
        PageBody body = PageBody.titled(title);
        for (TagCount tag : tags) {
            body = body.withLink(TAGS_PATH + "/" + encode(tag.name()), tag.name());
        }
        PageMeta meta = PageMeta.titled(title)
                .withBreadcrumb(LIST_PATH, listTitle(request.locale()))
                .withNoindex();
        return PublicPage.of(meta, body)
                .withData(request.apiUrl(ExamplePostPublicController.TAGS), tags);
    }

    private PublicPage tagged(PublicPageRequest request, String tag) {
        PageRequestParams params = new PageRequestParams(request.pageNumber(), PageRequestParams.DEFAULT_SIZE);
        // 공개 글에 붙은 적이 없는 태그면 NotFoundException이고 코어가 404로 답한다(임시 글의 태그가 새지 않는다).
        ExamplePostTagPage found = service.findPublishedByTag(request.locale(), tag, params);
        String title = messages.getMessage("site.example-post.tag.title", new Object[]{found.tag()},
                "site.example-post.tag.title", request.locale());
        PageBody body = PageBody.titled(title == null ? found.tag() : title);
        for (ExamplePostSummary post : found.posts()
                .items()) {
            body = body.withLink(LIST_PATH + "/" + post.id(), post.title());
        }
        PageMeta meta = PageMeta.titled(title == null ? found.tag() : title)
                .withBreadcrumb(LIST_PATH, listTitle(request.locale()))
                .withBreadcrumb(TAGS_PATH, message("site.example-post.tags.title", request.locale()))
                .withNoindex()
                .withPaging();
        return PublicPage.of(meta, body)
                .withData(request.apiUrl(ExamplePostPublicController.TAGS + "/" + encode(tag), "page",
                        Integer.toString(params.page())), found);
    }

    /**
     * 주소의 한 구간으로 넣는다. 화면의 {@code encodeURIComponent}와 같은 글자를 내야 초기 데이터의 주소가 화면이 부르는 주소와 같다.
     */
    static String encode(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("%21", "!")
                .replace("%27", "'")
                .replace("%28", "(")
                .replace("%29", ")")
                .replace("%7E", "~");
    }

    private String message(String key, Locale locale) {
        String text = messages.getMessage(key, null, key, locale);
        return text == null ? "" : text;
    }

    private PublicPage detail(PublicPageRequest request, long id) {
        // 없는 글이면 NotFoundException이고 코어가 404로 답한다.
        ExamplePostDetail post = service.getPublished(id, request.locale());
        PageMeta meta = PageMeta.article(post.title(), post.publishedAt(), null)
                .withBreadcrumb(LIST_PATH, listTitle(request.locale()))
                .withImage(files.ogImage(Owner.of(ExamplePostFeature.TYPE, id))
                        .orElse(null));
        for (Map.Entry<String, Long> translation : service.findPublishedTranslations(id)
                .entrySet()) {
            meta = meta.withAlternate(Locale.forLanguageTag(translation.getKey()),
                    LIST_PATH + "/" + translation.getValue());
        }
        PageBody body = PageBody.titled(post.title())
                .withDate(post.publishedAt())
                .withHtml(post.renderedHtml());
        for (String line : eventTexts.lines(post.startsOn(), post.endsOn(), post.venue(), request.locale())) {
            body = body.withText(line);
        }
        return PublicPage.of(meta, body)
                .withData(request.apiUrl(ExamplePostPublicController.BASE + "/" + id), post);
    }

    private String listTitle(Locale locale) {
        String title = messages.getMessage("site.example-post.title", null, "site.example-post.title", locale);
        return title == null ? "" : title;
    }
}
