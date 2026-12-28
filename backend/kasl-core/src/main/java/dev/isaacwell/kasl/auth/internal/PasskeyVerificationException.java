package dev.isaacwell.kasl.auth.internal;

/**
 * 패스키 응답이 검증을 통과하지 못했다. 사유는 감사 로그에만 남기고 응답으로는 구별해 알리지 않는다.
 */
public class PasskeyVerificationException extends RuntimeException {

    private final Reason reason;

    /**
     * @param reason
     *            실패 사유
     * @param cause
     *            검증 라이브러리의 예외
     */
    public PasskeyVerificationException(Reason reason, Throwable cause) {
        super(reason.code(), cause);
        this.reason = reason;
    }

    /**
     * @param reason
     *            실패 사유
     */
    public PasskeyVerificationException(Reason reason) {
        super(reason.code());
        this.reason = reason;
    }

    /**
     * 실패 사유.
     */
    public Reason reason() {
        return reason;
    }

    /**
     * 검증 실패의 사유. 감사 로그의 {@code detail.reason}에 {@link #code()}로 남는다.
     */
    public enum Reason {

        /** 응답을 읽을 수 없다. */
        MALFORMED("malformed"),

        /** challenge가 서버가 내준 값과 다르다(재전송 등). */
        CHALLENGE("challenge"),

        /** origin이 설정한 주소와 다르다. */
        ORIGIN("origin"),

        /** RP ID가 다르다. */
        RP_ID("rp-id"),

        /** 사용자 확인(지문·얼굴·PIN) 표시가 없다. */
        USER_VERIFICATION("user-verification"),

        /** 서명이 공개 키와 맞지 않는다. */
        SIGNATURE("signature"),

        /** 서명 횟수가 되감겼다(복제 의심). */
        SIGN_COUNT("sign-count"),

        /** 응답의 user handle이 키 주인과 다르다. */
        USER_HANDLE("user-handle"),

        /** 그 밖의 검증 실패. */
        OTHER("other");

        private final String code;

        Reason(String code) {
            this.code = code;
        }

        /**
         * 감사 로그에 남기는 고정된 이름.
         */
        public String code() {
            return code;
        }
    }
}
