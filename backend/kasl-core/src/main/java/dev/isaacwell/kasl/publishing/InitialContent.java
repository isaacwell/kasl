package dev.isaacwell.kasl.publishing;

import dev.isaacwell.kasl.files.SavedBody;
import java.util.List;
import java.util.Locale;

/**
 * 단일 페이지형 기능의 처음 내용({@code docs/recipes/page.md} "처음 내용 등록하기"). 배포한 직후 메뉴의 페이지가 404가 되지 않게, 아직 저장한 적이 없는 언어판에만 내용을
 * 저장한다. 사이트가 빈으로 등록하고 코어가 앱을 시작할 때 실행한다.
 *
 * <pre>
 * &#64;Component
 * class GuideInitialContent implements InitialContent {
 *
 *     public String type() {
 *         return GuideFeature.TYPE;
 *     }
 *
 *     public List&lt;Page&gt; pages() {
 *         return List.of(new Page(Locale.KOREAN, "이용 안내", "&lt;p&gt;준비 중입니다.&lt;/p&gt;"));
 *     }
 *
 *     public boolean exists(Locale locale) {
 *         return repository.findByLocale(locale.toLanguageTag())
 *                 .isPresent();
 *     }
 *
 *     public long create(Page page, SavedBody body) {
 *         Guide guide = new Guide(page.locale(), page.title());
 *         guide.changeBody(body.html(), body.sanitizerVersion());
 *         return repository.save(guide)
 *                 .getId();
 *     }
 * }
 * </pre>
 *
 * <p>
 * 코어가 하는 일:
 * <ul>
 * <li><b>이미 저장한 내용은 변경하지 않는다.</b> {@link #exists}가 {@code true}인 언어판은 {@link #create}를 호출하지 않는다. 코드의 처음 내용을 나중에 수정해도 이미
 * 저장된 사이트에는 반영되지 않는다.
 * <li>관리자가 저장하는 본문과 같은 규칙으로 HTML을 정화한다. 저장할 수 없는 문제가 있거나 이미지가 있으면 앱이 시작하지 않는다.
 * <li>언어판마다 한 트랜잭션으로 저장하고, 앱이 여럿이면 하나만 저장하게 한다.
 * <li>감사 로그에 "처음 내용 등록"을 남긴다. 행위자는 관리자가 아니라 시스템이다.
 * </ul>
 *
 * <p>
 * 저장하면 바로 공개된다. 확정되지 않은 사실(주소, 연락처, 대표자 이름)은 넣지 않는다.
 */
public interface InitialContent {

    /**
     * 콘텐츠 종류({@link ContentType#type()}). 등록한 종류여야 한다.
     */
    String type();

    /**
     * 언어판마다의 처음 내용. 언어판은 사이트가 사용하는 언어여야 하고 한 번씩만 넣는다.
     */
    List<Page> pages();

    /**
     * 그 언어판을 이미 저장했는지. {@link #create}와 같은 트랜잭션에서 호출한다.
     */
    boolean exists(Locale locale);

    /**
     * 그 언어판을 새로 저장한다. {@link #exists}가 {@code false}일 때만 호출한다. 감사 로그는 코어가 남기므로 따로 남기지 않는다.
     *
     * @param page
     *            {@link #pages()}의 하나
     * @param body
     *            정화한 본문. {@code page}의 HTML이 아니라 이 값을 저장한다
     * @return 저장한 글의 id
     */
    long create(Page page, SavedBody body);

    /**
     * 언어판 하나의 처음 내용.
     *
     * @param locale
     *            언어판
     * @param title
     *            제목. 비워 둘 수 없다
     * @param html
     *            본문의 HTML. 본문이 없는 기능이면 빈 문자열이다. 이미지는 넣을 수 없다
     */
    record Page(Locale locale, String title, String html) {

        /**
         * 제목이 있는지 확인한다.
         */
        public Page {
            if (title.isBlank()) {
                throw new IllegalArgumentException("처음 내용의 제목이 비어 있습니다: " + locale.toLanguageTag());
            }
        }
    }
}
