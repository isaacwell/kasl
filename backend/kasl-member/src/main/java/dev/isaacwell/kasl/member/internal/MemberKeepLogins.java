package dev.isaacwell.kasl.member.internal;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 로그인 유지 ({@code kasl.member_keep_login}).
 *
 * <p>
 * 기기 하나에 <b>시리즈</b> 하나다. 쿠키({@code __Host-KASL-MEMBER-KEEP}, 개발 환경은 {@code KASL-MEMBER-KEEP})의 값은 "시리즈.토큰"이고 DB에는 둘의
 * SHA-256만 둔다. 회원 세션이 없는 요청에 이 쿠키가 오면 토큰을 <b>바꾸고</b> 보통의 회원 세션을 새로 연다(그 세션도 최대 유지 시간이 있다).
 *
 * <ul>
 * <li>지금 토큰이면 새 토큰으로 바꾼다. 앞 토큰은 {@link #GRACE} 동안만 받는다: 한 화면이 동시에 보낸 요청 가운데 늦게 온 것이다. 그 요청은 새 세션을 열지 않고 방금 연 세션으로 처리한다.
 * <li>그보다 오래된 토큰이 오면 <b>훔친 토큰</b>으로 본다: 시리즈와 그 시리즈로 연 세션을 지운다(진짜 기기와 훔친 쪽 모두 끊긴다).
 * <li>기한은 만든 때부터 정한 기간(기본 30일)이고 쓸 때 늘리지 않는다.
 * </ul>
 *
 * <p>
 * 비밀번호 재설정·변경, 이메일 변경, 정지 때는 {@link MemberSessions#endAll}이 그 회원의 시리즈를 모두 지운다. 탈퇴는 회원 행과 함께 지워진다.
 */
public class MemberKeepLogins {

    /** 운영 환경의 쿠키 이름. */
    public static final String SECURE_COOKIE = "__Host-KASL-MEMBER-KEEP";

    /** 개발 환경(http://localhost)의 쿠키 이름. */
    public static final String PLAIN_COOKIE = "KASL-MEMBER-KEEP";

    /** 바꾼 뒤에도 앞 토큰을 받는 시간: 한 화면이 동시에 보낸 요청을 훔친 토큰으로 잘못 보지 않게. */
    public static final Duration GRACE = Duration.ofSeconds(30);

    private static final int MAX_COOKIE_LENGTH = 200;

    private final JdbcClient jdbcClient;

    private final MemberTokens tokens;

    private final Clock clock;

    private final boolean enabled;

    private final Duration validity;

    private final boolean secureCookies;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param tokens
     *            무작위 값과 해시
     * @param clock
     *            현재 시각의 출처
     * @param enabled
     *            사이트가 로그인 유지를 제공하는지 ({@code kasl.member.keep-login.enabled})
     * @param validity
     *            로그인 유지의 기간
     * @param secureCookies
     *            쿠키에 {@code __Host-} 접두어와 {@code Secure}를 붙일지
     */
    public MemberKeepLogins(JdbcClient jdbcClient, MemberTokens tokens, Clock clock, boolean enabled,
            Duration validity, boolean secureCookies) {
        this.jdbcClient = jdbcClient;
        this.tokens = tokens;
        this.clock = clock;
        this.enabled = enabled;
        this.validity = validity;
        this.secureCookies = secureCookies;
    }

    /**
     * 사이트가 로그인 유지를 제공하는지. 끈 사이트는 새로 만들지 않고, 남은 쿠키로 세션을 열지 않는다.
     */
    public boolean enabled() {
        return enabled;
    }

    /**
     * 쿠키 이름.
     */
    public String cookieName() {
        return secureCookies ? SECURE_COOKIE : PLAIN_COOKIE;
    }

    /**
     * 이 요청에 로그인 유지 쿠키가 있는지(값은 보지 않는다).
     */
    public boolean present(HttpServletRequest request) {
        return cookieValue(request) != null;
    }

    /**
     * 새 시리즈를 만들고 쿠키를 내려 준다.
     *
     * @param sessionId
     *            함께 연 회원 세션
     * @param userAgent
     *            요청의 User-Agent. 브라우저와 운영체제의 이름만 골라 둔다
     * @return 만든 시리즈의 id
     */
    public long issue(long memberId, long sessionId, @Nullable String userAgent, HttpServletResponse response) {
        String series = tokens.newToken();
        String token = tokens.newToken();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(validity);
        long id = jdbcClient.sql("""
                INSERT INTO kasl.member_keep_login (member_id, series_hash, token_hash, session_id, device_label,
                                                    created_at, last_used_at, expires_at)
                VALUES (:memberId, :series, :token, :sessionId, :label, :now, :now, :expiresAt)
                RETURNING id
                """)
                .param("memberId", memberId)
                .param("series", MemberTokens.hash(series))
                .param("token", MemberTokens.hash(token))
                .param("sessionId", sessionId)
                .param("label", deviceLabel(userAgent))
                .param("now", Timestamp.from(now))
                .param("expiresAt", Timestamp.from(expiresAt))
                .query(Long.class)
                .single();
        writeCookie(response, series + "." + token, Duration.between(now, expiresAt));
        return id;
    }

    /**
     * 쿠키의 토큰을 쓴다. 부른 쪽의 트랜잭션 안에서 부른다: 회원 행과 시리즈의 행을 차례로 잠가 동시 요청을 하나씩 처리한다.
     *
     * <p>
     * 쓸 수 없는 쿠키(없는 시리즈, 기한이 지난 시리즈, 훔친 토큰)는 응답에서 지운다.
     */
    public Use use(HttpServletRequest request, HttpServletResponse response) {
        String value = cookieValue(request);
        int dot = value == null ? -1 : value.indexOf('.');
        if (value == null || dot <= 0 || dot == value.length() - 1) {
            clearCookie(response);
            return Use.none();
        }
        String series = value.substring(0, dot);
        String token = value.substring(dot + 1);
        lockMemberOf(series);
        Optional<Row> found = jdbcClient.sql("""
                SELECT id, member_id, token_hash, previous_token_hash, rotated_at, session_id, expires_at
                  FROM kasl.member_keep_login
                 WHERE series_hash = :series
                   FOR UPDATE
                """)
                .param("series", MemberTokens.hash(series))
                .query(MemberKeepLogins::row)
                .optional();
        if (found.isEmpty()) {
            clearCookie(response);
            return Use.none();
        }
        Row row = found.get();
        Instant now = clock.instant();
        if (!row.expiresAt()
                .isAfter(now)) {
            delete(row.id());
            clearCookie(response);
            return Use.none();
        }
        String presented = MemberTokens.hash(token);
        if (same(presented, row.tokenHash())) {
            String next = tokens.newToken();
            jdbcClient.sql("""
                    UPDATE kasl.member_keep_login
                       SET token_hash = :next, previous_token_hash = token_hash, rotated_at = :now, last_used_at = :now
                     WHERE id = :id
                    """)
                    .param("next", MemberTokens.hash(next))
                    .param("now", Timestamp.from(now))
                    .param("id", row.id())
                    .update();
            writeCookie(response, series + "." + next, Duration.between(now, row.expiresAt()));
            return new Use(UseOutcome.ROTATED, row.id(), row.memberId(), null);
        }
        Instant rotatedAt = row.rotatedAt();
        if (row.previousTokenHash() != null && same(presented, row.previousTokenHash()) && rotatedAt != null
                && rotatedAt.plus(GRACE)
                        .isAfter(now)) {
            return new Use(UseOutcome.CONCURRENT, row.id(), row.memberId(), row.sessionId());
        }
        // 이미 바뀐 토큰이 다시 왔다: 이 시리즈의 토큰을 누군가 복사해 썼다. 시리즈와 그 세션을 모두 끊는다.
        deleteWithSession(row.id(), row.memberId());
        clearCookie(response);
        return new Use(UseOutcome.REUSED, row.id(), row.memberId(), null);
    }

    /**
     * 시리즈의 회원 행을 먼저 잠근다. 2단계 로그인 켜기, 비밀번호 변경과 정지는 회원 행을 잠근 뒤 로그인 유지를 지우므로, 여기서 로그인 유지부터 잠그면 서로 기다리다 한쪽이 실패한다. 그 일이 먼저
     * 끝났으면 이어서 읽을 시리즈가 없다.
     */
    private void lockMemberOf(String series) {
        jdbcClient.sql("""
                SELECT id FROM kasl.member
                 WHERE id = (SELECT member_id FROM kasl.member_keep_login WHERE series_hash = :series)
                   FOR NO KEY UPDATE
                """)
                .param("series", MemberTokens.hash(series))
                .query(Long.class)
                .optional();
    }

    /**
     * 시리즈로 연 세션을 적는다.
     */
    public void link(long id, long sessionId) {
        jdbcClient.sql("UPDATE kasl.member_keep_login SET session_id = :sessionId WHERE id = :id")
                .param("sessionId", sessionId)
                .param("id", id)
                .update();
    }

    /**
     * 이 브라우저의 시리즈. 쿠키가 없거나 시리즈가 없으면 비어 있다. 토큰은 보지 않는다: "이 기기" 표시와 이 브라우저의 시리즈를 끊는 데만 쓴다(끊는 쪽은 쿠키를 가진 사람에게 해가 없다).
     */
    public Optional<Here> here(HttpServletRequest request) {
        String value = cookieValue(request);
        int dot = value == null ? -1 : value.indexOf('.');
        if (value == null || dot <= 0) {
            return Optional.empty();
        }
        return jdbcClient.sql("SELECT id, member_id FROM kasl.member_keep_login WHERE series_hash = :series")
                .param("series", MemberTokens.hash(value.substring(0, dot)))
                .query((result, rowNumber) -> new Here(result.getLong(1), result.getLong(2)))
                .optional();
    }

    /**
     * 그 회원의 기기 목록(최근에 쓴 순서). 기한이 지난 것은 뺀다.
     */
    public List<Device> list(long memberId) {
        return jdbcClient.sql("""
                SELECT id, device_label, created_at, last_used_at, expires_at
                  FROM kasl.member_keep_login
                 WHERE member_id = :memberId AND expires_at > :now
                 ORDER BY last_used_at DESC, id DESC
                """)
                .param("memberId", memberId)
                .param("now", Timestamp.from(clock.instant()))
                .query((result, rowNumber) -> new Device(result.getLong(1), result.getString(2), result.getTimestamp(3)
                        .toInstant(),
                        result.getTimestamp(4)
                                .toInstant(),
                        result.getTimestamp(5)
                                .toInstant()))
                .list();
    }

    /**
     * 그 회원의 시리즈 하나를 끊는다. 그 시리즈로 연 세션도 끝낸다(남길 세션은 빼고).
     *
     * @param keepSessionId
     *            끝내지 않을 세션(지금 요청의 세션). 없으면 {@code null}
     * @return 끊었으면 참, 그 회원의 시리즈가 아니면 거짓
     */
    public boolean revoke(long memberId, long id, @Nullable Long keepSessionId) {
        Optional<Long> sessionId = jdbcClient.sql("""
                DELETE FROM kasl.member_keep_login WHERE id = :id AND member_id = :memberId
                RETURNING coalesce(session_id, -1)
                """)
                .param("id", id)
                .param("memberId", memberId)
                .query(Long.class)
                .optional();
        if (sessionId.isEmpty()) {
            return false;
        }
        long session = sessionId.get();
        if (session > 0 && (keepSessionId == null || session != keepSessionId)) {
            deleteSession(session, memberId);
        }
        return true;
    }

    /**
     * 그 세션에 묶인 시리즈를 끊는다(본인 확인 한도로 세션을 끝낼 때): 남기면 다음 요청에서 새 세션이 열려 한도가 다시 생긴다. 세션은 부른 쪽이 끝낸다. 다른 기기의 시리즈는 그대로 둔다.
     *
     * @return 끊은 시리즈의 id
     */
    public List<Long> revokeOfSession(long memberId, long sessionId) {
        return jdbcClient.sql("""
                DELETE FROM kasl.member_keep_login WHERE session_id = :sessionId AND member_id = :memberId RETURNING id
                """)
                .param("sessionId", sessionId)
                .param("memberId", memberId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /**
     * 그 회원의 시리즈를 모두 끊고 그 시리즈로 연 세션도 끝낸다(남길 세션은 빼고).
     *
     * @return 끊은 시리즈 수
     */
    public int revokeAll(long memberId, @Nullable Long keepSessionId) {
        List<Long> sessionIds = jdbcClient.sql("""
                DELETE FROM kasl.member_keep_login WHERE member_id = :memberId RETURNING coalesce(session_id, -1)
                """)
                .param("memberId", memberId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
        for (long session : sessionIds) {
            if (session > 0 && (keepSessionId == null || session != keepSessionId)) {
                deleteSession(session, memberId);
            }
        }
        return sessionIds.size();
    }

    /**
     * 기한이 지난 시리즈를 지운다. 예약 작업이 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeExpired() {
        return jdbcClient.sql("DELETE FROM kasl.member_keep_login WHERE expires_at <= :now")
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    /**
     * 로그인 유지를 끈 사이트에 남은 시리즈를 모두 지운다. 켠 사이트에서는 아무것도 하지 않는다. 예약 작업이 부른다.
     *
     * <p>
     * 그 시리즈로 연 세션은 남긴다: 보통의 세션이라 최대 유지 시간(24시간) 안에 끝난다. 쿠키는 끈 뒤에 오는 요청에서 지운다.
     *
     * @return 지운 행 수
     */
    public int purgeDisabled() {
        if (enabled) {
            return 0;
        }
        return jdbcClient.sql("DELETE FROM kasl.member_keep_login")
                .update();
    }

    /**
     * 이 브라우저의 로그인 유지 쿠키를 지운다.
     */
    public void clearCookie(HttpServletResponse response) {
        writeCookie(response, "", Duration.ZERO);
    }

    /**
     * User-Agent에서 브라우저와 운영체제의 이름만 고른다. 모르는 값이면 {@code null}. 원문은 두지 않는다(기기를 가려내는 지문이 되지 않게).
     */
    static @Nullable String deviceLabel(@Nullable String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return null;
        }
        String agent = userAgent.length() > 1000 ? userAgent.substring(0, 1000) : userAgent;
        String browser = browser(agent);
        String os = os(agent);
        if (browser == null && os == null) {
            return null;
        }
        if (browser == null) {
            return os;
        }
        return os == null ? browser : browser + " · " + os;
    }

    private static @Nullable String browser(String agent) {
        if (agent.contains("Edg/") || agent.contains("EdgA/") || agent.contains("EdgiOS/")) {
            return "Edge";
        }
        if (agent.contains("Whale/")) {
            return "Whale";
        }
        if (agent.contains("SamsungBrowser/")) {
            return "Samsung Internet";
        }
        if (agent.contains("OPR/") || agent.contains("Opera")) {
            return "Opera";
        }
        if (agent.contains("Firefox/") || agent.contains("FxiOS/")) {
            return "Firefox";
        }
        if (agent.contains("Chrome/") || agent.contains("CriOS/") || agent.contains("Chromium/")) {
            return "Chrome";
        }
        if (agent.contains("Safari/") && agent.contains("Version/")) {
            return "Safari";
        }
        return null;
    }

    private static @Nullable String os(String agent) {
        String lower = agent.toLowerCase(Locale.ROOT);
        if (lower.contains("iphone") || lower.contains("ipad") || lower.contains("ipod")) {
            return "iOS";
        }
        if (lower.contains("android")) {
            return "Android";
        }
        if (lower.contains("windows")) {
            return "Windows";
        }
        if (lower.contains("cros")) {
            return "ChromeOS";
        }
        if (lower.contains("mac os x") || lower.contains("macintosh")) {
            return "macOS";
        }
        if (lower.contains("linux")) {
            return "Linux";
        }
        return null;
    }

    private void delete(long id) {
        jdbcClient.sql("DELETE FROM kasl.member_keep_login WHERE id = :id")
                .param("id", id)
                .update();
    }

    private void deleteWithSession(long id, long memberId) {
        long sessionId = jdbcClient
                .sql("DELETE FROM kasl.member_keep_login WHERE id = :id RETURNING coalesce(session_id, -1)")
                .param("id", id)
                .query(Long.class)
                .optional()
                .orElse(-1L);
        if (sessionId > 0) {
            deleteSession(sessionId, memberId);
        }
    }

    private void deleteSession(long sessionId, long memberId) {
        jdbcClient.sql("DELETE FROM kasl.member_session WHERE id = :id AND member_id = :memberId")
                .param("id", sessionId)
                .param("memberId", memberId)
                .update();
    }

    private static boolean same(String left, String right) {
        return MessageDigest.isEqual(left.getBytes(StandardCharsets.UTF_8), right.getBytes(StandardCharsets.UTF_8));
    }

    private @Nullable String cookieValue(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String name = cookieName();
        for (Cookie cookie : cookies) {
            String value = cookie.getValue();
            if (name.equals(cookie.getName()) && value != null && !value.isBlank()
                    && value.length() <= MAX_COOKIE_LENGTH) {
                return value;
            }
        }
        return null;
    }

    private void writeCookie(HttpServletResponse response, String value, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(cookieName(), value)
                .path("/")
                .httpOnly(true)
                .secure(secureCookies)
                .sameSite("Lax")
                .maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private static Row row(ResultSet result, int rowNumber) throws SQLException {
        long sessionId = result.getLong(6);
        Long session = result.wasNull() ? null : sessionId;
        Timestamp rotatedAt = result.getTimestamp(5);
        return new Row(result.getLong(1), result.getLong(2), String.valueOf(result.getString(3)), result.getString(4),
                rotatedAt == null ? null : rotatedAt.toInstant(), session, result.getTimestamp(7)
                        .toInstant());
    }

    private record Row(long id, long memberId, String tokenHash, @Nullable String previousTokenHash,
            @Nullable Instant rotatedAt, @Nullable Long sessionId, Instant expiresAt) {
    }

    /**
     * 쿠키의 토큰을 쓴 결과.
     */
    public enum UseOutcome {

        /** 쓸 수 있는 쿠키가 아니다(없음, 기한 지남). */
        NONE,

        /** 지금 토큰이었다: 새 토큰으로 바꿨다. 부른 쪽이 새 세션을 연다. */
        ROTATED,

        /** 방금 바꾼 앞 토큰이었다(동시 요청): 방금 연 세션으로 처리한다. */
        CONCURRENT,

        /** 이미 바뀐 토큰이 다시 왔다(훔친 토큰): 시리즈와 그 세션을 끊었다. */
        REUSED
    }

    /**
     * 쿠키의 토큰을 쓴 결과.
     *
     * @param outcome
     *            결과
     * @param id
     *            시리즈의 id. {@code NONE}이면 0
     * @param memberId
     *            회원 id. {@code NONE}이면 0
     * @param sessionId
     *            {@code CONCURRENT}일 때 방금 연 세션. 그 밖에는 {@code null}
     */
    public record Use(UseOutcome outcome, long id, long memberId, @Nullable Long sessionId) {

        static Use none() {
            return new Use(UseOutcome.NONE, 0, 0, null);
        }
    }

    /**
     * 이 브라우저의 시리즈.
     *
     * @param id
     *            시리즈의 id
     * @param memberId
     *            회원 id
     */
    public record Here(long id, long memberId) {
    }

    /**
     * 기기 하나.
     *
     * @param id
     *            시리즈의 id
     * @param label
     *            브라우저·운영체제의 이름. 모르면 {@code null}
     * @param createdAt
     *            로그인 유지를 켠 시각
     * @param lastUsedAt
     *            마지막으로 쓴 시각
     * @param expiresAt
     *            끝나는 시각
     */
    public record Device(long id, @Nullable String label, Instant createdAt, Instant lastUsedAt, Instant expiresAt) {
    }
}
