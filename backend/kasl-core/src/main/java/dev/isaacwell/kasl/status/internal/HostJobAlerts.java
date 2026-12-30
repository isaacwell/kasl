package dev.isaacwell.kasl.status.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.HostJobProblem;
import dev.isaacwell.kasl.status.HostJobState;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 백업, 감사 반출, 서버 접속기록 내보내기, {@code clamd} 읽기 실패 자동 복구의 결과 파일을 읽어 운영 알림 메일과 관리자 점검 알림으로 알린다 (안전성 확보조치 기준 제8·11조).
 *
 * <p>
 * 서버 작업은 결과를 파일({@code status/<작업>.json})로만 남기고 메일을 보내지 않는다(발송 자격 증명이 없다). 그래서 앱이 읽어 보낸다.
 *
 * <ul>
 * <li><b>주기 작업</b>({@code backup}, {@code audit-upload}, {@code access-log-export}, 접속 로그 보전 요청 파일을 정한 사이트의
 * {@code log-preserve}): 실패·거부, 지연({@code next_expected_by}가 지남), 읽을 수 없음, 결과 없음(26시간 넘게 파일이 없음)을 문제로 본다. 같은 문제는 처음 한
 * 번, 풀리지 않으면 24시간마다 한 번 다시, 풀리면(결과가 {@code ok}이고 지연이 아님) 한 번 알린다.
 * <li><b>{@code clamd-recover}</b>: 실패가 있을 때만 도는 작업이다. 끝난 결과(복구함, 복구 실패)마다 한 번 알린다. 26시간보다 오래된 결과는 알리지 않는다(이 기능을 처음 켠 날
 * 옛 결과가 나가지 않게). 파일이 없는 것이 정상이다.
 * <li><b>자체 구성으로 바꾼 역할</b>({@code kasl.status.external-roles}의 {@code backup}, {@code audit-upload}): 결과 파일이 없는 것이 정상이라
 * "결과 없음"을 알리지 않는다. 자체 도구가 파일을 쓰면 같은 규칙으로 본다.
 * </ul>
 *
 * <p>
 * "이미 알렸는가"는 감사 로그의 발송 기록({@code status.host-job.alert}, 대상 {@code host-job})으로 판단한다. 앱이 다시 떠도 같은 알림이 두 번 나가지 않는다. 결과
 * 없음의 기준 시각(처음 없음을 본 때)은 DB({@code kasl.host_job_missing})에 두어 앱이 다시 떠도 26시간을 이어서 센다. 예약 작업({@link #check()})만 적고 지우며,
 * 점검 알림({@link #issues()})은 읽기만 한다. 결과 파일이 다시 생기거나 역할을 자체 구성으로 바꾸면 지운다.
 */
public class HostJobAlerts {

    /** 결과 파일이 이만큼 이어서 없으면 "결과 없음"으로 알린다. 매일 도는 작업의 첫 실행을 기다리는 시간이다. */
    public static final Duration MISSING_GRACE = Duration.ofHours(26);

    /** 풀리지 않은 문제를 다시 알리는 간격. */
    public static final Duration RESEND_INTERVAL = Duration.ofHours(24);

    /** {@code clamd} 복구 결과를 알리는 기간. 더 오래된 결과는 알리지 않는다. */
    public static final Duration RECOVER_WINDOW = Duration.ofHours(26);

    /** {@code clamd} 읽기 실패 자동 복구 작업의 이름. */
    public static final String CLAMD_RECOVER = "clamd-recover";

    /** 방문자 접속 로그 보전 작업의 이름. */
    public static final String LOG_PRESERVE = "log-preserve";

    static final String TARGET = "host-job";

    private static final String KIND_PROBLEM = "problem";

    private static final String KIND_RECOVERED = "recovered";

    private static final String MAIL_PREFIX = "kasl.mail.ops.host-job.";

    /** 지켜보는 주기 작업과 그 작업을 맡는 역할(역할 스위치가 없으면 {@code null}). */
    private static final List<Watched> PERIODIC = List.of(new Watched("backup", "backup"), new Watched("audit-upload",
            "audit-upload"), new Watched("access-log-export", null));

    private final HostJobStatusReader statusReader;

    private final boolean statusConfigured;

    private final Set<String> externalRoles;

    private final OpsAlerts opsAlerts;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final HostJobMissingStore missingStore;

    private final List<Watched> periodic;

    /**
     * @param statusReader
     *            서버 작업 결과
     * @param statusConfigured
     *            결과 파일 폴더({@code kasl.status.dir})를 설정했는지. 설정하지 않은 개발 환경에서는 아무것도 알리지 않는다
     * @param externalRoles
     *            자체 구성으로 바꾼 역할({@code kasl.status.external-roles})
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            발송 기록
     * @param jdbcClient
     *            결과 없음의 기준 시각을 두는 DB
     * @param transactionManager
     *            메일을 발송 대기에 넣는 것과 발송 기록을 묶는다
     * @param clock
     *            현재 시각의 출처
     */
    public HostJobAlerts(HostJobStatusReader statusReader, boolean statusConfigured, List<String> externalRoles,
            OpsAlerts opsAlerts, AuditLog auditLog, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this(statusReader, statusConfigured, externalRoles, false, opsAlerts, auditLog, jdbcClient, transactionManager,
                clock);
    }

    /**
     * @param statusReader
     *            서버 작업 결과
     * @param statusConfigured
     *            결과 파일 폴더({@code kasl.status.dir})를 설정했는지. 설정하지 않은 개발 환경에서는 아무것도 알리지 않는다
     * @param externalRoles
     *            자체 구성으로 바꾼 역할({@code kasl.status.external-roles})
     * @param logPreserve
     *            접속 로그 보전 작업({@code log-preserve})도 지켜볼지. 요청 파일({@code kasl.retention.access-log-request-file})을 정한
     *            사이트만 그 작업이 돈다
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            발송 기록
     * @param jdbcClient
     *            결과 없음의 기준 시각을 두는 DB
     * @param transactionManager
     *            메일을 발송 대기에 넣는 것과 발송 기록을 묶는다
     * @param clock
     *            현재 시각의 출처
     */
    public HostJobAlerts(HostJobStatusReader statusReader, boolean statusConfigured, List<String> externalRoles,
            boolean logPreserve, OpsAlerts opsAlerts, AuditLog auditLog, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock) {
        List<Watched> watched = new ArrayList<>(PERIODIC);
        if (logPreserve) {
            watched.add(new Watched(LOG_PRESERVE, null));
        }
        this.periodic = List.copyOf(watched);
        this.statusReader = statusReader;
        this.statusConfigured = statusConfigured;
        this.externalRoles = Set.copyOf(externalRoles);
        this.opsAlerts = opsAlerts;
        this.auditLog = auditLog;
        this.missingStore = new HostJobMissingStore(jdbcClient);
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 작업 이름을 사람이 읽는 이름으로 푸는 메시지 키.
     */
    public static String jobLabelKey(String job) {
        return "kasl.host-job.label." + job;
    }

    /**
     * 지금 상태를 보고 아직 알리지 않은 문제와 복구를 알린다. 10분마다 예약 작업이 부른다.
     *
     * @return 이번에 넣은 알림의 수(받는 사람 수가 아니라 알림 건수)
     */
    public int check() {
        if (!statusConfigured) {
            return 0;
        }
        Instant now = clock.instant();
        int sent = 0;
        for (Watched watched : periodic) {
            if (checkPeriodic(watched.job(), observe(watched, now, true), now)) {
                sent++;
            }
        }
        Optional<HostJobStatus> recover = statusReader.read(CLAMD_RECOVER);
        // 복구 작업은 결과 파일이 없는 것이 정상이다. 여기서는 읽을 수 없음과 그 풀림만 본다
        Observation recoverObservation = Observation.quiet();
        if (recover.isPresent()) {
            recoverObservation = recover.get()
                    .state() == HostJobState.UNREADABLE
                            ? Observation.problem(HostJobProblem.UNREADABLE, recover.get())
                            : Observation.healthy(recover.get());
        }
        if (checkPeriodic(CLAMD_RECOVER, recoverObservation, now)) {
            sent++;
        }
        if (recover.isPresent() && checkRecoverResult(recover.get(), now)) {
            sent++;
        }
        return sent;
    }

    /**
     * 지금 있는 문제(관리자 점검 알림용). 주기 작업의 문제와, 26시간 안에 끝난 {@code clamd} 복구 실패다. 그 뒤로도 {@code clamd}가 검사하지 못하면 서명 업데이트가 실패로 바뀌어
     * 악성프로그램 검사 지연 알림이 이어받는다.
     */
    public List<HostJobIssue> issues() {
        if (!statusConfigured) {
            return List.of();
        }
        Instant now = clock.instant();
        List<HostJobIssue> issues = new ArrayList<>();
        for (Watched watched : periodic) {
            HostJobProblem problem = observe(watched, now, false).problem();
            if (problem != null) {
                issues.add(new HostJobIssue(watched.job(), problem));
            }
        }
        statusReader.read(CLAMD_RECOVER)
                .ifPresent(status -> {
                    if (status.state() == HostJobState.UNREADABLE) {
                        issues.add(new HostJobIssue(CLAMD_RECOVER, HostJobProblem.UNREADABLE));
                    } else if (isFailure(status) && recent(status, now)) {
                        issues.add(new HostJobIssue(CLAMD_RECOVER, HostJobProblem.FAILED));
                    }
                });
        return List.copyOf(issues);
    }

    /**
     * @param record
     *            결과 없음의 기준 시각을 적고 지울지. 예약 작업만 적는다(점검 알림은 읽기만 한다)
     */
    private Observation observe(Watched watched, Instant now, boolean record) {
        Optional<HostJobStatus> found = statusReader.read(watched.job());
        if (found.isEmpty()) {
            if (watched.role() != null && externalRoles.contains(watched.role())) {
                // 자체 구성으로 바꾼 역할은 결과 파일이 없는 것이 정상이다
                if (record) {
                    missingStore.clear(watched.job());
                }
                return Observation.quiet();
            }
            Optional<Instant> since = record
                    ? Optional.of(missingStore.markMissing(watched.job(), now))
                    : missingStore.since(watched.job());
            return since.isEmpty() || now.isBefore(since.get()
                    .plus(MISSING_GRACE))
                            ? Observation.quiet()
                            : Observation.problem(HostJobProblem.MISSING, null);
        }
        if (record) {
            missingStore.clear(watched.job());
        }
        HostJobStatus status = found.get();
        if (status.state() == HostJobState.UNREADABLE) {
            return Observation.problem(HostJobProblem.UNREADABLE, status);
        }
        if (isFailure(status)) {
            return Observation.problem(HostJobProblem.FAILED, status);
        }
        if (status.isOverdue(now)) {
            return Observation.problem(HostJobProblem.OVERDUE, status);
        }
        // 실행 중이면 아직 모른다: 문제도 복구도 아니다
        return status.state() == HostJobState.OK ? Observation.healthy(status) : Observation.quiet();
    }

    /** 문제면 처음 한 번과 24시간마다, 풀렸으면 한 번 알린다. */
    private boolean checkPeriodic(String job, Observation observation, Instant now) {
        HostJobProblem problem = observation.problem();
        if (problem == null && !observation.healthy()) {
            return false;
        }
        Optional<AuditRecord> last = lastAlert(job);
        boolean lastWasProblem = last.isPresent() && KIND_PROBLEM.equals(last.get()
                .detail()
                .get("kind"));
        if (problem == null) {
            if (!lastWasProblem) {
                return false;
            }
            send(job, job, "host-job-" + job, recoveredTemplate(job, observation.status(), now), KIND_RECOVERED, null,
                    now);
            return true;
        }
        if (lastWasProblem && problem.code()
                .equals(last.get()
                        .detail()
                        .get("problem"))
                && !resendDue(last.get(), now)) {
            return false;
        }
        send(job, job, "host-job-" + job, problemTemplate(job, problem, observation.status(), now), KIND_PROBLEM,
                problem, now);
        return true;
    }

    /** {@code clamd} 복구의 끝난 결과마다 한 번. */
    private boolean checkRecoverResult(HostJobStatus status, Instant now) {
        Instant finishedAt = status.finishedAt();
        if (finishedAt == null || status.state() == HostJobState.RUNNING || status.state() == HostJobState.UNREADABLE
                || !recent(status, now)) {
            return false;
        }
        String alertId = CLAMD_RECOVER + "@" + finishedAt;
        long already = auditLog.count(AuditLogQuery.builder()
                .action(StatusAuditAction.HOST_JOB_ALERT)
                .target(TARGET, alertId)
                .build());
        if (already > 0) {
            return false;
        }
        boolean failed = isFailure(status);
        String name = failed ? "clamd-recover-failed" : "clamd-recovered";
        MailTemplate.Builder template = MailTemplate.builder("kasl.mail.ops." + name + ".subject")
                .paragraph("kasl.mail.ops." + name + ".body");
        facts(template, status, now);
        send(CLAMD_RECOVER, alertId, "host-job-" + CLAMD_RECOVER, template.build(), name, null, now);
        return true;
    }

    private MailTemplate problemTemplate(String job, HostJobProblem problem, @Nullable HostJobStatus status,
            Instant now) {
        DefaultMessageSourceResolvable label = new DefaultMessageSourceResolvable(jobLabelKey(job));
        MailTemplate.Builder template = MailTemplate.builder(MAIL_PREFIX + problem.code() + ".subject", label)
                .paragraph(MAIL_PREFIX + problem.code() + ".body", label)
                .paragraph(MAIL_PREFIX + "action." + job);
        facts(template, status, now);
        return template.build();
    }

    private static MailTemplate recoveredTemplate(String job, @Nullable HostJobStatus status, Instant now) {
        DefaultMessageSourceResolvable label = new DefaultMessageSourceResolvable(jobLabelKey(job));
        MailTemplate.Builder template = MailTemplate.builder(MAIL_PREFIX + "recovered.subject", label)
                .paragraph(MAIL_PREFIX + "recovered.body", label);
        facts(template, status, now);
        return template.build();
    }

    /** 시각과 작업이 남긴 요약. 작업의 설명에는 개인정보, 파일 내용, 비밀 값이 들어가지 않는다. */
    private static void facts(MailTemplate.Builder template, @Nullable HostJobStatus status, Instant now) {
        template.fact("kasl.mail.ops.common.at", KstTime.format(now, Locale.KOREAN));
        if (status == null) {
            return;
        }
        Instant finishedAt = status.finishedAt();
        if (finishedAt != null) {
            template.fact(MAIL_PREFIX + "finished-at", KstTime.format(finishedAt, Locale.KOREAN));
        }
        Instant nextExpectedBy = status.nextExpectedBy();
        if (nextExpectedBy != null) {
            template.fact(MAIL_PREFIX + "next-expected-by", KstTime.format(nextExpectedBy, Locale.KOREAN));
        }
        template.fact(MAIL_PREFIX + "job-message", status.message());
    }

    private void send(String job, String alertId, String kind, MailTemplate template, String alertKind,
            @Nullable HostJobProblem problem, Instant now) {
        transaction.executeWithoutResult(tx -> {
            int recipients = opsAlerts.send(kind, template);
            auditLog.record(AuditEntry.builder(StatusAuditAction.HOST_JOB_ALERT)
                    .target(TARGET, alertId)
                    .detail("job", job)
                    .detail("kind", alertKind)
                    .detail("problem", problem == null ? null : problem.code())
                    .detail("sent_at", now.toString())
                    .detail("recipients", recipients)
                    .build());
        });
    }

    private Optional<AuditRecord> lastAlert(String job) {
        return auditLog.find(AuditLogQuery.builder()
                .action(StatusAuditAction.HOST_JOB_ALERT)
                .target(TARGET, job)
                .build(), PageRequest.of(0, 1))
                .stream()
                .findFirst();
    }

    /** 마지막으로 알린 뒤 24시간이 지났는지. 기준은 감사 로그의 기록 시각이 아니라 이 앱의 시계로 적은 발송 시각이다. */
    private static boolean resendDue(AuditRecord last, Instant now) {
        if (!(last.detail()
                .get("sent_at") instanceof String sentAt)) {
            return true;
        }
        try {
            return !now.isBefore(Instant.parse(sentAt)
                    .plus(RESEND_INTERVAL));
        } catch (DateTimeParseException e) {
            return true;
        }
    }

    private static boolean isFailure(HostJobStatus status) {
        return status.state() == HostJobState.FAILED || status.state() == HostJobState.REJECTED;
    }

    private static boolean recent(HostJobStatus status, Instant now) {
        Instant finishedAt = status.finishedAt();
        return finishedAt != null && now.isBefore(finishedAt.plus(RECOVER_WINDOW));
    }

    private record Watched(String job, @Nullable String role) {
    }

    /**
     * 작업 하나를 본 결과. 문제가 있으면 {@code problem}, 문제가 풀린 것으로 볼 수 있으면 {@code healthy}, 둘 다 아니면(실행 중, 결과 없음을 기다리는 중, 자체 구성으로 바꾼
     * 역할) 아무것도 알리지 않는다.
     */
    private record Observation(@Nullable HostJobProblem problem, boolean healthy, @Nullable HostJobStatus status) {

        static Observation quiet() {
            return new Observation(null, false, null);
        }

        static Observation healthy(HostJobStatus status) {
            return new Observation(null, true, status);
        }

        static Observation problem(HostJobProblem problem, @Nullable HostJobStatus status) {
            return new Observation(problem, false, status);
        }
    }
}
