package dev.isaacwell.kasl.auth;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.internal.AdminMenuLabels;
import dev.isaacwell.kasl.auth.internal.AdminRoleEntity;
import dev.isaacwell.kasl.auth.internal.AdminRolePermissionEntity;
import dev.isaacwell.kasl.auth.internal.AdminRolePermissionRepository;
import dev.isaacwell.kasl.auth.internal.AdminRoleRepository;
import dev.isaacwell.kasl.auth.internal.AdminSessions;
import dev.isaacwell.kasl.auth.internal.AdminUserRepository;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.auth.internal.AuthSupport;
import dev.isaacwell.kasl.auth.internal.SuperAdminOnlyMenus;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * 역할과 권한의 편집. 최고관리자 전용 기능의 서비스 계층이다. HTTP API는 {@code /api/admin/roles/**}가 제공한다.
 *
 * <ul>
 * <li>새 역할은 준 권한만 갖는다. 등록되지 않은 메뉴나 그 메뉴가 쓰지 않는 동작은 줄 수 없다.
 * <li>고정 역할 "최고관리자"는 고치거나 지울 수 없다.
 * <li>역할의 권한을 바꾸면 그 역할을 가진 계정의 <b>세션을 모두 끝낸다</b>. 다시 로그인하면 새 권한이 적용된다.
 * <li>모든 변경에는 <b>사유</b>가 필요하고, 감사 로그에 변경 전후 권한과 함께 남는다.
 * <li>권한을 줄인 변경은 다시 적용 기록에 남긴다. 넓힌 변경은 남기지 않는다.
 * </ul>
 */
@Transactional
@ModuleApi
public class AdminRoles {

    /** 고정 역할의 이름. */
    public static final String SUPER_ADMIN_NAME = "최고관리자";

    private static final int MAX_NAME_LENGTH = 50;

    private static final int MAX_DESCRIPTION_LENGTH = 200;

    private final AdminRoleRepository roles;

    private final AdminRolePermissionRepository permissions;

    private final AdminUserRepository users;

    private final AdminMenus menus;

    private final AdminSessions sessions;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final SuperAdminOnlyMenus superAdminOnly;

    private final AdminMenuLabels labels;

    /**
     * @param roles
     *            역할 저장소
     * @param permissions
     *            권한 저장소
     * @param users
     *            계정 저장소
     * @param menus
     *            등록된 메뉴
     * @param sessions
     *            세션 종료 도구
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param superAdminOnly
     *            "최고관리자만 씀"으로 표시한 메뉴
     * @param labels
     *            메뉴의 표시 이름(오류 문구)
     */
    public AdminRoles(AdminRoleRepository roles, AdminRolePermissionRepository permissions, AdminUserRepository users,
            AdminMenus menus, AdminSessions sessions, AuditLog auditLog, ReplayLog replayLog,
            SuperAdminOnlyMenus superAdminOnly, AdminMenuLabels labels) {
        this.roles = roles;
        this.permissions = permissions;
        this.users = users;
        this.menus = menus;
        this.sessions = sessions;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.superAdminOnly = superAdminOnly;
        this.labels = labels;
    }

    /**
     * 모든 역할. 최고관리자가 먼저이고 그 뒤는 이름 순이다.
     */
    @Transactional(readOnly = true)
    public List<AdminRole> list() {
        return roles.findAllByOrderBySystemDescNameAsc()
                .stream()
                .map(this::toRole)
                .toList();
    }

    /**
     * 역할 하나.
     *
     * @throws NotFoundException
     *             없을 때
     */
    @Transactional(readOnly = true)
    public AdminRole get(long id) {
        return toRole(find(id));
    }

    /**
     * 그 역할을 가진 계정의 수. 0이어야 역할을 지울 수 있다.
     */
    @Transactional(readOnly = true)
    public long accountCount(long id) {
        return users.countByAdminRoleId(id);
    }

    /**
     * 화면이 읽은 뒤로 역할이 바뀌지 않았는지 본다. 수정 API가 변경과 같은 트랜잭션에서 부른다.
     *
     * @param expectedVersion
     *            화면이 가진 버전
     * @throws ConflictException
     *             그 사이에 다른 사람이 고쳤을 때(409)
     */
    @Transactional(readOnly = true)
    public void requireVersion(long id, long expectedVersion) {
        if (find(id).getVersion() != expectedVersion) {
            throw new ConflictException();
        }
    }

    /**
     * 고정 역할 "최고관리자". 아직 없으면 만든다(첫 기동).
     */
    public AdminRole superAdminRole() {
        AdminRoleEntity role = roles.findBySystemTrue()
                .orElseGet(() -> roles.save(new AdminRoleEntity(SUPER_ADMIN_NAME, null, true)));
        return toRole(role);
    }

    /**
     * 역할을 만든다.
     *
     * @param name
     *            이름(다른 역할과 겹치지 않아야 한다)
     * @param description
     *            설명
     * @param granted
     *            줄 권한
     * @param reason
     *            사유
     * @throws InvalidInputException
     *             이름이 비었거나 겹칠 때, 등록되지 않은 메뉴·동작의 권한이거나 조회 없이 다른 권한만 줄 때, 사유가 없을 때
     */
    public AdminRole create(String name, @Nullable String description, Set<AdminPermission> granted, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        String checkedName = requireName(name, null);
        requireSupported(granted);
        AdminRoleEntity role = roles.save(new AdminRoleEntity(checkedName, cleanDescription(description), false));
        for (AdminPermission permission : granted) {
            permissions.save(new AdminRolePermissionEntity(role.requiredId(), permission));
        }
        auditLog.record(AuditEntry.builder(AuthAuditAction.ROLE_CREATE)
                .target(AuthSupport.TARGET_ROLE, role.requiredId(), checkedName)
                .detail("permissions", toStrings(granted))
                .detail("reason", checkedReason)
                .build());
        return toRole(role);
    }

    /**
     * 역할의 이름, 설명, 권한을 바꾼다. 준 권한 목록이 기존 권한을 통째로 대신한다(없어진 메뉴의 행도 함께 지워진다). 지금 내놓지 않는 메뉴의
     * 권한({@link AdminMenus#withheld(String)})은 화면이 보여 주지 않으므로 그대로 둔다.
     *
     * @throws ForbiddenException
     *             고정 역할일 때
     * @throws InvalidInputException
     *             이름이 비었거나 겹칠 때, 등록되지 않은 메뉴·동작의 권한이거나 조회 없이 다른 권한만 줄 때, 사유가 없을 때
     */
    public AdminRole update(long id, String name, @Nullable String description, Set<AdminPermission> granted,
            String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        roles.bumpVersion(id);
        AdminRoleEntity role = find(id);
        requireNotSystem(role);
        String checkedName = requireName(name, role);
        requireSupported(granted);

        List<AdminRolePermissionEntity> existing = permissions.findByAdminRoleId(id);
        Set<AdminPermission> before = new TreeSet<>();
        for (AdminRolePermissionEntity row : existing) {
            before.add(row.toPermission());
        }
        Set<AdminPermission> after = new TreeSet<>(granted);
        for (AdminPermission permission : before) {
            if (menus.withheld(permission.menu())) {
                after.add(permission);
            }
        }
        Set<AdminPermission> removed = new TreeSet<>(before);
        removed.removeAll(after);
        Set<AdminPermission> added = new TreeSet<>(after);
        added.removeAll(before);
        boolean renamed = !role.getName()
                .equals(checkedName);
        String previousName = role.getName();

        role.change(checkedName, cleanDescription(description));
        for (AdminRolePermissionEntity row : existing) {
            if (removed.contains(row.toPermission())) {
                permissions.delete(row);
            }
        }
        for (AdminPermission permission : added) {
            permissions.save(new AdminRolePermissionEntity(id, permission));
        }
        if (!removed.isEmpty()) {
            replayLog.record(AuthSupport.REPLAY_ROLE_PERMISSION_REVOKE, ReplayTarget.of(AuthSupport.TARGET_ROLE, id),
                    Map.of("removed", toStrings(removed)));
        }
        int ended = 0;
        if (!removed.isEmpty() || !added.isEmpty()) {
            ended = sessions.terminateByRole(id);
        }
        auditLog.record(AuditEntry.builder(AuthAuditAction.ROLE_UPDATE)
                .target(AuthSupport.TARGET_ROLE, id, checkedName)
                .detail("before", toStrings(before))
                .detail("after", toStrings(after))
                .detail("previous_name", renamed ? previousName : null)
                .detail("sessions_ended", ended)
                .detail("reason", checkedReason)
                .build());
        roles.flush();
        return toRole(role);
    }

    /**
     * 역할을 지운다. 쓰는 계정이 없을 때만 된다.
     *
     * @throws ForbiddenException
     *             고정 역할일 때
     * @throws ConflictException
     *             그 역할을 가진 계정이 있을 때
     */
    public void delete(long id, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminRoleEntity role = find(id);
        requireNotSystem(role);
        if (users.existsByAdminRoleId(id)) {
            throw new ConflictException("kasl.auth.error.role-in-use");
        }
        Set<AdminPermission> before = new TreeSet<>();
        for (AdminRolePermissionEntity row : permissions.findByAdminRoleId(id)) {
            before.add(row.toPermission());
            permissions.delete(row);
        }
        roles.delete(role);
        auditLog.record(AuditEntry.builder(AuthAuditAction.ROLE_DELETE)
                .target(AuthSupport.TARGET_ROLE, id, role.getName())
                .detail("before", toStrings(before))
                .detail("reason", checkedReason)
                .build());
    }

    /**
     * 권한을 준 역할이 하나도 없는 메뉴. 새로 생긴 메뉴는 어느 역할에도 자동으로 붙지 않으므로 최고관리자 대시보드가 이 목록으로 알린다. "최고관리자만 씀"으로 표시한 메뉴는 최고관리자 혼자 쓰기로 정한
     * 것이라 뺀다.
     */
    @Transactional(readOnly = true)
    public List<AdminMenu> menusWithoutRole() {
        Set<String> granted = new HashSet<>(superAdminOnly.keys());
        for (AdminRolePermissionEntity row : permissions.findAll()) {
            AdminPermission permission = row.toPermission();
            if (menus.supports(permission)) {
                granted.add(permission.menu());
            }
        }
        return menus.all()
                .stream()
                .filter(menu -> !granted.contains(menu.key()))
                .toList();
    }

    /**
     * 대시보드가 알릴 "역할에 배정되지 않은 메뉴". 최고관리자가 아닌 관리자(중지된 계정은 빼고)가 없으면 역할로 메뉴를 줄 사람이 없으므로 빈 목록이다. 역할 관리 화면은 이 조건 없이
     * {@link #menusWithoutRole()}을 본다.
     */
    @Transactional(readOnly = true)
    public List<AdminMenu> menusToAssign() {
        if (users.countOutsideSystemRole(AdminAccountStatus.DISABLED) == 0) {
            return List.of();
        }
        return menusWithoutRole();
    }

    /**
     * "최고관리자만 씀"으로 표시한 메뉴의 키. 등록된 메뉴의 것만, 키 순이다.
     */
    @Transactional(readOnly = true)
    public List<String> superAdminOnlyMenus() {
        return superAdminOnly.keys()
                .stream()
                .filter(key -> menus.find(key)
                        .isPresent())
                .toList();
    }

    /**
     * 메뉴를 "최고관리자만 씀"으로 표시하거나 표시를 푼다. 표시한 메뉴는 역할에 배정되지 않아도 대시보드의 알림에서 빠진다. 권한 판정은 바뀌지 않는다(최고관리자는 원래 모든 메뉴를 쓰고, 역할에 준 권한도
     * 그대로다). 바꾸면 사유와 함께 감사 로그에 남는다. 이미 그 상태면 아무것도 남기지 않는다.
     *
     * @param menuKey
     *            메뉴 키
     * @param marked
     *            참이면 표시, 거짓이면 표시를 푼다
     * @param reason
     *            사유
     * @throws NotFoundException
     *             등록되지 않은 메뉴일 때
     * @throws InvalidInputException
     *             사유가 없을 때
     */
    public void markSuperAdminOnly(String menuKey, boolean marked, String reason) {
        String checkedReason = AuthSupport.requireReason(reason);
        AdminMenu menu = menus.find(menuKey)
                .orElseThrow(NotFoundException::new);
        boolean changed = marked ? superAdminOnly.mark(menu.key()) : superAdminOnly.unmark(menu.key());
        if (!changed) {
            return;
        }
        auditLog.record(AuditEntry.builder(AuthAuditAction.MENU_SUPER_ADMIN_ONLY)
                .target(AuthSupport.TARGET_MENU, menu.key())
                .detail("marked", marked)
                .detail("reason", checkedReason)
                .build());
    }

    private AdminRoleEntity find(long id) {
        return roles.findById(id)
                .orElseThrow(NotFoundException::new);
    }

    private AdminRole toRole(AdminRoleEntity role) {
        List<AdminPermission> granted = new ArrayList<>();
        List<AdminPermission> orphaned = new ArrayList<>();
        for (AdminRolePermissionEntity row : permissions.findByAdminRoleId(role.requiredId())) {
            AdminPermission permission = row.toPermission();
            if (menus.supports(permission)) {
                granted.add(permission);
            } else if (!menus.withheld(permission.menu())) {
                orphaned.add(permission);
            }
        }
        return new AdminRole(role.requiredId(), role.getName(), role.getDescription(), role.isSystem(),
                granted.stream()
                        .sorted()
                        .toList(),
                orphaned.stream()
                        .sorted()
                        .toList(),
                role.getVersion());
    }

    private String requireName(String name, @Nullable AdminRoleEntity current) {
        String trimmed = name.strip();
        if (trimmed.isEmpty()) {
            throw InvalidInputException.of("name", "kasl.auth.error.required");
        }
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw InvalidInputException.of("name", "kasl.auth.error.too-long", MAX_NAME_LENGTH);
        }
        boolean unchanged = current != null && current.getName()
                .equals(trimmed);
        if (!unchanged && roles.existsByName(trimmed)) {
            throw InvalidInputException.of("name", "kasl.auth.error.role-name-taken");
        }
        return trimmed;
    }

    private static @Nullable String cleanDescription(@Nullable String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String trimmed = description.strip();
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) {
            throw InvalidInputException.of("description", "kasl.auth.error.too-long", MAX_DESCRIPTION_LENGTH);
        }
        return trimmed;
    }

    private void requireSupported(Set<AdminPermission> granted) {
        for (AdminPermission permission : granted) {
            if (!menus.supports(permission)) {
                throw InvalidInputException.of("permissions", "kasl.auth.error.unknown-permission",
                        permission.toString());
            }
            // 조회가 없으면 메뉴가 보이지 않아 다른 권한을 쓸 수 없다. 조회를 쓰지 않는 메뉴는 보지 않는다
            AdminPermission view = new AdminPermission(permission.menu(), PermissionAction.VIEW);
            if (menus.supports(view) && !granted.contains(view)) {
                throw InvalidInputException.of("permissions", "kasl.auth.error.view-required", labels.of(menus
                        .find(permission.menu())
                        .orElseThrow()));
            }
        }
    }

    private static void requireNotSystem(AdminRoleEntity role) {
        if (role.isSystem()) {
            throw new ForbiddenException("kasl.auth.error.system-role");
        }
    }

    private static List<String> toStrings(Set<AdminPermission> values) {
        return values.stream()
                .sorted()
                .map(AdminPermission::toString)
                .toList();
    }
}
