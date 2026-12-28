package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.security.PermissionAction;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

/**
 * 역할의 권한 한 줄: 메뉴 × 동작 ({@code kasl.admin_role_permission}).
 */
@Entity
@Table(schema = "kasl", name = "admin_role_permission")
public class AdminRolePermissionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(nullable = false, updatable = false)
    private long adminRoleId;

    @Column(nullable = false, updatable = false)
    private String menuKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PermissionAction action;

    protected AdminRolePermissionEntity() {
        this.menuKey = "";
        this.action = PermissionAction.VIEW;
    }

    public AdminRolePermissionEntity(long adminRoleId, AdminPermission permission) {
        this.adminRoleId = adminRoleId;
        this.menuKey = permission.menu();
        this.action = permission.action();
    }

    public @Nullable Long getId() {
        return id;
    }

    public long getAdminRoleId() {
        return adminRoleId;
    }

    public AdminPermission toPermission() {
        return new AdminPermission(menuKey, action);
    }
}
