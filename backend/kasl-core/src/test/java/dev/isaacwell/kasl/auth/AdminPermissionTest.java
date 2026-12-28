package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.auth.internal.SuperAdminFeature;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestAdminFeatures;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 API의 권한 선언이 계정의 역할과 세션에 따라 판정되는지 확인한다. 테스트용 API는 {@code TestAdminFeatures}에 있다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminPermissionTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private AdminMenus adminMenus;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    @Nested
    @DisplayName("@RequiresPermission 테스트")
    class RequiresPermissionTest {

        @Test
        @DisplayName("로그인하지 않으면 401이다")
        void request_withoutLogin_returnsUnauthorized() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.get("/api/admin/test/items");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("그 메뉴의 권한이 없는 계정은 403이다")
        void request_withoutPermission_returnsForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test-member:VIEW");

            // When
            MockHttpServletResponse response = browser.get("/api/admin/test/items");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("그 메뉴 × 동작 권한만 가진 계정은 그 API를 부를 수 있다")
        void request_withExactPermission_isAllowed() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.get("/api/admin/test/items");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("같은 메뉴라도 다른 동작의 권한으로는 부를 수 없다")
        void request_withOtherActionOfSameMenu_returnsForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = browser.putJson("/api/admin/test/items/1", "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자는 권한 행이 없어도 모든 메뉴 권한 API를 부를 수 있다")
        void request_asSuperAdmin_isAllowed() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.putJson("/api/admin/test/items/1", "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("권한이 없어 거부한 요청은 감사 로그에 필요한 권한과 함께 남는다")
        void request_withoutPermission_recordsDeniedAudit() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            browser.putJson("/api/admin/test/items/1", "{}");

            // Then
            assertThat(AuthTestSupport.auditDetails(AuthAuditAction.PERMISSION_DENIED, "required"))
                    .containsExactly("test:UPDATE");
        }

        @Test
        @DisplayName("권한 거부 기록의 행위자는 요청한 관리자다")
        void request_withoutPermission_recordsActor() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            browser.get("/api/admin/test/items");

            // Then
            Long actorId = AuthTestSupport.db()
                    .sql("SELECT actor_id FROM kasl_audit.audit_log WHERE action = 'auth.permission.denied'")
                    .query(Long.class)
                    .single();
            assertThat(actorId).isEqualTo(browser.admin()
                    .id());
        }

        @Test
        @DisplayName("코드에서 사라진 메뉴의 권한 행은 판정에서 무시하고 오류도 내지 않는다")
        void request_withOrphanedPermissionRow_ignoresIt() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");
            AuthTestSupport.db()
                    .sql("""
                            INSERT INTO kasl.admin_role_permission (admin_role_id, menu_key, action)
                            VALUES (:roleId, 'removed-menu', 'VIEW')
                            """)
                    .param("roleId", browser.admin()
                            .roleId())
                    .update();

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(me.get("permissions")
                    .toString()).isEqualTo("[\"test:VIEW\"]");
        }
    }

    @Nested
    @DisplayName("@SuperAdminOnly 테스트")
    class SuperAdminOnlyTest {

        @Test
        @DisplayName("최고관리자가 아니면 모든 메뉴 권한을 가져도 403이다")
        void request_asRoleWithAllPermissions_returnsForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:CREATE", "test:UPDATE", "test:DELETE",
                    "test:EXPORT");

            // When
            MockHttpServletResponse response = browser.post("/api/admin/test/super");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자는 부를 수 있다")
        void request_asSuperAdmin_isAllowed() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.post("/api/admin/test/super");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("@RequiresReauth 테스트")
    class RequiresReauthTest {

        @Test
        @DisplayName("재인증 전에는 403 reauth-required다")
        void request_beforeReauth_returnsReauthRequired() throws Exception {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:EXPORT");

            // When
            MockHttpServletResponse response = browser.post("/api/admin/test/items/1/export");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("403", "reauth-required");
        }

        @Test
        @DisplayName("패스키로 재인증하면 부를 수 있다")
        void request_afterReauth_isAllowed() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:EXPORT")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.post("/api/admin/test/items/1/export");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("재인증은 5분 동안만 유효하다")
        void request_fiveMinutesAfterReauth_returnsReauthRequired() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:EXPORT")
                    .reauthenticate();
            List<Integer> statuses = new ArrayList<>();

            // When
            clock.advance(Duration.ofMinutes(4));
            statuses.add(browser.post("/api/admin/test/items/1/export")
                    .getStatus());
            clock.advance(Duration.ofMinutes(1));
            statuses.add(browser.post("/api/admin/test/items/1/export")
                    .getStatus());

            // Then
            assertThat(statuses).containsExactly(200, 403);
        }

        @Test
        @DisplayName("재인증을 했어도 권한이 없으면 403 forbidden이다(권한을 먼저 본다)")
        void request_reauthenticatedWithoutPermission_returnsForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.post("/api/admin/test/items/1/export");

            // Then
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("forbidden");
        }

        @Test
        @DisplayName("재인증은 그 세션에만 유효하고 같은 계정의 다른 세션에는 미치지 않는다")
        void request_reauthInOtherSession_returnsReauthRequired() {
            // Given
            TestAdmin admin = admins.createAdmin("test:VIEW", "test:EXPORT");
            admins.login(admin)
                    .reauthenticate();
            AdminBrowser other = admins.login(admin);

            // When
            MockHttpServletResponse response = other.post("/api/admin/test/items/1/export");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("@CurrentAdmin 테스트")
    class CurrentAdminTest {

        @Test
        @DisplayName("컨트롤러는 지금 로그인한 관리자의 계정, 역할, 로그인에 쓴 패스키를 받는다")
        void resolve_loggedIn_providesPrincipal() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            JsonNode principal = browser.json(browser.get("/api/admin/test/whoami"));

            // Then
            assertThat(List.of(principal.get("username")
                    .asString(),
                    String.valueOf(principal.get("roleId")
                            .asLong()),
                    String.valueOf(principal.get("superAdmin")
                            .asBoolean()),
                    String.valueOf(principal.get("credentialId")
                            .asLong())))
                    .containsExactly(browser.admin()
                            .username(),
                            String.valueOf(browser.admin()
                                    .roleId()),
                            "false", String.valueOf(AuthTestSupport.credentialIds(browser.admin()
                                    .id())
                                    .get(0)));
        }
    }

    @Nested
    @DisplayName("현재 사용자 응답 테스트")
    class MeTest {

        @Test
        @DisplayName("조회 권한이 있는 메뉴만, 할 수 있는 동작과 함께 내준다")
        void me_withSomePermissions_listsOnlyViewableMenus() {
            // Given
            AdminBrowser browser = admins.loginWithoutView("test-member", "test:VIEW", "test:UPDATE",
                    "test-member:EXPORT");

            // When
            JsonNode menus = browser.json(browser.get("/api/admin/auth/me"))
                    .get("menus");

            // Then
            assertThat(menus.toString()).isEqualTo("[{\"key\":\"test\",\"label\":\"test.menu\","
                    + "\"group\":\"CONTENT\",\"zone\":\"SITE\",\"order\":0,\"personalData\":false,"
                    + "\"actions\":[\"VIEW\",\"UPDATE\"]}]");
        }

        @Test
        @DisplayName("최고관리자에게는 모든 메뉴와 최고관리자 전용 기능을 내준다")
        void me_asSuperAdmin_listsAllMenusAndSuperAdminFeatures() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(List.of(me.get("menus")
                    .size(),
                    me.get("superAdminFeatures")
                            .size()))
                    // 테스트용 메뉴 셋, 코어의 정보주체 요구·노출 점검·팝업존·옛 주소 리다이렉트, 테스트용 공개 폼 셋.
                    .containsExactly(10, SuperAdminFeature.available(false)
                            .size());
        }

        @Test
        @DisplayName("최고관리자의 권한 목록에는 역할의 권한 행이 없어도 모든 메뉴의 모든 동작이 들어 있다")
        void me_asSuperAdmin_listsEveryMenuActionAsPermission() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            List<String> declared = adminMenus.all()
                    .stream()
                    .flatMap(menu -> menu.actions()
                            .stream()
                            .map(action -> menu.key() + ":" + action.name()))
                    .toList();

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(me.get("permissions")
                    .valueStream()
                    .map(JsonNode::asString)).isNotEmpty()
                    .containsExactlyInAnyOrderElementsOf(declared);
        }

        @Test
        @DisplayName("최고관리자의 메뉴 목록에는 메뉴마다 선언한 동작이 모두 들어 있다")
        void me_asSuperAdmin_menusCarryEveryDeclaredAction() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            List<String> declared = adminMenus.all()
                    .stream()
                    .flatMap(menu -> menu.actions()
                            .stream()
                            .map(action -> menu.key() + ":" + action.name()))
                    .toList();

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(me.get("menus")
                    .valueStream()
                    .flatMap(menu -> menu.get("actions")
                            .valueStream()
                            .map(action -> menu.get("key")
                                    .asString() + ":" + action.asString())))
                    .containsExactlyInAnyOrderElementsOf(declared);
        }

        @Test
        @DisplayName("휴지통은 삭제 권한을 가진 콘텐츠가 있는 계정에만 보이게 한다")
        void me_trash_needsDeletePermission() {
            // Given
            String menu = TestAdminFeatures.MENU;

            // When
            List<Boolean> trash = Stream.of(admins.loginAsSuperAdmin(), admins.loginWith(menu + ":VIEW", menu
                    + ":DELETE"), admins.loginWith(menu + ":VIEW", "privacy-requests:VIEW"))
                    .map(browser -> browser.json(browser.get("/api/admin/auth/me"))
                            .get("trash")
                            .asBoolean())
                    .toList();

            // Then
            assertThat(trash).containsExactly(true, true, false);
        }

        @Test
        @DisplayName("최고관리자가 아닌 계정에는 최고관리자 전용 기능을 내주지 않는다")
        void me_asNormalRole_hasNoSuperAdminFeatures() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(me.get("superAdminFeatures")
                    .size()).isZero();
        }

        @Test
        @DisplayName("세션의 남은 시간을 계산할 값(지금 시각, 비활동 만료 시각, 최대 만료 시각)과 재인증이 유효한 시간(5분)을 함께 내준다")
        void me_loggedIn_includesSessionTimes() {
            // Given
            AdminBrowser browser = admins.loginWith();
            clock.advance(Duration.ofMinutes(3));

            // When
            JsonNode session = browser.json(browser.get("/api/admin/auth/me"))
                    .get("session");

            // Then
            assertThat(List.of(session.get("now")
                    .asString(),
                    session.get("idleExpiresAt")
                            .asString(),
                    session.get("maxExpiresAt")
                            .asString(),
                    String.valueOf(session.get("idleTimeoutSeconds")
                            .asLong()),
                    String.valueOf(session.get("reauthValiditySeconds")
                            .asLong())))
                    .containsExactly("2026-01-01T00:03:00Z", "2026-01-01T00:15:00Z", "2026-01-01T08:00:00Z", "900",
                            "300");
        }

        @Test
        @DisplayName("역할에 배정되지 않은 메뉴를 찾을 수 있다(새 메뉴는 어느 역할에도 자동으로 붙지 않는다)")
        void menusWithoutRole_someMenusGranted_returnsUngrantedMenus() {
            // Given
            admins.createAdmin("test:VIEW");

            // When
            List<String> keys = roles.menusWithoutRole()
                    .stream()
                    .map(AdminMenu::key)
                    .toList();

            // Then
            // 관리자 메뉴와 같은 순서: 업무 묶음(콘텐츠, 소통·접수, 개인정보, 설정) 안에서 코어 메뉴가 먼저다
            assertThat(keys).containsExactly("popup-zone", "test-archive", "test-member", "form-test-inquiry",
                    "form-test-question", "form-test-consult", "privacy-requests", "exposure", "redirect");
        }
    }
}
