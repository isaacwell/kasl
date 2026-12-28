package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 역할과 권한 API: 최고관리자 전용, 재인증, 사유 필수, 동시 수정 409, 메뉴 × 동작 목록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminRoleApiTest {

    private static final String ROLES = "/api/admin/roles";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static String createRoleBody(String name, String permissions, String reason) {
        return "{\"name\":\"" + name + "\",\"permissions\":[" + permissions + "],\"reason\":\"" + reason + "\"}";
    }

    private static JsonNode createRole(AdminBrowser browser, String name, String permissions) {
        return browser.json(browser.postJson(ROLES, createRoleBody(name, permissions, "테스트")));
    }

    private static MockHttpServletResponse deleteRole(AdminBrowser browser, long id, String body) {
        return browser.perform(MockMvcRequestBuilders.delete(ROLES + "/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    @Nested
    @DisplayName("권한 테스트")
    class AccessTest {

        @Test
        @DisplayName("최고관리자가 아니면 역할 목록을 볼 수 없다")
        void list_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.get(ROLES);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자도 재인증하지 않으면 역할을 만들 수 없다")
        void create_withoutReauth_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.postJson(ROLES, createRoleBody("편집자", "", "테스트"));

            // Then
            assertThat(browser.json(response)
                    .get("code")
                    .asString()).isEqualTo("reauth-required");
        }

        @Test
        @DisplayName("사유 없이 역할의 권한을 바꾸려고 하면 400이다")
        void update_withoutReason_isBadRequest() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = createRole(browser, "편집자", "\"test:VIEW\"").get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = browser.putJson(ROLES + "/" + id,
                    createRoleBody("편집자", "\"test:VIEW\",\"test:UPDATE\"", ""));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("준 권한만 가진 역할을 만든다")
        void create_validRequest_createsRoleWithGivenPermissions() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ROLES,
                    createRoleBody("편집자", "\"test:VIEW\",\"test:UPDATE\"", "편집 업무"));

            // Then
            List<String> permissions = new ArrayList<>();
            for (JsonNode permission : browser.json(response)
                    .get("permissions")) {
                permissions.add(permission.asString());
            }
            assertThat(permissions).containsExactly("test:VIEW", "test:UPDATE");
        }

        @Test
        @DisplayName("등록되지 않은 메뉴의 권한은 줄 수 없다")
        void create_unknownMenu_isBadRequest() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ROLES,
                    createRoleBody("편집자", "\"no-such-menu:VIEW\"", "테스트"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("화면이 읽은 버전이 지금과 다르면 409로 거부한다")
        void update_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            JsonNode role = createRole(browser, "편집자", "\"test:VIEW\"");
            long id = role.get("id")
                    .asLong();
            long version = role.get("version")
                    .asLong();
            browser.putJson(ROLES + "/" + id, "{\"name\":\"편집자\",\"permissions\":[\"test:VIEW\",\"test:UPDATE\"],"
                    + "\"version\":" + version + ",\"reason\":\"먼저 고침\"}");

            // When
            MockHttpServletResponse response = browser.putJson(ROLES + "/" + id,
                    "{\"name\":\"편집자\",\"permissions\":[],\"version\":" + version + ",\"reason\":\"늦게 고침\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("권한을 바꾸면 그 역할을 가진 계정의 세션이 끝난다")
        void update_permissionsChanged_endsSessionsOfRoleMembers() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin member = admins.createAdmin("test:VIEW");
            admins.login(member);

            // When
            browser.putJson(ROLES + "/" + member.roleId(),
                    "{\"name\":\"줄인 역할\",\"permissions\":[],\"reason\":\"권한 회수\"}");

            // Then
            assertThat(AuthTestSupport.sessionCount(member.id())).isZero();
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("쓰는 계정이 없는 역할은 사유와 함께 지울 수 있다")
        void delete_unusedRole_isDeleted() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = createRole(browser, "임시 역할", "").get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = deleteRole(browser, id, "{\"reason\":\"쓰지 않음\"}");

            // Then
            assertThat(List.of(response.getStatus(), browser.get(ROLES + "/" + id)
                    .getStatus())).containsExactly(204, 404);
        }

        @Test
        @DisplayName("그 역할을 가진 계정이 있으면 지울 수 없다")
        void delete_roleInUse_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin member = admins.createAdmin("test:VIEW");

            // When
            MockHttpServletResponse response = deleteRole(browser, member.roleId(), "{\"reason\":\"정리\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("사유 없이 역할을 지우려고 하면 400이다")
        void delete_withoutReason_isBadRequest() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = createRole(browser, "임시 역할", "").get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = deleteRole(browser, id, "{\"reason\":\"\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("menus 테스트")
    class MenusTest {

        @Test
        @DisplayName("등록된 메뉴마다 쓸 수 있는 동작과 개인정보 처리 여부를 돌려준다")
        void menus_registeredMenus_returnsActionsAndPersonalDataFlag() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode catalog = browser.json(browser.get(ROLES + "/menus"));

            // Then
            List<String> described = new ArrayList<>();
            for (JsonNode menu : catalog.get("menus")) {
                if (menu.get("key")
                        .asString()
                        .equals("test-archive")) {
                    described.add(menu.get("personalData")
                            .asString() + " "
                            + menu.get("actions")
                                    .toString());
                }
            }
            assertThat(described).containsExactly("true [\"VIEW\",\"UPDATE\"]");
        }

        @Test
        @DisplayName("권한을 준 역할이 하나도 없는 메뉴를 따로 알려 준다")
        void menus_menuWithoutRole_isListedAsUnassigned() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            createRole(browser, "편집자", "\"test:VIEW\"");

            // When
            JsonNode catalog = browser.json(browser.get(ROLES + "/menus"));

            // Then
            List<String> unassigned = new ArrayList<>();
            for (JsonNode key : catalog.get("unassignedMenus")) {
                unassigned.add(key.asString());
            }
            assertThat(unassigned).contains("test-archive")
                    .doesNotContain("test");
        }
    }

    @Nested
    @DisplayName("markSuperAdminOnly 테스트")
    class MarkSuperAdminOnlyTest {

        private static final String PATH = ROLES + "/menus/test-archive/super-admin-only";

        private static List<String> keys(JsonNode array) {
            List<String> keys = new ArrayList<>();
            for (JsonNode key : array) {
                keys.add(key.asString());
            }
            return keys;
        }

        @Test
        @DisplayName("\"최고관리자만 씀\"으로 표시한 메뉴는 배정되지 않은 메뉴와 대시보드 알림에서 빠지고, 사유와 함께 감사 로그에 남는다")
        void markSuperAdminOnly_marked_leavesUnassignedAndIsAudited() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode catalog = browser.json(browser.putJson(PATH,
                    "{\"superAdminOnly\":true,\"reason\":\"보관함은 최고관리자만 관리\"}"));

            // Then
            List<String> dashboard = new ArrayList<>();
            for (JsonNode menu : browser.json(browser.get("/api/admin/dashboard/unassigned-menus"))) {
                dashboard.add(menu.get("key")
                        .asString());
            }
            assertThat(keys(catalog.get("superAdminOnlyMenus")) + " " + keys(catalog.get("unassignedMenus"))
                    .contains("test-archive") + " " + dashboard.contains("test-archive") + " "
                    + AuthTestSupport.auditDetails(AuthAuditAction.MENU_SUPER_ADMIN_ONLY, "reason"))
                    .isEqualTo("[test-archive] false false [보관함은 최고관리자만 관리]");
        }

        @Test
        @DisplayName("표시를 풀면 다시 배정되지 않은 메뉴로 나온다")
        void markSuperAdminOnly_unmarked_returnsToUnassigned() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            browser.putJson(PATH, "{\"superAdminOnly\":true,\"reason\":\"표시\"}");

            // When
            JsonNode catalog = browser
                    .json(browser.putJson(PATH, "{\"superAdminOnly\":false,\"reason\":\"다른 관리자도 씀\"}"));

            // Then
            assertThat(keys(catalog.get("superAdminOnlyMenus")) + " " + keys(catalog.get("unassignedMenus"))
                    .contains("test-archive")).isEqualTo("[] true");
        }

        @Test
        @DisplayName("사유가 없으면 400, 없는 메뉴면 404이고 표시하지 않는다")
        void markSuperAdminOnly_withoutReasonOrUnknownMenu_isRejected() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            int withoutReason = browser.putJson(PATH, "{\"superAdminOnly\":true,\"reason\":\"\"}")
                    .getStatus();
            int unknown = browser.putJson(ROLES + "/menus/no-such-menu/super-admin-only",
                    "{\"superAdminOnly\":true,\"reason\":\"표시\"}")
                    .getStatus();

            // Then
            assertThat(withoutReason + " " + unknown + " " + AuthTestSupport.auditCount(
                    AuthAuditAction.MENU_SUPER_ADMIN_ONLY)).isEqualTo("400 404 0");
        }
    }

    @Nested
    @DisplayName("대시보드의 권한 없는 메뉴 테스트")
    class UnassignedMenusTest {

        private static final String PATH = "/api/admin/dashboard/unassigned-menus";

        @Test
        @DisplayName("최고관리자는 재인증 없이 역할에 배정되지 않은 메뉴를 이름과 함께 받는다")
        void unassignedMenus_superAdminWithoutReauth_returnsMenusWithLabels() {
            // Given
            admins.loginWith("test:VIEW");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode menus = browser.json(browser.get(PATH));

            // Then
            List<String> keys = new ArrayList<>();
            for (JsonNode menu : menus) {
                keys.add(menu.get("key")
                        .asString() + "|"
                        + menu.get("label")
                                .asString()
                                .isBlank());
            }
            assertThat(keys).contains("test-archive|false");
        }

        @Test
        @DisplayName("최고관리자가 아닌 관리자가 없으면 역할에 메뉴를 줄 사람이 없어 빈 목록이다")
        void unassignedMenus_onlySuperAdmins_returnsEmpty() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode menus = browser.json(browser.get(PATH));

            // Then
            assertThat(menus.size()).isZero();
        }

        @Test
        @DisplayName("어느 역할이든 권한을 준 메뉴는 목록에서 빠진다")
        void unassignedMenus_menuGrantedToRole_isExcluded() {
            // Given
            admins.loginWith("test-archive:VIEW");
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            JsonNode menus = browser.json(browser.get(PATH));

            // Then
            List<String> keys = new ArrayList<>();
            for (JsonNode menu : menus) {
                keys.add(menu.get("key")
                        .asString());
            }
            assertThat(keys).doesNotContain("test-archive");
        }

        @Test
        @DisplayName("최고관리자가 아니면 403이다")
        void unassignedMenus_regularAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test-archive:VIEW");

            // When
            MockHttpServletResponse response = browser.get(PATH);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("폼 메뉴의 이름 테스트")
    class FormMenuLabelTest {

        private static List<String> formLabels(JsonNode menus) {
            List<String> labels = new ArrayList<>();
            for (JsonNode menu : menus) {
                if (menu.get("key")
                        .asString()
                        .equals("form-test-inquiry")) {
                    labels.add(menu.get("label")
                            .asString());
                }
            }
            return labels;
        }

        @Test
        @DisplayName("역할 표의 폼 메뉴는 왼쪽 메뉴의 이름(폼 접수)과 폼의 이름을 함께 보인다")
        void menus_formMenu_namesScreenAndForm() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            JsonNode catalog = browser.json(browser.get(ROLES + "/menus"));

            // Then
            assertThat(formLabels(catalog.get("menus"))).containsExactly("폼 접수: 시험 문의");
        }

        @Test
        @DisplayName("대시보드의 배정되지 않은 메뉴 안내와 로그인한 사용자의 메뉴도 같은 이름을 쓴다")
        void unassignedMenusAndMe_formMenu_useSameLabel() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            admins.createAdmin("test:VIEW");

            // When
            JsonNode unassigned = browser.json(browser.get("/api/admin/dashboard/unassigned-menus"));
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(List.of(formLabels(unassigned), formLabels(me.get("menus"))))
                    .containsOnly(List.of("폼 접수: 시험 문의"));
        }
    }
}
