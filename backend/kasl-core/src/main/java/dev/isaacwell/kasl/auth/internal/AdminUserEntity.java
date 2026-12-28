package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminLinkMailStatus;
import dev.isaacwell.kasl.core.BaseEntity;
import dev.isaacwell.kasl.i18n.KstTime;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 관리자 계정 ({@code kasl.admin_user}).
 *
 * <p>
 * 실패 횟수, 잠금 시각, 마지막 로그인 시각은 로그인 처리({@link LoginGuard})가 별도 트랜잭션의 SQL로 직접 고친다. 엔티티 저장이 그 값을 옛 값으로 덮어쓰지 않게 이 열들은 읽기만 한다.
 */
@Entity
@Table(schema = "kasl", name = "admin_user")
public class AdminUserEntity extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private byte[] webauthnUserHandle;

    @Column(nullable = false)
    private String username;

    @Column(nullable = false)
    private String displayName;

    @Column
    private @Nullable String email;

    @Column
    private @Nullable Instant emailVerifiedAt;

    @Column(nullable = false)
    private long adminRoleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AdminAccountStatus status;

    @Column(nullable = false, insertable = false, updatable = false)
    private int failedLoginCount;

    @Column(insertable = false, updatable = false)
    private @Nullable Instant lockedUntil;

    @Column
    private @Nullable LocalDate expiresOn;

    @Column(insertable = false, updatable = false)
    private @Nullable Instant lastLoginAt;

    @Column
    private @Nullable String pendingEmail;

    @Enumerated(EnumType.STRING)
    @Column(insertable = false, updatable = false)
    private @Nullable AdminLinkMailStatus linkMailStatus;

    protected AdminUserEntity() {
        this.webauthnUserHandle = new byte[0];
        this.username = "";
        this.displayName = "";
        this.status = AdminAccountStatus.PENDING;
    }

    /**
     * 설정 대기 상태의 새 계정.
     */
    public AdminUserEntity(byte[] webauthnUserHandle, String username, String displayName, @Nullable String email,
            long adminRoleId, @Nullable LocalDate expiresOn) {
        this.webauthnUserHandle = webauthnUserHandle.clone();
        this.username = username;
        this.displayName = displayName;
        this.email = email;
        this.adminRoleId = adminRoleId;
        this.expiresOn = expiresOn;
        this.status = AdminAccountStatus.PENDING;
    }

    /**
     * 저장된 계정의 id.
     */
    public long requiredId() {
        Long id = getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 계정입니다");
        }
        return id;
    }

    public byte[] getWebauthnUserHandle() {
        return webauthnUserHandle.clone();
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public @Nullable String getEmail() {
        return email;
    }

    public @Nullable Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public long getAdminRoleId() {
        return adminRoleId;
    }

    public AdminAccountStatus getStatus() {
        return status;
    }

    public int getFailedLoginCount() {
        return failedLoginCount;
    }

    public @Nullable Instant getLockedUntil() {
        return lockedUntil;
    }

    public @Nullable LocalDate getExpiresOn() {
        return expiresOn;
    }

    public @Nullable Instant getLastLoginAt() {
        return lastLoginAt;
    }

    /**
     * 잠금이 아직 풀리지 않았는지.
     */
    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    /**
     * 사용 기간이 지났는지. 기간의 마지막 날(한국 시간)까지는 쓸 수 있다.
     */
    public boolean isExpired(Clock clock) {
        return expiresOn != null && KstTime.today(clock)
                .isAfter(expiresOn);
    }

    public void changeProfile(String newDisplayName, @Nullable String newEmail, @Nullable LocalDate newExpiresOn) {
        if (newEmail == null || !newEmail.equals(email)) {
            this.emailVerifiedAt = null;
            this.pendingEmail = null;
        }
        this.displayName = newDisplayName;
        this.email = newEmail;
        this.expiresOn = newExpiresOn;
    }

    /**
     * 사용 기간 제한을 없앤다.
     */
    public void clearExpiry() {
        this.expiresOn = null;
    }

    /**
     * 사용 기한을 당긴다. 지금 기한이 그 날이거나 더 이르면 그대로 둔다.
     *
     * @return 당겼는지
     */
    public boolean shortenExpiry(LocalDate newExpiresOn) {
        if (expiresOn != null && !newExpiresOn.isBefore(expiresOn)) {
            return false;
        }
        this.expiresOn = newExpiresOn;
        return true;
    }

    public @Nullable String getPendingEmail() {
        return pendingEmail;
    }

    public @Nullable AdminLinkMailStatus getLinkMailStatus() {
        return linkMailStatus;
    }

    /**
     * 확인을 기다리는 새 주소를 적는다. 확인 링크를 누르기 전에는 {@code email}이 바뀌지 않는다.
     */
    public void requestEmailChange(String newEmail) {
        this.pendingEmail = newEmail;
    }

    /**
     * 확인 링크를 눌렀다. 기다리던 새 주소가 있으면 그 주소로 바꾸고, 없으면 지금 주소를 확인한 것으로 적는다.
     *
     * @return 바뀌기 전의 주소. 주소가 바뀌지 않았으면 {@code null}
     */
    public @Nullable String confirmEmail(Instant at) {
        String previous = null;
        if (pendingEmail != null) {
            if (!pendingEmail.equals(email)) {
                previous = email;
            }
            this.email = pendingEmail;
            this.pendingEmail = null;
        }
        this.emailVerifiedAt = at;
        return previous;
    }

    public void changeRole(long newRoleId) {
        this.adminRoleId = newRoleId;
    }

    public void changeStatus(AdminAccountStatus newStatus) {
        this.status = newStatus;
    }

    public void markEmailVerified(Instant at) {
        this.emailVerifiedAt = at;
    }
}
