package dev.isaacwell.kasl.popupzone.internal;

import dev.isaacwell.kasl.popupzone.PopupZone;
import dev.isaacwell.kasl.popupzone.PopupZonePlacement;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;
import java.util.Optional;

/**
 * 사이트가 첫 화면({@code /})의 제공자를 두지 않았을 때의 첫 HTML: 본문은 프리렌더한 파일 그대로 두고, 본문 영역 팝업존의 공지를 초기 데이터로 넘긴다. 프론트의 기본 첫 화면이 그 자리를
 * 그리므로, 공지를 나중에 불러와 환영 글이 공지로 바뀌는 일이 없다.
 *
 * <p>
 * 빈으로 등록하지 않는다: 사이트의 제공자와 주소가 겹치면 앱이 시작하지 않기 때문이다. 첫 HTML을 내는 곳이 {@code /}의 제공자가 없을 때만 쓴다.
 */
public class DefaultHomePublicPages implements PublicPageProvider {

    /** 첫 화면의 주소. */
    public static final String PATH = "/";

    private static final PopupZonePlacement PLACEMENT = PopupZonePlacement.CONTENT;

    private final PopupZone popupZone;

    /**
     * @param popupZone
     *            팝업존 서비스
     */
    public DefaultHomePublicPages(PopupZone popupZone) {
        this.popupZone = popupZone;
    }

    @Override
    public List<String> patterns() {
        return List.of(PATH);
    }

    @Override
    public boolean routeRequired() {
        return false;
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        // 본문 영역에 팝업존을 두지 않는 사이트다. 고정 페이지라 빈 값이면 프리렌더한 파일만 나간다.
        if (!popupZone.placements()
                .contains(PLACEMENT)) {
            return Optional.empty();
        }
        return Optional.of(PublicPage.dataOnly()
                .withData(request.apiUrl(PopupZone.PUBLIC_API, "placement", PLACEMENT.name()),
                        popupZone.active(request.locale(), PLACEMENT)));
    }
}
