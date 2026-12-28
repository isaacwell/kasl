package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.moderation.ReportLookup;
import dev.isaacwell.kasl.retention.RetentionHolds;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/**
 * 장기 미이용 자동 파기에서 건너뛰는 회원과 그 알림.
 *
 * <ul>
 * <li><b>처리 중인 신고의 당사자</b>: 신고한 회원이거나 신고된 글을 쓴 회원은 신고가 끝날 때까지 자동으로 파기하지 않는다. 파기하면 신고와 글에서 회원과의 연결이 끊기고 조치를 알릴 주소가 사라진다.
 * 신고가 끝나면 다음 실행이 파기한다(안내는 이미 받았다).
 * <li><b>정지된 회원</b>: 관리자가 정지했거나 복원 뒤 다시 적용이 정지한 회원은 자동으로 파기하지 않고 장기 미이용 안내 메일도 보내지 않는다. 정지는 관리자가 풀거나 탈퇴 처리해야 끝나는 상태이고,
 * 정지된 회원은 로그인할 수 없어 안내를 받아도 파기를 막을 방법이 없다.
 * </ul>
 *
 * <p>
 * 둘 다 지우지 않고 <b>알린다</b>: 점검 알림이 뜨고, 운영 알림을 받는 사람을 설정한 사이트에는 남아 있는 동안 {@link #MAIL_INTERVAL}마다 운영 알림 메일을 보낸다(건수와 날수만,
 * 회원의 정보는 넣지 않는다). 법이 정한 값이 아니라 KASL이 고른 값이라 {@code ComplianceDefaults}가 아니라 여기에 둔다.
 */
public class MemberDormantHolds {

    /** 남아 있는 동안 운영 알림 메일을 다시 보내는 간격. */
    public static final Duration MAIL_INTERVAL = Duration.ofDays(7);

    /** 운영 알림 메일의 종류: 신고 처리 중이라 파기를 미룬 회원. 메일 종류는 {@code ops.member-purge-held-report}다. */
    public static final String REPORT_HELD_KIND = "member-purge-held-report";

    /** 운영 알림 메일의 종류: 오래 이용하지 않은 정지 회원. 메일 종류는 {@code ops.member-suspended-dormant}다. */
    public static final String SUSPENDED_KIND = "member-suspended-dormant";

    /** 장기 미이용 작업은 하루에 한 번 돈다. 실행 시각이 조금 앞당겨져도 그날 보내도록, 이만큼 일찍 "간격이 지났다"고 본다. */
    private static final Duration SLACK = Duration.ofHours(1);

    private static final String REPORT_HELD_MAIL = "kasl.mail.ops.member-purge-held-report.";

    private static final String SUSPENDED_MAIL = "kasl.mail.ops.member-suspended-dormant.";

    private final MemberRepository members;

    private final Supplier<@Nullable ReportLookup> reports;

    private final Supplier<@Nullable RetentionHolds> retentionHolds;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final MemberProperties properties;

    private final Clock clock;

    /**
     * @param members
     *            회원 저장소
     * @param reports
     *            신고 조회. 쓸 때 꺼낸다. 신고 모듈이 꺼진 실행 모드에서는 {@code null}을 낸다
     * @param retentionHolds
     *            자동 삭제 보류. 쓸 때 꺼낸다. 없으면 보류가 없는 것으로 본다
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다(점검 알림은 뜬다)
     * @param properties
     *            설정
     * @param clock
     *            현재 시각의 출처
     */
    public MemberDormantHolds(MemberRepository members, Supplier<@Nullable ReportLookup> reports,
            Supplier<@Nullable RetentionHolds> retentionHolds, @Nullable RepeatedOpsAlerts opsAlerts,
            MemberProperties properties, Clock clock) {
        this.retentionHolds = retentionHolds;
        this.members = members;
        this.reports = reports;
        this.opsAlerts = opsAlerts;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 처리 중인 신고의 당사자인 회원(신고한 회원, 신고된 글을 쓴 회원). 장기 미이용 파기가 건너뛴다.
     */
    public Set<Long> reportParties() {
        ReportLookup lookup = reports.get();
        return lookup == null ? Set.of() : lookup.pendingPartyMemberIds();
    }

    /**
     * 회원의 정보를 저절로 지우는 작업을 돌린다. 넘겨주는 것은 근거가 "기타"인 자동 삭제 보류가 걸린 회원이다 (코어 {@code RetentionHolds}. 영장·법령 근거의 보류는 걸 때 사본을 떠
     * 두어 세지 않는다). 회원을 자동으로 파기하는 모든 작업(장기 미이용, 처리하지 않은 승인 신청, 보호자 동의 기한)과 로그인 IP 기록의 정리가 건너뛴다. 보류가 끝나면 다음 실행이 평소처럼 파기한다.
     * 본인의 탈퇴와 관리자의 강제 탈퇴는 막지 않는다. 백업에서 복원한 뒤 며칠은 사라진 보류를 다시 등록할 시간을 두느라 작업을 부르지 않는다.
     *
     * @return 지운 수. 쉬는 동안에는 0
     */
    public int autoDelete(ToIntFunction<Set<Long>> deletion) {
        RetentionHolds holds = retentionHolds.get();
        return holds == null
                ? deletion.applyAsInt(Set.of())
                : holds.autoDelete(held -> deletion.applyAsInt(held.heldIds(MemberFeature.MEMBER_TYPE)));
    }

    /**
     * 장기 미이용 파기의 때가 됐지만 처리 중인 신고의 당사자라 파기를 미룬 회원의 수. 장기 미이용 파기를 끈 사이트에서는 0이다.
     */
    public int reportHeldCount() {
        MemberProperties.Dormant dormant = properties.dormant();
        if (!dormant.enabled()) {
            return 0;
        }
        Instant noticedBefore = KstTime.toDateTime(clock.instant())
                .minus(dormant.notice())
                .toInstant();
        return members.countDormantNoticedBefore(noticedBefore, reportParties());
    }

    /**
     * 장기 미이용 기간이 지나도록 이용하지 않은 정지 회원. 정지되지 않았다면 이미 파기됐을 회원이다. 장기 미이용 파기를 끈 사이트에서는 없다.
     */
    public SuspendedDormant suspendedDormant() {
        MemberProperties.Dormant dormant = properties.dormant();
        if (!dormant.enabled()) {
            return new SuspendedDormant(0, 0);
        }
        Instant now = clock.instant();
        MemberRepository.InactiveSuspended inactive = members.inactiveSuspended(KstTime.toDateTime(now)
                .minus(dormant.period())
                .toInstant());
        Instant oldest = inactive.oldest();
        return new SuspendedDormant(inactive.count(), oldest == null
                ? 0
                : (int) Duration.between(oldest, now)
                        .toDays());
    }

    /**
     * 파기를 미룬 회원이 있으면 운영 알림 메일로 알린다. 처음 생겼을 때 한 번, 그 뒤로는 남아 있는 동안 {@link #MAIL_INTERVAL}마다 한 번이다(감사 기록
     * {@code member.purge-held-alert}·{@code member.suspended-dormant-alert}의 발송 시각으로 판단한다). 장기 미이용 작업이 날마다 부른다.
     *
     * @return 이번에 보낸 알림의 수(0~2)
     */
    public int alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return 0;
        }
        int sent = 0;
        String at = KstTime.format(clock.instant(), Locale.KOREAN);
        int held = reportHeldCount();
        if (held > 0 && alerts.sendIfDue(MemberAuditAction.PURGE_HELD_ALERT, "member-purge-held-alert",
                REPORT_HELD_KIND, MAIL_INTERVAL, SLACK, MailTemplate.builder(REPORT_HELD_MAIL + "subject")
                        .paragraph(REPORT_HELD_MAIL + "body")
                        .fact("kasl.mail.ops.common.at", at)
                        .fact(REPORT_HELD_MAIL + "count", String.valueOf(held))
                        .paragraph(REPORT_HELD_MAIL + "action")
                        .build(),
                Map.of("count", held))) {
            sent++;
        }
        SuspendedDormant suspended = suspendedDormant();
        if (suspended.count() > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("count", suspended.count());
            details.put("oldestDays", suspended.oldestDays());
            if (alerts.sendIfDue(MemberAuditAction.SUSPENDED_DORMANT_ALERT, "member-suspended-dormant-alert",
                    SUSPENDED_KIND, MAIL_INTERVAL, SLACK, MailTemplate.builder(SUSPENDED_MAIL + "subject")
                            .paragraph(SUSPENDED_MAIL + "body")
                            .fact("kasl.mail.ops.common.at", at)
                            .fact(SUSPENDED_MAIL + "count", String.valueOf(suspended.count()))
                            .fact(SUSPENDED_MAIL + "oldest-days", String.valueOf(suspended.oldestDays()))
                            .paragraph(SUSPENDED_MAIL + "action")
                            .build(),
                    details)) {
                sent++;
            }
        }
        return sent;
    }

    /**
     * 오래 이용하지 않은 정지 회원의 요약.
     *
     * @param count
     *            장기 미이용 기간이 지나도록 이용하지 않은 정지 회원의 수
     * @param oldestDays
     *            그 가운데 가장 오래된 마지막 이용이 지난 날수
     */
    public record SuspendedDormant(int count, int oldestDays) {
    }
}
