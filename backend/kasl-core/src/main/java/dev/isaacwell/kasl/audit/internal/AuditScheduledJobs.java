package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 감사 로그의 예약 작업: 매일 봉인과 내보내기, 이어서 봉인 전체 검증, 매일 파기.
 *
 * <p>
 * 시각은 한국 시간이다. 봉인은 한국 시간 자정 10분 뒤에 하고, 점검 주기 같은 다른 날짜 규칙도 한국 시간으로 센다. 봉인 단위는 날짜가 아니라 id 범위라서 시간대는 실행 시각만 정한다. 권장 인프라의
 * 새벽 작업(1시 악성코드 검사, 3시 백업)보다 앞선 시각이라 그날 백업에 전날까지의 봉인이 들어간다.
 *
 * <p>
 * 앱이 여러 개 떠 있어도 ShedLock으로 한 번만 실행한다. {@code migrate}와 서버 명령 모드에서는 예약 작업 자체가 켜지지 않는다.
 */
public class AuditScheduledJobs {

    /** 운영 알림 메일의 종류: 내보내려는 봉인의 값이 맞지 않는다. */
    public static final String ALERT_KIND = "audit-seal-mismatch";

    /** 감사 로그에 남는 행위자 이름. */
    public static final String ACTOR_NAME = "audit-export";

    private static final String ZONE = "Asia/Seoul";

    private static final Logger log = LoggerFactory.getLogger(AuditScheduledJobs.class);

    private final AuditSeals seals;

    private final AuditExporter exporter;

    private final @Nullable AuditLog auditLog;

    private final @Nullable OpsAlerts opsAlerts;

    private final @Nullable SealChecks sealChecks;

    /**
     * @param seals
     *            봉인과 파기
     * @param exporter
     *            내보내기
     */
    public AuditScheduledJobs(AuditSeals seals, AuditExporter exporter) {
        this(seals, exporter, null, null);
    }

    /**
     * @param seals
     *            봉인과 파기
     * @param exporter
     *            내보내기
     * @param auditLog
     *            봉인 값 불일치를 기록할 감사 로그. 없으면 기록하지 않는다
     * @param opsAlerts
     *            봉인 값 불일치를 알릴 운영 알림 메일. 없으면(메일 구성이 없는 모드) 보내지 않는다
     */
    public AuditScheduledJobs(AuditSeals seals, AuditExporter exporter, @Nullable AuditLog auditLog,
            @Nullable OpsAlerts opsAlerts) {
        this(seals, exporter, auditLog, opsAlerts, null);
    }

    /**
     * @param seals
     *            봉인과 파기
     * @param exporter
     *            내보내기
     * @param auditLog
     *            봉인 값 불일치를 기록할 감사 로그. 없으면 기록하지 않는다
     * @param opsAlerts
     *            봉인 값 불일치를 알릴 운영 알림 메일. 없으면(메일 구성이 없는 모드) 보내지 않는다
     * @param sealChecks
     *            봉인 뒤에 파기하지 않은 봉인 전체를 검증한다. 없으면 검증하지 않는다
     */
    public AuditScheduledJobs(AuditSeals seals, AuditExporter exporter, @Nullable AuditLog auditLog,
            @Nullable OpsAlerts opsAlerts, @Nullable SealChecks sealChecks) {
        this.sealChecks = sealChecks;
        this.seals = seals;
        this.exporter = exporter;
        this.auditLog = auditLog;
        this.opsAlerts = opsAlerts;
    }

    /**
     * 매일 00:10(한국 시간): 직전 봉인 이후의 기록을 봉인하고, 내보내지 않은 봉인을 파일로 쓴다. 봉인이 실패해도 앞서 봉인한 것은 내보낸다. 값이 맞지 않는 봉인은 내보내지 않고 감사 로그와 운영
     * 알림 메일로 알린다. 이어서 봉인·내보내기의 성패와 관계없이 파기하지 않은 봉인 전체를 검증한다({@link SealChecks}): 다른 전체 검증이 돌고 있으면 건너뛰고, 검증이 실패해도
     * 봉인·내보내기의 결과는 그대로다(오류 로그를 남긴다).
     */
    @Scheduled(cron = "0 10 0 * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.audit.seal", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void sealAndExport() {
        try {
            sealAndExportOnly();
        } finally {
            verifyAll();
        }
    }

    private void verifyAll() {
        SealChecks checks = sealChecks;
        if (checks == null) {
            return;
        }
        try {
            checks.verifyAllDaily();
        } catch (RuntimeException e) {
            log.error("매일 봉인 전체 검증이 실패했습니다", e);
        }
    }

    private void sealAndExportOnly() {
        RuntimeException sealFailure = null;
        try {
            seals.seal();
        } catch (RuntimeException e) {
            sealFailure = e;
        }
        try {
            exporter.exportPending();
        } catch (AuditSealMismatchException e) {
            reportMismatch(e);
            if (sealFailure != null) {
                e.addSuppressed(sealFailure);
            }
            throw e;
        } catch (RuntimeException e) {
            if (sealFailure != null) {
                e.addSuppressed(sealFailure);
            }
            throw e;
        }
        if (sealFailure != null) {
            throw sealFailure;
        }
    }

    /**
     * 봉인 값이 맞지 않는 봉인을 처음 봤을 때 감사 로그에 남기고 운영 알림 메일을 보낸다. 같은 봉인으로 다시 알리지 않는다(처음인지는 내보내기가 표시 파일로 구별한다).
     */
    private void reportMismatch(AuditSealMismatchException mismatch) {
        if (mismatch.newSeqs()
                .isEmpty()) {
            return;
        }
        AuditLog recorder = auditLog;
        if (recorder != null) {
            for (Long seq : mismatch.newSeqs()) {
                recorder.recordInNewTransaction(AuditEntry.builder(CoreAuditAction.AUDIT_SEAL_VERIFY)
                        .actor(AuditActor.system(ACTOR_NAME))
                        .channel(AuditChannel.SYSTEM)
                        .target("audit-seal", seq)
                        .detail("result", SealVerification.MISMATCH.name())
                        .detail("export", "blocked")
                        .build());
            }
        }
        OpsAlerts alerts = opsAlerts;
        if (alerts != null) {
            alerts.send(ALERT_KIND, MailTemplate.builder("kasl.mail.ops.audit-seal-mismatch.subject")
                    .paragraph("kasl.mail.ops.audit-seal-mismatch.body")
                    .fact("kasl.mail.ops.audit-seal-mismatch.seals", mismatch.newSeqs()
                            .stream()
                            .map(String::valueOf)
                            .collect(Collectors.joining(", ")))
                    .build());
        }
    }

    /**
     * 매일 00:40(한국 시간): 보관 기간(3년)이 지난 기록을 봉인 단위로 파기한다.
     */
    @Scheduled(cron = "0 40 0 * * *", zone = ZONE)
    @SchedulerLock(name = "kasl.audit.purge", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purge() {
        seals.purgeExpired();
    }
}
