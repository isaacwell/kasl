package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.OrderDtos;
import dev.isaacwell.kasl.commerce.internal.OrderListQueries;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.commerce.payment.PaymentChecks;
import dev.isaacwell.kasl.commerce.payment.PaymentHint;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentAlerts;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentExecution;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import org.assertj.core.api.InstanceOfAssertFactories;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** 결제창을 오가는 결제: 응답의 유실, 종료, 돌아오지 않음, 두 탭, 통지의 순서와 관계없이 한 주문의 결제는 하나이고, 인정하지 않는 결제는 자동으로 취소한다. */
@PaymentIntegrationTest
class PaymentFlowTest {

    private static final long AMOUNT = 10_000;

    private static final String AUTO_CANCELLED = "SUCCEEDED auto-cancel 10000";

    @Autowired
    private PaymentTestSupport.Payments payments;

    @Autowired
    private PaymentExecution execution;

    @Autowired
    private PaymentChecks checks;

    @Autowired
    private PaymentAlerts alerts;

    @Autowired
    private RefundRunner refundRunner;

    @Autowired
    private OrderCompletion completion;

    @Autowired
    private PaymentOperations paymentOperations;

    @Autowired
    private OrderListQueries orderQueries;

    @Autowired
    private RefundStore refundStore;

    @Autowired
    private Orders orders;

    @Autowired
    private TestOrderHandler handler;

    @Autowired
    private TestOrderGuard guard;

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

    private void inquireAfter(Duration duration) {
        clock.advance(duration);
        execution.runDue();
    }

    private void notifyOf(PaymentTestSupport.Opened opened) {
        clock.advance(Duration.ofSeconds(20));
        checks.request(FakePaymentProvider.KEY, PaymentHint.attemptRef(opened.reference()));
    }

    private void awaitState(PaymentTestSupport.Opened opened, String state) {
        PaymentTestSupport.await(() -> payments.state(opened)
                .equals(state), () -> payments.state(opened));
    }

    private static @Nullable String failureCode(PaymentTestSupport.Opened opened) {
        return CommerceFixtures.superuser()
                .sql("SELECT coalesce(failure_code, '-') FROM kasl.commerce_payment WHERE id = :id")
                .param("id", opened.id())
                .query(String.class)
                .single();
    }

    private List<String> handled() {
        return handler.calls()
                .stream()
                .map(TestOrderHandler.Call::method)
                .toList();
    }

    private String resultPath(PaymentTestSupport.Opened opened) {
        return "/orders/" + opened.order()
                .orderNumber() + "/result";
    }

    @Nested
    @DisplayName("결제의 확정")
    class Confirming {

        @Test
        @DisplayName("통지가 먼저 결제를 확인하고 주문을 처리하는 동안 구매자가 돌아오면 주문의 확인이 끝난 뒤 결과 화면으로 이동한다")
        void return_whileNoticeIsConfirmingOrder_waits() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            provider.pay(opened.reference(), AMOUNT);
            CountDownLatch handling = new CountDownLatch(1);
            AtomicReference<@Nullable CompletableFuture<String>> back = new AtomicReference<>();
            handler.during(() -> {
                handling.countDown();
                PaymentTestSupport.await(() -> {
                    CompletableFuture<String> running = back.get();
                    return running != null && (running.isDone() || waitingForLock());
                }, () -> "구매자의 복귀를 기다림");
            });

            // When
            notifyOf(opened);
            PaymentTestSupport.await(() -> handling.getCount() == 0, () -> payments.state(opened));
            CompletableFuture<String> returned = CompletableFuture.supplyAsync(() -> {
                payments.comeBack(opened);
                return payments.state(opened);
            });
            back.set(returned);

            // Then
            assertThat(returned.join()).isEqualTo("PAID/CONFIRMED");
            assertThat(handled()).containsExactly("confirmed");
            assertThat(provider.calls("complete")).isZero();
        }

        private static boolean waitingForLock() {
            return CommerceFixtures.superuser()
                    .sql("SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname = current_database()"
                            + " AND wait_event_type = 'Lock')")
                    .query(Boolean.class)
                    .single();
        }

        @Test
        @DisplayName("로그인한 구매자가 주문을 확인하고 결제창에서 돌아오면 주문이 확인되고, 결과 화면을 새로 고쳐도 확정은 한 번이다")
        void return_paidOnce_confirmsOrderOnce() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = orders.place(CommerceFixtures.engraved(CommerceFixtures.memberId("buyer"))
                    .build());
            String launch = buyer.json(CommerceFixtures.confirm(buyer, order.orderNumber()))
                    .get("launchPath")
                    .asString();
            String reference = CommerceFixtures.superuser()
                    .sql("SELECT attempt_ref FROM kasl.commerce_payment WHERE order_id = :id")
                    .param("id", order.id())
                    .query(String.class)
                    .single();
            PaymentTestSupport.Opened opened = new PaymentTestSupport.Opened(order, 0, reference, launch.replace(
                    "/launch", ""));

            // When
            MockHttpServletResponse window = payments.launch(opened);
            MockHttpServletResponse first = payments.comeBack(opened);
            MockHttpServletResponse again = payments.comeBack(opened);

            // Then
            assertThat(window.getStatus() + " " + window.getHeader("Location")).isEqualTo(
                    "303 https://pay.example.com/window");
            for (MockHttpServletResponse response : List.of(first, again)) {
                assertThat(response.getStatus() + " " + response.getHeader("Location")).isEqualTo("303 " + resultPath(
                        opened));
            }
            assertThat(provider.calls("complete")).isEqualTo(1);
            assertThat(handled()).containsExactly("confirmed");
            assertThat(buyer.json(buyer.get(CommerceFixtures.ORDERS + "/" + order.orderNumber()))
                    .get("status")
                    .asString()).isEqualTo("CONFIRMED");
        }

        @Test
        @DisplayName("확정의 응답이 유실되면 다시 확정하지 않고 조회로 결제를 확인한다")
        void return_responseLost_isConfirmedByInquiry() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            provider.nextComplete(returned -> {
                provider.pay(returned.attemptRef(), returned.amountWon());
                throw FakePaymentProvider.lost();
            });

            // When
            payments.comeBack(opened);
            String lost = payments.state(opened);
            inquireAfter(Duration.ofMinutes(2));

            // Then
            assertThat(lost).isEqualTo("UNKNOWN/PENDING");
            assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
            assertThat(provider.calls("complete")).isEqualTo(1);
        }

        @Test
        @DisplayName("확정을 요청하는 중에 앱이 종료되었으면 주기 작업이 조회로 결제를 확인한다")
        void runDue_stoppedWhileConfirming_confirmsPayment() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            provider.nextComplete(returned -> {
                provider.pay(returned.attemptRef(), returned.amountWon());
                throw new ShutdownError();
            });
            payments.comeBack(opened);
            String stopped = payments.state(opened);

            // When
            inquireAfter(Duration.ofMinutes(2));

            // Then
            assertThat(stopped).isEqualTo("CONFIRMING/PENDING");
            assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
            assertThat(provider.calls("complete")).isEqualTo(1);
        }

        @Test
        @DisplayName("결제하고 돌아오지 않은 구매자의 결제는 조회로 확인하고, 결제하지 않았으면 유효 시간 뒤의 조회로 끝낸다")
        void runDue_neverReturned_confirmsPaidAndClosesUnpaid() {
            // Given
            PaymentTestSupport.Opened paid = payments.open(AMOUNT);
            PaymentTestSupport.Opened unpaid = payments.open(AMOUNT);
            payments.launch(paid);
            payments.launch(unpaid);
            provider.pay(paid.reference(), AMOUNT);

            // When
            inquireAfter(Duration.ofMinutes(4));
            String during = payments.state(unpaid);
            inquireAfter(FakePaymentProvider.WINDOW);
            long asked = provider.calls("inquire");
            inquireAfter(Duration.ofDays(1));

            // Then
            assertThat(payments.state(paid)).isEqualTo("PAID/CONFIRMED");
            assertThat(during).isEqualTo("READY/PENDING");
            assertThat(payments.state(unpaid)).isEqualTo("FAILED/PENDING");
            assertThat(provider.calls("inquire")).isEqualTo(asked);
        }

        @Test
        @DisplayName("두 탭에서 거의 동시에 돌아오면 먼저 확정을 요청한 결제만 확정하고, 다른 탭의 결제는 요청하지 않는다")
        void return_twoTabs_confirmsOnlyFirst() {
            // Given
            PaymentTestSupport.Opened first = payments.open(AMOUNT);
            PaymentTestSupport.Opened second = payments.open(first.order());
            provider.nextComplete(returned -> {
                payments.comeBack(second);
                provider.pay(returned.attemptRef(), returned.amountWon());
                return provider.report(returned.attemptRef());
            });

            // When
            payments.comeBack(first);

            // Then
            assertThat(payments.state(first)).isEqualTo("PAID/CONFIRMED");
            assertThat(payments.state(second)).startsWith("FAILED/");
            assertThat(failureCode(second)).isEqualTo("duplicate");
            assertThat(provider.calls("complete")).isEqualTo(1);
        }

        @Test
        @DisplayName("돌아오기 전에 대금이 확정되는 업체에서 두 탭으로 모두 결제했으면 나중에 확인한 결제를 자동으로 취소한다")
        void return_capturedInTwoTabs_cancelsSecond() {
            // Given
            provider.captureBeforeReturn();
            PaymentTestSupport.Opened first = payments.open(AMOUNT);
            PaymentTestSupport.Opened second = payments.open(first.order());
            provider.pay(first.reference(), AMOUNT);
            provider.pay(second.reference(), AMOUNT);

            // When
            payments.comeBack(first);
            payments.comeBack(second);

            // Then
            payments.awaitRefunds(second, AUTO_CANCELLED);
            assertThat(payments.state(first)).isEqualTo("PAID/CONFIRMED");
            assertThat(payments.state(second)).isEqualTo("FAILED/CONFIRMED");
            assertThat(payments.refunds(first)).isEmpty();
            assertThat(provider.refundedWon(first.reference())).isZero();
            assertThat(provider.calls("complete")).isZero();
        }

        @Test
        @DisplayName("통지가 복귀보다 먼저 오거나 여러 번 오거나 늦게 와도 결제와 주문의 처리는 한 번이다")
        void request_noticesInAnyOrder_confirmsOnce() {
            // Given
            provider.captureBeforeReturn();
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            provider.pay(opened.reference(), AMOUNT);

            // When
            notifyOf(opened);
            awaitState(opened, "PAID/CONFIRMED");
            payments.comeBack(opened);
            for (int i = 0; i < 3; i++) {
                long asked = provider.calls("inquire");
                notifyOf(opened);
                PaymentTestSupport.await(() -> provider.calls("inquire") > asked, () -> asked + "번 조회");
            }

            // Then
            assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
            assertThat(handled()).containsExactly("confirmed");
            assertThat(payments.refunds(opened)).isEmpty();
        }

        @Test
        @DisplayName("일치하는 결제가 없는 통지는 결제를 취소하지 않고 같은 번호마다 하루에 한 번 기록한다")
        void request_unknownPayment_isRecordedOnceADay() {
            // When
            checks.request(FakePaymentProvider.KEY, PaymentHint.providerPaymentId("P-unknown"));
            checks.request(FakePaymentProvider.KEY, PaymentHint.providerPaymentId("P-unknown"));

            // Then
            assertThat(CommerceFixtures.audits()).containsExactly("commerce.payment.unmatched-notice");
            assertThat(provider.calls("refund")).isZero();
        }

        @Test
        @DisplayName("이름과 전화번호가 없는 구매자도 결제를 시작하고, 구현이 선언한 항목만 업체에 전달한다")
        void launch_buyerWithoutNameAndPhone_startsPayment() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);

            // When
            MockHttpServletResponse response = payments.launch(opened);

            // Then
            assertThat(response.getStatus()).isEqualTo(303);
            assertThat(Objects.requireNonNull(provider.lastBegin())
                    .buyer()).satisfies(buyer -> {
                        assertThat(buyer.name()).isEmpty();
                        assertThat(buyer.phone()).isEmpty();
                        assertThat(buyer.email()).contains("buyer@example.com");
                    });
        }
    }

    /** 앱이 종료되어 뒤의 처리가 실행되지 않는 것을 재현한다. */
    private static final class ShutdownError extends Error {

        private static final long serialVersionUID = 1L;
    }

    @Nested
    @DisplayName("결제 기한, 대체와 무효")
    class OrderChanged {

        private PaymentTestSupport.Opened openUntil(Duration duration) {
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("m" + System.nanoTime()),
                    AMOUNT)
                    .payableUntil(clock.instant()
                            .plus(duration))
                    .build());
            return payments.open(order);
        }

        @Test
        @DisplayName("기한이 지난 주문의 무효가 먼저 실행되면 돌아온 요청은 확정하지 않는다")
        void return_orderExpiredFirst_doesNotConfirm() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);

            // When
            List<Object> outcomes = CommerceFixtures.race(payments.transaction(), () -> orders.voidPending(opened
                    .order()
                    .id(), "기한이 지남"), List.of(
                            () -> payments.comeBack(opened)
                                    .getStatus()));

            // Then
            assertThat(outcomes).containsExactly(303);
            assertThat(payments.state(opened)).isEqualTo("EXPIRED/VOID");
            assertThat(provider.calls("complete")).isZero();
        }

        @Test
        @DisplayName("확정을 요청하는 중이면 기한이 지나도 주문을 무효로 하지 않고 결제를 인정한다")
        void expireOverdueOrders_whileConfirming_keepsOrder() {
            // Given
            PaymentTestSupport.Opened opened = openUntil(Duration.ofMinutes(10));
            clock.advance(Duration.ofMinutes(9));
            provider.nextComplete(returned -> {
                clock.advance(Duration.ofMinutes(2));
                completion.expireOverdueOrders();
                provider.pay(returned.attemptRef(), returned.amountWon());
                return provider.report(returned.attemptRef());
            });

            // When
            payments.comeBack(opened);

            // Then
            assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
        }

        @Test
        @DisplayName("결제창을 연 뒤 주문을 대체하면 돌아온 요청은 확정하지 않고, 업체에서 발견된 결제는 자동으로 취소해 구매자에게 알린다")
        void runDue_paidAfterReplaced_cancelsPayment() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderView order = orders.place(CommerceFixtures.service(member, AMOUNT)
                    .build());
            PaymentTestSupport.Opened opened = payments.open(order);
            payments.launch(opened);
            orders.replace(order.id(), CommerceFixtures.service(member, 5_000)
                    .build(), "금액을 변경함");

            // When
            payments.comeBack(opened);
            long completed = provider.calls("complete");
            provider.pay(opened.reference(), AMOUNT);
            inquireAfter(Duration.ofMinutes(4));

            // Then
            assertThat(completed).isZero();
            payments.awaitRefunds(opened, AUTO_CANCELLED);
            assertThat(payments.state(opened)).isEqualTo("EXPIRED/VOID");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
            outbox.deliverPending();
            assertThat(mails.lastTo(CommerceFixtures.email("buyer"))
                    .toString()).contains("결제가 취소되었습니다");
        }

        @Test
        @DisplayName("만료된 시도의 조회가 끝난 뒤에 통지로 발견된 결제도 자동으로 취소한다")
        void request_paidAfterInquiriesEnded_cancelsPayment() {
            // Given
            PaymentTestSupport.Opened opened = openUntil(Duration.ofMinutes(10));
            payments.launch(opened);
            clock.advance(Duration.ofMinutes(11));
            completion.expireOverdueOrders();
            inquireAfter(FakePaymentProvider.WINDOW);
            long asked = provider.calls("inquire");
            inquireAfter(Duration.ofDays(1));
            boolean ended = provider.calls("inquire") == asked;
            provider.pay(opened.reference(), AMOUNT);

            // When
            notifyOf(opened);

            // Then
            assertThat(ended).as("조회가 끝났는지")
                    .isTrue();
            payments.awaitRefunds(opened, AUTO_CANCELLED);
            assertThat(payments.state(opened)).isEqualTo("EXPIRED/VOID");
        }
    }

    @Nested
    @DisplayName("인정하지 않는 결제")
    class Refused {

        @Test
        @DisplayName("승인된 금액이 주문과 다르면 결제로 인정하지 않고 승인된 금액을 전액 취소한다")
        void return_amountDiffers_cancelsCapturedAmount() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            provider.nextComplete(returned -> {
                provider.pay(returned.attemptRef(), 9_000);
                return provider.report(returned.attemptRef());
            });

            // When
            payments.comeBack(opened);

            // Then
            payments.awaitRefunds(opened, "SUCCEEDED auto-cancel 9000");
            assertThat(payments.state(opened)).isEqualTo("FAILED/PENDING");
            assertThat(failureCode(opened)).isEqualTo("amount-mismatch");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(9_000);
        }

        @Test
        @DisplayName("다른 결제의 응답이나 이미 확인한 다른 결제의 번호이면 인정하지 않고, 그 결제를 취소하지도 않는다")
        void return_otherPayment_isNotAccepted() {
            // Given
            PaymentTestSupport.Opened paid = payments.paid(AMOUNT);
            PaymentTestSupport.Opened otherReport = payments.open(AMOUNT);
            PaymentTestSupport.Opened otherNumber = payments.open(AMOUNT);
            provider.nextComplete(returned -> provider.report(paid.reference()));

            // When
            payments.comeBack(otherReport);
            payments.comeBack(otherNumber, "paymentId", "P-" + paid.reference());

            // Then
            assertThat(payments.state(otherReport)).isEqualTo("FAILED/PENDING");
            assertThat(payments.state(otherNumber)).isEqualTo("FAILED/PENDING");
            assertThat(List.of(String.valueOf(failureCode(otherReport)), String.valueOf(failureCode(otherNumber))))
                    .containsOnly("mismatch");
            assertThat(provider.calls("refund")).isZero();
            assertThat(payments.state(paid)).isEqualTo("PAID/CONFIRMED");
        }

        @Test
        @DisplayName("거절로 끝난 시도에서 뒤늦게 결제가 발견되면 자동으로 취소하고, 그 사이의 다른 결제는 유지한다")
        void runDue_paidAfterFailure_cancelsLatePayment() {
            // Given
            PaymentTestSupport.Opened failed = payments.open(AMOUNT);
            payments.comeBack(failed, "failure", "REJECTED");
            PaymentTestSupport.Opened paid = payments.open(failed.order());
            payments.comeBack(paid);
            provider.pay(failed.reference(), AMOUNT);

            // When
            inquireAfter(Duration.ofMinutes(4));

            // Then
            payments.awaitRefunds(failed, AUTO_CANCELLED);
            assertThat(payments.state(failed)).isEqualTo("FAILED/CONFIRMED");
            assertThat(payments.state(paid)).isEqualTo("PAID/CONFIRMED");
            assertThat(payments.refunds(paid)).isEmpty();
        }

        @Test
        @DisplayName("자동 취소를 업체가 거절하면 간격을 두고 같은 환급을 다시 요청해 한 번만 취소한다")
        void runDue_autoCancelRejected_retriesSameRefund() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            orders.voidPending(opened.order()
                    .id(), "판매하지 않음");
            provider.pay(opened.reference(), AMOUNT);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            notifyOf(opened);
            payments.awaitRefunds(opened, "FAILED auto-cancel 10000");

            // When
            clock.advance(Duration.ofMinutes(10));
            refundRunner.runDue();
            long early = provider.calls("refund");
            clock.advance(Duration.ofMinutes(21));
            refundRunner.runDue();

            // Then
            assertThat(early).isEqualTo(1);
            payments.awaitRefunds(opened, AUTO_CANCELLED);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
        }

        @Test
        @DisplayName("승인 직전에 사이트가 거부하면 세션 없이 돌아온 요청에서도 승인을 요청하지 않고, 뒤늦게 발견된 결제는 자동으로 취소한다")
        void return_siteRefuses_doesNotConfirmAndCancelsLatePayment() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            guard.behave(context -> context.stage() == OrderGuardStage.PAYMENT_APPROVAL
                    ? OrderGuardResult.refuse("test.commerce.refused")
                    : OrderGuardResult.proceed());

            // When
            payments.comeBack(opened);
            String refused = payments.state(opened) + " " + failureCode(opened);
            provider.pay(opened.reference(), AMOUNT);
            inquireAfter(Duration.ofMinutes(4));

            // Then
            assertThat(refused).isEqualTo("FAILED/PENDING site-refused");
            assertThat(provider.calls("complete")).isZero();
            payments.awaitRefunds(opened, AUTO_CANCELLED);
        }

        @Test
        @DisplayName("승인 직전의 확인을 통과한 뒤 주문이 대체되면 확정을 요청하지 않는다")
        void return_replacedAfterGuard_doesNotConfirm() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderView order = orders.place(CommerceFixtures.service(member, AMOUNT)
                    .build());
            PaymentTestSupport.Opened opened = payments.open(order);
            guard.behave(context -> {
                CompletableFuture.runAsync(() -> orders.replace(order.id(), CommerceFixtures.service(member, 5_000)
                        .build(), "금액을 변경함"))
                        .join();
                return OrderGuardResult.proceed();
            });

            // When
            payments.comeBack(opened);

            // Then
            assertThat(payments.state(opened)).isEqualTo("EXPIRED/VOID");
            assertThat(provider.calls("complete")).isZero();
        }

        @Test
        @DisplayName("업체의 최소 금액보다 적은 주문은 결제 시도를 만들지 않고 최소 금액을 알린다")
        void confirm_belowMinimum_isRefused() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.memberId("buyer"), 99)
                    .build());

            // When
            MockHttpServletResponse response = CommerceFixtures.confirm(buyer, order.orderNumber());

            // Then
            assertThat(CommerceFixtures.result(buyer, response)).isEqualTo("409 payment-unavailable");
            assertThat(buyer.json(response)
                    .toString()).contains("100원");
            assertThat(CommerceFixtures.count("commerce_payment", order.id())).isZero();
        }

        @Test
        @DisplayName("취소하지 못한 결제가 있으면 점검 알림에 표시하고 관리자에게 하루에 한 번 메일을 보낸다")
        void runDue_uncancelledPayment_alertsAdministratorsDaily() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            orders.voidPending(opened.order()
                    .id(), "판매하지 않음");
            provider.pay(opened.reference(), AMOUNT);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            notifyOf(opened);
            payments.awaitRefunds(opened, "FAILED auto-cancel 10000");

            // When
            alerts.runDue();
            alerts.runDue();
            long first = alertCount();
            clock.advance(Duration.ofHours(25));
            alerts.runDue();

            // Then
            assertThat(List.of(first, alertCount())).containsExactly(1L, 2L);
        }

        @Test
        @DisplayName("취소하지 못한 결제의 일부만 업체의 관리 화면에서 환급하면 나머지가 남아 있는 동안 주문 목록과 두 점검 알림에 모두 남는다")
        void recheck_partOfUncancelledRefunded_staysInListAndAlerts() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            orders.voidPending(opened.order()
                    .id(), "판매하지 않음");
            provider.pay(opened.reference(), AMOUNT);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            notifyOf(opened);
            payments.awaitRefunds(opened, "FAILED auto-cancel 10000");
            List<Integer> before = uncancelled();

            // When
            provider.refundAtProvider(opened.reference(), 3_000);
            clock.advance(Duration.ofMinutes(1));
            paymentOperations.recheck(opened.order()
                    .id());
            payments.awaitRefunds(opened, "FAILED auto-cancel 10000", "SUCCEEDED provider-side 3000");
            List<Integer> partly = uncancelled();
            provider.refundAtProvider(opened.reference(), 7_000);
            clock.advance(Duration.ofMinutes(1));
            paymentOperations.recheck(opened.order()
                    .id());
            payments.awaitRefunds(opened, "FAILED auto-cancel 10000", "SUCCEEDED provider-side 3000",
                    "SUCCEEDED provider-side 7000");

            // Then
            assertThat(before).containsExactly(1, 1, 1);
            assertThat(partly).containsExactly(1, 1, 1);
            assertThat(uncancelled()).containsExactly(0, 0, 0);
        }

        /** 취소하지 못한 결제의 수: 주문 목록, 주문의 점검 알림, 운영 알림 메일. */
        private List<Integer> uncancelled() {
            return List.of(orderQueries.list(OrderDtos.OrderFilter.CANCEL_FAILED, null, new PageRequestParams(1, 20))
                    .items()
                    .size(),
                    orderQueries.reviewCounts()
                            .cancelFailed(),
                    refundStore.pending(clock.instant())
                            .cancelFailed());
        }

        private long alertCount() {
            return CommerceFixtures.audits()
                    .stream()
                    .filter("commerce.payment.alert"::equals)
                    .count();
        }
    }

    @Nested
    @DisplayName("결제창을 오가는 주소")
    class Addresses {

        @Test
        @DisplayName("구매자가 취소하고 돌아오면 결제 수단을 다시 선택할 수 있게 주문 확인 화면으로 이동하고, 결제 결과는 저장하지 않는다")
        void cancel_ready_returnsToConfirmation() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);

            // When
            MockHttpServletResponse response = payments.send(opened, "cancel");

            // Then
            assertThat(response.getStatus() + " " + response.getHeader("Location")).isEqualTo("303 /orders/" + opened
                    .order()
                    .orderNumber() + "/confirm?window=closed");
            assertThat(payments.state(opened)).isEqualTo("READY/PENDING");
            assertThat(provider.calls("inquire")).isZero();
        }

        @Test
        @DisplayName("돌아오기 전에 대금이 확정되는 업체에서 취소하고 돌아오면 조회해 결제가 없을 때만 취소했다고 안내한다")
        void cancel_capturedBeforeReturn_isVerifiedByInquiry() {
            // Given
            provider.captureBeforeReturn();
            PaymentTestSupport.Opened unpaid = payments.open(AMOUNT);
            PaymentTestSupport.Opened paid = payments.open(AMOUNT);
            provider.pay(paid.reference(), AMOUNT);

            // When
            String afterUnpaid = payments.send(unpaid, "cancel")
                    .getHeader("Location");
            String afterPaid = payments.send(paid, "cancel")
                    .getHeader("Location");

            // Then
            assertThat(afterUnpaid).endsWith("/confirm?window=closed");
            assertThat(payments.state(unpaid)).isEqualTo("READY/PENDING");
            assertThat(afterPaid).isEqualTo(resultPath(paid));
            assertThat(payments.state(paid)).isEqualTo("PAID/CONFIRMED");
        }

        @Test
        @DisplayName("취소하고 돌아왔을 때 결제되었는지 조회하지 못하면 결제되지 않았다고 안내하지 않고 결과를 확인하는 상태로 변경한다")
        void cancel_inquiryFails_isChecking() {
            // Given
            provider.captureBeforeReturn();
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            provider.failInquiries(new IllegalStateException("응답 없음"));

            // When
            String location = payments.send(opened, "cancel")
                    .getHeader("Location");

            // Then
            assertThat(location).isEqualTo(resultPath(opened));
            assertThat(payments.state(opened)).isEqualTo("UNKNOWN/PENDING");
        }

        @Test
        @DisplayName("같은 주문의 다른 결제창에서 결제했으면 한 창을 취소해도 결제되지 않았다고 안내하지 않는다")
        void cancel_paidInAnotherWindow_returnsToResult() {
            // Given
            provider.captureBeforeReturn();
            PaymentTestSupport.Opened first = payments.open(AMOUNT);
            PaymentTestSupport.Opened second = payments.open(first.order());
            provider.pay(first.reference(), AMOUNT);

            // When
            String location = payments.send(second, "cancel")
                    .getHeader("Location");

            // Then
            assertThat(location).isEqualTo(resultPath(second));
            assertThat(payments.state(first)).isEqualTo("PAID/CONFIRMED");
        }

        @Test
        @DisplayName("복귀 주소에 다른 이동 주소를 추가해도 정해진 화면으로만 이동하고, 잘못된 토큰은 404다")
        void return_openRedirectOrWrongToken_isIgnoredOrNotFound() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            PaymentTestSupport.Opened wrong = new PaymentTestSupport.Opened(opened.order(), opened.id(), opened
                    .reference(), opened.base() + "x");

            // When
            MockHttpServletResponse response = payments.comeBack(opened, "redirect", "https://evil.example.com", "url",
                    "//evil.example.com");

            // Then
            assertThat(response.getHeader("Location")).isEqualTo(resultPath(opened));
            assertThat(List.of(payments.launch(wrong)
                    .getStatus(),
                    payments.comeBack(wrong)
                            .getStatus(),
                    payments.send(wrong, "cancel")
                            .getStatus()))
                    .containsOnly(404);
        }

        @Test
        @DisplayName("연결 페이지의 CSP는 이 사이트의 출처를 허용하지 않고, 업체에서 받은 값은 HTML로 해석되지 않는다")
        void launch_bridge_appliesStrictPolicy() {
            // Given
            PaymentTestSupport.Opened opened = payments.open(AMOUNT);
            provider.bridged();

            // When
            MockHttpServletResponse response = payments.launch(opened);
            MockHttpServletResponse script = admins.newBrowser()
                    .get("/api/public/commerce/payment-scripts/fake");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeaders("Content-Security-Policy")).singleElement(InstanceOfAssertFactories.STRING)
                    .contains("default-src 'none'", "frame-src https://frame.example.com",
                            "/api/public/commerce/payment-scripts/fake")
                    .doesNotContain("'self'", "'unsafe-inline'", "'unsafe-eval'");
            assertThat(new String(response.getContentAsByteArray(), StandardCharsets.UTF_8)).doesNotContain(
                    "<script>alert(1)");
            assertThat(script.getStatus()).isEqualTo(200);
            assertThat(script.getContentType()).startsWith("text/javascript");
        }
    }
}
