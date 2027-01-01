package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.ReplayValues;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;
import java.time.Clock;

/**
 * 백업 뒤에 만든 결제 시도를 복원한 DB에 다시 추가한다. 결제되었는지는 기록하지 않으므로 앱의 주기 작업이 업체에 조회해 확정한다.
 */
public final class PaymentReplayHandlers {

    private PaymentReplayHandlers() {
    }

    /**
     * 결제 시도의 추가.
     *
     * @param attempts
     *            결제 시도
     * @param clock
     *            시계
     */
    public record Open(AttemptStore attempts, Clock clock) implements ReplayHandler {

        @Override
        public String kind() {
            return CommerceReplay.PAYMENT_OPEN;
        }

        @Override
        public ReplayResult apply(ReplayRecord record) {
            boolean added = attempts.insertForReplay(ReplayValues.target(record), ReplayValues.text(record,
                    "orderNumber"), PaymentOrigin.valueOf(ReplayValues.text(record, "origin")),
                    ReplayValues.text(
                            record, "provider"),
                    ReplayValues.text(record, "attemptRef"), ReplayValues.number(record,
                            "amount"),
                    ReplayValues.instant(record, "createdAt"), ReplayValues.instant(record,
                            "settlesBy"),
                    clock.instant());
            return added ? ReplayResult.applied() : ReplayResult.skipped("주문이 복원한 DB에 없거나 기록과 다르거나, 이미 있는 결제 시도입니다");
        }
    }

    /**
     * 업체의 결제 번호.
     *
     * @param attempts
     *            결제 시도
     */
    public record Confirm(AttemptStore attempts) implements ReplayHandler {

        @Override
        public String kind() {
            return CommerceReplay.PAYMENT_CONFIRM;
        }

        @Override
        public ReplayResult apply(ReplayRecord record) {
            return attempts.rememberForReplay(ReplayValues.text(record, "attemptRef"), ReplayValues.text(record,
                    "providerPaymentId"))
                            ? ReplayResult.applied()
                            : ReplayResult.skipped("결제 시도가 복원한 DB에 없거나 이미 업체의 결제 번호가 있습니다");
        }
    }
}
