package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenuZone;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.PermissionAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 현재 사용자 응답({@code GET /api/admin/auth/me})과 세션 시각 응답을 만든다. 프론트가 이 값으로 메뉴를 그리고 만료 경고를 띄운다.
 */
public class AdminSessionViews {

    private final AdminMenus menus;

    private final AdminUserRepository users;

    private final AdminCredentialRepository credentials;

    private final MessageSource messages;

    private final AdminMenuLabels menuLabels;

    private final Clock clock;

    private final AuthSettings settings;

    private final AdminRecoveryCodes recoveryCodes;

    private final boolean selling;

    private final Predicate<AdminPrincipal> trash;

    /**
     * @param menus
     *            등록된 메뉴
     * @param users
     *            계정 저장소
     * @param credentials
     *            패스키 저장소
     * @param messages
     *            문구 사전
     * @param clock
     *            현재 시각의 출처
     * @param settings
     *            인증 설정
     * @param recoveryCodes
     *            복구 코드(남은 수)
     * @param selling
     *            물건이나 유료 서비스를 파는 사이트인지. 아니면 그 사이트에만 있는 메뉴를 내지 않는다
     * @param trash
     *            이 관리자가 삭제 권한을 가진, 휴지통이 있는 콘텐츠 종류가 하나라도 있는지
     */
    public AdminSessionViews(AdminMenus menus, AdminUserRepository users, AdminCredentialRepository credentials,
            MessageSource messages, Clock clock, AuthSettings settings, AdminRecoveryCodes recoveryCodes,
            boolean selling, Predicate<AdminPrincipal> trash) {
        this.selling = selling;
        this.trash = trash;
        this.recoveryCodes = recoveryCodes;
        this.menus = menus;
        this.users = users;
        this.credentials = credentials;
        this.messages = messages;
        this.menuLabels = new AdminMenuLabels(messages);
        this.clock = clock;
        this.settings = settings;
    }

    /**
     * 현재 사용자 응답.
     */
    public Me me(AdminPrincipal admin, HttpServletRequest request) {
        List<MenuView> visible = new ArrayList<>();
        // 최고관리자는 역할의 권한 행과 관계없이 모든 권한을 가지므로, 등록된 메뉴의 모든 동작을 권한 목록에도 적는다.
        // 화면의 권한 확인(useCan)이 목록에 없는 권한을 "없음"으로 보지 않게 한다.
        Set<AdminPermission> granted = new TreeSet<>(admin.permissions());
        for (AdminMenu menu : menus.all()) {
            if (admin.superAdmin()) {
                menu.actions()
                        .forEach(action -> granted.add(new AdminPermission(menu.key(), action)));
            }
            List<PermissionAction> allowed = menu.actions()
                    .stream()
                    .filter(action -> admin.has(menu.key(), action))
                    .sorted()
                    .toList();
            // 조회 권한이 없는 메뉴는 보이지 않는다. 화면은 편의일 뿐이고 판단은 서버가 한다.
            if (allowed.contains(PermissionAction.VIEW)) {
                visible.add(new MenuView(menu.key(), menuLabels.of(menu), menu.group(), menu.zone(),
                        menu.order(), menu.personalData(), allowed));
            }
        }
        List<FeatureView> features = admin.superAdmin()
                ? SuperAdminFeature.available(selling)
                        .stream()
                        .map(feature -> new FeatureView(feature.key(), label(feature.labelKey())))
                        .toList()
                : List.of();
        AdminUserEntity user = users.findById(admin.id())
                .orElse(null);
        return new Me(admin.id(), admin.username(), admin.displayName(), user == null ? null : user.getEmail(),
                user != null && user.getEmailVerifiedAt() != null, user == null ? null : user.getPendingEmail(),
                new MeRole(admin.roleId(), admin.roleName()),
                admin.superAdmin(), granted.stream()
                        .map(AdminPermission::toString)
                        .toList(),
                visible, features, trash.test(admin), admin.credentialId(),
                (int) credentials.countByAdminUserId(admin.id()),
                recoveryCodes.remaining(admin.id()), session(request));
    }

    /**
     * 세션의 시각 값. 프론트가 "몇 분 뒤 로그아웃"을 계산한다.
     */
    public SessionView session(HttpServletRequest request) {
        Instant now = clock.instant();
        HttpSession session = request.getSession(false);
        Instant loginAt = session == null ? null : AdminSessionState.loginAt(session);
        Instant lastActivityAt = session == null ? null : AdminSessionState.lastActivityAt(session);
        Instant reauthAt = session == null ? null : AdminSessionState.reauthAt(session);
        Instant loggedInAt = loginAt == null ? now : loginAt;
        Instant activeAt = lastActivityAt == null ? now : lastActivityAt;
        Instant reauthValidUntil = reauthAt == null ? null : reauthAt.plus(AuthSettings.REAUTH_VALIDITY);
        if (reauthValidUntil != null && !reauthValidUntil.isAfter(now)) {
            reauthValidUntil = null;
        }
        return new SessionView(now, loggedInAt, activeAt, activeAt.plus(settings.sessionIdleTimeout()),
                loggedInAt.plus(settings.sessionMaxLifetime()), settings.sessionIdleTimeout()
                        .toSeconds(),
                settings.sessionMaxLifetime()
                        .toSeconds(),
                reauthValidUntil, AuthSettings.REAUTH_VALIDITY.toSeconds());
    }

    private String label(String key) {
        String text = messages.getMessage(key, null, key, KaslLocales.ADMIN_LOCALE);
        return text == null ? key : text;
    }

    /**
     * 현재 사용자.
     *
     * @param id
     *            계정 id
     * @param username
     *            아이디
     * @param displayName
     *            표시 이름
     * @param email
     *            이메일
     * @param emailVerified
     *            이메일을 확인했는지. 거짓이면 화면이 계속 안내한다
     * @param pendingEmail
     *            확인을 기다리는 새 이메일 주소. 없으면 {@code null}
     * @param role
     *            역할
     * @param superAdmin
     *            최고관리자인지
     * @param permissions
     *            가진 권한({@code 메뉴:동작}). 최고관리자는 이 목록과 관계없이 모두 할 수 있다
     * @param menus
     *            볼 수 있는 메뉴와 할 수 있는 동작
     * @param superAdminFeatures
     *            최고관리자 전용 기능. 최고관리자가 아니면 비어 있다
     * @param trash
     *            휴지통에서 글을 볼 수 있는지: 삭제 권한을 가진 콘텐츠 종류가 하나라도 있다. 거짓이면 메뉴에 휴지통을 두지 않는다
     * @param credentialId
     *            이 세션을 만든 패스키의 id
     * @param passkeyCount
     *            등록한 패스키 수(1개뿐이면 하나 더 등록하라고 안내한다)
     * @param recoveryCodesRemaining
     *            남은 복구 코드의 수(3개 이하이면 재발급을 안내한다)
     * @param session
     *            세션의 시각 값
     */
    public record Me(long id, String username, String displayName, @Nullable String email, boolean emailVerified,
            @Nullable String pendingEmail, MeRole role, boolean superAdmin, List<String> permissions,
            List<MenuView> menus, List<FeatureView> superAdminFeatures, boolean trash, @Nullable Long credentialId,
            int passkeyCount, int recoveryCodesRemaining, SessionView session) {
    }

    /**
     * 현재 사용자의 역할. 역할 관리 API의 {@code RoleView}(권한 목록까지 담는다)와 이름이 겹치지 않게 따로 부른다: OpenAPI 명세는 단순 이름으로 스키마를 만들어 같은 이름이면 하나로
     * 합쳐진다.
     *
     * @param id
     *            역할 id
     * @param name
     *            이름
     */
    public record MeRole(long id, String name) {
    }

    /**
     * 메뉴 하나.
     *
     * @param key
     *            메뉴 키
     * @param label
     *            표시 이름
     * @param group
     *            업무 묶음(관리자 메뉴와 권한 표의 묶음)
     * @param zone
     *            구역
     * @param order
     *            구역 안의 순서
     * @param personalData
     *            개인정보를 처리하는 메뉴인지
     * @param actions
     *            이 계정이 할 수 있는 동작
     */
    public record MenuView(String key, String label, AdminMenuGroup group, AdminMenuZone zone, int order,
            boolean personalData, List<PermissionAction> actions) {
    }

    /**
     * 최고관리자 전용 기능 하나.
     *
     * @param key
     *            기능 키
     * @param label
     *            표시 이름
     */
    public record FeatureView(String key, String label) {
    }

    /**
     * 세션의 시각 값.
     *
     * @param now
     *            서버의 지금 시각. 브라우저 시계가 어긋나 있어도 남은 시간을 계산할 수 있게 함께 준다
     * @param loginAt
     *            로그인한 시각
     * @param lastActivityAt
     *            마지막 활동 시각
     * @param idleExpiresAt
     *            활동이 없으면 세션이 끝나는 시각
     * @param maxExpiresAt
     *            활동이 이어져도 세션이 끝나는 시각
     * @param idleTimeoutSeconds
     *            비활동 만료 시간(초)
     * @param maxLifetimeSeconds
     *            최대 유지 시간(초)
     * @param reauthValidUntil
     *            재인증이 유효한 시각. 재인증하지 않았거나 지났으면 {@code null}
     * @param reauthValiditySeconds
     *            재인증 한 번이 유효한 시간(초). 재인증 창이 "N분 동안은 다시 묻지 않는다"고 알린다
     */
    public record SessionView(Instant now, Instant loginAt, Instant lastActivityAt, Instant idleExpiresAt,
            Instant maxExpiresAt, long idleTimeoutSeconds, long maxLifetimeSeconds,
            @Nullable Instant reauthValidUntil, long reauthValiditySeconds) {
    }
}
