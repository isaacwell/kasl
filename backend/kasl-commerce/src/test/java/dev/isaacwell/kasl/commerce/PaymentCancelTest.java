package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderListQueries;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.commerce.payment.PaymentChecks;
import dev.isaacwell.kasl.commerce.payment.PaymentHint;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** 결제되었지만 사이트의 처리가 실패한 주문: 결제의 사실은 남고, 관리자가 다시 처리하거나 결제를 취소하며 둘 가운데 하나만 진행한다. */
@PaymentIntegrationTest
class PaymentCancelTest {

    private static final long AMOUNT = 10_000;

    @Autowired
    private PaymentTestSupport.Payments payments;

    @Autowired
    private PaymentTestSupport.RefundRecorder refunded;

    @Autowired
    private RefundOperations operations;

    @Autowired
    private RefundRunner runner;

    @Autowired
    private OrderCompletion completion;

    @Autowired
    private OrderListQueries orderQueries;

    @Autowired
    private PaymentChecks checks;

    @Autowired
    private TestOrderHandler handler;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        payments.reset();
    }

    /** 결제되었지만 사이트의 처리가 실패한 주문. */
    private PaymentTestSupport.Opened paidButUnconfirmed() {
        OrderView order = payments.orders()
                .place(CommerceFixtures.service(CommerceFixtures.member("buyer"), AMOUNT)
                        .build());
        PaymentTestSupport.Opened opened = payments.open(order);
        handler.failNext(1);
        payments.comeBack(opened);
        assertThat(payments.state(opened)).isEqualTo("PAID/PENDING");
        return opened;
    }

    private AdminBrowser manager() {
        return admins.loginWith("commerce-orders:VIEW", "commerce-orders:UPDATE", "commerce-refunds:VIEW",
                "commerce-refunds:UPDATE")
                .reauthenticate();
    }

    private static String path(PaymentTestSupport.Opened opened, String action) {
        return CommerceFixtures.ADMIN_ORDERS + "/" + opened.order()
                .id() + "/" + action;
    }

    private static MockHttpServletResponse cancel(AdminBrowser browser, PaymentTestSupport.Opened opened) {
        return browser.postJson(path(opened, "cancel-payment"), "{\"reason\":\"처리할 수 없음\"}");
    }

    private List<String> handled() {
        return handler.calls()
                .stream()
                .map(call -> call.method() + " " + call.order()
                        .voidCause()
                        .map(Enum::name)
                        .orElse("-") + " "
                        + call.order()
                                .paidWon()
                        + "-" + call.order()
                                .refundedWon())
                .toList();
    }

    @Test
    @DisplayName("사이트의 처리가 실패해도 결제의 사실은 남고, 통지가 여러 번 와도 관리자가 다시 처리해도 처리는 한 번이다")
    void retry_afterSiteFailure_confirmsOnce() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();
        AdminBrowser manager = manager();

        // When
        int retried = manager.post(path(opened, "retry"))
                .getStatus();
        for (int i = 0; i < 3; i++) {
            long asked = provider.calls("inquire");
            clock.advance(Duration.ofSeconds(20));
            checks.request(FakePaymentProvider.KEY, PaymentHint.attemptRef(opened.reference()));
            PaymentTestSupport.await(() -> provider.calls("inquire") > asked, () -> asked + "번 조회");
        }
        completion.retryPaidOrders();

        // Then
        assertThat(retried).isEqualTo(200);
        assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
        assertThat(handled()).containsExactly("confirmed - 10000-0");
        assertThat(cancel(manager.reauthenticate(), opened)
                .getStatus()).isEqualTo(409);
    }

    @Test
    @DisplayName("결제를 취소하면 전액을 환급한 뒤 주문을 무효로 하고, 사이트에는 무효만 한 번 전달하며 구매자에게 메일을 보낸다")
    void cancelPayment_succeeds_voidsOrder() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();

        // When
        int status = cancel(manager(), opened)
                .getStatus();
        completion.retryPaidOrders();
        outbox.deliverPending();

        // Then
        assertThat(status).isEqualTo(200);
        payments.awaitRefunds(opened, "SUCCEEDED module 10000");
        assertThat(payments.state(opened)).isEqualTo("PAID/VOID");
        assertThat(handled()).containsExactly("voided PAYMENT_CANCELLED 10000-10000");
        assertThat(refunded.amounts()).isEmpty();
        assertThat(mails.to("buyer@example.com")).hasSize(1);
        assertThat(CommerceFixtures.audits()).contains("commerce.payment.cancel");
    }

    @Test
    @DisplayName("결제 취소가 거절된 뒤 주문이 확인되면 결제를 취소할 이유가 없으므로 취소하지 못한 결제로 표시하지 않고, 그 취소를 다시 요청할 수 없다")
    void cancelPayment_rejectedThenConfirmed_isSettled() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();
        provider.nextRefund(order -> {
            throw FakePaymentProvider.rejected();
        });
        AdminBrowser manager = manager();
        cancel(manager, opened);
        int waiting = orderQueries.reviewCounts()
                .cancelFailed();

        // When
        manager.post(path(opened, "retry"));

        // Then
        assertThat(waiting).isEqualTo(1);
        assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
        assertThat(orderQueries.reviewCounts()
                .cancelFailed()).isZero();
        long failed = operations.ofOrder(opened.order()
                .id())
                .getFirst()
                .id();
        PaymentTestSupport.assertCode(catchThrowable(() -> operations.retry(failed)), "refund-not-retryable");
        assertThat(provider.refundedWon(opened.reference())).isZero();
    }

    @Test
    @DisplayName("취소를 업체가 거절하면 주문은 처리를 기다리는 상태로 남고, 다시 취소하면 같은 환급을 다시 요청한다")
    void cancelPayment_rejected_canBeRequestedAgain() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();
        provider.nextRefund(order -> {
            throw FakePaymentProvider.rejected();
        });
        AdminBrowser manager = manager();

        // When
        cancel(manager, opened);
        String rejected = payments.refunds(opened) + " " + payments.state(opened);
        cancel(manager, opened);

        // Then
        assertThat(rejected).isEqualTo("[FAILED module 10000] PAID/PENDING");
        payments.awaitRefunds(opened, "SUCCEEDED module 10000");
        assertThat(payments.state(opened)).isEqualTo("PAID/VOID");
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
    }

    @Test
    @DisplayName("취소의 응답을 받지 못한 동안에는 다시 처리할 수 없고, 조회로 확인하면 주문을 무효로 한다")
    void cancelPayment_responseLost_blocksRetryUntilInquiry() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();
        provider.nextRefund(order -> {
            provider.doRefund(order);
            throw FakePaymentProvider.lost();
        });
        AdminBrowser manager = manager();

        // When
        cancel(manager, opened);
        String lost = payments.refunds(opened) + " " + payments.state(opened);
        int retried = manager.post(path(opened, "retry"))
                .getStatus();
        completion.retryPaidOrders();
        clock.advance(Duration.ofMinutes(5));
        runner.runDue();

        // Then
        assertThat(lost).isEqualTo("[UNKNOWN module 10000] PAID/PENDING");
        assertThat(retried).isEqualTo(409);
        payments.awaitRefunds(opened, "SUCCEEDED module 10000");
        assertThat(payments.state(opened)).isEqualTo("PAID/VOID");
        assertThat(handled()).containsExactly("voided PAYMENT_CANCELLED 10000-10000");
        assertThat(provider.calls("refund")).isEqualTo(1);
    }

    @Test
    @DisplayName("다시 처리하는 중에 결제 취소를 요청하면 기다렸다가 거부한다")
    void cancelPayment_whileRetrying_isRefused() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();
        AtomicReference<Object> outcome = new AtomicReference<>("요청하지 않음");
        CompletableFuture<?>[] running = new CompletableFuture<?>[1];
        handler.during(() -> {
            running[0] = CompletableFuture.runAsync(() -> outcome.set(catchThrowable(() -> operations.cancelPayment(
                    opened.order()
                            .id(),
                    "처리할 수 없음"))));
            awaitLockWait();
        });

        // When
        OrderCompletion.Result result = completion.completePaid(opened.order()
                .id());
        running[0].join();

        // Then
        assertThat(result).isEqualTo(OrderCompletion.Result.CONFIRMED);
        PaymentTestSupport.assertCode(outcome.get(), "cancel-payment-status");
        assertThat(payments.refunds(opened)).isEmpty();
        assertThat(provider.calls("refund")).isZero();
    }

    @Test
    @DisplayName("결제를 취소하는 중에는 다시 처리해도 주문을 확인하지 않는다")
    void completePaid_whileCancelling_isNotConfirmable() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();
        List<OrderCompletion.Result> results = new CopyOnWriteArrayList<>();
        provider.nextRefund(order -> {
            results.add(completion.completePaid(opened.order()
                    .id()));
            return provider.doRefund(order);
        });

        // When
        operations.cancelPayment(opened.order()
                .id(), "처리할 수 없음");

        // Then
        assertThat(results).containsExactly(OrderCompletion.Result.NOT_CONFIRMABLE);
        assertThat(payments.state(opened)).isEqualTo("PAID/VOID");
        assertThat(handled()).containsExactly("voided PAYMENT_CANCELLED 10000-10000");
    }

    @Test
    @DisplayName("트랜잭션 안에서 결제 취소를 요청하면 환급을 만들지 않고 예외가 발생한다")
    void cancelPayment_insideTransaction_isRefused() {
        // Given
        PaymentTestSupport.Opened opened = paidButUnconfirmed();

        // When & Then
        assertThatThrownBy(() -> payments.transaction()
                .executeWithoutResult(status -> operations.cancelPayment(opened.order()
                        .id(), "처리할 수 없음")))
                .isInstanceOf(IllegalStateException.class);
        assertThat(payments.refunds(opened)).isEmpty();
    }

    private static void awaitLockWait() {
        PaymentTestSupport.await(() -> CommerceFixtures.superuser()
                .sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()"
                        + " AND wait_event_type = 'Lock'")
                .query(Long.class)
                .single() > 0, () -> "잠금을 기다리는 트랜잭션이 없습니다");
    }
}
