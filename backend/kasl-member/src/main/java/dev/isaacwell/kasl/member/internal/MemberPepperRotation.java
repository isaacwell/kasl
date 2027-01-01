package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 회원 비밀번호 페퍼를 변경한 뒤의 일: 필요한 예전 페퍼가 설정에 있는지 시작할 때 보고, 예전 페퍼를 지워도 되는 때를 운영자에게 알린다.
 *
 * <p>
 * 해시는 비밀번호를 알아야 다시 만들 수 있어 앱이 스스로 옮기지 못하고, 회원이 비밀번호로 로그인할 때 한 명씩 지금 페퍼로 바뀐다. 그래서 오래 로그인하지 않는 회원이 있으면 예전 페퍼를 지울 때가 오지 않을
 * 수 있다. 그때 기다릴지, 남은 회원이 비밀번호를 재설정하게 하고 지울지는 운영자가 고른다: 남은 회원과 오래 로그인하지 않은 회원의 수를 알려 주고, 지우기로 한 것은 설정에 적게 한다
 * ({@code kasl.member.abandoned-pepper-ids}). 적지 않고 지우면 시작을 막는다.
 */
public class MemberPepperRotation {

    /** 지워도 된다고 다시 알리는 간격. */
    static final Duration REMOVABLE_INTERVAL = Duration.ofDays(7);

    /** 남은 회원의 수를 다시 알리는 간격. 회원이 로그인해야 줄어들므로 자주 알려도 할 일이 없다. */
    static final Duration REMAINING_INTERVAL = Duration.ofDays(30);

    /** 이 기간 넘게 로그인하지 않은 회원을 따로 센다. 기다려도 줄지 않을 회원을 가늠하는 값이다(제품의 기준이라 법정 값이 아니다). */
    static final Duration LONG_ABSENT = Duration.ofDays(90);

    private static final Duration ALERT_SLACK = Duration.ofHours(1);

    static final String REMOVABLE_KIND = "member-pepper-removable";

    static final String REMAINING_KIND = "member-pepper-remaining";

    private static final String ACTOR = "member-pepper";

    private static final String DETAIL_IDS = "pepper_ids";

    private static final Logger log = LoggerFactory.getLogger(MemberPepperRotation.class);

    private final PasswordHasher hasher;

    private final Map<String, String> labels;

    private final Set<String> abandonedIds;

    private final JdbcClient jdbcClient;

    private final AuditLog auditLog;

    private final Supplier<@Nullable RepeatedOpsAlerts> opsAlerts;

    private final Clock clock;

    /**
     * @param hasher
     *            회원 비밀번호의 해시(설정에 있는 페퍼의 지문)
     * @param labels
     *            예전 페퍼의 지문마다 설정의 라벨
     * @param abandonedIds
     *            더 두지 않기로 한 예전 페퍼의 지문
     * @param jdbcClient
     *            DB
     * @param auditLog
     *            감사 로그
     * @param opsAlerts
     *            운영 알림 메일. 없으면 알리지 않는다
     * @param clock
     *            현재 시각의 출처
     */
    public MemberPepperRotation(PasswordHasher hasher, Map<String, String> labels, Collection<String> abandonedIds,
            JdbcClient jdbcClient, AuditLog auditLog, Supplier<@Nullable RepeatedOpsAlerts> opsAlerts, Clock clock) {
        this.hasher = hasher;
        this.labels = Map.copyOf(labels);
        this.abandonedIds = Set.copyOf(abandonedIds);
        this.jdbcClient = jdbcClient;
        this.auditLog = auditLog;
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /**
     * 앱을 시작할 때 설정에 없는 페퍼로 저장한 비밀번호가 남아 있는지 본다. 더 두지 않기로 적은 페퍼면 막지 않고 로그와 감사 기록에 남긴다.
     *
     * @param production
     *            운영 환경인지. 개발 환경에서는 막지 않고 경고만 한다
     * @throws IllegalStateException
     *             운영 환경에서 설정에 없는 페퍼로 저장한 비밀번호가 남아 있을 때
     */
    public void checkAtStart(boolean production) {
        Map<String, Remaining> counts = count();
        log.info("회원 비밀번호 페퍼: {}", describe(counts));
        List<String> problems = new ArrayList<>();
        counts.forEach((pepperId, remaining) -> {
            if (hasher.pepperIds()
                    .contains(pepperId)) {
                return;
            }
            if (pepperId.isEmpty()) {
                log.warn("저장 형식을 알 수 없어 확인할 수 없는 비밀번호를 가진 회원이 {}명 있습니다. 그 회원은 비밀번호를 재설정해야 합니다",
                        remaining.members());
            } else if (abandonedIds.contains(pepperId)) {
                log.warn("더 두지 않기로 한 예전 페퍼(지문 {})로 저장한 비밀번호를 가진 회원이 {}명 있습니다. 그 회원은 비밀번호를 재설정해야 로그인할 수 있습니다",
                        pepperId, remaining.members());
                auditLog.recordInNewTransaction(AuditEntry.builder(MemberAuditAction.PEPPER_ABANDONED)
                        .actor(AuditActor.system(ACTOR))
                        .detail(DETAIL_IDS, List.of(pepperId))
                        .detail("count", remaining.members())
                        .build());
            } else {
                problems.add("지문 " + pepperId + "의 예전 페퍼로 저장한 비밀번호를 가진 회원이 " + remaining.members() + "명 있습니다.");
            }
        });
        if (problems.isEmpty()) {
            return;
        }
        String message = String.join("\n", problems) + "\n지금 설정된 페퍼: " + describe(null)
                + ".\n그 페퍼를 kasl.member.previous-peppers.<라벨>로 추가하세요. 값을 분실했거나 그 회원들이 비밀번호를 재설정하게 하려면 "
                + "운영자 설명서 \"비밀 값 넣기와 변경하기\"의 \"예전 페퍼를 지우는 때\"를 보세요.";
        if (production) {
            throw new IllegalStateException(message);
        }
        log.warn("{}", message);
    }

    /**
     * 예약 실행(매일 03:40): {@link #alert()}를 잠금 안에서 부른다.
     */
    @Scheduled(cron = "0 40 3 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "kasl.member.pepper.alert", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void runAlert() {
        alert();
    }

    /**
     * 매일 03:40: 예전 페퍼로 저장한 비밀번호가 남아 있지 않으면 지워도 된다고, 남아 있으면 몇 명인지 운영자에게 알린다. 설정에 예전 페퍼가 없으면 아무것도 조회하지 않는다.
     */
    public void alert() {
        List<String> previous = previousIds();
        RepeatedOpsAlerts alerts = opsAlerts.get();
        if (previous.isEmpty() || alerts == null || !alerts.enabled()) {
            return;
        }
        Map<String, Remaining> counts = count();
        String at = KstTime.format(clock.instant(), Locale.KOREAN);
        List<String> removable = previous.stream()
                .filter(id -> !counts.containsKey(id))
                .toList();
        if (!removable.isEmpty()) {
            String mail = "kasl.mail.ops." + REMOVABLE_KIND + ".";
            alerts.sendIfDue(MemberAuditAction.PEPPER_REMOVABLE_ALERT, ACTOR, REMOVABLE_KIND, REMOVABLE_INTERVAL,
                    ALERT_SLACK, MailTemplate.builder(mail + "subject")
                            .paragraph(mail + "body")
                            .fact("kasl.mail.ops.common.at", at)
                            .fact(mail + "peppers", withLabels(removable))
                            .paragraph(mail + "action")
                            .build(),
                    Map.of(DETAIL_IDS, removable));
        }
        List<String> remaining = previous.stream()
                .filter(counts::containsKey)
                .toList();
        if (!remaining.isEmpty()) {
            long members = 0;
            long longAbsent = 0;
            for (String id : remaining) {
                Remaining left = counts.getOrDefault(id, Remaining.NONE);
                members += left.members();
                longAbsent += left.longAbsent();
            }
            String mail = "kasl.mail.ops." + REMAINING_KIND + ".";
            Map<String, Object> details = new LinkedHashMap<>();
            details.put(DETAIL_IDS, remaining);
            details.put("count", members);
            details.put("long_absent", longAbsent);
            alerts.sendIfDue(MemberAuditAction.PEPPER_REMAINING_ALERT, ACTOR, REMAINING_KIND, REMAINING_INTERVAL,
                    ALERT_SLACK, MailTemplate.builder(mail + "subject")
                            .paragraph(mail + "body")
                            .fact("kasl.mail.ops.common.at", at)
                            .fact(mail + "peppers", withLabels(remaining))
                            .fact(mail + "count", String.valueOf(members))
                            .fact(mail + "long-absent", String.valueOf(longAbsent))
                            .paragraph(mail + "action")
                            .paragraph(mail + "choice")
                            .build(),
                    details);
        }
    }

    /** 페퍼의 지문마다 그 페퍼로 저장한 비밀번호를 가진 회원 수. 저장 형식이 아닌 것은 빈 글 아래에 센다. */
    private Map<String, Remaining> count() {
        Map<String, Remaining> counts = new TreeMap<>();
        jdbcClient.sql("""
                SELECT CASE WHEN password_hash ~ '^[{]argon2id-p[0-9a-f]{8}[}].' THEN substr(password_hash, 12, 8)
                            ELSE '' END AS pepper_id,
                       count(*) AS members,
                       count(CASE WHEN COALESCE(last_login_at, email_verified_at) < :before THEN 1 END) AS long_absent
                  FROM kasl.member
                 WHERE password_hash IS NOT NULL
                 GROUP BY 1
                """)
                .param("before", Timestamp.from(clock.instant()
                        .minus(LONG_ABSENT)))
                .query(result -> {
                    counts.put(result.getString("pepper_id"), new Remaining(result.getLong("members"), result.getLong(
                            "long_absent")));
                });
        return counts;
    }

    private List<String> previousIds() {
        return hasher.pepperIds()
                .stream()
                .filter(id -> !id.equals(hasher.pepperId()))
                .toList();
    }

    /** "지금 3fa91c02, 예전 [b7e410aa(20261224): 남은 회원 15명]". 수를 주지 않으면 지문만. */
    private String describe(@Nullable Map<String, Remaining> counts) {
        String previous = previousIds().stream()
                .map(id -> {
                    if (counts == null) {
                        return withLabel(id);
                    }
                    Remaining left = counts.get(id);
                    return withLabel(id) + ": " + (left == null
                            ? "남은 회원 없음, 삭제해도 됩니다"
                            : "남은 회원 " + left.members() + "명");
                })
                .collect(Collectors.joining(", "));
        return "지금 " + hasher.pepperId() + ", 예전 " + (previous.isEmpty() ? "없음" : "[" + previous + "]");
    }

    private String withLabels(List<String> ids) {
        return ids.stream()
                .map(this::withLabel)
                .collect(Collectors.joining(", "));
    }

    private String withLabel(String id) {
        String label = labels.get(id);
        return label == null ? id : id + "(" + label + ")";
    }

    /** 남은 회원 수와 그 가운데 오래 로그인하지 않은 회원 수. */
    private record Remaining(long members, long longAbsent) {

        private static final Remaining NONE = new Remaining(0, 0);
    }
}
