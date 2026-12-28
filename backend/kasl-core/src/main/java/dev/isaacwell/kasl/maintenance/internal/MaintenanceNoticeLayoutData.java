package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.LayoutDataProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;

/**
 * 시스템 점검 예정 안내를 모든 공개 페이지의 첫 HTML에 싣는다. 안내는 처음부터 배치 안에 있어야 한다(화면이 뜬 뒤에 끼어들지 않는다): 화면은 이 초기 데이터로 머리글 아래 안내 자리를 처음부터 그린다.
 * 첫 HTML은 {@code no-cache}로 나가므로(매 요청 서버에 묻는다) 안내 기간의 시작과 끝이 다음 요청에 바로 반영된다. 일정은 {@code MaintenanceSchedules}가 짧게 캐시한다.
 *
 * <p>
 * 안내 기간이 아니면 싣지 않는다. 화면은 실린 것이 없으면 안내가 없는 것으로 보고 API를 부르지 않는다(대부분의 페이지가 초기 데이터 없이 나간다).
 */
public final class MaintenanceNoticeLayoutData implements LayoutDataProvider {

    private final MaintenanceNoticeController controller;

    /** 만든다. */
    public MaintenanceNoticeLayoutData(MaintenanceNoticeController controller) {
        this.controller = controller;
    }

    @Override
    public List<InitialData> layoutData(PublicPageRequest request) {
        MaintenanceNoticeView view = controller.maintenanceNotice(request.locale());
        if (view.notice() == null) {
            return List.of();
        }
        return List.of(new InitialData(request.apiUrl(MaintenanceNoticeController.PATH), view));
    }
}
