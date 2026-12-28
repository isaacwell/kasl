package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * 계정의 패스키 관리: 목록, 이름 변경, 삭제, 일시 중지와 해제.
 *
 * <ul>
 * <li>쓸 수 있는(일시 중지하지 않은) 패스키가 하나는 남아야 한다. 다른 패스키가 없거나 모두 일시 중지돼 있으면 지우거나 일시 중지할 수 없다(로그인 수단이 없어진다).
 * <li>패스키를 지우거나 일시 중지하면 <b>그 패스키로 로그인한 세션을 끝낸다</b>. 다른 패스키로 만든 세션은 유지된다.
 * <li>삭제와 일시 중지는 다시 적용 기록에 남긴다.
 * </ul>
 *
 * <p>
 * 모든 메소드는 계정 id를 함께 받아, 그 계정의 패스키가 아니면 없는 것으로 답한다. 패스키 등록은 패스키 응답의 검증이 필요해 로그인·설정 API가 맡는다.
 */
@Transactional
public class AdminPasskeys {

    private static final int MAX_NAME_LENGTH = 50;

    private final AdminCredentialRepository credentials;

    private final AdminSessions sessions;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final ApplicationEventPublisher events;

    private final Clock clock;

    /**
     * @param credentials
     *            패스키 저장소
     * @param sessions
     *            세션 종료 도구
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param events
     *            보안 알림 이벤트를 내는 곳
     * @param clock
     *            현재 시각의 출처
     */
    public AdminPasskeys(AdminCredentialRepository credentials, AdminSessions sessions, AuditLog auditLog,
            ReplayLog replayLog, ApplicationEventPublisher events, Clock clock) {
        this.credentials = credentials;
        this.sessions = sessions;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.events = events;
        this.clock = clock;
    }

    /**
     * 패스키 이름을 다듬어 돌려준다.
     *
     * @throws InvalidInputException
     *             비었거나 너무 길 때
     */
    public static String requireName(@Nullable String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty()) {
            throw InvalidInputException.of("name", "kasl.auth.error.required");
        }
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw InvalidInputException.of("name", "kasl.auth.error.too-long", MAX_NAME_LENGTH);
        }
        return trimmed;
    }

    /**
     * 계정의 패스키(등록한 순서).
     *
     * @param currentCredentialId
     *            지금 세션을 만든 패스키의 id. 모르면 {@code null}
     */
    @Transactional(readOnly = true)
    public List<AdminPasskey> list(long adminUserId, @Nullable Long currentCredentialId) {
        return credentials.findByAdminUserIdOrderByIdAsc(adminUserId)
                .stream()
                .map(credential -> toPasskey(credential, currentCredentialId))
                .toList();
    }

    /**
     * 패스키의 이름을 바꾼다.
     */
    public AdminPasskey rename(long adminUserId, long passkeyId, String name) {
        String checkedName = requireName(name);
        AdminCredentialEntity credential = find(adminUserId, passkeyId);
        credential.rename(checkedName);
        auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_RENAME)
                .target(AuthSupport.TARGET_CREDENTIAL, passkeyId, checkedName)
                .build());
        return toPasskey(credential, null);
    }

    /**
     * 패스키를 지우고 그 패스키로 로그인한 세션을 끝낸다.
     *
     * @throws ConflictException
     *             마지막 패스키이거나, 다른 패스키가 모두 일시 중지돼 있을 때
     */
    public void delete(long adminUserId, long passkeyId) {
        AdminCredentialEntity credential = find(adminUserId, passkeyId);
        if (credentials.countByAdminUserId(adminUserId) <= 1) {
            throw new ConflictException("kasl.auth.error.last-passkey");
        }
        requireAnotherUsable(adminUserId, passkeyId);
        credentials.delete(credential);
        int ended = sessions.terminateByCredential(adminUserId, passkeyId);
        replayLog.record(AuthSupport.REPLAY_CREDENTIAL_DELETE,
                ReplayTarget.of(AuthSupport.TARGET_CREDENTIAL, passkeyId), Map.of("adminUserId", adminUserId));
        auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_DELETE)
                .target(AuthSupport.TARGET_CREDENTIAL, passkeyId, credential.getName())
                .detail("admin_user_id", adminUserId)
                .detail("sessions_ended", ended)
                .build());
        events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.PASSKEY_DELETED, adminUserId,
                clock.instant(), null));
    }

    /**
     * 패스키를 일시 중지하고 그 패스키로 로그인한 세션을 끝낸다. 잃어버렸거나 도난당한 기기를 바로 막는 데 쓴다. 본인에게 알린다.
     *
     * @throws ConflictException
     *             쓸 수 있는 패스키가 이것 하나뿐일 때
     */
    public AdminPasskey suspend(long adminUserId, long passkeyId) {
        AdminCredentialEntity credential = find(adminUserId, passkeyId);
        if (credential.getSuspendedAt() != null) {
            return toPasskey(credential, null);
        }
        requireAnotherUsable(adminUserId, passkeyId);
        Instant now = clock.instant();
        credential.suspend(now);
        int ended = sessions.terminateByCredential(adminUserId, passkeyId);
        replayLog.record(AuthSupport.REPLAY_CREDENTIAL_SUSPEND,
                ReplayTarget.of(AuthSupport.TARGET_CREDENTIAL, passkeyId), Map.of("adminUserId", adminUserId));
        auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_SUSPEND)
                .target(AuthSupport.TARGET_CREDENTIAL, passkeyId, credential.getName())
                .detail("admin_user_id", adminUserId)
                .detail("sessions_ended", ended)
                .build());
        events.publishEvent(new AdminSecurityEvent(AdminSecurityEvent.Type.PASSKEY_SUSPENDED, adminUserId, now, null));
        return toPasskey(credential, null);
    }

    /**
     * 일시 중지를 푼다.
     */
    public AdminPasskey resume(long adminUserId, long passkeyId) {
        AdminCredentialEntity credential = find(adminUserId, passkeyId);
        if (credential.getSuspendedAt() == null) {
            return toPasskey(credential, null);
        }
        credential.resume();
        auditLog.record(AuditEntry.builder(AuthAuditAction.PASSKEY_RESUME)
                .target(AuthSupport.TARGET_CREDENTIAL, passkeyId, credential.getName())
                .detail("admin_user_id", adminUserId)
                .build());
        return toPasskey(credential, null);
    }

    private AdminCredentialEntity find(long adminUserId, long passkeyId) {
        return credentials.findById(passkeyId)
                .filter(credential -> credential.getAdminUserId() == adminUserId)
                .orElseThrow(NotFoundException::new);
    }

    /** 이 패스키 말고 일시 중지하지 않은 패스키가 하나는 있어야 한다. */
    private void requireAnotherUsable(long adminUserId, long passkeyId) {
        boolean another = credentials.findByAdminUserIdOrderByIdAsc(adminUserId)
                .stream()
                .anyMatch(other -> other.requiredId() != passkeyId && other.getSuspendedAt() == null);
        if (!another) {
            throw new ConflictException("kasl.auth.error.last-passkey");
        }
    }

    private static AdminPasskey toPasskey(AdminCredentialEntity credential, @Nullable Long currentCredentialId) {
        long id = credential.requiredId();
        return new AdminPasskey(id, credential.getName(), credential.getCreatedAt(), credential.getLastUsedAt(),
                credential.getSuspendedAt() != null, credential.isBackupEligible(),
                currentCredentialId != null && currentCredentialId == id);
    }
}
