package dev.isaacwell.kasl.auth.internal;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 역할의 권한 저장소.
 */
public interface AdminRolePermissionRepository extends JpaRepository<AdminRolePermissionEntity, Long> {

    List<AdminRolePermissionEntity> findByAdminRoleId(long adminRoleId);
}
