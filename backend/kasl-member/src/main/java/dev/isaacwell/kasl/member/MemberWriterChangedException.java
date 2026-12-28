package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.core.ConflictException;

/**
 * 글을 쓰기 시작한 회원과 지금 로그인한 회원이 다르다: 409 {@value #CODE}. 한 탭에서 글을 쓰는 동안 다른 탭에서 다른 회원이 로그인한 경우다. 저장하면 앞 회원의 글이 뒤 회원의 이름으로
 * 올라간다. 화면은 쓰던 글을 남기고 이유를 알린다.
 */
public class MemberWriterChangedException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "writer-changed";

    MemberWriterChangedException() {
        super(CODE, "kasl.member.error.writer-changed", new Object[0]);
    }
}
