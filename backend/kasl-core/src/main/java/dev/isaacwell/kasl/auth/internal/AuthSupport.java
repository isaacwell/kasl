package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.core.InvalidInputException;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 인증 영역의 서비스가 함께 쓰는 작은 도구.
 */
public final class AuthSupport {

    /** 다시 적용 기록의 종류: 계정 중지. */
    public static final String REPLAY_ACCOUNT_SUSPEND = "admin.account.suspend";

    /** 다시 적용 기록의 종류: 계정의 역할 변경. */
    public static final String REPLAY_ACCOUNT_ROLE_CHANGE = "admin.account.role-change";

    /** 다시 적용 기록의 종류: 계정의 사용 기한을 당김(없던 기한을 정한 것 포함). */
    public static final String REPLAY_ACCOUNT_EXPIRY = "admin.account.expiry";

    /** 다시 적용 기록의 종류: 재설정 링크 발급(기존 패스키와 세션 무효). */
    public static final String REPLAY_ACCOUNT_RESET = "admin.account.reset";

    /** 다시 적용 기록의 종류: 역할의 권한 축소. */
    public static final String REPLAY_ROLE_PERMISSION_REVOKE = "admin.role.permission-revoke";

    /** 다시 적용 기록의 종류: 패스키 삭제. */
    public static final String REPLAY_CREDENTIAL_DELETE = "admin.credential.delete";

    /** 다시 적용 기록의 종류: 패스키 일시 중지. */
    public static final String REPLAY_CREDENTIAL_SUSPEND = "admin.credential.suspend";

    /** 다시 적용 기록의 종류: 계정의 쓰지 않은 링크 토큰 취소. */
    public static final String REPLAY_TOKEN_REVOKE = "admin.token.revoke";

    /** 다시 적용 기록의 종류: 복구 코드 하나 사용. */
    public static final String REPLAY_RECOVERY_CODE_USE = "admin.recovery-code.use";

    /** 다시 적용 기록의 종류: 계정의 복구 코드 전체 무효(재발급, 재설정). */
    public static final String REPLAY_RECOVERY_CODE_REVOKE = "admin.recovery-code.revoke";

    /** 감사 기록과 다시 적용 기록에서 계정을 가리키는 대상 종류. */
    public static final String TARGET_ADMIN = "admin";

    /** 감사 기록과 다시 적용 기록에서 역할을 가리키는 대상 종류. */
    public static final String TARGET_ROLE = "admin-role";

    /** 감사 로그의 대상 종류: 관리자 메뉴. */
    public static final String TARGET_MENU = "admin-menu";

    /** 감사 기록과 다시 적용 기록에서 패스키를 가리키는 대상 종류. */
    public static final String TARGET_CREDENTIAL = "admin-credential";

    private static final int MAX_REASON_LENGTH = 500;

    private AuthSupport() {
    }

    /**
     * 사유를 다듬어 돌려준다. 계정과 권한의 변경은 사유가 꼭 있어야 한다.
     *
     * @throws InvalidInputException
     *             사유가 비었거나 너무 길 때
     */
    public static String requireReason(@Nullable String reason) {
        String trimmed = reason == null ? "" : reason.strip();
        if (trimmed.isEmpty()) {
            throw InvalidInputException.of("reason", "kasl.auth.error.reason-required");
        }
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw InvalidInputException.of("reason", "kasl.auth.error.too-long", MAX_REASON_LENGTH);
        }
        return trimmed;
    }

    /**
     * 지금 로그인한 관리자의 계정 id. 로그인한 관리자가 없으면(서버 명령, 예약 작업, 로그인 전) {@code null}.
     */
    public static @Nullable Long currentAdminId() {
        AdminAuthentication authentication = currentAuthentication();
        return authentication == null ? null : authentication.adminUserId();
    }

    /**
     * 지금 로그인한 관리자의 인증 정보.
     */
    public static @Nullable AdminAuthentication currentAuthentication() {
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        return authentication instanceof AdminAuthentication admin ? admin : null;
    }
}
