package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.board.BoardFeature;
import dev.isaacwell.kasl.comment.CommentAudience;
import dev.isaacwell.kasl.comment.CommentReview;
import dev.isaacwell.kasl.comment.CommentTarget;
import dev.isaacwell.kasl.comment.internal.CommentSettings.Policy;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 게시판 편집 화면의 "이 게시판의 댓글" 요약. 게시판 설정 메뉴({@code board-settings})의 보기 권한으로 읽는다: 댓글 설정 메뉴의 권한이 없는 담당자도 지금 설정을 글로 볼 수 있어야
 * 하고(바꾸는 것은 댓글 설정 화면에서 그 권한으로), 내주는 값은 그 게시판의 댓글 받기 설정 셋뿐이다. 게시판 모듈은 댓글 모듈을 모르므로 이 API는 댓글 모듈이 게시판 모듈과 함께 켜졌을 때만 있다.
 */
@RestController
public class BoardCommentSummaryController {

    /** 요약의 주소. 끝에 게시판 id를 붙인다. */
    public static final String BASE = CommentAdminController.SETTINGS + "/boards";

    private final CommentSettings settings;

    public BoardCommentSummaryController(CommentSettings settings) {
        this.settings = settings;
    }

    /** 그 게시판에 지금 적용되는 댓글 설정(게시판의 값, 기능 전체의 값, 기본값 순서로 찾은 값). */
    @GetMapping(BASE + "/{boardId}")
    @RequiresPermission(menu = BoardFeature.SETTINGS_MENU, action = PermissionAction.VIEW)
    BoardCommentSummary summary(@PathVariable long boardId) {
        CommentTarget target = settings.target(BoardFeature.POST_TYPE)
                .orElseThrow(NotFoundException::new);
        Policy policy = settings.effective(target, Long.toString(boardId));
        return new BoardCommentSummary(policy.audience(), policy.memberReview(), policy.guestReview());
    }

    /**
     * 게시판 하나의 댓글 설정 요약.
     *
     * @param audience
     *            댓글을 쓸 수 있는 사람
     * @param memberReview
     *            회원 댓글의 검토 방식
     * @param guestReview
     *            비회원 댓글의 검토 방식
     */
    public record BoardCommentSummary(CommentAudience audience, CommentReview memberReview,
            CommentReview guestReview) {
    }
}
