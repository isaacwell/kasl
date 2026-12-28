package dev.isaacwell.kasl.moderation.internal;

/**
 * 저작권 수령인의 팩스: 번호가 있는지, 없는지. 빈 팩스번호 칸에 "팩스 없음"의 뜻을 싣지 않으려고 따로 고른다.
 */
public enum CopyrightFaxStatus {

    /** 아직 고르지 않음. 수령인을 다 적지 않은 것으로 본다. */
    UNSET,

    /** 팩스번호가 있다. 번호를 적는다. */
    NUMBER,

    /** 팩스가 없다. 그 이유를 적는다(시행령 제44조 제2호가 팩스번호를 들지만 팩스가 없는 경우를 정하지 않았다: 법의 빈틈). */
    NONE
}
