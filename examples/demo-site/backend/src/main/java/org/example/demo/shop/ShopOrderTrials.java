package org.example.demo.shop;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderGuardStage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.example.demo.shop.ShopDtos.ShopOrderTrial;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자가 다음 주문 한 건의 실패나 거부를 예약해, 그때의 구매자 화면과 관리자 화면을 확인하는 기능. 실제 사이트에는 두지 않는다.
 *
 * <p>
 * 값을 DB가 아니라 메모리에 둔다: 실패한 처리의 트랜잭션은 취소되고 {@code OrderGuard}는 읽기 전용 트랜잭션에서 호출되므로 "한 번"을 DB에 기록할 수 없다. 앱을 다시 시작하면 예약이
 * 취소된다.
 */
@Component
@Profile(ShopFeature.SELLING)
class ShopOrderTrials {

    private final AuditLog auditLog;

    private final AtomicBoolean failNextConfirmation = new AtomicBoolean();

    private final AtomicReference<@Nullable OrderGuardStage> refuseNextAt = new AtomicReference<>(null);

    ShopOrderTrials(AuditLog auditLog) {
        this.auditLog = auditLog;
    }

    ShopOrderTrial current() {
        return new ShopOrderTrial(failNextConfirmation.get(), refuseNextAt.get());
    }

    /** 예약을 저장한다. 감사 로그를 기록하지 못하면 예약하지 않는다. */
    @Transactional
    public ShopOrderTrial update(ShopOrderTrial trial) {
        auditLog.record(AuditEntry.builder(ShopAction.TRIAL_UPDATE)
                .detail("failNextConfirmation", trial.failNextConfirmation())
                .detail("refuseNextAt", trial.refuseNextAt() == null
                        ? null
                        : trial.refuseNextAt()
                                .name())
                .build());
        failNextConfirmation.set(trial.failNextConfirmation());
        refuseNextAt.set(trial.refuseNextAt());
        return current();
    }

    /** 예약한 실패가 있으면 해제하고 {@code true}. */
    boolean takeFailure() {
        return failNextConfirmation.getAndSet(false);
    }

    /** 이 단계에 예약한 거부가 있으면 해제하고 {@code true}. */
    boolean takeRefusal(OrderGuardStage stage) {
        return refuseNextAt.compareAndSet(stage, null);
    }
}
