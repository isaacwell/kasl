package dev.isaacwell.kasl.mail;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.internal.AdminMailAddressRepository;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * "나에게 테스트 발송": 관리자가 여러 사람에게 보낼 메일을 먼저 자기 메일함에서 확인한다. 받는 사람은 로그인한 관리자 본인의 확인된 주소 하나이고, 요청에서 주소를 받지 않으므로 다른 사람에게 보낼 길이
 * 없다. 횟수 제한은 메일의 종류를 가리지 않고 관리자마다 센다. 법에서 온 값이 아니라 남용을 막는 값이고, 통지문 여섯 통(유출 대상 셋 × 언어 둘)을 고쳐 가며 여러 번 받아 볼 수 있게 잡았다.
 */
@ModuleApi
public class MailTestSends {

    /** 한 시간에 보낼 수 있는 테스트 발송. */
    public static final RateLimitPolicy HOURLY = RateLimitPolicy.of("mail-test-hourly", 20, Duration.ofHours(1));

    /** 하루에 보낼 수 있는 테스트 발송. */
    public static final RateLimitPolicy DAILY = RateLimitPolicy.of("mail-test-daily", 60, Duration.ofDays(1));

    private final AdminMailAddressRepository addresses;

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final RateLimiter rateLimiter;

    private final String from;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB 연결(관리자의 주소)
     * @param composer
     *            메일 만들기
     * @param outbox
     *            발송 대기
     * @param rateLimiter
     *            횟수 제한
     * @param from
     *            발신 주소
     * @param clock
     *            현재 시각의 출처
     */
    public MailTestSends(JdbcClient jdbcClient, MailComposer composer, MailOutbox outbox, RateLimiter rateLimiter,
            String from, Clock clock) {
        this.addresses = new AdminMailAddressRepository(jdbcClient);
        this.composer = composer;
        this.outbox = outbox;
        this.rateLimiter = rateLimiter;
        this.from = from;
        this.clock = clock;
    }

    /** 실제로 보낼 메일의 미리보기. */
    public MailPreview preview(MailMessage message) {
        return MailPreview.of(message, from);
    }

    /**
     * 테스트 메일을 발송 대기에 넣는다. 감사 기록은 부른 쪽이 자기 행위 이름으로 남긴다.
     *
     * @param admin
     *            로그인한 관리자
     * @param kind
     *            발송 대기의 종류
     * @param compose
     *            받는 주소로 실제 메일과 같은 메일을 만든다
     * @return 만든 원래 메일의 미리보기(감사 기록의 해시)
     * @throws ConflictException
     *             내 계정에 확인된 이메일 주소가 없을 때
     * @throws RateLimitExceededException
     *             한 시간이나 하루의 횟수를 넘었을 때
     */
    public MailPreview send(AdminPrincipal admin, String kind, Function<String, MailMessage> compose) {
        String address = addresses.verified(admin.id())
                .orElseThrow(() -> new ConflictException("kasl.error.mail-test-no-email"));
        MailMessage message = compose.apply(address);
        // 시간당 횟수에 걸린 요청이 하루의 몫을 쓰지 않게 차례로 센다
        for (RateLimitPolicy policy : List.of(HOURLY, DAILY)) {
            RateLimitResult limit = rateLimiter.hit(policy, Long.toString(admin.id()));
            if (!limit.allowed()) {
                Instant again = clock.instant()
                        .plusSeconds(limit.retryAfterSeconds());
                throw new RateLimitExceededException(limit, "kasl.error.mail-test-rate-limited", HOURLY.limit(), DAILY
                        .limit(), KstTime.format(again, KaslLocales.ADMIN_LOCALE));
            }
        }
        outbox.enqueue(kind, composer.testCopy(message));
        return preview(message);
    }
}
