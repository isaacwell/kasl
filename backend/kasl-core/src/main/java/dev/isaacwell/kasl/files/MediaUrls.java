package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.files.internal.StorageKeys;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * 저장 경로를 내보낼 주소로 바꾼다.
 *
 * <p>
 * DB에는 도메인 없는 저장 경로만 있고, 내보낼 때 여기서 media 도메인을 붙인다. media 도메인을 바꿔도 데이터를 고치지 않는다. {@code kasl.media.base-url}을 비운 개발
 * 환경에서는 본 사이트의 {@code /uploads/} 아래 주소를 만든다.
 *
 * <p>
 * <b>서명된 임시 주소</b>: 비공개 파일을 관리자가 미리 볼 때 쓴다. {@code ?exp=<만료 시각(초)>&sig=<HMAC-SHA256>} 을 붙이고 10분 동안만 통한다. media 도메인에는
 * 로그인 쿠키가 가지 않으므로 주소 자체가 권한이다. 그래서 만들기 전에 볼 권한을 확인해야 하고({@link FileAccess}), 주소를 로그나 DB에 남기지 않는다. 서명은 저장 경로와 만료 시각을 함께
 * 묶어 다른 파일이나 다른 만료 시각에 쓸 수 없다. 비교는 걸린 시간으로 값이 새지 않게 상수 시간으로 한다.
 */
public final class MediaUrls {

    /** 서명된 임시 주소가 통하는 시간. */
    public static final Duration SIGNED_URL_VALIDITY = Duration.ofMinutes(10);

    /** media 도메인이 없을 때(개발 환경) 파일을 내주는 경로의 앞부분. */
    public static final String LOCAL_PREFIX = "/uploads/";

    /** 만료 시각의 쿼리 이름. */
    public static final String EXPIRES_PARAM = "exp";

    /** 서명의 쿼리 이름. Cloudflare 캐시 규칙이 이 이름이 있는 요청을 캐시하지 않는다(만료 뒤에도 엣지에서 나가지 않게). */
    public static final String SIGNATURE_PARAM = "sig";

    private static final String HMAC = "HmacSHA256";

    private final @Nullable String baseUrl;

    private final @Nullable String mediaHost;

    private final SecretKeySpec signingKey;

    private final Clock clock;

    /**
     * @param baseUrl
     *            media 도메인의 주소(끝의 빗금 없음, 경로 없음). 없으면 {@code null}
     * @param mediaHost
     *            media 도메인의 호스트(포트가 기본값이 아니면 {@code host:port}). 없으면 {@code null}
     * @param signingKey
     *            서명 키
     * @param clock
     *            현재 시각의 출처
     */
    public MediaUrls(@Nullable String baseUrl, @Nullable String mediaHost, byte[] signingKey, Clock clock) {
        this.baseUrl = baseUrl;
        this.mediaHost = mediaHost == null ? null : mediaHost.toLowerCase(Locale.ROOT);
        this.signingKey = new SecretKeySpec(signingKey.clone(), HMAC);
        this.clock = clock;
    }

    /**
     * 파일의 주소. 공개 파일이면 누구나 받을 수 있는 주소이고, 비공개 파일이면 404가 나는 주소다.
     *
     * @param storageKey
     *            저장 경로
     */
    public String url(String storageKey) {
        StorageKeys.require(storageKey);
        return baseUrl == null ? LOCAL_PREFIX + storageKey : baseUrl + "/" + storageKey;
    }

    /**
     * 서명된 임시 주소. 지금부터 {@link #SIGNED_URL_VALIDITY} 동안 비공개 파일도 받을 수 있다. 격리된 파일은 받을 수 없다.
     *
     * <p>
     * 부르기 전에 그 파일을 볼 권한을 확인한다. 돌려준 주소를 로그나 DB에 남기지 않는다.
     *
     * @param storageKey
     *            저장 경로
     */
    public SignedUrl signedUrl(String storageKey) {
        Instant expiresAt = clock.instant()
                .plus(SIGNED_URL_VALIDITY);
        long expires = expiresAt.getEpochSecond();
        String url = url(storageKey) + "?" + EXPIRES_PARAM + "=" + expires + "&" + SIGNATURE_PARAM + "="
                + sign(storageKey, expires);
        return new SignedUrl(url, Instant.ofEpochSecond(expires));
    }

    /**
     * 요청에 붙은 서명이 그 파일의 것이고 아직 만료되지 않았는지.
     *
     * @param storageKey
     *            요청한 저장 경로
     * @param expires
     *            쿼리의 만료 시각. 없으면 {@code null}
     * @param signature
     *            쿼리의 서명. 없으면 {@code null}
     */
    public boolean verify(String storageKey, @Nullable String expires, @Nullable String signature) {
        if (expires == null || signature == null || expires.length() > 12 || signature.length() > 64) {
            return false;
        }
        long expiresAt;
        try {
            expiresAt = Long.parseLong(expires);
        } catch (NumberFormatException e) {
            return false;
        }
        byte[] expected = sign(storageKey, expiresAt).getBytes(StandardCharsets.US_ASCII);
        byte[] actual = signature.getBytes(StandardCharsets.US_ASCII);
        // 서명을 먼저 본 뒤에 만료를 본다. 어느 쪽에서 틀렸는지는 응답으로 구분되지 않는다(둘 다 404).
        boolean matches = MessageDigest.isEqual(expected, actual);
        return matches && clock.instant()
                .getEpochSecond() <= expiresAt;
    }

    /**
     * 요청이 가리키는 저장 경로를 찾는다. media 요청이 아니면 빈 값이다.
     *
     * <ul>
     * <li>media 도메인이 설정돼 있으면: 그 호스트로 온 요청만 media 요청이고, 경로 전체가 저장 경로다.
     * <li>설정돼 있지 않으면(개발 환경): {@code /uploads/} 아래의 요청이 media 요청이다.
     * </ul>
     *
     * @param host
     *            요청의 호스트({@code Host} 헤더의 이름 부분)
     * @param port
     *            요청의 포트
     * @param path
     *            컨텍스트 경로를 뺀 요청 경로
     * @return media 요청이면 저장 경로({@link MediaRequest#storageKey()}는 모양이 틀리면 {@code null})
     */
    public Optional<MediaRequest> match(String host, int port, String path) {
        if (mediaHost == null) {
            if (!path.startsWith(LOCAL_PREFIX)) {
                return Optional.empty();
            }
            return Optional.of(mediaRequest(path.substring(LOCAL_PREFIX.length())));
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (!mediaHost.equals(lowerHost) && !mediaHost.equals(lowerHost + ":" + port)) {
            return Optional.empty();
        }
        return Optional.of(mediaRequest(path.startsWith("/") ? path.substring(1) : path));
    }

    /**
     * media 도메인이 따로 설정돼 있는지.
     */
    public boolean hasMediaDomain() {
        return mediaHost != null;
    }

    private static MediaRequest mediaRequest(String key) {
        return new MediaRequest(StorageKeys.isValid(key) ? key : null);
    }

    private String sign(String storageKey, long expires) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(signingKey);
            byte[] digest = mac.doFinal((storageKey + "\n" + expires).getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(digest);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("서명을 만들 수 없습니다", e);
        }
    }

    /**
     * 서명된 임시 주소와 만료 시각.
     *
     * @param url
     *            주소
     * @param expiresAt
     *            이 시각까지 통한다. 화면은 그 전에 다시 받는다
     */
    public record SignedUrl(String url, Instant expiresAt) {

        /**
         * 주소(서명)가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "SignedUrl[url=****, expiresAt=" + expiresAt + "]";
        }
    }

    /**
     * media 요청 하나.
     *
     * @param storageKey
     *            요청한 저장 경로. 모양이 틀린 경로면 {@code null}(404로 답한다)
     */
    public record MediaRequest(@Nullable String storageKey) {
    }
}
