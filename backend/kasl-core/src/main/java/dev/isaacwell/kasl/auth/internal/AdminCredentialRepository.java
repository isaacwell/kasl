package dev.isaacwell.kasl.auth.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 패스키 저장소.
 */
public interface AdminCredentialRepository extends JpaRepository<AdminCredentialEntity, Long> {

    Optional<AdminCredentialEntity> findByCredentialId(byte[] credentialId);

    List<AdminCredentialEntity> findByAdminUserIdOrderByIdAsc(long adminUserId);

    long countByAdminUserId(long adminUserId);
}
