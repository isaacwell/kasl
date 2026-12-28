package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 영문·숫자 같은 글자를 퍼센트 인코딩해 400으로 거부한 API 요청의 원래 경로를 감사 로그(보안 분류)에 남긴다.
 *
 * <ul>
 * <li>감사 상세와 오류 로그의 경로는 인코딩을 푼 값이다. 이 거부만은 "무엇을 인코딩해 보냈는지"가 공격의 모양이라 풀기 전의 경로를 남긴다.
 * <li>남기는 값: 풀기 전의 경로({@link RequestPaths#raw}, 쿼리 문자열은 없다)를 {@value #MAX_PATH_LENGTH}자까지, 제어 문자(C0, DEL, C1)와 줄·문단 구분,
 * 폭 없는 문자, 방향 문자는 {@code \}{@code u}+16진수로 바꿔 적는다. 메소드. 방문자 IP는 감사 로그가 원래 남기는 열에 들어간다.
 * <li>같은 IP(IPv6는 /64 대역)는 한 시간에 한 건만 남긴다: 요청 경로에서 부르므로 이 인스턴스가 최근에 남긴 IP는 메모리에서 거르고, 처음 보는 IP만 횟수 제한 표로 다른 인스턴스와 겹치지
 * 않는지 본 뒤 별도 트랜잭션으로 기록한다. 기록에 실패해도 예외를 던지지 않는다(응답은 이미 정해졌다).
 * </ul>
 */
public final class EncodedPathRejections {

    /** 남기는 경로의 최대 글자 수(바꿔 적기 전의 원래 글자 기준). 넘으면 자르고 표시를 붙인다. */
    public static final int MAX_PATH_LENGTH = 300;

    /** 같은 IP를 한 건으로 묶는 시간. */
    static final Duration RECORD_WINDOW = Duration.ofHours(1);

    /** 인스턴스끼리 같은 IP를 겹쳐 남기지 않게 세는 정책. 테스트가 창을 비울 때도 쓴다. */
    public static final RateLimitPolicy RECORD_POLICY = RateLimitPolicy.of("encoded-path-reject", 1, RECORD_WINDOW);

    private static final int MAX_REMEMBERED = 10_000;

    private static final Logger log = LoggerFactory.getLogger(EncodedPathRejections.class);

    private final AuditLog auditLog;

    private final RateLimiter rateLimiter;

    private final ClientIpResolver clientIpResolver;

    private final Clock clock;

    private final Map<String, Instant> recentlyRecorded = new ConcurrentHashMap<>();

    /**
     * @param auditLog
     *            감사 로그
     * @param rateLimiter
     *            인스턴스끼리 같은 IP를 겹쳐 남기지 않게 하는 횟수 제한
     * @param clientIpResolver
     *            방문자 IP
     * @param clock
     *            시계
     */
    public EncodedPathRejections(AuditLog auditLog, RateLimiter rateLimiter, ClientIpResolver clientIpResolver,
            Clock clock) {
        this.auditLog = auditLog;
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
    }

    /**
     * 거부한 요청을 남긴다. 같은 IP를 한 시간 안에 이미 남겼으면 아무것도 하지 않는다.
     *
     * @param request
     *            400으로 거부한 요청
     */
    public void record(HttpServletRequest request) {
        String key = clientIpResolver.resolve(request)
                .rateLimitKey();
        Instant now = clock.instant();
        Instant last = recentlyRecorded.get(key);
        if (last != null && !now.isBefore(last) && now.isBefore(last.plus(RECORD_WINDOW))) {
            return;
        }
        try {
            if (recentlyRecorded.size() >= MAX_REMEMBERED) {
                recentlyRecorded.clear();
            }
            recentlyRecorded.put(key, now);
            if (!rateLimiter.hit(RECORD_POLICY, key)
                    .allowed()) {
                return;
            }
            auditLog.recordInNewTransaction(AuditEntry.builder(SecurityAuditAction.ENCODED_PATH_REJECTED)
                    .detail("raw_path", printable(RequestPaths.raw(request)))
                    .detail("method", printable(request.getMethod()))
                    .build());
        } catch (RuntimeException e) {
            // 경로와 방문자 IP는 로그에 남기지 않는다.
            log.warn("인코딩한 경로의 거부를 기록하지 못했습니다: {}", e.getClass()
                    .getSimpleName());
        }
    }

    /**
     * 사람이 읽는 화면과 내보낸 파일에서 글자를 속일 수 있는 문자를 {@code \}{@code u}+16진수로 바꾸고 {@value #MAX_PATH_LENGTH}자에서 자른다.
     *
     * @param value
     *            원래 값
     * @return 바꿔 적은 값
     */
    public static String printable(String value) {
        boolean cut = value.length() > MAX_PATH_LENGTH;
        String head = cut ? value.substring(0, MAX_PATH_LENGTH) : value;
        StringBuilder out = new StringBuilder(head.length() + 16);
        head.codePoints()
                .forEach(codePoint -> {
                    if (shouldEscape(codePoint)) {
                        out.append("\\u")
                                .append(String.format(Locale.ROOT, "%04x", codePoint));
                    } else {
                        out.appendCodePoint(codePoint);
                    }
                });
        if (cut) {
            out.append("…(")
                    .append(value.length())
                    .append("자에서 자름)");
        }
        return out.toString();
    }

    private static boolean shouldEscape(int codePoint) {
        return codePoint < 0x20 || codePoint == '\\' || (codePoint >= 0x7f && codePoint <= 0x9f)
                || codePoint == 0x2028 || codePoint == 0x2029 || (codePoint >= 0x200b && codePoint <= 0x200f)
                || codePoint == 0x2060 || codePoint == 0xfeff || codePoint == 0x061c
                || (codePoint >= 0x202a && codePoint <= 0x202e) || (codePoint >= 0x2066 && codePoint <= 0x2069)
                || Character.getType(codePoint) == Character.SURROGATE;
    }
}
