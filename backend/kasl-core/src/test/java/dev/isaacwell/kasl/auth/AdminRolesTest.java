package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 역할 편집의 서비스 계층: 권한 묶음 만들기, 권한 편집, 삭제, 사유 필수.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminRolesTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    private static Set<AdminPermission> createPermissions(String... values) {
        return Set.of(values)
                .stream()
                .map(AdminPermission::parse)
                .collect(Collectors.toSet());
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("준 권한만 가진 역할을 만든다")
        void create_withPermissions_storesThem() {
            // Given
            Set<AdminPermission> granted = createPermissions("test:VIEW", "test:UPDATE");

            // When
            AdminRole role = roles.create("공지 담당", "공지 조회와 수정", granted, "신설");

            // Then
            assertThat(role.permissions()).extracting(AdminPermission::toString)
                    .containsExactly("test:VIEW", "test:UPDATE");
        }

        @Test
        @DisplayName("등록되지 않은 메뉴의 권한은 줄 수 없다")
        void create_unknownMenu_rejects() {
            // Given
            Set<AdminPermission> granted = createPermissions("no-such-menu:VIEW");

            // When & Then
            assertThatThrownBy(() -> roles.create("이상한 역할", null, granted, "신설"))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("메뉴가 쓰지 않는 동작의 권한은 줄 수 없다")
        void create_actionNotUsedByMenu_rejects() {
            // Given
            Set<AdminPermission> granted = createPermissions("test-member:DELETE");

            // When & Then
            assertThatThrownBy(() -> roles.create("이상한 역할", null, granted, "신설"))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("사유가 없으면 만들지 않는다")
        void create_blankReason_rejects() {
            // Given
            Set<AdminPermission> granted = createPermissions("test:VIEW");

            // When & Then
            assertThatThrownBy(() -> roles.create("공지 담당", null, granted, " "))
                    .isInstanceOf(InvalidInputException.class);
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("권한 변경은 감사 로그에 변경 전후 권한과 사유와 함께 남는다")
        void update_permissionsChanged_recordsBeforeAfterAndReason() {
            // Given
            AdminRole role = roles.create("공지 담당", null, createPermissions("test:VIEW", "test:UPDATE"), "신설");

            // When
            roles.update(role.id(), role.name(), null, createPermissions("test:VIEW", "test:CREATE"), "업무 조정");

            // Then
            assertThat(List.of(AuthTestSupport.auditDetails(AuthAuditAction.ROLE_UPDATE, "before"),
                    AuthTestSupport.auditDetails(AuthAuditAction.ROLE_UPDATE, "after"),
                    AuthTestSupport.auditDetails(AuthAuditAction.ROLE_UPDATE, "reason")))
                    .containsExactly(List.of("[\"test:VIEW\", \"test:UPDATE\"]"),
                            List.of("[\"test:VIEW\", \"test:CREATE\"]"), List.of("업무 조정"));
        }

        @Test
        @DisplayName("사유가 없으면 권한을 바꾸지 않는다")
        void update_blankReason_rejects() {
            // Given
            AdminRole role = roles.create("공지 담당", null, createPermissions("test:VIEW"), "신설");

            // When & Then
            assertThatThrownBy(() -> roles.update(role.id(), role.name(), null, Set.of(), ""))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("고정 역할 최고관리자는 고칠 수 없다")
        void update_systemRole_rejects() {
            // Given
            AdminRole superAdmin = roles.superAdminRole();

            // When & Then
            assertThatThrownBy(() -> roles.update(superAdmin.id(), "관리자", null, Set.of(), "이름 변경"))
                    .isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("없어진 메뉴의 권한 행은 역할에 따로 보이고, 권한을 다시 저장하면 정리된다")
        void update_roleWithOrphanedPermission_removesIt() {
            // Given
            AdminRole role = roles.create("공지 담당", null, createPermissions("test:VIEW"), "신설");
            AuthTestSupport.db()
                    .sql("""
                            INSERT INTO kasl.admin_role_permission (admin_role_id, menu_key, action)
                            VALUES (:roleId, 'removed-menu', 'VIEW')
                            """)
                    .param("roleId", role.id())
                    .update();
            List<AdminPermission> orphanedBefore = roles.get(role.id())
                    .orphanedPermissions();

            // When
            AdminRole updated = roles.update(role.id(), role.name(), null, createPermissions("test:VIEW"), "정리");

            // Then
            assertThat(List.of(orphanedBefore.size(), updated.orphanedPermissions()
                    .size())).containsExactly(1, 0);
        }
    }

    @Nested
    @DisplayName("delete 테스트")
    class DeleteTest {

        @Test
        @DisplayName("그 역할을 가진 계정이 있으면 지울 수 없다")
        void delete_roleInUse_rejects() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");

            // When & Then
            assertThatThrownBy(() -> roles.delete(editor.roleId(), "정리")).isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("쓰는 계정이 없는 역할은 지워진다")
        void delete_unusedRole_removesIt() {
            // Given
            AdminRole role = roles.create("임시 역할", null, createPermissions("test:VIEW"), "신설");

            // When
            roles.delete(role.id(), "정리");

            // Then
            assertThat(roles.list()).extracting(AdminRole::name)
                    .doesNotContain("임시 역할");
        }

        @Test
        @DisplayName("고정 역할 최고관리자는 지울 수 없다")
        void delete_systemRole_rejects() {
            // Given
            AdminRole superAdmin = roles.superAdminRole();

            // When & Then
            assertThatThrownBy(() -> roles.delete(superAdmin.id(), "정리")).isInstanceOf(ForbiddenException.class);
        }
    }

    @Nested
    @DisplayName("조회 없는 권한 테스트")
    class ViewRequiredTest {

        @Test
        @DisplayName("조회 없이 수정만 있는 역할은 만들 수 없다(메뉴가 보이지 않아 쓸 수 없는 역할이다)")
        void create_updateWithoutView_rejects() {
            // Given
            Set<AdminPermission> granted = createPermissions("test:UPDATE");

            // When & Then
            assertThatThrownBy(() -> roles.create("수정만", null, granted, "신설"))
                    .isInstanceOfSatisfying(InvalidInputException.class, e -> assertThat(e.fieldMessages())
                            .extracting(FieldMessage::field, FieldMessage::messageKey)
                            .containsExactly(tuple("permissions", "kasl.auth.error.view-required")));
        }

        @Test
        @DisplayName("다른 권한을 남긴 채 조회만 뺄 수 없다")
        void update_removingOnlyView_rejects() {
            // Given
            AdminRole role = roles.create("편집자", null, createPermissions("test:VIEW", "test:UPDATE"), "신설");

            // When & Then
            assertThatThrownBy(() -> roles.update(role.id(), "편집자", null, createPermissions("test:UPDATE"), "축소"))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("다른 메뉴의 조회로는 채워지지 않는다")
        void create_viewOfOtherMenu_rejects() {
            // Given
            Set<AdminPermission> granted = createPermissions("test:VIEW", "test-member:EXPORT");

            // When & Then
            assertThatThrownBy(() -> roles.create("내려받기만", null, granted, "신설"))
                    .isInstanceOf(InvalidInputException.class);
        }
    }
}
