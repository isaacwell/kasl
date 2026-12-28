package dev.isaacwell.kasl.forms.internal;

/**
 * 폼 제출의 처리 상태.
 */
public enum FormSubmissionStatus {

    /** 접수. 아직 아무도 처리하지 않았다. */
    RECEIVED,

    /** 처리 중. */
    IN_PROGRESS,

    /** 답변 완료. 답변하는 폼({@link PublicForm#replyable()})에서 관리자가 답변을 쓰면 이 상태가 된다. */
    ANSWERED,

    /** 종료. 보유 기간이 지나면 파기된다. */
    CLOSED
}
