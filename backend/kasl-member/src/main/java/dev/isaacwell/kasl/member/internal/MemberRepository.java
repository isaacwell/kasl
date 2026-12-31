package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;

/**
 * {@code kasl.member}를 읽고 쓴다. 부른 쪽의 트랜잭션 안에서 쓴다.
 */
public class MemberRepository {

    private static final String COLUMNS = """
            id, email, nickname, locale, status, password_hash, failed_login_count, locked_until,
            two_step_locked_until, last_login_at,
            email_verified_at, status_changed_at, suspended_at, identity_check, two_step_enabled_at, policy_version,
            terms_version, terms_agreed_at, dormant_notice_at, created_at, version
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public MemberRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    static @Nullable Instant instant(@Nullable Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    static @Nullable Timestamp timestamp(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static MemberRow map(ResultSet result, int rowNumber) throws SQLException {
        return new MemberRow(result.getLong("id"), result.getString("email"), result.getString("nickname"),
                result.getString("locale"), MemberStatus.valueOf(result.getString("status")),
                result.getString("password_hash"), result.getInt("failed_login_count"),
                instant(result.getTimestamp("locked_until")),
                instant(result.getTimestamp("two_step_locked_until")), instant(result.getTimestamp("last_login_at")),
                result.getTimestamp("email_verified_at")
                        .toInstant(),
                result.getTimestamp("status_changed_at")
                        .toInstant(),
                instant(result.getTimestamp("suspended_at")), result.getBoolean("identity_check"),
                instant(result.getTimestamp("two_step_enabled_at")),
                result.getString("policy_version"), result.getInt("terms_version"),
                result.getTimestamp("terms_agreed_at")
                        .toInstant(),
                instant(result.getTimestamp("dormant_notice_at")),
                result.getTimestamp("created_at")
                        .toInstant(),
                result.getLong("version"));
    }

    /**
     * id로 찾는다.
     */
    public Optional<MemberRow> findById(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.member WHERE id = :id")
                .param("id", id)
                .query(MemberRepository::map)
                .optional();
    }

    /**
     * 여러 회원의 지금 닉네임. 상태로 거르지 않는다. 탈퇴한 회원은 행이 없어 결과에도 없다.
     */
    public Map<Long, String> nicknames(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> nicknames = new HashMap<>();
        jdbcClient.sql("SELECT id, nickname FROM kasl.member WHERE id IN (:ids)")
                .param("ids", Set.copyOf(ids))
                .query((RowCallbackHandler) result -> {
                    nicknames.put(result.getLong("id"), result.getString("nickname"));
                });
        return Map.copyOf(nicknames);
    }

    /**
     * 이메일(소문자)로 찾는다.
     */
    public Optional<MemberRow> findByEmail(String email) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.member WHERE email = :email")
                .param("email", email)
                .query(MemberRepository::map)
                .optional();
    }

    /**
     * 회원을 만든다.
     *
     * @param policyVersion
     *            가입할 때 시행 중인 처리방침의 버전 번호({@link MemberPolicyVersions#require()}). 처리방침을 시행하기 전에는 가입을 받지 않는다
     * @param termsVersion
     *            동의한 이용약관의 버전 번호({@link MemberTermsAgreements#require(int)}). 동의한 시각은 {@code now}다
     * @param emailVerifiedAt
     *            이메일을 확인한 시각. 확인하지 않은 주소로는 회원을 만들지 않는다
     * @return 새 회원의 id
     */
    public long insert(String email, String nickname, String locale, MemberStatus status, String passwordHash,
            String policyVersion, int termsVersion, Instant emailVerifiedAt, Instant now) {
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.member (email, nickname, nickname_key, locale, status, password_hash,
                                policy_version, terms_version, terms_agreed_at, email_verified_at, status_changed_at, created_at, updated_at)
                        VALUES (:email, :nickname, :nicknameKey, :locale, :status, :hash, :policyVersion, :termsVersion,
                                :now, :verifiedAt, :now, :now, :now)
                        RETURNING id
                        """)
                .param("email", email)
                .param("nickname", nickname)
                .param("nicknameKey", NicknameKeys.of(nickname))
                .param("locale", locale)
                .param("status", status.name())
                .param("hash", passwordHash)
                .param("policyVersion", policyVersion)
                .param("termsVersion", termsVersion)
                .param("verifiedAt", Timestamp.from(emailVerifiedAt))
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /**
     * 상태를 바꾼다. 지금 상태가 {@code from}일 때만 바뀐다. 본인 확인이 필요하다는 표시는 거둔다({@link #markIdentityCheck}가 따로 적는다). 장기 미이용 파기를 알린 시각은
     * 비운다: 정지된 동안에는 자동으로 파기하지 않고, 정지가 풀린 회원은 새로 안내를 받은 뒤에 파기 대상이 된다.
     *
     * @param expectedVersion
     *            화면이 읽었던 버전. 비교하지 않으려면 {@code null}
     * @return 바뀌었으면 참
     */
    public boolean changeStatus(long id, MemberStatus from, MemberStatus to, @Nullable Long expectedVersion,
            Instant now) {
        StatementSpec spec = jdbcClient
                .sql("""
                        UPDATE kasl.member
                           SET status = :to, status_changed_at = :now, updated_at = :now, version = version + 1,
                               suspended_at = CASE WHEN :to = 'SUSPENDED' THEN CAST(:now AS timestamptz) END,
                               identity_check = false, dormant_notice_at = NULL
                         WHERE id = :id AND status = :from %s
                        """.formatted(expectedVersion == null ? "" : "AND version = :version"))
                .param("id", id)
                .param("from", from.name())
                .param("to", to.name())
                .param("now", Timestamp.from(now));
        if (expectedVersion != null) {
            spec = spec.param("version", expectedVersion);
        }
        return spec.update() == 1;
    }

    /**
     * 정지된 회원에 본인 확인이 필요하다는 표시를 한다: 복원 뒤 이메일 주소가 이전 값으로 돌아가, 옛 주소와 옛 비밀번호를 아는 사람이 본인인지 알 수 없다. 이 정지에는 로그인 화면의 탈퇴·삭제를 열지
     * 않는다. 관리자가 정지를 풀면 {@link #changeStatus}가 거둔다.
     *
     * @return 이번에 표시했으면 참
     */
    public boolean markIdentityCheck(long id) {
        return jdbcClient.sql("""
                UPDATE kasl.member SET identity_check = true, version = version + 1
                 WHERE id = :id AND status = 'SUSPENDED' AND NOT identity_check
                """)
                .param("id", id)
                .update() == 1;
    }

    /**
     * 비밀번호를 비교하기 전에 시도 하나를 예약한다(한 문장의 조건부 UPDATE라 동시 요청이 행 잠금으로 줄을 선다). 잠겨 있으면 예약하지 않는다. 지난 잠금이 풀린 뒤 첫 시도는 1부터 다시 센다.
     * 한도 번째 시도를 예약하는 그 문장이 잠금도 건다: 잠금 한 번에 비교하는 해시는 많아야 {@code limit}개다. 잠긴 동안 횟수 열은 한도 값으로 남는다. 맞으면
     * {@link #recordLogin}이나 {@link #clearFailures}로 되돌린다.
     *
     * @return 예약한 시도의 차례(1부터). 잠겨 있으면 비어 있다
     */
    public OptionalInt reserveAttempt(long id, int limit, Instant now, Instant lockUntil) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.member
                           SET failed_login_count = CASE WHEN locked_until IS NOT NULL THEN 1
                                                         ELSE failed_login_count + 1 END,
                               locked_until = CASE WHEN (CASE WHEN locked_until IS NOT NULL THEN 1
                                                              ELSE failed_login_count + 1 END) >= :limit
                                                   THEN CAST(:lockUntil AS timestamptz) ELSE NULL END
                         WHERE id = :id AND (locked_until IS NULL OR locked_until <= :now)
                        RETURNING failed_login_count
                        """)
                .param("id", id)
                .param("limit", limit)
                .param("now", Timestamp.from(now))
                .param("lockUntil", Timestamp.from(lockUntil))
                .query(Integer.class)
                .optional()
                .map(OptionalInt::of)
                .orElse(OptionalInt.empty());
    }

    /**
     * 비밀번호가 맞았으니 예약한 시도와 잠금을 지운다(로그인으로 바로 이어지지 않는 확인). 두 번째 확인의 잠금은 남긴다.
     */
    public void clearFailures(long id) {
        jdbcClient.sql("""
                UPDATE kasl.member SET failed_login_count = 0, locked_until = NULL
                 WHERE id = :id AND (failed_login_count > 0 OR locked_until IS NOT NULL)
                """)
                .param("id", id)
                .update();
    }

    /**
     * 두 번째 확인을 잠근다: 인증 코드를 한도만큼 틀렸을 때. 여기까지 온 사람은 비밀번호나 연결한 소셜 계정을 확인했으므로 비밀번호 로그인도 같은 시각까지 잠근다. 횟수 열은 로그인 화면에서 잠겼을 때와
     * 같게 한도 값으로 둔다.
     */
    public void lockTwoStep(long id, int limit, Instant until) {
        jdbcClient.sql("""
                UPDATE kasl.member
                   SET failed_login_count = :limit, locked_until = :until, two_step_locked_until = :until
                 WHERE id = :id
                """)
                .param("id", id)
                .param("limit", limit)
                .param("until", Timestamp.from(until))
                .update();
    }

    /**
     * 2단계 로그인을 켜거나 끈다.
     *
     * @param enabledAt
     *            켠 시각. 끄려면 {@code null}
     * @return 바뀌었으면 참, 이미 그 상태면 거짓
     */
    public boolean setTwoStep(long id, @Nullable Instant enabledAt, Instant now) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.member
                           SET two_step_enabled_at = CAST(:enabledAt AS timestamptz), two_step_locked_until = NULL, updated_at = :now, version = version + 1
                         WHERE id = :id
                           AND (two_step_enabled_at IS NULL) <> (CAST(:enabledAt AS timestamptz) IS NULL)
                        """)
                .param("id", id)
                .param("enabledAt", timestamp(enabledAt))
                .param("now", Timestamp.from(now))
                .update() == 1;
    }

    /**
     * 등록한 패스키가 있는지.
     */
    public boolean hasPasskey(long id) {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM kasl.member_credential WHERE member_id = :id)")
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    /**
     * 이 회원이 연결한 그 제공자의 소셜 계정 번호. 진행 중인 연결 해제가 있으면 끝나기를 기다린다.
     */
    public Optional<String> socialAccount(long memberId, String provider) {
        return jdbcClient.sql("""
                SELECT provider_user_id FROM kasl.member_social
                 WHERE member_id = :memberId AND provider = :provider
                   FOR SHARE
                """)
                .param("memberId", memberId)
                .param("provider", provider)
                .query(String.class)
                .optional();
    }

    /**
     * 로그인 성공: 실패 횟수와 두 잠금(비밀번호, 두 번째 확인), 장기 미이용 안내를 지우고 마지막 로그인 시각을 적는다.
     */
    public void recordLogin(long id, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.member
                   SET failed_login_count = 0, locked_until = NULL, two_step_locked_until = NULL,
                       last_login_at = :now, dormant_notice_at = NULL
                 WHERE id = :id
                """)
                .param("id", id)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 로그인 유지로 세션을 이어 갔다: 장기 미이용 안내를 지우고 마지막 로그인 시각을 적는다. 실패 횟수와 잠금은 그대로 둔다: 회원이 이번에 비밀번호나 인증 코드를 확인한 것이 아니므로, 다른 사람이
     * 틀려서 걸린 잠금을 풀 까닭이 없다.
     */
    public void recordResume(long id, Instant now) {
        jdbcClient.sql("UPDATE kasl.member SET last_login_at = :now, dormant_notice_at = NULL WHERE id = :id")
                .param("id", id)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 비밀번호를 못 쓰게 한다(복원 뒤 다시 적용). 회원은 메일 링크로 재설정해야 다시 비밀번호로 로그인할 수 있다.
     */
    public void clearPassword(long id, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.member
                   SET password_hash = NULL, updated_at = :now, version = version + 1
                 WHERE id = :id
                """)
                .param("id", id)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 복원 뒤 다시 적용이 비밀번호를 지운 회원을 안내 대기에 넣는다. 앱이 일반 모드로 돌면 예약 작업이 재설정 링크를 보낸다.
     */
    public void addResetNotice(long id, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.member_reset_notice (member_id, created_at) VALUES (:id, :now)
                ON CONFLICT (member_id) DO NOTHING
                """)
                .param("id", id)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 안내를 기다리는 회원의 id(넣은 순서).
     */
    public List<Long> resetNoticeIds(int limit) {
        return jdbcClient
                .sql("SELECT member_id FROM kasl.member_reset_notice ORDER BY created_at, member_id LIMIT :limit")
                .param("limit", limit)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /**
     * 안내 대기에서 꺼낸다. 다른 실행이 먼저 꺼냈으면 거짓.
     */
    public boolean takeResetNotice(long id) {
        return jdbcClient.sql("DELETE FROM kasl.member_reset_notice WHERE member_id = :id")
                .param("id", id)
                .update() > 0;
    }

    /**
     * 이 회원의 패스키 하나를 지운다.
     *
     * @return 지웠으면 참
     */
    public boolean deletePasskey(long memberId, long passkeyId) {
        return jdbcClient.sql("DELETE FROM kasl.member_credential WHERE id = :id AND member_id = :memberId")
                .param("id", passkeyId)
                .param("memberId", memberId)
                .update() > 0;
    }

    /**
     * 이 회원의 소셜 계정 연결 하나를 해제한다.
     *
     * @return 해제했으면 참
     */
    public boolean deleteSocialLink(long memberId, String provider) {
        return jdbcClient.sql("DELETE FROM kasl.member_social WHERE member_id = :memberId AND provider = :provider")
                .param("memberId", memberId)
                .param("provider", provider)
                .update() > 0;
    }

    /**
     * 비밀번호 해시를 바꾸고 실패 횟수와 두 잠금(비밀번호, 두 번째 확인)을 지운다. 앞의 비밀번호를 알던 사람은 더 확인할 수 없다.
     */
    public void updatePassword(long id, String passwordHash, Instant now) {
        jdbcClient
                .sql("""
                        UPDATE kasl.member
                           SET password_hash = :hash, failed_login_count = 0, locked_until = NULL,
                               two_step_locked_until = NULL, updated_at = :now, version = version + 1
                         WHERE id = :id
                        """)
                .param("id", id)
                .param("hash", passwordHash)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 활성 회원의 행을 잠그고 지금의 비밀번호 해시를 읽는다. 로그인이 세션을 만들기 직전에 부른다: 비밀번호 변경이나 재설정이 진행 중이면 그 커밋을 기다렸다가 바뀐 값을 읽는다.
     *
     * @return 활성 회원이면 지금의 해시. 비밀번호가 없는 회원이면 {@code hash}가 null이다. 활성이 아니면 비어 있다
     */
    public Optional<LockedPassword> lockActive(long id) {
        return jdbcClient.sql("""
                SELECT password_hash, two_step_enabled_at IS NOT NULL FROM kasl.member
                 WHERE id = :id AND status = 'ACTIVE'
                   FOR NO KEY UPDATE
                """)
                .param("id", id)
                .query((result, rowNumber) -> new LockedPassword(result.getString(1), result.getBoolean(2)))
                .optional();
    }

    /**
     * 정지된 회원의 행을 잠그고 읽는다: 로그인 화면의 탈퇴·삭제를 열 때와 탈퇴할 때 부른다.
     *
     * @return 정지된 회원. 정지가 아니거나 본인 확인이 필요한 정지면 비어 있다
     */
    public Optional<MemberRow> lockSuspended(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + """
                  FROM kasl.member
                 WHERE id = :id AND status = 'SUSPENDED' AND NOT identity_check
                   FOR NO KEY UPDATE
                """)
                .param("id", id)
                .query(MemberRepository::map)
                .optional();
    }

    /**
     * 잠근 회원의 비밀번호 해시.
     *
     * @param hash
     *            해시. 비밀번호가 없는 회원이면 null
     * @param twoStep
     *            2단계 로그인을 사용 중인지
     */
    public record LockedPassword(@Nullable String hash, boolean twoStep) {
    }

    /**
     * 해시만 지금 페퍼로 다시 저장한다(로그인 성공 때). 비밀번호를 확인한 뒤 다른 요청이 비밀번호를 바꿨으면 그대로 둔다.
     *
     * @param confirmedHash
     *            비밀번호를 확인할 때 읽은 해시
     */
    public void rehash(long id, String confirmedHash, String passwordHash) {
        jdbcClient.sql("UPDATE kasl.member SET password_hash = :hash WHERE id = :id AND password_hash = :confirmed")
                .param("id", id)
                .param("confirmed", confirmedHash)
                .param("hash", passwordHash)
                .update();
    }

    /**
     * 다른 회원이 이미 사용하는 닉네임인지({@link NicknameKeys}로 비교한다). 승인을 기다리거나 정지된 회원의 닉네임도 사용하는 것으로 본다.
     *
     * @param exceptId
     *            비교에서 뺄 회원(닉네임을 바꾸는 본인). 새로 가입하면 {@code null}
     */
    public boolean nicknameTaken(String nickname, @Nullable Long exceptId) {
        return jdbcClient.sql("""
                SELECT EXISTS (SELECT 1 FROM kasl.member
                                WHERE nickname_key = :key AND (CAST(:exceptId AS bigint) IS NULL OR id <> :exceptId))
                """)
                .param("key", NicknameKeys.of(nickname))
                .param("exceptId", exceptId, Types.BIGINT)
                .query(Boolean.class)
                .single();
    }

    /**
     * 닉네임과 언어를 바꾼다. 지금 버전이 {@code expectedVersion}일 때만 바뀐다.
     *
     * @return 바뀌었으면 참
     */
    public boolean updateProfile(long id, String nickname, String locale, long expectedVersion, Instant now) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.member
                           SET nickname = :nickname, nickname_key = :nicknameKey, locale = :locale, updated_at = :now,
                               version = version + 1
                         WHERE id = :id AND version = :version
                        """)
                .param("id", id)
                .param("nickname", nickname)
                .param("nicknameKey", NicknameKeys.of(nickname))
                .param("locale", locale)
                .param("version", expectedVersion)
                .param("now", Timestamp.from(now))
                .update() == 1;
    }

    /**
     * 사이트의 테이블에 두는 부가 정보를 고치기 전에 버전을 올린다. 지금 버전이 {@code expectedVersion}일 때만 오른다. 행이 잠겨 같은 때의 다른 저장은 기다렸다가 버전이 달라 거부된다.
     *
     * @return 올렸으면 참
     */
    public boolean advanceVersion(long id, long expectedVersion, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.member SET updated_at = :now, version = version + 1
                 WHERE id = :id AND version = :version
                """)
                .param("id", id)
                .param("version", expectedVersion)
                .param("now", Timestamp.from(now))
                .update() == 1;
    }

    /**
     * 회원 행을 잠그고 버전을 올린다. 그 전에 연 화면의 저장({@link #advanceVersion})은 기다렸다가 거부된다.
     */
    public void raiseVersion(long id, Instant now) {
        jdbcClient.sql("UPDATE kasl.member SET updated_at = :now, version = version + 1 WHERE id = :id")
                .param("id", id)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 확인한 처리방침의 버전 번호를 적는다.
     */
    public void setPolicyVersion(long id, @Nullable String policyVersion, Instant now) {
        jdbcClient.sql("UPDATE kasl.member SET policy_version = :policyVersion, updated_at = :now WHERE id = :id")
                .param("id", id)
                .param("policyVersion", policyVersion)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 그 회원이 동의한 이용약관의 버전 번호.
     */
    public Optional<Integer> termsVersion(long id) {
        return jdbcClient.sql("SELECT terms_version FROM kasl.member WHERE id = :id")
                .param("id", id)
                .query(Integer.class)
                .optional();
    }

    /**
     * 회원 행을 잠근다. 이용약관의 동의를 바꾸는 일(재동의, 취소, 다시 적용)이 같은 회원에게 겹치지 않게 하고, 그 뒤에 읽은 값으로 판단한다. 트랜잭션 안에서 부른다.
     *
     * @return 있는 회원이면 참
     */
    public boolean lock(long id) {
        return jdbcClient.sql("SELECT id FROM kasl.member WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(Long.class)
                .optional()
                .isPresent();
    }

    /**
     * 지금 동의한 버전보다 앞서 동의했던 이용약관의 버전과 시각. 뒤의 버전부터 나오고 마지막이 가입할 때의 동의다. 다시 동의한 적이 없거나 모두 취소했으면 비어 있다.
     */
    public List<MemberTermsRecord> pastTerms(long id) {
        return jdbcClient.sql("""
                SELECT version, agreed_at FROM kasl.member_terms_history WHERE member_id = :id ORDER BY version DESC
                """)
                .param("id", id)
                .query((result, rowNumber) -> new MemberTermsRecord(result.getInt("version"), result.getTimestamp(
                        "agreed_at")
                        .toInstant()))
                .list();
    }

    /**
     * 바뀐 이용약관에 다시 동의한 버전과 시각을 적고, 그 전에 동의한 버전과 시각을 이력으로 옮긴다({@link #restoreTerms}가 되돌린다). 이미 그 버전이나 뒤의 버전에 동의했으면 그대로
     * 둔다(두 번 누르거나 두 창에서 눌러도 처음 동의한 시각이 남는다). 트랜잭션 안에서 부른다.
     *
     * @return 적었으면 참
     */
    public boolean agreeTerms(long id, int termsVersion, Instant now) {
        if (!lock(id)) {
            return false;
        }
        int moved = jdbcClient.sql("""
                INSERT INTO kasl.member_terms_history (member_id, version, agreed_at)
                SELECT id, terms_version, terms_agreed_at FROM kasl.member WHERE id = :id AND terms_version < :version
                """)
                .param("id", id)
                .param("version", termsVersion)
                .update();
        if (moved == 0) {
            return false;
        }
        jdbcClient.sql("""
                UPDATE kasl.member SET terms_version = :version, terms_agreed_at = :now, updated_at = :now
                 WHERE id = :id
                """)
                .param("id", id)
                .param("version", termsVersion)
                .param("now", Timestamp.from(now))
                .update();
        return true;
    }

    /**
     * 바뀐 이용약관에 다시 동의한 것을 취소한다: 이력에 있는 앞 버전으로 되돌리고, 그 버전과 그 뒤의 이력을 지운다. {@link #lock}으로 잠근 트랜잭션 안에서, {@link #pastTerms}에
     * 있는 버전으로 부른다.
     *
     * @param restoredVersion
     *            되돌릴 버전 번호
     */
    public void restoreTerms(long id, int restoredVersion, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.member m
                   SET terms_version = h.version, terms_agreed_at = h.agreed_at, updated_at = :now,
                       version = m.version + 1
                  FROM kasl.member_terms_history h
                 WHERE m.id = :id AND h.member_id = m.id AND h.version = :restored
                """)
                .param("id", id)
                .param("restored", restoredVersion)
                .param("now", Timestamp.from(now))
                .update();
        jdbcClient.sql("DELETE FROM kasl.member_terms_history WHERE member_id = :id AND version >= :restored")
                .param("id", id)
                .param("restored", restoredVersion)
                .update();
    }

    /**
     * 이메일(로그인 아이디)을 바꾼다. 새 주소로 받은 인증 코드를 확인한 뒤에 부르므로 확인 시각도 함께 적는다.
     */
    public void updateEmail(long id, String email, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.member
                   SET email = :email, email_verified_at = :now, updated_at = :now, version = version + 1
                 WHERE id = :id
                """)
                .param("id", id)
                .param("email", email)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 장기 미이용 파기를 알린 시각을 적는다. 목록을 읽은 뒤에 로그인했거나 상태가 바뀐 회원에게는 적지 않는다: 안내 대상의 조건을 이 문장에서 다시 본다.
     *
     * @param inactiveBefore
     *            마지막 이용이 이 시각보다 앞서야 한다({@link #findDormantCandidates}와 같은 값)
     * @return 적었으면 참. 거짓이면 그사이 대상이 아니게 된 회원이다(안내 메일을 보내지 않는다)
     */
    public boolean markDormantNotice(long id, Instant inactiveBefore, Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.member
                   SET dormant_notice_at = :now
                 WHERE id = :id
                   AND status = 'ACTIVE'
                   AND dormant_notice_at IS NULL
                   AND COALESCE(last_login_at, email_verified_at) < :before
                """)
                .param("id", id)
                .param("before", Timestamp.from(inactiveBefore))
                .param("now", Timestamp.from(now))
                .update() == 1;
    }

    /**
     * 복원 뒤: 백업에 든 옛 날짜로 회원을 파기하지 않게 자동 파기의 기간을 새로 재게 한다. 백업 뒤의 로그인과 가입 승인은 복원으로 사라지고 다시 적용 기록에도 없다(여는 변경은 남기지 않는다). 옛
     * 날짜를 그대로 쓰면 돌아온 회원과 승인한 회원을 되돌릴 수 없게 지운다.
     * <ul>
     * <li>장기 미이용: 파기를 알린 시각을 비운다. 앱이 다시 열린 뒤 장기 미이용 작업이 새로 알리고, 그때부터 예고 기간을 잰다.
     * <li>승인을 기다리는 신청: 보관 기간을 지금부터 다시 잰다.
     * </ul>
     *
     * @return 바꾼 회원의 수
     */
    public int renewPurgeDeadlinesAfterRestore(Instant now) {
        int noticed = jdbcClient
                .sql("UPDATE kasl.member SET dormant_notice_at = NULL WHERE dormant_notice_at IS NOT NULL")
                .update();
        int pending = jdbcClient
                .sql("UPDATE kasl.member SET status_changed_at = :now WHERE status = 'APPROVAL_PENDING'")
                .param("now", Timestamp.from(now))
                .update();
        return noticed + pending;
    }

    /**
     * 자동 파기의 조건을 파기하는 트랜잭션 안에서 다시 보고 그 행을 잠근다: 그 상태가 된 지 아직도 오래된 회원인지.
     *
     * <p>
     * 예약 작업은 목록을 먼저 읽고 회원마다 따로 지운다. 그사이에 관리자가 승인한 회원을 지우면 안 되므로, 지우기 직전에 같은 조건으로 행을 잠근다. 진행 중인 변경이 있으면 그 커밋을 기다렸다가 조건을
     * 다시 본다({@code FOR UPDATE}). 잠근 뒤에는 이 트랜잭션이 끝날 때까지 다른 요청이 이 회원의 상태를 바꾸지 못한다.
     *
     * @return 여전히 파기 대상이면 참
     */
    public boolean lockIfStatusChangedBefore(long id, MemberStatus status, Instant before) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.member
                 WHERE id = :id AND status = :status AND status_changed_at < :before
                   FOR UPDATE
                """)
                .param("id", id)
                .param("status", status.name())
                .param("before", Timestamp.from(before))
                .query(Long.class)
                .optional()
                .isPresent();
    }

    /**
     * 장기 미이용 파기의 조건을 파기하는 트랜잭션 안에서 다시 보고 그 행을 잠근다: 안내한 지 오래됐고 그 뒤로 로그인하지 않았는지. 로그인은 안내 시각을 비운다.
     *
     * @return 여전히 파기 대상이면 참
     */
    public boolean lockIfDormantNoticedBefore(long id, Instant noticedBefore) {
        return jdbcClient.sql("""
                SELECT id FROM kasl.member
                 WHERE id = :id AND status = 'ACTIVE' AND dormant_notice_at < :before
                   FOR UPDATE
                """)
                .param("id", id)
                .param("before", Timestamp.from(noticedBefore))
                .query(Long.class)
                .optional()
                .isPresent();
    }

    /**
     * 이 회원에게 보낸 인증 코드(이메일 변경, 로그인의 두 번째 확인, 2단계 로그인 설정)를 모두 버린다. 비밀번호 재설정·변경, 정지처럼 계정의 주인이 바뀌었을 수 있는 일이 있으면 앞서 걸어 둔 변경의
     * 코드를 쓸 수 없게 한다.
     *
     * @return 버린 이메일 변경 요청 수
     */
    public int deleteEmailChanges(long id) {
        return (int) jdbcClient.sql("DELETE FROM kasl.member_email_code WHERE member_id = :id RETURNING purpose")
                .param("id", id)
                .query(String.class)
                .list()
                .stream()
                .filter(MemberEmailCodes.Purpose.EMAIL_CHANGE.name()::equals)
                .count();
    }

    /**
     * 비밀번호 말고 붙여 둔 로그인 수단(연결한 소셜 계정, 패스키)을 모두 지운다. 메일 링크로 하는 비밀번호 재설정이 부른다.
     */
    public RemovedLoginMethods clearLoginMethods(long id) {
        int socialLinks = jdbcClient.sql("DELETE FROM kasl.member_social WHERE member_id = :id")
                .param("id", id)
                .update();
        int passkeys = jdbcClient.sql("DELETE FROM kasl.member_credential WHERE member_id = :id")
                .param("id", id)
                .update();
        return new RemovedLoginMethods(socialLinks, passkeys);
    }

    /**
     * 지운 로그인 수단의 수.
     *
     * @param socialLinks
     *            연결한 소셜 계정
     * @param passkeys
     *            패스키
     */
    public record RemovedLoginMethods(int socialLinks, int passkeys) {

        /** 하나라도 지웠는지. */
        public boolean any() {
            return socialLinks > 0 || passkeys > 0;
        }
    }

    /**
     * 회원 행을 지운다. 회원을 참조하는 행은 외래 키가 함께 지우거나 참조를 비운다. 단체의 용량으로 집계한 업로드는 회원과의 연결만 먼저 끊는다: 파일이 그 단체의 글에 남아 있는 동안 사용량에서 빠지지
     * 않게 한다.
     *
     * @return 지웠으면 참
     */
    public boolean delete(long id) {
        jdbcClient.sql("UPDATE kasl.member_upload SET member_id = NULL WHERE member_id = :id AND account IS NOT NULL")
                .param("id", id)
                .update();
        return jdbcClient.sql("DELETE FROM kasl.member WHERE id = :id")
                .param("id", id)
                .update() == 1;
    }

    /**
     * 그 상태가 된 지 오래된 회원(자동 파기 대상).
     */
    public List<MemberRow> findByStatusChangedBefore(MemberStatus status, Instant before, int limit) {
        return jdbcClient
                .sql("SELECT " + COLUMNS + """
                         FROM kasl.member
                        WHERE status = :status AND status_changed_at < :before
                        ORDER BY status_changed_at
                        LIMIT :limit
                        """)
                .param("status", status.name())
                .param("before", Timestamp.from(before))
                .param("limit", limit)
                .query(MemberRepository::map)
                .list();
    }

    /**
     * 마지막 이용(로그인, 없으면 이메일 확인)이 그 시각보다 앞선, 아직 안내하지 않은 회원. 이용 중({@code ACTIVE})인 회원만이다: 정지된 회원에게는 안내하지 않고 자동으로 파기하지도 않는다.
     */
    public List<MemberRow> findDormantCandidates(Instant inactiveBefore, int limit) {
        return jdbcClient
                .sql("SELECT " + COLUMNS + """
                         FROM kasl.member
                        WHERE status = 'ACTIVE'
                          AND dormant_notice_at IS NULL
                          AND COALESCE(last_login_at, email_verified_at) < :before
                        ORDER BY id
                        LIMIT :limit
                        """)
                .param("before", Timestamp.from(inactiveBefore))
                .param("limit", limit)
                .query(MemberRepository::map)
                .list();
    }

    /**
     * 안내한 지 그 시각보다 오래됐는데 그 뒤로 로그인하지 않은 회원(장기 미이용 파기 대상).
     */
    public List<MemberRow> findDormantNoticedBefore(Instant noticedBefore, int limit) {
        return jdbcClient
                .sql("SELECT " + COLUMNS + """
                         FROM kasl.member
                        WHERE status = 'ACTIVE'
                          AND dormant_notice_at < :before
                        ORDER BY id
                        LIMIT :limit
                        """)
                .param("before", Timestamp.from(noticedBefore))
                .param("limit", limit)
                .query(MemberRepository::map)
                .list();
    }

    /**
     * 장기 미이용 파기의 때가 된 회원(안내한 지 그 시각보다 오래됐다) 가운데 주어진 회원의 수. 처리 중인 신고의 당사자라 파기를 미룬 회원을 세는 데 쓴다.
     */
    public int countDormantNoticedBefore(Instant noticedBefore, Collection<Long> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.member
                 WHERE status = 'ACTIVE' AND dormant_notice_at < :before AND id IN (:ids)
                """)
                .param("before", Timestamp.from(noticedBefore))
                .param("ids", List.copyOf(ids))
                .query(Integer.class)
                .single();
    }

    /**
     * 정지된 회원 가운데 마지막 이용(로그인, 없으면 이메일 확인)이 그 시각보다 앞선 회원의 수와 가장 오래된 마지막 이용 시각. 정지된 회원은 자동으로 파기하지 않으므로 관리자가 정지를 풀거나 탈퇴
     * 처리하게 알리는 데 쓴다.
     */
    public InactiveSuspended inactiveSuspended(Instant inactiveBefore) {
        return jdbcClient.sql("""
                SELECT count(*), min(COALESCE(last_login_at, email_verified_at)) FROM kasl.member
                 WHERE status = 'SUSPENDED'
                   AND COALESCE(last_login_at, email_verified_at) < :before
                """)
                .param("before", Timestamp.from(inactiveBefore))
                .query((result, rowNumber) -> new InactiveSuspended(result.getInt(1), instant(result.getTimestamp(
                        2))))
                .single();
    }

    /**
     * 오래 이용하지 않은 정지 회원의 요약.
     *
     * @param count
     *            회원 수
     * @param oldest
     *            가장 오래된 마지막 이용 시각. 없으면 {@code null}
     */
    public record InactiveSuspended(int count, @Nullable Instant oldest) {
    }

    /**
     * 관리자 목록. 최근 가입 순이다.
     *
     * @param status
     *            상태로 거르기. 거르지 않으면 {@code null}
     * @param nicknamePattern
     *            닉네임의 LIKE 패턴(이스케이프한 값). 없으면 {@code null}
     * @param exactEmail
     *            정확히 같은 이메일(소문자). 없으면 {@code null}
     */
    public List<MemberRow> page(@Nullable MemberStatus status, @Nullable String nicknamePattern,
            @Nullable String exactEmail, PageRequestParams page) {
        Map<String, Object> params = new LinkedHashMap<>();
        SqlFragment where = where(status, nicknamePattern, exactEmail, params);
        StatementSpec spec = jdbcClient.sql("""
                SELECT %s
                  FROM kasl.member
                %s
                 ORDER BY created_at DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS, where.sql()))
                .param("limit", page.size())
                .param("offset", page.offset());
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            spec = spec.param(entry.getKey(), entry.getValue());
        }
        return spec.query(MemberRepository::map)
                .list();
    }

    /**
     * 관리자 목록의 전체 건수.
     */
    public long count(@Nullable MemberStatus status, @Nullable String nicknamePattern, @Nullable String exactEmail) {
        Map<String, Object> params = new LinkedHashMap<>();
        SqlFragment where = where(status, nicknamePattern, exactEmail, params);
        StatementSpec spec = jdbcClient.sql("SELECT count(*) FROM kasl.member" + where.sql());
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            spec = spec.param(entry.getKey(), entry.getValue());
        }
        return spec.query(Long.class)
                .single();
    }

    /**
     * 상태별 회원 수.
     */
    public Map<MemberStatus, Long> countByStatus() {
        Map<MemberStatus, Long> counts = new EnumMap<>(MemberStatus.class);
        for (MemberStatus status : MemberStatus.values()) {
            counts.put(status, 0L);
        }
        jdbcClient.sql("SELECT status, count(*) FROM kasl.member GROUP BY status")
                .query((result, rowNumber) -> counts.put(MemberStatus.valueOf(result.getString(1)), result.getLong(2)))
                .list();
        return counts;
    }

    /**
     * 그 시각 뒤에 가입 신청한 회원 수.
     */
    public long countCreatedSince(Instant since) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.member WHERE created_at >= :since")
                .param("since", Timestamp.from(since))
                .query(Long.class)
                .single();
    }

    private static SqlFragment where(@Nullable MemberStatus status, @Nullable String nicknamePattern,
            @Nullable String exactEmail, Map<String, Object> params) {
        List<SqlFragment> conditions = new ArrayList<>();
        if (status != null) {
            conditions.add(SqlFragment.of("status = :status"));
            params.put("status", status.name());
        }
        if (nicknamePattern != null && exactEmail != null) {
            conditions.add(SqlFragment.of("(nickname ILIKE :nickname ESCAPE '\\' OR email = :email)"));
            params.put("nickname", nicknamePattern);
            params.put("email", exactEmail);
        } else if (nicknamePattern != null) {
            conditions.add(SqlFragment.of("nickname ILIKE :nickname ESCAPE '\\'"));
            params.put("nickname", nicknamePattern);
        }
        if (conditions.isEmpty()) {
            return SqlFragment.empty();
        }
        return SqlFragment.of(" WHERE ")
                .append(SqlFragment.join(" AND ", conditions));
    }
}
