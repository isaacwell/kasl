package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.OrderDtos;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.BuyerPaymentState;
import dev.isaacwell.kasl.commerce.internal.OrderViews;
import dev.isaacwell.kasl.commerce.payment.EnrollmentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentFailure;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 결제 수단의 등록과 폐기: 등록이 끝나야 첫 회차를 결제하고, 사용하지 않게 된 식별값은 남기지 않는다. */
@PaymentIntegrationTest
class SubscriptionEnrollmentTest {

    @Autowired
    private ApplicationContext context;

    private RecurringSupport recurring;

    private FakePaymentProvider provider;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
        provider = recurring.provider;
    }

    private OrderView order() {
        return recurring.place(RecurringSupport.monthly()
                .build());
    }

    /** 구매자의 결제 결과 화면이 받는 값. */
    private OrderDtos.PaymentStatusView result(OrderView order) {
        return context.getBean(OrderViews.class)
                .paymentStatus(order.orderNumber(), order.memberId()
                        .orElseThrow());
    }

    private OrderStatus statusOf(OrderView order) {
        return context.getBean(Orders.class)
                .find(order.id())
                .orElseThrow()
                .status();
    }

    @Nested
    @DisplayName("첫 회차의 등록과 결제 테스트")
    class StartTest {

        @Test
        @DisplayName("등록 창에서 돌아오면 식별값으로 첫 회차를 결제하고 정기 결제가 시작되며, 다음 결제일은 한 달 뒤다")
        void returned_enrolled_chargesFirstCycleAndStarts() {
            // Given
            OrderView order = order();
            String base = recurring.open(order);

            // When
            MockHttpServletResponse window = recurring.launch(base);
            MockHttpServletResponse finished = recurring.comeBack(base);

            // Then
            assertThat(window.getHeader("Location")).isEqualTo("https://pay.example.com/enroll");
            assertThat(finished.getHeader("Location")).endsWith(order.orderNumber() + "/result");
            long id = recurring.subscriptions.findByFirstOrder(order.id())
                    .orElseThrow()
                    .id();
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 1 2026-01-31 next=2026-02-01");
            assertThat(recurring.cycles(id)).containsExactly("1 CONFIRMED 9900 PAID");
            assertThat(recurring.credentials(order.id())).containsExactly("ACTIVE");
            assertThat(provider.calls("charge")).isEqualTo(1);
        }

        @Test
        @DisplayName("등록 창을 새로 고치면 같은 참조 번호로 다시 열리고, 돌아온 요청이 두 번 전달되어도 등록과 결제는 하나다")
        void launch_reopenedAndReturnedTwice_enrollsAndChargesOnce() {
            // Given
            OrderView order = order();
            String base = recurring.open(order);

            // When
            recurring.launch(base);
            recurring.launch(base);
            recurring.comeBack(base);
            recurring.comeBack(base);
            recurring.launch(base);

            // Then
            assertThat(provider.begunEnrollments()).hasSize(2);
            assertThat(provider.begunEnrollments()
                    .stream()
                    .distinct()).hasSize(1);
            assertThat(provider.calls("completeEnrollment")).isEqualTo(1);
            assertThat(provider.credentials()).hasSize(1);
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(CommerceFixtures.count("commerce_payment", order.id())).isEqualTo(1);
            assertThat(recurring.credentials(order.id())).containsExactly("ACTIVE");
        }

        @Test
        @DisplayName("두 창에서 등록을 시작해도 먼저 마친 등록으로 한 번만 결제하고, 나중에 마친 등록은 사용하지 않는다")
        void returned_twoWindows_chargesOnlyFirst() {
            // Given
            OrderView order = order();
            String first = recurring.open(order);
            String second = recurring.open(order);

            // When
            recurring.comeBack(second);
            recurring.comeBack(first);

            // Then
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(recurring.credentials(order.id())).containsExactly("FAILED", "ACTIVE");
            assertThat(provider.liveCredentials()).hasSize(1);
        }

        @Test
        @DisplayName("첫 회차가 0원이면 결제하지 않고 등록만으로 정기 결제가 시작된다")
        void returned_freeFirstCycle_startsWithoutCharge() {
            // Given
            OrderView order = recurring.place(CommerceFixtures.member("free"), 0, RecurringSupport.monthly()
                    .introCycles(1)
                    .build());

            // When
            long id = recurring.subscribe(order);

            // Then
            assertThat(provider.calls("charge")).isZero();
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 1 2026-01-31 next=2026-02-01");
            assertThat(recurring.credentials(order.id())).containsExactly("ACTIVE");
        }
    }

    @Nested
    @DisplayName("끝나지 않은 등록 테스트")
    class UnfinishedTest {

        @Test
        @DisplayName("구매자가 등록 창을 닫으면 결제하지 않고 주문 확인 화면으로 돌아가며, 같은 주소로 다시 등록할 수 있다")
        void cancelled_window_returnsToConfirmationAndStaysOpen() {
            // Given
            OrderView order = order();
            String base = recurring.open(order);

            // When
            MockHttpServletResponse cancelled = recurring.send(base, "cancel");
            List<String> afterCancel = recurring.credentials(order.id());
            recurring.comeBack(base);

            // Then
            assertThat(cancelled.getHeader("Location")).endsWith(order.orderNumber() + "/confirm?window=closed");
            assertThat(afterCancel).containsExactly("PENDING");
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("업체가 등록을 거절하면 결제하지 않고 이유를 남기며, 구매자는 새로 등록할 수 있다")
        void returned_rejected_recordsReasonAndAllowsAnother() {
            // Given
            OrderView order = order();
            provider.nextEnrollment(returned -> EnrollmentReport.failed(returned.attemptRef(), PaymentFailure.of(
                    PaymentFailureCategory.REJECTED, "사용할 수 없는 카드입니다")));

            // When
            recurring.comeBack(recurring.open(order));
            OrderDtos.PaymentStatusView failure = result(order);
            recurring.comeBack(recurring.open(order));

            // Then
            assertThat(failure).isEqualTo(new OrderDtos.PaymentStatusView(BuyerPaymentState.FAILED,
                    PaymentFailureCategory.REJECTED, "사용할 수 없는 카드입니다", null, true));
            assertThat(result(order).state()).isEqualTo(BuyerPaymentState.DONE);
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("업체가 다른 등록의 결과로 응답하면 식별값을 저장하지도 폐기하지도 않고 결제하지 않으며, 감사 로그에 남긴다")
        void returned_otherEnrollmentReported_isNotStored() {
            // Given
            OrderView order = order();
            provider.nextEnrollment(returned -> EnrollmentReport.enrolled("OTHER-ENROLLMENT", StoredCredential.of(
                    "stored-other"), "예시카드 0000"));

            // When
            recurring.comeBack(recurring.open(order));

            // Then
            assertThat(recurring.credentials(order.id())).containsExactly("FAILED");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.commerce_payment_credential WHERE sealed_value IS NOT NULL"
                            + " OR display_label IS NOT NULL")
                    .query(Long.class)
                    .single()).isZero();
            assertThat(List.of(provider.calls("charge"), provider.calls("revoke"))).containsOnly(0L);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.PENDING);
            assertThat(CommerceFixtures.audits()).containsOnlyOnce("commerce.subscription.credential-mismatch");
        }

        @Test
        @DisplayName("등록의 응답이 유실되면 한 번 더 요청해 같은 식별값을 받는다")
        void returned_responseLostOnce_requestsAgainAndEnrolls() {
            // Given
            OrderView order = order();
            provider.nextEnrollment(returned -> {
                provider.enroll(returned);
                throw FakePaymentProvider.lost();
            });

            // When
            recurring.comeBack(recurring.open(order));

            // Then
            assertThat(provider.calls("completeEnrollment")).isEqualTo(2);
            assertThat(provider.credentials()).hasSize(1);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("등록의 결과를 끝까지 알 수 없으면 결제하지 않고 닫으며, 폐기하지 못한 식별값이 있을 수 있음을 감사 로그에 남긴다")
        void returned_responseLostTwice_failsAndReports() {
            // Given
            OrderView order = order();
            provider.nextEnrollment(returned -> {
                provider.nextEnrollment(again -> {
                    throw FakePaymentProvider.lost();
                });
                throw FakePaymentProvider.lost();
            });

            // When
            recurring.comeBack(recurring.open(order));

            // Then
            assertThat(recurring.credentials(order.id())).containsExactly("FAILED");
            assertThat(provider.calls("charge")).isZero();
            assertThat(statusOf(order)).isEqualTo(OrderStatus.PENDING);
            assertThat(CommerceFixtures.audits()).containsOnlyOnce("commerce.subscription.credential-unknown");
        }

        @Test
        @DisplayName("업체의 구현이 구매자의 값이 있는 예외를 던져도 등록과 폐기의 로그에 그 값을 남기지 않는다")
        void returned_unexpectedException_hidesMessage() {
            // Given
            LogLeakMarkers.register("등록구매자 예시이름");
            RuntimeException failure = new IllegalStateException("등록구매자 예시이름");
            OrderView order = order();
            provider.declineCharges(true);
            provider.failRevokes(failure);
            provider.nextEnrollment(returned -> {
                throw failure;
            });

            // When
            recurring.comeBack(recurring.open(order));

            // Then: 로그의 내용은 테스트 작업이 끝난 뒤 빌드가 검사한다
            PaymentTestSupport.await(() -> provider.calls("revoke") == 1, () -> "폐기의 요청이 없음");
            assertThat(recurring.credentials(order.id())).containsExactly("ACTIVE!");
        }

        @Test
        @DisplayName("하루가 지나도 돌아오지 않은 등록은 닫고, 그 뒤에 돌아와도 등록을 요청하지 않는다")
        void runFollowup_neverReturned_closesEnrollment() {
            // Given
            OrderView order = order();
            String base = recurring.open(order);

            // When
            recurring.clock.advance(Duration.ofHours(25));
            recurring.jobs.runFollowup();
            recurring.comeBack(base);

            // Then
            assertThat(recurring.credentials(order.id())).containsExactly("FAILED");
            assertThat(provider.calls("completeEnrollment")).isZero();
        }

        @Test
        @DisplayName("등록하는 동안 주문이 무효가 되면 돌아와도 결제하지 않고 식별값을 만들지 않는다")
        void returned_orderVoided_doesNotCharge() {
            // Given
            OrderView order = order();
            String base = recurring.open(order);
            context.getBean(Orders.class)
                    .voidPending(order.id(), "구매자가 주문을 취소함");

            // When
            recurring.comeBack(base);

            // Then
            assertThat(provider.calls("completeEnrollment")).isZero();
            assertThat(provider.calls("charge")).isZero();
            assertThat(recurring.credentials(order.id())).containsExactly("FAILED");
        }
    }

    @Nested
    @DisplayName("구매자의 결제 결과 테스트")
    class ResultTest {

        @Test
        @DisplayName("첫 회차의 결제가 거절된 뒤 다시 등록하다가 실패하면 앞선 결제가 아니라 마지막 등록의 이유를 표시한다")
        void result_enrollmentFailsAfterDeclinedCharge_showsEnrollment() {
            // Given
            OrderView order = order();
            provider.declineCharges(true);
            recurring.comeBack(recurring.open(order));
            OrderDtos.PaymentStatusView declined = result(order);
            provider.nextEnrollment(returned -> EnrollmentReport.failed(returned.attemptRef(), PaymentFailure.of(
                    PaymentFailureCategory.OTHER, "유효 기간이 지난 카드입니다")));

            // When
            recurring.comeBack(recurring.open(order));

            // Then
            assertThat(declined.state()).isEqualTo(BuyerPaymentState.FAILED);
            assertThat(declined.enrollmentFailed()).isFalse();
            assertThat(result(order)).isEqualTo(new OrderDtos.PaymentStatusView(BuyerPaymentState.FAILED,
                    PaymentFailureCategory.OTHER, "유효 기간이 지난 카드입니다", null, true));
        }

        @Test
        @DisplayName("첫 회차가 0원인 주문도 등록하지 못하면 결제할 금액이 없다고 하지 않고 이유를 표시하며, 상세의 상태도 같다")
        void result_freeFirstCycleNotEnrolled_showsReason() {
            // Given
            OrderView order = recurring.place(CommerceFixtures.member("free-failed"), 0, RecurringSupport.monthly()
                    .introCycles(1)
                    .build());
            provider.nextEnrollment(returned -> EnrollmentReport.failed(returned.attemptRef(), PaymentFailure.of(
                    PaymentFailureCategory.REJECTED, "사용할 수 없는 카드입니다")));

            // When
            recurring.comeBack(recurring.open(order));

            // Then
            assertThat(result(order).state()).isEqualTo(BuyerPaymentState.FAILED);
            assertThat(result(order).reason()).isEqualTo("사용할 수 없는 카드입니다");
            assertThat(context.getBean(OrderViews.class)
                    .myDetail(order.orderNumber(), order.memberId()
                            .orElseThrow(), Locale.KOREAN)
                    .payment()).isEqualTo(BuyerPaymentState.FAILED);
        }
    }

    @Nested
    @DisplayName("같은 등록의 복귀가 겹치거나 중단된 때의 테스트")
    class OverlappingReturnTest {

        /** 업체에 발급을 요청한 앱이 응답을 받기 전에 종료된다. */
        private String interrupted(OrderView order) {
            String base = recurring.open(order);
            provider.nextEnrollment(returned -> {
                provider.enroll(returned);
                throw new AssertionError("앱이 종료됨");
            });
            assertThat(recurring.comeBack(base)
                    .getStatus()).isEqualTo(500);
            return base;
        }

        @Test
        @DisplayName("업체에 발급을 요청하는 동안 같은 복귀가 다시 도착하면 업체를 호출하지 않고, 실패로 돌아온 요청도 등록을 닫지 못한다")
        void returned_whileCompleting_callsProviderOnce() throws Exception {
            // Given
            OrderView order = order();
            String base = recurring.open(order);
            CountDownLatch requested = new CountDownLatch(1);
            CountDownLatch answered = new CountDownLatch(1);
            provider.nextEnrollment(returned -> {
                requested.countDown();
                PaymentTestSupport.await(() -> answered.getCount() == 0, () -> "업체의 응답을 보내지 않음");
                return provider.enroll(returned);
            });

            // When
            CompletableFuture<MockHttpServletResponse> first = CompletableFuture.supplyAsync(() -> recurring.comeBack(
                    base));
            assertThat(requested.await(10, TimeUnit.SECONDS)).isTrue();
            MockHttpServletResponse second;
            List<String> meanwhile;
            try {
                second = recurring.comeBack(base);
                recurring.comeBack(base, "failure", "REJECTED");
                recurring.launch(base);
                meanwhile = recurring.credentials(order.id());
            } finally {
                answered.countDown();
            }
            first.get(10, TimeUnit.SECONDS);

            // Then
            assertThat(second.getHeader("Location")).endsWith(order.orderNumber() + "/result");
            assertThat(meanwhile).containsExactly("COMPLETING");
            assertThat(provider.calls("completeEnrollment")).isEqualTo(1);
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(recurring.credentials(order.id())).containsExactly("ACTIVE");
        }

        @Test
        @DisplayName("발급을 요청하던 앱이 종료되면, 업체 호출의 제한 시간이 지난 뒤 다시 돌아온 요청이 같은 식별값을 받아 결제한다")
        void returned_afterInterruption_resumesWithSameCredential() {
            // Given
            OrderView order = order();
            String base = interrupted(order);

            // When
            recurring.comeBack(base);
            long early = provider.calls("completeEnrollment");
            recurring.clock.advance(Duration.ofMinutes(2));
            recurring.comeBack(base);

            // Then
            assertThat(early).isEqualTo(1);
            assertThat(provider.calls("completeEnrollment")).isEqualTo(2);
            assertThat(provider.credentials()).hasSize(1);
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("발급을 요청하던 앱이 종료되고 구매자도 돌아오지 않으면, 주기 작업이 10분 뒤에 닫고 폐기하지 못한 식별값이 있을 수 있음을 한 번 남긴다")
        void runFollowup_interrupted_closesAsUnknown() {
            // Given
            OrderView order = order();
            interrupted(order);

            // When
            recurring.clock.advance(Duration.ofMinutes(9));
            recurring.jobs.runFollowup();
            List<String> early = recurring.credentials(order.id());
            recurring.clock.advance(Duration.ofMinutes(1));
            recurring.jobs.runFollowup();
            recurring.jobs.runFollowup();

            // Then
            assertThat(early).containsExactly("COMPLETING");
            assertThat(recurring.credentials(order.id())).containsExactly("FAILED");
            assertThat(CommerceFixtures.audits()).containsOnlyOnce("commerce.subscription.credential-unknown");
        }

        @Test
        @DisplayName("업체에 발급을 요청하는 동안 주문이 무효가 되면 결제하지 않고, 발급받은 식별값을 폐기한다")
        void returned_orderVoidedWhileCompleting_revokes() {
            // Given
            OrderView order = order();
            provider.nextEnrollment(returned -> {
                context.getBean(Orders.class)
                        .voidPending(order.id(), "구매자가 주문을 취소함");
                return provider.enroll(returned);
            });

            // When
            recurring.comeBack(recurring.open(order));

            // Then
            recurring.awaitCredentials(order.id(), "REVOKED");
            assertThat(provider.calls("charge")).isZero();
            assertThat(provider.liveCredentials()).isEmpty();
        }
    }

    @Nested
    @DisplayName("결제하지 못한 식별값의 폐기 테스트")
    class DiscardTest {

        @Test
        @DisplayName("첫 회차의 결제가 거절되면 식별값을 폐기하고 주문은 확인 전으로 남아 다시 등록해 결제할 수 있다")
        void returned_firstChargeDeclined_revokesAndAllowsAnother() {
            // Given
            OrderView order = order();
            provider.declineCharges(true);

            // When
            recurring.comeBack(recurring.open(order));
            recurring.awaitCredentials(order.id(), "REVOKED");
            OrderStatus afterDecline = statusOf(order);
            provider.declineCharges(false);
            recurring.comeBack(recurring.open(order));

            // Then
            assertThat(afterDecline).isEqualTo(OrderStatus.PENDING);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
            assertThat(provider.liveCredentials()).hasSize(1);
        }

        @Test
        @DisplayName("등록한 뒤 사이트가 결제를 거부하면 결제하지 않고 식별값을 폐기하며, 거부한 이유를 구매자에게 표시할 수 있게 남긴다")
        void returned_guardRefuses_revokesAndKeepsReason() {
            // Given
            OrderView order = order();
            context.getBean(TestOrderGuard.class)
                    .behave(guarded -> OrderGuardResult.refuse("test.commerce.refused", 7));

            // When
            recurring.comeBack(recurring.open(order));

            // Then
            recurring.awaitCredentials(order.id(), "REVOKED");
            assertThat(provider.calls("charge")).isZero();
            assertThat(result(order)).isEqualTo(new OrderDtos.PaymentStatusView(BuyerPaymentState.REFUSED_BY_SITE,
                    PaymentFailureCategory.OTHER, "버전 7이 변경되어 결제할 수 없습니다.", null, false));
        }

        @Test
        @DisplayName("업체가 폐기에 실패하면 식별값을 유지한 채 다음 작업에서 다시 요청하고, 성공하면 값과 표시용 이름을 지운다")
        void runFollowup_revokeFails_retriesUntilRevoked() {
            // Given
            OrderView order = order();
            provider.declineCharges(true);
            provider.failRevokes(FakePaymentProvider.lost());
            recurring.comeBack(recurring.open(order));
            PaymentTestSupport.await(() -> provider.calls("revoke") == 1, () -> "폐기의 요청이 없음");

            // When
            recurring.jobs.runFollowup();
            List<String> whileFailing = recurring.credentials(order.id());
            provider.failRevokes(null);
            recurring.jobs.runFollowup();
            recurring.jobs.runFollowup();

            // Then
            assertThat(whileFailing).containsExactly("ACTIVE!");
            assertThat(recurring.credentials(order.id())).containsExactly("REVOKED");
            assertThat(provider.calls("revoke")).isEqualTo(3);
            assertThat(provider.liveCredentials()).isEmpty();
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.commerce_payment_credential WHERE sealed_value IS NOT NULL"
                            + " OR display_label IS NOT NULL")
                    .query(Long.class)
                    .single()).isZero();
            assertThat(CommerceFixtures.audits()).containsOnlyOnce("commerce.subscription.revoke-failed");
        }
    }

    @Test
    @DisplayName("주문 확인 화면의 다음 결제일은 그날 결제해 시작한 정기 결제의 결제일과 같고, 자정이 지나 확인하면 하루 늦어진다")
    void confirmation_nextChargeOn_matchesStartedSubscription() {
        // Given
        recurring.clock.set(Instant.parse("2026-01-01T14:55:00Z"));
        AdminBrowser buyer = CommerceFixtures.login(context.getBean(AdminTestClient.class), context.getBean(
                CapturedMails.class), "owner");
        OrderView order = recurring.place(CommerceFixtures.memberId("owner"), RecurringSupport.PRICE, RecurringSupport
                .monthly()
                .build());

        // When
        recurring.clock.set(Instant.parse("2026-01-01T14:59:00Z"));
        JsonNode beforeMidnight = CommerceFixtures.confirmation(buyer, order.orderNumber())
                .get("recurring");
        recurring.clock.set(Instant.parse("2026-01-01T15:01:00Z"));
        JsonNode afterMidnight = CommerceFixtures.confirmation(buyer, order.orderNumber())
                .get("recurring");
        long id = recurring.subscribe(order);
        JsonNode started = buyer.json(buyer.get(CommerceFixtures.ORDERS + "/" + order.orderNumber()))
                .get("recurring");

        // Then
        assertThat(beforeMidnight.get("nextChargeOn")
                .asString()).isEqualTo("2026-02-01");
        assertThat(afterMidnight.get("nextChargeOn")
                .asString()).isEqualTo("2026-02-02")
                .isEqualTo(recurring.view(id)
                        .nextChargeOn()
                        .orElseThrow()
                        .toString());
        assertThat(afterMidnight.get("cancellationChoices")
                .toString()).isEqualTo("[\"PERIOD_END\",\"IMMEDIATE_REFUND\"]");
        assertThat(started.get("nextChargeOn")
                .isNull()).isTrue();
    }

    @Nested
    @DisplayName("결제 수단을 다시 등록하지 못한 이유 테스트")
    class ReplacementFailureTest {

        private @Nullable PaymentFailureCategory shown(long id) {
            return recurring.operations.myDetail(recurring.memberOf(id), id, Locale.KOREAN)
                    .paymentMethodFailure();
        }

        private String change(long id) {
            return RecurringSupport.base(recurring.operations.changePaymentMethod(recurring.memberOf(id), id,
                    Locale.KOREAN));
        }

        @Test
        @DisplayName("결제 수단의 변경이 거절되면 상세에 이유의 종류만 표시하고, 뒤에 등록하면 표시하지 않는다")
        void myDetail_changeRejectedThenEnrolled_clearsFailure() {
            // Given
            long id = recurring.subscribe();
            PaymentFailureCategory before = shown(id);
            recurring.provider
                    .nextEnrollment(returned -> EnrollmentReport.failed(returned.attemptRef(), PaymentFailure.of(
                            PaymentFailureCategory.REJECTED, "업체의 원문 0199")));
            recurring.clock.advance(Duration.ofMinutes(1));

            // When
            recurring.comeBack(change(id));
            PaymentFailureCategory rejected = shown(id);
            String detail = recurring.operations.myDetail(recurring.memberOf(id), id, Locale.KOREAN)
                    .toString();
            recurring.clock.advance(Duration.ofMinutes(1));
            recurring.comeBack(change(id));

            // Then
            assertThat(before).isNull();
            assertThat(rejected).isEqualTo(PaymentFailureCategory.REJECTED);
            assertThat(detail).doesNotContain("업체의 원문 0199");
            assertThat(shown(id)).isNull();
        }

        @Test
        @DisplayName("나중에 연 창의 등록이 거절되어도, 그 뒤에 먼저 연 창에서 등록했으면 표시하지 않는다")
        void myDetail_earlierWindowEnrolledLater_hasNoFailure() {
            // Given
            long id = recurring.subscribe();
            recurring.clock.advance(Duration.ofMinutes(1));
            String first = change(id);
            String second = change(id);

            // When
            recurring.comeBack(second, "failure", "REJECTED");
            PaymentFailureCategory rejected = shown(id);
            recurring.clock.advance(Duration.ofMinutes(1));
            recurring.comeBack(first);

            // Then
            assertThat(rejected).isEqualTo(PaymentFailureCategory.REJECTED);
            assertThat(shown(id)).isNull();
        }
    }
}
