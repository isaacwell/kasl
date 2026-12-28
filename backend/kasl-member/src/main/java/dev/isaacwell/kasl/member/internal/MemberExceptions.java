package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 회원 API가 던지는 오류 응답용 예외.
 *
 * <p>
 * 로그인 실패는 사유를 구별해 알려 주지 않는다: 모르는 주소, 틀린 비밀번호, 잠긴 계정이 모두 같은 응답이다(계정 존재 숨김). 사유는 감사 로그에만 남는다. 패스키 로그인의 등록되지 않은 패스키만 표시를
 * 하나 더한다({@link LoginFailedException#unknownCredential()}).
 */
public final class MemberExceptions {

    private MemberExceptions() {
    }

    /**
     * 로그인하지 못했다(401, {@code code}는 {@value #CODE}).
     */
    public static final class LoginFailedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "login-failed";

        /** 등록되지 않은 패스키였음을 알리는 응답의 확장 항목 이름. */
        public static final String UNKNOWN_CREDENTIAL = "unknownCredential";

        private static final long serialVersionUID = 1L;

        private final boolean unknownCredential;

        /**
         * 기본 문구로 만든다.
         */
        public LoginFailedException() {
            this(false);
        }

        private LoginFailedException(boolean unknownCredential) {
            super(HttpStatus.UNAUTHORIZED, CODE, "kasl.member.error.login-failed");
            this.unknownCredential = unknownCredential;
        }

        /**
         * 패스키 로그인에서 보낸 패스키가 이 사이트에 등록되어 있지 않을 때의 실패. 응답에 {@code "unknownCredential": true}를 더해 화면이 관리자용 패스키를 고른 것인지,
         * 기기에 남은, 등록이 지워진 패스키인지 안내하게 한다. 드러나는 것은 보낸 사람이 이미 가진 credential id가 등록되어 있는지뿐이다: 이메일을 받지 않으므로 계정이 있는지는 알 수 없고,
         * 등록된 패스키의 다른 실패(틀린 서명 등)는 표시 없는 같은 응답이다.
         */
        public static LoginFailedException unknownCredential() {
            return new LoginFailedException(true);
        }

        @Override
        public Map<String, Object> properties() {
            return unknownCredential ? Map.of(UNKNOWN_CREDENTIAL, true) : Map.of();
        }
    }

    /**
     * 로그인한 세션에서 본인 확인(지금 비밀번호 확인)을 한도만큼 틀려 그 세션을 끝냈다(401, {@code code}는 {@value #CODE}). 화면은 로그아웃된 것으로 보고 다시 로그인하게 한다.
     * 로그인은 잠기지 않는다.
     */
    public static final class SelfCheckLimitException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "self-check-limit";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public SelfCheckLimitException() {
            super(HttpStatus.UNAUTHORIZED, CODE, "kasl.member.error.self-check-limit", MemberSessions.SELF_CHECK_LIMIT);
        }
    }

    /**
     * 비밀번호는 맞지만 쓸 수 있는 상태의 계정이 아니다(403, {@code code}는 {@value #CODE}). 응답의 {@code memberStatus}에 지금 상태가 실린다. 비밀번호를 아는
     * 본인에게만 보이는 답이다.
     */
    public static final class MemberNotActiveException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "member-not-active";

        /** 정지된 회원에게 탈퇴와 자기 글 삭제를 열었음을 알리는 응답의 확장 항목 이름. */
        public static final String SELF_SERVICE = "selfServiceAvailable";

        /** 복원 뒤 본인 확인이 필요한 정지임을 알리는 응답의 확장 항목 이름. */
        public static final String IDENTITY_CHECK = "identityCheck";

        private static final long serialVersionUID = 1L;

        private final MemberStatus memberStatus;

        private final Map<String, Object> extra;

        /**
         * @param memberStatus
         *            지금 상태
         */
        public MemberNotActiveException(MemberStatus memberStatus) {
            this(memberStatus, Map.of());
        }

        /**
         * 화면이 다음 단계를 고르는 데 쓸 값을 함께 싣는다("만 14세 미만 확인됨" 계정의 동의 기한과 보호자 동의를 받을 수 있는지).
         *
         * @param memberStatus
         *            지금 상태
         * @param extra
         *            더 실을 값
         */
        public MemberNotActiveException(MemberStatus memberStatus, Map<String, Object> extra) {
            super(HttpStatus.FORBIDDEN, CODE, "kasl.member.error.not-active." + memberStatus.name()
                    .toLowerCase(Locale.ROOT)
                    .replace('_', '-'));
            this.memberStatus = memberStatus;
            this.extra = Map.copyOf(extra);
        }

        /**
         * 이 브라우저에서 탈퇴와 자기 글 삭제를 할 수 있게 열었는지.
         */
        public boolean selfServiceAvailable() {
            return Boolean.TRUE.equals(extra.get(SELF_SERVICE));
        }

        @Override
        public Map<String, Object> properties() {
            Map<String, Object> properties = new LinkedHashMap<>(extra);
            properties.put("memberStatus", memberStatus.name());
            return properties;
        }
    }

    /**
     * 비밀번호나 소셜 계정은 맞지만 2단계 로그인을 켠 회원이라 한 번 더 확인해야 한다(403, {@code code}는 {@value #CODE}). 응답의 {@code methods}에 이 회원이 쓸 수
     * 있는 방법({@code passkey}, {@code email-code}), {@code expiresInSeconds}에 확인을 마쳐야 하는 시간이 실린다. 첫 확인을 마친 사람에게만 보이는 답이다.
     */
    public static final class TwoStepRequiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "two-step-required";

        private static final long serialVersionUID = 1L;

        private final List<String> methods;

        private final long expiresInSeconds;

        /**
         * @param methods
         *            쓸 수 있는 방법
         * @param expiresInSeconds
         *            확인을 마쳐야 하는 시간(초)
         */
        public TwoStepRequiredException(List<String> methods, long expiresInSeconds) {
            super(HttpStatus.FORBIDDEN, CODE, "kasl.member.error.two-step-required");
            this.methods = List.copyOf(methods);
            this.expiresInSeconds = expiresInSeconds;
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("methods", methods, "expiresInSeconds", expiresInSeconds);
        }
    }

    /**
     * 2단계 로그인을 켠 회원이 패스키 등록, 이메일 변경, 2단계 로그인 끄기를 하면서 비밀번호만 보냈다(403, {@code code}는 {@value #CODE}). 지금 이메일로 받은 인증 코드나
     * 등록한 패스키의 서명을 함께 보내야 한다. 새 화면은 늘 함께 보내므로, 화면을 연 뒤에 다른 곳에서 2단계 로그인을 켠 때에 온다.
     */
    public static final class SecondCheckRequiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "second-check-required";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public SecondCheckRequiredException() {
            super(HttpStatus.FORBIDDEN, CODE, "kasl.member.error.second-check-required");
        }
    }

    /**
     * 두 번째 확인을 이어 갈 수 없다(401, {@code code}는 {@value #CODE}): 이 브라우저에서 첫 확인을 하지 않았거나, 시간이 지났거나, 그사이 비밀번호나 연결한 소셜 계정이
     * 바뀌었다. 까닭을 나누지 않는다. 처음부터 다시 로그인해야 한다.
     */
    public static final class TwoStepExpiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "two-step-expired";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public TwoStepExpiredException() {
            super(HttpStatus.UNAUTHORIZED, CODE, "kasl.member.error.two-step-expired");
        }
    }

    /**
     * 인증 코드를 한도만큼 틀려 두 번째 확인이 잠겼다(401, {@code code}는 {@value #CODE}). 응답의 {@code minutes}에 풀릴 때까지 남은 시간이 실린다. 첫 확인을 마친
     * 사람에게만 보이는 답이다.
     */
    public static final class TwoStepLockedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "two-step-locked";

        private static final long serialVersionUID = 1L;

        private final long minutes;

        /**
         * @param minutes
         *            풀릴 때까지 남은 시간(분, 올림)
         */
        public TwoStepLockedException(long minutes) {
            super(HttpStatus.UNAUTHORIZED, CODE, "kasl.member.error.two-step-locked", minutes);
            this.minutes = minutes;
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("minutes", minutes);
        }
    }

    /**
     * 이용이 정지된 회원이 로그인 화면에서 탈퇴·삭제를 할 수 있는 시간이 지났거나, 그 사이 정지가 풀렸거나, 이 브라우저에서 본인 확인을 하지 않았다(401, {@code code}는
     * {@value #CODE}). 까닭을 나누지 않는다.
     */
    public static final class SuspendedLoginAgainException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "suspended-login-again";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public SuspendedLoginAgainException() {
            super(HttpStatus.UNAUTHORIZED, CODE, "kasl.member.error.suspended-login-again");
        }
    }

    /**
     * 이 사이트는 그 방법으로 가입을 받지 않는다(403, {@code code}는 {@value #CODE}).
     */
    public static final class SignupClosedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "signup-closed";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public SignupClosedException() {
            super(HttpStatus.FORBIDDEN, CODE, "kasl.member.error.signup-closed");
        }
    }

    /**
     * 보호자(법정대리인)의 동의가 먼저 있어야 한다(403, {@code code}는 {@value #CODE}). 만 14세 미만 가입에서 이 브라우저에 보호자 동의가 없거나 기한이 지났을 때, 만 14세가
     * 되기 전의 아동 회원이 보호자 없이 선택 항목에 동의하려 할 때.
     */
    public static final class GuardianConsentRequiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "guardian-consent-required";

        private static final long serialVersionUID = 1L;

        /**
         * @param messageKey
         *            문구의 키
         */
        public GuardianConsentRequiredException(String messageKey) {
            super(HttpStatus.FORBIDDEN, CODE, messageKey);
        }
    }

    /**
     * 만 14세 미만은 가입할 수 없다(403, {@code code}는 {@value #CODE}). 아무것도 저장하지 않는다.
     */
    public static final class Under14Exception extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "under-14-not-allowed";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public Under14Exception() {
            this("kasl.member.error.under-14");
        }

        /**
         * 까닭에 맞는 문구로 만든다(법정대리인 동의 가입을 켰지만 본인인증 연동이 없는 사이트, 초대 가입 등).
         *
         * @param messageKey
         *            문구의 키
         */
        public Under14Exception(String messageKey) {
            super(HttpStatus.FORBIDDEN, CODE, messageKey);
        }
    }

    /**
     * 메일을 너무 자주 요청했다(429, {@code code}는 {@value #CODE}).
     */
    public static final class MailThrottledException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "too-many-requests";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public MailThrottledException() {
            super(HttpStatus.TOO_MANY_REQUESTS, CODE, "kasl.member.error.mail-throttled");
        }
    }

    /**
     * 같은 사람이 다른 계정으로 이미 본인인증을 했다(409, {@code code}는 {@value #CODE}). 어느 계정인지는 알리지 않는다.
     */
    public static final class IdentityDuplicateException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "identity-duplicate";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public IdentityDuplicateException() {
            super(HttpStatus.CONFLICT, CODE, "kasl.member.error.identity-duplicate");
        }
    }

    /**
     * 그 소셜 계정에 연결된 회원이 없다(404, {@code code}는 {@value #CODE}). 화면은 가입하거나 로그인한 뒤 내 정보에서 연결하도록 안내한다.
     */
    public static final class SocialNotLinkedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "social-not-linked";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public SocialNotLinkedException() {
            super(HttpStatus.NOT_FOUND, CODE, "kasl.member.error.social-not-linked");
        }
    }

    /**
     * 그 소셜 계정이 이미 다른 회원에게 연결돼 있거나, 이 회원이 그 제공자의 계정을 이미 연결했다(409, {@code code}는 {@value #CODE}).
     */
    public static final class SocialAlreadyLinkedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "social-already-linked";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public SocialAlreadyLinkedException() {
            super(HttpStatus.CONFLICT, CODE, "kasl.member.error.social-already-linked");
        }
    }

    /**
     * 인증 코드가 틀렸다(400, {@code code}는 {@value #CODE}). 응답의 {@code attemptsLeft}에 그 코드로 더 넣어 볼 수 있는 수가 실린다.
     */
    public static final class CodeInvalidException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "code-invalid";

        private static final long serialVersionUID = 1L;

        private final int attemptsLeft;

        /**
         * @param attemptsLeft
         *            남은 입력 수
         */
        public CodeInvalidException(int attemptsLeft) {
            super(HttpStatus.BAD_REQUEST, CODE, "kasl.member.error.code-invalid", attemptsLeft);
            this.attemptsLeft = attemptsLeft;
        }

        @Override
        public Map<String, Object> properties() {
            return Map.of("attemptsLeft", attemptsLeft);
        }
    }

    /**
     * 쓸 수 있는 인증 코드가 없다(400, {@code code}는 {@value #CODE}): 요청하지 않았거나, 기한(10분, 연장했으면 늘린 기한)이 지났거나, 다섯 번 틀렸거나, 다른 브라우저에서
     * 요청한 코드다. 화면은 새 코드를 받게 한다.
     */
    public static final class CodeExpiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "code-expired";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public CodeExpiredException() {
            super(HttpStatus.BAD_REQUEST, CODE, "kasl.member.error.code-expired");
        }
    }

    /**
     * 그 인증 코드는 더 연장할 수 없다(409, {@code code}는 {@value #CODE}): 코드 하나에 {@value MemberEmailCodes#MAX_EXTENSIONS}번을 다 썼거나
     * 처음 보낸 때부터 최대 수명에 닿았다. 화면은 새 코드를 받게 한다.
     */
    public static final class CodeExtensionLimitException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "code-extension-limit";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public CodeExtensionLimitException() {
            super(HttpStatus.CONFLICT, CODE, "kasl.member.error.code-extension-limit",
                    MemberEmailCodes.MAX_EXTENSIONS);
        }
    }

    /**
     * 이 브라우저에서 이메일 인증을 마치지 않았거나 그 뒤 30분이 지났다(409, {@code code}는 {@value #CODE}). 화면은 이메일 단계부터 다시 한다.
     */
    public static final class VerificationRequiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "verification-required";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public VerificationRequiredException() {
            super(HttpStatus.CONFLICT, CODE, "kasl.member.error.verification-required");
        }
    }

    /**
     * 그 주소는 이미 다른 계정의 것이다(409, {@code code}는 {@value #CODE}). 코드로 그 메일함의 주인임이 확인된 뒤에만 쓴다: 확인 전에는 응답을 같게 두고 그 주소로 안내 메일만
     * 보낸다.
     */
    public static final class EmailTakenException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "email-taken";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public EmailTakenException() {
            super(HttpStatus.CONFLICT, CODE, "kasl.member.error.email-taken");
        }
    }

    /**
     * 화면이 보여 준 이용약관이 지금 시행 중인 버전이 아니다(409, {@code code}는 {@value #CODE}). 화면을 연 뒤에 새 버전이 시행됐다. 화면은 약관을 다시 읽어 와 다시
     * 동의받는다.
     */
    public static final class TermsChangedException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "terms-changed";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public TermsChangedException() {
            super(HttpStatus.CONFLICT, CODE, "kasl.member.error.terms-changed");
        }
    }

    /**
     * 회원에게 불리하게 바뀐 이용약관에 아직 동의하지 않은 회원이 회원 기능을 불렀다(403, {@code code}는 {@value #CODE}). 화면은 내 정보에서 바뀐 약관을 보이고 동의받는다.
     */
    public static final class TermsAgreementRequiredException extends ApiException {

        /** 응답의 {@code code}. */
        public static final String CODE = "terms-agreement-required";

        private static final long serialVersionUID = 1L;

        /**
         * 기본 문구로 만든다.
         */
        public TermsAgreementRequiredException() {
            super(HttpStatus.FORBIDDEN, CODE, "kasl.member.error.terms-agreement-required");
        }
    }
}
