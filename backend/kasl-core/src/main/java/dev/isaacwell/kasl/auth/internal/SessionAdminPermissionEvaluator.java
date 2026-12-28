package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;

/**
 * 관리자 API의 권한 선언을 계정의 역할과 세션으로 판정한다.
 *
 * <ul>
 * <li>{@code @RequiresPermission}: 역할이 그 메뉴 × 동작을 가졌는지. 최고관리자는 모두 허용한다.
 * <li>{@code @SuperAdminOnly}: 고정 역할 "최고관리자"인지.
 * <li>{@code @AuthenticatedOnly}: 사용 중인 관리자 계정인지.
 * <li>{@code @RequiresReauth}: 이 세션에서 패스키로 다시 확인한 지 5분이 지나지 않았는지.
 * </ul>
 *
 * <p>
 * 권한이 없어 거부한 요청은 감사 로그에 남긴다. 요청은 403으로 끝나므로 별도 트랜잭션으로 쓴다.
 */
public final class SessionAdminPermissionEvaluator implements AdminPermissionEvaluator {

    private final CurrentAdmins currentAdmins;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * @param currentAdmins
     *            로그인한 관리자를 푸는 곳
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     */
    public SessionAdminPermissionEvaluator(CurrentAdmins currentAdmins, AuditLog auditLog, Clock clock) {
        this.currentAdmins = currentAdmins;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    @Override
    public boolean hasPermission(Authentication authentication, String menu, PermissionAction action) {
        Optional<AdminPrincipal> admin = current(authentication);
        boolean granted = admin.isPresent() && admin.get()
                .has(menu, action);
        if (admin.isPresent() && !granted) {
            recordDenied(menu + ":" + action.name());
        }
        return granted;
    }

    @Override
    public boolean isSuperAdmin(Authentication authentication) {
        Optional<AdminPrincipal> admin = current(authentication);
        boolean granted = admin.isPresent() && admin.get()
                .superAdmin();
        if (admin.isPresent() && !granted) {
            recordDenied("super-admin");
        }
        return granted;
    }

    @Override
    public boolean isAdmin(Authentication authentication) {
        return current(authentication).isPresent();
    }

    @Override
    public boolean isRecentlyReauthenticated(Authentication authentication, HttpServletRequest request) {
        if (currentAdmins.resolve(authentication, request)
                .isEmpty()) {
            return false;
        }
        HttpSession session = request.getSession(false);
        Instant reauthAt = session == null ? null : AdminSessionState.reauthAt(session);
        return reauthAt != null && reauthAt.plus(AuthSettings.REAUTH_VALIDITY)
                .isAfter(clock.instant());
    }

    private Optional<AdminPrincipal> current(Authentication authentication) {
        return currentAdmins.resolve(authentication, CurrentAdmins.currentRequest());
    }

    private void recordDenied(String required) {
        HttpServletRequest request = CurrentAdmins.currentRequest();
        auditLog.recordInNewTransaction(AuditEntry.builder(AuthAuditAction.PERMISSION_DENIED)
                .detail("required", required)
                .detail("method", request == null ? null : request.getMethod())
                .detail("path", request == null ? null : pathOf(request))
                .build());
    }

    private static @Nullable String pathOf(HttpServletRequest request) {
        return RequestPaths.of(request);
    }
}
