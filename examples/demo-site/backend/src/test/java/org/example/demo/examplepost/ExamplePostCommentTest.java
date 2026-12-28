package org.example.demo.examplepost;

import dev.isaacwell.kasl.test.CommentTargetContractTest;
import dev.isaacwell.kasl.test.ContentSample;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.LinkedHashMap;
import java.util.Map;
import org.example.demo.DemoApplication;

/**
 * 견본 게시물의 댓글. 표준 동작(공개 글만 받음, 휴지통·복구, 영구 삭제하면 댓글도 지움, 종류 이름)은 계약 테스트가 검사한다.
 */
@KaslIntegrationTest(classes = DemoApplication.class)
class ExamplePostCommentTest extends CommentTargetContractTest {

    @Override
    protected String contentType() {
        return ExamplePostFeature.TYPE;
    }

    @Override
    protected String adminPath() {
        return ExamplePostAdminController.BASE;
    }

    @Override
    protected Map<String, Object> request(ContentSample sample) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("title", sample.title());
        request.put("body", sample.body());
        request.put("locale", sample.locale());
        // 행사 날짜와 장소: 이 기능의 필수 필드
        request.put("startsOn", "2026-04-08");
        request.put("venue", "대강당");
        return request;
    }
}
