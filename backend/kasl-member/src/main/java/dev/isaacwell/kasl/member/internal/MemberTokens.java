package dev.isaacwell.kasl.member.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원의 링크 토큰(비밀번호 재설정)과 초대 ({@code kasl.member_token}, {@code kasl.member_invite}).
 *
 * <p>
 * 토큰은 무작위 32바이트이고 DB에는 SHA-256(16진수)만 둔다. 원문은 발급할 때 한 번만 돌려주고 메일의 링크({@code #} 뒤)에만 들어간다. 한 번 쓰면 다시 쓸 수 없다. 부른 쪽의 트랜잭션
 * 안에서 쓴다.
 */
public class MemberTokens {

    /** 비밀번호 재설정 토큰. */
    public static final String RESET = "RESET";

    private static final int TOKEN_BYTES = 32;

    private static final int MAX_TOKEN_LENGTH = 200;

    private final JdbcClient jdbcClient;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param jdbcClient
     *            DB 연결
     * @param clock
     *            현재 시각의 출처
     */
    public MemberTokens(JdbcClient jdbcClient, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.clock = clock;
    }

    /**
     * 무작위 토큰 원문을 만든다.
     */
    public String newToken() {
        byte[] raw = new byte[TOKEN_BYTES];
        random.nextBytes(raw);
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw);
    }

    /**
     * 토큰의 SHA-256(16진수).
     */
    public static String hash(String token) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    /**
     * 그 회원의 같은 종류 토큰을 모두 버리고 새 토큰을 발급한다.
     *
     * @return 토큰 원문과 기한
     */
    public Issued issue(long memberId, String kind, Duration validity) {
        discard(memberId, kind);
        String token = newToken();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(validity);
        jdbcClient.sql("""
                INSERT INTO kasl.member_token (member_id, kind, token_hash, expires_at, created_at)
                VALUES (:memberId, :kind, :hash, :expiresAt, :now)
                """)
                .param("memberId", memberId)
                .param("kind", kind)
                .param("hash", hash(token))
                .param("expiresAt", Timestamp.from(expiresAt))
                .param("now", Timestamp.from(now))
                .update();
        return new Issued(token, expiresAt);
    }

    /**
     * 토큰을 쓴다: 그 종류이고, 쓰지 않았고, 기한이 남았으면 사용 처리하고 회원 id를 돌려준다. 같은 토큰은 한 번만 통과한다.
     */
    public Optional<Long> consume(@Nullable String token, String kind) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        Timestamp now = Timestamp.from(clock.instant());
        return jdbcClient
                .sql("""
                        UPDATE kasl.member_token
                           SET used_at = :now
                         WHERE token_hash = :hash AND kind = :kind AND used_at IS NULL AND expires_at > :now
                        RETURNING member_id
                        """)
                .param("hash", hash(token))
                .param("kind", kind)
                .param("now", now)
                .query(Long.class)
                .optional();
    }

    /**
     * 토큰을 쓰지 않고 본다: 그 종류이고, 쓰지 않았고, 기한이 남았으면 회원 id와 기한을 돌려준다. 링크를 연 화면이 입력을 받기 전에 확인한다.
     */
    public Optional<Peeked> peek(@Nullable String token, String kind) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        return jdbcClient.sql("""
                SELECT member_id, expires_at FROM kasl.member_token
                 WHERE token_hash = :hash AND kind = :kind AND used_at IS NULL AND expires_at > :now
                """)
                .param("hash", hash(token))
                .param("kind", kind)
                .param("now", Timestamp.from(clock.instant()))
                .query((result, rowNumber) -> new Peeked(result.getLong(1), result.getTimestamp(2)
                        .toInstant()))
                .optional();
    }

    /**
     * 쓰지 않고 본 토큰.
     *
     * @param memberId
     *            회원
     * @param expiresAt
     *            기한
     */
    public record Peeked(long memberId, Instant expiresAt) {
    }

    /**
     * 발급한 그 토큰만 버린다. 메일을 보내지 못했을 때 부른다. 발송 실패는 늦게 돌아올 수 있으므로 그사이 새로 발급한 토큰은 남긴다.
     */
    public void discard(Issued issued) {
        jdbcClient.sql("DELETE FROM kasl.member_token WHERE token_hash = :hash")
                .param("hash", hash(issued.token()))
                .update();
    }

    /**
     * 그 회원의 그 종류 토큰을 모두 버린다(다시 발급, 로그인 수단이 바뀌었을 때).
     */
    public void discard(long memberId, String kind) {
        jdbcClient.sql("DELETE FROM kasl.member_token WHERE member_id = :memberId AND kind = :kind")
                .param("memberId", memberId)
                .param("kind", kind)
                .update();
    }

    /**
     * 쓴 토큰과 기한이 지난 토큰, 기한이 지난 초대를 지운다. 예약 작업이 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeExpired() {
        Timestamp now = Timestamp.from(clock.instant());
        int tokens = jdbcClient.sql("DELETE FROM kasl.member_token WHERE used_at IS NOT NULL OR expires_at <= :now")
                .param("now", now)
                .update();
        int invites = jdbcClient.sql("DELETE FROM kasl.member_invite WHERE expires_at <= :now")
                .param("now", now)
                .update();
        return tokens + invites;
    }

    // ---- 초대 ----

    /**
     * 초대를 만든다. 같은 주소의 앞 초대는 버린다.
     *
     * @return 토큰 원문과 기한, 초대의 id
     */
    public IssuedInvite invite(String email, String locale, @Nullable Long invitedBy, Duration validity) {
        jdbcClient.sql("DELETE FROM kasl.member_invite WHERE email = :email")
                .param("email", email)
                .update();
        String token = newToken();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(validity);
        long id = jdbcClient.sql("""
                INSERT INTO kasl.member_invite (email, locale, token_hash, expires_at, invited_by, created_at)
                VALUES (:email, :locale, :hash, :expiresAt, :invitedBy, :now)
                RETURNING id
                """)
                .param("email", email)
                .param("locale", locale)
                .param("hash", hash(token))
                .param("expiresAt", Timestamp.from(expiresAt))
                .param("invitedBy", invitedBy)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
        return new IssuedInvite(id, new Issued(token, expiresAt));
    }

    /**
     * 쓸 수 있는 초대를 토큰으로 찾는다(쓰지는 않는다).
     */
    public Optional<Invite> findInvite(@Nullable String token) {
        if (token == null || token.isBlank() || token.length() > MAX_TOKEN_LENGTH) {
            return Optional.empty();
        }
        return jdbcClient
                .sql("""
                        SELECT id, email, locale, expires_at, created_at
                          FROM kasl.member_invite
                         WHERE token_hash = :hash AND expires_at > :now
                        """)
                .param("hash", hash(token))
                .param("now", Timestamp.from(clock.instant()))
                .query((result, rowNumber) -> new Invite(result.getLong(1), result.getString(2), result.getString(3),
                        result.getTimestamp(4)
                                .toInstant(),
                        result.getTimestamp(5)
                                .toInstant()))
                .optional();
    }

    /**
     * 초대를 지운다(가입을 마쳤거나, 취소했거나, 메일을 보내지 못했을 때).
     *
     * @return 지웠으면 참
     */
    public boolean deleteInvite(long id) {
        return jdbcClient.sql("DELETE FROM kasl.member_invite WHERE id = :id")
                .param("id", id)
                .update() == 1;
    }

    /**
     * 기한이 남은 초대(최근 것부터).
     */
    public List<Invite> pendingInvites() {
        return jdbcClient
                .sql("""
                        SELECT id, email, locale, expires_at, created_at
                          FROM kasl.member_invite
                         WHERE expires_at > :now
                         ORDER BY created_at DESC, id DESC
                        """)
                .param("now", Timestamp.from(clock.instant()))
                .query((result, rowNumber) -> new Invite(result.getLong(1), result.getString(2), result.getString(3),
                        result.getTimestamp(4)
                                .toInstant(),
                        result.getTimestamp(5)
                                .toInstant()))
                .list();
    }

    /**
     * 발급한 토큰.
     *
     * @param token
     *            원문
     * @param expiresAt
     *            기한
     */
    public record Issued(String token, Instant expiresAt) {

        /**
         * 원문이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Issued[token=****, expiresAt=" + expiresAt + "]";
        }
    }

    /**
     * 발급한 초대.
     *
     * @param id
     *            초대의 id
     * @param issued
     *            토큰
     */
    public record IssuedInvite(long id, Issued issued) {
    }

    /**
     * 초대 하나.
     *
     * @param id
     *            초대의 id
     * @param email
     *            받는 주소
     * @param locale
     *            메일의 언어
     * @param expiresAt
     *            기한
     * @param createdAt
     *            보낸 시각
     */
    public record Invite(long id, String email, String locale, Instant expiresAt, Instant createdAt) {

        /**
         * 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Invite[id=" + id + "]";
        }
    }
}
