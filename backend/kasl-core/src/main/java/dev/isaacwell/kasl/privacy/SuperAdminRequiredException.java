package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ConflictException;

/**
 * 최고관리자만 할 수 있는 처리를 다른 관리자가 하려 할 때(409, {@code code} {@value #CODE}). 자동 삭제 보류에 이어진 정보주체 요구가 그렇다. 문구는 보류를 드러내지 않고, 화면은
 * 이 {@code code}로 "최고관리자의 확인이 필요합니다"를 가린다.
 */
class SuperAdminRequiredException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "super-admin-required";

    /** 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.privacy.error.super-admin-required";

    /** 정해진 문구로 만든다. */
    public SuperAdminRequiredException() {
        super(CODE, MESSAGE_KEY, new Object[0]);
    }
}
