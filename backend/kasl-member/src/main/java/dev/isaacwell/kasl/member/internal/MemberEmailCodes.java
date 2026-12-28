package dev.isaacwell.kasl.member.internal;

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
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 이메일 인증 코드: 가입, 로그인한 회원의 이메일 변경, 로그인의 두 번째 확인, 2단계 로그인을 켜고 끄는 일에서 그 주소의 주인임을 6자리 코드로 확인한다.
 *
 * <ul>
 * <li><b>코드</b>: 암호용 난수 6자리. DB에는 페퍼에서 파생한 키의 HMAC({@link MemberIpHasher}, 용도 {@value #HASH_PURPOSE}, 행 id와 코드)만 둔다.
 * 6자리는 키 없는 해시로는 백만 번만 계산하면 원래 값이 드러나므로 키를 쓴다. 비교할 때는 고정 시간 비교를 한다.
 * <li><b>기한과 시도</b>: 코드는 {@link #CODE_VALIDITY}. 코드 하나에 틀린 입력이 {@value #MAX_ATTEMPTS}번이면 그 코드는 쓸 수 없다. 비교하는 동안 행을
 * 잠가({@code FOR
 * UPDATE}) 동시에 보낸 입력도 하나씩 센다.
 * <li><b>세션에 묶기</b>: 코드는 요청한 브라우저의 세션에만 있는 무작위 값({@value #BINDING_ATTRIBUTE})에 묶는다. DB에는 그 값의 SHA-256만 둔다. 다른 브라우저에서는
 * 같은 코드를 넣어도 맞지 않는다. 세션마다·용도마다 행이 하나라 새 코드를 요청하면 앞 코드는 지워진다.
 * <li><b>가입의 확인된 상태</b>: 가입 코드를 맞히면 {@link #VERIFIED_VALIDITY} 안에 같은 세션에서 가입을 마쳐야 한다. 같은 세션이 그 기한을 지금부터
 * {@link #VERIFIED_VALIDITY}로 늘릴 수 있다: {@value #VERIFIED_MAX_EXTENSIONS}번까지이고, 맞힌 때부터 {@link #VERIFIED_MAX_LIFETIME}을
 * 넘지 않는다. 코드의 연장과 같은 묶음 값별 횟수 제한({@link #EXTEND_POLICY})을 함께 쓴다.
 * <li><b>연장</b> (KWCAG 6.2.1 응답시간 조절): 같은 세션이 같은 코드의 기한을 지금부터 {@link #CODE_VALIDITY}로 늘린다. 코드 하나에
 * {@value #MAX_EXTENSIONS}번까지이고, 처음 만든 때부터 {@link #MAX_LIFETIME}을 넘지 않는다. 코드를 새로 만들거나 알려 주지 않고, 틀린 입력의 수는 그대로다. 묶음 값마다
 * {@link #EXTEND_POLICY}의 횟수 제한이 걸린다.
 * <li><b>가짜 코드</b>: 이미 가입된 주소로 가입 코드나 이메일 변경 코드를 요청하면 호출하는 쪽이 같은 {@link #issue}로 행을 만들고 코드를 보내지 않는다. 행은 진짜 코드와 똑같아
 * 확인·연장·파기가 같게 돈다.
 * </ul>
 */
public class MemberEmailCodes {

    /** 코드의 유효 시간. */
    public static final Duration CODE_VALIDITY = Duration.ofMinutes(10);

    /** 가입 코드를 맞힌 뒤 가입을 마쳐야 하는 시간. */
    public static final Duration VERIFIED_VALIDITY = Duration.ofMinutes(30);

    /**
     * 확인된 상태를 연장할 수 있는 횟수. 코드의 연장과 같은 근거다: KWCAG 6.2.1 심사지침 14가 "10회 이상 연장"이나 "기본 제한의 10배 이상" 가운데 하나를 요구하고 둘 다 지킨다. 상한을
     * 두는 것은 확인된 이메일이 한 브라우저에 오래 묶여 있지 않게 하기 위해서다. 법에서 온 값도 사이트가 설정하는 보안 기준도 아니라서 {@code ComplianceDefaults}나
     * {@code SecurityBaseline}이 아니라 여기에 둔다.
     */
    public static final int VERIFIED_MAX_EXTENSIONS = 10;

    /** 코드를 맞힌 때부터 확인된 상태를 늘릴 수 있는 가장 긴 수명: 확인된 상태의 10배(300분). */
    public static final Duration VERIFIED_MAX_LIFETIME = VERIFIED_VALIDITY.multipliedBy(10);

    /** 코드 하나에 받는 틀린 입력의 수. */
    public static final int MAX_ATTEMPTS = 5;

    /** 코드 하나를 연장할 수 있는 횟수 (심사지침 14: 10회 이상 연장). */
    public static final int MAX_EXTENSIONS = 10;

    /** 코드를 만든 때부터 연장으로 늘릴 수 있는 가장 긴 수명: 유효 시간의 10배. */
    public static final Duration MAX_LIFETIME = CODE_VALIDITY.multipliedBy(10);

    /** 연장 요청의 묶음 값(브라우저 세션)별 한도: 10분에 20회. 코드 하나에 10번이라 그 두 배다. */
    static final RateLimitPolicy EXTEND_POLICY = RateLimitPolicy.of("member-code-extend", 20, Duration.ofMinutes(10));

    /** 세션에 두는 무작위 값의 속성 이름. */
    static final String BINDING_ATTRIBUTE = MemberEmailCodes.class.getName() + ".binding";

    /** 코드의 해시를 만드는 {@link MemberIpHasher}의 용도 이름. */
    public static final String HASH_PURPOSE = "email-code";

    private static final int CODE_DIGITS = 6;

    /** 용도. */
    public enum Purpose {

        /** 가입. 회원이 아직 없다. */
        SIGNUP,

        /** 로그인한 회원의 이메일 변경. */
        EMAIL_CHANGE,

        /** 2단계 로그인을 켠 회원의 두 번째 확인. 회원마다 사용할 수 있는 코드가 하나다({@link MemberEmailCodes#discardOf}). */
        LOGIN,

        /** 로그인한 회원이 2단계 로그인을 켬. 켜는 코드로 끄지 못하게 끄는 코드와 나눈다. */
        TWO_STEP_ENABLE,

        /** 로그인한 회원이 2단계 로그인을 끔. */
        TWO_STEP_DISABLE,

        /** 2단계 로그인을 켠 회원의 패스키 등록. */
        PASSKEY_REGISTER,

        /** 2단계 로그인을 켠 회원의 이메일 변경에서 지금 주소로 보내는 코드. 새 주소로 보내는 코드는 {@link #EMAIL_CHANGE}다. */
        EMAIL_CHANGE_CONFIRM,

        /** 2단계 로그인을 켠 회원의 탈퇴. */
        WITHDRAW
    }

    /**
     * 새로 만든 코드.
     *
     * @param id
     *            코드 행의 id
     * @param code
     *            메일에 넣을 6자리
     * @param expiresAt
     *            기한
     */
    public record Issued(long id, String code, Instant expiresAt) {

        /**
         * 코드가 로그에 찍히지 않게 가린다.
         */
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
     * @param email
     *            맞혔을 때 코드를 보낸 주소
     * @param locale
     *            맞혔을 때 코드를 요청한 언어
     */
    public record Check(Outcome outcome, int attemptsLeft, @Nullable String email, @Nullable String locale) {

        static Check of(Outcome outcome) {
            return new Check(outcome, 0, null, null);
        }
    }

    /** 비교한 결과의 종류. */
    public enum Outcome {

        /** 맞았다. */
        MATCHED,

        /** 틀렸다. 남은 입력이 있으면 다시 넣을 수 있다. */
        WRONG,

        /** 틀렸고 이번이 마지막 입력이었다. 그 코드는 더 쓸 수 없다. 로그인의 두 번째 확인만 {@link #EXPIRED}와 구분한다. */
        EXHAUSTED,

        /** 쓸 수 있는 코드가 없다(요청하지 않음, 기한 지남, 다 틀림, 다른 세션). 새 코드를 받아야 한다. */
        EXPIRED
    }

    /**
     * 확인을 마친 가입.
     *
     * @param email
     *            확인한 주소
     * @param locale
     *            요청한 언어
     */
    public record Verified(String email, String locale) {
    }

    /**
     * 연장한 결과.
     *
     * @param outcome
     *            결과
     * @param expiresAt
     *            연장했을 때 새 기한. 그 밖에는 {@code null}
     * @param extensionsLeft
     *            연장했을 때 더 연장할 수 있는 수
     */
    public record Extension(ExtendOutcome outcome, @Nullable Instant expiresAt, int extensionsLeft) {

        static Extension of(ExtendOutcome outcome) {
            return new Extension(outcome, null, 0);
        }
    }

    /** 연장한 결과의 종류. */
    public enum ExtendOutcome {

        /** 늘렸다. 지금 늘려도 기한이 늦춰지지 않으면(받자마자 누름) 세지 않고 지금 기한을 그대로 준다. */
        EXTENDED,

        /** 더 늘릴 수 없다({@value MemberEmailCodes#MAX_EXTENSIONS}번을 다 썼거나 최대 수명에 닿았다). 새 코드를 받아야 한다. */
        LIMIT,

        /** 쓸 수 있는 코드가 없다({@link Outcome#EXPIRED}와 같다). */
        EXPIRED
    }

    private final JdbcClient jdbcClient;

    private final MemberIpHasher hasher;

    private final RateLimiter rateLimiter;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param jdbcClient
     *            DB
     * @param hasher
     *            페퍼에서 파생한 키의 HMAC
     * @param rateLimiter
     *            연장 요청의 횟수 제한
     * @param clock
     *            현재 시각의 출처
     */
    public MemberEmailCodes(JdbcClient jdbcClient, MemberIpHasher hasher, RateLimiter rateLimiter, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.hasher = hasher;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * 이 브라우저 세션의 묶음 값(의 해시). 없으면 만든다(세션이 없으면 세션도 만든다).
     */
    public String binding(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        Object value = session.getAttribute(BINDING_ATTRIBUTE);
        String binding;
        if (value instanceof String existing) {
            binding = existing;
        } else {
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            binding = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(bytes);
            session.setAttribute(BINDING_ATTRIBUTE, binding);
        }
        return MemberTokens.hash(binding);
    }

    /**
     * 이 브라우저 세션의 묶음 값(의 해시). 세션이나 값이 없으면 빈 값이다(만들지 않는다).
     */
    public Optional<String> existingBinding(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(BINDING_ATTRIBUTE) instanceof String binding)) {
            return Optional.empty();
        }
        return Optional.of(MemberTokens.hash(binding));
    }

    /**
     * 발급한 그 코드만 지운다. 코드 메일(가짜 코드면 안내 메일)을 못 보냈을 때 부른다. 발송 실패는 늦게 돌아올 수 있으므로, 그사이 같은 세션이 새로 받은 코드와 확인을 마친 가입은 남긴다.
     */
    public void discard(Issued issued) {
        jdbcClient.sql("DELETE FROM kasl.member_email_code WHERE id = :id AND verified_at IS NULL")
                .param("id", issued.id())
                .update();
    }

    /**
     * 그 회원에게 그 용도로 보낸 코드를 브라우저와 관계없이 모두 지운다. 로그인 코드를 새로 만들기 전에 부른다: 브라우저를 여러 개 열어 맞혀 볼 수 있는 횟수를 늘리지 못하게 한다. 부르는 쪽이 회원
     * 행을 잠근 트랜잭션 안에서 부른다.
     */
    public void discardOf(long memberId, Purpose purpose) {
        jdbcClient.sql("DELETE FROM kasl.member_email_code WHERE member_id = :memberId AND purpose = :purpose")
                .param("memberId", memberId)
                .param("purpose", purpose.name())
                .update();
    }

    /**
     * 이 세션에서 그 회원이 받은 코드의 기한과 남은 연장 수. 쓸 수 있는 코드가 없으면 빈 값이다. 새로 고친 화면이 코드를 다시 보내지 않고 이어 가는 데 쓴다.
     *
     * @param email
     *            그 회원의 지금 주소. 다른 주소로 보낸 코드는 없는 것으로 본다
     */
    public Optional<Extension> codeClock(String bindingHash, Purpose purpose, long memberId, String email) {
        return jdbcClient.sql("""
                SELECT expires_at, extensions FROM kasl.member_email_code
                 WHERE binding_hash = :binding AND purpose = :purpose AND member_id = :memberId AND email = :email
                   AND expires_at > :now AND attempts < :limit
                """)
                .param("binding", bindingHash)
                .param("purpose", purpose.name())
                .param("memberId", memberId)
                .param("email", email)
                .param("now", Timestamp.from(clock.instant()))
                .param("limit", MAX_ATTEMPTS)
                .query((result, rowNumber) -> new Extension(ExtendOutcome.EXTENDED, result.getTimestamp(1)
                        .toInstant(), MAX_EXTENSIONS - result.getInt(2)))
                .optional();
    }

    /**
     * 새 코드를 만들어 둔다. 같은 세션·용도의 앞 코드는 지운다. 호출하는 쪽의 트랜잭션 안에서 부른다.
     *
     * @param memberId
     *            그 코드를 받는 회원. 가입이면 {@code null}
     */
    public Issued issue(String bindingHash, Purpose purpose, @Nullable Long memberId, String email, String locale) {
        jdbcClient.sql("DELETE FROM kasl.member_email_code WHERE binding_hash = :binding AND purpose = :purpose")
                .param("binding", bindingHash)
                .param("purpose", purpose.name())
                .update();
        String code = newCode();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(CODE_VALIDITY);
        long id = jdbcClient.sql("""
                INSERT INTO kasl.member_email_code
                    (purpose, binding_hash, member_id, email, locale, code_hash, expires_at, created_at)
                VALUES (:purpose, :binding, :memberId, :email, :locale, '', :expiresAt, :now)
                RETURNING id
                """)
                .param("purpose", purpose.name())
                .param("binding", bindingHash)
                .param("memberId", memberId)
                .param("email", email)
                .param("locale", locale)
                .param("expiresAt", Timestamp.from(expiresAt))
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
        jdbcClient.sql("UPDATE kasl.member_email_code SET code_hash = :hash WHERE id = :id")
                .param("hash", hasher.hash(HASH_PURPOSE, id + ":" + code))
                .param("id", id)
                .update();
        return new Issued(id, code, expiresAt);
    }

    /**
     * 코드를 비교한다. 틀리면 그 코드의 입력 수를 하나 올린다. 호출하는 쪽의 트랜잭션 안에서 부른다(행을 잠근다).
     *
     * <p>
     * 가입 코드를 맞히면 확인된 상태({@link #VERIFIED_VALIDITY})로 둔다. 다른 용도의 코드를 맞히면 행을 지운다(호출하는 쪽이 바로 처리한다).
     *
     * @param memberId
     *            그 코드를 받은 회원. 가입이면 {@code null}. 다른 회원의 행은 보지 않는다
     */
    public Check check(String bindingHash, Purpose purpose, @Nullable Long memberId, String code) {
        Instant now = clock.instant();
        Optional<Row> found = jdbcClient.sql("""
                SELECT id, member_id, email, locale, code_hash, attempts, expires_at
                  FROM kasl.member_email_code
                 WHERE binding_hash = :binding AND purpose = :purpose
                 FOR UPDATE
                """)
                .param("binding", bindingHash)
                .param("purpose", purpose.name())
                .query((result, rowNumber) -> new Row(result.getLong("id"), (Long) result.getObject("member_id"),
                        String.valueOf(result.getString("email")), String.valueOf(result.getString("locale")), String
                                .valueOf(result.getString("code_hash")),
                        result.getInt("attempts"),
                        result.getTimestamp("expires_at")
                                .toInstant()))
                .optional();
        if (found.isEmpty()) {
            return Check.of(Outcome.EXPIRED);
        }
        Row row = found.get();
        boolean otherMember = memberId == null ? row.memberId() != null : !memberId.equals(row.memberId());
        if (otherMember || !now.isBefore(row.expiresAt()) || row.attempts() >= MAX_ATTEMPTS) {
            return Check.of(Outcome.EXPIRED);
        }
        if (!matches(row, code)) {
            int attempts = row.attempts() + 1;
            jdbcClient.sql("UPDATE kasl.member_email_code SET attempts = :attempts WHERE id = :id")
                    .param("attempts", attempts)
                    .param("id", row.id())
                    .update();
            int left = MAX_ATTEMPTS - attempts;
            return left > 0 ? new Check(Outcome.WRONG, left, null, null) : Check.of(Outcome.EXHAUSTED);
        }
        if (purpose == Purpose.SIGNUP) {
            jdbcClient.sql("""
                    UPDATE kasl.member_email_code
                       SET verified_at = COALESCE(verified_at, :now),
                           verified_until = COALESCE(verified_until, :until)
                     WHERE id = :id
                    """)
                    .param("now", Timestamp.from(now))
                    .param("until", Timestamp.from(now.plus(VERIFIED_VALIDITY)))
                    .param("id", row.id())
                    .update();
        } else {
            jdbcClient.sql("DELETE FROM kasl.member_email_code WHERE id = :id")
                    .param("id", row.id())
                    .update();
        }
        return new Check(Outcome.MATCHED, MAX_ATTEMPTS - row.attempts(), row.email(), row.locale());
    }

    /**
     * 같은 코드의 기한을 지금부터 {@link #CODE_VALIDITY}로 늘린다. 코드를 새로 만들거나 알려 주지 않는다. 코드 하나에 {@value #MAX_EXTENSIONS}번까지이고, 새 기한은
     * 코드를 만든 때부터 {@link #MAX_LIFETIME}을 넘지 않는다. 틀린 입력의 수는 그대로다. 호출하는 쪽의 트랜잭션 안에서 부른다(행을 잠근다).
     *
     * @param memberId
     *            그 코드를 받은 회원. 가입이면 {@code null}. 다른 회원의 행은 보지 않는다
     * @throws RateLimitExceededException
     *             이 세션의 연장 요청이 {@link #EXTEND_POLICY}를 넘었을 때
     */
    public Extension extend(String bindingHash, Purpose purpose, @Nullable Long memberId) {
        RateLimitResult limit = rateLimiter.hit(EXTEND_POLICY, bindingHash);
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        Instant now = clock.instant();
        Optional<ExtendRow> found = jdbcClient.sql("""
                SELECT id, member_id, attempts, extensions, expires_at, created_at, verified_at
                  FROM kasl.member_email_code
                 WHERE binding_hash = :binding AND purpose = :purpose
                 FOR UPDATE
                """)
                .param("binding", bindingHash)
                .param("purpose", purpose.name())
                .query((result, rowNumber) -> new ExtendRow(result.getLong("id"), (Long) result.getObject(
                        "member_id"), result.getInt("attempts"), result.getInt("extensions"), result
                                .getTimestamp(
                                        "expires_at")
                                .toInstant(),
                        result.getTimestamp("created_at")
                                .toInstant(),
                        result.getTimestamp("verified_at") != null))
                .optional();
        if (found.isEmpty()) {
            return Extension.of(ExtendOutcome.EXPIRED);
        }
        ExtendRow row = found.get();
        boolean otherMember = memberId == null ? row.memberId() != null : !memberId.equals(row.memberId());
        if (otherMember || row.verified() || !now.isBefore(row.expiresAt()) || row.attempts() >= MAX_ATTEMPTS) {
            return Extension.of(ExtendOutcome.EXPIRED);
        }
        if (row.extensions() >= MAX_EXTENSIONS) {
            return Extension.of(ExtendOutcome.LIMIT);
        }
        Instant cap = row.createdAt()
                .plus(MAX_LIFETIME);
        if (!row.expiresAt()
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
                "UPDATE kasl.member_email_code SET extensions = :extensions, expires_at = :expiresAt WHERE id = :id")
                .param("extensions", extensions)
                .param("expiresAt", Timestamp.from(next))
                .param("id", row.id())
                .update();
        return new Extension(ExtendOutcome.EXTENDED, next, MAX_EXTENSIONS - extensions);
    }

    /**
     * 이 세션에서 확인을 마친 가입을 꺼낸다(꺼내면 지운다). 확인하지 않았거나 확인 뒤 {@link #VERIFIED_VALIDITY}가 지났으면 빈 값이다. 호출하는 쪽의 트랜잭션 안에서 부른다.
     */
    public Optional<Verified> takeVerifiedSignup(String bindingHash) {
        return jdbcClient.sql("""
                DELETE FROM kasl.member_email_code
                 WHERE binding_hash = :binding AND purpose = 'SIGNUP'
                   AND verified_at IS NOT NULL AND verified_until > :now
                RETURNING email, locale
                """)
                .param("binding", bindingHash)
                .param("now", Timestamp.from(clock.instant()))
                .query((result, rowNumber) -> new Verified(String.valueOf(result.getString(1)), String.valueOf(result
                        .getString(2))))
                .optional();
    }

    /**
     * 이 세션에서 확인을 마친 가입의 주소(지우지 않는다). 가입 화면이 정보 입력 단계를 다시 열 때 쓴다.
     */
    public Optional<String> verifiedSignupEmail(String bindingHash) {
        return jdbcClient.sql("""
                SELECT email FROM kasl.member_email_code
                 WHERE binding_hash = :binding AND purpose = 'SIGNUP'
                   AND verified_at IS NOT NULL AND verified_until > :now
                """)
                .param("binding", bindingHash)
                .param("now", Timestamp.from(clock.instant()))
                .query(String.class)
                .optional();
    }

    /**
     * 쓸 수 없게 된 행을 지운다: 코드의 기한이 지났고 확인된 상태도 아니거나 그 기한이 지난 것. 예약 작업이 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeExpired() {
        return jdbcClient.sql("""
                DELETE FROM kasl.member_email_code
                 WHERE expires_at <= :now AND (verified_until IS NULL OR verified_until <= :now)
                """)
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    private boolean matches(Row row, String code) {
        String trimmed = code.strip();
        if (trimmed.length() != CODE_DIGITS || !trimmed.chars()
                .allMatch(c -> c >= '0' && c <= '9')) {
            // 모양이 틀린 입력도 틀린 입력으로 센다(시간을 고르게 쓰려고 해시는 계산한다)
            hasher.hash(HASH_PURPOSE, row.id() + ":000000");
            return false;
        }
        List<String> candidates = hasher.candidates(HASH_PURPOSE, row.id() + ":" + trimmed);
        boolean matched = false;
        byte[] stored = row.codeHash()
                .getBytes(StandardCharsets.US_ASCII);
        for (String candidate : candidates) {
            matched |= MessageDigest.isEqual(stored, candidate.getBytes(StandardCharsets.US_ASCII));
        }
        return matched;
    }

    private String newCode() {
        return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
    }

    /**
     * 이 세션에서 확인을 마친 가입의 기한과 남은 연장 수. 확인하지 않았거나 기한이 지났으면 빈 값이다.
     */
    public Optional<Extension> verifiedSignupClock(String bindingHash) {
        return jdbcClient.sql("""
                SELECT verified_until, verified_extensions FROM kasl.member_email_code
                 WHERE binding_hash = :binding AND purpose = 'SIGNUP'
                   AND verified_at IS NOT NULL AND verified_until > :now
                """)
                .param("binding", bindingHash)
                .param("now", Timestamp.from(clock.instant()))
                .query((result, rowNumber) -> new Extension(ExtendOutcome.EXTENDED, result.getTimestamp(1)
                        .toInstant(), VERIFIED_MAX_EXTENSIONS - result.getInt(2)))
                .optional();
    }

    /**
     * 가입의 확인된 상태의 기한을 지금부터 {@link #VERIFIED_VALIDITY}로 늘린다 (KWCAG 6.2.1). {@value #VERIFIED_MAX_EXTENSIONS}번까지이고, 새 기한은
     * 맞힌 때부터 {@link #VERIFIED_MAX_LIFETIME}을 넘지 않는다. 호출하는 쪽의 트랜잭션 안에서 부른다(행을 잠근다).
     *
     * @throws RateLimitExceededException
     *             이 세션의 연장 요청이 {@link #EXTEND_POLICY}를 넘었을 때(코드의 연장과 함께 센다)
     */
    public Extension extendVerifiedSignup(String bindingHash) {
        RateLimitResult limit = rateLimiter.hit(EXTEND_POLICY, bindingHash);
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        Instant now = clock.instant();
        Optional<VerifiedRow> found = jdbcClient.sql("""
                SELECT id, verified_at, verified_until, verified_extensions
                  FROM kasl.member_email_code
                 WHERE binding_hash = :binding AND purpose = 'SIGNUP' AND verified_at IS NOT NULL
                 FOR UPDATE
                """)
                .param("binding", bindingHash)
                .query((result, rowNumber) -> new VerifiedRow(result.getLong("id"), result.getTimestamp(
                        "verified_at")
                        .toInstant(),
                        result.getTimestamp("verified_until")
                                .toInstant(),
                        result.getInt("verified_extensions")))
                .optional();
        if (found.isEmpty() || !now.isBefore(found.get()
                .verifiedUntil())) {
            return Extension.of(ExtendOutcome.EXPIRED);
        }
        VerifiedRow row = found.get();
        if (row.extensions() >= VERIFIED_MAX_EXTENSIONS) {
            return Extension.of(ExtendOutcome.LIMIT);
        }
        Instant cap = row.verifiedAt()
                .plus(VERIFIED_MAX_LIFETIME);
        if (!row.verifiedUntil()
                .isBefore(cap)) {
            return Extension.of(ExtendOutcome.LIMIT);
        }
        Instant next = now.plus(VERIFIED_VALIDITY);
        if (next.isAfter(cap)) {
            next = cap;
        }
        if (!next.isAfter(row.verifiedUntil())) {
            // 맞히자마자 누른 연장처럼 늘어나는 것이 없으면 세지 않고 지금 기한을 알린다
            return new Extension(ExtendOutcome.EXTENDED, row.verifiedUntil(), VERIFIED_MAX_EXTENSIONS - row
                    .extensions());
        }
        int extensions = row.extensions() + 1;
        jdbcClient.sql("""
                UPDATE kasl.member_email_code
                   SET verified_extensions = :extensions, verified_until = :until
                 WHERE id = :id
                """)
                .param("extensions", extensions)
                .param("until", Timestamp.from(next))
                .param("id", row.id())
                .update();
        return new Extension(ExtendOutcome.EXTENDED, next, VERIFIED_MAX_EXTENSIONS - extensions);
    }

    private record VerifiedRow(long id, Instant verifiedAt, Instant verifiedUntil, int extensions) {
    }

    private record ExtendRow(long id, @Nullable Long memberId, int attempts, int extensions, Instant expiresAt,
            Instant createdAt, boolean verified) {
    }

    private record Row(long id, @Nullable Long memberId, String email, String locale, String codeHash, int attempts,
            Instant expiresAt) {
    }
}
