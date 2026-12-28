package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.PasskeyRelyingParty.AssertionCheck;
import dev.isaacwell.kasl.auth.PasskeyRelyingParty.StoredPasskey;
import dev.isaacwell.kasl.auth.PasskeyRelyingParty;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberMe;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasskeyView;
import dev.isaacwell.kasl.member.internal.MemberExceptions.LoginFailedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 회원의 선택 패스키: 등록, 목록, 삭제, 패스키 로그인.
 *
 * <p>
 * 검증은 코어의 {@link PasskeyRelyingParty}(관리자와 같은 검증기)가 하고, 여기서는 회원 계정과 잇는 일만 한다.
 *
 * <ul>
 * <li><b>등록</b>은 로그인한 회원이 지금 비밀번호를 다시 넣어야 시작된다(켜 둔 세션을 훔친 사람이 자기 인증기를 붙이지 못하게). 2단계 로그인을 켠 회원은 지금 이메일로 받은 코드나 등록한 패스키로
 * 한 번 더 확인한다({@link MemberSecondChecks}).
 * <li><b>로그인</b>은 이메일 없이 시작한다(찾을 수 있는 패스키). 실패는 사유와 관계없이 비밀번호 로그인과 같은 401 {@code login-failed}다. 보낸 패스키가 등록되어 있지 않을 때만
 * {@code unknownCredential} 표시를 더한다(화면이 기기에 남은 패스키를 지우는 방법을 안내하게).
 * <li>challenge는 코어의 세션에 하나만 두고 꺼내는 순간 지운다. 용도와 대상 회원을 함께 적는다.
 * <li>서명 횟수가 되감긴 패스키(복제 의심)는 바로 지우고 감사 로그에 남긴다.
 * <li>등록과 삭제는 본인에게 메일로 알린다.
 * </ul>
 */
public class MemberPasskeys {

    /** 회원 한 명이 등록할 수 있는 패스키 수. */
    public static final int MAX_PASSKEYS = 5;

    private static final String SESSION_ATTRIBUTE = "kasl.member.passkey";

    private static final String PURPOSE_REGISTER = "register";

    private static final String PURPOSE_LOGIN = "login";

    /** 로그인의 두 번째 확인. */
    static final String PURPOSE_TWO_STEP = "two-step";

    private static final int USER_HANDLE_BYTES = 32;

    private static final int NAME_MAX = 50;

    private static final String COLUMNS = """
            id, member_id, credential_id, public_key, aaguid, sign_count,
            uv_initialized, backup_eligible, backup_state, name, created_at, last_used_at
            """;

    private final PasskeyRelyingParty relyingParty;

    private final MemberAccounts accounts;

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param relyingParty
     *            코어의 패스키 검증
     * @param accounts
     *            회원 서비스(비밀번호 확인, 세션 시작)
     * @param jdbcClient
     *            DB 접근
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberPasskeys(PasskeyRelyingParty relyingParty, MemberAccounts accounts, JdbcClient jdbcClient,
            AuditLog auditLog, TransactionTemplate transaction, Clock clock) {
        this.relyingParty = relyingParty;
        this.accounts = accounts;
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- 등록 ----

    /**
     * 등록 옵션을 만든다.
     *
     * @param confirmed
     *            본인임을 확인한 것. 저장할 때 2단계 로그인을 켠 회원이면 한 번 더 확인했는지 다시 본다({@link #register})
     * @throws ConflictException
     *             이미 한도만큼 등록했을 때
     */
    Map<String, Object> registrationOptions(MemberSecondChecks.Confirmed confirmed, HttpServletRequest request) {
        MemberRow member = confirmed.member();
        requireRoom(member.id());
        byte[] userHandle = userHandle(member.id());
        byte[] challenge = start(request, PURPOSE_REGISTER, member.id(), confirmed.twice());
        // 인증기에 보이는 이름은 닉네임이다. 이메일을 넣지 않는다(공용 기기의 계정 목록에 주소가 남는다).
        return relyingParty.creationOptions(challenge, userHandle, member.nickname(), member.nickname(),
                credentials(member.id()).stream()
                        .map(credential -> credential.stored()
                                .credentialId())
                        .toList());
    }

    /**
     * 등록 응답을 검증하고 저장한다.
     *
     * @throws InvalidInputException
     *             응답이 검증을 통과하지 못했거나, 옵션을 받은 뒤에 2단계 로그인을 켜서 한 번 더 확인해야 할 때({@code credential}). 옵션부터 다시 받는다
     */
    public List<MemberPasskeyView> register(MemberPrincipal principal, @Nullable String name, JsonNode credential,
            HttpServletRequest request, @Nullable String ip) {
        Pending pending = consume(request, PURPOSE_REGISTER);
        if (pending == null || !pending.isFor(principal.id())) {
            throw rejected();
        }
        StoredPasskey passkey = relyingParty.verifyRegistration(pending.challenge(), credential)
                .orElseThrow(MemberPasskeys::rejected);
        String passkeyName = name == null || name.isBlank() ? "passkey" : name.strip();
        if (passkeyName.length() > NAME_MAX) {
            throw InvalidInputException.of("name", "kasl.member.error.passkey-name");
        }
        transaction.executeWithoutResult(status -> {
            MemberRow member = accounts.lockedMember(principal.id())
                    .orElseThrow(MemberPasskeys::rejected);
            if (member.twoStep() && !pending.secondChecked()) {
                throw rejected();
            }
            requireRoom(principal.id());
            if (findByCredentialId(passkey.credentialId()).isPresent()) {
                throw rejected();
            }
            long id = jdbcClient.sql("""
                    INSERT INTO kasl.member_credential (member_id, credential_id, public_key, aaguid, sign_count,
                            uv_initialized, backup_eligible, backup_state, name, created_at)
                    VALUES (:memberId, :credentialId, :publicKey, :aaguid, :signCount, :uvInitialized,
                            :backupEligible, :backupState, :name, :now)
                    RETURNING id
                    """)
                    .param("memberId", principal.id())
                    .param("credentialId", passkey.credentialId())
                    .param("publicKey", passkey.publicKey())
                    .param("aaguid", passkey.aaguid())
                    .param("signCount", passkey.signCount())
                    .param("uvInitialized", passkey.uvInitialized())
                    .param("backupEligible", passkey.backupEligible())
                    .param("backupState", passkey.backupState())
                    .param("name", passkeyName)
                    .param("now", Timestamp.from(clock.instant()))
                    .query(Long.class)
                    .single();
            auditLog.record(entry(MemberAuditAction.PASSKEY_REGISTER, principal.id()).detail("passkeyId", id)
                    .build());
            accounts.notifyLoginMethodChanged(principal.id(), "passkey-registered", null, ip);
        });
        return list(principal);
    }

    /**
     * 등록한 패스키(등록한 순서대로).
     */
    public List<MemberPasskeyView> list(MemberPrincipal principal) {
        return credentials(principal.id()).stream()
                .map(credential -> new MemberPasskeyView(credential.id(), credential.name(), credential.createdAt(),
                        credential.lastUsedAt(), credential.stored()
                                .backupState()))
                .toList();
    }

    /** 그 회원이 등록한 패스키마다의 등록 시각(등록한 순서대로). */
    List<Instant> registeredAt(long memberId) {
        return credentials(memberId).stream()
                .map(Credential::createdAt)
                .toList();
    }

    /**
     * 패스키를 지우고 본인에게 메일로 알린다. 마지막 패스키도 지울 수 있다: 가입할 때 비밀번호를 꼭 정하므로 패스키가 유일한 로그인 수단인 회원은 없다(복원 뒤에 비밀번호를 지운 회원은 메일 링크로 다시
     * 정한다).
     *
     * @throws NotFoundException
     *             이 회원의 패스키가 아닐 때
     */
    public void delete(MemberPrincipal principal, long id, @Nullable String ip) {
        transaction.executeWithoutResult(status -> {
            int deleted = jdbcClient
                    .sql("DELETE FROM kasl.member_credential WHERE id = :id AND member_id = :memberId")
                    .param("id", id)
                    .param("memberId", principal.id())
                    .update();
            if (deleted == 0) {
                throw new NotFoundException();
            }
            auditLog.record(entry(MemberAuditAction.PASSKEY_DELETE, principal.id()).detail("passkeyId", id)
                    .build());
            accounts.recordCredentialClose(principal.id(), MemberAccounts.CredentialClose.PASSKEY_DELETE,
                    Map.of("passkeyId", id));
            accounts.notifyLoginMethodChanged(principal.id(), "passkey-deleted", null, ip);
        });
    }

    // ---- 로그인 ----

    /**
     * 로그인 옵션. 이메일 없이 시작한다: 인증기가 이 사이트의 패스키를 보여 주고 사용자가 고른다.
     */
    public Map<String, Object> loginOptions(HttpServletRequest request) {
        return relyingParty.requestOptions(start(request, PURPOSE_LOGIN, null), List.of());
    }

    /**
     * 패스키로 로그인한다.
     *
     * @param keepLogin
     *            "로그인 유지"를 골랐는지
     * @throws LoginFailedException
     *             로그인하지 못했을 때(사유를 구분하지 않는다)
     */
    public MemberMe login(JsonNode credential, boolean keepLogin, HttpServletRequest request,
            HttpServletResponse response, @Nullable String ip) {
        Pending pending = consume(request, PURPOSE_LOGIN);
        if (pending == null) {
            throw failed(null, "no-challenge");
        }
        Credential found = verify(pending, credential, null, ip);
        return accounts.loginVerified(found.memberId(), MemberAccounts.METHOD_PASSKEY, null, () -> stillRegistered(found
                .id()), keepLogin, request, response, ip);
    }

    // ---- 한 번 더 확인: 로그인의 두 번째 확인, 2단계 로그인을 켠 회원이 로그인 수단을 바꾸기 전 ----

    /**
     * 한 번 더 확인하는 옵션. 이미 누구인지 아는 그 회원의 패스키만 쓸 수 있게 한다.
     *
     * @param purpose
     *            무엇을 위한 확인인지. 같은 용도로만 {@link #verifyAgain}을 통과한다
     * @throws NotFoundException
     *             등록한 패스키가 없을 때
     */
    Map<String, Object> checkOptions(long memberId, String purpose, HttpServletRequest request) {
        List<byte[]> allowed = credentials(memberId).stream()
                .map(credential -> credential.stored()
                        .credentialId())
                .toList();
        if (allowed.isEmpty()) {
            throw new NotFoundException();
        }
        return relyingParty.requestOptions(start(request, purpose, memberId), allowed);
    }

    /**
     * 한 번 더 확인하는 응답을 검증한다. 그 회원의 패스키와 같은 용도의 옵션만 받는다.
     *
     * @return 확인한 패스키의 id. 세션을 열거나 바꿀 때 {@link #stillRegistered}로 다시 본다
     * @throws LoginFailedException
     *             확인하지 못했을 때(사유를 구분하지 않는다)
     */
    long verifyAgain(long memberId, String purpose, JsonNode credential, HttpServletRequest request,
            @Nullable String ip) {
        Pending pending = consume(request, purpose);
        if (pending == null || !pending.isFor(memberId)) {
            throw failed(memberId, "no-challenge");
        }
        return verify(pending, credential, memberId, ip).id();
    }

    /**
     * 서명을 검증하고 서명 횟수를 적는다. 횟수가 되감긴 패스키는 지운다.
     *
     * @param owner
     *            이 회원의 패스키여야 할 때 그 회원. 로그인처럼 누구인지 모르면 {@code null}
     */
    private Credential verify(Pending pending, JsonNode credential, @Nullable Long owner, @Nullable String ip) {
        Optional<byte[]> credentialId = PasskeyRelyingParty.credentialId(credential);
        if (credentialId.isEmpty()) {
            throw failed(owner, "malformed");
        }
        // 관리자용 패스키나 지운 뒤 기기에 남은 패스키: 화면이 안내한다(LoginFailedException#unknownCredential)
        Credential found = findByCredentialId(credentialId.get()).orElseThrow(() -> {
            accounts.recordLoginFailure(owner, "passkey-unknown-key");
            return LoginFailedException.unknownCredential();
        });
        if (owner != null && found.memberId() != owner) {
            accounts.recordLoginFailure(owner, "two-step-other-member");
            throw new LoginFailedException();
        }
        Optional<byte[]> responseHandle = PasskeyRelyingParty.userHandle(credential);
        if (responseHandle.isPresent() && !Arrays.equals(responseHandle.get(), userHandle(found.memberId()))) {
            throw failed(found.memberId(), "user-handle");
        }
        AssertionCheck check = relyingParty.verifyAssertion(pending.challenge(), found.stored(), credential);
        if (!check.verified()) {
            if (check.signCountRegressed()) {
                // 서명 횟수가 되감겼다: 복제된 패스키일 수 있어 더 쓰지 못하게 지우고 본인에게 알린다.
                transaction.executeWithoutResult(status -> {
                    int deleted = jdbcClient.sql("DELETE FROM kasl.member_credential WHERE id = :id")
                            .param("id", found.id())
                            .update();
                    if (deleted == 0) {
                        // 동시에 온 다른 요청이 이미 지우고 알렸다
                        return;
                    }
                    auditLog.record(entry(MemberAuditAction.PASSKEY_ANOMALY, found.memberId()).detail("passkeyId",
                            found.id())
                            .build());
                    // 지운 패스키가 복원으로 되살아나지 않게 한다
                    accounts.recordCredentialClose(found.memberId(), MemberAccounts.CredentialClose.PASSKEY_DELETE,
                            Map.of("passkeyId", found.id()));
                    accounts.notifyLoginMethodChanged(found.memberId(), "passkey-anomaly", null, ip);
                });
            }
            throw failed(found.memberId(), String.valueOf(check.failure()));
        }
        transaction.executeWithoutResult(status -> jdbcClient.sql("""
                UPDATE kasl.member_credential
                   SET sign_count = :signCount, backup_state = :backupState, last_used_at = :now
                 WHERE id = :id
                """)
                .param("signCount", check.signCount())
                .param("backupState", check.backupState())
                .param("now", Timestamp.from(clock.instant()))
                .param("id", found.id())
                .update());
        return found;
    }

    /** 이 패스키가 아직 등록돼 있는지. 진행 중인 삭제가 있으면 끝나기를 기다린다 */
    boolean stillRegistered(long passkeyId) {
        return jdbcClient.sql("SELECT 1 FROM kasl.member_credential WHERE id = :id FOR SHARE")
                .param("id", passkeyId)
                .query(Integer.class)
                .optional()
                .isPresent();
    }

    // ---- 내부 ----

    private LoginFailedException failed(@Nullable Long memberId, String reason) {
        accounts.recordLoginFailure(memberId, "passkey-" + reason);
        return new LoginFailedException();
    }

    private static InvalidInputException rejected() {
        return InvalidInputException.of("credential", "kasl.member.error.passkey-rejected");
    }

    /** 패스키를 더 등록할 수 있는지. 한도만큼 등록했으면 {@link ConflictException}. */
    void requireRoom(long memberId) {
        long count = jdbcClient.sql("SELECT count(*) FROM kasl.member_credential WHERE member_id = :memberId")
                .param("memberId", memberId)
                .query(Long.class)
                .single();
        if (count >= MAX_PASSKEYS) {
            throw new ConflictException("kasl.member.error.passkey-limit", MAX_PASSKEYS);
        }
    }

    /** 회원의 user handle. 없으면 만들어 저장한다. */
    private byte[] userHandle(long memberId) {
        byte[] fresh = new byte[USER_HANDLE_BYTES];
        random.nextBytes(fresh);
        byte[] handle = transaction.execute(status -> {
            jdbcClient.sql("""
                    INSERT INTO kasl.member_passkey_handle (member_id, user_handle, created_at)
                    VALUES (:id, :handle, :now)
                    ON CONFLICT (member_id) DO NOTHING
                    """)
                    .param("handle", fresh)
                    .param("id", memberId)
                    .param("now", Timestamp.from(clock.instant()))
                    .update();
            return jdbcClient.sql("SELECT user_handle FROM kasl.member_passkey_handle WHERE member_id = :id")
                    .param("id", memberId)
                    .query((result, rowNumber) -> result.getBytes(1))
                    .optional()
                    .orElse(null);
        });
        if (handle == null) {
            throw new NotFoundException();
        }
        return handle;
    }

    private List<Credential> credentials(long memberId) {
        return jdbcClient
                .sql("SELECT " + COLUMNS + " FROM kasl.member_credential WHERE member_id = :memberId ORDER BY id")
                .param("memberId", memberId)
                .query((result, rowNumber) -> map(result))
                .list();
    }

    private Optional<Credential> findByCredentialId(byte[] credentialId) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.member_credential WHERE credential_id = :credentialId")
                .param("credentialId", credentialId)
                .query((result, rowNumber) -> map(result))
                .optional();
    }

    private static Credential map(ResultSet result) throws SQLException {
        Timestamp lastUsedAt = result.getTimestamp("last_used_at");
        return new Credential(result.getLong("id"), result.getLong("member_id"),
                new StoredPasskey(result.getBytes("credential_id"), result.getBytes("public_key"), result.getBytes(
                        "aaguid"), result.getLong("sign_count"), result.getBoolean("uv_initialized"),
                        result
                                .getBoolean("backup_eligible"),
                        result.getBoolean("backup_state")),
                String.valueOf(result.getString("name")), result.getTimestamp("created_at")
                        .toInstant(),
                lastUsedAt == null ? null : lastUsedAt.toInstant());
    }

    private static AuditEntry.Builder entry(MemberAuditAction action, long memberId) {
        return AuditEntry.builder(action)
                .actor(AuditActor.member(memberId, null))
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId));
    }

    private byte[] start(HttpServletRequest request, String purpose, @Nullable Long memberId) {
        return start(request, purpose, memberId, false);
    }

    private byte[] start(HttpServletRequest request, String purpose, @Nullable Long memberId, boolean secondChecked) {
        byte[] challenge = relyingParty.newChallenge();
        request.getSession()
                .setAttribute(SESSION_ATTRIBUTE, new Pending(purpose, challenge, memberId, secondChecked, clock
                        .instant()
                        .toEpochMilli()));
        return challenge;
    }

    /** 진행 중인 요청을 꺼내고 세션에서 지운다. 용도가 다르거나 시간이 지났으면 {@code null}. */
    private @Nullable Pending consume(HttpServletRequest request, String purpose) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object stored = session.getAttribute(SESSION_ATTRIBUTE);
        session.removeAttribute(SESSION_ATTRIBUTE);
        if (!(stored instanceof Pending pending) || !pending.purpose.equals(purpose)) {
            return null;
        }
        Instant startedAt = Instant.ofEpochMilli(pending.startedAtMillis);
        if (startedAt.plus(PasskeyRelyingParty.TIMEOUT)
                .isBefore(clock.instant())) {
            return null;
        }
        return pending;
    }

    private record Credential(long id, long memberId, StoredPasskey stored, String name, Instant createdAt,
            @Nullable Instant lastUsedAt) {
    }

    /**
     * 세션에 둔 진행 중인 요청.
     */
    static final class Pending implements Serializable {

        private static final long serialVersionUID = 1L;

        private final String purpose;

        private final byte[] challenge;

        private final @Nullable Long memberId;

        private final boolean secondChecked;

        private final long startedAtMillis;

        Pending(String purpose, byte[] challenge, @Nullable Long memberId, boolean secondChecked,
                long startedAtMillis) {
            this.purpose = purpose;
            this.challenge = challenge.clone();
            this.memberId = memberId;
            this.secondChecked = secondChecked;
            this.startedAtMillis = startedAtMillis;
        }

        byte[] challenge() {
            return challenge.clone();
        }

        /** 등록 옵션을 받을 때 2단계 로그인을 켠 회원의 확인까지 마쳤는지. */
        boolean secondChecked() {
            return secondChecked;
        }

        boolean isFor(long expectedMemberId) {
            return memberId != null && memberId == expectedMemberId;
        }
    }
}
