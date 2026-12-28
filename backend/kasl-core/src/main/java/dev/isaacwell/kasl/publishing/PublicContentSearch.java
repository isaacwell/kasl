package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.html.BodyText;
import dev.isaacwell.kasl.publishing.internal.ContentTables;
import dev.isaacwell.kasl.publishing.internal.ContentTables.PublishedRow;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 공개된 콘텐츠의 키워드 검색(방문자 AI의 지식). 등록된 콘텐츠 종류({@link ContentType}) 가운데 <b>공개 검색을 켠 종류</b>
 * ({@link ContentType.VisibilityStep#publicContentWithSearch()})의 글에서 <b>공개(PUBLISHED)이고 그 언어이며 휴지통에 없는 글만</b> 찾는다. 공개
 * API와 같은 기준이다.
 *
 * <p>
 * 켜지 않은 종류는 찾지 않는다. 공개 상태만으로는 "누구나 볼 수 있는 글"인지 알 수 없는 종류(회원만 보는 콘텐츠 등)가 섞여 나가지 않게 하기 위해서다.
 *
 * <p>
 * 본문은 저장본의 글자({@link BodyText})로 비교하고, 결과에는 그 글자의 짧은 발췌를 싣는다.
 */
@ModuleApi
public class PublicContentSearch {

    /** 발췌의 최대 글자 수. */
    public static final int MAX_EXCERPT = 400;

    private final ContentTypes types;

    private final ContentTables tables;

    /** 만든다. */
    public PublicContentSearch(ContentTypes types, ContentTables tables) {
        this.types = types;
        this.tables = tables;
    }

    /**
     * 검색 결과 하나.
     *
     * @param type
     *            콘텐츠 종류
     * @param id
     *            글의 id
     * @param title
     *            제목
     * @param excerpt
     *            본문의 앞부분(태그 없는 글)
     */
    public record Hit(String type, long id, String title, String excerpt) {
    }

    /**
     * 찾는다. 검색어가 비었으면 빈 목록이다.
     *
     * @param limit
     *            종류마다 가져올 최대 수
     */
    public List<Hit> search(Locale locale, String query, int limit) {
        String pattern = SearchPattern.contains(query)
                .orElse(null);
        List<Hit> hits = new ArrayList<>();
        if (pattern == null) {
            return hits;
        }
        for (ContentType<?> type : types.all()) {
            if (!type.publicSearch() || !type.publishable()) {
                continue;
            }
            for (PublishedRow row : tables.searchPublished(type, locale.toLanguageTag(), pattern, limit)) {
                if (type.openToPublic(row.id())) {
                    hits.add(new Hit(type.type(), row.id(), row.title(), excerpt(row.bodyHtml())));
                }
            }
        }
        return hits;
    }

    static String excerpt(String html) {
        String text = BodyText.of(html)
                .strip();
        return text.length() <= MAX_EXCERPT ? text : text.substring(0, MAX_EXCERPT) + "…";
    }
}
