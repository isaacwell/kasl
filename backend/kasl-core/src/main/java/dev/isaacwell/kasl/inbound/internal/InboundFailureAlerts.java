package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.inbound.internal.InboundEndpoints.Endpoint;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/**
 * 외부 서버의 요청이 계속 실패하면 운영 알림 메일로 알린다. 비밀 값을 교체하다 어긋나거나 업체가 규격을 변경하면 통지가 모두 거부되는데, 업체가 다시 보내기를 그만두면 사이트에서는 아무도 알 수 없다.
 *
 * <p>
 * 하루 안에 {@link #THRESHOLD}번 이상 실패하고 그동안 처리한 이벤트가 하나도 없는 호출자만 알린다. 처리한 이벤트가 있으면 연결은 정상이고 나머지는 위조한 요청일 가능성이 크다.
 */
public class InboundFailureAlerts {

    /** 알리기 시작하는 하루의 실패 횟수. 업체가 한 이벤트를 다시 보내는 것만으로 넘을 수 있게 작게 정했다. */
    static final int THRESHOLD = 5;

    /** 실패를 집계하는 단위. 호출자는 정책의 이름에 있다. */
    static final String KEY = "all";

    private static final Duration PERIOD = Duration.ofDays(1);

    /** 살피는 예약 작업의 실행 간격. */
    private static final Duration SLACK = Duration.ofHours(1);

    private static final String MAIL = "kasl.mail.ops.inbound-failing.";

    private final InboundEndpoints endpoints;

    private final InboundEventRepository events;

    private final RateLimiter rateLimiter;

    private final @Nullable RepeatedOpsAlerts alerts;

    private final Clock clock;

    /**
     * @param endpoints
     *            외부 서버가 호출하는 주소
     * @param events
     *            처리한 이벤트의 저장소
     * @param rateLimiter
     *            실패한 횟수를 집계하는 곳
     * @param alerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 알리지 않는다
     * @param clock
     *            현재 시각의 출처
     */
    public InboundFailureAlerts(InboundEndpoints endpoints, InboundEventRepository events, RateLimiter rateLimiter,
            @Nullable RepeatedOpsAlerts alerts, Clock clock) {
        this.endpoints = endpoints;
        this.events = events;
        this.rateLimiter = rateLimiter;
        this.alerts = alerts;
        this.clock = clock;
    }

    /**
     * 계속 실패하는 호출자가 있으면 하루에 한 번 알린다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alert() {
        RepeatedOpsAlerts mail = alerts;
        if (mail == null || !mail.enabled()) {
            return false;
        }
        Instant now = clock.instant();
        Map<String, Object> failing = new TreeMap<>();
        for (Endpoint endpoint : endpoints.endpoints()) {
            RateLimitResult failed = rateLimiter.peek(endpoint.failedByDay(), KEY);
            if (failed.count() >= THRESHOLD && !events.hasProcessedSince(endpoint.caller(), now.minus(PERIOD))) {
                failing.put(endpoint.caller(), failed.count());
            }
        }
        if (failing.isEmpty()) {
            return false;
        }
        MailTemplate.Builder template = MailTemplate.builder(MAIL + "subject")
                .paragraph(MAIL + "body")
                .fact("kasl.mail.ops.common.at", KstTime.format(now, Locale.KOREAN));
        failing.forEach((caller, count) -> template.fact(MAIL + "caller", caller + " (" + count + ")"));
        return mail.sendIfDue(InboundAuditAction.FAILURE_ALERT, "inbound-failure-alert", "inbound-failing", PERIOD,
                SLACK, template.paragraph(MAIL + "action")
                        .build(),
                failing);
    }
}
