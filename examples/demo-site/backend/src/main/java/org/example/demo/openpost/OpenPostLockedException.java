package org.example.demo.openpost;

import dev.isaacwell.kasl.core.ConflictException;

/**
 * 작성자가 지금 수정할 수 없는 글(임시조치·삭제, 법적 요청에 따른 숨김, 보호자 동의 대기)을 수정하려 했다: 409 {@value #CODE}. 문구는 이유마다 다르다.
 */
public class OpenPostLockedException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "open-post-locked";

    /**
     * @param messageKey
     *            이유의 문구 키
     */
    public OpenPostLockedException(String messageKey) {
        super(CODE, messageKey, new Object[0]);
    }
}
