package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ConflictException;

/**
 * 시행 화면이 읽은 뒤에 시스템의 판정이나 관리자에게 물을 것이 달라졌을 때(409, {@code code} {@value #CODE}). 아무것도 바꾸지 않는다: 보지 않은 변경을 확인한 것으로 남기지 않는다.
 */
class PolicyEnforceReviewChangedException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "policy-enforce-review-changed";

    /** 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.policy.error.review-changed";

    /** 만든다. */
    public PolicyEnforceReviewChangedException() {
        super(CODE, MESSAGE_KEY, new Object[0]);
    }
}
