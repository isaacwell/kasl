package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.db.internal.NewerSchema;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 이전 버전의 앱이 새 버전의 스키마에서 시작했고 이 앱이 모르는 테이블이 있다는 것을 로그와 운영 알림 메일로 알린다. 그 테이블의 보관 기간, 삭제 요구, 법적 보류를 이 앱이 처리하지 않으므로 이 상태로
 * 오래 운영하면 안 된다.
 */
public final class NewerSchemaAlert {

    static final String ALERT_KIND = "newer-schema";

    private static final String MAIL = "kasl.mail.ops." + ALERT_KIND + ".";

    /** 앱이 되풀이해 다시 시작해도 하루에 한 번만 보낸다. */
    private static final Duration INTERVAL = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(NewerSchemaAlert.class);

    private final @Nullable RepeatedOpsAlerts alerts;

    private final Clock clock;

    /**
     * @param alerts
     *            운영 알림 메일. 메일을 구성하지 않은 앱이면 {@code null}(로그만 남긴다)
     * @param clock
     *            현재 시각의 출처
     */
    public NewerSchemaAlert(@Nullable RepeatedOpsAlerts alerts, Clock clock) {
        this.alerts = alerts;
        this.clock = clock;
    }

    /**
     * 알린다. 메일을 보내지 못해도 앱의 시작은 중단하지 않는다.
     *
     * @param tables
     *            이 앱에 보관 성격 선언이 없는 테이블
     * @param stages
     *            새 버전의 이력이 있는 묶음
     */
    public void send(List<String> tables, List<NewerSchema.Stage> stages) {
        String names = String.join(", ", tables);
        log.warn("DB의 스키마가 이 앱보다 새 버전이고, 이 앱에 보관 성격 선언이 없는 테이블이 있습니다: {} (새 버전의 이력: {}). 이 앱은 그 테이블의 보관 기간, 삭제 요구, "
                + "법적 보류를 처리하지 않습니다. 문제를 해결한 새 버전을 다시 배포하세요. 새 버전으로 되돌아갈 수 없으면 배포 직전의 덤프로 DB를 되돌릴지 개발자와 정하세요",
                names, stages);
        if (alerts == null) {
            return;
        }
        try {
            alerts.sendIfDue(RetentionHoldAuditAction.NEWER_SCHEMA_ALERT, "newer-schema-alert", ALERT_KIND, INTERVAL,
                    Duration.ZERO, MailTemplate.builder(MAIL + "subject")
                            .paragraph(MAIL + "body")
                            .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                            .fact(MAIL + "tables", names)
                            .paragraph(MAIL + "action")
                            .build(),
                    Map.of("tables", tables));
        } catch (RuntimeException e) {
            log.warn("새 버전의 스키마 알림 이메일을 보내지 못했습니다", e);
        }
    }
}
