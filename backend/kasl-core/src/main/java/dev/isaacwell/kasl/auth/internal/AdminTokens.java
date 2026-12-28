package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminTokenKind;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 링크 토큰의 발급과 확인 ({@code kasl.admin_token}).
 *
 * <p>
 * 토큰은 무작위 32바이트이고 DB에는 SHA-256 해시만 둔다. 원문은 발급할 때 한 번만 돌려준다. 무작위 값이라 느린 해시가 필요 없다. 부른 쪽의 트랜잭션 안에서 쓴다.
 */
public class AdminTokens {

    private static final int TOKEN_BYTES = 32;

    /**
     * 기한이 지난 뒤 이만큼 더 두었다가 지운다. 그동안 계정 점검이 설정을 마치지 않은 계정의 링크가 언제 끝났는지 이 행에서 읽는다. 발급과 사용의 기록은 감사 로그에 따로 남는다.
     */
    public static final Duration RETENTION_AFTER_EXPIRY = Duration.ofDays(30);

    private final AdminTokenRepository repository;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param repository
     *            토큰 저장소
     * @param clock
     *            현재 시각의 출처
     */
    public AdminTokens(AdminTokenRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * 기한이 지난 지 {@link #RETENTION_AFTER_EXPIRY}가 넘은 토큰을 지운다. 예약 작업이 부른다.
     *
     * @return 지운 수
     */
    public int purgeExpired() {
        return repository.deleteExpiredBefore(clock.instant()
                .minus(RETENTION_AFTER_EXPIRY));
    }

    /**
     * 토큰을 발급한다.
     *
     * @return 토큰 원문. 다시 볼 수 없다
     */
    public Issued issue(long adminUserId, AdminTokenKind kind, Duration validity) {
        return issue(adminUserId, kind, validity, null);
    }

    /**
     * 복구 확인 링크의 토큰을 발급한다. 링크를 연 때 사용 처리할 복구 코드를 함께 적는다.
     *
     * @return 토큰 원문. 다시 볼 수 없다
     */
    public Issued issue(long adminUserId, AdminTokenKind kind, Duration validity, @Nullable Long recoveryCodeId) {
        byte[] raw = new byte[TOKEN_BYTES];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw);
        Instant expiresAt = clock.instant()
                .plus(validity);
        repository.save(new AdminTokenEntity(adminUserId, kind, hash(token), expiresAt, recoveryCodeId));
        return new Issued(token, expiresAt);
    }

    /**
     * 원문으로 쓸 수 있는 토큰을 찾는다: 그 종류이고, 쓰지 않았고, 취소되지 않았고, 기한이 남은 것.
     */
    public Optional<AdminTokenEntity> findUsable(String token, Set<AdminTokenKind> kinds) {
        if (token.isBlank() || token.length() > 200) {
            return Optional.empty();
        }
        byte[] hash = hash(token);
        Instant now = clock.instant();
        return repository.findByTokenHash(hash)
                // 해시로 찾았지만, 비밀 값의 비교는 상수 시간 비교로 한 번 더 한다.
                .filter(found -> MessageDigest.isEqual(found.getTokenHash(), hash))
                .filter(found -> kinds.contains(found.getKind()))
                .filter(found -> found.isUsable(now));
    }

    /**
     * 계정의 아직 쓰지 않은 토큰을 모두 취소한다(다시 발급, 재설정, 중지).
     *
     * @return 취소한 수
     */
    public int revokeAll(long adminUserId) {
        Instant now = clock.instant();
        int revoked = 0;
        for (AdminTokenEntity token : repository.findByAdminUserIdAndUsedAtIsNullAndRevokedAtIsNull(adminUserId)) {
            token.revoke(now);
            revoked++;
        }
        return revoked;
    }

    /**
     * 아직 쓰지 않은 그 토큰 하나만 취소한다(그 메일을 보내지 못했을 때).
     *
     * @return 취소했으면 참. 이미 쓰거나 취소된 토큰이면 거짓
     */
    public boolean revoke(String token) {
        Optional<AdminTokenEntity> found = repository.findByTokenHashAndUsedAtIsNullAndRevokedAtIsNull(hash(token));
        found.ifPresent(unused -> unused.revoke(clock.instant()));
        return found.isPresent();
    }

    /**
     * 계정의 아직 쓰지 않은 토큰 가운데 그 종류의 것만 취소한다(기기 추가 링크나 확인 메일을 다시 요청할 때).
     *
     * @return 취소한 수
     */
    public int revokeKind(long adminUserId, AdminTokenKind kind) {
        Instant now = clock.instant();
        int revoked = 0;
        for (AdminTokenEntity token : repository
                .findByAdminUserIdAndKindAndUsedAtIsNullAndRevokedAtIsNull(adminUserId, kind)) {
            token.revoke(now);
            revoked++;
        }
        return revoked;
    }

    static byte[] hash(String token) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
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
}
