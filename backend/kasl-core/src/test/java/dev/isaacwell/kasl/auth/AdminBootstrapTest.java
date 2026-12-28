package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.internal.AdminBootstrap;
import dev.isaacwell.kasl.auth.internal.AdminRolePermissionRepository;
import dev.isaacwell.kasl.auth.internal.AdminRoleRepository;
import dev.isaacwell.kasl.auth.internal.AdminUserRepository;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 첫 관리자와 기본 역할 "콘텐츠 담당자"의 생성.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminBootstrapTest {

    @Autowired
    private AdminUserRepository users;

    @Autowired
    private AdminRoleRepository roleRepository;

    @Autowired
    private AdminRolePermissionRepository permissions;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private AdminMenus menus;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    private AdminBootstrap createBootstrap(@Nullable String username, boolean required, AdminMenus registeredMenus) {
        return new AdminBootstrap(users, roleRepository, permissions, roles, registeredMenus, auditLog,
                transactionManager, username, required);
    }

    private List<String> findAuthorPermissions() {
        return roles.list()
                .stream()
                .filter(role -> role.name()
                        .equals(AdminBootstrap.CONTENT_ROLE_NAME))
                .flatMap(role -> role.permissions()
                        .stream())
                .map(AdminPermission::toString)
                .toList();
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("관리자가 하나도 없으면 설정한 이름의 최고관리자를 설정 대기 상태로 만든다")
        void run_noAdmins_createsPendingSuperAdmin() {
            // Given
            AdminBootstrap bootstrap = createBootstrap("site-owner-7", true, menus);

            // When
            bootstrap.run();

            // Then
            AdminAccount account = accounts.findByUsername("site-owner-7")
                    .orElseThrow();
            assertThat(List.of(account.status()
                    .name(), String.valueOf(account.superAdmin()))).containsExactly("PENDING", "true");
        }

        @Test
        @DisplayName("첫 관리자를 만들 때 링크나 토큰은 만들지 않는다(운영자가 서버 명령으로 발급한다)")
        void run_noAdmins_issuesNoToken() {
            // Given
            AdminBootstrap bootstrap = createBootstrap("site-owner-7", true, menus);

            // When
            bootstrap.run();

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.admin_token")
                    .query(Integer.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("기본 역할 콘텐츠 담당자는 콘텐츠 메뉴의 조회·등록·수정·삭제만 갖고 개인정보 처리 메뉴와 운영 메뉴는 갖지 않는다")
        void run_noAdmins_createsAuthorRoleFromContentMenusWithoutPersonalData() {
            // Given
            AdminBootstrap bootstrap = createBootstrap("site-owner-7", true, menus);

            // When
            bootstrap.run();

            // Then
            // 코어의 콘텐츠 메뉴(팝업존)와 사이트의 콘텐츠 메뉴. 개인정보 처리 메뉴(테스트용 보관함, 공개 폼)와 운영 메뉴는 없다.
            assertThat(findAuthorPermissions()).containsExactly("popup-zone:VIEW", "popup-zone:CREATE",
                    "popup-zone:UPDATE", "popup-zone:DELETE", "test:VIEW", "test:CREATE", "test:UPDATE",
                    "test:DELETE");
        }

        @Test
        @DisplayName("콘텐츠 담당자 역할을 만든 뒤에 추가된 콘텐츠 메뉴는 그 역할에 자동으로 붙지 않는다")
        void run_menuAddedAfterBootstrap_isNotGrantedToAuthorRole() {
            // Given
            AdminMenus menusAtFirstStart = new AdminMenus(List.of(AdminMenu.site("early", "early.menu",
                    AdminMenuGroup.CONTENT, PermissionAction.VIEW)));
            createBootstrap("site-owner-7", true, menusAtFirstStart).run();

            // When
            List<String> ungranted = roles.menusWithoutRole()
                    .stream()
                    .map(AdminMenu::key)
                    .toList();

            // Then
            assertThat(ungranted).contains("test");
        }

        @Test
        @DisplayName("관리자가 이미 있으면 아무것도 만들지 않는다")
        void run_adminExists_createsNothing() {
            // Given
            admins.createSuperAdmin();
            AdminBootstrap bootstrap = createBootstrap("site-owner-7", true, menus);

            // When
            boolean created = bootstrap.run();

            // Then
            assertThat(List.of(String.valueOf(created), String.valueOf(accounts.findByUsername("site-owner-7")
                    .isPresent()))).containsExactly("false", "false");
        }

        @Test
        @DisplayName("운영 환경에서 관리자가 없는데 이름 설정도 없으면 시작을 거부한다")
        void run_requiredWithoutUsername_fails() {
            // Given
            AdminBootstrap bootstrap = createBootstrap(null, true, menus);

            // When & Then
            assertThatThrownBy(bootstrap::run).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.admin.bootstrap-username");
        }

        @Test
        @DisplayName("첫 관리자 생성은 감사 로그에 남는다")
        void run_noAdmins_recordsAudit() {
            // Given
            AdminBootstrap bootstrap = createBootstrap("site-owner-7", true, menus);

            // When
            bootstrap.run();

            // Then
            assertThat(AuthTestSupport.auditCount(AuthAuditAction.BOOTSTRAP)).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("admin 같은 흔한 이름은 첫 관리자의 이름으로 받지 않고 시작을 거부한다")
        void constructor_commonUsername_fails() {
            // Given
            String username = "admin";

            // When & Then
            assertThatThrownBy(() -> createBootstrap(username, true, menus)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("흔한 이름");
        }

        @Test
        @DisplayName("규칙에 맞지 않는 이름이면 시작을 거부한다")
        void constructor_malformedUsername_fails() {
            // Given
            String username = "Site Owner";

            // When & Then
            assertThatThrownBy(() -> createBootstrap(username, true, menus)).isInstanceOf(IllegalStateException.class);
        }
    }
}
