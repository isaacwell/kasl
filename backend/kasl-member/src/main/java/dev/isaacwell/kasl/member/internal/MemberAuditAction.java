package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 회원 모듈의 감사 기록 종류. 기록에는 이메일을 넣지 않고 정보주체 참조({@code member:<id>})만 넣는다.
 */
public enum MemberAuditAction implements AuditActionType {

    /** 가입(인증 코드로 이메일을 확인한 뒤 계정을 만들었다). */
    SIGNUP("member.signup", AuditCategory.ACCOUNT),

    /** 관리자가 한 주소의 메일 발송 한도를 초기화했다. 주소는 남기지 않고 한도의 키(주소 해시의 앞부분)만 남긴다. */
    MAIL_LIMIT_RESET("member.mail-limit.reset", AuditCategory.SECURITY),

    /** 이메일 변경 요청(새 주소로 인증 코드 발송). */
    EMAIL_CHANGE_REQUEST("member.email.change-request", AuditCategory.ACCOUNT),

    /** 이메일 변경(새 주소로 받은 코드를 맞힘). */
    EMAIL_CHANGE("member.email.change", AuditCategory.ACCOUNT),

    /** 이메일 변경의 인증 코드 기한을 늘렸다. 코드와 주소는 남기지 않는다. */
    EMAIL_CHANGE_CODE_EXTEND("member.email.code-extend", AuditCategory.ACCOUNT),

    /** 로그인. */
    LOGIN("member.login", AuditCategory.AUTHENTICATION),

    /** 로그인 실패. */
    LOGIN_FAILURE("member.login.failure", AuditCategory.AUTHENTICATION),

    /** 실패가 쌓여 계정을 잠금. */
    LOCK("member.lock", AuditCategory.SECURITY),

    /**
     * 로그인한 세션에서 본인 확인(지금 비밀번호 확인)을 한도만큼 틀려 그 세션을 끝냄. 계정 잠금({@link #LOCK})과 따로다: 로그인은 잠기지 않는다. 틀린 확인 하나하나는
     * {@link #LOGIN_FAILURE}의 {@code reason: bad-current-password}로 남는다.
     */
    SELF_CHECK_LIMIT("member.self-check.limit", AuditCategory.SECURITY),

    /** 로그아웃. */
    LOGOUT("member.logout", AuditCategory.AUTHENTICATION),

    /**
     * 로그인 유지를 끊음(기기 끊기, 모두 끊기, 로그아웃, 새로 로그인, 본인 확인 한도 초과). 켠 것은 로그인 기록의 {@code detail.keepLogin}에 있다. 로그인 유지를 끈 사이트에서
     * 정리 작업이 남은 것을 지우면 {@code scope: disabled}와 건수로 한 번 남긴다(회원마다 남기지 않는다).
     */
    KEEP_LOGIN_END("member.keep-login.end", AuditCategory.AUTHENTICATION),

    /** 이미 바뀐 로그인 유지 토큰이 다시 와(훔친 토큰으로 보고) 그 로그인 유지와 세션을 끊음. */
    KEEP_LOGIN_REUSE("member.keep-login.reuse", AuditCategory.SECURITY),

    /** 비밀번호 재설정 요청. */
    PASSWORD_RESET_REQUEST("member.password.reset-request", AuditCategory.AUTHENTICATION),

    /** 비밀번호 재설정. */
    PASSWORD_RESET("member.password.reset", AuditCategory.AUTHENTICATION),

    /** 비밀번호 변경. */
    PASSWORD_CHANGE("member.password.change", AuditCategory.AUTHENTICATION),

    /** 내 정보 수정. */
    PROFILE_UPDATE("member.profile.update", AuditCategory.PERSONAL_DATA),

    /** 선택 항목 동의. */
    CONSENT_AGREE("member.consent.agree", AuditCategory.PERSONAL_DATA),

    /** 선택 항목 동의 철회. */
    CONSENT_WITHDRAW("member.consent.withdraw", AuditCategory.PERSONAL_DATA),

    /** 처리방침 변경 확인. */
    POLICY_ACKNOWLEDGE("member.policy.acknowledge", AuditCategory.PERSONAL_DATA),

    /** 회원에게 불리하게 바뀐 이용약관에 다시 동의. */
    TERMS_AGREE("member.terms.agree", AuditCategory.PERSONAL_DATA),

    /**
     * 관리자가 바뀐 이용약관에 다시 동의한 것을 본인이나 법정대리인의 요청으로 취소하고 전에 동의한 버전으로 되돌림. 취소한 버전, 되돌린 버전, 요청한 사람, 확인한 방법을 남긴다.
     */
    TERMS_AGREE_CANCEL("member.terms.agree-cancel", AuditCategory.PERSONAL_DATA),

    /** 관리자가 회원의 민감정보(부가 정보의 민감정보 칸)를 열람. */
    SENSITIVE_VIEW("member.sensitive.view", AuditCategory.PERSONAL_DATA),

    /**
     * 법정대리인이 그 자리에서 휴대폰 본인인증으로 동의함. {@code purpose}(가입 {@code signup}, 만 14세 미만 확인 뒤 {@code restore}, 선택 항목
     * {@code consent}), 업체, 확인 문구의 버전만 남긴다. 보호자의 성명·DI는 남기지 않는다.
     */
    GUARDIAN_CONSENT("member.guardian.consent", AuditCategory.PERSONAL_DATA),

    /** 관리자가 회원을 "만 14세 미만 확인됨"으로 표시해 계정을 멈추고 보호자 동의를 기다림. 사유와 기한을 남긴다. */
    UNDER_14_MARK("member.under-14.mark", AuditCategory.ACCOUNT),

    /** 관리자가 "만 14세 미만 확인됨" 표시를 기한 안에 되돌림. */
    UNDER_14_REVERT("member.under-14.revert", AuditCategory.ACCOUNT),

    /** 아동으로 가입한 회원이 "만 14세가 되었습니다"로 바꿈. */
    TURNED_14("member.turned-14", AuditCategory.ACCOUNT),

    /** 가입 승인. */
    APPROVE("member.approve", AuditCategory.ACCOUNT),

    /** 가입 거절(즉시 파기). */
    REJECT("member.reject", AuditCategory.ACCOUNT),

    /** 초대. */
    INVITE("member.invite", AuditCategory.ACCOUNT),

    /** 초대 취소. */
    INVITE_CANCEL("member.invite.cancel", AuditCategory.ACCOUNT),

    /** 정지. */
    SUSPEND("member.suspend", AuditCategory.ACCOUNT),

    /** 정지 해제. */
    RESUME("member.resume", AuditCategory.ACCOUNT),

    /** 기관 등의 요청으로 정한 기간 정지를 예약함(시작·끝 시각, 근거, 요청 번호). */
    SUSPENSION_SCHEDULE("member.suspension-schedule", AuditCategory.ACCOUNT),

    /** 탈퇴(본인). */
    WITHDRAW("member.withdraw", AuditCategory.PERSONAL_DATA),

    /** 강제 탈퇴(관리자). */
    FORCE_WITHDRAW("member.force-withdraw", AuditCategory.PERSONAL_DATA),

    /** 자동 파기(처리하지 않은 승인 신청, 장기 미이용, 기한 안에 보호자 동의가 없는 계정). */
    PURGE("member.purge", AuditCategory.PERSONAL_DATA),

    /** 장기 미이용 파기 안내. */
    DORMANT_NOTICE("member.dormant.notice", AuditCategory.PERSONAL_DATA),

    /** 처리 중인 신고의 당사자라 자동 파기를 미룬 회원이 있다고 운영 알림 메일로 알렸다. 건수만 남긴다. */
    PURGE_HELD_ALERT("member.purge-held-alert", AuditCategory.SYSTEM),

    /** 오래 이용하지 않은 정지 회원이 있다고 운영 알림 메일로 알렸다. 건수만 남긴다. */
    SUSPENDED_DORMANT_ALERT("member.suspended-dormant-alert", AuditCategory.SYSTEM),

    /** 더 두지 않기로 한 예전 페퍼의 비밀번호가 남은 채 앱이 시작했다. {@code detail}에 페퍼의 지문과 회원 수가 있다. */
    PEPPER_ABANDONED("member.pepper.abandoned", AuditCategory.SYSTEM),

    /** 예전 페퍼를 지워도 된다고 운영 알림 메일로 알렸다. {@code detail}에 페퍼의 지문이 있다. */
    PEPPER_REMOVABLE_ALERT("member.pepper.removable-alert", AuditCategory.SYSTEM),

    /** 예전 페퍼로 저장한 비밀번호가 남은 회원의 수를 운영 알림 메일로 알렸다. {@code detail}에 페퍼의 지문과 회원 수가 있다. */
    PEPPER_REMAINING_ALERT("member.pepper.remaining-alert", AuditCategory.SYSTEM),

    /** 탈퇴 회원 콘텐츠의 야간 정리. */
    CONTENT_PURGE("member.content.purge", AuditCategory.SYSTEM),

    /** 탈퇴 회원 콘텐츠의 야간 정리 실패. */
    CONTENT_PURGE_FAILURE("member.content.purge-failure", AuditCategory.SYSTEM),

    /** 유출 통지 발송. */
    BREACH_NOTICE_SEND("member.breach-notice.send", AuditCategory.PERSONAL_DATA),

    /** 개인정보 이용·제공 내역 통지 발송 (보호법 제20조의2). 정보주체 참조에 받은 회원이 100명씩 있다. */
    USAGE_NOTICE_SEND("member.usage-notice.send", AuditCategory.PERSONAL_DATA),

    /** 이용·제공 내역 통지를 관리자 자신에게 테스트 발송. 회원에게 한 통지가 아니다. */
    USAGE_NOTICE_TEST_SEND("member.usage-notice.test-send", AuditCategory.PERSONAL_DATA),

    /** 회원이 이용·제공 내역 통지를 받지 않겠다고 밝힘 (시행령 제15조의3 ② 1호). */
    USAGE_NOTICE_REFUSE("member.usage-notice.refuse", AuditCategory.PERSONAL_DATA),

    /** 회원이 이용·제공 내역 통지를 다시 받겠다고 밝힘. */
    USAGE_NOTICE_ACCEPT("member.usage-notice.accept", AuditCategory.PERSONAL_DATA),

    /** 회원의 파일 올리기. */
    UPLOAD("member.upload", AuditCategory.CONTENT),

    /** 패스키 등록. */
    PASSKEY_REGISTER("member.passkey.register", AuditCategory.AUTHENTICATION),

    /** 패스키 삭제. */
    PASSKEY_DELETE("member.passkey.delete", AuditCategory.AUTHENTICATION),

    /** 패스키의 서명 횟수가 되감겨(복제 의심) 그 패스키를 지움. */
    PASSKEY_ANOMALY("member.passkey.anomaly", AuditCategory.SECURITY),

    /** 본인인증 결과 보관. 값은 남기지 않는다. */
    IDENTITY_VERIFY("member.identity.verify", AuditCategory.PERSONAL_DATA),

    /** 2단계 로그인을 켠 회원이 비밀번호나 소셜 계정을 확인했고 두 번째 확인을 기다림. 아직 로그인이 아니다. */
    TWO_STEP_START("member.two-step.start", AuditCategory.AUTHENTICATION),

    /** 로그인의 두 번째 확인이나 2단계 로그인 설정의 인증 코드를 회원의 이메일로 보냄. */
    TWO_STEP_CODE_SEND("member.two-step.code-send", AuditCategory.AUTHENTICATION),

    /** 회원이 2단계 로그인을 켬. */
    TWO_STEP_ENABLE("member.two-step.enable", AuditCategory.AUTHENTICATION),

    /** 회원이나 관리자가 2단계 로그인을 끔. */
    TWO_STEP_DISABLE("member.two-step.disable", AuditCategory.SECURITY),

    /** 소셜 계정 연결. */
    SOCIAL_LINK("member.social.link", AuditCategory.AUTHENTICATION),

    /** 소셜 계정 연결 해제. */
    SOCIAL_UNLINK("member.social.unlink", AuditCategory.AUTHENTICATION);

    private final String code;

    private final AuditCategory category;

    MemberAuditAction(String code, AuditCategory category) {
        this.code = code;
        this.category = category;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return category;
    }
}
