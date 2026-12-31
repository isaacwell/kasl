package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminPermission;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.internal.ReplayReview;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 인증 영역의 다시 적용 처리기 ({@code docs/manual/operator/06-backup-restore.md} "다시 적용 순서").
 *
 * <p>
 * 복원된 DB는 백업 시점의 것이라, 그 뒤에 중지한 계정과 지운 패스키가 되살아나 있다. 계정 정지, 역할 변경, 사용 기한을 당긴 변경, 역할의 권한 축소, 패스키 삭제·일시 중지, 재설정 링크 발급(기존
 * 패스키 무효), 링크 취소, 복구 코드 사용·무효를 기록대로 다시 적용한다. 권한을 넓히는 변경(재개, 기한 연장, 권한 추가)은 기록되지 않으므로 다시 적용하지도 않는다.
 *
 * <p>
 * 이미 닫힌 계정이어도 복원으로 되살아난 세션을 끝냈으면 "적용"으로 보고한다: 건너뛴 처리기는 저장한 것이 없어야 한다.
 *
 * <p>
 * 기록대로 적용할 수 없으면 더 닫힌 쪽으로 처리한다: 바꿀 역할이 복원된 DB에 없으면 그 계정을 중지한다. 처리기는 여러 번 실행해도 결과가 같다. 감사 기록은 남기지 않는다(원래 작업의 기록이 복원된 감사
 * 로그나 내보낸 파일에 있고, 실행 자체는 서버 명령의 기록으로 남는다).
 */
public class AuthReplayHandlers {

    private final AdminUserRepository users;

    private final AdminRoleRepository roles;

    private final AdminRolePermissionRepository permissions;

    private final AdminCredentialRepository credentials;

    private final AdminTokens tokens;

    private final AdminSessions sessions;

    private final Clock clock;

    private final JdbcClient jdbcClient;

    /**
     * @param users
     *            계정 저장소
     * @param roles
     *            역할 저장소
     * @param permissions
     *            권한 저장소
     * @param credentials
     *            패스키 저장소
     * @param tokens
     *            링크 토큰
     * @param sessions
     *            세션 종료 도구
     * @param clock
     *            현재 시각의 출처
     * @param jdbcClient
     *            DB 연결(복구 코드)
     */
    public AuthReplayHandlers(AdminUserRepository users, AdminRoleRepository roles,
            AdminRolePermissionRepository permissions, AdminCredentialRepository credentials, AdminTokens tokens,
            AdminSessions sessions, Clock clock, JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
        this.users = users;
        this.roles = roles;
        this.permissions = permissions;
        this.credentials = credentials;
        this.tokens = tokens;
        this.sessions = sessions;
        this.clock = clock;
    }

    /** 계정 정지를 다시 적용한다. */
    public ReplayHandler accountSuspend() {
        return handler(AuthSupport.REPLAY_ACCOUNT_SUSPEND, this::suspendAccount);
    }

    /** 역할 변경을 다시 적용한다. 바꿀 역할이 없으면 계정을 중지한다. */
    public ReplayHandler accountRoleChange() {
        return handler(AuthSupport.REPLAY_ACCOUNT_ROLE_CHANGE, this::changeRole);
    }

    /** 사용 기한을 당긴 변경을 다시 적용한다. 지금 기한이 더 이르면 그대로 둔다. */
    public ReplayHandler accountExpiry() {
        return handler(AuthSupport.REPLAY_ACCOUNT_EXPIRY, this::shortenExpiry);
    }

    /** 재설정 링크 발급(기존 패스키와 세션 무효)을 다시 적용한다. 새 링크는 관리자나 운영자가 다시 발급한다. */
    public ReplayHandler accountReset() {
        return handler(AuthSupport.REPLAY_ACCOUNT_RESET, this::resetAccount);
    }

    /** 역할의 권한 축소를 다시 적용한다. */
    public ReplayHandler rolePermissionRevoke() {
        return handler(AuthSupport.REPLAY_ROLE_PERMISSION_REVOKE, this::revokePermissions);
    }

    /** 패스키 삭제를 다시 적용한다. */
    public ReplayHandler credentialDelete() {
        return handler(AuthSupport.REPLAY_CREDENTIAL_DELETE, this::deleteCredential);
    }

    /** 패스키 일시 중지를 다시 적용한다. */
    public ReplayHandler credentialSuspend() {
        return handler(AuthSupport.REPLAY_CREDENTIAL_SUSPEND, this::suspendCredential);
    }

    /** 링크 토큰 취소를 다시 적용한다. 그 계정의 쓰지 않은 토큰을 모두 취소한다. */
    public ReplayHandler tokenRevoke() {
        return handler(AuthSupport.REPLAY_TOKEN_REVOKE, this::revokeTokens);
    }

    /** 복구 코드 사용을 다시 적용한다. 복원으로 되살아난 코드를 다시 쓴 것으로 적는다. */
    public ReplayHandler recoveryCodeUse() {
        return handler(AuthSupport.REPLAY_RECOVERY_CODE_USE, this::useRecoveryCode);
    }

    /** 복구 코드 전체 무효(재발급, 재설정)를 다시 적용한다. 새 코드는 복원되지 않으므로 본인이 다시 발급한다. */
    public ReplayHandler recoveryCodeRevoke() {
        return handler(AuthSupport.REPLAY_RECOVERY_CODE_REVOKE, this::revokeRecoveryCodes);
    }

    /**
     * 다시 적용한 뒤 사용할 수 있는(중지되지 않은) 최고관리자가 하나도 남지 않으면 알린다. 앱은 마지막 최고관리자의 중지와 역할 변경을 막지만, 백업 뒤에 만들거나 다시 켠 최고관리자는 복원으로 사라져 그
     * 전에 있던 최고관리자의 중지만 다시 적용될 수 있다. 어느 중지를 되돌릴지는 사람이 정해야 하므로 저절로 켜지 않는다.
     */
    public ReplayReview superAdminReview() {
        return this::reviewSuperAdmins;
    }

    private void reviewSuperAdmins(ReplayReport report, OpsInvocation invocation) {
        Optional<Long> superRole = roles.findBySystemTrue()
                .map(AdminRoleEntity::requiredId);
        if (superRole.isEmpty() || users.count() == 0) {
            return;
        }
        long superRoleId = superRole.get();
        Set<Long> usable = new HashSet<>();
        for (AdminUserEntity user : users.findByAdminRoleId(superRoleId)) {
            if (user.getStatus() != AdminAccountStatus.DISABLED) {
                usable.add(user.requiredId());
            }
        }
        List<ReplayRecord> removing = report.dryRun() ? simulate(report, superRoleId, usable) : List.of();
        if (!usable.isEmpty()) {
            return;
        }
        if (!report.dryRun()) {
            invocation.println("kasl.ops.replay.no-super-admin");
            return;
        }
        invocation.println("kasl.ops.replay.no-super-admin-dry-run", removing.stream()
                .map(ReplayRecord::id)
                .collect(Collectors.joining(",")));
    }

    /** 적용 예정인 기록을 차례로 따라가며 남는 최고관리자를 셈하고, 최고관리자를 줄이는 기록을 돌려준다. */
    private List<ReplayRecord> simulate(ReplayReport report, long superRoleId, Set<Long> usable) {
        Set<Long> disabled = new HashSet<>();
        List<ReplayRecord> removing = new ArrayList<>();
        for (ReplayReport.Outcome outcome : report.outcomes()) {
            ReplayRecord record = outcome.record();
            boolean suspend = AuthSupport.REPLAY_ACCOUNT_SUSPEND.equals(record.kind());
            boolean roleChange = AuthSupport.REPLAY_ACCOUNT_ROLE_CHANGE.equals(record.kind());
            if (outcome.status() != ReplayStatus.PLANNED || (!suspend && !roleChange)) {
                continue;
            }
            Optional<AdminUserEntity> user = findUser(record);
            if (user.isEmpty()) {
                continue;
            }
            long userId = user.get()
                    .requiredId();
            Long roleId = suspend
                    ? null
                    : longValue(record.payload()
                            .get("roleId"));
            if (roleId == null || !roles.existsById(roleId)) {
                disabled.add(userId);
            } else if (roleId == superRoleId && !disabled.contains(userId) && user.get()
                    .getStatus() != AdminAccountStatus.DISABLED) {
                usable.add(userId);
                continue;
            }
            if (usable.remove(userId)) {
                removing.add(record);
            }
        }
        return removing;
    }

    private ReplayResult revokeTokens(ReplayRecord record) {
        Optional<AdminUserEntity> found = findUser(record);
        if (found.isEmpty()) {
            return ReplayResult.skipped("계정 없음");
        }
        int revoked = tokens.revokeAll(found.get()
                .requiredId());
        return revoked == 0 ? ReplayResult.skipped("취소할 토큰 없음") : ReplayResult.applied();
    }

    private ReplayResult useRecoveryCode(ReplayRecord record) {
        Long codeId = longValue(record.target()
                .id());
        if (codeId == null) {
            return ReplayResult.skipped("복구 코드 없음");
        }
        int updated = jdbcClient
                .sql("UPDATE kasl.admin_recovery_code SET used_at = :now WHERE id = :id AND used_at IS NULL")
                .param("now", Timestamp.from(clock.instant()))
                .param("id", codeId)
                .update();
        return updated == 0 ? ReplayResult.skipped("없거나 이미 쓴 복구 코드") : ReplayResult.applied();
    }

    private ReplayResult revokeRecoveryCodes(ReplayRecord record) {
        Long userId = longValue(record.target()
                .id());
        if (userId == null) {
            return ReplayResult.skipped("계정 없음");
        }
        int removed = jdbcClient.sql("DELETE FROM kasl.admin_recovery_code WHERE admin_user_id = :id")
                .param("id", userId)
                .update();
        return removed == 0 ? ReplayResult.skipped("복구 코드 없음") : ReplayResult.applied();
    }

    private ReplayResult suspendAccount(ReplayRecord record) {
        Optional<AdminUserEntity> found = findUser(record);
        if (found.isEmpty()) {
            return ReplayResult.skipped("계정 없음");
        }
        AdminUserEntity user = found.get();
        int ended = sessions.terminateAll(user.requiredId());
        if (user.getStatus() == AdminAccountStatus.DISABLED) {
            return ended > 0 ? ReplayResult.applied() : ReplayResult.skipped("이미 정지됨");
        }
        disable(user);
        return ReplayResult.applied();
    }

    private ReplayResult changeRole(ReplayRecord record) {
        Optional<AdminUserEntity> found = findUser(record);
        if (found.isEmpty()) {
            return ReplayResult.skipped("계정 없음");
        }
        AdminUserEntity user = found.get();
        Long roleId = longValue(record.payload()
                .get("roleId"));
        int ended = sessions.terminateAll(user.requiredId());
        if (roleId == null || !roles.existsById(roleId)) {
            // 바꿀 역할이 복원된 DB에 없다. 옛 역할로 두는 대신 계정을 중지한다.
            disable(user);
            return ReplayResult.appliedClosed("바꿀 역할이 없어 계정을 정지함");
        }
        if (user.getAdminRoleId() == roleId) {
            return ended > 0 ? ReplayResult.applied() : ReplayResult.skipped("이미 그 역할임");
        }
        user.changeRole(roleId);
        if (roles.findBySystemTrue()
                .filter(role -> role.requiredId() == roleId)
                .isPresent()) {
            // 최고관리자에게는 사용 기한을 두지 않는다. 역할을 바꾸기 전에 없앤 기한이 복원으로 되살아났을 수 있다.
            user.clearExpiry();
        }
        return ReplayResult.applied();
    }

    private ReplayResult shortenExpiry(ReplayRecord record) {
        Optional<AdminUserEntity> found = findUser(record);
        if (found.isEmpty()) {
            return ReplayResult.skipped("계정 없음");
        }
        AdminUserEntity user = found.get();
        if (roles.findBySystemTrue()
                .filter(role -> role.requiredId() == user.getAdminRoleId())
                .isPresent()) {
            return ReplayResult.skipped("최고관리자에게는 사용 기한을 두지 않음");
        }
        LocalDate expiresOn = dateValue(record.payload()
                .get("expires_on"));
        if (expiresOn == null) {
            // 날짜를 읽을 수 없으면 언제까지였는지 모른다. 쓸 수 있게 두는 대신 계정을 중지한다.
            sessions.terminateAll(user.requiredId());
            disable(user);
            return ReplayResult.appliedClosed("사용 기한을 읽을 수 없어 계정을 정지함");
        }
        return user.shortenExpiry(expiresOn)
                ? ReplayResult.applied()
                : ReplayResult.skipped("이미 그 기한이거나 더 이름");
    }

    private ReplayResult resetAccount(ReplayRecord record) {
        Optional<AdminUserEntity> found = findUser(record);
        if (found.isEmpty()) {
            return ReplayResult.skipped("계정 없음");
        }
        AdminUserEntity user = found.get();
        long userId = user.requiredId();
        credentials.deleteAll(credentials.findByAdminUserIdOrderByIdAsc(userId));
        tokens.revokeAll(userId);
        sessions.terminateAll(userId);
        if (user.getStatus() == AdminAccountStatus.ACTIVE) {
            user.changeStatus(AdminAccountStatus.PENDING);
        }
        return ReplayResult.applied();
    }

    private ReplayResult revokePermissions(ReplayRecord record) {
        Long roleId = longValue(record.target()
                .id());
        if (roleId == null || !roles.existsById(roleId)) {
            return ReplayResult.skipped("역할 없음");
        }
        Set<String> removed = new HashSet<>();
        if (record.payload()
                .get("removed") instanceof List<?> values) {
            for (Object value : values) {
                removed.add(String.valueOf(value));
            }
        }
        int deleted = 0;
        for (AdminRolePermissionEntity row : permissions.findByAdminRoleId(roleId)) {
            AdminPermission permission = row.toPermission();
            if (removed.contains(permission.toString())) {
                permissions.delete(row);
                deleted++;
            }
        }
        int ended = sessions.terminateByRole(roleId);
        return deleted == 0 && ended == 0 ? ReplayResult.skipped("이미 없는 권한") : ReplayResult.applied();
    }

    private ReplayResult deleteCredential(ReplayRecord record) {
        Optional<AdminCredentialEntity> found = findCredential(record);
        if (found.isEmpty()) {
            return ReplayResult.skipped("패스키 없음");
        }
        AdminCredentialEntity credential = found.get();
        sessions.terminateByCredential(credential.getAdminUserId(), credential.requiredId());
        credentials.delete(credential);
        return ReplayResult.applied();
    }

    private ReplayResult suspendCredential(ReplayRecord record) {
        Optional<AdminCredentialEntity> found = findCredential(record);
        if (found.isEmpty()) {
            return ReplayResult.skipped("패스키 없음");
        }
        AdminCredentialEntity credential = found.get();
        int ended = sessions.terminateByCredential(credential.getAdminUserId(), credential.requiredId());
        if (credential.getSuspendedAt() != null) {
            return ended > 0 ? ReplayResult.applied() : ReplayResult.skipped("이미 일시 중지됨");
        }
        credential.suspend(clock.instant());
        return ReplayResult.applied();
    }

    private void disable(AdminUserEntity user) {
        user.changeStatus(AdminAccountStatus.DISABLED);
        tokens.revokeAll(user.requiredId());
    }

    private Optional<AdminUserEntity> findUser(ReplayRecord record) {
        Long id = longValue(record.target()
                .id());
        return id == null ? Optional.empty() : users.findById(id);
    }

    private Optional<AdminCredentialEntity> findCredential(ReplayRecord record) {
        Long id = longValue(record.target()
                .id());
        return id == null ? Optional.empty() : credentials.findById(id);
    }

    private static @Nullable Long longValue(@Nullable Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text) {
            try {
                return Long.valueOf(text);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private static @Nullable LocalDate dateValue(@Nullable Object value) {
        if (value instanceof String text) {
            try {
                return LocalDate.parse(text);
            } catch (DateTimeParseException e) {
                return null;
            }
        }
        return null;
    }

    private static ReplayHandler handler(String kind, Function<ReplayRecord, ReplayResult> apply) {
        return new ReplayHandler() {

            @Override
            public String kind() {
                return kind;
            }

            @Override
            public ReplayResult apply(ReplayRecord record) {
                return apply.apply(record);
            }
        };
    }
}
