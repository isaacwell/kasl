package org.example.demo.examplepost;

import dev.isaacwell.kasl.web.RssFeedProvider;
import dev.isaacwell.kasl.web.RssFeedRequest;
import dev.isaacwell.kasl.web.RssItem;
import java.util.List;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * 견본 게시물의 RSS 피드 ({@code docs/recipes/post.md} "RSS"): {@code /example-posts/rss.xml}(다른 언어는
 * {@code /en/example-posts/rss.xml}).
 *
 * <p>
 * 공개 목록과 같은 공개 규칙(공개 상태, 그 언어, 휴지통 밖)으로 최근 글을 고르고, 행사 날짜와 장소 뒤에 본문 대신 앞부분의 평문 요약을 싣는다. XML, 캐시, 공개 화면의 피드 링크는 코어가 맡는다.
 */
@Component
class ExamplePostFeed implements RssFeedProvider {

    private final ExamplePostService service;

    private final MessageSource messages;

    ExamplePostFeed(ExamplePostService service, MessageSource messages) {
        this.service = service;
        this.messages = messages;
    }

    @Override
    public String listPattern() {
        return ExamplePostPublicPages.LIST_PATH;
    }

    @Override
    public String title(RssFeedRequest request) {
        String title = messages.getMessage("site.example-post.title", null, "site.example-post.title",
                request.locale());
        return title == null ? "" : title;
    }

    @Override
    public List<RssItem> items(RssFeedRequest request, int limit) {
        return service.findPublishedForFeed(request.locale(), limit);
    }
}
