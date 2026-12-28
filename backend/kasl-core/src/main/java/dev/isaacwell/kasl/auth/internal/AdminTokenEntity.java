package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminTokenKind;
import dev.isaacwell.kasl.core.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 링크의 토큰 ({@code kasl.admin_token}). 원문은 저장하지 않고 SHA-256 해시만 둔다.
 */
@Entity
@Table(schema = "kasl", name = "admin_token")
public class AdminTokenEntity extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private long adminUserId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private AdminTokenKind kind;

    @Column(nullable = false, updatable = false)
    private byte[] tokenHash;

    @Column(nullable = false, updatable = false)
    private Instant expiresAt;

    @Column
    private @Nullable Instant usedAt;

    @Column
    private @Nullable Instant revokedAt;

    @Column(updatable = false)
    private @Nullable Long recoveryCodeId;

    protected AdminTokenEntity() {
        this.kind = AdminTokenKind.INVITE;
        this.tokenHash = new byte[0];
        this.expiresAt = Instant.EPOCH;
    }

    public AdminTokenEntity(long adminUserId, AdminTokenKind kind, byte[] tokenHash, Instant expiresAt) {
        this(adminUserId, kind, tokenHash, expiresAt, null);
    }

    /**
     * 복구 확인 링크의 토큰. 어느 복구 코드로 시작됐는지 함께 적는다.
     */
    public AdminTokenEntity(long adminUserId, AdminTokenKind kind, byte[] tokenHash, Instant expiresAt,
            @Nullable Long recoveryCodeId) {
        this.adminUserId = adminUserId;
        this.kind = kind;
        this.tokenHash = tokenHash.clone();
        this.expiresAt = expiresAt;
        this.recoveryCodeId = recoveryCodeId;
    }

    /**
     * 저장된 토큰의 id.
     */
    public long requiredId() {
        Long id = getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 토큰입니다");
        }
        return id;
    }

    public @Nullable Long getRecoveryCodeId() {
        return recoveryCodeId;
    }

    public long getAdminUserId() {
        return adminUserId;
    }

    public AdminTokenKind getKind() {
        return kind;
    }

    public byte[] getTokenHash() {
        return tokenHash.clone();
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public @Nullable Instant getUsedAt() {
        return usedAt;
    }

    public @Nullable Instant getRevokedAt() {
        return revokedAt;
    }

    /**
     * 아직 쓸 수 있는지: 쓰지 않았고, 취소되지 않았고, 기한이 남았다.
     */
    public boolean isUsable(Instant now) {
        return usedAt == null && revokedAt == null && expiresAt.isAfter(now);
    }

    public void markUsed(Instant at) {
        this.usedAt = at;
    }

    public void revoke(Instant at) {
        if (this.revokedAt == null) {
            this.revokedAt = at;
        }
    }
}
