package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 매일 하는 일관성 점검: 디스크에만 있는 파일과 DB에만 있는 파일을 찾아 보고한다.
 *
 * <p>
 * 아무것도 지우거나 고치지 않는다. 결과는 감사 로그({@code file.consistency-check}, 수와 앞의 20개 경로)에 남기고, 어긋난 것이 있으면 운영 알림 메일을 보낸다. 대시보드는 가장
 * 최근의 감사 기록을 읽어 보여 준다.
 *
 * <ul>
 * <li><b>디스크에만 있는 파일</b>: 저장소에 있는데 {@code file}·{@code file_variant}·삭제 대기 어디에도 없다. 저장 직후 DB 기록에 실패했거나 복원 뒤에 남은 것이다.
 * 올리는 중인 파일을 잘못 잡지 않게 쓴 지 1시간이 안 된 것은 뺀다.
 * <li><b>DB에만 있는 파일</b>: 행은 있는데 저장소에 없다. 방문자에게 깨진 이미지나 받을 수 없는 첨부로 보인다.
 * </ul>
 */
public class FileConsistency {

    /** 이 시간 안에 쓴 파일은 디스크에만 있어도 보고하지 않는다(올리는 중일 수 있다). */
    public static final Duration GRACE = Duration.ofHours(1);

    private static final int SAMPLE_SIZE = 20;

    private final FileStore store;

    private final FileRepository repository;

    private final AuditLog auditLog;

    private final OpsAlerts opsAlerts;

    private final Clock clock;

    private final TransactionTemplate transaction;

    /**
     * @param store
     *            저장소
     * @param repository
     *            파일 테이블
     * @param auditLog
     *            감사 로그
     * @param opsAlerts
     *            운영 알림 메일
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param clock
     *            현재 시각의 출처
     */
    public FileConsistency(FileStore store, FileRepository repository, AuditLog auditLog, OpsAlerts opsAlerts,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.repository = repository;
        this.auditLog = auditLog;
        this.opsAlerts = opsAlerts;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 점검 결과.
     *
     * @param checkedAt
     *            점검한 시각
     * @param diskOnly
     *            디스크에만 있는 파일의 경로
     * @param databaseOnly
     *            DB에만 있는 파일의 저장 경로
     */
    public record Report(Instant checkedAt, List<String> diskOnly, List<String> databaseOnly) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public Report {
            diskOnly = List.copyOf(diskOnly);
            databaseOnly = List.copyOf(databaseOnly);
        }

        /**
         * 어긋난 것이 없는지.
         */
        public boolean consistent() {
            return diskOnly.isEmpty() && databaseOnly.isEmpty();
        }
    }

    /**
     * 저장소와 DB를 비교한다. 예약 작업이 매일 부른다.
     *
     * @throws UncheckedIOException
     *             저장소를 훑을 수 없을 때
     */
    public Report check() {
        Instant now = clock.instant();
        Instant graceLimit = now.minus(GRACE);
        Set<String> known = new HashSet<>(repository.allKnownStorageKeys());
        List<String> diskOnly = new ArrayList<>();
        try {
            store.forEach(object -> {
                if (!known.contains(object.key()) && object.modifiedAt()
                        .isBefore(graceLimit)) {
                    diskOnly.add(object.key());
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException("업로드 폴더의 파일 목록을 읽을 수 없습니다", e);
        }
        List<String> databaseOnly = new ArrayList<>();
        for (String key : repository.allLiveStorageKeys()) {
            // 훑는 사이에 지워진 파일을 잘못 잡지 않게, 없다고 본 것은 DB에 아직 있는지 한 번 더 본다.
            if (!store.exists(key) && repository.findByStorageKey(key)
                    .isPresent()) {
                databaseOnly.add(key);
            }
        }
        Collections.sort(diskOnly);
        Collections.sort(databaseOnly);
        Report report = new Report(now, diskOnly, databaseOnly);
        transaction.executeWithoutResult(status -> record(report));
        return report;
    }

    private void record(Report report) {
        auditLog.record(AuditEntry.builder(FileAuditAction.CONSISTENCY_CHECK)
                .detail("disk_only", report.diskOnly()
                        .size())
                .detail("database_only", report.databaseOnly()
                        .size())
                .detail("disk_only_sample", sample(report.diskOnly()))
                .detail("database_only_sample", sample(report.databaseOnly()))
                .build());
        if (report.consistent()) {
            return;
        }
        opsAlerts.send("file-consistency", MailTemplate.builder("kasl.mail.ops.file-consistency.subject")
                .paragraph("kasl.mail.ops.file-consistency.body")
                .fact("kasl.mail.ops.common.at", KstTime.format(report.checkedAt(), Locale.KOREAN))
                .fact("kasl.mail.ops.file-consistency.disk-only", Integer.toString(report.diskOnly()
                        .size()))
                .fact("kasl.mail.ops.file-consistency.database-only", Integer.toString(report.databaseOnly()
                        .size()))
                .build());
    }

    private static List<String> sample(List<String> keys) {
        return keys.size() > SAMPLE_SIZE ? List.copyOf(keys.subList(0, SAMPLE_SIZE)) : keys;
    }
}
