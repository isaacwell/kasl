package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminTokenKind;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/**
 * 링크 토큰 저장소.
 */
public interface AdminTokenRepository extends JpaRepository<AdminTokenEntity, Long> {

    Optional<AdminTokenEntity> findByTokenHash(byte[] tokenHash);

    Optional<AdminTokenEntity> findByTokenHashAndUsedAtIsNullAndRevokedAtIsNull(byte[] tokenHash);

    List<AdminTokenEntity> findByAdminUserIdAndUsedAtIsNullAndRevokedAtIsNull(long adminUserId);

    List<AdminTokenEntity> findByAdminUserIdAndKindAndUsedAtIsNullAndRevokedAtIsNull(long adminUserId,
            AdminTokenKind kind);

    /**
     * 기한이 그 시각보다 앞인 토큰을 한 문장으로 지운다(썼든 쓰지 않았든). 예약 작업이 부른다.
     *
     * @return 지운 수
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM AdminTokenEntity token WHERE token.expiresAt < :before")
    int deleteExpiredBefore(@Param("before") Instant before);
}
