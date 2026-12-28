package dev.isaacwell.kasl.board.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 기본 게시판의 감사 기록 종류. 글의 공개·공개 해제·휴지통은 코어가 자기 종류({@code content.*})로 남긴다.
 */
public enum BoardAction implements AuditActionType {

    /** 게시판 수정(설명, 분류 목록). */
    BOARD_UPDATE("board.update", AuditCategory.SETTING),

    /** 게시글 등록. */
    POST_CREATE("board-post.create", AuditCategory.CONTENT),

    /** 게시글 수정. */
    POST_UPDATE("board-post.update", AuditCategory.CONTENT);

    private final String code;

    private final AuditCategory category;

    BoardAction(String code, AuditCategory category) {
        this.code = code;
        this.category = category;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return category;
    }
}
