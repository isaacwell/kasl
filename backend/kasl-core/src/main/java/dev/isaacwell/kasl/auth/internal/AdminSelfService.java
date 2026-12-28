package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminTokenKind;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인한 관리자가 자기 계정에 하는 일 가운데 링크와 메일이 끼는 것: 기기 추가 링크, 이메일 변경과 확인, 내 로그인 기록.
 *
 * <p>
 * 링크의 토큰 원문은 돌려주는 값에만 있다. 받은 쪽이 화면에 한 번 보여 주거나(기기 추가) 메일로 보내고(이메일 확인) 버린다.
 */
@Transactional
public class AdminSelfService {

    private final AdminUserRepository users;

    private final AdminTokens tokens;

    private final AdminMails mails;

    private final AuditLog auditLog;

    private final Clock clock;

    private final AuthSettings settings;

    /**
     * @param users
     *            계정 저장소
     * @param tokens
     *            링크 토큰
     * @param mails
     *            알림 메일
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     * @param settings
     *            인증 설정
     */
    public AdminSelfService(AdminUserRepository users, AdminTokens tokens, AdminMails mails, AuditLog auditLog,
            Clock clock, AuthSettings settings) {
        this.users = users;
        this.tokens = tokens;
        this.mails = mails;
        this.auditLog = auditLog;
        this.clock = clock;
        this.settings = settings;
    }

    /**
     * 10분짜리 일회용 기기 추가 링크를 발급한다. 앞서 발급한 기기 추가 링크는 취소된다.
     *
     * @return 화면에 보여 줄 링크(QR 코드에 넣는다)
     */
    public DeviceLink issueDeviceLink(long adminUserId) {
        AdminUserEntity user = find(adminUserId);
        tokens.revokeKind(adminUserId, AdminTokenKind.ADD_DEVICE);
        AdminTokens.Issued issued = tokens.issue(adminUserId, AdminTokenKind.ADD_DEVICE,
                AuthSettings.DEVICE_LINK_VALIDITY);
        // 링크와 토큰은 기록하지 않는다.
        auditLog.record(AuditEntry.builder(AuthAuditAction.DEVICE_LINK_ISSUE)
                .target(AuthSupport.TARGET_ADMIN, adminUserId, user.getUsername())
                .detail("expires_at", issued.expiresAt()
                        .toString())
                .build());
        return new DeviceLink(settings.deviceUrl(issued.token()), issued.expiresAt());
    }

    /**
     * 이메일 변경을 요청한다. 새 주소는 확인 링크를 누를 때까지 "확인을 기다리는 주소"로만 둔다. 지금 주소와 같은 값을 주면 지금 주소의 확인 메일을 다시 보내는 것이 된다.
     *
     * @return 새 주소로 보낼 확인 메일의 값
     */
    public EmailVerification requestEmailChange(long adminUserId, @Nullable String email) {
        AdminUserEntity user = find(adminUserId);
        String address = AdminAccounts.requireEmail(email);
        user.requestEmailChange(address);
        return issueVerification(user, address);
    }

    /**
     * 계정의 지금 이메일 주소를 확인하는 메일의 값을 만든다(최고관리자가 다른 계정의 주소를 고쳤을 때).
     *
     * @throws NotFoundException
     *             계정이나 주소가 없을 때
     */
    public EmailVerification issueVerificationForCurrentEmail(long adminUserId) {
        AdminUserEntity user = find(adminUserId);
        String address = user.getEmail();
        if (address == null) {
            throw new NotFoundException();
        }
        return issueVerification(user, address);
    }

    /**
     * 이메일 확인 링크를 눌렀다. 기다리던 새 주소가 있으면 그 주소로 바꾸고 옛 주소와 새 주소에 알린다. 없으면 지금 주소를 확인한 것으로 적는다.
     *
     * @param ip
     *            링크를 연 곳의 IP
     * @throws NotFoundException
     *             토큰을 쓸 수 없을 때
     */
    public void verifyEmail(String token, @Nullable String ip) {
        AdminTokenEntity found = tokens.findUsable(token, Set.of(AdminTokenKind.EMAIL_VERIFY))
                .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
        AdminUserEntity user = users.findById(found.getAdminUserId())
                .filter(candidate -> candidate.getStatus() != AdminAccountStatus.DISABLED)
                .orElseThrow(() -> new NotFoundException("kasl.auth.error.link-invalid"));
        Instant now = clock.instant();
        boolean previousVerified = user.getEmailVerifiedAt() != null;
        String previous = user.confirmEmail(now);
        String current = user.getEmail();
        if (current == null) {
            throw new NotFoundException("kasl.auth.error.link-invalid");
        }
        found.markUsed(now);
        auditLog.record(AuditEntry.builder(AuthAuditAction.EMAIL_VERIFY)
                .actor(AuditActor.admin(user.requiredId(), user.getUsername()))
                .target(AuthSupport.TARGET_ADMIN, user.requiredId(), user.getUsername())
                .detail("changed", previous != null)
                .build());
        if (previous != null) {
            mails.emailChanged(user.getUsername(), previous, previousVerified, current, now, ip);
        }
    }

    /**
     * 내 로그인 기록: 로그인 성공과 실패(최신 순). 감사 로그에서 이 계정의 것만 읽는다.
     */
    @Transactional(readOnly = true)
    public PageResponse<LoginRecord> loginHistory(long adminUserId, PageRequestParams page) {
        AuditLogQuery query = AuditLogQuery.builder()
                .action(AuthAuditAction.LOGIN)
                .action(AuthAuditAction.LOGIN_FAILURE)
                .target(AuthSupport.TARGET_ADMIN, adminUserId)
                .build();
        Page<AuditRecord> found = auditLog.find(query, page.toPageable(Sort.unsorted()));
        return PageResponse.of(found.map(AdminSelfService::toLoginRecord));
    }

    private EmailVerification issueVerification(AdminUserEntity user, String address) {
        long userId = user.requiredId();
        tokens.revokeKind(userId, AdminTokenKind.EMAIL_VERIFY);
        AdminTokens.Issued issued = tokens.issue(userId, AdminTokenKind.EMAIL_VERIFY,
                AuthSettings.EMAIL_VERIFY_VALIDITY);
        // 주소와 토큰은 기록하지 않는다.
        auditLog.record(AuditEntry.builder(AuthAuditAction.EMAIL_CHANGE_REQUEST)
                .target(AuthSupport.TARGET_ADMIN, userId, user.getUsername())
                .detail("expires_at", issued.expiresAt()
                        .toString())
                .build());
        return new EmailVerification(user.getUsername(), address, issued.token(),
                settings.verifyEmailUrl(issued.token()), issued.expiresAt());
    }

    private AdminUserEntity find(long adminUserId) {
        return users.findById(adminUserId)
                .orElseThrow(NotFoundException::new);
    }

    private static LoginRecord toLoginRecord(AuditRecord record) {
        boolean success = record.action()
                .equals(AuthAuditAction.LOGIN.code());
        Object reason = record.detail()
                .get("reason");
        return new LoginRecord(record.occurredAt(), success, record.ip(),
                success || reason == null ? null : AdminLoginFailureReason.fromCode(reason.toString()));
    }

    /**
     * 기기 추가 링크.
     *
     * @param url
     *            새 기기에서 열 주소({@code <관리자 주소>/device#<토큰>}). QR 코드에 넣는다
     * @param expiresAt
     *            기한(발급한 때부터 10분)
     */
    public record DeviceLink(String url, Instant expiresAt) {

        /**
         * 링크가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "DeviceLink[url=****, expiresAt=" + expiresAt + "]";
        }
    }

    /**
     * 로그인 기록 한 줄.
     *
     * @param at
     *            시각
     * @param success
     *            성공했는지
     * @param ip
     *            방문자 IP
     * @param reason
     *            실패 사유. 성공이면 {@code null}. 값마다의 문구는 화면이 둔다
     */
    public record LoginRecord(Instant at, boolean success, @Nullable String ip,
            @Nullable AdminLoginFailureReason reason) {
    }
}
