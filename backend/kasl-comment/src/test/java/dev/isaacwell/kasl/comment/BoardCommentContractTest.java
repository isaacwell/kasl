package dev.isaacwell.kasl.comment;

import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
import dev.isaacwell.kasl.test.CommentTargetContractTest;
import dev.isaacwell.kasl.test.ContentSample;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 기본 게시판 글의 댓글 연결(댓글 모듈이 스스로 등록하는 {@code board-post} 대상)이 댓글 계약을 지키는지 본다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class)
class BoardCommentContractTest extends CommentTargetContractTest {

    @Override
    protected String contentType() {
        return BoardFeature.POST_TYPE;
    }

    @Override
    protected String menu() {
        return BoardFeature.MENU;
    }

    @Override
    protected String adminPath() {
        return "/api/admin/board-posts";
    }

    @Override
    protected Map<String, Object> request(ContentSample sample) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("boardId", CommentFixtures.board("contract"));
        request.put("title", sample.title());
        request.put("body", sample.body());
        request.put("locale", sample.locale());
        return request;
    }
}
