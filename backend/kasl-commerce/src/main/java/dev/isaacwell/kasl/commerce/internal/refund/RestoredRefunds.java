package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.RestoreNotice;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.UnappliedRefund;
import dev.isaacwell.kasl.commerce.internal.RestoreOperations;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 환급 화면에서 확인하는 복원의 안내. 정기 결제를 제공하지 않는 사이트에는 정기 결제 화면이 없으므로 여기에서 확인을 끝낸다. */
public class RestoredRefunds implements RestoreOperations {

    private final RestoreGuard guard;

    private final RefundStore store;

    private final UnappliedRefunds unapplied;

    private final OrderActors actors;

    private final BooleanSupplier recurring;

    private final TransactionTemplate transaction;

    /**
     * @param guard
     *            백업에서 복원한 것의 감지
     * @param store
     *            환급
     * @param unapplied
     *            적용하지 못한 직접 환급
     * @param actors
     *            지금 처리하는 사람
     * @param recurring
     *            정기 결제를 제공하는 사이트인지
     * @param transactionManager
     *            트랜잭션
     */
    public RestoredRefunds(RestoreGuard guard, RefundStore store, UnappliedRefunds unapplied, OrderActors actors,
            BooleanSupplier recurring, PlatformTransactionManager transactionManager) {
        this.guard = guard;
        this.store = store;
        this.unapplied = unapplied;
        this.actors = actors;
        this.recurring = recurring;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public RestoreNotice notice() {
        RestoreGuard.Status status = guard.status();
        List<UnappliedRefund> remaining = unapplied.list();
        RefundStore.Restored refunds = store.restored();
        return new RestoreNotice(status.held(), status.held() && !recurring.getAsBoolean(), status.source(),
                status.detectedAt(),
                status.lostSince(), status.logUntil(), refunds.matched(), refunds.stopped(), remaining, status
                        .releasedAt(),
                status.releasedBy());
    }

    @Override
    public RestoreNotice release(Instant detectedAt) {
        if (recurring.getAsBoolean()) {
            throw CommerceErrors.conflict("restore-release-subscriptions");
        }
        guard.release(detectedAt, actors.current(), Map.of("unapplied", unapplied.list()
                .size()));
        return notice();
    }

    @Override
    public RestoreNotice confirmUnapplied(long id) {
        transaction.executeWithoutResult(status -> unapplied.confirm(id));
        return notice();
    }
}
