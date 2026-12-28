package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.core.ApiException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 인증 API가 던지는 오류 응답용 예외.
 *
 * <p>
 * 응답은 실패 사유를 구별해 알려 주지 않는다. 틀린 서명, 잠긴 계정, 중지된 계정이 모두 같은 응답이라 계정이 있는지, 잠겼는지가 드러나지 않는다. 사유는 감사 로그에만 남는다. 등록되지 않은 패스키만 표시를
 * 하나 더한다({@link LoginFailedException#unknownCredential(AuthSettings)}). 로그인 실패에는 사이트의 잠금 정책(횟수와 시간)이 늘 같은 값으로 붙는다.
 */
public final class AuthExceptions {

    private AuthExceptions() {
    }

    /**
     * 로그인하지 못했다(401, {@code code}는 {@value #CODE}).
     *
     * <p>
     * 보낸 패스키가 이 사이트에 <b>등록되어 있지 않을 때</b>만 응답에 {@code "unknownCredential": true}를 더한다. 화면은 이 표시로 "이 화면에 등록되지 않은 패스키"라고
     * 알린다. 회원용 패스키를 골랐을 수 있다는 것과, 이미 지운 패스키를 기기에서 지우는 법도 안내한다.
     *
     * <p>
     * 이 표시로 새로 알게 되는 것은 보낸 credential id가 등록되어 있는지뿐이다:
     * <ul>
     * <li>credential id는 서버가 알려 주는 것이 아니라 보낸 사람이 이미 가진 값이다.
     * <li>계정 이름을 받지 않으므로 이름으로 계정이 있는지 알아낼 수 없다. credential id는 인증기가 만든 16바이트 이상의 무작위 값이라 짐작해 맞힐 수 없고, 로그인 전에는 서버가
     * 목록({@code allowCredentials})을 내주지 않는다.
     * <li>등록된 패스키의 실패(틀린 서명, 일시 중지, 계정 잠금·중지·사용 기간 끝)는 모두 표시 없는 같은 응답이라 계정의 상태는 드러나지 않는다.
     * <li>등록되지 않은 패스키의 시도는 IP별 횟수 제한({@code LoginGuard#unknownKey})을 받는다.
     * </ul>
     */
    public static final class LoginFailedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "login-failed";

        /** 등록되지 않은 패스키였음을 알리는 응답의 확장 항목 이름. */
        public static final String UNKNOWN_CREDENTIAL = "unknownCredential";

        /** 계정을 잠그는 연속 실패 횟수를 알리는 응답의 확장 항목 이름. */
        public static final String FAILURE_LIMIT = "failureLimit";

        /** 잠금 시간(분)을 알리는 응답의 확장 항목 이름. */
        public static final String LOCK_MINUTES = "lockMinutes";

        private static final long serialVersionUID = 1L;

        private final boolean unknownCredential;

        private final int failureLimit;

        private final long lockMinutes;

        /**
         * 사이트의 잠금 정책을 담아 만든다. 정책 값은 계정의 상태와 관계없이 늘 같으므로 응답으로 계정이 잠겼는지 드러나지 않는다. 화면은 이 값으로 "연속 N번 실패하면 M분 동안 맞는 패스키로도
         * 로그인되지 않는다"고 알린다. 잠긴 줄 모르고 복구 코드를 쓰면 남은 패스키가 모두 무효가 되기 때문이다.
         *
         * @param settings
         *            인증 설정(잠금 횟수와 시간)
         */
        public LoginFailedException(AuthSettings settings) {
            this(false, settings);
        }

        private LoginFailedException(boolean unknownCredential, AuthSettings settings) {
            super(HttpStatus.UNAUTHORIZED, CODE, "kasl.auth.error.login-failed");
            this.unknownCredential = unknownCredential;
            this.failureLimit = settings.loginFailureLimit();
            this.lockMinutes = Math.max(1, settings.loginLockDuration()
                    .toMinutes());
        }

        /**
         * 보낸 패스키가 이 사이트에 등록되어 있지 않을 때의 실패.
         *
         * @param settings
         *            인증 설정(잠금 횟수와 시간)
         */
        public static LoginFailedException unknownCredential(AuthSettings settings) {
            return new LoginFailedException(true, settings);
        }

        @Override
        public Map<String, Object> properties() {
            Map<String, Object> properties = new LinkedHashMap<>();
            if (unknownCredential) {
                properties.put(UNKNOWN_CREDENTIAL, true);
            }
            properties.put(FAILURE_LIMIT, failureLimit);
            properties.put(LOCK_MINUTES, lockMinutes);
            return properties;
        }
    }

    /**
     * 재인증하지 못했다(403, {@code code}는 {@value #CODE}). 세션이 끝난 것(401)과 구별되게 403으로 답한다.
     */
    public static final class ReauthFailedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "reauth-failed";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public ReauthFailedException() {
            super(HttpStatus.FORBIDDEN, CODE, "kasl.auth.error.reauth-failed");
        }
    }

    /**
     * 메일 장애 상태라 복구 메일을 보낼 수 없다(503, {@code code}는 {@value #CODE}). 계정이 있는지 드러나지 않게 코드의 맞고 틀림과 관계없이 같은 답이다.
     */
    public static final class RecoveryMailUnavailableException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "recovery-mail-unavailable";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public RecoveryMailUnavailableException() {
            super(HttpStatus.SERVICE_UNAVAILABLE, CODE, "kasl.auth.error.recovery-mail-unavailable");
        }
    }

    /**
     * 복구 제한 세션이 없거나 15분이 지났다(401, {@code code}는 {@value #CODE}). 복구 코드 입력부터 다시 한다.
     */
    public static final class RecoverySessionExpiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "recovery-session-expired";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public RecoverySessionExpiredException() {
            super(HttpStatus.UNAUTHORIZED, CODE, "kasl.auth.error.recovery-session-expired");
        }
    }

    /**
     * 복구의 제한 세션을 더 연장할 수 없다(409, {@code code}는 {@value #CODE}): 연장 횟수를 다 썼거나 시작한 때부터 최대 수명에 닿았다.
     */
    public static final class RecoveryExtensionLimitException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "recovery-extension-limit";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public RecoveryExtensionLimitException() {
            super(HttpStatus.CONFLICT, CODE, "kasl.auth.error.recovery-extension-limit");
        }
    }

    /**
     * 패스키 등록 응답을 받아들일 수 없다(400, {@code code}는 {@value #CODE}).
     */
    public static final class PasskeyRejectedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "passkey-rejected";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public PasskeyRejectedException() {
            super(HttpStatus.BAD_REQUEST, CODE, "kasl.auth.error.passkey-rejected");
        }
    }
}
