package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;
import java.util.Optional;

/**
 * 정기 결제를 제공하지 않는 사이트에서 정기 결제 화면의 주소를 404로 응답한다. 프론트의 라우트는 사이트의 설정과 관계없이 같아서, 주소를 등록하지 않으면 제공자가 없는 라우트로 보아 앱이 시작하지 않는다.
 */
public final class SubscriptionPages implements PublicPageProvider {

    private static final String LIST = CommerceFeature.PAGES + "/subscriptions";

    private static final String DETAIL = LIST + "/:id";

    /** 정기 결제의 구매자 화면. */
    public static final List<String> PATTERNS = List.of(LIST, DETAIL, DETAIL + "/cancel", DETAIL + "/price-change");

    @Override
    public List<String> patterns() {
        return PATTERNS;
    }

    @Override
    public boolean routeRequired() {
        return false;
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        return Optional.empty();
    }
}
