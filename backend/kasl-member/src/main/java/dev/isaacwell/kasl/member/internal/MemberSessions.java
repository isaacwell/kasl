package dev.isaacwell.kasl.member.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.member.MemberPrincipal;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 세션 ({@code kasl.member_session}).
 *
 * <p>
 * 관리자 세션(Spring Session)과 저장소도 쿠키도 따로다. 그래서 회원 로그인으로는 관리자 API의 인증 정보가 생기지 않는다. 쿠키({@code __Host-KASL-MEMBER}, 개발 환경은
 * {@code KASL-MEMBER})의 값은 무작위 32바이트이고 DB에는 SHA-256만 둔다. 브라우저를 닫으면 사라지는 쿠키다. 브라우저를 닫은 뒤에도 이어지는 것은 회원이 고른 "로그인
 * 유지"({@link MemberKeepLogins})뿐이고, 그것도 쓸 때마다 이 세션을 새로 연다.
 *
 * <p>
 * 비활동 만료는 마지막 <b>활동</b> 시각으로 판정한다. 관리자와 같이 활동 신호와 상태를 바꾸는 요청만 이 시각을 갱신하고 조회는 갱신하지 않는다. <b>최대 유지 시간</b>(기본 24시간)은 세션을 연
 * 시각부터 재고 활동과 관계없이 끝난다.
 */
public class MemberSessions {

    /** 요청에 로그인한 회원을 실어 두는 속성 이름. */
    public static final String ATTRIBUTE = MemberSessions.class.getName() + ".principal";

    /**
     * 로그인했지만 회원에게 불리하게 바뀐 이용약관에 아직 동의하지 않은 회원을 실어 두는 속성 이름. 이 회원의 요청에는 {@link #ATTRIBUTE}가 없다(내 정보와 로그인 주소 제외).
     */
    public static final String UNAGREED_ATTRIBUTE = MemberSessions.class.getName() + ".unagreed";

    /** 운영 환경의 쿠키 이름. */
    public static final String SECURE_COOKIE = "__Host-KASL-MEMBER";

    /** 개발 환경(http://localhost)의 쿠키 이름. */
    public static final String PLAIN_COOKIE = "KASL-MEMBER";

    /**
     * 한 세션에서 본인 확인(지금 비밀번호 확인)을 틀릴 수 있는 횟수. 이만큼 틀리면 그 세션을 끝내고 다시 로그인하게 한다. 법에서 온 값이 아니라 회원 모듈의 값이다
     * ({@code ComplianceDefaults}에 두지 않는다). 로그인 잠금의 한도({@code kasl.member.login-failure-limit})와 따로다.
     */
    public static final int SELF_CHECK_LIMIT = 5;

    private final JdbcClient jdbcClient;

    private final MemberTokens tokens;

    private final Clock clock;

    private final Duration idleTimeout;

    private final Duration maxLifetime;

    private final boolean secureCookies;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param tokens
     *            무작위 값과 해시
     * @param clock
     *            현재 시각의 출처
     * @param idleTimeout
     *            비활동 만료
     * @param maxLifetime
     *            최대 유지 시간(세션을 연 때부터)
     * @param secureCookies
     *            쿠키에 {@code __Host-} 접두어와 {@code Secure}를 붙일지
     */
    public MemberSessions(JdbcClient jdbcClient, MemberTokens tokens, Clock clock, Duration idleTimeout,
            Duration maxLifetime, boolean secureCookies) {
        this.jdbcClient = jdbcClient;
        this.tokens = tokens;
        this.clock = clock;
        this.idleTimeout = idleTimeout;
        this.maxLifetime = maxLifetime;
        this.secureCookies = secureCookies;
    }

    /**
     * 쿠키 이름.
     */
    public String cookieName() {
        return secureCookies ? SECURE_COOKIE : PLAIN_COOKIE;
    }

    /**
     * 요청에 실린 로그인한 회원. 로그인하지 않았거나 바뀐 이용약관에 동의하기 전이라 이 주소를 쓸 수 없으면 {@code null}.
     */
    public static @Nullable MemberPrincipal current(HttpServletRequest request) {
        return request.getAttribute(ATTRIBUTE) instanceof MemberPrincipal principal ? principal : null;
    }

    /**
     * 로그인했지만 바뀐 이용약관에 아직 동의하지 않아 이 주소에서 로그인하지 않은 것으로 보는 회원. 그런 요청이 아니면 {@code null}.
     */
    public static @Nullable MemberPrincipal unagreed(HttpServletRequest request) {
        return request.getAttribute(UNAGREED_ATTRIBUTE) instanceof MemberPrincipal principal ? principal : null;
    }

    /**
     * 새 세션을 만들고 쿠키를 내려 준다. 이 브라우저의 앞 세션은 지운다(세션 고정 방지).
     *
     * @return 만든 세션의 id
     */
    public long start(long memberId, HttpServletRequest request, HttpServletResponse response) {
        String previous = cookieValue(request);
        if (previous != null) {
            deleteByToken(previous);
        }
        String token = tokens.newToken();
        Timestamp now = Timestamp.from(clock.instant());
        long id = jdbcClient.sql("""
                INSERT INTO kasl.member_session (member_id, token_hash, created_at, last_activity_at)
                VALUES (:memberId, :hash, :now, :now)
                RETURNING id
                """)
                .param("memberId", memberId)
                .param("hash", MemberTokens.hash(token))
                .param("now", now)
                .query(Long.class)
                .single();
        writeCookie(response, token, false);
        return id;
    }

    /**
     * 방금 연 세션을 쿠키 없이 찾는다: 로그인 유지의 동시 요청이 그 세션으로 처리되게 한다 ({@link MemberKeepLogins.UseOutcome#CONCURRENT}).
     */
    public Optional<MemberPrincipal> resolveById(long sessionId, long memberId) {
        return find("s.id = :id AND s.member_id = :memberId", sessionId, memberId, null);
    }

    /**
     * 쿠키의 세션을 찾는다. 끝난 세션(비활동 만료, 최대 유지 시간, 활성이 아닌 회원)은 지우고 비어 있는 값을 돌려준다.
     */
    public Optional<MemberPrincipal> resolve(HttpServletRequest request) {
        String token = cookieValue(request);
        if (token == null) {
            return Optional.empty();
        }
        return find("s.token_hash = :hash", 0, 0, MemberTokens.hash(token));
    }

    private Optional<MemberPrincipal> find(@CompileTimeConstant String condition, long sessionId, long memberId,
            @Nullable String hash) {
        Instant now = clock.instant();
        Optional<Found> found = jdbcClient
                .sql("""
                        SELECT s.id, s.last_activity_at, s.created_at, m.id, m.nickname, m.locale, m.status,
                               EXISTS (SELECT 1 FROM kasl.member_keep_login k
                                        WHERE k.session_id = s.id AND k.member_id = s.member_id
                                          AND k.expires_at > :now)
                          FROM kasl.member_session s
                          JOIN kasl.member m ON m.id = s.member_id
                         WHERE %s
                        """.formatted(condition))
                .param("hash", hash == null ? "" : hash)
                .param("id", sessionId)
                .param("memberId", memberId)
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> new Found(result.getLong(1), result.getTimestamp(2)
                        .toInstant(),
                        result.getTimestamp(3)
                                .toInstant(),
                        result.getLong(4), result.getString(5), result.getString(6),
                        MemberStatus.valueOf(result.getString(7)), result.getBoolean(8)))
                .optional();
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Found session = found.get();
        Instant maxExpiresAt = session.createdAt()
                .plus(maxLifetime);
        Instant expiresAt = earlier(session.lastActivityAt()
                .plus(idleTimeout), maxExpiresAt);
        if (session.status() != MemberStatus.ACTIVE || !expiresAt.isAfter(now)) {
            deleteById(session.sessionId());
            return Optional.empty();
        }
        return Optional.of(new MemberPrincipal(session.memberId(), session.nickname(),
                Locale.forLanguageTag(session.locale()), session.sessionId(), expiresAt, maxExpiresAt,
                session.keepLogin()));
    }

    /**
     * 활동이 있었다고 적는다.
     *
     * @return 만료 시각을 새로 맞춘 회원(최대 유지 시간은 넘지 않는다)
     */
    public MemberPrincipal touch(MemberPrincipal principal) {
        Instant now = clock.instant();
        jdbcClient.sql("UPDATE kasl.member_session SET last_activity_at = :now WHERE id = :id")
                .param("id", principal.sessionId())
                .param("now", Timestamp.from(now))
                .update();
        return new MemberPrincipal(principal.id(), principal.nickname(), principal.locale(), principal.sessionId(),
                earlier(now.plus(idleTimeout), principal.maxExpiresAt()), principal.maxExpiresAt(), principal
                        .keepLogin());
    }

    /**
     * 막 연 세션의 회원. 비활동 만료와 최대 유지 시간은 지금부터 잰다.
     */
    public MemberPrincipal started(long memberId, String nickname, String locale, long sessionId,
            boolean keepLogin) {
        Instant now = clock.instant();
        Instant maxExpiresAt = now.plus(maxLifetime);
        return new MemberPrincipal(memberId, nickname, Locale.forLanguageTag(locale), sessionId, earlier(now.plus(
                idleTimeout), maxExpiresAt), maxExpiresAt, keepLogin);
    }

    private static Instant earlier(Instant left, Instant right) {
        return left.isBefore(right) ? left : right;
    }

    /**
     * 이 브라우저의 세션을 끝내고 쿠키를 지운다.
     */
    public void end(HttpServletRequest request, HttpServletResponse response) {
        String token = cookieValue(request);
        if (token != null) {
            deleteByToken(token);
        }
        writeCookie(response, "", true);
    }

    /**
     * 본인 확인(지금 비밀번호 확인)의 해시를 비교하기 전에 이 세션의 시도 하나를 예약한다. 한 문장의 조건부 UPDATE라 같은 세션의 동시 요청이 행 잠금으로 줄을 선다: 한 세션에서 비교하는 해시는
     * 맞히기 전까지 많아야 {@value #SELF_CHECK_LIMIT}개다. 로그인 잠금({@code kasl.member}의 횟수와 잠금 시각)은 보지도 고치지도 않는다. 맞히면
     * {@link #clearSelfChecks}로 되돌리고, 한도 번째 시도가 틀리면 부른 쪽이 {@link #endOne}으로 세션을 끝낸다.
     *
     * @return 예약한 시도의 차례(1부터). 한도를 다 썼거나 그사이 끝난 세션이면 비어 있다
     */
    public OptionalInt reserveSelfCheck(long sessionId, long memberId) {
        return jdbcClient.sql("""
                UPDATE kasl.member_session
                   SET self_check_attempts = self_check_attempts + 1
                 WHERE id = :id AND member_id = :memberId AND self_check_attempts < :allowed
                RETURNING self_check_attempts
                """)
                .param("id", sessionId)
                .param("memberId", memberId)
                .param("allowed", SELF_CHECK_LIMIT)
                .query(Integer.class)
                .optional()
                .map(OptionalInt::of)
                .orElse(OptionalInt.empty());
    }

    /**
     * 지금 비밀번호가 맞았으니 이 세션에서 센 본인 확인 시도를 지운다.
     */
    public void clearSelfChecks(long sessionId) {
        jdbcClient.sql(
                "UPDATE kasl.member_session SET self_check_attempts = 0 WHERE id = :id AND self_check_attempts > 0")
                .param("id", sessionId)
                .update();
    }

    /**
     * 세션 하나를 끝낸다(본인 확인 한도). 그 회원의 다른 세션은 그대로 둔다. 쿠키는 지우지 않는다(행이 없는 쿠키는 어느 세션도 아니다). 그 세션에 묶인 로그인 유지는 부른 쪽이
     * {@link MemberKeepLogins#revokeOfSession}으로 끊는다.
     *
     * @return 끝냈으면 참, 이미 끝난 세션이면 거짓
     */
    public boolean endOne(long sessionId, long memberId) {
        return jdbcClient.sql("DELETE FROM kasl.member_session WHERE id = :id AND member_id = :memberId")
                .param("id", sessionId)
                .param("memberId", memberId)
                .update() == 1;
    }

    /**
     * 그 회원의 세션을 모두 끝낸다(재설정, 비밀번호 변경, 이메일 변경, 정지, 다시 적용). <b>로그인 유지도 모두 끊는다</b>: 남길 세션이 있어도(비밀번호 변경) 그 기기의 로그인 유지는 끊긴다.
     *
     * @param exceptSessionId
     *            남길 세션. 없으면 {@code null}
     * @return 끝낸 세션 수
     */
    public int endAll(long memberId, @Nullable Long exceptSessionId) {
        jdbcClient.sql("DELETE FROM kasl.member_keep_login WHERE member_id = :memberId")
                .param("memberId", memberId)
                .update();
        if (exceptSessionId == null) {
            return jdbcClient.sql("DELETE FROM kasl.member_session WHERE member_id = :memberId")
                    .param("memberId", memberId)
                    .update();
        }
        return jdbcClient.sql("DELETE FROM kasl.member_session WHERE member_id = :memberId AND id <> :except")
                .param("memberId", memberId)
                .param("except", exceptSessionId)
                .update();
    }

    /**
     * 비활동 만료나 최대 유지 시간이 지난 세션을 지운다. 예약 작업이 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeExpired() {
        Instant now = clock.instant();
        return jdbcClient
                .sql("DELETE FROM kasl.member_session WHERE last_activity_at <= :idleBefore OR created_at <= :maxBefore")
                .param("idleBefore", Timestamp.from(now.minus(idleTimeout)))
                .param("maxBefore", Timestamp.from(now.minus(maxLifetime)))
                .update();
    }

    private void deleteByToken(String token) {
        jdbcClient.sql("DELETE FROM kasl.member_session WHERE token_hash = :hash")
                .param("hash", MemberTokens.hash(token))
                .update();
    }

    private void deleteById(long sessionId) {
        jdbcClient.sql("DELETE FROM kasl.member_session WHERE id = :id")
                .param("id", sessionId)
                .update();
    }

    private @Nullable String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String name = cookieName();
        for (Cookie cookie : cookies) {
            String value = cookie.getValue();
            if (name.equals(cookie.getName()) && value != null && !value.isBlank() && value.length() <= 100) {
                return value;
            }
        }
        return null;
    }

    private void writeCookie(HttpServletResponse response, String value, boolean expire) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(cookieName(), value)
                .path("/")
                .httpOnly(true)
                .secure(secureCookies)
                .sameSite("Lax");
        if (expire) {
            builder.maxAge(Duration.ZERO);
        }
        response.addHeader(HttpHeaders.SET_COOKIE, builder.build()
                .toString());
    }

    private record Found(long sessionId, Instant lastActivityAt, Instant createdAt, long memberId, String nickname,
            String locale, MemberStatus status, boolean keepLogin) {
    }
}
