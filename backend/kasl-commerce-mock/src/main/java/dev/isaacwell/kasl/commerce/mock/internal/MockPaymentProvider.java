package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentFailure;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentInquiry;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RefundOrder;
import dev.isaacwell.kasl.commerce.payment.RefundReport;
import dev.isaacwell.kasl.commerce.payment.ReturnedFailure;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 결제대행 업체를 대신하는 모의 결제. 자기 결제창을 표시하고, 구매자가 선택한 결과대로 확정·조회·환급에 답하며 통지를 실제 HTTP 요청으로 보낸다. 외부 서버를 호출하지 않는다.
 */
public class MockPaymentProvider implements PaymentProvider {

    /** 구현의 이름. */
    public static final String KEY = "mock";

    static final String PAYMENT_KEY = "paymentKey";

    static final String AMOUNT = "amount";

    /** 거절한 이유를 넣는 복귀 요청의 값. */
    protected static final String REASON = "reason";

    /** 결제할 수 있는 최소 금액. 실제 업체처럼 1원보다 크게 정해 최소 금액의 안내를 확인할 수 있게 한다. */
    private static final long MINIMUM_WON = 100;

    private static final long MISMATCH_WON = 1_000;

    private static final Map<String, String> REASONS = Map.of("balance", "잔액이 부족합니다", "limit", "한도를 초과했습니다", "issuer",
            "카드사가 승인을 거절했습니다");

    private static final SecureRandom RANDOM = new SecureRandom();

    private final MockPaymentStore store;

    private final MockNotices notices;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            저장
     * @param notices
     *            통지
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public MockPaymentProvider(MockPaymentStore store, MockNotices notices,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.notices = notices;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public Set<PaymentCapability> capabilities() {
        return Set.of(PaymentCapability.PARTIAL_REFUND, PaymentCapability.INQUIRE_BY_ATTEMPT_REF);
    }

    @Override
    public Duration settlementWindow() {
        return Duration.ofMinutes(30);
    }

    @Override
    public Duration callTimeout() {
        return Duration.ofSeconds(30);
    }

    @Override
    public long minimumAmountWon() {
        return MINIMUM_WON;
    }

    @Override
    public PaymentLaunch begin(PaymentBegin request) {
        if (request.amountWon() < MINIMUM_WON) {
            throw new PaymentProviderException(PaymentProviderException.Kind.INVALID_REQUEST, "모의 결제의 최소 금액은 "
                    + MINIMUM_WON + "원입니다", null);
        }
        MockPayment payment = store.open(request, "mock-" + random(), random(), clock.instant());
        return PaymentLaunch.redirect(request.returnUrl()
                .resolve(MockWindowController.path(payment.windowKey())));
    }

    /** 추측할 수 없는 값. */
    protected static String random() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return HexFormat.of()
                .formatHex(bytes);
    }

    @Override
    public Optional<String> providerPaymentId(PaymentReturn returned) {
        return Optional.ofNullable(returned.parameter(PAYMENT_KEY));
    }

    @Override
    public Optional<ReturnedFailure> returnedFailure(PaymentReturn returned) {
        String reason = returned.parameter(REASON);
        return reason == null
                ? Optional.empty()
                : Optional.of(ReturnedFailure.of(ReturnedFailure.Kind.REJECTED, REASONS.get(reason)));
    }

    /**
     * 구매자가 결제창에서 결과를 선택했다.
     *
     * @return 이동할 주소. 돌아가지 않는 상황이면 비어 있다
     */
    Optional<URI> choose(MockPayment window, MockScenario scenario, int installmentMonths, NextRefund nextRefund,
            int noticeDelaySeconds) {
        String reason = scenario.declineReason();
        Boolean captured = transaction.execute(status -> {
            MockPayment payment = store.lock(window.attemptRef())
                    .orElseThrow();
            if (payment.status() != MockPayment.Status.READY || scenario == MockScenario.BUYER_CANCELLED) {
                return Boolean.FALSE;
            }
            store.choose(payment.attemptRef(), reason == null
                    ? MockPayment.Status.AUTHENTICATED
                    : MockPayment.Status.DECLINED, scenario, installmentMonths, nextRefund, noticeDelaySeconds);
            if (scenario.capturedInWindow()) {
                capture(payment, scenario);
            }
            return scenario.capturedInWindow();
        });
        if (Boolean.TRUE.equals(captured) && scenario == MockScenario.NOTICE_FIRST) {
            notices.sendAndWait(window);
        } else if (Boolean.TRUE.equals(captured) && scenario.notifies()) {
            notices.send(window, Duration.ZERO);
        }
        if (scenario == MockScenario.NOT_RETURNED) {
            return Optional.empty();
        }
        if (scenario == MockScenario.BUYER_CANCELLED) {
            return Optional.of(window.cancelUrl());
        }
        UriComponentsBuilder location = UriComponentsBuilder.fromUri(window.returnUrl())
                .queryParam(PAYMENT_KEY, window.paymentKey());
        return Optional.of((reason == null
                ? location.queryParam(AMOUNT, window.amountWon())
                : location.queryParam(REASON, reason)).build()
                .toUri());
    }

    private void capture(MockPayment payment, @Nullable MockScenario scenario) {
        long amount = scenario == MockScenario.AMOUNT_MISMATCH
                ? payment.amountWon() + MISMATCH_WON
                : payment.amountWon();
        store.capture(payment.attemptRef(), amount, String.format(Locale.ROOT, "%08d", RANDOM.nextInt(100_000_000)),
                clock.instant());
    }

    @Override
    public PaymentReport complete(PaymentReturn returned) {
        Completed completed = Objects.requireNonNull(transaction.execute(status -> completeLocked(returned)));
        MockPayment payment = completed.payment();
        MockScenario scenario = payment == null ? null : payment.scenario();
        if (completed.captured() && payment != null && scenario != null && scenario.notifies()) {
            Duration delay = scenario == MockScenario.NOTICE_DELAYED
                    ? Duration.ofSeconds(payment.noticeDelaySeconds())
                    : Duration.ZERO;
            int times = scenario == MockScenario.NOTICE_DUPLICATED ? 3 : 1;
            for (int i = 0; i < times; i++) {
                notices.send(payment, delay);
            }
        }
        if (completed.captured() && scenario == MockScenario.RESPONSE_LOST) {
            throw lost("모의 결제: 확정했지만 응답을 보내지 않습니다");
        }
        return completed.report();
    }

    /** 확정의 결과. {@code captured}는 이번 요청이 대금을 확정했는지다. */
    private record Completed(@Nullable MockPayment payment, boolean captured, PaymentReport report) {
    }

    private Completed completeLocked(PaymentReturn returned) {
        String reference = returned.attemptRef();
        MockPayment payment = store.lock(reference)
                .orElse(null);
        boolean matches = payment != null && payment.paymentKey()
                .equals(returned.parameter(PAYMENT_KEY)) && payment.amountWon() == returned.amountWon() && String
                        .valueOf(payment.amountWon())
                        .equals(returned.parameter(AMOUNT));
        if (payment == null || !matches || payment.status() == MockPayment.Status.READY) {
            return new Completed(payment, false, PaymentReport.failed(reference, PaymentFailure.of(
                    PaymentFailureCategory.REJECTED, null))
                    .build());
        }
        boolean capture = payment.status() == MockPayment.Status.AUTHENTICATED;
        if (capture) {
            capture(payment, payment.scenario());
        }
        return new Completed(payment, capture, report(store.find(reference)
                .orElseThrow()));
    }

    /** 기억하는 결제로 결과를 만든다. */
    protected static PaymentReport report(MockPayment payment) {
        if (payment.status() == MockPayment.Status.DECLINED) {
            MockScenario scenario = payment.scenario();
            String reason = scenario == null ? null : scenario.declineReason();
            return PaymentReport.failed(payment.attemptRef(), PaymentFailure.of(PaymentFailureCategory.REJECTED,
                    reason == null ? null : REASONS.get(reason)))
                    .providerPaymentId(payment.paymentKey())
                    .build();
        }
        if (payment.status() != MockPayment.Status.PAID) {
            return PaymentReport.pending(payment.attemptRef())
                    .providerPaymentId(payment.paymentKey())
                    .build();
        }
        PaymentReport.Builder report = PaymentReport.paid(payment.attemptRef(), payment.capturedWon(), payment
                .refundedWon())
                .providerPaymentId(payment.paymentKey())
                .methodKind(PaymentMethodKind.CARD)
                .installmentMonths(payment.installmentMonths())
                .approvedAt(payment.approvedAt())
                .approvalNumber(payment.approvalNumber())
                .partiallyRefundable(true);
        payment.refunds()
                .forEach(refund -> report.refund(refund.number(), refund.amountWon(), refund.refundedAt()));
        return report.build();
    }

    @Override
    public PaymentReport inquire(PaymentInquiry inquiry) {
        return store.find(inquiry.attemptRef())
                .map(MockPaymentProvider::report)
                .orElseGet(() -> PaymentReport.notFound(inquiry.attemptRef()));
    }

    @Override
    public RefundReport refund(RefundOrder order) {
        Refunded refunded = Objects.requireNonNull(transaction.execute(status -> refundLocked(order)));
        MockPayment.Refund refund = refunded.refund();
        if (refund == null) {
            throw new PaymentProviderException(PaymentProviderException.Kind.REJECTED, "모의 결제가 환급을 거절했습니다", null);
        }
        if (refunded.lost()) {
            throw lost("모의 결제: 환급했지만 응답을 보내지 않습니다");
        }
        return RefundReport.refunded(refund.number(), refund.refundedAt());
    }

    /** 환급의 결과. {@code refund}가 비어 있으면 거절이다. */
    private record Refunded(MockPayment.@Nullable Refund refund, boolean lost) {
    }

    private Refunded refundLocked(RefundOrder order) {
        MockPayment payment = store.lock(order.attemptRef())
                .orElse(null);
        if (payment == null || payment.status() != MockPayment.Status.PAID) {
            return new Refunded(null, false);
        }
        MockPayment.Refund done = payment.refunds()
                .stream()
                .filter(refund -> refund.requestKey()
                        .equals(order.requestKey()))
                .findFirst()
                .orElse(null);
        if (done != null) {
            return new Refunded(done, false);
        }
        store.nextRefund(payment.attemptRef(), NextRefund.NORMAL);
        if (payment.nextRefund() == NextRefund.REJECTED || payment.refundedWon() + order.amountWon() > payment
                .capturedWon()) {
            return new Refunded(null, false);
        }
        MockPayment.Refund refund = new MockPayment.Refund(order.requestKey(), "mock-refund-" + random(), order
                .amountWon(), clock.instant());
        store.addRefund(payment, refund);
        return new Refunded(refund, payment.nextRefund() == NextRefund.LOST);
    }

    /** 처리했지만 응답을 보내지 않은 상황. */
    protected static PaymentProviderException lost(String message) {
        return new PaymentProviderException(PaymentProviderException.Kind.UNKNOWN_RESULT, message, null);
    }
}
