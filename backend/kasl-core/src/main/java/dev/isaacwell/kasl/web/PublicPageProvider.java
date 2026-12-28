package dev.isaacwell.kasl.web;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 기능이 자기 공개 주소의 첫 HTML에 넣을 <b>데이터</b>를 내놓는 자리 ({@code docs/recipes/README.md} "공개 화면의 첫 HTML").
 *
 * <p>
 * 기능마다 빈 하나를 둔다. 마크업은 쓰지 않는다: 제목·설명·본문·초기 데이터를 값으로 넘기면 코어의 첫 HTML 템플릿 하나가 이스케이프해서 채운다. 사이트 코드가 HTML 문자열을 직접 만들지 않으므로
 * 이스케이프를 빠뜨리는 실수가 기능마다 반복되지 않는다.
 *
 * <pre>
 * &#64;Component
 * class NoticePublicPages implements PublicPageProvider {
 *
 *     public List&lt;String&gt; patterns() {
 *         return List.of("/notices", "/notices/:id");
 *     }
 *
 *     public Optional&lt;PublicPage&gt; page(PublicPageRequest request) { … }
 * }
 * </pre>
 *
 * <p>
 * <b>공개 API와 같은 서비스 메소드</b>를 부른다. 비공개·휴지통 글은 서비스가 이미 걸러 주므로 "없음"이 되고, 코어가 404 상태 코드로 답한다. 로그인 여부에 따라 다른 값을 내지 않는다(첫
 * HTML은 모든 방문자에게 같다).
 */
public interface PublicPageProvider {

    /**
     * 이 제공자가 맡는 주소 패턴. 언어 접두어를 뺀 값이고 프론트 라우트의 {@code path}와 같은 글자여야 한다(예: {@code /notices}, {@code /notices/:id}). 프론트
     * 빌드의 라우트 목록과 비교해 {@code render: "server"} 라우트에 제공자가 없거나 라우트에 없는 패턴이 있으면 앱이 시작하지 않는다.
     */
    List<String> patterns();

    /**
     * 이 제공자의 주소가 프론트의 라우트 목록에 꼭 있어야 하는지. 기본은 그렇다: 사이트의 기능은 화면과 제공자를 함께 만들기 때문에 한쪽만 있으면 실수다.
     *
     * <p>
     * 코어나 선택 모듈이 내놓는 주소({@code /privacy})는 {@code false}로 둔다. 사이트의 프론트가 그 라우트를 아직 두지 않았어도 앱이 시작하고, 그때 이 제공자는 쓰이지
     * 않는다(주소는 404, sitemap에도 없다). 패턴의 일부만 라우트 목록에 있으면 실수로 보고 시작을 막는다.
     */
    default boolean routeRequired() {
        return true;
    }

    /**
     * 그 주소의 페이지. 없는 글, 공개가 아닌 글, 다른 언어의 글이면 빈 값을 돌려준다(404).
     */
    Optional<PublicPage> page(PublicPageRequest request);

    /**
     * sitemap에 넣을 이 기능의 주소(그 언어의 공개 글). 기본은 없음이다.
     *
     * @param locale
     *            언어. 켠 언어마다 한 번씩 부른다
     */
    default List<SitemapEntry> sitemapEntries(Locale locale) {
        return List.of();
    }
}
