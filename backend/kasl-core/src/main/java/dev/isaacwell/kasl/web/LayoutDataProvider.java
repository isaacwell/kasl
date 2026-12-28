package dev.isaacwell.kasl.web;

import java.util.List;

/**
 * <b>모든 공개 페이지</b>의 첫 HTML에 함께 싣는 초기 데이터를 내놓는 자리. 레이아웃(머리말, 꼬리말, 떠 있는 버튼)이 쓰는 공개 API의 응답을 실어, 화면이 뜬 뒤에 그 API를 다시 부르지 않게
 * 한다.
 *
 * <p>
 * {@link PublicPageProvider}는 주소 하나의 데이터를 내놓고, 이 자리는 주소와 관계없이 같은 데이터를 내놓는다. 코어가 라우트 목록의 모든 공개 주소와 404 HTML 템플릿에 넣는다(관리자
 * 화면에는 넣지 않는다).
 *
 * <ul>
 * <li>페이지마다 불리므로 DB를 읽지 않거나 캐시한 값으로 끝낸다.
 * <li>공개 API의 응답과 <b>같은 객체</b>만 싣는다. 방문자에 따라 달라지는 값을 넣지 않는다(첫 HTML은 모든 방문자에게 같다).
 * <li>주소는 {@link PublicPageRequest#apiUrl}로 만든다(언어가 붙는다). 404 HTML 템플릿에서는 패턴이 빈 글자이고 자리 값과 쿼리가 없다.
 * <li>내놓을 것이 없으면(기능을 켜지 않은 사이트) 빈 목록을 돌려준다. 화면은 초기 데이터가 없으면 그 기능이 없는 것으로 보고 API를 부르지 않게 만든다.
 * </ul>
 */
public interface LayoutDataProvider {

    /**
     * 이 요청의 첫 HTML에 실을 초기 데이터.
     *
     * @param request
     *            첫 HTML을 만들 주소(언어를 읽는다)
     */
    List<InitialData> layoutData(PublicPageRequest request);
}
