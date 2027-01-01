package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 회차의 결제: 한 회차는 한 번만 결제하고, 어디에서 멈춰도 결제를 잃거나 다시 요청하지 않는다. */
@PaymentIntegrationTest
class SubscriptionCycleTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcClient jdbcClient;

    private RecurringSupport recurring;

    private FakePaymentProvider provider;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
        provider = recurring.provider;
    }

    /** 첫 회차 뒤에 업체에 요청한 결제의 수. */
    private long renewals() {
        return provider.calls("charge") - 1;
    }

    @Nested
    @DisplayName("runCharges 테스트")
    class ChargeTest {

        @Test
        @DisplayName("결제일이 되기 전에는 결제하지 않고, 결제일에 한 번 결제해 다음 기간으로 넘어가며, 다시 실행해도 더 결제하지 않는다")
        void runCharges_dueDate_chargesOnceAndAdvances() {
            // Given
            long id = recurring.subscribe();

            // When
            recurring.notifyBefore("2026-02-01");
            recurring.runChargesOn("2026-01-31");
            long beforeDue = renewals();
            recurring.runChargesOn("2026-02-01");
            recurring.jobs.runCharges();
            recurring.runFollowups();
            String second = recurring.state(id);
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(beforeDue).isZero();
            assertThat(second).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 3 2026-03-31 next=2026-04-01");
            assertThat(recurring.cycles(id)).containsExactly("1 COMPLETED 9900 PAID", "2 COMPLETED 9900 PAID",
                    "3 CONFIRMED 9900 PAID");
            assertThat(renewals()).isEqualTo(2);
        }

        @Test
        @DisplayName("두 작업이 동시에 같은 회차를 처리해도 회차와 결제는 하나씩이다")
        void runCharges_twoTransactions_chargesOnce() throws Exception {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            recurring.moveTo("2026-02-01");
            List<CompletableFuture<Void>> jobs = new ArrayList<>();

            // When: 첫 작업이 정기 결제의 행을 기다리는 동안 둘째 작업도 실행된다
            recurring.payments.transaction()
                    .executeWithoutResult(status -> {
                        jdbcClient.sql("SELECT id FROM kasl.commerce_subscription WHERE id = :id FOR UPDATE")
                                .param("id", id)
                                .query(Long.class)
                                .single();
                        jobs.add(CompletableFuture.runAsync(recurring.jobs::runCharges));
                        PaymentTestSupport.await(() -> waitingForLock(1), () -> "잠금을 기다리는 첫 작업이 없음");
                        CompletableFuture<Void> second = CompletableFuture.runAsync(recurring.jobs::runCharges);
                        jobs.add(second);
                        PaymentTestSupport.await(() -> second.isDone() || waitingForLock(2),
                                () -> "둘째 작업이 회차에 도달하지 않음");
                        assertThat(renewals()).isZero();
                    });
            for (CompletableFuture<Void> job : jobs) {
                job.get(20, TimeUnit.SECONDS);
            }

            // Then
            assertThat(renewals()).isEqualTo(1);
            assertThat(recurring.cycles(id)).containsExactly("1 COMPLETED 9900 PAID", "2 CONFIRMED 9900 PAID");
        }

        @Test
        @DisplayName("업체가 결제를 처리하는 동안 작업이 다시 실행되어도 같은 회차를 다시 요청하지 않는다")
        void runCharges_duringProviderCall_doesNotRequestAgain() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.nextCharge(charge -> {
                recurring.jobs.runCharges();
                recurring.jobs.runFollowup();
                provider.pay(charge.attemptRef(), charge.amountWon());
                return provider.report(charge.attemptRef());
            });

            // When
            recurring.runChargesOn("2026-02-01");

            // Then
            assertThat(renewals()).isEqualTo(1);
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }

        @Test
        @DisplayName("결제 전에 알리지 않은 회차는 결제하지 않고 지금 알린 뒤 다음 날 결제한다")
        void runCharges_notNotified_notifiesAndChargesNextDay() {
            // Given
            long id = recurring.subscribe();

            // When
            recurring.runChargesOn("2026-02-01");
            long onDueDate = renewals();
            List<String> notices = recurring.notices(id);
            recurring.runChargesOn("2026-02-02");

            // Then
            assertThat(onDueDate).isZero();
            assertThat(notices).containsExactly("PRE_CHARGE 2 1");
            assertThat(renewals()).isEqualTo(1);
            assertThat(recurring.state(id)).as("기간은 첫날을 기준으로 유지됨")
                    .isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }
    }

    private static boolean waitingForLock(int jobs) {
        return CommerceFixtures.superuser()
                .sql("SELECT count(*) FROM pg_stat_activity WHERE datname = current_database() AND wait_event_type = 'Lock'")
                .query(Long.class)
                .single() >= jobs;
    }

    @Nested
    @DisplayName("중간에 멈춘 결제 테스트")
    class InterruptedTest {

        @Test
        @DisplayName("결제 수단을 사용할 수 없으면 업체에 요청하지 않고 결제 실패로 처리해 구매자에게 알린다")
        void runCharges_credentialUnusable_failsWithoutRequestAndNotifies() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            revokeRequested(id, "now()");
            recurring.deliver();

            // When
            recurring.runChargesOn("2026-02-01");
            List<String> mails = recurring.deliveredSubjects();
            String failed = recurring.state(id);
            long requested = renewals();
            revokeRequested(id, "NULL");
            recurring.runChargesOn("2026-02-02");

            // Then
            assertThat(requested).isZero();
            assertThat(failed).isEqualTo("PAYMENT_FAILED 1 2026-01-31 retry=2026-02-02#1");
            assertThat(mails).containsExactly("결제 실패 안내: 이용권");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }

        private void revokeRequested(long id, String value) {
            // nosemgrep: kasl-sql-string-concat -- 테스트가 정한 두 값이다
            CommerceFixtures.superuser()
                    .sql("UPDATE kasl.commerce_payment_credential SET revoke_requested_at = " + value
                            + " WHERE subscription_id = :id")
                    .param("id", id)
                    .update();
        }

        @Test
        @DisplayName("업체가 결제한 뒤 응답이 유실되면 다시 요청하지 않고 조회로 확인해 다음 기간으로 넘어간다")
        void runCharges_paidButResponseLost_isConfirmedByInquiry() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.nextCharge(charge -> {
                provider.pay(charge.attemptRef(), charge.amountWon());
                throw FakePaymentProvider.lost();
            });

            // When
            recurring.runChargesOn("2026-02-01");
            List<String> unknown = recurring.cycles(id);
            recurring.clock.advance(Duration.ofMinutes(5));
            recurring.jobs.runCharges();
            recurring.runFollowups();

            // Then
            assertThat(unknown).endsWith("2 PENDING 9900 UNKNOWN");
            assertThat(renewals()).isEqualTo(1);
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }

        @Test
        @DisplayName("업체에 전달되지 않은 결제는 대금이 확정될 수 없게 된 뒤에 실패로 처리하고, 다음 날 새 시도로 한 번 더 결제한다")
        void runCharges_neverReachedProvider_isRetriedNextDay() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.unpaidState(PaymentReport.State.NOT_FOUND);
            provider.nextCharge(charge -> {
                throw FakePaymentProvider.lost();
            });

            // When
            recurring.runChargesOn("2026-02-01");
            recurring.clock.advance(Duration.ofMinutes(5));
            recurring.runFollowups();
            String whileUnknown = recurring.state(id);
            recurring.clock.advance(FakePaymentProvider.WINDOW);
            recurring.runFollowups();
            String failed = recurring.state(id);
            recurring.runChargesOn("2026-02-02");

            // Then
            assertThat(whileUnknown).isEqualTo("ACTIVE 1 2026-01-31");
            assertThat(failed).isEqualTo("PAYMENT_FAILED 1 2026-01-31 retry=2026-02-02#1");
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 9900 FAILED,PAID");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }

        @Test
        @DisplayName("결제한 뒤 사이트의 처리가 실패하면 다시 결제하지 않고 주기 작업이 주문을 확인해 다음 기간으로 넘어간다")
        void runCharges_siteHandlerFails_isConfirmedLaterWithoutCharge() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            context.getBean(TestOrderHandler.class)
                    .failNext(1);

            // When
            recurring.runChargesOn("2026-02-01");
            List<String> paidOnly = recurring.cycles(id);
            recurring.clock.advance(Duration.ofMinutes(5));
            recurring.runFollowups();

            // Then
            assertThat(paidOnly).endsWith("2 PENDING 9900 PAID");
            assertThat(renewals()).isEqualTo(1);
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }
    }

    @Nested
    @DisplayName("결제 실패와 재시도 테스트")
    class RetryTest {

        private long failing() {
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.declineCharges(true);
            recurring.deliver();
            recurring.runChargesOn("2026-02-01");
            return id;
        }

        @Test
        @DisplayName("결제에 실패하면 하루에 한 번씩 세 번 다시 시도하고, 모두 실패하면 종료하고 식별값을 폐기한다")
        void runCharges_alwaysDeclined_retriesThreeTimesThenEnds() {
            // Given
            long id = failing();
            List<String> firstMail = recurring.deliveredSubjects();

            // When
            recurring.jobs.runCharges();
            String first = recurring.state(id);
            long sameDay = renewals();
            recurring.runChargesOn("2026-02-02");
            recurring.runChargesOn("2026-02-03");
            String third = recurring.state(id);
            recurring.deliver();
            recurring.runChargesOn("2026-02-04");
            List<String> lastMail = recurring.deliveredSubjects();
            recurring.runChargesOn("2026-02-05");
            recurring.runFollowups();

            // Then
            assertThat(first).isEqualTo("PAYMENT_FAILED 1 2026-01-31 retry=2026-02-02#1");
            assertThat(sameDay).as("같은 날 다시 시도하지 않음")
                    .isEqualTo(1);
            assertThat(third).isEqualTo("PAYMENT_FAILED 1 2026-01-31 retry=2026-02-04#3");
            assertThat(recurring.state(id)).startsWith("ENDED PAYMENT_FAILED 1 ");
            assertThat(renewals()).isEqualTo(4);
            assertThat(recurring.cycles(id)).endsWith("2 VOID 9900 FAILED,FAILED,FAILED,FAILED");
            assertThat(recurring.notices(id)).containsExactly("PRE_CHARGE 2 1", "CHARGE_FAILED 2 1",
                    "CHARGE_FAILED 2 2", "CHARGE_FAILED 2 3", "CHARGE_FAILED 2 4", "ENDED 1 1");
            assertThat(firstMail).containsExactly("결제 실패 안내: 이용권");
            assertThat(lastMail).as("마지막 실패는 종료의 메일로만 알림")
                    .containsExactly("정기 결제 종료 안내: 이용권");
            assertThat(provider.liveCredentials()).isEmpty();
        }

        @Test
        @DisplayName("다시 시도해 결제되면 첫날을 기준으로 다음 기간으로 넘어가고 실패한 횟수를 지운다")
        void runCharges_retrySucceeds_keepsAnchorAndClearsFailures() {
            // Given
            long id = failing();
            provider.declineCharges(false);

            // When
            recurring.runChargesOn("2026-02-02");

            // Then
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 9900 FAILED,PAID");
        }

        @Test
        @DisplayName("구매자가 결제 수단을 변경하면 다음 날을 기다리지 않고 바로 새 결제 수단으로 결제하고 앞의 식별값을 폐기한다")
        void changePaymentMethod_afterFailure_chargesAtOnce() {
            // Given
            long id = failing();
            provider.declineCharges(false);

            // When
            String path = recurring.operations.changePaymentMethod(recurring.memberOf(id), id, Locale.KOREAN);
            String location = recurring.comeBack(RecurringSupport.base(path))
                    .getHeader("Location");

            // Then
            PaymentTestSupport.await(() -> recurring.state(id)
                    .equals("ACTIVE 2 2026-02-28 next=2026-03-01"), () -> recurring.state(id));
            assertThat(location).contains(String.valueOf(id));
            recurring.awaitCredentials(recurring.view(id)
                    .firstOrderId(), "REVOKED", "ACTIVE");
            assertThat(renewals()).isEqualTo(2);
        }

        @Test
        @DisplayName("결제 수단을 변경하는 등록 창을 닫으면 결제하지 않고 정기 결제의 상세로 돌아가며 이전 결제 수단을 유지한다")
        void changePaymentMethod_windowClosed_keepsPreviousMethod() {
            // Given
            long id = failing();
            long charges = provider.calls("charge");

            // When
            String path = recurring.operations.changePaymentMethod(recurring.memberOf(id), id, Locale.KOREAN);
            String location = recurring.send(RecurringSupport.base(path), "cancel")
                    .getHeader("Location");

            // Then
            assertThat(location).endsWith("/orders/subscriptions/" + id + "?window=closed");
            assertThat(provider.calls("charge")).isEqualTo(charges);
            assertThat(recurring.credentials(recurring.view(id)
                    .firstOrderId())).containsExactly("ACTIVE", "PENDING");
        }

        @Test
        @DisplayName("새 결제 수단으로도 바로 결제하지 못하면 예정된 재시도의 횟수와 날짜는 그대로다")
        void changePaymentMethod_declinedAgain_keepsRetrySchedule() {
            // Given
            long id = failing();

            // When
            String path = recurring.operations.changePaymentMethod(recurring.memberOf(id), id, Locale.KOREAN);
            recurring.comeBack(RecurringSupport.base(path));

            // Then
            PaymentTestSupport.await(() -> recurring.notices(id)
                    .contains("CHARGE_FAILED 2 2"),
                    () -> recurring.notices(id)
                            .toString());
            assertThat(recurring.state(id)).isEqualTo("PAYMENT_FAILED 1 2026-01-31 retry=2026-02-02#1");
        }
    }
}
