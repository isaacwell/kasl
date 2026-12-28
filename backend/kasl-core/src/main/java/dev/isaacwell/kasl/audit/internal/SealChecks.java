package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.core.ConflictException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 파기하지 않은 봉인 전체의 검증.
 *
 * <ul>
 * <li>매일 봉인 작업 뒤의 검증({@link AuditScheduledJobs})과 최고관리자의 [전체 봉인 검증]이 같은 일을 한다. 봉인마다 {@link AuditSeals#verify(long)}로
 * 검증한다.
 * <li>실행이 끝나면 감사 로그({@code audit.seal.verify})에 실행 기록 한 행을 남긴다. 봉인 전체를 본 것이라 대상 {@code audit-seal}의 순번은 비어 있다. 상세에는 검증한
 * 범위({@value #FROM_SEQ}~{@value #TO_SEQ}), 검증한 수({@value #VERIFIED}), 결과별 수({@value #RESULTS}), 기록이 바뀐
 * 봉인({@value #MISMATCHED}), 범위 안에 있지만 파기되어 검증하지 않은 봉인({@value #SKIPPED}, 없으면 넣지 않는다)을 적는다. 봉인마다의 마지막 결과는
 * {@link SealCheckRepository#lastChecks()}가 행마다의 기록과 실행 기록 가운데 최근 것에서 읽는다.
 * <li>앱이 여러 개여도 한 번에 하나만 돈다: ShedLock 잠금 {@value #LOCK_NAME}을 쥔 쪽만 실행한다. 매일 검증과 [전체 봉인 검증]도 같은 잠금을 쓴다.
 * <li>[전체 봉인 검증]은 요청을 받은 앱이 뒤에서 실행하고, 화면은 진행(검증한 수/전체)을 조회한다. 다른 앱이 돌리는 중이면 진행 수는 모르고 "검증 중"만 안다.
 * <li>결과가 다른 봉인을 처음 찾으면 최고관리자에게 이메일로 알린다. 같은 봉인은 다시 보내지 않는다(감사 기록 {@code audit.seal.mismatch-alert}로 판단). 대시보드 점검 알림은
 * 봉인의 마지막 검증 결과가 다른 동안 계속 보인다.
 * </ul>
 */
public class SealChecks {

    /** 전체 검증의 ShedLock 잠금 이름. */
    public static final String LOCK_NAME = "kasl.audit.seal-verify";

    /** 매일 검증의 감사 기록 행위자 이름. */
    public static final String DAILY_ACTOR = "audit-seal-check";

    /** 잠금을 쥐는 최대 시간. 앱이 검증 중에 멈추면 이 시간 뒤에 다시 시작할 수 있다. */
    static final Duration LOCK_AT_MOST_FOR = Duration.ofHours(6);

    /** 감사 기록 상세의 검증 방식: 매일 검증. */
    static final String RUN_DAILY = "daily";

    /** 감사 기록 상세의 검증 방식: [전체 봉인 검증]. */
    static final String RUN_ALL = "all";

    /** 실행 기록 상세: 검증한 범위의 처음 봉인 순번. */
    static final String FROM_SEQ = "fromSeq";

    /** 실행 기록 상세: 검증한 범위의 끝 봉인 순번. */
    static final String TO_SEQ = "toSeq";

    /** 실행 기록 상세: 검증한 봉인 수(결과가 이상 없음 또는 기록이 바뀜인 것). */
    static final String VERIFIED = "verified";

    /** 실행 기록 상세: 결과별 봉인 수({@code OK}, {@code MISMATCH}, 검증 중에 파기되면 {@code PURGED}). */
    static final String RESULTS = "results";

    /** 실행 기록 상세: 기록이 바뀐 봉인 순번 목록(보통 비어 있다). */
    static final String MISMATCHED = "mismatched";

    /** 실행 기록 상세: 범위 안에 있지만 파기되어 검증하지 않은 봉인 순번 목록. 없으면 키를 넣지 않는다. */
    static final String SKIPPED = "skipped";

    private static final Logger log = LoggerFactory.getLogger(SealChecks.class);

    private final AuditSeals seals;

    private final AuditLog auditLog;

    private final SealCheckRepository repository;

    private final LockProvider lockProvider;

    private final Supplier<@Nullable SealMismatchMails> mails;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /** 이 앱에서 돌고 있는 전체 검증의 진행. 돌고 있지 않으면 {@code null}. */
    private final AtomicReference<@Nullable Progress> current = new AtomicReference<>();

    /**
     * @param seals
     *            봉인
     * @param auditLog
     *            검증 기록과 알림 기록을 남길 감사 로그
     * @param repository
     *            마지막 검증과 잠금 조회
     * @param lockProvider
     *            ShedLock 잠금({@code kasl.shedlock})
     * @param mails
     *            최고관리자에게 보낼 이메일. 메일 구성이 없으면 {@code null}을 준다
     * @param transactionManager
     *            알림 기록과 발송 대기를 한 트랜잭션으로 묶는다
     * @param clock
     *            현재 시각
     */
    public SealChecks(AuditSeals seals, AuditLog auditLog, SealCheckRepository repository, LockProvider lockProvider,
            Supplier<@Nullable SealMismatchMails> mails, PlatformTransactionManager transactionManager, Clock clock) {
        this.seals = seals;
        this.auditLog = auditLog;
        this.repository = repository;
        this.lockProvider = lockProvider;
        this.mails = mails;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 전체 검증의 진행.
     *
     * @param running
     *            어느 앱에서든 전체 검증이 돌고 있는지
     * @param done
     *            검증한 봉인 수. 다른 앱이 돌리고 있으면 {@code null}
     * @param total
     *            검증할 봉인 수. 다른 앱이 돌리고 있으면 {@code null}
     */
    public record Status(boolean running, @Nullable Integer done, @Nullable Integer total) {
    }

    /**
     * 한 번의 전체 검증 결과.
     *
     * @param total
     *            검증한 봉인 수
     * @param mismatched
     *            결과가 다른 봉인의 순번
     */
    public record Summary(int total, List<Long> mismatched) {
    }

    private record Progress(int done, int total) {
    }

    /**
     * 매일 검증: 잠금을 얻으면 이 스레드에서 끝까지 검증한다. 다른 검증이 돌고 있으면 건너뛴다(그 검증이 같은 봉인을 본다).
     *
     * @return 결과. 건너뛰었으면 빈 값
     */
    public Optional<Summary> verifyAllDaily() {
        Optional<SimpleLock> lock = tryLock();
        if (lock.isEmpty()) {
            log.info("다른 봉인 전체 검증이 실행 중이라 이번 매일 검증을 건너뜁니다");
            return Optional.empty();
        }
        List<AuditSeal> targets = targets();
        current.set(new Progress(0, targets.size()));
        try {
            return Optional.of(run(targets, AuditActor.system(DAILY_ACTOR), AuditChannel.SYSTEM, RUN_DAILY));
        } finally {
            lock.get()
                    .unlock();
            current.set(null);
        }
    }

    /**
     * [전체 봉인 검증]: 잠금을 얻고 뒤에서 검증을 시작한 뒤 바로 돌아온다.
     *
     * @param actor
     *            요청한 최고관리자. 검증 기록의 행위자가 된다
     * @return 시작할 때의 진행(검증할 봉인 수)
     * @throws ConflictException
     *             이미 전체 검증(매일 검증 포함)이 돌고 있을 때
     */
    public Status start(AuditActor actor) {
        if (current.get() != null) {
            throw running();
        }
        SimpleLock lock = tryLock().orElseThrow(SealChecks::running);
        List<AuditSeal> targets;
        try {
            targets = targets();
            current.set(new Progress(0, targets.size()));
        } catch (RuntimeException e) {
            lock.unlock();
            throw e;
        }
        Thread.ofPlatform()
                .daemon()
                .name("kasl-seal-check")
                .start(() -> {
                    try {
                        run(targets, actor, AuditChannel.UI, RUN_ALL);
                    } catch (RuntimeException e) {
                        log.error("봉인 전체 검증이 중간에 실패했습니다", e);
                    } finally {
                        lock.unlock();
                        current.set(null);
                    }
                });
        return new Status(true, 0, targets.size());
    }

    /**
     * 전체 검증의 진행. 이 앱에서 돌고 있으면 검증한 수까지, 다른 앱에서 돌고 있으면 "돌고 있음"만 안다.
     */
    public Status status() {
        Progress progress = current.get();
        if (progress != null) {
            return new Status(true, progress.done(), progress.total());
        }
        if (repository.lockHeld(LOCK_NAME)) {
            return new Status(true, null, null);
        }
        return new Status(false, null, null);
    }

    /**
     * 봉인마다 감사 로그에 남은 마지막 검증(순번 순서, 파기한 봉인 포함).
     */
    public List<SealCheckRepository.LastCheck> lastChecks() {
        return repository.lastChecks();
    }

    /**
     * 파기하지 않은 봉인 가운데 마지막 검증 결과가 "기록이 바뀜"인 것의 순번(작은 것부터). 대시보드 점검 알림이 쓴다.
     */
    public List<Long> mismatched() {
        return repository.lastChecks()
                .stream()
                .filter(check -> !check.purged() && check.result() == SealVerification.MISMATCH)
                .map(SealCheckRepository.LastCheck::seq)
                .toList();
    }

    /**
     * 결과가 다른 봉인 가운데 아직 알리지 않은 것을 최고관리자에게 이메일로 알린다. 행마다의 [검증]도 부른다.
     *
     * @param seqs
     *            이번에 결과가 다르게 나온 봉인의 순번
     */
    public void notifyMismatches(List<Long> seqs) {
        if (seqs.isEmpty()) {
            return;
        }
        SealMismatchMails sender = mails.get();
        if (sender == null) {
            return;
        }
        Set<Long> alerted = alreadyAlerted();
        List<Long> fresh = seqs.stream()
                .filter(seq -> !alerted.contains(seq))
                .distinct()
                .sorted()
                .toList();
        if (fresh.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            int sent = sender.send(fresh, now);
            if (sent == 0) {
                // 받을 최고관리자가 없으면 적지 않는다: 이메일을 확인한 최고관리자가 생기면 다음 검증에서 알린다
                log.warn("결과가 다른 봉인 {}을 알릴 최고관리자의 확인된 이메일이 없습니다", fresh);
                return;
            }
            auditLog.record(AuditEntry.builder(CoreAuditAction.AUDIT_SEAL_MISMATCH_ALERT)
                    .actor(AuditActor.system(DAILY_ACTOR))
                    .channel(AuditChannel.SYSTEM)
                    .detail("seals", fresh)
                    .detail("recipients", sent)
                    .build());
        });
    }

    private Summary run(List<AuditSeal> targets, AuditActor actor, AuditChannel channel, String run) {
        List<Long> mismatched = new ArrayList<>();
        List<Long> verified = new ArrayList<>();
        Map<String, Integer> results = new TreeMap<>();
        int done = 0;
        try {
            for (AuditSeal seal : targets) {
                SealVerification result = seals.verify(seal.seq());
                if (result != SealVerification.NOT_FOUND) {
                    results.merge(result.name(), 1, Integer::sum);
                }
                if (result == SealVerification.OK || result == SealVerification.MISMATCH) {
                    verified.add(seal.seq());
                }
                if (result == SealVerification.MISMATCH) {
                    mismatched.add(seal.seq());
                }
                done++;
                current.set(new Progress(done, targets.size()));
            }
        } finally {
            // 중간에 실패해도 그때까지 검증한 범위를 남긴다: 찾은 불일치가 기록에서 빠지지 않게
            recordRun(targets.subList(0, done), verified, results, mismatched, actor, channel, run);
        }
        if (mismatched.isEmpty()) {
            log.info("봉인 전체 검증: {}개 이상 없음", targets.size());
        } else {
            log.error("봉인 전체 검증: {}개 가운데 결과가 다른 봉인 {}", targets.size(), mismatched);
        }
        notifyMismatches(mismatched);
        return new Summary(targets.size(), List.copyOf(mismatched));
    }

    /**
     * 실행 기록 한 행을 남긴다. 범위는 이번에 검증하려 한 봉인의 처음·끝 순번이고, 그 사이에서 이상 없음·기록이 바뀜으로 검증하지 못한 봉인(이미 파기됐거나 검증 중에 파기된 것)은
     * {@value #SKIPPED}에 적어 마지막 결과를 셀 때 빼게 한다.
     */
    private void recordRun(List<AuditSeal> attempted, List<Long> verified, Map<String, Integer> results,
            List<Long> mismatched, AuditActor actor, AuditChannel channel, String run) {
        AuditEntry.Builder entry = AuditEntry.builder(CoreAuditAction.AUDIT_SEAL_VERIFY)
                .actor(actor)
                .channel(channel)
                .target(SealCheckRepository.TARGET_TYPE, null)
                .detail("run", run);
        if (!attempted.isEmpty()) {
            long from = attempted.getFirst()
                    .seq();
            long to = attempted.getLast()
                    .seq();
            Set<Long> checked = new HashSet<>(verified);
            List<Long> skipped = seals.findAll()
                    .stream()
                    .map(AuditSeal::seq)
                    .filter(seq -> seq >= from && seq <= to && !checked.contains(seq))
                    .sorted()
                    .toList();
            entry.detail(FROM_SEQ, from)
                    .detail(TO_SEQ, to);
            if (!skipped.isEmpty()) {
                entry.detail(SKIPPED, skipped);
            }
        }
        auditLog.recordInNewTransaction(entry.detail(VERIFIED, verified.size())
                .detail(RESULTS, results)
                .detail(MISMATCHED, List.copyOf(mismatched))
                .build());
    }

    /** 파기하지 않은 봉인을 오래된 것부터. */
    private List<AuditSeal> targets() {
        return seals.findAll()
                .stream()
                .filter(seal -> seal.purgedAt() == null)
                .sorted(Comparator.comparingLong(AuditSeal::seq))
                .toList();
    }

    private Optional<SimpleLock> tryLock() {
        // ShedLock은 만든 시각에서 남은 시간을 셈하므로 테스트용 시계가 아니라 실제 시각을 준다(잠금 시각은 DB 시각으로 적힌다)
        return lockProvider.lock(new LockConfiguration(Instant.now(), LOCK_NAME, LOCK_AT_MOST_FOR, Duration.ZERO));
    }

    private Set<Long> alreadyAlerted() {
        Set<Long> alerted = new HashSet<>();
        List<AuditRecord> records = auditLog.find(AuditLogQuery.builder()
                .action(CoreAuditAction.AUDIT_SEAL_MISMATCH_ALERT)
                .build(), PageRequest.of(0, 1000))
                .getContent();
        for (AuditRecord record : records) {
            if (record.detail()
                    .get("seals") instanceof List<?> list) {
                for (Object value : list) {
                    if (value instanceof Number number) {
                        alerted.add(number.longValue());
                    }
                }
            }
        }
        return alerted;
    }

    private static ConflictException running() {
        return new ConflictException("kasl.audit.error.seal-check-running");
    }
}
