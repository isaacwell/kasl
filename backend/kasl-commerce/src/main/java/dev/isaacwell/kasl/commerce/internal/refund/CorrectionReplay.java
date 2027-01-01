package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.ReplayValues;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;

/**
 * 환급 금액의 정정의 다시 적용. 정정한 이유와 근거에는 개인정보가 있을 수 있어 기록하지 않으므로 정정하지 않고, 관리자가 다시 정정해야 하는 대상만 알린다.
 *
 * @param store
 *            환급
 */
public record CorrectionReplay(RefundStore store) implements ReplayHandler {

    @Override
    public String kind() {
        return CommerceReplay.REFUND_CORRECT;
    }

    @Override
    public ReplayResult apply(ReplayRecord record) {
        if (store.corrected(ReplayValues.text(record, "requestKey"))) {
            return ReplayResult.skipped("이미 정정한 환급입니다");
        }
        return ReplayResult.appliedClosed("관리자가 다시 정정해야 합니다: 주문 " + ReplayValues.text(record, "orderNumber")
                + ", 환급 " + ReplayValues.target(record) + ", 정정한 뒤 더 환급할 금액 " + ReplayValues.number(record, "amount")
                + "원");
    }
}
