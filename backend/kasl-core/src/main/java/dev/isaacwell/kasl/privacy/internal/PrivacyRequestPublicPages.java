package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;
import java.util.Optional;

/**
 * 방문자의 개인정보 요구 화면({@code /privacy-request})의 첫 HTML: 본문은 프리렌더한 파일 그대로 두고, 화면이 쓰는 값(답할 기한 일수, 기록의 보관 해 수)을 초기 데이터로 넘긴다.
 * 화면이 뜬 뒤에 값을 받아 오면 폼이 늦게 나타나 아래 내용이 밀린다.
 *
 * <p>
 * 빈으로 등록하지 않는다. 산출물이 없는 개발 환경에서는 등록한 제공자의 주소가 모두 데이터 페이지가 되는데, 이 주소는 본문이 없는 고정 페이지이기 때문이다. 첫 HTML을 내는 곳이 직접 쓴다.
 */
public class PrivacyRequestPublicPages implements PublicPageProvider {

    /** 화면의 주소. 프론트의 {@code PRIVACY_REQUEST_PATH}와 같다. */
    public static final String PATH = "/privacy-request";

    private final PrivacyRequestPublicController controller;

    /**
     * @param controller
     *            화면이 값을 부르는 공개 API. 첫 HTML에 같은 응답을 싣는다
     */
    public PrivacyRequestPublicPages(PrivacyRequestPublicController controller) {
        this.controller = controller;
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
        return Optional.of(PublicPage.dataOnly()
                .withData(request.apiUrl(PrivacyRequestPublicController.PROFILE), controller.profile()));
    }
}
