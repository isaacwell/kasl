package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 점검 중 확인 링크 ({@code docs/environment/roles/maintenance.md}).
 *
 * <ul>
 * <li><b>발급</b>({@link #issue}): 서버 명령 {@code issue-preview-link}가 부른다. 점검 중일 때만 만든다. 토큰은 32바이트 난수이고 DB에는 SHA-256만 둔다.
 * 링크는 {@code <사이트 주소>/maintenance-preview#<토큰>}이다(토큰이 서버 로그·Referer에 남지 않게 {@code #} 뒤에 둔다). 기한은 기본 2시간, 상한 24시간.
 * <li><b>교환</b>({@link #exchange}): 링크의 화면이 토큰을 본문으로 보내면, 지금 회차의 쓸 수 있는 링크일 때 서명한 쿠키 값을 만든다. 쿠키의 기한은 링크의 기한과 같다.
 * <li><b>검증</b>({@link #verify}): 쿠키 값은 {@code <링크 id>.<기한(초)>.<HMAC-SHA256>}이다. 키는 점검 회차마다 새로 만든 32바이트이고 DB에만 있다. 회차가
 * 바뀌거나 점검이 끝나면 키가 지워져 모든 쿠키가 무효가 된다. 검증은 요청마다 하므로 키를 잠깐({@value #KEY_CACHE_SECONDS}초) 기억한다.
 * <li><b>무효화</b>({@link #closeRoundsOtherThan}, {@link #revokeCurrentRound}): 회차의 행을 지우고 감사 로그에 남긴다.
 * </ul>
 */
public class PreviewLinks {

    /** 기한의 기본값. */
    public static final Duration DEFAULT_VALIDITY = Duration.ofHours(2);

    /** 기한의 상한. */
    public static final Duration MAX_VALIDITY = Duration.ofHours(24);

    /** 확인 링크 화면의 경로. */
    public static final String PAGE_PATH = "/maintenance-preview";

    /** 토큰을 쿠키로 바꾸는 API. */
    public static final String API_PATH = "/api/public/maintenance-preview";

    /** 운영자가 붙이는 표시의 최대 길이. */
    public static final int MAX_LABEL_LENGTH = 40;

    static final String TARGET_TYPE = "maintenance-preview";

    private static final int KEY_CACHE_SECONDS = 30;

    private static final String MAC = "HmacSHA256";

    private final JdbcClient jdbc;

    private final TransactionTemplate transaction;

    private final AuditLog auditLog;

    private final MaintenanceState state;

    private final String baseUrl;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    private final AtomicReference<@Nullable CachedKey> cachedKey = new AtomicReference<>();

    private record CachedKey(String round, @Nullable String key, Instant loadedAt) {
    }

    /**
     * 발급한 링크.
     *
     * @param url
     *            받은 사람에게 줄 주소(토큰 포함). 표준 출력으로만 낸다
     * @param expiresAt
     *            기한
     */
    public record IssuedLink(String url, Instant expiresAt) {
    }

    /**
     * 교환으로 만든 쿠키.
     *
     * @param value
     *            쿠키 값
     * @param expiresAt
     *            쿠키의 기한(링크의 기한)
     */
    public record PreviewCookie(String value, Instant expiresAt) {
    }

    /**
     * 점검 중이 아니라서 발급할 수 없다.
     */
    public static final class NotInMaintenanceException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        NotInMaintenanceException() {
            super("점검 중이 아닙니다");
        }
    }

    /**
     * @param jdbc
     *            DB
     * @param transaction
     *            트랜잭션
     * @param auditLog
     *            감사 로그
     * @param state
     *            점검 상태
     * @param baseUrl
     *            사이트 주소({@code kasl.site.base-url})
     * @param clock
     *            시각의 출처
     */
    public PreviewLinks(JdbcClient jdbc, TransactionTemplate transaction, AuditLog auditLog, MaintenanceState state,
            String baseUrl, Clock clock) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.auditLog = auditLog;
        this.state = state;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.clock = clock;
    }

    /**
     * 확인 링크를 발급한다. 지난 회차의 링크는 먼저 무효로 한다.
     *
     * @param reason
     *            사유(감사 로그)
     * @param label
     *            받는 사람을 가리키는 운영자의 표시(개인정보를 넣지 않는다). 없으면 {@code null}
     * @param validFor
     *            기한. 0보다 크고 {@link #MAX_VALIDITY} 이하
     * @throws NotInMaintenanceException
     *             점검 중이 아니거나 표시 파일을 읽을 수 없을 때
     */
    public IssuedLink issue(String reason, @Nullable String label, Duration validFor) {
        if (validFor.isNegative() || validFor.isZero() || validFor.compareTo(MAX_VALIDITY) > 0) {
            throw new IllegalArgumentException("기한은 0보다 크고 24시간 이하여야 합니다");
        }
        if (label != null && label.length() > MAX_LABEL_LENGTH) {
            throw new IllegalArgumentException("표시는 " + MAX_LABEL_LENGTH + "자 이하여야 합니다");
        }
        Optional<String> round = state.currentRound();
        if (round.isEmpty() || round.get()
                .equals(MaintenanceState.UNREADABLE_ROUND)) {
            throw new NotInMaintenanceException();
        }
        closeRoundsOtherThan(round);
        byte[] tokenBytes = new byte[32];
        random.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(tokenBytes);
        Instant now = clock.instant();
        Instant expiresAt = now.plus(validFor);
        byte[] key = new byte[32];
        random.nextBytes(key);
        transaction.executeWithoutResult(status -> {
            jdbc.sql("""
                    INSERT INTO kasl.maintenance_preview_round (round, signing_key, created_at)
                    VALUES (:round, :key, :now)
                    ON CONFLICT (round) DO NOTHING
                    """)
                    .param("round", round.get())
                    .param("key", key)
                    .param("now", Timestamp.from(now))
                    .update();
            long id = jdbc.sql("""
                    INSERT INTO kasl.maintenance_preview_link (round, token_hash, label, expires_at, created_at)
                    VALUES (:round, :hash, :label, :expiresAt, :now)
                    RETURNING id
                    """)
                    .param("round", round.get())
                    .param("hash", sha256(token))
                    .param("label", label)
                    .param("expiresAt", Timestamp.from(expiresAt))
                    .param("now", Timestamp.from(now))
                    .query(Long.class)
                    .single();
            auditLog.record(AuditEntry.builder(MaintenanceAuditAction.PREVIEW_ISSUE)
                    .target(TARGET_TYPE, id, label)
                    .detail("expiresAt", expiresAt.toString())
                    .detail("label", label)
                    .detail("reason", reason)
                    .build());
        });
        return new IssuedLink(baseUrl + PAGE_PATH + "#" + token, expiresAt);
    }

    /**
     * 링크의 토큰을 쿠키 값으로 바꾼다. 처음 쓴 링크면 감사 로그에 남긴다.
     *
     * @return 쓸 수 없는 링크(없음, 기한 지남, 점검이 끝남, 다른 회차)면 빈 값
     */
    public Optional<PreviewCookie> exchange(String token) {
        Optional<String> round = state.currentRound();
        if (round.isEmpty() || token.isEmpty() || token.length() > 100) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        return transaction.execute(status -> {
            Optional<LinkRow> link = jdbc.sql("""
                    SELECT l.id, l.label, l.expires_at, l.first_used_at, r.signing_key
                    FROM kasl.maintenance_preview_link l
                    JOIN kasl.maintenance_preview_round r ON r.round = l.round
                    WHERE l.token_hash = :hash AND l.round = :round
                    """)
                    .param("hash", sha256(token))
                    .param("round", round.get())
                    .query((rs, rowNum) -> new LinkRow(rs.getLong("id"), rs.getString("label"),
                            rs.getTimestamp("expires_at")
                                    .toInstant(),
                            rs.getTimestamp("first_used_at") != null, encode(rs.getBytes("signing_key"))))
                    .optional();
            if (link.isEmpty() || !now.isBefore(link.get()
                    .expiresAt())) {
                return Optional.<PreviewCookie>empty();
            }
            LinkRow row = link.get();
            if (!row.used()) {
                int updated = jdbc.sql("""
                        UPDATE kasl.maintenance_preview_link SET first_used_at = :now
                        WHERE id = :id AND first_used_at IS NULL
                        """)
                        .param("now", Timestamp.from(now))
                        .param("id", row.id())
                        .update();
                if (updated == 1) {
                    auditLog.record(AuditEntry.builder(MaintenanceAuditAction.PREVIEW_USE)
                            .target(TARGET_TYPE, row.id(), row.label())
                            .detail("label", row.label())
                            .build());
                }
            }
            long expiresEpoch = row.expiresAt()
                    .getEpochSecond();
            String payload = row.id() + "." + expiresEpoch;
            String value = payload + "." + sign(row.key(), round.get(), payload);
            return Optional.of(new PreviewCookie(value, Instant.ofEpochSecond(expiresEpoch)));
        });
    }

    private record LinkRow(long id, @Nullable String label, Instant expiresAt, boolean used, String key) {
    }

    /**
     * 쿠키 값이 지금 회차에서 서명한 것이고 기한 안인지 본다.
     *
     * @param value
     *            쿠키 값
     * @param round
     *            지금 회차({@link MaintenanceState#currentRound()})
     */
    public boolean verify(String value, String round) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 3 || round.equals(MaintenanceState.UNREADABLE_ROUND)) {
            return false;
        }
        long linkId;
        long expires;
        try {
            linkId = Long.parseLong(parts[0]);
            expires = Long.parseLong(parts[1]);
        } catch (NumberFormatException e) {
            return false;
        }
        if (linkId <= 0 || clock.instant()
                .getEpochSecond() >= expires) {
            return false;
        }
        String key = keyOf(round);
        if (key == null) {
            return false;
        }
        String expected = sign(key, round, parts[0] + "." + parts[1]);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII),
                parts[2].getBytes(StandardCharsets.US_ASCII));
    }

    /**
     * 주어진 회차가 아닌 회차를 모두 지우고(그 회차의 링크와 쿠키가 무효가 된다) 회차마다 감사 로그에 남긴다. 점검이 끝났으면 {@code current}가 비어 모든 회차를 지운다.
     *
     * @return 지운 회차의 수
     */
    public int closeRoundsOtherThan(Optional<String> current) {
        String keep = current.orElse(null);
        Integer closed = transaction.execute(status -> {
            List<ClosedRound> rounds = jdbc.sql("""
                    DELETE FROM kasl.maintenance_preview_round r
                    WHERE (CAST(:keep AS text) IS NULL OR r.round <> :keep)
                    RETURNING r.round,
                        (SELECT count(*) FROM kasl.maintenance_preview_link l WHERE l.round = r.round) AS links
                    """)
                    .param("keep", keep)
                    .query((rs, rowNum) -> new ClosedRound(rs.getLong("links")))
                    .list();
            for (ClosedRound round : rounds) {
                auditLog.record(AuditEntry.builder(MaintenanceAuditAction.PREVIEW_INVALIDATE)
                        .target(TARGET_TYPE, null)
                        .detail("cause", keep == null ? "maintenance-off" : "new-round")
                        .detail("links", round.links())
                        .build());
            }
            return rounds.size();
        });
        cachedKey.set(null);
        return closed == null ? 0 : closed;
    }

    /**
     * 지금 회차의 링크와 쿠키를 모두 무효로 한다(서버 명령 {@code revoke-preview-links}). 같은 점검 중에 다시 발급하면 새 키로 만든다.
     *
     * @return 무효로 한 링크의 수. 지금 회차에 링크가 없으면 0
     */
    public long revokeCurrentRound(String reason) {
        Optional<String> round = state.currentRound();
        if (round.isEmpty()) {
            return 0;
        }
        Long revoked = transaction.execute(status -> {
            List<ClosedRound> rounds = jdbc.sql("""
                    DELETE FROM kasl.maintenance_preview_round r
                    WHERE r.round = :round
                    RETURNING (SELECT count(*) FROM kasl.maintenance_preview_link l WHERE l.round = r.round) AS links
                    """)
                    .param("round", round.get())
                    .query((rs, rowNum) -> new ClosedRound(rs.getLong("links")))
                    .list();
            long links = 0;
            for (ClosedRound closed : rounds) {
                links += closed.links();
                auditLog.record(AuditEntry.builder(MaintenanceAuditAction.PREVIEW_INVALIDATE)
                        .target(TARGET_TYPE, null)
                        .detail("cause", "revoked")
                        .detail("links", closed.links())
                        .detail("reason", reason)
                        .build());
            }
            return links;
        });
        cachedKey.set(null);
        return revoked == null ? 0 : revoked;
    }

    private record ClosedRound(long links) {
    }

    private @Nullable String keyOf(String round) {
        Instant now = clock.instant();
        CachedKey cached = cachedKey.get();
        if (cached != null && cached.round()
                .equals(round) && !now.isBefore(cached.loadedAt()) && now.isBefore(cached.loadedAt()
                        .plusSeconds(KEY_CACHE_SECONDS))) {
            return cached.key();
        }
        String key = jdbc.sql("SELECT signing_key FROM kasl.maintenance_preview_round WHERE round = :round")
                .param("round", round)
                .query((rs, rowNum) -> encode(rs.getBytes("signing_key")))
                .optional()
                .orElse(null);
        cachedKey.set(new CachedKey(round, key, now));
        return key;
    }

    private static String encode(byte[] key) {
        return Base64.getEncoder()
                .encodeToString(key);
    }

    private static String sign(String key, String round, String payload) {
        try {
            Mac mac = Mac.getInstance(MAC);
            mac.init(new SecretKeySpec(Base64.getDecoder()
                    .decode(key), MAC));
            byte[] signature = mac.doFinal(("kasl.preview.v1|" + round + "|" + payload)
                    .getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(signature);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] sha256(String token) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
