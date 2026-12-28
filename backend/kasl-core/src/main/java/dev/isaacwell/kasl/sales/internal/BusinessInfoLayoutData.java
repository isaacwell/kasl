package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.LayoutDataProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;

/**
 * 사업자 정보를 모든 공개 페이지의 첫 HTML에 싣는다: 초기 화면을 비롯한 모든 페이지의 같은 자리에 보여야 하고(전자상거래법 제10조 ①, KWCAG 7.2.2) 화면이 뜬 뒤에 API를 더 부르지 않게
 * 한다. 적은 정보가 없으면 싣지 않고, 화면은 실린 것이 없으면 아무것도 그리지 않는다.
 */
public final class BusinessInfoLayoutData implements LayoutDataProvider {

    private final BusinessInfoPublicController controller;

    /**
     * @param controller
     *            사업자 정보의 공개 API. 첫 HTML에 같은 응답을 싣는다
     */
    public BusinessInfoLayoutData(BusinessInfoPublicController controller) {
        this.controller = controller;
    }

    @Override
    public List<InitialData> layoutData(PublicPageRequest request) {
        PublicBusinessInfoView view = controller.publicBusinessInfo();
        if (view.info() == null) {
            return List.of();
        }
        return List.of(new InitialData(request.apiUrl(BusinessInfoPublicController.PATH), view));
    }
}
