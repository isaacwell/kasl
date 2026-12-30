package dev.isaacwell.kasl.intrusion.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.CloseBlocker;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.IntrusionValues;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.Outage;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.ReliefStatus;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.UserInfoImpact;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.UserNoticeStatus;
import dev.isaacwell.kasl.intrusion.internal.PrivacyIncidentLinks.ClearedReport;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.privacy.PrivacyHoldLinks;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 침해사고 기록 (정보통신망법 제48조의3·제48조의4·제48조의10, 시행령 제58조의8·제58조의9·제60조의16).
 *
 * <p>
 * 신고 기한(24시간)과 피해구제 사항의 제출 기한(신고한 날부터 14일)을 계산한다. 이용자 통지는 "지체 없이"라 기한을 세지 않고 통지 대상인지만 보인다. 침해사고인지, 다른 통지가 이 통지를 갈음하는지는
 * 운영 주체가 판단하므로 선택지를 제한하지 않고 이유를 받는다. 개인정보가 유출된 사고는 유출 사고 기록과 연결한다: 연결하면 침해사고 신고는 여기에서만 관리한다.
 */
public class IntrusionIncidents {

    /** 감사 로그의 대상 종류. */
    public static final String INCIDENT_TYPE = "intrusion-incident";

    /** 신고하지 않은 사고를 다시 알리는 간격 (KASL 값). 유출 신고 알림과 같다. */
    public static final Duration ALERT_INTERVAL = Duration.ofHours(6);

    /** 운영 알림 메일의 종류. */
    public static final String ALERT_KIND = "intrusion-incident-report";

    /** 침해사고를 신고하는 한국인터넷진흥원 보호나라. */
    private static final String REPORT_SITE = "https://www.boho.or.kr";

    private static final String ERROR = "kasl.intrusion.error.";

    private final IntrusionIncidentRepository repository;

    private final PrivacyIncidentLinks privacyLinks;

    private final AuditLog auditLog;

    private final AuditContextProvider contextProvider;

    private final TransactionTemplate transaction;

    private final Supplier<PrivacyHoldLinks> holds;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Period retention;

    private final Clock clock;

    /**
     * @param repository
     *            침해사고의 저장소
     * @param privacyLinks
     *            유출 사고와의 연결
     * @param auditLog
     *            감사 로그
     * @param contextProvider
     *            지금 요청의 행위자
     * @param transaction
     *            트랜잭션
     * @param holds
     *            백업에서 복원한 뒤 자동 파기를 쉬는지 묻는 자리. 사용할 때마다 꺼낸다
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다
     * @param retention
     *            처리를 마친 기록을 두는 기간(사이트가 선택한 값)
     * @param clock
     *            현재 시각의 출처
     */
    public IntrusionIncidents(IntrusionIncidentRepository repository, PrivacyIncidentLinks privacyLinks,
            AuditLog auditLog, AuditContextProvider contextProvider, TransactionTemplate transaction,
            Supplier<PrivacyHoldLinks> holds, @Nullable RepeatedOpsAlerts opsAlerts, Period retention, Clock clock) {
        this.repository = repository;
        this.privacyLinks = privacyLinks;
        this.auditLog = auditLog;
        this.contextProvider = contextProvider;
        this.transaction = transaction;
        this.holds = holds;
        this.opsAlerts = opsAlerts;
        this.retention = retention;
        this.clock = clock;
    }

    /** 종결한 기록을 두는 햇수: 사이트가 선택한 값. */
    public int retentionYears() {
        return retention.getYears();
    }

    // ---- 조회 ----

    /** 사고 하나. */
    public Optional<IntrusionIncident> find(long id) {
        return repository.find(id);
    }

    /** 사고 목록(알게 된 때 최근 것부터). 상태를 주면 그 상태인 것만. */
    public List<IntrusionIncident> list(@Nullable IncidentStatus status, long offset, int limit) {
        return repository.list(status, offset, limit);
    }

    /** 사고의 수. */
    public long count(@Nullable IncidentStatus status) {
        return repository.count(status);
    }

    // ---- 등록과 수정 ----

    /**
     * 침해사고를 등록한다. 유출 사고에서 만들면 그 유출 사고와 연결하고, 유출 사고의 침해사고 신고 값은 비운다. 화면이 그 값을 채워 보였으므로 신고는 이 입력이 정한다. 감사 로그
     * {@code intrusion.incident.open}.
     *
     * @throws InvalidInputException
     *             빠졌거나 맞지 않는 값(400)
     * @throws ConflictException
     *             유출 사고를 연결할 수 없을 때(409)
     */
    public IntrusionIncident open(IntrusionForm form, @Nullable PrivacyRef privacyIncident) {
        Instant now = clock.instant();
        IntrusionValues values = check(form, now);
        String recorder = recorder();
        Long id = transaction.execute(status -> {
            long created = repository.insert(values, recorder, now);
            auditLog.record(entry(IntrusionAuditAction.OPEN, created, values).build());
            if (privacyIncident != null) {
                ClearedReport cleared = privacyLinks.link(privacyIncident.id(), privacyIncident.version(), created,
                        recorder, now);
                recordLink(created, privacyIncident.id(), false, cleared.settled() && !sameReport(cleared, values)
                        ? cleared
                        : null);
            }
            return created;
        });
        return find(Objects.requireNonNull(id)).orElseThrow();
    }

    /**
     * 열린 침해사고의 기록을 수정한다. 신고·이용자 통지·피해구제 사항 제출이 변경되면 그 감사 기록도 따로 남긴다.
     *
     * @throws ConflictException
     *             종결했거나 버전이 맞지 않을 때(409)
     */
    public IntrusionIncident update(long id, IntrusionForm form, long version) {
        Instant now = clock.instant();
        String recorder = recorder();
        transaction.executeWithoutResult(status -> {
            IntrusionValues before = lockOpen(id, version).values();
            IntrusionValues values = check(form, now);
            repository.update(id, values, recorder, now);
            auditLog.record(entry(IntrusionAuditAction.UPDATE, id, values).build());
            if (before.reportStatus() != values.reportStatus() || !Objects.equals(before.reportedAt(), values
                    .reportedAt())) {
                auditLog.record(target(IntrusionAuditAction.REPORT, id)
                        .detail("report_status", name(values.reportStatus()))
                        .detail("reported_at", text(values.reportedAt()))
                        .detail("note_recorded", values.reportNote() != null)
                        .build());
            }
            if (before.userNoticeStatus() != values.userNoticeStatus() || !Objects.equals(before.userNoticedAt(),
                    values.userNoticedAt())) {
                auditLog.record(target(IntrusionAuditAction.NOTICE, id)
                        .detail("user_notice_status", name(values.userNoticeStatus()))
                        .detail("user_noticed_at", text(values.userNoticedAt()))
                        .detail("note_recorded", values.userNoticeNote() != null)
                        .build());
            }
            if (before.reliefStatus() != values.reliefStatus() || !Objects.equals(before.reliefSubmittedOn(), values
                    .reliefSubmittedOn()) || !Objects.equals(before.reliefExtendedUntil(), values
                            .reliefExtendedUntil())) {
                auditLog.record(target(IntrusionAuditAction.RELIEF, id)
                        .detail("relief_status", name(values.reliefStatus()))
                        .detail("relief_submitted_on", text(values.reliefSubmittedOn()))
                        .detail("relief_extended_until", text(values.reliefExtendedUntil()))
                        .detail("note_recorded", values.reliefNote() != null)
                        .build());
            }
        });
        return find(id).orElseThrow();
    }

    /**
     * 이미 있는 유출 사고와 연결한다. 이 기록의 신고가 "아직 안 함"이고 유출 사고에 신고 기록이 있으면 그 값을 옮긴다. 둘 다 있으면 이 기록의 값을 두고 유출 사고의 값은 감사 로그에 남긴다. 감사
     * 로그 {@code intrusion.incident.link}.
     *
     * @throws ConflictException
     *             종결했거나, 유출 사고를 연결할 수 없거나, 버전이 맞지 않을 때(409)
     */
    public IntrusionIncident link(long id, long version, PrivacyRef privacyIncident) {
        Instant now = clock.instant();
        String recorder = recorder();
        transaction.executeWithoutResult(status -> {
            IntrusionValues values = lockOpen(id, version).values();
            ClearedReport cleared = privacyLinks.link(privacyIncident.id(), privacyIncident.version(), id, recorder,
                    now);
            IntrusionReportStatus report = cleared.status();
            boolean move = report != null && cleared.settled() && values
                    .reportStatus() == IntrusionReportStatus.PENDING;
            // 옮길 것이 없어도 버전을 올린다: 연결한 줄 모르는 화면이 종결하지 않게 한다
            repository.update(id, move && report != null
                    ? values.withReport(report, cleared.reportedAt(), cleared.note(), cleared.lateReason())
                    : values, recorder, now);
            recordLink(id, privacyIncident.id(), move, cleared.settled() && !move && !sameReport(cleared, values)
                    ? cleared
                    : null);
        });
        return find(id).orElseThrow();
    }

    private static boolean sameReport(ClearedReport cleared, IntrusionValues values) {
        return cleared.status() == values.reportStatus() && Objects.equals(cleared.reportedAt(), values.reportedAt())
                && Objects.equals(cleared.note(), values.reportNote());
    }

    private void recordLink(long id, long privacyIncidentId, boolean moved, @Nullable ClearedReport discarded) {
        AuditEntry.Builder entry = target(IntrusionAuditAction.LINK, id)
                .detail("privacy_incident", privacyIncidentId)
                .detail("report_moved", moved);
        if (discarded != null) {
            entry.detail("discarded_report_status", name(discarded.status()))
                    .detail("discarded_reported_at", text(discarded.reportedAt()))
                    .detail("discarded_report_note", discarded.note());
        }
        auditLog.record(entry.build());
    }

    // ---- 종결과 다시 열기 ----

    /**
     * 침해사고를 종결한다. 남은 것({@link IntrusionIncident#closeBlockers()})이 없어야 한다. 감사 로그 {@code intrusion.incident.close}.
     *
     * @throws ConflictException
     *             남은 것이 있거나, 이미 종결했거나, 버전이 맞지 않을 때(409)
     */
    public IntrusionIncident close(long id, long version) {
        Instant now = clock.instant();
        String recorder = recorder();
        transaction.executeWithoutResult(status -> {
            IntrusionIncident incident = lockOpen(id, version);
            List<CloseBlocker> blockers = incident.closeBlockers();
            if (!blockers.isEmpty()) {
                throw new ConflictException(ERROR + "close-blocked");
            }
            repository.changeStatus(id, now, recorder, now);
            auditLog.record(target(IntrusionAuditAction.CLOSE, id)
                    .detail("late", incident.values()
                            .reportLate())
                    .detail("privacy_incidents", incident.privacyIncidents()
                            .size())
                    .build());
        });
        return find(id).orElseThrow();
    }

    /**
     * 종결한 침해사고를 다시 연다. 보관 기간은 다시 종결한 때부터 계산한다. 감사 로그 {@code intrusion.incident.reopen}.
     *
     * @throws ConflictException
     *             종결하지 않았거나 버전이 맞지 않을 때(409)
     */
    public IntrusionIncident reopen(long id, long version) {
        Instant now = clock.instant();
        String recorder = recorder();
        transaction.executeWithoutResult(status -> {
            IntrusionIncident incident = repository.lock(id)
                    .orElseThrow(NotFoundException::new);
            if (incident.status() != IncidentStatus.CLOSED) {
                throw new ConflictException(ERROR + "reopen-open");
            }
            requireVersion(incident, version);
            repository.changeStatus(id, null, recorder, now);
            auditLog.record(target(IntrusionAuditAction.REOPEN, id)
                    .detail("closed_at", text(incident.closedAt()))
                    .build());
        });
        return find(id).orElseThrow();
    }

    private IntrusionIncident lockOpen(long id, long version) {
        IntrusionIncident incident = repository.lock(id)
                .orElseThrow(NotFoundException::new);
        if (incident.status() != IncidentStatus.OPEN) {
            throw new ConflictException(ERROR + "closed");
        }
        requireVersion(incident, version);
        return incident;
    }

    private static void requireVersion(IntrusionIncident incident, long version) {
        if (incident.version() != version) {
            throw new ConflictException();
        }
    }

    // ---- 알림 ----

    /** 열린 침해사고의 신고와 후속 조치(이용자 통지, 피해구제 사항 제출)의 요약. */
    public Due due() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, KstTime.ZONE);
        int reportPending = 0;
        int reportOverdue = 0;
        Instant reportEarliest = null;
        int noticePending = 0;
        int reliefPending = 0;
        int reliefOverdue = 0;
        LocalDate reliefEarliest = null;
        int reliefUndated = 0;
        for (IntrusionIncident incident : repository.open()) {
            IntrusionValues values = incident.values();
            if (values.reportStatus() == IntrusionReportStatus.PENDING) {
                Instant deadline = incident.reportDeadline();
                if (deadline.isBefore(now)) {
                    reportOverdue++;
                } else {
                    reportPending++;
                }
                reportEarliest = reportEarliest == null || deadline.isBefore(reportEarliest)
                        ? deadline
                        : reportEarliest;
            }
            if (values.userNoticeStatus() == UserNoticeStatus.PENDING && !incident.noticeTargets(now)
                    .isEmpty()) {
                noticePending++;
            }
            if (values.reliefStatus() == ReliefStatus.PENDING) {
                LocalDate deadline = incident.reliefDeadline();
                if (deadline == null) {
                    reliefUndated++;
                } else {
                    if (deadline.isBefore(today)) {
                        reliefOverdue++;
                    } else {
                        reliefPending++;
                    }
                    reliefEarliest = reliefEarliest == null || deadline.isBefore(reliefEarliest)
                            ? deadline
                            : reliefEarliest;
                }
            }
        }
        return new Due(reportPending, reportOverdue, reportEarliest, noticePending, reliefPending, reliefOverdue,
                reliefEarliest, reliefUndated);
    }

    /**
     * 신고하지 않은 열린 침해사고가 있으면 운영 알림 메일을 {@link #ALERT_INTERVAL}마다 보낸다. 예약 작업이 부른다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return false;
        }
        Due due = due();
        Instant earliest = due.reportEarliest();
        if (earliest == null) {
            return false;
        }
        int pending = due.reportPending() + due.reportOverdue();
        MailTemplate template = MailTemplate.builder("kasl.mail.ops.intrusion-incident-report.subject")
                .paragraph("kasl.mail.ops.intrusion-incident-report.body", pending, KstTime.format(earliest,
                        Locale.KOREAN))
                .paragraph("kasl.mail.ops.intrusion-incident-report.place", REPORT_SITE)
                .build();
        return alerts.sendIfDue(IntrusionAuditAction.REPORT_ALERT, "intrusion-incident-alert", ALERT_KIND,
                ALERT_INTERVAL, Duration.ofMinutes(10), template, Map.of("pending", pending));
    }

    // ---- 파기 ----

    /**
     * 자동 파기: 종결 뒤 사이트가 선택한 기간이 지난 기록을 지우고 감사 로그 {@code intrusion.incident.purge}에 건수를 남긴다. 연결한 유출 사고가 남아 있으면 지우지 않는다.
     */
    public long purgeExpired() {
        if (holds.get()
                .autoDeletionPaused()) {
            // 백업에서 복원한 뒤 며칠: 사라진 보류를 다시 등록할 때까지 쉰다
            return 0;
        }
        Instant cutoff = ZonedDateTime.ofInstant(clock.instant(), KstTime.ZONE)
                .minus(retention)
                .toInstant();
        Integer deleted = transaction.execute(status -> {
            int count = repository.deleteClosedBefore(cutoff);
            if (count > 0) {
                auditLog.record(AuditEntry.builder(IntrusionAuditAction.PURGE)
                        .actor(AuditActor.system("intrusion-purge"))
                        .channel(AuditChannel.SYSTEM)
                        .detail("count", count)
                        .detail("retention", retention.toString())
                        .build());
            }
            return count;
        });
        return deleted == null ? 0 : deleted;
    }

    // ---- 입력 검사 ----

    private static IntrusionValues check(IntrusionForm form, Instant now) {
        String title = requireText(form.title(), "title", 200);
        Instant knownAt = form.knownAt();
        if (knownAt == null || knownAt.isAfter(now)) {
            throw invalid("knownAt");
        }
        String knownHow = requireText(form.knownHow(), "knownHow", 500);
        Outage outage = require(form.outage(), "outage");
        Instant from = null;
        Instant until = null;
        if (outage == Outage.YES) {
            from = form.outageFrom();
            if (from == null || from.isAfter(now)) {
                throw invalid("outageFrom");
            }
            until = form.outageUntil();
            if (until != null && (until.isBefore(from) || until.isAfter(now))) {
                throw invalid("outageUntil");
            }
        }
        UserInfoImpact impact = require(form.userInfoImpact(), "userInfoImpact");
        String impactNote = impact == UserInfoImpact.OTHER
                ? requireText(form.userInfoNote(), "userInfoNote", 500)
                : optionalText(form.userInfoNote(), "userInfoNote", 500);
        IntrusionReportStatus report = require(form.reportStatus(), "reportStatus");
        Instant reportedAt = null;
        if (report == IntrusionReportStatus.REPORTED) {
            reportedAt = form.reportedAt();
            if (reportedAt == null || reportedAt.isAfter(now) || reportedAt.isBefore(knownAt)) {
                throw invalid("reportedAt");
            }
        }
        String reportNote = report == IntrusionReportStatus.COVERED || report == IntrusionReportStatus.NOT_APPLICABLE
                ? requireText(form.reportNote(), "reportNote", 500)
                : optionalText(form.reportNote(), "reportNote", 500);
        String late = optionalText(form.lateReason(), "lateReason", 500);
        if (late == null && reportedAt != null && reportedAt.isAfter(knownAt.plus(
                ComplianceDefaults.INCIDENT_REPORT_DEADLINE))) {
            throw invalid("lateReason");
        }
        UserNoticeStatus notice = require(form.userNoticeStatus(), "userNoticeStatus");
        Instant noticedAt = null;
        if (notice == UserNoticeStatus.NOTIFIED) {
            noticedAt = form.userNoticedAt();
            if (noticedAt == null || noticedAt.isAfter(now) || noticedAt.isBefore(knownAt)) {
                throw invalid("userNoticedAt");
            }
        }
        String noticeNote = notice == UserNoticeStatus.COVERED || notice == UserNoticeStatus.NOT_REQUIRED
                ? requireText(form.userNoticeNote(), "userNoticeNote", 1000)
                : optionalText(form.userNoticeNote(), "userNoticeNote", 1000);
        Relief relief = relief(form, report, reportedAt, LocalDate.ofInstant(knownAt, KstTime.ZONE), LocalDate
                .ofInstant(now, KstTime.ZONE));
        return new IntrusionValues(title, knownAt, knownHow, optionalText(form.occurredNote(), "occurredNote", 500),
                optionalText(form.cause(), "cause", 1000), optionalText(form.damage(), "damage", 1000),
                optionalText(form
                        .response(), "response", 1000),
                optionalText(form.prevention(), "prevention", 1000), outage, from, until, impact, impactNote, report,
                reportedAt, reportNote, optionalText(form.followUpReportNote(), "followUpReportNote", 1000), late,
                notice,
                noticedAt, noticeNote, relief.status(), relief.submittedOn(), relief.extendedUntil(), relief.note());
    }

    /** 피해구제 사항 제출은 신고했거나 다른 신고로 갈음했을 때만 있다(시행령 제60조의16은 신고한 날부터 계산한다). */
    private static Relief relief(IntrusionForm form, IntrusionReportStatus report, @Nullable Instant reportedAt,
            LocalDate knownOn, LocalDate today) {
        if (report != IntrusionReportStatus.REPORTED && report != IntrusionReportStatus.COVERED) {
            return new Relief(null, null, null, null);
        }
        ReliefStatus status = form.reliefStatus() == null ? ReliefStatus.PENDING : form.reliefStatus();
        LocalDate reportedOn = reportedAt == null ? null : LocalDate.ofInstant(reportedAt, KstTime.ZONE);
        LocalDate submittedOn = null;
        if (status == ReliefStatus.SUBMITTED) {
            submittedOn = form.reliefSubmittedOn();
            if (submittedOn == null || submittedOn.isAfter(today) || submittedOn.isBefore(reportedOn == null
                    ? knownOn
                    : reportedOn)) {
                throw invalid("reliefSubmittedOn");
            }
        }
        LocalDate extended = null;
        if (reportedOn != null && form.reliefExtendedUntil() != null) {
            extended = form.reliefExtendedUntil();
            LocalDate base = reportedOn.plus(ComplianceDefaults.INCIDENT_RELIEF_SUBMISSION_DEADLINE);
            if (!extended.isAfter(base) || extended.isAfter(base.plus(
                    ComplianceDefaults.INCIDENT_RELIEF_MAX_EXTENSION))) {
                throw invalid("reliefExtendedUntil");
            }
        }
        String note = status == ReliefStatus.NOT_SUBMITTED
                ? requireText(form.reliefNote(), "reliefNote", 500)
                : optionalText(form.reliefNote(), "reliefNote", 500);
        return new Relief(status, submittedOn, extended, note);
    }

    private record Relief(@Nullable ReliefStatus status, @Nullable LocalDate submittedOn,
            @Nullable LocalDate extendedUntil, @Nullable String note) {
    }

    private static InvalidInputException invalid(String field) {
        return InvalidInputException.of(field, ERROR + field);
    }

    private static <T> T require(@Nullable T value, String field) {
        if (value == null) {
            throw invalid(field);
        }
        return value;
    }

    private static String requireText(@Nullable String value, String field, int max) {
        String text = optionalText(value, field, max);
        if (text == null) {
            throw invalid(field);
        }
        return text;
    }

    private static @Nullable String optionalText(@Nullable String value, String field, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        if (stripped.length() > max) {
            throw InvalidInputException.of(field, ERROR + "too-long", max);
        }
        return stripped;
    }

    // ---- 도우미 ----

    private String recorder() {
        return repository.recorderName(contextProvider.current()
                .actor());
    }

    private static AuditEntry.Builder target(IntrusionAuditAction action, long id) {
        return AuditEntry.builder(action)
                .target(INCIDENT_TYPE, id);
    }

    /** 글(경위, 원인, 메모)은 감사 로그에 옮기지 않는다. */
    private static AuditEntry.Builder entry(IntrusionAuditAction action, long id, IntrusionValues values) {
        return target(action, id)
                .detail("known_at", text(values.knownAt()))
                .detail("outage", name(values.outage()))
                .detail("user_info_impact", name(values.userInfoImpact()))
                .detail("report_status", name(values.reportStatus()))
                .detail("user_notice_status", name(values.userNoticeStatus()))
                .detail("relief_status", name(values.reliefStatus()));
    }

    private static @Nullable String name(@Nullable Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static @Nullable String text(@Nullable Object value) {
        return value == null ? null : value.toString();
    }

    /**
     * 연결할 유출 사고.
     *
     * @param id
     *            유출 사고의 id
     * @param version
     *            화면이 읽은 버전
     */
    public record PrivacyRef(long id, long version) {
    }

    /**
     * 등록·수정의 입력. 각 값의 뜻은 {@link IntrusionValues}.
     *
     * @param title
     *            사고 이름
     * @param knownAt
     *            침해사고를 알게 된 때
     * @param knownHow
     *            알게 된 경위
     * @param occurredNote
     *            발생 일시
     * @param cause
     *            원인
     * @param damage
     *            피해 내용
     * @param response
     *            대응 현황
     * @param prevention
     *            재발 방지 조치
     * @param outage
     *            서비스 장애나 기능 중단이 있었는지(기본값 없음)
     * @param outageFrom
     *            장애가 시작된 때. 있었으면 꼭 기록한다
     * @param outageUntil
     *            장애가 끝난 때
     * @param userInfoImpact
     *            이용자 정보에 미친 영향(기본값 없음)
     * @param userInfoNote
     *            영향의 메모
     * @param reportStatus
     *            침해사고 신고(기본값 없음)
     * @param reportedAt
     *            신고한 때
     * @param reportNote
     *            신고의 메모
     * @param followUpReportNote
     *            추가 신고의 메모
     * @param lateReason
     *            신고 기한을 넘긴 이유
     * @param userNoticeStatus
     *            이용자 통지(기본값 없음)
     * @param userNoticedAt
     *            처음 통지한 때
     * @param userNoticeNote
     *            통지의 메모
     * @param reliefStatus
     *            피해구제 사항 제출. 비우면 "아직 안 함"
     * @param reliefSubmittedOn
     *            제출한 날
     * @param reliefExtendedUntil
     *            연장받은 기한
     * @param reliefNote
     *            제출의 메모
     */
    public record IntrusionForm(@Nullable String title, @Nullable Instant knownAt, @Nullable String knownHow,
            @Nullable String occurredNote, @Nullable String cause, @Nullable String damage, @Nullable String response,
            @Nullable String prevention, @Nullable Outage outage, @Nullable Instant outageFrom,
            @Nullable Instant outageUntil, @Nullable UserInfoImpact userInfoImpact, @Nullable String userInfoNote,
            @Nullable IntrusionReportStatus reportStatus, @Nullable Instant reportedAt, @Nullable String reportNote,
            @Nullable String followUpReportNote, @Nullable String lateReason,
            @Nullable UserNoticeStatus userNoticeStatus, @Nullable Instant userNoticedAt,
            @Nullable String userNoticeNote, @Nullable ReliefStatus reliefStatus,
            @Nullable LocalDate reliefSubmittedOn, @Nullable LocalDate reliefExtendedUntil,
            @Nullable String reliefNote) {
    }

    /**
     * 알림의 요약.
     *
     * @param reportPending
     *            신고를 아직 안 했고 기한이 남은 사고 수
     * @param reportOverdue
     *            신고를 아직 안 했고 기한이 지난 사고 수
     * @param reportEarliest
     *            가장 이른 신고 기한
     * @param noticePending
     *            이용자 통지 대상인데 아직 통지하지 않은 사고 수
     * @param reliefPending
     *            피해구제 사항을 아직 제출하지 않았고 기한이 남은 사고 수
     * @param reliefOverdue
     *            피해구제 사항을 아직 제출하지 않았고 기한이 지난 사고 수
     * @param reliefEarliest
     *            가장 이른 제출 기한
     * @param reliefUndated
     *            피해구제 사항을 아직 제출하지 않았고, 다른 신고로 갈음해 기한을 세지 않는 사고 수
     */
    public record Due(int reportPending, int reportOverdue, @Nullable Instant reportEarliest, int noticePending,
            int reliefPending, int reliefOverdue, @Nullable LocalDate reliefEarliest, int reliefUndated) {
    }
}
