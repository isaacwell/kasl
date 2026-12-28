package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.core.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 패스키 하나 ({@code kasl.admin_credential}). 공개 키는 COSE 형식 그대로 둔다.
 */
@Entity
@Table(schema = "kasl", name = "admin_credential")
public class AdminCredentialEntity extends BaseEntity {

    /** 지금 쓰는 유일한 종류. */
    public static final String TYPE_PASSKEY = "PASSKEY";

    @Column(nullable = false, updatable = false)
    private long adminUserId;

    @Column(nullable = false, updatable = false)
    private String type;

    @Column(nullable = false, updatable = false)
    private byte[] credentialId;

    @Column(nullable = false, updatable = false)
    private byte[] publicKey;

    @Column(nullable = false, updatable = false)
    private byte[] aaguid;

    @Column(nullable = false)
    private long signCount;

    @Column(nullable = false, updatable = false)
    private boolean uvInitialized;

    @Column(nullable = false, updatable = false)
    private boolean backupEligible;

    @Column(nullable = false)
    private boolean backupState;

    @Column(nullable = false)
    private String name;

    @Column
    private @Nullable Instant suspendedAt;

    @Column
    private @Nullable Instant lastUsedAt;

    protected AdminCredentialEntity() {
        this.type = TYPE_PASSKEY;
        this.credentialId = new byte[0];
        this.publicKey = new byte[0];
        this.aaguid = new byte[0];
        this.name = "";
    }

    public AdminCredentialEntity(long adminUserId, PasskeyVerifier.PasskeyData data, String name) {
        this.adminUserId = adminUserId;
        this.type = TYPE_PASSKEY;
        this.credentialId = data.credentialId();
        this.publicKey = data.publicKey();
        this.aaguid = data.aaguid();
        this.signCount = data.signCount();
        this.uvInitialized = data.uvInitialized();
        this.backupEligible = data.backupEligible();
        this.backupState = data.backupState();
        this.name = name;
    }

    /**
     * 저장된 패스키의 id.
     */
    public long requiredId() {
        Long id = getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 패스키입니다");
        }
        return id;
    }

    /**
     * 검증에 쓰는 값.
     */
    public PasskeyVerifier.PasskeyData toPasskeyData() {
        return new PasskeyVerifier.PasskeyData(credentialId, publicKey, aaguid, signCount, uvInitialized,
                backupEligible, backupState);
    }

    public long getAdminUserId() {
        return adminUserId;
    }

    public byte[] getCredentialId() {
        return credentialId.clone();
    }

    public long getSignCount() {
        return signCount;
    }

    public boolean isBackupEligible() {
        return backupEligible;
    }

    public String getName() {
        return name;
    }

    public @Nullable Instant getSuspendedAt() {
        return suspendedAt;
    }

    public @Nullable Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public void suspend(Instant at) {
        this.suspendedAt = at;
    }

    public void resume() {
        this.suspendedAt = null;
    }

    public void markUsed(long newSignCount, boolean newBackupState, Instant at) {
        this.signCount = newSignCount;
        this.backupState = newBackupState;
        this.lastUsedAt = at;
    }
}
