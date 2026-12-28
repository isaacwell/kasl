package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ConflictException;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보 처리방침을 시행하기 전에 개인정보를 받으려 할 때(409, {@code code} {@value #CODE}). 회원 가입, 개인정보를 받는 공개 폼 제출, 비회원 댓글 작성이 그렇다. 화면은 이
 * {@code code}로 양식 대신 "준비 중" 안내를 그린다.
 *
 * <p>
 * 동의 기록에 남길 처리방침의 버전 번호를 얻는 곳에서 {@link #requireVersion(String)}으로 던진다: 버전 번호 없이는 기록을 만들 수 없어, 받는 곳을 새로 만든 개발자가 검사를 잊어도
 * 저장 전에 막힌다.
 */
public class PrivacyPolicyRequiredException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "privacy-policy-required";

    /** 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.policy.error.privacy-policy-required";

    /** 정해진 문구로 만든다. */
    public PrivacyPolicyRequiredException() {
        super(CODE, MESSAGE_KEY, new Object[0]);
    }

    /**
     * 시행 중인 처리방침의 버전 번호를 그대로 돌려주고, 없으면 이 예외를 던진다.
     *
     * @param currentVersion
     *            시행 중인 처리방침의 버전 번호. 없으면 {@code null}
     * @throws PrivacyPolicyRequiredException
     *             시행 중인 처리방침이 없을 때
     */
    public static String requireVersion(@Nullable String currentVersion) {
        if (currentVersion == null) {
            throw new PrivacyPolicyRequiredException();
        }
        return currentVersion;
    }
}
