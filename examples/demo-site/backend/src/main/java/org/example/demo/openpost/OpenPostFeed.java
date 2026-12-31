package org.example.demo.openpost;

import dev.isaacwell.kasl.web.RssFeedProvider;
import dev.isaacwell.kasl.web.RssFeedRequest;
import dev.isaacwell.kasl.web.RssItem;
import java.util.List;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * 회원 이야기의 RSS({@code /open-posts/rss.xml}). 내용까지 공개된 글만 넣는다: 숨긴 글은 다음 요청부터 제외된다. 작성자의 닉네임은 넣지 않는다: 구독한 쪽에 저장된 닉네임은 회원이
 * 탈퇴해도 삭제할 수 없다.
 */
@Component
class OpenPostFeed implements RssFeedProvider {

    private final OpenPostService service;

    private final MessageSource messages;

    OpenPostFeed(OpenPostService service, MessageSource messages) {
        this.service = service;
        this.messages = messages;
    }

    @Override
    public String listPattern() {
        return OpenPostFeature.PAGE;
    }

    @Override
    public String title(RssFeedRequest request) {
        String title = messages.getMessage("site.open-post.title", null, "site.open-post.title", request.locale());
        return title == null ? "" : title;
    }

    @Override
    public List<RssItem> items(RssFeedRequest request, int limit) {
        return service.feed(limit);
    }
}
