package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 감사 로그의 봉인, 검증, 파기.
 *
 * <p>
 * 실제 일은 {@code migrator} 소유의 {@code SECURITY DEFINER} 함수({@code kasl_audit.seal}, {@code verify_seal}, {@code purge})가
 * 한다. 앱은 실행 권한만 갖고 봉인 테이블은 읽기만 한다. 앱이 탈취되어도 봉인 값을 고치거나 최근 기록을 지울 수 없게 하기 위해서다.
 */
public class AuditSeals {

    /** 봉인 시도 횟수. */
    static final int SEAL_ATTEMPTS = 3;

    private static final Logger log = LoggerFactory.getLogger(AuditSeals.class);

    private final AuditSealRepository repository;

    private final AuditLog auditLog;

    private final Duration lockTimeout;

    private final TransactionTemplate newTransaction;

    private final TransactionTemplate transaction;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param auditLog
     *            파기를 기록할 감사 로그
     * @param lockTimeout
     *            봉인이 감사 테이블 잠금을 기다리는 한도(시도 한 번마다)
     */
    public AuditSeals(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
            Duration lockTimeout) {
        this.repository = new AuditSealRepository(jdbcClient);
        this.auditLog = auditLog;
        this.lockTimeout = lockTimeout;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * 직전 봉인 이후의 기록을 봉인한다. 봉인할 기록이 없으면 아무것도 하지 않는다.
     *
     * <p>
     * 봉인 함수는 감사 테이블에 새 기록을 막는 잠금을 걸어 기록 중이던 트랜잭션이 끝나기를 기다린다. 잠금은 트랜잭션이 끝나야 풀리므로 함수만 부르는 짧은 별도 트랜잭션으로 실행한다. 한도 안에 잠금을 얻지
     * 못하면 {@value #SEAL_ATTEMPTS}번까지 다시 시도한다.
     *
     * <p>
     * 감사 기록을 쓴 트랜잭션 안에서 부르면 자기 자신을 기다리다 실패한다. 예약 작업처럼 트랜잭션 밖에서 부른다.
     *
     * @return 새 봉인. 봉인할 기록이 없었으면 빈 값
     * @throws AuditSealFailedException
     *             여러 번 시도해도 잠금을 얻지 못했을 때
     */
    public Optional<AuditSeal> seal() {
        DataAccessException lastFailure = null;
        for (int attempt = 1; attempt <= SEAL_ATTEMPTS; attempt++) {
            try {
                Long seq = newTransaction
                        .execute(status -> repository.seal(Math.toIntExact(lockTimeout.toMillis())));
                if (seq == null || seq == 0) {
                    return Optional.empty();
                }
                log.info("감사 로그 봉인: 순번 {}", seq);
                return findBySeq(seq);
            } catch (DataAccessException e) {
                if (!AuditSealRepository.isLockTimeout(e)) {
                    throw e;
                }
                lastFailure = e;
                log.warn("감사 로그 봉인이 잠금을 얻지 못했습니다({}/{}). 기록 중인 트랜잭션이 끝나지 않았습니다", attempt, SEAL_ATTEMPTS);
            }
        }
        throw new AuditSealFailedException(SEAL_ATTEMPTS,
                lastFailure == null ? new IllegalStateException() : lastFailure);
    }

    /**
     * 봉인 하나의 값을 다시 계산해 봉인할 때의 값과 비교한다.
     */
    public SealVerification verify(long seq) {
        String result = transaction.execute(status -> repository.verify(seq));
        if (result == null) {
            throw new IllegalStateException("봉인 검증 결과를 받지 못했습니다");
        }
        return SealVerification.valueOf(result);
    }

    /**
     * 파기하지 않은 모든 봉인을 검증해 값이 다른 봉인의 순번을 돌려준다.
     */
    public List<Long> findMismatched() {
        List<Long> mismatched = new ArrayList<>();
        for (AuditSeal seal : findAll()) {
            if (seal.purgedAt() == null && verify(seal.seq()) == SealVerification.MISMATCH) {
                mismatched.add(seal.seq());
            }
        }
        return mismatched;
    }

    /**
     * 보관 기간({@link ComplianceDefaults#AUDIT_LOG_RETENTION}, 3년)이 지난 기록을 봉인 단위로 파기한다.
     *
     * <p>
     * 단위의 모든 행이 기간을 넘긴 봉인만 지운다. 하한은 DB 함수 안에서도 강제하므로 이 메소드를 거치지 않고 더 짧은 기간으로 부를 수 없다. 파기한 사실은 감사 로그에 남긴다.
     *
     * @return 파기한 봉인의 순번(순서대로). 없으면 빈 목록
     */
    public List<Long> purgeExpired() {
        List<Long> purged = transaction.execute(status -> {
            List<long[]> rows = repository.purge(ComplianceDefaults.AUDIT_LOG_RETENTION.toString());
            if (rows.isEmpty()) {
                return List.<Long>of();
            }
            List<Long> seqs = new ArrayList<>();
            long deleted = 0;
            for (long[] row : rows) {
                seqs.add(row[0]);
                deleted += row[1];
            }
            auditLog.record(AuditEntry.builder(CoreAuditAction.AUDIT_PURGE)
                    .actor(AuditActor.system("audit-purge"))
                    .channel(AuditChannel.SYSTEM)
                    .detail("seals", seqs)
                    .detail("rows", deleted)
                    .detail("retention", ComplianceDefaults.AUDIT_LOG_RETENTION.toString())
                    .build());
            log.info("감사 로그 파기: 봉인 {}개, 행 {}개", seqs.size(), deleted);
            return seqs;
        });
        return purged == null ? List.of() : purged;
    }

    /**
     * 모든 봉인을 순번 순서로 읽는다(파기한 봉인 포함).
     */
    public List<AuditSeal> findAll() {
        return repository.findAll();
    }

    /**
     * 순번으로 봉인을 찾는다.
     */
    public Optional<AuditSeal> findBySeq(long seq) {
        return repository.findBySeq(seq);
    }
}
