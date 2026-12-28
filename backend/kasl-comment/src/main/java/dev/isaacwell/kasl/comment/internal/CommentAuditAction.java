package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 댓글 모듈의 감사 기록 종류. 관리자 동작만 남기고 <b>본문·닉네임은 남기지 않는다</b>(대상 종류·id만). 방문자·회원의 작성·수정·삭제는 남기지 않는다(익명 요청이 감사 로그를 채우지 않게).
 */
public enum CommentAuditAction implements AuditActionType {

    /** 승인(공개). */
    APPROVE("comment.approve"),

    /** 관리자 숨김. */
    HIDE("comment.hide"),

    /** 숨김 되돌림. */
    UNHIDE("comment.unhide"),

    /** 관리자 삭제. */
    DELETE("comment.delete"),

    /** 관리자 답글. 누가 썼는지는 이 기록에만 있다. */
    ADMIN_REPLY("comment.admin-reply"),

    /** 관리자 답글 고침. 누가 고쳤는지는 이 기록에만 있다(본문은 남기지 않는다). */
    ADMIN_REPLY_EDIT("comment.admin-reply.edit"),

    /** 글의 댓글 닫기. */
    THREAD_CLOSE("comment.thread.close"),

    /** 글의 댓글 열기. */
    THREAD_OPEN("comment.thread.open"),

    /** 글의 영구 삭제로 댓글 묶음을 지움(종류, id, 건수). */
    THREAD_PURGE("comment.thread.purge"),

    /**
     * 지웠지만 신고 처리나 자동 삭제 보류 때문에 잠가 둔 댓글의 내용을 그 이유가 끝나 비움. 파기 기록에 든다. 상세의 {@code reason}은 보류가 끝났으면 {@code hold-ended}, 신고
     * 처리가 끝났으면 {@code hold-released}.
     */
    HELD_PURGE("comment.held-purge"),

    /** 댓글을 쓸 수 있는 사람·검토 방식 바꿈(전후 값). */
    SETTING_UPDATE("comment.setting.update"),

    /** 금지어 더함. */
    BANNED_WORD_CREATE("comment.banned-word.create"),

    /** 금지어 지움. */
    BANNED_WORD_DELETE("comment.banned-word.delete"),

    /** 방문자 막기. */
    BLOCK_CREATE("comment.block.create"),

    /** 방문자 막기 풂. */
    BLOCK_DELETE("comment.block.delete"),

    /** 유출 통지를 비회원 댓글 작성자에게 메일로 보냄. 상세에 통지 id와 건수, 정보주체 참조에 받은 댓글. */
    BREACH_NOTICE_SEND("comment.breach-notice.send");

    private final String code;

    CommentAuditAction(String code) {
        this.code = code;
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
        return this == BREACH_NOTICE_SEND ? AuditCategory.PERSONAL_DATA : AuditCategory.CONTENT;
    }
}
