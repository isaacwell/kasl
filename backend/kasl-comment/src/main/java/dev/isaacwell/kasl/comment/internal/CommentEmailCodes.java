package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 비회원이 댓글에 남길 이메일의 인증 코드: 그 주소로 보낸 6자리 코드를 맞힌 브라우저만 그 주소를 댓글에 남길 수 있다. 값과 규칙은 회원 가입의 코드와 같다(회원 모듈 없이도 켜지므로 따로 둔다).
 *
 * <ul>
 * <li><b>코드</b>: 암호용 난수 6자리. DB에는 서버 키에서 파생한 키의 HMAC({@link CommentKeys#emailCodeHash}, 행 id와 코드)만 둔다. 비교는 고정 시간으로 한다.
 * <li><b>주소</b>: 인증하기 전의 주소는 저장하지 않는다. 행에는 주소의 키 있는 해시({@link CommentKeys#addressKey})만 두고, 댓글을 등록할 때 보낸 주소와 비교한다.
 * <li><b>기한과 시도</b>: 코드는 {@link #CODE_VALIDITY}. 틀린 입력이 {@value #MAX_ATTEMPTS}번이면 쓸 수 없다. 비교하는 동안 행을 잠가({@code FOR
 * UPDATE}) 동시에 보낸 입력도 하나씩 센다.
 * <li><b>세션에 묶기</b>: 요청한 브라우저의 세션에만 있는 무작위 값에 묶는다. DB에는 그 값의 SHA-256만 둔다. 세션마다 행이 하나라 새 코드를 요청하면 앞 코드는 쓸 수 없다.
 * <li><b>인증한 상태</b>: 맞히면 {@link #VERIFIED_VALIDITY} 동안 같은 세션이 같은 주소로 쓰는 댓글에 코드를 다시 묻지 않는다. 글에는 묶지 않는다: 인증이 증명하는 것은 이
 * 브라우저를 쓰는 사람이 그 메일함을 본다는 것이다. 지나면 다음 등록에서 코드를 다시 물을 뿐 쓴 글이 사라지지 않으므로 연장은 없다.
 * <li><b>연장</b>(KWCAG 6.2.1 응답시간 조절): 같은 코드의 기한을 지금부터 {@link #CODE_VALIDITY}로 늘린다. 코드 하나에 {@value #MAX_EXTENSIONS}번까지이고
 * 만든 때부터 {@link #MAX_LIFETIME}을 넘지 않는다. 틀린 입력의 수는 그대로다.
 * </ul>
 */
public class CommentEmailCodes {

    /** 코드의 유효 시간. */
    public static final Duration CODE_VALIDITY = Duration.ofMinutes(10);

    /** 맞힌 뒤 같은 브라우저에서 같은 주소에 코드를 다시 묻지 않는 시간. */
    public static final Duration VERIFIED_VALIDITY = Duration.ofMinutes(30);

    /** 코드 하나에 받는 틀린 입력의 수. */
    public static final int MAX_ATTEMPTS = 5;

    /** 코드 하나를 연장할 수 있는 횟수 (심사지침 14: 10회 이상 연장). */
    public static final int MAX_EXTENSIONS = 10;

    /** 코드를 만든 때부터 연장으로 늘릴 수 있는 가장 긴 수명: 유효 시간의 10배. */
    public static final Duration MAX_LIFETIME = CODE_VALIDITY.multipliedBy(10);

    /** 연장 요청의 묶음 값(브라우저 세션)별 한도: 코드 하나에 10번이라 그 두 배다. */
    static final RateLimitPolicy EXTEND_POLICY = RateLimitPolicy.of("comment-email-code-extend", 20, Duration.ofMinutes(
            10));

    /** 세션에 두는 무작위 값의 속성 이름. */
    static final String BINDING_ATTRIBUTE = CommentEmailCodes.class.getName() + ".binding";

    private static final int CODE_DIGITS = 6;

    private final JdbcClient jdbcClient;

    private final CommentKeys keys;

    private final RateLimiter rateLimiter;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param jdbcClient
     *            DB
     * @param keys
     *            코드의 해시
     * @param rateLimiter
     *            연장 요청의 횟수 제한
     * @param clock
     *            현재 시각의 출처
     */
    public CommentEmailCodes(JdbcClient jdbcClient, CommentKeys keys, RateLimiter rateLimiter, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.keys = keys;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * 이 브라우저 세션의 묶음 값(의 해시). 없으면 만든다(세션이 없으면 세션도 만든다).
     */
    public String binding(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        String binding;
        if (session.getAttribute(BINDING_ATTRIBUTE) instanceof String existing) {
            binding = existing;
        } else {
            binding = randomValue();
            session.setAttribute(BINDING_ATTRIBUTE, binding);
        }
        return CommentKeys.sha256(binding);
    }

    /**
     * 이 브라우저 세션의 묶음 값(의 해시). 세션이나 값이 없으면 빈 값이다(만들지 않는다).
     */
    public Optional<String> existingBinding(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(BINDING_ATTRIBUTE) instanceof String binding)) {
            return Optional.empty();
        }
        return Optional.of(CommentKeys.sha256(binding));
    }

    /**
     * 이 세션이 그 주소를 인증했고 아직 {@link #VERIFIED_VALIDITY}가 지나지 않았는지.
     *
     * @param addressKey
     *            {@link CommentKeys#addressKey}
     */
    public boolean verified(String bindingHash, String addressKey) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.comment_email_code
                 WHERE binding_hash = :binding AND address_key = :address AND verified_until > :now
                """)
                .param("binding", bindingHash)
                .param("address", addressKey)
                .param("now", Timestamp.from(clock.instant()))
                .query(Integer.class)
                .single() > 0;
    }

    /**
     * 이 세션이 그 주소로 받은, 아직 쓸 수 있는 코드의 기한과 남은 연장 수. 맞힌 코드, 기한이 지났거나 다 틀린 코드, 다른 주소의 코드면 빈 값이다.
     */
    public Optional<Extension> live(String bindingHash, String addressKey) {
        return jdbcClient.sql("""
                SELECT expires_at, extensions FROM kasl.comment_email_code
                 WHERE binding_hash = :binding AND address_key = :address AND verified_until IS NULL
                   AND expires_at > :now AND attempts < :maxAttempts
                """)
                .param("binding", bindingHash)
                .param("address", addressKey)
                .param("now", Timestamp.from(clock.instant()))
                .param("maxAttempts", MAX_ATTEMPTS)
                .query((result, rowNumber) -> new Extension(ExtendOutcome.EXTENDED, result.getTimestamp(1)
                        .toInstant(), MAX_EXTENSIONS - result.getInt(2)))
                .optional();
    }

    /**
     * 발급한 그 코드만 지운다. 코드 메일을 못 보냈을 때 부른다. 발송 실패는 늦게 돌아올 수 있으므로, 그사이 같은 세션이 새로 받은 코드와 인증을 마친 상태는 남긴다.
     */
    public void discard(Issued issued) {
        jdbcClient.sql("""
                DELETE FROM kasl.comment_email_code
                 WHERE id = :id AND code_hash = :hash AND verified_until IS NULL
                """)
                .param("id", issued.id())
                .param("hash", issued.codeHash())
                .update();
    }

    /**
     * 새 코드를 만들어 둔다. 같은 세션의 앞 코드와 인증한 상태는 버린다. 호출하는 쪽의 트랜잭션 안에서 부른다.
     */
    public Issued issue(String bindingHash, String addressKey) {
        return store(bindingHash, addressKey, newCode());
    }

    /**
     * 어떤 입력과도 맞지 않는 행을 둔다. 메일을 보내지 않은 요청에 쓴다: 그 뒤의 확인(남은 입력 수, 다 틀린 뒤의 응답)과 연장이 코드를 보낸 요청과 같게 답하지만, 메일이 가지 않은 주소를 맞혀서
     * 인증할 수는 없다. 호출하는 쪽의 트랜잭션 안에서 부른다.
     */
    public void issueUnmatchable(String bindingHash, String addressKey) {
        // 6자리 숫자가 아닌 무작위 값의 해시라 어떤 코드의 해시와도 같지 않다. 하는 일은 진짜 코드와 같아 걸리는 시간도 같다
        store(bindingHash, addressKey, randomValue());
    }

    private Issued store(String bindingHash, String addressKey, String code) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(CODE_VALIDITY);
        // 앞 행을 지우고 넣는 것과 같다. 한 문장이라 같은 세션이 동시에 요청해도 고유 제약에 걸려 실패하지 않는다
        long id = jdbcClient.sql("""
                INSERT INTO kasl.comment_email_code (binding_hash, address_key, code_hash, expires_at, created_at)
                VALUES (:binding, :address, '', :expiresAt, :now)
                ON CONFLICT (binding_hash) DO UPDATE
                   SET address_key = EXCLUDED.address_key, code_hash = EXCLUDED.code_hash, attempts = 0, extensions = 0,
                       expires_at = EXCLUDED.expires_at, created_at = EXCLUDED.created_at, verified_until = NULL
                RETURNING id
                """)
                .param("binding", bindingHash)
                .param("address", addressKey)
                .param("expiresAt", Timestamp.from(expiresAt))
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
        String codeHash = keys.emailCodeHash(id, code);
        jdbcClient.sql("UPDATE kasl.comment_email_code SET code_hash = :hash WHERE id = :id")
                .param("hash", codeHash)
                .param("id", id)
                .update();
        return new Issued(id, codeHash, code, expiresAt);
    }

    /**
     * 코드를 비교한다. 틀리면 그 코드의 입력 수를 하나 올리고, 맞으면 인증한 상태로 둔다(그 코드는 더 쓰지도 늘리지도 못한다). 호출하는 쪽의 트랜잭션 안에서 부른다(행을 잠근다).
     */
    public Check check(String bindingHash, String code) {
        Instant now = clock.instant();
        Optional<Row> found = lock(bindingHash);
        if (found.isEmpty() || !found.get()
                .usable(now)) {
            return new Check(Outcome.EXPIRED, 0);
        }
        Row row = found.get();
        if (!matches(row, code)) {
            int attempts = row.attempts() + 1;
            jdbcClient.sql("UPDATE kasl.comment_email_code SET attempts = :attempts WHERE id = :id")
                    .param("attempts", attempts)
                    .param("id", row.id())
                    .update();
            int left = MAX_ATTEMPTS - attempts;
            return left > 0 ? new Check(Outcome.WRONG, left) : new Check(Outcome.EXPIRED, 0);
        }
        jdbcClient.sql("""
                UPDATE kasl.comment_email_code SET verified_until = :until, expires_at = :now WHERE id = :id
                """)
                .param("until", Timestamp.from(now.plus(VERIFIED_VALIDITY)))
                .param("now", Timestamp.from(now))
                .param("id", row.id())
                .update();
        return new Check(Outcome.MATCHED, 0);
    }

    /**
     * 같은 코드의 기한을 지금부터 {@link #CODE_VALIDITY}로 늘린다. 호출하는 쪽의 트랜잭션 안에서 부른다(행을 잠근다).
     *
     * @throws RateLimitExceededException
     *             이 세션의 연장 요청이 {@link #EXTEND_POLICY}를 넘었을 때
     */
    public Extension extend(String bindingHash) {
        RateLimitResult limit = rateLimiter.hit(EXTEND_POLICY, bindingHash);
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        Instant now = clock.instant();
        Optional<Row> found = lock(bindingHash);
        if (found.isEmpty() || !found.get()
                .usable(now)) {
            return Extension.of(ExtendOutcome.EXPIRED);
        }
        Row row = found.get();
        Instant cap = row.createdAt()
                .plus(MAX_LIFETIME);
        if (row.extensions() >= MAX_EXTENSIONS || !row.expiresAt()
                .isBefore(cap)) {
            return Extension.of(ExtendOutcome.LIMIT);
        }
        Instant next = now.plus(CODE_VALIDITY);
        if (next.isAfter(cap)) {
            next = cap;
        }
        if (!next.isAfter(row.expiresAt())) {
            // 받자마자 누른 연장처럼 늘어나는 것이 없으면 세지 않고 지금 기한을 알린다
            return new Extension(ExtendOutcome.EXTENDED, row.expiresAt(), MAX_EXTENSIONS - row.extensions());
        }
        int extensions = row.extensions() + 1;
        jdbcClient.sql(
                "UPDATE kasl.comment_email_code SET extensions = :extensions, expires_at = :expiresAt WHERE id = :id")
                .param("extensions", extensions)
                .param("expiresAt", Timestamp.from(next))
                .param("id", row.id())
                .update();
        return new Extension(ExtendOutcome.EXTENDED, next, MAX_EXTENSIONS - extensions);
    }

    /**
     * 쓸 수 없게 된 행을 지운다: 코드의 기한이 지났고 인증한 상태도 아니거나 그 기한이 지난 것. 매시 정리가 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeExpired() {
        return jdbcClient.sql("""
                DELETE FROM kasl.comment_email_code
                 WHERE expires_at <= :now AND (verified_until IS NULL OR verified_until <= :now)
                """)
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    private Optional<Row> lock(String bindingHash) {
        return jdbcClient.sql("""
                SELECT id, code_hash, attempts, extensions, expires_at, created_at, verified_until
                  FROM kasl.comment_email_code
                 WHERE binding_hash = :binding
                 FOR UPDATE
                """)
                .param("binding", bindingHash)
                .query((result, rowNumber) -> new Row(result.getLong("id"), String.valueOf(result.getString(
                        "code_hash")), result.getInt("attempts"), result.getInt("extensions"), result
                                .getTimestamp(
                                        "expires_at")
                                .toInstant(),
                        result.getTimestamp("created_at")
                                .toInstant(),
                        result.getTimestamp("verified_until") != null))
                .optional();
    }

    private boolean matches(Row row, String code) {
        String trimmed = code.strip();
        boolean wellFormed = trimmed.length() == CODE_DIGITS && trimmed.chars()
                .allMatch(c -> c >= '0' && c <= '9');
        // 모양이 틀린 입력도 틀린 입력으로 센다(시간을 고르게 쓰려고 해시는 계산한다)
        String hash = keys.emailCodeHash(row.id(), wellFormed ? trimmed : "000000");
        return MessageDigest.isEqual(row.codeHash()
                .getBytes(StandardCharsets.US_ASCII), hash.getBytes(StandardCharsets.US_ASCII)) && wellFormed;
    }

    /** 무작위 32바이트(43자). */
    private String randomValue() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(bytes);
    }

    private String newCode() {
        return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
    }

    /**
     * 새로 만든 코드.
     *
     * @param id
     *            인증 행의 id. 같은 세션이 새 코드를 받아도 그대로다
     * @param codeHash
     *            코드의 해시. 그 행이 아직 이 코드의 것인지 가린다
     * @param code
     *            메일에 넣을 6자리
     * @param expiresAt
     *            기한
     */
    public record Issued(long id, String codeHash, String code, Instant expiresAt) {

        /** 코드가 로그에 찍히지 않게 가린다. */
        @Override
        public String toString() {
            return "Issued[****]";
        }
    }

    /**
     * 코드를 비교한 결과.
     *
     * @param outcome
     *            결과
     * @param attemptsLeft
     *            틀렸을 때 남은 입력 수
     */
    public record Check(Outcome outcome, int attemptsLeft) {
    }

    /** 비교한 결과의 종류. */
    public enum Outcome {

        /** 맞았다. */
        MATCHED,

        /** 틀렸다. 남은 입력이 있어 다시 넣을 수 있다. */
        WRONG,

        /** 쓸 수 있는 코드가 없다(요청하지 않음, 기한 지남, 다 틀림, 이미 맞힘, 다른 세션). 새 코드를 받아야 한다. */
        EXPIRED
    }

    /**
     * 연장한 결과나 지금의 기한.
     *
     * @param outcome
     *            결과
     * @param expiresAt
     *            기한. 연장하지 못했으면 {@code null}
     * @param extensionsLeft
     *            더 연장할 수 있는 수
     */
    public record Extension(ExtendOutcome outcome, @Nullable Instant expiresAt, int extensionsLeft) {

        static Extension of(ExtendOutcome outcome) {
            return new Extension(outcome, null, 0);
        }
    }

    /** 연장한 결과의 종류. */
    public enum ExtendOutcome {

        /** 늘렸다. 지금 늘려도 기한이 늦춰지지 않으면 세지 않고 지금 기한을 그대로 준다. */
        EXTENDED,

        /** 더 늘릴 수 없다(횟수를 다 썼거나 최대 수명에 닿았다). 새 코드를 받아야 한다. */
        LIMIT,

        /** 쓸 수 있는 코드가 없다({@link Outcome#EXPIRED}와 같다). */
        EXPIRED
    }

    private record Row(long id, String codeHash, int attempts, int extensions, Instant expiresAt, Instant createdAt,
            boolean verified) {

        boolean usable(Instant now) {
            return !verified && now.isBefore(expiresAt) && attempts < MAX_ATTEMPTS;
        }
    }
}
