package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.publishing.PublishStatus;
import dev.isaacwell.kasl.publishing.TestArticle;
import dev.isaacwell.kasl.publishing.TestArticleRepository;
import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageLink;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 테스트용 글의 첫 HTML 제공자: 첫 화면(초기 데이터만), 목록, 상세. 기능의 {@code PublicPageProvider}가 하듯 공개 글만 내놓는다.
 */
@Component
public class TestPublicPages implements PublicPageProvider {

    /** 목록의 주소. */
    public static final String LIST = "/test-articles";

    /** 테스트용 공개 API의 주소(초기 데이터의 표시). */
    public static final String API = "/api/public/test/articles";

    private final TestArticleRepository repository;

    // 늦게 꺼낸다: 시작할 때 파일 영역의 빈을 먼저 만들게 하면 "설정이 없어 시작을 거부"하는 테스트들의 오류 순서가 바뀐다.
    private final ObjectProvider<HtmlBodies> bodies;

    private final ObjectProvider<StoredFiles> files;

    /** 첫 화면을 맡을지. 끄면 첫 화면의 제공자를 두지 않은 사이트와 같다. */
    private final boolean home;

    TestPublicPages(TestArticleRepository repository, ObjectProvider<HtmlBodies> bodies,
            ObjectProvider<StoredFiles> files, @Value("${testapp.home-page:true}") boolean home) {
        this.repository = repository;
        this.bodies = bodies;
        this.files = files;
        this.home = home;
    }

    /** 공개 응답. */
    public record TestArticleView(long id, String title, RenderedHtml renderedHtml, @Nullable Instant publishedAt,
            @Nullable String slug) {
    }

    @Override
    public List<String> patterns() {
        return home ? List.of("/", LIST, LIST + "/:id") : List.of(LIST, LIST + "/:id");
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PublicPage> page(PublicPageRequest request) {
        String tag = request.locale()
                .toLanguageTag();
        if (request.pattern()
                .equals("/")) {
            return Optional.of(PublicPage.dataOnly()
                    .withData(request.apiUrl(API, "size", "3"), titles(tag)));
        }
        if (request.pattern()
                .equals(LIST)) {
            List<PageLink> links = new ArrayList<>();
            for (TestArticle article : published(tag)) {
                links.add(new PageLink(LIST + "/" + article.getId(), article.getTitle()));
            }
            // 검색 결과: 제목에 검색어를 넣고 색인하지 않는다
            PageMeta meta = PageMeta.ofRoute()
                    .withSearch(request.queryValue("q")
                            .orElse(null));
            return Optional.of(PublicPage.of(meta, PageBody.titled("시험 글")
                    .withLinks(links))
                    .withData(request.apiUrl(API, "page", Integer.toString(request.pageNumber())), titles(tag)));
        }
        Optional<Long> id = request.longParam("id");
        if (id.isEmpty()) {
            return Optional.empty();
        }
        TestArticle article = repository.findById(id.get())
                .filter(found -> found.isPublished() && found.getLocale()
                        .equals(tag))
                .orElse(null);
        if (article == null) {
            return Optional.empty();
        }
        Owner owner = Owner.of(TestContentFeatures.ARTICLE, id.get());
        RenderedHtml html = bodies.getObject()
                .render(owner, article.getBody(), request.locale());
        PageMeta meta = PageMeta.article(article.getTitle(), article.getPublishedAt(), article.getUpdatedAt())
                .withBreadcrumb(LIST, "시험 글")
                .withImage(files.getObject()
                        .ogImage(owner)
                        .orElse(null));
        UUID group = article.getTranslationGroupId();
        if (group != null) {
            for (TestArticle other : repository.findByTranslationGroupIdAndStatus(group, PublishStatus.PUBLISHED)) {
                meta = meta.withAlternate(Locale.forLanguageTag(other.getLocale()), LIST + "/" + other.getId());
            }
        }
        TestArticleView view = new TestArticleView(id.get(), article.getTitle(), html, article.getPublishedAt(),
                article.getSlug());
        return Optional.of(PublicPage.of(meta, PageBody.titled(article.getTitle())
                .withDate(article.getPublishedAt())
                .withHtml(html))
                .withData(request.apiUrl(API + "/" + id.get()), view));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        List<SitemapEntry> entries = new ArrayList<>();
        entries.add(SitemapEntry.of(LIST, null));
        for (TestArticle article : published(locale.toLanguageTag())) {
            UUID group = article.getTranslationGroupId();
            entries.add(new SitemapEntry(LIST + "/" + article.getId(), article.getUpdatedAt(),
                    group == null ? null : group.toString()));
        }
        return entries;
    }

    private List<TestArticle> published(String tag) {
        return repository.findByStatusAndLocaleOrderByIdAsc(PublishStatus.PUBLISHED, tag);
    }

    private List<String> titles(String tag) {
        return published(tag).stream()
                .map(TestArticle::getTitle)
                .toList();
    }
}
