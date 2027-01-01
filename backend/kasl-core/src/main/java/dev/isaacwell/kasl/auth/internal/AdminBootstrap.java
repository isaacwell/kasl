package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.auth.AdminRole;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.security.PermissionAction;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 첫 관리자와 기본 역할을 만든다.
 *
 * <p>
 * 관리자 계정이 하나도 없는 상태로 기동하면 {@code kasl.admin.bootstrap-username}의 최고관리자를 설정 대기 상태로 만든다. 링크는 만들지 않는다: 운영자가 서버 명령
 * {@code issue-reset-link}로 발급해 터미널에서만 본다. 같은 때에 기본 역할 "콘텐츠 담당자"를 그 시점의 콘텐츠 묶음 메뉴(개인정보 처리 메뉴 제외)의 조회·등록·수정·삭제 권한으로 <b>한
 * 번</b> 만든다. 그 뒤로는 다른 역할과 같아서, 나중에 생긴 메뉴가 자동으로 붙지 않는다.
 *
 * <p>
 * 아이디에 기본값은 없다. {@code admin}처럼 누구나 먼저 넣어 보는 이름이면 시작하지 않는다.
 */
public class AdminBootstrap implements SmartInitializingSingleton {

    /** 기본 역할의 이름. 글 목록의 "작성자" 열과 헷갈리지 않게 "작성자"·"글쓴이"를 쓰지 않는다. */
    public static final String CONTENT_ROLE_NAME = "콘텐츠 담당자";

    private static final String CONTENT_ROLE_DESCRIPTION = "콘텐츠 메뉴의 조회·등록·수정·삭제";

    private static final Pattern USERNAME = Pattern.compile("[a-z0-9][a-z0-9._-]{2,31}");

    /** 흔한 관리자 아이디. 무차별 대입의 첫 후보라 첫 관리자의 이름으로 받지 않는다. */
    private static final Set<String> COMMON_USERNAMES = Set.of("admin", "administrator", "root", "manager", "master",
            "webmaster", "sysadmin", "superuser", "superadmin", "system", "operator", "support", "test", "user",
            "guest", "kasl", "admin1", "admin123");

    private static final Set<PermissionAction> CONTENT_ROLE_ACTIONS = Set.of(PermissionAction.VIEW,
            PermissionAction.CREATE,
            PermissionAction.UPDATE, PermissionAction.DELETE);

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AdminUserRepository users;

    private final AdminRoleRepository roleRepository;

    private final AdminRolePermissionRepository permissions;

    private final AdminRoles roles;

    private final AdminMenus menus;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final @Nullable String username;

    private final boolean required;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param users
     *            계정 저장소
     * @param roleRepository
     *            역할 저장소
     * @param permissions
     *            권한 저장소
     * @param roles
     *            역할 서비스
     * @param menus
     *            등록된 메뉴
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            만드는 일을 묶는 데 쓴다
     * @param username
     *            첫 관리자의 아이디({@code kasl.admin.bootstrap-username})
     * @param required
     *            관리자가 없는데 이름 설정도 없으면 시작을 막을지(운영 환경)
     * @throws IllegalStateException
     *             이름이 규칙에 맞지 않거나 흔한 이름일 때. 앱이 시작하지 않는다
     */
    public AdminBootstrap(AdminUserRepository users, AdminRoleRepository roleRepository,
            AdminRolePermissionRepository permissions, AdminRoles roles, AdminMenus menus, AuditLog auditLog,
            PlatformTransactionManager transactionManager, @Nullable String username, boolean required) {
        if (username != null) {
            if (!USERNAME.matcher(username)
                    .matches()) {
                throw new IllegalStateException(
                        "kasl.admin.bootstrap-username은 소문자, 숫자, 점, 밑줄, 붙임표로 3~32자여야 합니다");
            }
            if (COMMON_USERNAMES.contains(username)) {
                throw new IllegalStateException("kasl.admin.bootstrap-username에 흔한 이름(" + username
                        + ")은 사용할 수 없습니다. 추측하기 어려운 이름으로 정하세요");
            }
        }
        this.users = users;
        this.roleRepository = roleRepository;
        this.permissions = permissions;
        this.roles = roles;
        this.menus = menus;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.username = username;
        this.required = required;
    }

    @Override
    public void afterSingletonsInstantiated() {
        run();
    }

    /**
     * 관리자가 하나도 없으면 첫 관리자와 기본 역할을 만든다.
     *
     * @return 만들었으면 참
     * @throws IllegalStateException
     *             운영 환경에서 관리자가 없는데 이름 설정도 없을 때
     */
    public boolean run() {
        if (users.count() > 0) {
            return false;
        }
        String name = username;
        if (name == null) {
            if (required) {
                throw new IllegalStateException(
                        "관리자 계정이 하나도 없는데 kasl.admin.bootstrap-username이 없습니다. 첫 관리자의 아이디를 정해야 합니다");
            }
            log.info("관리자 계정이 없고 kasl.admin.bootstrap-username도 없어 첫 관리자를 만들지 않았습니다(개발 환경)");
            return false;
        }
        try {
            transaction.executeWithoutResult(status -> create(name));
        } catch (DataIntegrityViolationException e) {
            // 함께 뜬 다른 인스턴스가 먼저 만들었다.
            log.info("첫 관리자를 다른 인스턴스가 먼저 만들었습니다");
            return false;
        }
        log.info("첫 관리자 계정을 설정 대기 상태로 만들었습니다. 서버 명령 issue-reset-link로 링크를 발급하세요");
        return true;
    }

    private void create(String name) {
        AdminRole superAdmin = roles.superAdminRole();
        List<String> contentRolePermissions = createContentRole();
        byte[] handle = new byte[32];
        random.nextBytes(handle);
        AdminUserEntity user = users.save(new AdminUserEntity(handle, name, name, null, superAdmin.id(), null));
        auditLog.record(AuditEntry.builder(AuthAuditAction.BOOTSTRAP)
                .actor(AuditActor.system("bootstrap"))
                .target(AuthSupport.TARGET_ADMIN, user.requiredId(), name)
                .detail("role", superAdmin.name())
                .detail("content_role_permissions", contentRolePermissions)
                .build());
    }

    /** 기본 역할 "콘텐츠 담당자"를 지금 등록된 콘텐츠 메뉴로 만든다. 같은 이름의 역할이 이미 있으면 건드리지 않는다. */
    private List<String> createContentRole() {
        if (roleRepository.existsByName(CONTENT_ROLE_NAME)) {
            return List.of();
        }
        AdminRoleEntity role = roleRepository
                .save(new AdminRoleEntity(CONTENT_ROLE_NAME, CONTENT_ROLE_DESCRIPTION, false));
        List<String> granted = new ArrayList<>();
        for (AdminMenu menu : menus.all()) {
            if (menu.group() != AdminMenuGroup.CONTENT || menu.personalData()) {
                continue;
            }
            for (PermissionAction action : menu.actions()) {
                if (CONTENT_ROLE_ACTIONS.contains(action)) {
                    AdminPermission permission = new AdminPermission(menu.key(), action);
                    permissions.save(new AdminRolePermissionEntity(role.requiredId(), permission));
                    granted.add(permission.toString());
                }
            }
        }
        return granted;
    }
}
