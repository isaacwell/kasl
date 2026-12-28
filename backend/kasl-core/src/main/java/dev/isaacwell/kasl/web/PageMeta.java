package dev.isaacwell.kasl.web;

import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.files.OgImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 첫 HTML의 {@code <head>}에 넣을 값. 코어가 제목·설명·og·canonical·hreflang·JSON-LD로 바꿔 넣고 모두 이스케이프한다.
 *
 * @param title
 *            페이지 제목(사이트 이름 제외). "제목 - 사이트명"은 코어가 붙인다. {@code null}이면 프론트 라우트 목록의 제목을 쓴다(고정 제목인 목록 등)
 * @param description
 *            설명. {@code null}이면 본문 HTML의 앞부분에서 만든다
 * @param image
 *            공유 이미지({@code StoredFiles.ogImage(owner)}). 없으면 {@code null}
 * @param kind
 *            페이지의 종류
 * @param publishedAt
 *            게시 시각({@code Article}의 {@code datePublished})
 * @param modifiedAt
 *            마지막으로 고친 시각
 * @param alternates
 *            같은 글의 다른 언어 버전: 언어(BCP 47) → 주소(언어 접두어 제외). 자기 언어는 넣지 않아도 된다. 자리 값이 없는 주소(목록)는 코어가 켠 언어 전부로 채운다
 * @param noindex
 *            색인에서 뺄지(검색 결과 페이지: {@code noindex, follow})
 * @param breadcrumbs
 *            첫 화면과 이 페이지 사이의 경로(예: 공지사항 목록). 첫 화면과 이 페이지는 코어가 붙인다
 * @param jsonLd
 *            더 실을 구조화된 데이터(행사의 {@code Event} 등). schema.org 어휘의 맵이고 코어가 JSON으로 써서 이스케이프한다
 * @param searchQuery
 *            검색 결과 목록이면 검색어({@link #withSearch}). 코어가 제목을 "'검색어' 검색 결과 - 목록"으로 짓는다
 * @param paged
 *            자리 값이 있는 주소의 목록인지({@link #withPaging}). 참이면 2쪽부터 제목에 쪽 번호를 붙인다(자리 값이 없는 주소는 늘 붙인다)
 */
public record PageMeta(@Nullable String title, @Nullable String description, @Nullable OgImage image, PageKind kind,
        @Nullable Instant publishedAt, @Nullable Instant modifiedAt, Map<String, String> alternates, boolean noindex,
        List<PageLink> breadcrumbs, List<Map<String, Object>> jsonLd, @Nullable String searchQuery, boolean paged) {

    /**
     * 목록과 맵을 바뀌지 않게 복사한다.
     */
    public PageMeta {
        alternates = Map.copyOf(alternates);
        breadcrumbs = List.copyOf(breadcrumbs);
        jsonLd = List.copyOf(jsonLd);
    }

    /**
     * 제목을 라우트 목록에서 쓰는 보통 페이지(고정 제목의 목록, 섞인 페이지).
     */
    public static PageMeta ofRoute() {
        return new PageMeta(null, null, null, PageKind.WEB_PAGE, null, null, Map.of(), false, List.of(), List.of(),
                null, false);
    }

    /**
     * 이 제목의 보통 페이지.
     */
    public static PageMeta titled(String title) {
        return ofRoute().withTitle(title);
    }

    /**
     * 게시물형의 글.
     *
     * @param title
     *            글의 제목
     * @param publishedAt
     *            게시 시각
     * @param modifiedAt
     *            마지막으로 고친 시각
     */
    public static PageMeta article(String title, @Nullable Instant publishedAt, @Nullable Instant modifiedAt) {
        return new PageMeta(title, null, null, PageKind.ARTICLE, publishedAt, modifiedAt, Map.of(), false, List.of(),
                List.of(), null, false);
    }

    /** 제목을 바꾼다. */
    public PageMeta withTitle(@Nullable String newTitle) {
        return new PageMeta(newTitle, description, image, kind, publishedAt, modifiedAt, alternates, noindex,
                breadcrumbs, jsonLd, searchQuery, paged);
    }

    /** 설명을 정한다. */
    public PageMeta withDescription(@Nullable String newDescription) {
        return new PageMeta(title, newDescription, image, kind, publishedAt, modifiedAt, alternates, noindex,
                breadcrumbs, jsonLd, searchQuery, paged);
    }

    /** 공유 이미지를 정한다. */
    public PageMeta withImage(@Nullable OgImage newImage) {
        return new PageMeta(title, description, newImage, kind, publishedAt, modifiedAt, alternates, noindex,
                breadcrumbs, jsonLd, searchQuery, paged);
    }

    /** 다른 언어 버전 하나를 더한다. */
    public PageMeta withAlternate(Locale locale, String path) {
        Map<String, String> added = new LinkedHashMap<>(alternates);
        added.put(locale.toLanguageTag(), path);
        return new PageMeta(title, description, image, kind, publishedAt, modifiedAt, added, noindex, breadcrumbs,
                jsonLd, searchQuery, paged);
    }

    /** 색인에서 뺀다(검색 결과 페이지). */
    public PageMeta withNoindex() {
        return new PageMeta(title, description, image, kind, publishedAt, modifiedAt, alternates, true, breadcrumbs,
                jsonLd, searchQuery, paged);
    }

    /** 경로의 한 단계를 더한다(첫 화면 다음부터 순서대로). */
    public PageMeta withBreadcrumb(String path, String name) {
        List<PageLink> added = new ArrayList<>(breadcrumbs);
        added.add(new PageLink(path, name));
        return new PageMeta(title, description, image, kind, publishedAt, modifiedAt, alternates, noindex, added,
                jsonLd, searchQuery, paged);
    }

    /**
     * 검색 결과 목록으로 표시한다: 코어가 제목을 "'검색어' 검색 결과 - 목록 제목"(2쪽부터 "'검색어' 검색 결과 2쪽 - 목록 제목")으로 짓고 색인에서
     * 뺀다({@code noindex, follow}). 검색어는 공백을 정리하고 {@value SearchPattern#TITLE_LENGTH}자에서 자른다. 화면의 제목은
     * {@code useSearchTitle}이 같은 규칙으로 짓는다.
     *
     * @param query
     *            요청의 검색어(쿼리 {@code q}). 공백뿐이면 검색이 아닌 것으로 본다
     */
    public PageMeta withSearch(@Nullable String query) {
        if (SearchPattern.normalize(query)
                .isEmpty()) {
            return this;
        }
        return new PageMeta(title, description, image, kind, publishedAt, modifiedAt, alternates, true, breadcrumbs,
                jsonLd, query, paged);
    }

    /**
     * 자리 값이 있는 주소(예: {@code /boards/:slug})의 목록으로 표시한다: 코어가 2쪽부터 제목에 쪽 번호를 붙인다("자유게시판 2쪽 - 사이트명",
     * {@code kasl.web.title.page}). 자리 값이 없는 주소(예: {@code /notices})는 부르지 않아도 붙는다. 자리 값이 있는 주소는 상세 화면과 가를 수 없어 목록이 알린다.
     * 화면의 제목은 {@code usePagedTitle}이 같은 규칙으로 짓는다. 검색 결과({@link #withSearch})는 이것 없이도 쪽 번호를 붙인다.
     */
    public PageMeta withPaging() {
        return new PageMeta(title, description, image, kind, publishedAt, modifiedAt, alternates, noindex, breadcrumbs,
                jsonLd, searchQuery, true);
    }

    /** 구조화된 데이터 하나를 더한다. */
    public PageMeta withJsonLd(Map<String, Object> object) {
        List<Map<String, Object>> added = new ArrayList<>(jsonLd);
        added.add(object);
        return new PageMeta(title, description, image, kind, publishedAt, modifiedAt, alternates, noindex,
                breadcrumbs, added, searchQuery, paged);
    }
}
