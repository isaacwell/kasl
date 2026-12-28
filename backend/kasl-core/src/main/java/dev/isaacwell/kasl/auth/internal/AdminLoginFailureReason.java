package dev.isaacwell.kasl.auth.internal;

import org.jspecify.annotations.Nullable;

/**
 * 관리자 로그인(과 재인증)이 실패한 사유. 감사 로그의 {@code detail.reason}에는 {@link #code()}가 남고, 내 로그인 기록 API는 이 값을 그대로 내보낸다(프론트가 값마다 문구를
 * 둔다).
 *
 * <p>
 * 로그인 응답은 사유를 구별하지 않는다(언제나 401 {@code login-failed}). 사유는 로그인한 본인이 재인증을 거쳐 자기 기록에서만 본다.
 */
public enum AdminLoginFailureReason {

    /** 진행 중인 로그인 절차가 없다(challenge가 없거나 5분이 지났다). */
    NO_CHALLENGE("no-challenge"),

    /** 패스키 응답을 읽을 수 없다. */
    MALFORMED("malformed"),

    /** 등록되지 않은 패스키다. */
    UNKNOWN_KEY("unknown-key"),

    /** 재인증에서 다른 계정의 패스키를 내밀었다. */
    OTHER_ACCOUNT("other-account"),

    /** 중지된 계정이다. */
    ACCOUNT_DISABLED("account-disabled"),

    /** 아직 설정을 마치지 않은 계정이다. */
    ACCOUNT_PENDING("account-pending"),

    /** 사용 기한이 지난 계정이다. */
    ACCOUNT_EXPIRED("account-expired"),

    /** 실패가 쌓여 잠긴 계정이다. */
    LOCKED("locked"),

    /** 일시 중지한 패스키다. */
    PASSKEY_SUSPENDED("passkey-suspended"),

    /** 응답의 user handle이 키 주인과 다르다. */
    USER_HANDLE("user-handle"),

    /** challenge가 서버가 내준 값과 다르다(재전송 등). */
    CHALLENGE("challenge"),

    /** origin이 사이트 주소와 다르다. */
    ORIGIN("origin"),

    /** RP ID가 다르다. */
    RP_ID("rp-id"),

    /** 사용자 확인(지문·얼굴·PIN) 표시가 없다. */
    USER_VERIFICATION("user-verification"),

    /** 서명이 공개 키와 맞지 않는다. */
    SIGNATURE("signature"),

    /** 서명 횟수가 되감겼다(복제된 키 의심). */
    SIGN_COUNT("sign-count"),

    /** 그 밖의 검증 실패. 모르는 옛 기록의 사유도 이 값으로 본다. */
    OTHER("other");

    private final String code;

    AdminLoginFailureReason(String code) {
        this.code = code;
    }

    /**
     * 감사 로그에 남기는 고정된 이름.
     */
    public String code() {
        return code;
    }

    /**
     * 감사 로그에 남은 이름을 값으로 바꾼다. 없으면 {@code null}, 모르는 이름이면 {@link #OTHER}다.
     */
    public static @Nullable AdminLoginFailureReason fromCode(@Nullable String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        for (AdminLoginFailureReason reason : values()) {
            if (reason.code.equals(code)) {
                return reason;
            }
        }
        return OTHER;
    }
}
