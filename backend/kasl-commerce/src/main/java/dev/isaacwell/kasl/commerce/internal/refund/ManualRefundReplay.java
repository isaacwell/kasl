package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.ReplayValues;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;

/**
 * 업체를 거치지 않은 환급의 다시 적용.
 *
 * @param refunds
 *            복원한 DB에 다시 추가하는 직접 환급
 */
public record ManualRefundReplay(UnappliedRefunds refunds) implements ReplayHandler {

    @Override
    public String kind() {
        return CommerceReplay.REFUND_MANUAL;
    }

    @Override
    public ReplayResult apply(ReplayRecord record) {
        String orderNumber = ReplayValues.text(record, "orderNumber");
        long amountWon = ReplayValues.number(record, "amount");
        UnappliedRefunds.Replayed replayed = refunds.replay(new UnappliedRefunds.Manual(ReplayValues.text(record,
                "requestKey"), ReplayValues.text(record, "attemptRef"), orderNumber, amountWon,
                RefundReason.valueOf(
                        ReplayValues.text(record, "reasonKind")),
                ReplayValues.instant(record, "completedAt")));
        return switch (replayed) {
            case APPLIED -> ReplayResult.applied();
            case SAVED -> ReplayResult.appliedClosed("결제가 확인되면 적용합니다. 적용하지 못한 것은 관리자가 환급 화면의 복원 안내에서 확인해야 합니다: 주문 "
                    + orderNumber + ", " + amountWon + "원");
            case KNOWN -> ReplayResult.skipped("이미 적용했거나 저장한 환급입니다");
        };
    }
}
