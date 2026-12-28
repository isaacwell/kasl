package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingChanged;
import dev.isaacwell.kasl.settings.SettingValue;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.web.AiCrawlerPolicy;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 크롤러 설정과 앞단(CDN·WAF)의 AI 봇 설정을 맞추는 흐름.
 *
 * <p>
 * 앱은 robots.txt만 바꾼다. robots.txt를 지키지 않는 봇을 막는 앞단(CDN·WAF)의 설정은 운영자가 손으로 바꾼다(앱에 그 설정 권한을 주지 않는다). 그래서 설정이 바뀌면
 * <ol>
 * <li>운영 알림 메일로 운영자에게 "앞단의 AI 봇 설정을 [허용/차단]으로 맞춰 주세요"를 보내고,
 * <li>"앞단 설정 반영 대기"를 설정 저장소의 내부 키({@link SiteSettings#AI_CRAWLERS_EDGE_PENDING})에 남기고,
 * <li>최고관리자가 [반영 완료]를 누를 때까지 점검 알림에 띄운다.
 * </ol>
 *
 * <p>
 * 앞단에 AI 봇 설정이 없는 사이트는 {@code kasl.seo.ai-crawlers-edge-sync=false}로 이 흐름을 끈다. 끄면 robots.txt만 바뀌고 메일·대기·점검 알림이 생기지 않는다.
 *
 * <p>
 * 변경은 {@link Settings}의 변경 알림으로 듣는다: 화면의 API든 서버 명령이든 같은 흐름을 탄다. 메일과 대기 상태는 설정을 바꾼 트랜잭션에 함께 묶인다. 실제로 적용되는 값이 달라지지 않는
 * 변경(기본값과 같은 값을 저장하거나, 기본값과 같은 저장 값을 되돌리기)은 알리지 않는다.
 */
public class AiCrawlerSync {

    /** 운영 알림의 종류. 메일 종류는 {@code ops.ai-crawlers}가 된다. */
    public static final String ALERT_KIND = "ai-crawlers";

    private static final String MAIL = "kasl.mail.ops.ai-crawlers.";

    private final Settings settings;

    private final OpsAlerts opsAlerts;

    private final AuditLog auditLog;

    private final Clock clock;

    private final boolean edgeSync;

    /**
     * @param settings
     *            설정 저장소
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     * @param edgeSync
     *            설정이 바뀌면 앞단의 AI 봇 설정을 맞추라고 알리고 반영을 기다릴지({@code kasl.seo.ai-crawlers-edge-sync})
     */
    public AiCrawlerSync(Settings settings, OpsAlerts opsAlerts, AuditLog auditLog, Clock clock, boolean edgeSync) {
        this.settings = settings;
        this.opsAlerts = opsAlerts;
        this.auditLog = auditLog;
        this.clock = clock;
        this.edgeSync = edgeSync;
    }

    /**
     * 지금 적용되는 값: 관리자가 저장한 값이 있으면 그것, 없으면 yaml의 기본값. 기본값은 키의 기본값 공급자가 읽은 값이라 사이트 설정 화면이 보이는 값과 같다. robots.txt가 이 값을 쓴다.
     */
    public AiCrawlerPolicy policy() {
        return settings.get(SiteSettings.AI_CRAWLERS);
    }

    /**
     * 지금 상태: 적용되는 값, 앞단 맞추기를 켰는지와 앞단 반영 대기 여부.
     */
    public AiCrawlerStatus status() {
        SettingValue<AiCrawlerPolicy> value = settings.find(SiteSettings.AI_CRAWLERS, null);
        SettingValue<String> pending = settings.find(SiteSettings.AI_CRAWLERS_EDGE_PENDING, null);
        AiCrawlerPolicy pendingPolicy = pendingPolicy(pending.value());
        Instant changedAt = pendingPolicy != null ? pending.updatedAt() : value.updatedAt();
        return new AiCrawlerStatus(value.value(), value.stored(), edgeSync,
                pendingPolicy != null, pendingPolicy, changedAt, opsAlerts.recipientCount());
    }

    /**
     * [반영 완료]: 운영자가 앞단 설정을 맞췄다고 확인하고 대기를 푼다. 감사 로그에 남는다. 기다리는 것이 없으면 아무것도 하지 않는다.
     *
     * @return 푼 뒤의 상태
     */
    @Transactional
    public AiCrawlerStatus confirm() {
        AiCrawlerPolicy pending = pendingPolicy(settings.get(SiteSettings.AI_CRAWLERS_EDGE_PENDING));
        if (pending != null) {
            settings.set(SiteSettings.AI_CRAWLERS_EDGE_PENDING, "", SettingChange.withoutReason());
            auditLog.record(AuditEntry.builder(SiteAuditAction.AI_CRAWLERS_CONFIRM)
                    .target("setting", SiteSettings.AI_CRAWLERS.name())
                    .detail("policy", pending.name())
                    .build());
        }
        return status();
    }

    /**
     * 점검 알림: 앞단 반영을 기다리는 중이면 하나.
     */
    public List<ReviewAlert> alerts() {
        AiCrawlerPolicy pending = pendingPolicy(settings.get(SiteSettings.AI_CRAWLERS_EDGE_PENDING));
        if (pending == null) {
            return List.of();
        }
        return List.of(ReviewAlert.of(SiteReviewAlertType.AI_CRAWLERS_EDGE_PENDING,
                pending == AiCrawlerPolicy.ALLOW ? "allow" : "block"));
    }

    /**
     * 설정 변경을 듣는다({@link Settings#addChangeListener}). AI 크롤러 설정의 적용 값이 달라졌으면 운영자에게 알리고 대기 상태를 남긴다. 앞단 맞추기를 끈 사이트는 아무것도
     * 하지 않는다.
     */
    public void onSettingChanged(SettingChanged change) {
        if (!edgeSync || change.key() != SiteSettings.AI_CRAWLERS) {
            return;
        }
        AiCrawlerPolicy before = effective(change.before());
        AiCrawlerPolicy after = effective(change.after());
        if (before == after) {
            return;
        }
        settings.set(SiteSettings.AI_CRAWLERS_EDGE_PENDING, after.name(), SettingChange.withoutReason());
        opsAlerts.send(ALERT_KIND, MailTemplate.builder(MAIL + "subject")
                .paragraph(MAIL + (after == AiCrawlerPolicy.ALLOW ? "allow" : "block"))
                .fact("kasl.mail.ops.common.at", KstTime.format(clock.instant(), Locale.KOREAN))
                .paragraph(MAIL + "confirm")
                .build());
    }

    private AiCrawlerPolicy effective(@Nullable Object json) {
        return json == null
                ? settings.defaultValue(SiteSettings.AI_CRAWLERS)
                : SiteSettings.AI_CRAWLERS.type()
                        .fromJson(json);
    }

    private static @Nullable AiCrawlerPolicy pendingPolicy(String value) {
        return value.isEmpty() ? null : AiCrawlerPolicy.valueOf(value);
    }
}
