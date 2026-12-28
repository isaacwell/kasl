package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminAccountStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 관리자 계정 저장소.
 */
public interface AdminUserRepository extends JpaRepository<AdminUserEntity, Long> {

    Optional<AdminUserEntity> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByAdminRoleId(long adminRoleId);

    List<AdminUserEntity> findAllByOrderByUsernameAsc();

    List<AdminUserEntity> findByAdminRoleId(long adminRoleId);

    long countByAdminRoleId(long adminRoleId);

    /** 아이디, 표시 이름, 이메일에 검색어가 든 계정. {@code pattern}은 {@code SearchPattern.contains}의 결과다. */
    @Query("""
            SELECT u FROM AdminUserEntity u
             WHERE lower(u.username) LIKE lower(:pattern) ESCAPE '\\'
                OR lower(u.displayName) LIKE lower(:pattern) ESCAPE '\\'
                OR lower(u.email) LIKE lower(:pattern) ESCAPE '\\'
            """)
    Page<AdminUserEntity> search(@Param("pattern") String pattern, Pageable pageable);

    /** 그 역할을 가진, 중지되지 않은 계정 가운데 하나를 뺀 수. 마지막 최고관리자 보호에 쓴다. */
    @Query("""
            SELECT count(u) FROM AdminUserEntity u
             WHERE u.adminRoleId = :roleId AND u.status <> :excludedStatus AND u.id <> :excludedId
            """)
    long countOthersInRole(@Param("roleId") long roleId, @Param("excludedStatus") AdminAccountStatus excludedStatus,
            @Param("excludedId") long excludedId);

    /** 고정 역할 "최고관리자"가 아닌 역할을 가진, 중지되지 않은 계정의 수. 대시보드의 "역할에 배정되지 않은 메뉴" 알림을 보일지 정한다. */
    @Query("""
            SELECT count(u) FROM AdminUserEntity u
             WHERE u.status <> :excludedStatus
               AND u.adminRoleId NOT IN (SELECT r.id FROM AdminRoleEntity r WHERE r.system = true)
            """)
    long countOutsideSystemRole(@Param("excludedStatus") AdminAccountStatus excludedStatus);
}
