package dev.isaacwell.kasl.auth.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * 역할 저장소.
 */
public interface AdminRoleRepository extends JpaRepository<AdminRoleEntity, Long> {

    Optional<AdminRoleEntity> findBySystemTrue();

    boolean existsByName(String name);

    List<AdminRoleEntity> findAllByOrderBySystemDescNameAsc();

    /**
     * 역할 행을 이 트랜잭션이 끝날 때까지 잠근다. "이 역할의 계정이 하나는 남아야 한다"처럼 여러 계정 행에 걸친 규칙을 검사하고 바꾸는 동안, 같은 검사를 하는 다른 트랜잭션을 줄 세운다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM AdminRoleEntity r WHERE r.id = :id")
    Optional<AdminRoleEntity> lockById(@Param("id") long id);

    /** 권한 행만 바뀌어도 역할의 버전이 오르게 한다. 권한 편집의 동시 수정을 버전으로 잡기 위해서다. 행을 잠그므로 함께 온 수정은 차례로 처리된다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE AdminRoleEntity r SET r.version = r.version + 1 WHERE r.id = :id")
    int bumpVersion(@Param("id") long id);
}
