package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.board.BoardDtos.BoardPostDetail;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostSitemapItem;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostSummary;
import dev.isaacwell.kasl.board.BoardDtos.BoardPostTranslation;
import dev.isaacwell.kasl.board.BoardDtos.BoardView;
import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.board.BoardService;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFiles;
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
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * 기본 게시판의 첫 HTML과 sitemap ({@code docs/recipes/README.md} "공개 화면의 첫 HTML"). 마크업은 쓰지 않고 데이터만 넘긴다.
 *
 * <p>
 * 주소는 목록 {@code /boards/:slug}, 상세 {@code /boards/:slug/:id}다. 공개 API와 <b>같은 서비스 메소드</b>를 부르므로 임시·예약·숨김·휴지통 글과 다른 언어의
 * 글은 첫 HTML도 404가 된다. 초기 데이터의 주소는 화면이 부르는 공개 API 주소와 같아야 한다(화면이 API를 다시 부르지 않는다).
 */
public class BoardPublicPages implements PublicPageProvider {

    /** 게시판 화면들의 주소 앞부분. */
    public static final String BASE_PATH = "/boards";

    /** 목록 화면의 주소 패턴(프론트 라우트의 {@code path}와 같다). */
    public static final String LIST_PATTERN = BASE_PATH + "/:slug";

    /** 상세 화면의 주소 패턴. */
    public static final String DETAIL_PATTERN = LIST_PATTERN + "/:id";

    private final BoardService boards;

    private final BoardPostService posts;

    private final StoredFiles files;

    public BoardPublicPages(BoardService boards, BoardPostService posts, StoredFiles files) {
        this.boards = boards;
        this.posts = posts;
        this.files = files;
    }

    /**
     * 그 게시판의 목록 화면 주소.
     */
    public static String listPath(String slug) {
        return BASE_PATH + "/" + slug;
    }

    /**
     * 그 글의 상세 화면 주소.
     */
    public static String detailPath(String slug, long id) {
        return listPath(slug) + "/" + id;
    }

    @Override
    public List<String> patterns() {
        return List.of(LIST_PATTERN, DETAIL_PATTERN);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        String slug = request.param("slug");
        if (request.pattern()
                .equals(LIST_PATTERN)) {
            return Optional.of(list(request, slug));
        }
        return request.longParam("id")
                .map(id -> detail(request, slug, id));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        List<SitemapEntry> entries = new ArrayList<>();
        for (BoardView board : boards.findAllPublic(locale)) {
            entries.add(SitemapEntry.of(listPath(board.slug()), null));
        }
        for (BoardPostSitemapItem item : posts.findPublishedForSitemap(locale)) {
            UUID group = item.translationGroupId();
            entries.add(new SitemapEntry(detailPath(item.boardSlug(), item.id()), item.updatedAt(),
                    group == null ? null : group.toString()));
        }
        return entries;
    }

    private PublicPage list(PublicPageRequest request, String slug) {
        // 없는 게시판이면 NotFoundException이고 코어가 404로 답한다.
        // 제목·메타 설명은 그 언어의 이름·설명이고, 없으면 기본 언어의 것이다
        BoardView board = boards.getPublic(slug, request.locale());
        String query = request.queryValue(SearchPattern.PARAMETER)
                .filter(value -> !value.isBlank())
                .orElse(null);
        Long category = categoryOf(request);
        PageRequestParams params = new PageRequestParams(request.pageNumber(), PageRequestParams.DEFAULT_SIZE);
        PageResponse<BoardPostSummary> found = posts.findPublished(request.locale(), slug, category, query, params);

        // 이름이 기본 언어로 대신 나오면 <h1>에 그 언어를 붙인다(코어가 페이지의 언어와 비교한다)
        PageBody body = PageBody.titled(board.name())
                .withTitleLang(board.nameLocale());
        if (!board.description()
                .isEmpty()) {
            body = body.withText(board.description());
        }
        for (BoardPostSummary post : found.items()) {
            body = body.withLink(detailPath(slug, post.id()), post.title());
        }
        // 자리 값(slug)이 있는 주소의 목록이다: 2쪽부터 제목에 쪽 번호를 붙인다("자유게시판 2쪽"). 화면은 usePagedTitle()
        PageMeta meta = PageMeta.titled(board.name())
                .withPaging();
        if (!board.description()
                .isEmpty()) {
            meta = meta.withDescription(board.description());
        }
        List<String> pairs = new ArrayList<>(
                List.of(BoardPublicController.BOARD_PARAMETER, slug, "page", Integer.toString(params.page())));
        if (category != null) {
            pairs.addAll(List.of(BoardPublicController.CATEGORY_PARAMETER, Long.toString(category)));
        }
        if (query != null) {
            // 검색 결과: 제목에 검색어를 넣고("'검색어' 검색 결과 - 게시판") 색인하지 않는다(링크는 따라가게 둔다).
            meta = meta.withSearch(query);
            pairs.addAll(List.of(SearchPattern.PARAMETER, query));
        }
        return PublicPage.of(meta, body)
                .withData(request.apiUrl(BoardPublicController.POSTS, pairs.toArray(String[]::new)), found)
                .withData(request.apiUrl(BoardPublicController.BOARDS + "/" + slug), board);
    }

    private PublicPage detail(PublicPageRequest request, String slug, long id) {
        // 없는 글이면 NotFoundException이고 코어가 404로 답한다.
        BoardPostDetail post = posts.getPublished(id, request.locale());
        if (!post.board()
                .slug()
                .equals(slug)) {
            // 다른 게시판의 주소로는 닿지 않는다(같은 글이 여러 주소로 색인되지 않게).
            throw new NotFoundException();
        }
        PageMeta meta = PageMeta.article(post.title(), post.publishedAt(), null)
                .withBreadcrumb(listPath(slug), post.board()
                        .name())
                .withImage(files.ogImage(Owner.of(BoardFeature.POST_TYPE, id))
                        .orElse(null));
        for (BoardPostTranslation translation : posts.findPublishedTranslations(id)) {
            meta = meta.withAlternate(Locale.forLanguageTag(translation.locale()),
                    detailPath(translation.boardSlug(), translation.id()));
        }
        return PublicPage.of(meta, PageBody.titled(post.title())
                .withDate(post.publishedAt())
                .withHtml(post.renderedHtml()))
                .withData(request.apiUrl(BoardPublicController.POSTS + "/" + id), post);
    }

    /** 쿼리 {@code category}의 분류 id. 숫자가 아니면 없는 것으로 본다. */
    private static @Nullable Long categoryOf(PublicPageRequest request) {
        String value = request.queryValue(BoardPublicController.CATEGORY_PARAMETER)
                .orElse("");
        if (value.isEmpty() || value.length() > 18 || !value.chars()
                .allMatch(character -> character >= '0' && character <= '9')) {
            return null;
        }
        return Long.parseLong(value);
    }
}
