package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 인증 영역이 감사 로그에 남기는 작업 종류.
 *
 * <p>
 * 상세({@code detail})에는 토큰, challenge, 서명, 쿠키 같은 값을 넣지 않는다. 실패 기록의 {@code reason}은 고정된 이름이다(예: {@code signature},
 * {@code locked}, {@code unknown-key}).
 */
public enum AuthAuditAction implements AuditActionType {

    /** 패스키 로그인 성공. */
    LOGIN("auth.login", AuditCategory.AUTHENTICATION),

    /** 패스키 로그인 실패. {@code detail.reason}에 사유가 있다. */
    LOGIN_FAILURE("auth.login.failure", AuditCategory.AUTHENTICATION),

    /** 로그아웃. */
    LOGOUT("auth.logout", AuditCategory.AUTHENTICATION),

    /** 재인증 성공. */
    REAUTH("auth.reauth", AuditCategory.AUTHENTICATION),

    /** 재인증 실패. */
    REAUTH_FAILURE("auth.reauth.failure", AuditCategory.AUTHENTICATION),

    /** 실패가 쌓여 계정을 잠갔다. */
    ACCOUNT_LOCKED("auth.account.locked", AuditCategory.SECURITY),

    /** 패스키 이상 징후: 서명 횟수가 되감겼다(복제 의심). 접속기록 점검이 보여 준다. */
    PASSKEY_ANOMALY("auth.passkey.anomaly", AuditCategory.SECURITY),

    /** 권한이 없는 API를 불렀다. */
    PERMISSION_DENIED("auth.permission.denied", AuditCategory.SECURITY),

    /** 패스키 등록. */
    PASSKEY_REGISTER("auth.passkey.register", AuditCategory.ACCOUNT),

    /** 패스키 이름 변경. */
    PASSKEY_RENAME("auth.passkey.rename", AuditCategory.ACCOUNT),

    /** 패스키 삭제. */
    PASSKEY_DELETE("auth.passkey.delete", AuditCategory.ACCOUNT),

    /** 패스키 일시 중지. */
    PASSKEY_SUSPEND("auth.passkey.suspend", AuditCategory.ACCOUNT),

    /** 패스키 일시 중지 해제. */
    PASSKEY_RESUME("auth.passkey.resume", AuditCategory.ACCOUNT),

    /** 첫 관리자와 기본 역할을 만들었다. */
    BOOTSTRAP("auth.bootstrap", AuditCategory.ACCOUNT),

    /** 계정 생성(초대). {@code detail}에 역할과 사유가 있다. */
    ACCOUNT_CREATE("auth.account.create", AuditCategory.ACCOUNT),

    /** 계정 정보 수정. */
    ACCOUNT_UPDATE("auth.account.update", AuditCategory.ACCOUNT),

    /** 계정 중지. */
    ACCOUNT_SUSPEND("auth.account.suspend", AuditCategory.ACCOUNT),

    /** 계정 재개. */
    ACCOUNT_RESUME("auth.account.resume", AuditCategory.ACCOUNT),

    /** 계정의 역할 변경. {@code detail}에 변경 전후 역할과 사유가 있다. */
    ACCOUNT_ROLE_CHANGE("auth.account.role-change", AuditCategory.ACCOUNT),

    /** 초대·재설정 링크 발급. 링크와 토큰은 기록하지 않는다. */
    ACCOUNT_LINK_ISSUE("auth.account.link-issue", AuditCategory.ACCOUNT),

    /** 발급한 링크 취소. */
    ACCOUNT_LINK_REVOKE("auth.account.link-revoke", AuditCategory.ACCOUNT),

    /** 계정의 세션을 모두 끝냈다. */
    ACCOUNT_SESSIONS_TERMINATE("auth.account.sessions-terminate", AuditCategory.ACCOUNT),

    /** 역할 생성. */
    ROLE_CREATE("auth.role.create", AuditCategory.ACCOUNT),

    /** 역할 수정. {@code detail}에 변경 전후 권한과 사유가 있다. */
    ROLE_UPDATE("auth.role.update", AuditCategory.ACCOUNT),

    /** 역할 삭제. */
    ROLE_DELETE("auth.role.delete", AuditCategory.ACCOUNT),

    /** 메뉴를 "최고관리자만 씀"으로 표시했거나 표시를 풀었다. {@code detail}에 {@code marked}와 사유가 있다. */
    MENU_SUPER_ADMIN_ONLY("auth.menu.super-admin-only", AuditCategory.ACCOUNT),

    /** 복구 코드 발급(첫 패스키 등록 직후)과 재발급. 코드는 기록하지 않는다. */
    RECOVERY_CODES_ISSUE("auth.recovery.codes-issue", AuditCategory.ACCOUNT),

    /** 복구 코드가 맞아 확인 링크를 보냈다. */
    RECOVERY_REQUEST("auth.recovery.request", AuditCategory.AUTHENTICATION),

    /** 복구 요청 거부. {@code detail.reason}에 사유가 있다. 응답은 사유를 구별하지 않는다. */
    RECOVERY_REQUEST_FAILURE("auth.recovery.request.failure", AuditCategory.AUTHENTICATION),

    /** 복구 확인 링크를 열어 복구 코드를 쓰고 제한 세션을 시작했다. */
    RECOVERY_CONFIRM("auth.recovery.confirm", AuditCategory.AUTHENTICATION),

    /**
     * 복구의 제한 세션을 연장했다. {@code detail}에 몇 번째 연장인지({@code extension})와 새로 끝나는 시각({@code expires_at})이 있다 (KWCAG 6.2.1).
     */
    RECOVERY_EXTEND("auth.recovery.extend", AuditCategory.AUTHENTICATION),

    /**
     * 복구로 새 패스키를 등록해 복구를 마쳤다. 기존 패스키와 세션, 링크, 복구 코드가 모두 무효가 됐다. {@code detail}에 지운 패스키 수({@code passkeys_removed})와 끝낸
     * 세션 수({@code sessions_ended})가 있다.
     */
    RECOVERY_COMPLETE("auth.recovery.complete", AuditCategory.AUTHENTICATION),

    /** 기기 추가 링크 발급. 링크와 토큰은 기록하지 않는다. */
    DEVICE_LINK_ISSUE("auth.device-link.issue", AuditCategory.ACCOUNT),

    /** 이메일 변경 요청(확인 메일 발송). 주소는 기록하지 않는다. */
    EMAIL_CHANGE_REQUEST("auth.email.change-request", AuditCategory.ACCOUNT),

    /** 이메일 확인. 주소가 바뀌었으면 {@code detail.changed}가 참이다. */
    EMAIL_VERIFY("auth.email.verify", AuditCategory.ACCOUNT);

    private final String code;

    private final AuditCategory category;

    AuthAuditAction(String code, AuditCategory category) {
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

    /**
     * 모두 관리자 계정이나 관리자 화면에 대한 일이다. 로그인 실패처럼 아직 관리자로 확인되지 않은 시도도 접속지를 남긴다.
     */
    @Override
    public boolean keepsClientInfoOfNonAdmins() {
        return true;
    }
}
