package dev.isaacwell.kasl.accessibility.internal;

import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.LayoutDataProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;

/**
 * 인증마크를 기본 언어의 모든 공개 페이지의 첫 HTML에 싣는다. 푸터의 마크는 모든 페이지에서 같은 자리에 있어야 하고(KWCAG 7.2.2), 첫 HTML에 실으면 화면이 뜬 뒤에 API를 더 부르지 않아도
 * 된다. 첫 HTML은 {@code no-cache}로 나가므로 만료일이 지나면 다음 요청부터 빠진다. 정보는 {@code AccessibilityMarks}가 짧게 캐시한다.
 *
 * <p>
 * 보일 마크가 없으면 싣지 않는다. 화면은 실린 것이 없으면 마크가 없는 것으로 보고 API를 부르지 않는다.
 */
public final class AccessibilityMarkLayoutData implements LayoutDataProvider {

    private final AccessibilityMarkPublicController controller;

    /**
     * @param controller
     *            인증마크의 공개 API. 첫 HTML에 같은 응답을 싣는다
     */
    public AccessibilityMarkLayoutData(AccessibilityMarkPublicController controller) {
        this.controller = controller;
    }

    @Override
    public List<InitialData> layoutData(PublicPageRequest request) {
        AccessibilityMarkView view = controller.accessibilityMark(request.locale());
        if (view.mark() == null) {
            return List.of();
        }
        return List.of(new InitialData(request.apiUrl(AccessibilityMarkPublicController.PATH), view));
    }
}
