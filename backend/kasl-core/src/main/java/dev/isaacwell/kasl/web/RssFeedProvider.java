package dev.isaacwell.kasl.web;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 게시물형 기능이 켜서 쓰는 RSS 피드 ({@code docs/recipes/post.md} "RSS"). 피드를 내려는 기능만 이 빈을 하나 둔다.
 *
 * <pre>
 * &#64;Component
 * class NoticeFeed implements RssFeedProvider {
 *
 *     public String listPattern() {
 *         return "/notices"; // 피드 주소는 /notices/rss.xml, 다른 언어는 /en/notices/rss.xml
 *     }
 *
 *     public String title(RssFeedRequest request) {
 *         return messages.getMessage("site.notice.title", null, request.locale());
 *     }
 *
 *     public List&lt;RssItem&gt; items(RssFeedRequest request, int limit) {
 *         return service.findPublishedForFeed(request.locale(), limit); // 공개 API와 같은 공개 규칙
 *     }
 * }
 * </pre>
 *
 * <ul>
 * <li><b>주소</b>: 목록 화면 주소 뒤에 {@value #FEED_FILE}를 붙인다(언어 접두어 포함). 목록 주소가 그 언어의 라우트로 제공되지 않으면 피드도 404다.
 * <li><b>공개 글만</b>: 공개 API와 같은 서비스 메소드(또는 같은 공개 규칙)로 고른다. 임시·예약·숨김·휴지통 글과 다른 언어의 글은 넣지 않는다. 계약 테스트가 본다.
 * <li><b>요약만</b>: 본문 전체를 싣지 않는다. 기능의 요약 필드나 {@link RssItem#summaryOf}(본문 앞부분의 평문)를 쓴다.
 * <li><b>응답</b>: 코어가 RSS 2.0 XML로 만들고 {@code application/rss+xml}, {@code Cache-Control: no-cache}와 ETag로 낸다(글을 숨기면 다음
 * 요청부터 빠진다). 목록·상세 등 {@link #listPattern()} 아래의 공개 화면 첫 HTML에는
 * {@code <link rel="alternate" type="application/rss+xml">}을 넣는다.
 * </ul>
 */
public interface RssFeedProvider {

    /** 피드 주소의 끝(목록 주소 뒤에 붙인다). */
    String FEED_FILE = "/rss.xml";

    /** 피드에 싣는 글의 기본 수. */
    int DEFAULT_ITEMS = 20;

    /**
     * 피드를 내는 목록 화면의 주소 패턴(언어 접두어 제외, 프론트 라우트의 {@code path}와 같은 글자). 예: {@code /notices}, {@code /boards/:slug}. 이 패턴과 그
     * 아래 주소({@code /notices/:id} 등)의 첫 HTML에 피드 링크가 들어간다.
     */
    String listPattern();

    /**
     * 피드의 이름(목록 화면의 제목). 코어가 뒤에 사이트 이름을 붙여 채널 제목을 짓고, 공개 화면의 피드 링크 이름에도 쓴다. 페이지마다 불리므로 DB를 읽지 않는 값이 좋다.
     */
    String title(RssFeedRequest request);

    /**
     * 채널 설명. 없으면 제목을 쓴다.
     */
    default @Nullable String description(RssFeedRequest request) {
        return null;
    }

    /**
     * 그 언어의 최근 공개 글(최근 공개순). 없는 묶음(예: 없는 게시판)이면 {@code NotFoundException}을 던진다(404).
     *
     * @param limit
     *            최대 수({@link #maxItems()})
     */
    List<RssItem> items(RssFeedRequest request, int limit);

    /**
     * 피드에 싣는 글의 수. 기본 {@value #DEFAULT_ITEMS}.
     */
    default int maxItems() {
        return DEFAULT_ITEMS;
    }
}
