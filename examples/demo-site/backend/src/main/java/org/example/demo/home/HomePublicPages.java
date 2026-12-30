package org.example.demo.home;

import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.board.BoardPosts;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.popupzone.PopupZone;
import dev.isaacwell.kasl.popupzone.PopupZonePlacement;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import dev.isaacwell.kasl.web.SitemapEntry;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 첫 화면의 첫 HTML: 본문은 프리렌더한 파일 그대로 두고, 본문 영역 팝업존({@code <PopupZone placement="content">})의 공지와 공지사항 게시판의 최근 글을 초기 데이터로
 * 넘긴다. 화면이 뜬 뒤에 불러와 자리가 밀리는 일이 없다.
 *
 * <p>
 * 초기 데이터의 주소는 화면이 부르는 공개 API 주소({@code /api/public/popup-zone?placement=CONTENT})와 같아야 한다. 값은 그 API와 같은 서비스 메소드에서 얻는다.
 * 선택 모듈의 주소는 글자로 적지 않고 모듈의 상수({@link BoardFeature#postsApiPath})로 만든다. 프론트의 가짜
 * 서버({@code frontend/e2e/fake-providers.ts}의 {@code home})가 같은 모양을 흉내 낸다.
 */
@Component
class HomePublicPages implements PublicPageProvider {

    /** 첫 화면의 주소. */
    static final String PATH = "/";

    /** 첫 화면의 팝업존 위치. 프론트의 {@code HomePage}가 같은 값을 사용한다. */
    static final PopupZonePlacement PLACEMENT = PopupZonePlacement.CONTENT;

    /** 최근 글을 보일 게시판. 프론트의 {@code HomePage}가 같은 값을 사용한다. */
    static final String NOTICE_BOARD = "notice";

    /** 최근 글의 수. 프론트의 {@code HomePage}가 같은 값을 사용한다. */
    static final PageRequestParams NOTICES = new PageRequestParams(1, 5);

    private final PopupZone popupZone;

    private final BoardPosts boardPosts;

    HomePublicPages(PopupZone popupZone, BoardPosts boardPosts) {
        this.popupZone = popupZone;
        this.boardPosts = boardPosts;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        // 공지와, 공지가 있다는 표시(html의 data-kasl-page-flags)를 함께 넣는다
        return Optional.of(popupZone.addTo(PublicPage.dataOnly(), request, PLACEMENT)
                .withData(
                        request.apiUrl(BoardFeature.postsApiPath(NOTICE_BOARD), "page",
                                Integer.toString(NOTICES.page()),
                                "size", Integer.toString(NOTICES.size())),
                        boardPosts.findPublished(NOTICE_BOARD, request.locale(), NOTICES)));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        return List.of(SitemapEntry.of(PATH, null));
    }
}
