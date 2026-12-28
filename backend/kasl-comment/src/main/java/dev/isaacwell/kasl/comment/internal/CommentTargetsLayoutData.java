package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.web.InitialData;
import dev.isaacwell.kasl.web.LayoutDataProvider;
import dev.isaacwell.kasl.web.PublicPageRequest;
import java.util.List;

/**
 * 댓글 대상의 공개 범위({@code GET /api/public/comments/targets})를 모든 공개 페이지의 첫 HTML에 싣는다. 댓글 화면이 공개 API와 회원 영역 가운데 어디를 부를지 화면이
 * 뜬 뒤에 묻지 않아도 된다. 등록에서 읽는 값이라 DB를 읽지 않는다.
 */
public final class CommentTargetsLayoutData implements LayoutDataProvider {

    private final Comments comments;

    /** 만든다. */
    public CommentTargetsLayoutData(Comments comments) {
        this.comments = comments;
    }

    @Override
    public List<InitialData> layoutData(PublicPageRequest request) {
        return List.of(new InitialData(request.apiUrl(CommentPublicController.TARGETS), comments.targets()));
    }
}
