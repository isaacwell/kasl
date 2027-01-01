package dev.isaacwell.kasl.commerce.internal.restore;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreSource;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.replay.ReplayReport;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 백업에서 복원한 것을 감지하고 관리자에게 알리며, 정기 결제의 자동 결제를 보류한다. 같은 회차를 두 번 결제하지 않는 것은 결제하기 전의 조회가 보장하고, 보류는 기록이 남지 않은 기간에 해지한 구매자에게
 * 결제하지 않게 한다.
 *
 * <p>
 * 감지하는 방법은 세 가지다: 복원 뒤의 다시 적용 명령, DB와 기록 파일의 표시 비교, DB에 없는 결제를 업체에서 발견함. 상태를 DB에 저장하므로 다시 복원하면 상태도 되돌아가고 다시 감지한다.
 */
public class RestoreGuard {

    /** 마지막 표시보다 먼저 기록한 것도 읽는 시간. 인스턴스마다 시계가 조금 다를 수 있다. */
    private static final Duration MARGIN = Duration.ofDays(1);

    /** 업체와 이 사이트의 시계가 다를 수 있는 시간. */
    private static final Duration CLOCK_MARGIN = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(RestoreGuard.class);

    private final RestoreState state;

    private final CommerceReplay replay;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB
     * @param replay
     *            다시 적용 기록
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public RestoreGuard(JdbcClient jdbcClient, CommerceReplay replay, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.state = new RestoreState(jdbcClient);
        this.replay = replay;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 화면에 표시하는 보류의 상태.
     *
     * @param adopted
     *            업체의 결제를 반영한 회차의 수
     */
    public record Status(boolean held, @Nullable RestoreSource source, @Nullable Instant detectedAt,
            @Nullable Instant lostSince, @Nullable Instant logUntil, int adopted, @Nullable Instant releasedAt,
            @Nullable String releasedBy) {
    }

    /** 지금의 상태. */
    public Status status() {
        RestoreState.Row row = state.read();
        return new Status(row.held(), row.source(), row.detectedAt(), row.lostSince(), row.logUntil(), row.adopted(),
                row.releasedAt(),
                row.releasedBy());
    }

    /** 자동 결제를 보류하고 있는지. */
    public boolean held() {
        return state.read()
                .held();
    }

    /** 복원한 DB에 있던 결제인지. 백업 뒤에 처리한 환급이 기록에 없을 수 있다. */
    public boolean suspect(Instant paymentCreatedAt) {
        Instant detectedAt = detectedAt();
        return detectedAt != null && paymentCreatedAt.isBefore(detectedAt);
    }

    /** 업체의 환급이 복원으로 사라진 기록인지. */
    public enum Lost {

        /** 표시를 남긴 뒤부터 복원을 감지하기 전까지 환급했다. */
        YES,

        /** 환급한 시각을 알 수 없거나, 표시를 남긴 때와 가까워 시계의 차이로 달라질 수 있다. */
        UNKNOWN,

        /** 표시를 남기기 전이나 복원을 감지한 뒤에 환급했다. */
        NO
    }

    /**
     * 복원한 DB에 없는 업체의 환급이 복원으로 사라진 기록일 수 있는지. 감지하기 직전의 표시보다 먼저 환급한 것은 백업에 있어야 하므로, 처음부터 이 사이트에서 환급하지 않은 것이다.
     *
     * @param refundedAt
     *            업체가 알려 준 환급의 시각
     */
    public Lost lost(@Nullable Instant refundedAt) {
        RestoreState.Row row = state.read();
        Instant detectedAt = row.detectedAt();
        Instant since = row.lostSince();
        if (detectedAt == null) {
            return Lost.NO;
        }
        if (refundedAt == null) {
            return Lost.UNKNOWN;
        }
        if (refundedAt.isAfter(detectedAt) || (since != null && refundedAt.isBefore(since.minus(CLOCK_MARGIN)))) {
            return Lost.NO;
        }
        return since != null && refundedAt.isBefore(since) ? Lost.UNKNOWN : Lost.YES;
    }

    /** 복원을 마지막으로 감지한 때. */
    public @Nullable Instant detectedAt() {
        return state.read()
                .detectedAt();
    }

    /**
     * DB와 기록 파일의 표시를 비교하고, 다르면 보류를 시작한다. 비교한 뒤 새 표시를 남긴다. 기록은 커밋 직전에 파일에 남으므로 행을 잠근 뒤에 파일을 읽는다: 잠그지 않으면 아직 커밋하지 않은 다른
     * 트랜잭션의 표시를 보고 복원한 것으로 오인한다.
     */
    public void check() {
        if (!replay.enabled()) {
            return;
        }
        transaction.executeWithoutResult(status -> {
            RestoreState.Row row = state.lock();
            Instant markedAt = row.markedAt();
            long written = replay.markInFiles(markedAt == null ? Instant.EPOCH : markedAt.minus(MARGIN));
            if (written != row.mark()) {
                log.warn("DB와 다시 적용 기록의 표시가 다릅니다. 백업에서 복원했거나 기록 폴더 없이 서버를 이전한 것으로 보입니다: DB {}, 기록 {}", row.mark(),
                        written);
                state.raise(written);
                start(row, RestoreSource.MARK, row.markedAt(), null);
            }
            replay.mark();
        });
    }

    /** 복원 뒤의 다시 적용을 마쳤다. 여러 번 실행해도 보류가 하나다. */
    public void finish(ReplayReport report) {
        Instant logUntil = report.outcomes()
                .stream()
                .map(outcome -> outcome.record()
                        .at())
                .max(Comparator.naturalOrder())
                .orElse(null);
        transaction.executeWithoutResult(status -> {
            RestoreState.Row row = state.lock();
            boolean enabled = replay.enabled();
            long written = enabled ? replay.markInFiles(Instant.EPOCH) : 0;
            if (enabled && row.held() && written == row.mark()) {
                // 보류하는 중에 다시 적용을 다시 실행했다. 감지한 시각을 변경하면 그 사이에 만든 결제도 복원 전의 결제로 다루게 된다
                state.extendLog(logUntil);
            } else {
                start(row, RestoreSource.REPLAY, row.markedAt(), logUntil);
            }
            if (enabled) {
                // 앱을 시작할 때의 비교가 같은 복원을 다시 감지하지 않게 표시를 맞춘다
                state.raise(written);
                replay.mark();
            }
        });
    }

    /**
     * DB에 없는 회차의 결제를 업체에서 발견했다. 이미 감지한 복원으로 설명되는 회차이면 보류를 다시 시작하지 않는다. 정기 결제와 주문을 잠근 트랜잭션의 마지막에 호출한다.
     *
     * @param cycleStart
     *            그 회차의 시작일
     * @param adopted
     *            회차의 결제로 반영했는지
     */
    public void foundPayment(LocalDate cycleStart, boolean adopted) {
        RestoreState.Row row = state.lock();
        Instant detectedAt = row.detectedAt();
        boolean explained = row.held() || (detectedAt != null && !cycleStart.isAfter(KstTime.toDate(detectedAt)));
        if (!explained) {
            // 기록 폴더도 과거로 돌아가 표시로는 알 수 없었으므로 기록이 언제부터 없는지 알 수 없다
            start(row, RestoreSource.PROVIDER, null, null);
        }
        if (adopted) {
            state.countAdopted();
        }
    }

    /** 보류하는 중에 다시 복원했으면, 기록이 없는 기간은 먼저 감지한 복원의 기간부터다. */
    private void start(RestoreState.Row before, RestoreSource source, @Nullable Instant markedAt,
            @Nullable Instant logUntil) {
        Instant lostSince = before.held() ? earlier(before.lostSince(), markedAt) : markedAt;
        state.detect(source, lostSince, logUntil, clock.instant());
        log.warn("백업에서 복원한 것으로 보입니다. 관리자가 환급 화면이나 정기 결제 화면에서 확인할 때까지 정기 결제의 자동 결제를 보류합니다: {}", source);
        auditLog.record(AuditEntry.builder(RestoreAuditAction.HOLD)
                .actor(AuditActor.system())
                .target(RestoreAuditAction.RESTORE, "state")
                .detail("source", source.name())
                .build());
    }

    /** 더 이른 때. 하나라도 알 수 없으면 {@code null}이다. */
    private static @Nullable Instant earlier(@Nullable Instant first, @Nullable Instant second) {
        if (first == null || second == null) {
            return null;
        }
        return first.isBefore(second) ? first : second;
    }

    /**
     * 보류를 해제한다.
     *
     * @param shownAt
     *            관리자가 화면에서 확인한 보류의 시작
     * @param by
     *            해제하는 사람
     * @param counts
     *            감사 로그에 남길 그때의 건수
     */
    public void release(Instant shownAt, String by, Map<String, Integer> counts) {
        transaction.executeWithoutResult(status -> {
            RestoreState.Row row = state.lock();
            if (!row.held() || !shownAt.equals(row.detectedAt())) {
                throw CommerceErrors.coded(CommerceErrors.RESTORE_HOLD_CHANGED, "restore-hold-changed");
            }
            state.release(by, clock.instant());
            AuditEntry.Builder entry = AuditEntry.builder(RestoreAuditAction.RELEASE)
                    .target(RestoreAuditAction.RESTORE, "state");
            counts.forEach(entry::detail);
            auditLog.record(entry.build());
        });
    }
}
