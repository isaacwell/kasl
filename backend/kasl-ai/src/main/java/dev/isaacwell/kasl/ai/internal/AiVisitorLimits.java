package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiSettings;
import dev.isaacwell.kasl.ai.internal.AiExceptions.AiLimitExceededException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;

/**
 * 방문자 AI의 질문 수 한도 넷: 방문자 한 사람의 분당·하루 질문 수, 브라우저 세션 하나의 하루 질문 수, 그리고 사이트 전체(모든 방문자)의 하루 질문 수. 코어의 DB 횟수
 * 제한기({@link RateLimiter}, {@code kasl.rate_limit})로 센다: 앱이 여럿이어도, 재시작해도 같은 값을 보고, 메모리의 표가 없으니 "표가 가득 찼을 때"도 없다.
 *
 * <ul>
 * <li>방문자 한 사람의 단위는 코어의 횟수 제한과 같다({@link ClientAddress#rateLimitKey()}: IPv4 주소, IPv6 /64).
 * <li>DB에는 주소와 세션 값을 그대로 적지 않는다: 서버 비밀 값에서 파생한 키로 날짜와 함께 HMAC해 적는다(지난 날의 줄로 방문자를 되짚을 수 없다).
 * <li>하루는 한국 시간의 날이다(키에 날짜가 들어가 날이 바뀌면 새로 센다).
 * <li>한도 값은 사이트 설정이다(최고관리자가 범위 안에서 바꾼다).
 * <li>사이트 전체 한도는 방문자 한도를 지난 질문만 센다(한 사람의 한도에 걸린 질문이 사이트 몫을 쓰지 않는다). 넘으면 그날 한 번 운영 알림 메일을 보낸다.
 * </ul>
 */
public class AiVisitorLimits {

    /** 사이트 전체 하루 한도를 세는 종류 이름. */
    public static final String SITE_DAY_KIND = "ai-visitor-site-day";

    /** 사이트 전체 하루 한도에 걸린 오류의 {@code scope}. */
    public static final String SITE_SCOPE = "SITE_DAY";

    /** 운영 알림 메일의 종류. 메일 종류는 {@code ops.ai-visitor-site-limit}이다. */
    public static final String SITE_LIMIT_ALERT_KIND = "ai-visitor-site-limit";

    private static final String SITE_ALERT_KIND = "ai-visitor-site-alert";

    private static final String MAIL = "kasl.mail.ops.ai-visitor-site-limit.";

    private static final String HMAC = "HmacSHA256";

    private final RateLimiter limiter;

    private final Settings settings;

    private final AiSettings aiSettings;

    private final byte[] key;

    private final @Nullable OpsAlerts opsAlerts;

    private final Clock clock;

    /**
     * 만든다.
     *
     * @param opsAlerts
     *            운영 알림 메일. 없으면 사이트 전체 한도에 닿아도 메일은 보내지 않는다(점검 알림은 뜬다)
     */
    public AiVisitorLimits(RateLimiter limiter, Settings settings, AiSettings aiSettings, ServerKeys keys,
            @Nullable OpsAlerts opsAlerts, Clock clock) {
        this.limiter = limiter;
        this.settings = settings;
        this.aiSettings = aiSettings;
        this.key = keys.derive("kasl.ai.visitor-limit");
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /**
     * 질문 하나를 센다. 한도 넷을 먼저 확인해 하나라도 찼으면 세지 않고 예외를 던진다. 사이트 전체 한도는 방문자 한도 셋을 지난 뒤에 세고, 센 결과로 판정한다: 동시에 온 질문도 한도를 넘겨 지나가지
     * 못한다.
     *
     * @throws AiLimitExceededException
     *             {@code VISITOR_MINUTE}, {@code VISITOR_DAY}, {@code SESSION_DAY}, {@code SITE_DAY}
     */
    public void hit(ClientAddress client, String sessionId) {
        LocalDate today = KstTime.toDate(clock.instant());
        String visitor = hash("visitor\n" + client.rateLimitKey());
        String visitorDay = hash("visitor-day\n" + today + "\n" + client.rateLimitKey());
        String session = hash("session-day\n" + today + "\n" + sessionId);
        RateLimitPolicy minute = RateLimitPolicy.of("ai-visitor-minute", limit(aiSettings.visitorPerMinute()), Duration
                .ofMinutes(1));
        RateLimitPolicy day = RateLimitPolicy.of("ai-visitor-day", limit(aiSettings.visitorPerDay()), Duration.ofDays(
                1));
        RateLimitPolicy sessionDay = RateLimitPolicy.of("ai-visitor-session-day", limit(aiSettings
                .visitorSessionPerDay()), Duration.ofDays(1));
        if (!limiter.peek(minute, visitor)
                .allowed()) {
            throw new AiLimitExceededException("VISITOR_MINUTE");
        }
        if (!limiter.peek(day, visitorDay)
                .allowed()) {
            throw new AiLimitExceededException("VISITOR_DAY");
        }
        if (!limiter.peek(sessionDay, session)
                .allowed()) {
            throw new AiLimitExceededException("SESSION_DAY");
        }
        RateLimitPolicy siteDay = sitePolicy();
        String site = siteKey(today);
        if (!limiter.peek(siteDay, site)
                .allowed()) {
            throw siteLimitExceeded(today);
        }
        // 동시에 온 질문이 함께 지나갔으면 센 결과로 다시 막는다.
        RateLimitResult counted = limiter.hit(minute, visitor);
        RateLimitResult countedDay = limiter.hit(day, visitorDay);
        RateLimitResult countedSession = limiter.hit(sessionDay, session);
        if (!counted.allowed()) {
            throw new AiLimitExceededException("VISITOR_MINUTE");
        }
        if (!countedDay.allowed()) {
            throw new AiLimitExceededException("VISITOR_DAY");
        }
        if (!countedSession.allowed()) {
            throw new AiLimitExceededException("SESSION_DAY");
        }
        if (!limiter.hit(siteDay, site)
                .allowed()) {
            throw siteLimitExceeded(today);
        }
    }

    /**
     * 오늘(한국 시간) 사이트 전체 하루 한도에 닿았는지. 점검 알림이 읽는다. 세지 않는다.
     */
    public boolean siteLimitReached() {
        return !limiter.peek(sitePolicy(), siteKey(KstTime.toDate(clock.instant())))
                .allowed();
    }

    private RateLimitPolicy sitePolicy() {
        return RateLimitPolicy.of(SITE_DAY_KIND, limit(aiSettings.visitorSitePerDay()), Duration.ofDays(1));
    }

    private String siteKey(LocalDate today) {
        return hash("site-day\n" + today);
    }

    /**
     * 사이트 전체 한도에 걸린 질문의 예외를 만들고, 그날 처음이면 운영 알림 메일을 보낸다. "그날 처음"은 횟수 제한기로 센다(앱이 여럿이어도, 동시에 걸려도 한 번). 본문에는 시각과 한도 값만 넣는다.
     */
    private AiLimitExceededException siteLimitExceeded(LocalDate today) {
        if (opsAlerts != null && opsAlerts.recipientCount() > 0) {
            RateLimitResult first = limiter.hit(RateLimitPolicy.of(SITE_ALERT_KIND, 1, Duration.ofDays(1)), hash(
                    "site-alert\n" + today));
            if (first.count() == 1) {
                opsAlerts.send(SITE_LIMIT_ALERT_KIND, MailTemplate.builder(MAIL + "subject")
                        .paragraph(MAIL + "body")
                        .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                        .fact(MAIL + "limit", String.valueOf(limit(aiSettings.visitorSitePerDay())))
                        .paragraph(MAIL + "action")
                        .build());
            }
        }
        return new AiLimitExceededException(SITE_SCOPE);
    }

    private int limit(SettingKey<Long> setting) {
        return Math.toIntExact(settings.get(setting));
    }

    private String hash(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(key, HMAC));
            return HexFormat.of()
                    .formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)), 0, 16);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC을 쓸 수 없습니다", e);
        }
    }
}
