package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.web.PageBody;
import dev.isaacwell.kasl.web.PageMeta;
import dev.isaacwell.kasl.web.PublicPage;
import dev.isaacwell.kasl.web.PublicPageProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;
import java.util.Optional;
import org.springframework.context.MessageSource;

/**
 * 메일의 링크로 여는 의견 제출 화면의 첫 HTML. 일회용 값은 주소의 조각에 있어 서버가 모르므로 누구에게나 같은 안내만 표시한다: 대상의 제목, 내용, 조치의 사유는 없다. 색인하지 않고 사이트맵에 넣지
 * 않는다. 문의처로 의견을 받는 동안에는 없는 주소다.
 */
public class ReportObjectionPages implements PublicPageProvider {

    private static final String KEY = "kasl.report.objection.public.";

    private final String path;

    private final ReportObjections objections;

    private final MessageSource messages;

    /**
     * @param path
     *            화면의 경로
     * @param objections
     *            의견을 받는지
     * @param messages
     *            문구 사전
     */
    public ReportObjectionPages(String path, ReportObjections objections, MessageSource messages) {
        this.path = path;
        this.objections = objections;
        this.messages = messages;
    }

    @Override
    public List<String> patterns() {
        return List.of(path);
    }

    @Override
    public Optional<PublicPage> page(PublicPageRequest request) {
        if (!objections.enabled()) {
            return Optional.empty();
        }
        String title = messages.getMessage(KEY + "title", null, request.locale());
        return Optional.of(PublicPage.of(PageMeta.titled(title)
                .withNoindex(),
                PageBody.titled(title)
                        .withText(messages.getMessage(KEY + "intro", null, request.locale()))));
    }
}
