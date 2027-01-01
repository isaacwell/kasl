package dev.isaacwell.kasl.replay;

import dev.isaacwell.kasl.replay.ReplayReport.FinisherOutcome;
import dev.isaacwell.kasl.replay.ReplayReport.Outcome;
import dev.isaacwell.kasl.replay.internal.ReplayFiles;
import dev.isaacwell.kasl.replay.internal.ReplayFiles.Batch;
import dev.isaacwell.kasl.replay.internal.ReplayRuns;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 기록 폴더의 줄을 읽어 처리기로 다시 적용한다. 서버 명령 {@code replay}가 부른다.
 *
 * <ul>
 * <li>기록은 시각, 인스턴스, 순번 순서로 적용한다.
 * <li>기록마다 트랜잭션을 따로 연다. 하나가 실패해도 그 기록만 되돌리고 다음으로 간다. 닫는 쪽 변경은 서로 독립이라 하나 때문에 나머지를 멈추지 않는 편이 안전하다.
 * <li>처리기가 건너뛴 기록은 안쪽 트랜잭션이 되돌리기로 표시했어도 실패가 아니라 건너뛴 것으로 보고한다.
 * <li>처리기가 없는 종류는 적용하지 못한 것으로 보고한다.
 * <li>이 DB에서 다시 적용을 끝낸 시각보다 앞선 기록은 적용하지 않는다({@link ReplayStatus#STALE}). 깨끗하게 끝낸 실행만 그 시각을 적는다.
 * <li>기록 폴더에서 읽지 못한 것(규칙에 맞지 않는 파일·폴더, 깨진 줄)이 있으면 깨끗한 결과가 아니다.
 * <li>미리 보기가 아니면 끝에 {@link ReplayFinisher}(공개 상태 재계산, 전체 캐시 퍼지)를 순서대로 부른다. 실패한 기록이 있어도 부른다.
 * </ul>
 */
public class ReplayRunner {

    private static final Logger log = LoggerFactory.getLogger(ReplayRunner.class);

    private final @Nullable Path dir;

    private final Map<String, ReplayHandler> handlers;

    private final List<ReplayFinisher> finishers;

    private final TransactionTemplate transaction;

    private final @Nullable ReplayRuns runs;

    private final Clock clock;

    /**
     * @param dir
     *            기록 폴더. {@code null}이면 실행할 수 없다
     * @param handlers
     *            등록된 처리기
     * @param finishers
     *            마무리 작업(실행 순서대로)
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     */
    public ReplayRunner(@Nullable Path dir, List<ReplayHandler> handlers, List<ReplayFinisher> finishers,
            PlatformTransactionManager transactionManager) {
        this(dir, handlers, finishers, transactionManager, null, Clock.systemUTC());
    }

    /**
     * @param dir
     *            기록 폴더. {@code null}이면 실행할 수 없다
     * @param handlers
     *            등록된 처리기
     * @param finishers
     *            마무리 작업(실행 순서대로)
     * @param transactionManager
     *            앱의 트랜잭션 관리자
     * @param runs
     *            다시 적용을 끝낸 시각을 두는 곳. {@code null}이면 끝낸 시각을 보지도 적지도 않는다
     * @param clock
     *            현재 시각의 출처
     */
    public ReplayRunner(@Nullable Path dir, List<ReplayHandler> handlers, List<ReplayFinisher> finishers,
            PlatformTransactionManager transactionManager, @Nullable ReplayRuns runs, Clock clock) {
        this.dir = dir;
        this.runs = runs;
        this.clock = clock;
        Map<String, ReplayHandler> byKind = new HashMap<>();
        for (ReplayHandler handler : handlers) {
            if (byKind.putIfAbsent(handler.kind(), handler) != null) {
                throw new IllegalStateException("같은 종류의 다시 적용 처리기가 두 번 등록됐습니다: " + handler.kind());
            }
        }
        this.handlers = Map.copyOf(byKind);
        this.finishers = List.copyOf(finishers);
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * 조건에 맞는 기록을 다시 적용한다.
     *
     * @throws IllegalStateException
     *             기록 폴더({@code kasl.replay.dir})가 설정되지 않았을 때
     */
    public ReplayReport run(ReplayOptions options) {
        Path directory = dir;
        if (directory == null) {
            throw new IllegalStateException("kasl.replay.dir이 설정되지 않아 다시 적용할 기록이 없습니다");
        }
        Instant completedBefore = runs == null ? null : transaction.execute(status -> runs.lastCompletedAt());
        Instant appStartedAt = runs == null ? null : transaction.execute(status -> runs.lastAppStartedAt());
        Batch batch = ReplayFiles.read(directory, options.since());
        List<Outcome> outcomes = new ArrayList<>();
        for (ReplayRecord record : batch.records()) {
            outcomes.add(process(record, options, completedBefore, appStartedAt));
        }
        List<FinisherOutcome> finisherOutcomes = new ArrayList<>();
        ReplayReport applied = new ReplayReport(options.dryRun(), outcomes, batch.tornLines(), List.of(),
                batch.unreadable(), batch.filesInRange(), completedBefore, appStartedAt);
        if (!options.dryRun()) {
            for (ReplayFinisher finisher : finishers) {
                finisherOutcomes.add(finish(finisher, applied));
            }
        }
        ReplayReport report = new ReplayReport(options.dryRun(), outcomes, batch.tornLines(), finisherOutcomes,
                batch.unreadable(), batch.filesInRange(), completedBefore, appStartedAt);
        if (!options.dryRun() && report.completable() && runs != null) {
            // 깨끗하게 끝냈을 때만 적는다. 실패가 남은 실행은 고친 뒤 그대로 다시 돌릴 수 있어야 한다.
            // 그 기간의 기록 파일이 하나도 없던 실행도 적지 않는다: 기록을 받은 뒤의 실행이 모두 건너뛰게 된다.
            Instant now = clock.instant();
            transaction.executeWithoutResult(status -> runs.complete(options.since(), now));
        }
        return report;
    }

    private Outcome process(ReplayRecord record, ReplayOptions options, @Nullable Instant completedBefore,
            @Nullable Instant appStartedAt) {
        if (options.excludes()
                .contains(record.id())
                || options.excludes()
                        .contains(record.kind())) {
            return new Outcome(record, ReplayStatus.EXCLUDED, null);
        }
        if (completedBefore != null && !options.reapply() && record.at()
                .isBefore(completedBefore)) {
            return new Outcome(record, ReplayStatus.STALE, null);
        }
        // 다시 적용을 끝낸 적이 없어도, 이 DB로 앱이 돈 뒤에는 옛 기록의 id를 새 대상이 받았을 수 있다.
        if (appStartedAt != null && !options.afterAppStart() && record.at()
                .isBefore(appStartedAt)) {
            return new Outcome(record, ReplayStatus.APP_STARTED, null);
        }
        ReplayHandler handler = handlers.get(record.kind());
        if (handler == null) {
            return new Outcome(record, ReplayStatus.NO_HANDLER, null);
        }
        if (options.dryRun()) {
            return new Outcome(record, ReplayStatus.PLANNED, null);
        }
        try {
            ReplayResult result = ReplayContext.during(record,
                    () -> transaction.execute(status -> applyIn(status, handler, record)));
            if (result == null) {
                throw new IllegalStateException("처리기가 결과를 반환하지 않았습니다: " + record.kind());
            }
            return new Outcome(record, result.status(), result.note());
        } catch (RuntimeException e) {
            log.error("다시 적용 실패: {} {}", record.id(), record.kind(), e);
            return new Outcome(record, ReplayStatus.FAILED, e.getClass()
                    .getSimpleName());
        }
    }

    /**
     * 처리기를 부르고, 건너뛴 기록이면 안쪽에서 되돌리기로 표시한 트랜잭션을 여기서 되돌린다.
     *
     * <p>
     * 처리기가 부르는 서비스는 이 트랜잭션에 참여한다. 서비스가 대상이 없음을 뒤늦게 알고 {@code setRollbackOnly()}를 부르거나, {@code @Transactional} 메소드가 던진
     * 예외를 처리기가 잡아 "건너뜀"으로 답하면 트랜잭션은 이미 커밋할 수 없는 상태다. 그대로 커밋하면 {@code UnexpectedRollbackException}이 나서 건너뛴 기록이 실패로 보고되고,
     * 다시 실행해도 끝나지 않는다. 바깥에서 되돌리기를 정하면 예외 없이 되돌린다.
     *
     * <p>
     * 표시가 없으면 되돌리지 않는다: 처리기가 규칙({@link ReplayHandler})을 어기고 저장한 뒤 "건너뜀"으로 답했을 때, 닫는 변경을 알리지 않고 버리는 것보다 남기는 것이 안전하다.
     */
    private static ReplayResult applyIn(TransactionStatus status, ReplayHandler handler, ReplayRecord record) {
        ReplayResult result = handler.apply(record);
        if (result != null && result.status() == ReplayStatus.SKIPPED && status.isRollbackOnly()) {
            status.setRollbackOnly();
        }
        return result;
    }

    private static FinisherOutcome finish(ReplayFinisher finisher, ReplayReport report) {
        try {
            finisher.finish(report);
            return new FinisherOutcome(finisher.name(), true);
        } catch (RuntimeException e) {
            log.error("다시 적용 마무리 작업 실패: {}", finisher.name(), e);
            return new FinisherOutcome(finisher.name(), false);
        }
    }
}
