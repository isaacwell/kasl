package dev.isaacwell.kasl.test.archfixture.alpha;

import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.web.PageBody;
import java.util.List;

/** 정화하지 않은 글자를 출력본으로 표시해 첫 HTML과 응답에 넣는 잘못된 코드. */
public class WrapsRawHtml {

    public PageBody firstHtml(String html) {
        return PageBody.titled("제목")
                .withHtml(RenderedHtml.ofSanitized(html));
    }

    /** 부르지 않고 메서드 참조로 넘기는 우회로. */
    public List<RenderedHtml> response(List<String> bodies) {
        return bodies.stream()
                .map(RenderedHtml::ofSanitized)
                .toList();
    }
}
