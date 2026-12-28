package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ConflictException;
import java.util.Map;

/**
 * 채우지 않은 답이나 설정이 있어 답으로 초안을 만들거나 초안에 넣을 수 없을 때(409, {@code code} {@value #CODE}). 아무것도 바꾸지 않는다. 응답의 {@code missing}에 채울
 * 것의 목록 ({@link PolicyMissingItems})이 있다.
 */
class PolicyDraftIncompleteException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "policy-draft-incomplete";

    /** 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.policy.error.draft-incomplete";

    private final transient PolicyMissingItems missing;

    /**
     * @param missing
     *            채울 것
     */
    public PolicyDraftIncompleteException(PolicyMissingItems missing) {
        super(CODE, MESSAGE_KEY, new Object[0]);
        this.missing = missing;
    }

    /** 채울 것. */
    public PolicyMissingItems missing() {
        return missing;
    }

    @Override
    public Map<String, Object> properties() {
        return Map.of("missing", missing);
    }
}
