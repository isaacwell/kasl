package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiProperties;
import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.LayoutDataProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;

/**
 * 방문자 AI의 상태를 모든 공개 페이지의 첫 HTML에 싣는다. 레이아웃에 둔 방문자 AI 버튼이 화면이 뜬 뒤에 {@code GET /api/public/ai/status}를 부르지 않아도 된다.
 *
 * <p>
 * <b>사이트가 방문자 AI를 켠 경우에만</b>({@code kasl.ai.enabled}와 {@code kasl.ai.visitor-assistant.enabled}) 싣는다. 끄기 스위치로 멈춘 동안에도
 * 싣는다({@code available: false}). 켜지 않은 사이트의 첫 HTML에는 아무것도 없고, 화면은 초기 데이터가 없으면 상태를 묻지 않고 버튼도 그리지 않는다.
 */
public final class AiVisitorLayoutData implements LayoutDataProvider {

    private final AiVisitorController controller;

    private final AiProperties properties;

    public AiVisitorLayoutData(AiVisitorController controller, AiProperties properties) {
        this.controller = controller;
        this.properties = properties;
    }

    @Override
    public List<InitialData> layoutData(PublicPageRequest request) {
        if (!properties.enabled() || !properties.visitorAssistant()
                .enabled()) {
            return List.of();
        }
        return List.of(new InitialData(request.apiUrl(AiVisitorController.STATUS), controller.statusFor(request
                .locale())));
    }
}
