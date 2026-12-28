package dev.isaacwell.kasl.forms.internal;

/**
 * 접수 목록에서 한 줄 글 항목의 값을 가린 까닭. 원문은 접수 상세에 그대로 있다.
 */
public enum FormListHidden {

    /** 값에 개인정보로 보이는 내용(주민등록번호, 전화번호, 이메일 등의 모양)이 있어 서버가 자동으로 가렸다. */
    PERSONAL_DATA,

    /** 관리자가 그 접수를 목록에서 가렸다. */
    ADMIN
}
