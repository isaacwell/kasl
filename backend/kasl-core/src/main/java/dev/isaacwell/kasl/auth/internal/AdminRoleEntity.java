package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.core.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

/**
 * 역할 ({@code kasl.admin_role}). {@code system}이 참인 행은 고정 역할 "최고관리자"이고 고칠 수 없다.
 */
@Entity
@Table(schema = "kasl", name = "admin_role")
public class AdminRoleEntity extends BaseEntity {

    @Column(nullable = false)
    private String name;

    @Column
    private @Nullable String description;

    @Column(nullable = false, updatable = false)
    private boolean system;

    protected AdminRoleEntity() {
        this.name = "";
    }

    public AdminRoleEntity(String name, @Nullable String description, boolean system) {
        this.name = name;
        this.description = description;
        this.system = system;
    }

    /**
     * 저장된 역할의 id.
     */
    public long requiredId() {
        Long id = getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 역할입니다");
        }
        return id;
    }

    public String getName() {
        return name;
    }

    public @Nullable String getDescription() {
        return description;
    }

    public boolean isSystem() {
        return system;
    }

    public void change(String newName, @Nullable String newDescription) {
        this.name = newName;
        this.description = newDescription;
    }
}
