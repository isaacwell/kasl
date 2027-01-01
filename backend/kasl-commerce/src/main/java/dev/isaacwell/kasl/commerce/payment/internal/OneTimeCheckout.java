package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CheckoutStarter;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * 한 번만 결제하는 주문의 결제 시작. 결제 시도와 연결 주소만 만든다. 업체에는 구매자가 연결 주소를 열 때 시작을 요청한다: 결제창으로 가는 방법에 구매자의 정보가 있을 수 있어 저장하지 않는다.
 */
public class OneTimeCheckout implements CheckoutStarter {

    private final AttemptStore attempts;

    private final PaymentGateway gateway;

    private final Clock clock;

    /**
     * @param attempts
     *            결제 시도
     * @param gateway
     *            업체 구현
     * @param clock
     *            시계
     */
    public OneTimeCheckout(AttemptStore attempts, PaymentGateway gateway, Clock clock) {
        this.attempts = attempts;
        this.gateway = gateway;
        this.clock = clock;
    }

    @Override
    public boolean supports(StoredOrder order) {
        return order.recurringOrNull() == null && order.totalWon() > 0 && gateway.current()
                .isPresent();
    }

    @Override
    public void requireStartable(StoredOrder order) {
        PaymentExecution.requireMinimum(current(), order.totalWon());
    }

    @Override
    public Supplier<String> open(StoredOrder order, Locale locale) {
        PaymentProvider provider = current();
        Instant now = clock.instant();
        LaunchToken token = LaunchToken.create();
        Instant settlesBy = now.plus(provider.settlementWindow());
        attempts.insert(order.id(), PaymentOrigin.CHECKOUT, provider.key(), AttemptStatus.READY, order.totalWon(), token
                .hash(), null, now, settlesBy, PaymentPages.firstCheck(now, settlesBy));
        return () -> PaymentPages.path(token.value(), "launch");
    }

    private PaymentProvider current() {
        return gateway.current()
                .orElseThrow(() -> CommerceErrors.coded(CommerceErrors.PAYMENT_UNAVAILABLE, "payment-unavailable"));
    }
}
