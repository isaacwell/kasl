package dev.isaacwell.kasl.intrusion.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 침해사고 하나 ({@code kasl.intrusion_incident}).
 *
 * @param id
 *            id
 * @param values
 *            관리자가 입력한 값
 * @param status
 *            열림·종결
 * @param closedAt
 *            종결한 시각
 * @param createdByName
 *            등록한 관리자
 * @param createdAt
 *            등록한 시각
 * @param updatedByName
 *            수정한 관리자
 * @param updatedAt
 *            수정한 시각
 * @param version
 *            버전
 * @param privacyIncidents
 *            연결한 유출 사고(id 순서)
 */
public record IntrusionIncident(long id, IntrusionValues values, IncidentStatus status, @Nullable Instant closedAt,
        String createdByName, Instant createdAt, @Nullable String updatedByName, @Nullable Instant updatedAt,
        long version, List<LinkedPrivacyIncident> privacyIncidents) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public IntrusionIncident {
        privacyIncidents = List.copyOf(privacyIncidents);
    }

    /** 신고 기한: 알게 된 때 + {@link ComplianceDefaults#INCIDENT_REPORT_DEADLINE} (법 제48조의3 ①, 시행령 제58조의8 ①). */
    public Instant reportDeadline() {
        return values.reportDeadline();
    }

    /**
     * 피해구제 사항을 제출할 마지막 날 (시행령 제60조의16). 연장받았으면 그 날이고, 아니면 신고한 날(한국 날짜)부터 14일이다. 다른 신고로 갈음했으면 언제부터 세는지 법이 정하지 않아
     * {@code null}이다.
     */
    public @Nullable LocalDate reliefDeadline() {
        return values.reliefExtendedUntil() == null
                ? values.reliefBaseDeadline()
                : values.reliefExtendedUntil();
    }

    /** 이용자에게 통지할 침해사고에 드는 이유 (시행령 제58조의9 ① 1호·2호). 3호는 기준이 없어 운영 주체가 판단한다. */
    public List<NoticeTarget> noticeTargets(Instant now) {
        List<NoticeTarget> targets = new ArrayList<>();
        Instant from = values.outageFrom();
        if (from != null) {
            Instant until = values.outageUntil() == null ? now : values.outageUntil();
            if (!until.isBefore(from.plus(ComplianceDefaults.INCIDENT_USER_NOTICE_MIN_OUTAGE))) {
                targets.add(NoticeTarget.OUTAGE);
            }
        }
        if (values.userInfoImpact() != UserInfoImpact.NONE) {
            targets.add(NoticeTarget.USER_INFO);
        }
        return targets;
    }

    /** 종결하지 못하게 하는 것(화면에 보이는 순서). 비어 있으면 종결할 수 있다. */
    public List<CloseBlocker> closeBlockers() {
        List<CloseBlocker> blockers = new ArrayList<>();
        addIf(blockers, values.occurredNote() == null, CloseBlocker.OCCURRED_NOTE);
        addIf(blockers, values.cause() == null, CloseBlocker.CAUSE);
        addIf(blockers, values.damage() == null, CloseBlocker.DAMAGE);
        addIf(blockers, values.response() == null, CloseBlocker.RESPONSE);
        addIf(blockers, values.outage() == Outage.YES && values.outageUntil() == null, CloseBlocker.OUTAGE_UNTIL);
        addIf(blockers, values.userInfoImpact() == UserInfoImpact.UNKNOWN, CloseBlocker.USER_INFO_IMPACT);
        addIf(blockers, values.userInfoImpact() == UserInfoImpact.PERSONAL && privacyIncidents.isEmpty() && values
                .userInfoNote() == null, CloseBlocker.PRIVACY_INCIDENT_MISSING);
        addIf(blockers, values.reportStatus() == IntrusionReportStatus.PENDING, CloseBlocker.REPORT);
        addIf(blockers, values.reportLate() && values.lateReason() == null, CloseBlocker.LATE_REASON);
        addIf(blockers, values.userNoticeStatus() == UserNoticeStatus.PENDING, CloseBlocker.USER_NOTICE);
        addIf(blockers, values.reliefStatus() == ReliefStatus.PENDING, CloseBlocker.RELIEF);
        addIf(blockers, values.prevention() == null, CloseBlocker.PREVENTION);
        addIf(blockers, privacyIncidents.stream()
                .anyMatch(linked -> linked.status() == IncidentStatus.OPEN), CloseBlocker.PRIVACY_INCIDENT_OPEN);
        return blockers;
    }

    private static void addIf(List<CloseBlocker> blockers, boolean blocked, CloseBlocker blocker) {
        if (blocked) {
            blockers.add(blocker);
        }
    }

    /** 서비스 장애나 기능 중단이 있었는지. */
    public enum Outage {
        /** 있었다. */
        YES,
        /** 없었다. */
        NO
    }

    /** 이용자 정보에 미친 영향. 가능성이 있는 것도 든다(시행령 제58조의9 ① 2호). */
    public enum UserInfoImpact {
        /** 없음. */
        NONE,
        /** 개인정보. */
        PERSONAL,
        /** 개인정보가 아닌 이용자 정보나, 이용자 정보의 유용. */
        OTHER,
        /** 확인 중. */
        UNKNOWN
    }

    /** 이용자 통지. */
    public enum UserNoticeStatus {
        /** 통지했다. */
        NOTIFIED,
        /** 아직 하지 않았다. */
        PENDING,
        /** 다른 법률에 따른 통지로 갈음했다(법 제48조의3 ④ 후단). */
        COVERED,
        /** 통지 대상이 아니다. */
        NOT_REQUIRED
    }

    /** 피해구제 사항 제출. */
    public enum ReliefStatus {
        /** 제출했다. */
        SUBMITTED,
        /** 아직 하지 않았다. */
        PENDING,
        /** 제출하지 않는다. */
        NOT_SUBMITTED
    }

    /** 이용자 통지 대상에 드는 이유. */
    public enum NoticeTarget {
        /** 장애나 기능 중단이 2시간 이상이다(1호). */
        OUTAGE,
        /** 이용자 정보에 영향이 있거나 그 가능성이 있다(2호). */
        USER_INFO
    }

    /** 종결하지 못하게 하는 것. */
    public enum CloseBlocker {
        /** 발생 일시가 없다. */
        OCCURRED_NOTE,
        /** 원인이 없다. */
        CAUSE,
        /** 피해 내용이 없다. */
        DAMAGE,
        /** 대응 현황이 없다. */
        RESPONSE,
        /** 장애가 끝난 일시가 없다. */
        OUTAGE_UNTIL,
        /** 이용자 정보에 미친 영향이 확인 중이다. */
        USER_INFO_IMPACT,
        /** 개인정보에 영향이 있는데 연결한 유출 사고도, 유출 사고로 기록하지 않는 이유도 없다. */
        PRIVACY_INCIDENT_MISSING,
        /** 신고를 아직 하지 않았다. */
        REPORT,
        /** 신고 기한을 넘긴 이유가 없다. */
        LATE_REASON,
        /** 이용자 통지를 아직 하지 않았다. */
        USER_NOTICE,
        /** 피해구제 사항을 아직 제출하지 않았다. */
        RELIEF,
        /** 재발 방지 조치가 없다. */
        PREVENTION,
        /** 연결한 유출 사고가 열려 있다. */
        PRIVACY_INCIDENT_OPEN
    }

    /**
     * 연결한 유출 사고.
     *
     * @param id
     *            유출 사고의 id
     * @param title
     *            사고 이름
     * @param status
     *            열림·종결
     */
    public record LinkedPrivacyIncident(long id, String title, IncidentStatus status) {
    }

    /**
     * 관리자가 입력한 값. 저장소에 넣는 것은 검사를 마친 값이다.
     *
     * @param title
     *            사고 이름
     * @param knownAt
     *            침해사고를 알게 된 때
     * @param knownHow
     *            알게 된 경위
     * @param occurredNote
     *            발생 일시(모르면 추정)
     * @param cause
     *            원인
     * @param damage
     *            피해 내용
     * @param response
     *            대응 현황
     * @param prevention
     *            재발 방지 조치
     * @param outage
     *            서비스 장애나 기능 중단이 있었는지
     * @param outageFrom
     *            장애가 시작된 때
     * @param outageUntil
     *            장애가 끝난 때(이어지고 있으면 비움)
     * @param userInfoImpact
     *            이용자 정보에 미친 영향
     * @param userInfoNote
     *            어떤 정보인지, 또는 유출 사고로 기록하지 않는 이유
     * @param reportStatus
     *            침해사고 신고
     * @param reportedAt
     *            신고한 때
     * @param reportNote
     *            접수번호·갈음한 신고·이유
     * @param followUpReportNote
     *            추가 신고의 메모
     * @param lateReason
     *            신고 기한을 넘긴 이유
     * @param userNoticeStatus
     *            이용자 통지
     * @param userNoticedAt
     *            처음 통지한 때
     * @param userNoticeNote
     *            통지 방법과 글의 요지, 갈음한 통지, 이유
     * @param reliefStatus
     *            피해구제 사항 제출. 신고했거나 갈음했을 때만 있다
     * @param reliefSubmittedOn
     *            제출한 날
     * @param reliefExtendedUntil
     *            연장받은 기한
     * @param reliefNote
     *            제출의 메모·이유
     */
    public record IntrusionValues(String title, Instant knownAt, String knownHow, @Nullable String occurredNote,
            @Nullable String cause, @Nullable String damage, @Nullable String response, @Nullable String prevention,
            Outage outage, @Nullable Instant outageFrom, @Nullable Instant outageUntil, UserInfoImpact userInfoImpact,
            @Nullable String userInfoNote, IntrusionReportStatus reportStatus, @Nullable Instant reportedAt,
            @Nullable String reportNote, @Nullable String followUpReportNote, @Nullable String lateReason,
            UserNoticeStatus userNoticeStatus, @Nullable Instant userNoticedAt, @Nullable String userNoticeNote,
            @Nullable ReliefStatus reliefStatus, @Nullable LocalDate reliefSubmittedOn,
            @Nullable LocalDate reliefExtendedUntil, @Nullable String reliefNote) {

        /** 신고 기한. */
        Instant reportDeadline() {
            return knownAt.plus(ComplianceDefaults.INCIDENT_REPORT_DEADLINE);
        }

        /** 신고가 기한을 넘겼는지. */
        boolean reportLate() {
            return reportedAt != null && reportedAt.isAfter(reportDeadline());
        }

        /** 연장받지 않았을 때의 제출 기한. 신고한 때가 없으면(갈음 등) {@code null}. */
        @Nullable
        LocalDate reliefBaseDeadline() {
            return reportedAt == null
                    ? null
                    : LocalDate.ofInstant(reportedAt, KstTime.ZONE)
                            .plus(ComplianceDefaults.INCIDENT_RELIEF_SUBMISSION_DEADLINE);
        }

        /** 유출 사고에 적혀 있던 침해사고 신고를 넣은 값. 피해구제 사항 제출은 "아직 안 함"에서 시작한다. */
        IntrusionValues withReport(IntrusionReportStatus status, @Nullable Instant at, @Nullable String note,
                @Nullable String late) {
            return new IntrusionValues(title, knownAt, knownHow, occurredNote, cause, damage, response, prevention,
                    outage,
                    outageFrom, outageUntil, userInfoImpact, userInfoNote, status, at, note, followUpReportNote,
                    lateReason == null ? late : lateReason, userNoticeStatus, userNoticedAt, userNoticeNote,
                    status == IntrusionReportStatus.REPORTED || status == IntrusionReportStatus.COVERED
                            ? ReliefStatus.PENDING
                            : null,
                    null, null, null);
        }
    }
}
