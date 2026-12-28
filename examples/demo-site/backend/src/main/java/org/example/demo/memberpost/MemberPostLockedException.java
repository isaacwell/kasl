package org.example.demo.memberpost;

import dev.isaacwell.kasl.core.ConflictException;

/**
 * 글쓴이가 지금 고칠 수 없는 글(임시조치·삭제, 기관 요청으로 가림, 보호자 동의 대기)을 고치려 했다: 409 {@value #CODE}. 문구는 까닭마다 다르다. 화면은 이 코드를 보고 고치기 폼을 닫고
 * 글을 다시 불러와 조치한 글의 안내를 보인다(처리 중인 신고의 409 {@code under-report}는 폼을 그대로 둔다).
 */
public class MemberPostLockedException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "member-post-locked";

    /**
     * @param messageKey
     *            까닭의 문구 키
     */
    public MemberPostLockedException(String messageKey) {
        super(CODE, messageKey, new Object[0]);
    }
}
