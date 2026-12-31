package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 공개 API를 부르는 서버 호출자({@code kasl.security.rate-limit.callers.<이름>}). 여러 방문자를 대신해 부르는 서버를 IP가 아니라 이름으로 세게 한다.
 *
 * <p>
 * 호출자는 요청 헤더 {@link #HEADER}의 비밀 값으로 확인한다. 헤더가 없거나, 둘 이상이거나, 값이 다르면 호출자가 아니므로 방문자 IP로 센다. 거부하지 않는 이유: 접근 권한과 관계없는 헤더이고,
 * 값을 교체하다 어긋나도 호출이 끊기지 않아야 한다. 대신 어긋난 것을 로그로 알린다.
 *
 * <p>
 * 비밀 값은 읽은 뒤 SHA-256 요약만 두고, 오류 문장과 로그에는 이름만 적는다.
 */
public final class ApiCallers {

    /** 비밀 값을 담는 요청 헤더. */
    public static final String HEADER = "X-Kasl-Api-Key";

    /** 설정 이름. 뒤에 {@code .<이름>}이 붙는다. */
    public static final String PROPERTY = "kasl.security.rate-limit.callers";

    /**
     * 한도의 상한. 창은 1분보다 짧을 수 없으므로 어떤 설정이든 호출자 하나가 1분에 6,000회(평균 1초 100회)를 넘지 못한다.
     *
     * <p>
     * 상한을 두는 이유: 호출자의 모든 요청이 집계 행 하나를 차례로 갱신하고 커밋하므로, 호출자 하나의 속도는 디스크가 커밋을 기록하는 속도를 넘지 못한다. 개발 VM(커밋 한 번에 약 4.6ms)에서
     * pgbench로 같은 행을 갱신하면 연결이 1개, 8개, 20개일 때 모두 1초에 210~220회(1분 약 12,600회)였고, 연결이 늘면 처리량이 아니라 기다리는 시간만 늘었다. 그 절반을 상한으로
     * 두어 디스크가 더 느린 서버와 방문자의 요청이 쓸 여유를 남긴다. 1분 1,000회(1초 약 17회)는 그 속도의 8%다.
     */
    public static final int MAX_LIMIT = 6_000;

    private static final Logger log = LoggerFactory.getLogger(ApiCallers.class);

    /** 권장 인프라의 비밀 값 이름(81자까지)에 들어가는 길이다. 하이픈을 받지 않는 이유는 환경 변수로 주면 하이픈이 사라져 다른 이름이 되기 때문이다. */
    private static final Pattern NAME = Pattern.compile("[a-z0-9]{1,30}");

    /** 헤더로 보낼 수 있는 글자만 받는다. 공백이 있으면 앞단이나 클라이언트가 잘라 값이 달라진다. */
    private static final Pattern SECRET = Pattern.compile("[\\x21-\\x7E]{32,512}");

    private static final Duration MIN_WINDOW = Duration.ofMinutes(1);

    private static final Duration LOG_INTERVAL = Duration.ofHours(1);

    private final List<Registered> callers = new ArrayList<>();

    private final Clock clock;

    /** 로그를 마지막으로 남긴 때. 틀린 헤더를 되풀이해 보내 로그를 채우지 못하게 간격을 둔다. */
    private final Map<String, Instant> loggedAt = new HashMap<>();

    /**
     * @param settings
     *            이름마다의 설정
     * @param defaultSearchLimit
     *            검색 한도를 적지 않은 호출자의 검색 한도
     * @param clock
     *            현재 시각의 출처
     * @throws IllegalStateException
     *             이름, 비밀 값, 한도가 맞지 않거나 비밀 값이 겹칠 때
     */
    public ApiCallers(Map<String, KaslProperties.ApiCaller> settings, int defaultSearchLimit, Clock clock) {
        this.clock = clock;
        Map<String, String> propertyByDigest = new HashMap<>();
        settings.forEach((name, setting) -> {
            if (!NAME.matcher(name)
                    .matches()) {
                throw new IllegalStateException(PROPERTY + "의 호출자 이름은 소문자와 숫자 30자 이하여야 합니다: " + name);
            }
            String property = PROPERTY + "." + name;
            RateLimitPolicy publicApi = policy("public-api-caller", property, "limit", setting.limit(),
                    setting.window());
            RateLimitPolicy search = policy("search-caller", property, "search-limit",
                    setting.searchLimit() == null
                            ? Integer.valueOf(Math.min(defaultSearchLimit, MAX_LIMIT))
                            : setting.searchLimit(),
                    setting.searchWindow());
            byte[] secret = digest(property + ".secret", setting.secret(), propertyByDigest);
            byte[] previous = digest(property + ".previous-secret", setting.previousSecret(), propertyByDigest);
            if (secret == null) {
                // 운영 환경은 필수 비밀 값 검사가 시작을 막는다. 개발 PC는 비밀 값 없이 실행한다
                log.info("{}.secret이 없어 이 호출자를 방문자와 같이 IP별로 집계합니다", property);
                return;
            }
            callers.add(new Registered(new Caller(name, publicApi, search), secret, previous));
        });
    }

    private static RateLimitPolicy policy(String kind, String property, String limitName, @Nullable Integer limit,
            Duration window) {
        if (limit == null || limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalStateException(property + "." + limitName + "은 1~" + MAX_LIMIT
                    + "이어야 합니다(필수): " + (limit == null ? "없음" : limit));
        }
        if (window.compareTo(MIN_WINDOW) < 0 || window.compareTo(RateLimitPolicy.MAX_WINDOW) > 0) {
            throw new IllegalStateException(property + "." + limitName.replace("limit", "window")
                    + "는 1분 이상 하루 이하여야 합니다: " + window);
        }
        return RateLimitPolicy.of(kind, limit, window);
    }

    private static byte @Nullable [] digest(String property, @Nullable String value,
            Map<String, String> propertyByDigest) {
        if (value == null) {
            return null;
        }
        if (!SECRET.matcher(value)
                .matches()) {
            throw new IllegalStateException(
                    property + "는 공백 없는 영문, 숫자, 기호 32~512자여야 합니다. 새로 만든 무작위 값을 비밀 값 보관소에 저장하세요");
        }
        byte[] digest = sha256(value);
        String same = propertyByDigest.putIfAbsent(HexFormat.of()
                .formatHex(digest), property);
        if (same != null) {
            throw new IllegalStateException(property + "와 " + same + "에 같은 값이 들어 있습니다. 호출자마다, 교체할 때마다 새로 만든 값을 지정하세요");
        }
        return digest;
    }

    /**
     * 요청을 보낸 호출자. GET이 아니거나 호출자로 확인되지 않으면 {@code null}이다.
     */
    public @Nullable Caller find(HttpServletRequest request) {
        if (callers.isEmpty() || !"GET".equals(request.getMethod())) {
            return null;
        }
        List<String> values = Collections.list(request.getHeaders(HEADER));
        if (values.isEmpty()) {
            return null;
        }
        Registered found = null;
        boolean previousUsed = false;
        if (values.size() == 1) {
            byte[] sent = sha256(values.getFirst());
            // 맞는 값을 찾아도 끝까지 비교한다: 걸리는 시간으로 몇 번째 호출자인지 알 수 없다
            for (Registered caller : callers) {
                boolean current = MessageDigest.isEqual(caller.secret, sent);
                boolean previous = caller.previous != null && MessageDigest.isEqual(caller.previous, sent);
                if (current || previous) {
                    found = caller;
                    previousUsed = previous;
                }
            }
        }
        if (found == null) {
            if (shouldLog("")) {
                log.warn("{} 헤더가 있지만 등록한 호출자의 값과 다르거나 헤더가 둘 이상입니다. 방문자와 같이 IP별로 집계합니다. "
                        + "비밀 값을 교체했다면 호출하는 서버의 값을 확인하세요", HEADER);
            }
            return null;
        }
        Caller caller = found.caller;
        if (previousUsed && shouldLog(caller.name())) {
            log.info("{}.{}: 호출하는 서버가 아직 이전 비밀 값을 사용합니다", PROPERTY, caller.name());
        }
        return caller;
    }

    private synchronized boolean shouldLog(String subject) {
        Instant now = clock.instant();
        Instant last = loggedAt.get(subject);
        if (last != null && now.isBefore(last.plus(LOG_INTERVAL))) {
            return false;
        }
        loggedAt.put(subject, now);
        return true;
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 쓸 수 없습니다", e);
        }
    }

    /**
     * 확인된 호출자.
     *
     * @param name
     *            이름. 세는 단위가 된다
     * @param publicApi
     *            공개 API의 한도
     * @param search
     *            검색 요청의 한도
     */
    public record Caller(String name, RateLimitPolicy publicApi, RateLimitPolicy search) {
    }

    /** 호출자와 비밀 값의 요약. */
    private static final class Registered {

        private final Caller caller;

        private final byte[] secret;

        private final byte @Nullable [] previous;

        Registered(Caller caller, byte[] secret, byte @Nullable [] previous) {
            this.caller = caller;
            this.secret = secret;
            this.previous = previous;
        }
    }
}
