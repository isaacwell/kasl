package dev.isaacwell.kasl.core;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;

/**
 * 코어와 사이트 엔티티의 공통 상위 클래스: id, 생성·수정 시각, 생성·수정자, 낙관적 잠금 버전.
 *
 * <p>
 * 테이블에는 아래 열이 있어야 한다.
 *
 * <pre>
 * id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 * created_at timestamptz NOT NULL,
 * updated_at timestamptz NOT NULL,
 * created_by bigint,
 * updated_by bigint,
 * version bigint NOT NULL
 * </pre>
 *
 * <p>
 * 시각은 DB의 {@code now()}나 {@code Instant.now()}가 아니라 {@code Clock} 빈으로 채운다. 테스트가 시간을 옮길 수 있어야 하기 때문이다. 값은
 * {@link BaseEntityListener}가 저장 직전에 넣으므로 엔티티 코드는 건드리지 않는다. 동시에 고치면 {@code version}이 달라 뒤의 저장이 실패한다(동시 수정 409).
 *
 * <p>
 * <b>관리자 편집의 저장은 {@link #beginEdit}으로 시작한다</b>. JPA는 이 테이블의 열이 바뀔 때만 {@code version}을 올리므로, 태그·이미지 설명·첨부처럼 다른 테이블에 저장하는
 * 값만 바꾼 저장은 버전이 그대로다. 그러면 옛 화면을 열어 둔 다른 관리자의 저장이 그 값을 충돌 없이 되돌린다.
 */
@MappedSuperclass
@EntityListeners(BaseEntityListener.class)
public abstract class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(nullable = false, updatable = false)
    private @Nullable Instant createdAt;

    @Column(nullable = false)
    private @Nullable Instant updatedAt;

    @Column(updatable = false)
    private @Nullable Long createdBy;

    @Column
    private @Nullable Long updatedBy;

    @Version
    @Column(nullable = false)
    private long version;

    /** {@link #beginEdit}을 부른 때의 수정 시각. 저장하지 않는다. */
    @Transient
    private @Nullable Instant editedFrom;

    /**
     * DB가 매긴 id. 아직 저장하지 않았으면 {@code null}.
     */
    public @Nullable Long getId() {
        return id;
    }

    /**
     * 처음 저장한 시각. 아직 저장하지 않았으면 {@code null}.
     */
    public @Nullable Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * 마지막으로 저장한 시각. 아직 저장하지 않았으면 {@code null}.
     */
    public @Nullable Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * 처음 저장한 계정의 id. 로그인한 계정 없이 저장했으면(시스템 작업) {@code null}.
     */
    public @Nullable Long getCreatedBy() {
        return createdBy;
    }

    /**
     * 마지막으로 저장한 계정의 id. 로그인한 계정 없이 저장했으면 {@code null}.
     */
    public @Nullable Long getUpdatedBy() {
        return updatedBy;
    }

    /**
     * 낙관적 잠금 버전. 바뀐 열을 저장하거나 {@link #beginEdit}으로 시작한 편집을 저장할 때마다 1씩 오른다.
     */
    public long getVersion() {
        return version;
    }

    /**
     * 화면이 읽은 버전으로 편집을 시작한다. 그사이 다른 사람이 저장했으면 거부하고, 아니면 이 트랜잭션이 저장될 때 버전이 반드시 오르게 한다. 바뀐 값이 하나도 없어도 오른다: 다른 테이블에 저장한 값이
     * 바뀌었는지 여기서는 알 수 없고, 못 본 변경을 잃는 것보다 다시 불러오게 하는 쪽이 안전하다.
     *
     * <pre>
     * Notice notice = require(id);
     * notice.beginEdit(request.version());
     * notice.changeTitle(request.title());
     * tags.set(owner, locale, request.tags());
     * </pre>
     *
     * @param readVersion
     *            화면이 읽은 버전. 보내지 않았으면({@code null}) 거부한다
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 저장했을 때(409)
     */
    public void beginEdit(@Nullable Long readVersion) {
        if (readVersion == null || readVersion != version) {
            throw new ConflictException();
        }
        Instant before = updatedAt;
        if (before != null) {
            this.editedFrom = before;
            // 이 테이블의 열을 하나 바꿔 두어야 JPA가 저장할 것이 있다고 본다. 실제 수정 시각은 저장 직전에 채운다
            this.updatedAt = before.plus(1, ChronoUnit.MICROS);
        }
    }

    void markCreated(Instant now, @Nullable Long actorId) {
        this.createdAt = now;
        this.updatedAt = now;
        this.createdBy = actorId;
        this.updatedBy = actorId;
    }

    void markUpdated(Instant now, @Nullable Long actorId) {
        Instant before = editedFrom;
        // 시계가 앞선 수정과 같은 때를 가리켜도 값이 달라야 버전이 오른다
        this.updatedAt = before == null || now.isAfter(before) ? now : before.plus(1, ChronoUnit.MICROS);
        this.editedFrom = null;
        this.updatedBy = actorId;
    }
}
