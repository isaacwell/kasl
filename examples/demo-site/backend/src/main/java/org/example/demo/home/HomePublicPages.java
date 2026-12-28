package org.example.demo.home;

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
 * 첫 화면의 첫 HTML: 본문은 프리렌더한 파일 그대로 두고, 본문 영역 팝업존({@code <PopupZone placement="content">})의 공지를 초기 데이터로 넘긴다. 화면이 뜬 뒤에 공지를
 * 불러와 자리가 밀리는 일이 없다.
 *
 * <p>
 * 초기 데이터의 주소는 화면이 부르는 공개 API 주소({@code /api/public/popup-zone?placement=CONTENT})와 같아야 한다. 값은 그 API와 같은 서비스 메소드에서 얻는다.
 * 프론트의 가짜 서버({@code frontend/e2e/fake-providers.ts}의 {@code home})가 같은 모양을 흉내 낸다.
 */
@Component
class HomePublicPages implements PublicPageProvider {

    /** 첫 화면의 주소. */
    static final String PATH = "/";

    /** 첫 화면의 팝업존 위치. 프론트의 {@code HomePage}가 같은 값을 쓴다. */
    static final PopupZonePlacement PLACEMENT = PopupZonePlacement.CONTENT;

    private final PopupZone popupZone;

    HomePublicPages(PopupZone popupZone) {
        this.popupZone = popupZone;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        return Optional.of(PublicPage.dataOnly()
                .withData(request.apiUrl(PopupZone.PUBLIC_API, "placement", PLACEMENT.name()),
                        popupZone.active(request.locale(), PLACEMENT)));
    }

    @Override
    public List<SitemapEntry> sitemapEntries(Locale locale) {
        return List.of(SitemapEntry.of(PATH, null));
    }
}
