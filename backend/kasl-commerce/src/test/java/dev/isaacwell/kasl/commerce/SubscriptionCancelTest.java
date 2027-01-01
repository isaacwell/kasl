package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RecurringRefundSettings;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.SubscriptionAdminController;
import dev.isaacwell.kasl.commerce.internal.SubscriptionBuyerController;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

/** 정기 결제의 해지: 해지한 뒤에는 결제하지 않고, 이용하지 않은 기간의 금액을 환급한다. */
@PaymentIntegrationTest
class SubscriptionCancelTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AdminTestClient admins;

    private RecurringSupport recurring;

    private FakePaymentProvider provider;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
        provider = recurring.provider;
    }

    private void cancel(long id, CancellationChoice choice) {
        recurring.subscriptions.cancel(id, CancellationRequest.byBuyer(choice));
    }

    @Nested
    @DisplayName("기간이 끝날 때 종료 테스트")
    class PeriodEndTest {

        @Test
        @DisplayName("해지를 예약하면 결제한 기간의 마지막 날까지 이용하고 다음 날 종료되며, 더 결제하거나 환급하지 않는다")
        void cancel_periodEnd_endsAfterLastDayWithoutCharge() {
            // Given
            long id = recurring.subscribe();
            recurring.deliver();

            // When
            cancel(id, CancellationChoice.PERIOD_END);
            String scheduled = recurring.state(id);
            List<String> scheduledMails = recurring.deliveredSubjects();
            recurring.notifyBefore("2026-02-01");
            recurring.runChargesOn("2026-01-31");
            String lastDay = recurring.state(id);
            recurring.runChargesOn("2026-02-01");
            recurring.runFollowups();

            // Then
            assertThat(scheduled).isEqualTo("CANCEL_SCHEDULED 1 2026-01-31");
            assertThat(scheduledMails).containsExactly("해지 예약 안내: 이용권");
            assertThat(lastDay).isEqualTo(scheduled);
            assertThat(recurring.state(id)).isEqualTo("ENDED BUYER_PERIOD_END 1 2026-01-31");
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(recurring.refunds(id)).isEmpty();
            assertThat(provider.liveCredentials()).isEmpty();
        }

        @Test
        @DisplayName("예약을 취소하면 원래의 결제일에 다시 결제하고, 기간이 끝난 뒤에는 취소할 수 없다")
        void undoCancel_beforeEnd_restoresChargeDate() {
            // Given
            long id = recurring.subscribe();
            long member = recurring.memberOf(id);
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.moveTo("2026-01-20");

            // When
            recurring.operations.undoCancel(member, id, Locale.KOREAN);
            String restored = recurring.state(id);
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.moveTo("2026-02-01");

            // Then
            assertThat(restored).isEqualTo("ACTIVE 1 2026-01-31 next=2026-02-01");
            assertThatThrownBy(() -> recurring.operations.undoCancel(member, id, Locale.KOREAN)).satisfies(
                    thrown -> PaymentTestSupport.assertCode(thrown, "cancel-undo-late"));
        }

        @Test
        @DisplayName("예약한 뒤 바로 종료로 변경하면 그날 종료하고 이용하지 않은 기간의 금액을 환급한다")
        void cancel_scheduledThenImmediate_refunds() {
            // Given
            long id = recurring.subscribe();
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.moveTo("2026-01-31");

            // When: 이용한 날은 30일이고 마지막 날은 이용하지 않은 날로 계산한다
            cancel(id, CancellationChoice.IMMEDIATE_REFUND);

            // Then
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_REFUND 1 ");
            recurring.awaitRefunds(id, "1 SUBSCRIPTION_CANCEL 320 SUCCEEDED");
        }
    }

    @Nested
    @DisplayName("바로 종료와 환급 테스트")
    class ImmediateTest {

        @Test
        @DisplayName("바로 종료하면 화면에 표시한 금액을 환급하고 계산 내역을 메일로 알리며, 그 뒤에는 결제하지 않는다")
        void cancel_immediate_refundsQuotedAmountAndNeverCharges() {
            // Given
            Settings settings = context.getBean(Settings.class);
            settings.set(RecurringRefundSettings.CANCEL_DAY, RecurringRefundSettings.CancelDay.USED, SettingChange
                    .because("테스트"));
            settings.set(RecurringRefundSettings.ROUNDING, RecurringRefundSettings.Rounding.DOWN, SettingChange.because(
                    "테스트"));
            long id = recurring.subscribe();
            recurring.moveTo("2026-01-11");
            CancellationQuote quote = recurring.subscriptions.quote(id);
            recurring.deliver();

            // When
            cancel(id, CancellationChoice.IMMEDIATE_REFUND);
            List<MailMessage> mails = recurring.deliver();
            recurring.chargeOn("2026-02-01");

            // Then: 9,900원 × 20일 ÷ 31일 = 6,387.09…원
            assertThat(quote.options()).extracting(CancellationQuote.Option::choice, CancellationQuote.Option::endsOn,
                    CancellationQuote.Option::refundWon)
                    .containsExactly(tuple(CancellationChoice.PERIOD_END, LocalDate.of(
                            2026, 1, 31), 0L), tuple(CancellationChoice.IMMEDIATE_REFUND,
                                    LocalDate.of(2026, 1, 11), 6_387L));
            recurring.awaitRefunds(id, "1 SUBSCRIPTION_CANCEL 6387 SUCCEEDED");
            assertThat(mails).filteredOn(mail -> RecurringSupport.subject(mail)
                    .equals("정기 결제 종료 안내: 이용권"))
                    .singleElement()
                    .extracting(MailMessage::text)
                    .asString()
                    .contains("31일 가운데 11일", "6,387원", "해지한 날은 이용한 날에 포함했습니다", "버렸습니다");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT calculation->>'usedDays' FROM kasl.commerce_refund")
                    .query(String.class)
                    .single()).isEqualTo("11");
            assertThat(provider.calls("charge")).isEqualTo(1);
        }

        @Test
        @DisplayName("환급이 거절되어도 종료는 유지되어 결제하지 않고, 환급은 다시 요청할 수 있는 기록으로 남는다")
        void cancel_refundRejected_staysEnded() {
            // Given
            long id = recurring.subscribe();
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });

            // When
            cancel(id, CancellationChoice.IMMEDIATE_REFUND);
            recurring.awaitRefunds(id, "1 SUBSCRIPTION_CANCEL 9900 FAILED");
            recurring.runFollowups();
            recurring.chargeOn("2026-02-01");
            long refundId = CommerceFixtures.superuser()
                    .sql("SELECT id FROM kasl.commerce_refund")
                    .query(Long.class)
                    .single();
            context.getBean(RefundOperations.class)
                    .retry(refundId);

            // Then
            recurring.awaitRefunds(id, "1 SUBSCRIPTION_CANCEL 9900 SUCCEEDED");
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_REFUND 1 ");
            assertThat(provider.calls("charge")).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 결제의 다른 환급이 진행 중이어도 해지되고, 그 환급이 끝나면 나머지를 이어서 환급한다")
        void cancel_whileAnotherRefundIsOpen_refundsRestLater() {
            // Given
            long id = recurring.subscribe();
            provider.nextRefund(order -> {
                throw FakePaymentProvider.lost();
            });
            context.getBean(Refunds.class)
                    .refund(RefundRequest.forOrder(recurring.view(id)
                            .firstOrderId())
                            .amountWon(900)
                            .reason(RefundReason.AGREEMENT, "일부 기간의 장애 보상")
                            .build());
            recurring.awaitRefunds(id, "1 AGREEMENT 900 UNKNOWN");

            // When
            cancel(id, CancellationChoice.IMMEDIATE_REFUND);
            List<String> atCancel = recurring.refunds(id);
            recurring.clock.advance(Duration.ofMinutes(10));
            recurring.runFollowups();
            recurring.runFollowups();
            recurring.runFollowups();

            // Then
            assertThat(atCancel).hasSize(1);
            recurring.awaitRefunds(id, "1 AGREEMENT 900 SUCCEEDED", "1 SUBSCRIPTION_CANCEL 9000 SUCCEEDED");
        }

        @Test
        @DisplayName("이미 종료된 정기 결제는 다시 해지하지 않아 두 번 환급하지 않는다")
        void cancel_twoRequestsAtOnce_refundsOnce() {
            // Given
            long id = recurring.subscribe();

            // When
            List<Object> outcomes = CommerceFixtures.race(recurring.payments.transaction(), () -> cancel(id,
                    CancellationChoice.IMMEDIATE_REFUND), List.of(
                            () -> recurring.subscriptions.cancel(id,
                                    CancellationRequest.byBuyer(CancellationChoice.IMMEDIATE_REFUND))));

            // Then
            assertThat(outcomes).singleElement()
                    .satisfies(thrown -> PaymentTestSupport.assertCode(thrown, "subscription-ended"));
            recurring.awaitRefunds(id, "1 SUBSCRIPTION_CANCEL 9900 SUCCEEDED");
        }
    }

    @Nested
    @DisplayName("진행 중인 회차와 해지 테스트")
    class DuringChargeTest {

        @Test
        @DisplayName("업체가 다음 회차를 결제하는 동안 해지하면, 결제된 금액을 자동으로 취소하고 종료를 유지한다")
        void cancel_duringProviderCall_cancelsNewPayment() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.nextCharge(charge -> {
                cancel(id, CancellationChoice.IMMEDIATE_REFUND);
                provider.pay(charge.attemptRef(), charge.amountWon());
                return provider.report(charge.attemptRef());
            });

            // When
            recurring.runChargesOn("2026-02-01");
            recurring.runFollowups();

            // Then
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_REFUND 1 ");
            PaymentTestSupport.await(() -> recurring.refunds(id)
                    .stream()
                    .anyMatch(refund -> refund.startsWith("2 ") && refund.endsWith("9900 SUCCEEDED")),
                    () -> recurring
                            .refunds(id)
                            .toString());
            assertThat(recurring.cycles(id)).endsWith("2 VOID 9900 FAILED");
        }

        @Test
        @DisplayName("다음 회차의 결과를 모르는 동안 해지해도, 나중에 결제로 확인되면 자동으로 취소한다")
        void cancel_whileUnknown_cancelsPaymentFoundLater() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.nextCharge(charge -> {
                provider.pay(charge.attemptRef(), charge.amountWon());
                throw FakePaymentProvider.lost();
            });
            recurring.runChargesOn("2026-02-01");

            // When
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.clock.advance(Duration.ofMinutes(5));
            recurring.runFollowups();

            // Then
            PaymentTestSupport.await(() -> recurring.refunds(id)
                    .equals(List.of("2 AUTO_CANCEL 9900 SUCCEEDED")),
                    () -> recurring.refunds(id)
                            .toString());
            assertThat(recurring.view(id)
                    .status()).isEqualTo(SubscriptionStatus.ENDED);
            assertThat(provider.calls("charge")).isEqualTo(2);
        }

        /** 결제되었지만 확인하지 못한 2회차가 있는 채로 종료하고, 그 결제의 취소를 업체가 거절했다. */
        private long endedWithRejectedCancel() {
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            context.getBean(TestOrderHandler.class)
                    .failNext(Integer.MAX_VALUE);
            recurring.runChargesOn("2026-02-01");
            rejectNextRefund();
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.awaitRefunds(id, "2 PAYMENT_CANCEL 9900 FAILED");
            return id;
        }

        private void rejectNextRefund() {
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
        }

        /** 업체에 환급을 요청한 횟수, 결제 취소와 환급 실패의 감사 로그 수. */
        private List<Long> recorded() {
            List<String> audits = CommerceFixtures.audits();
            return List.of(provider.calls("refund"), audits.stream()
                    .filter("commerce.payment.cancel"::equals)
                    .count(),
                    audits.stream()
                            .filter("commerce.refund.failed"::equals)
                            .count());
        }

        private void followUpAfter(Duration... durations) {
            for (Duration duration : durations) {
                recurring.clock.advance(duration);
                recurring.runFollowups();
            }
        }

        private int uncancelled() {
            return context.getBean(RefundStore.class)
                    .pending(recurring.clock.instant())
                    .cancelFailed();
        }

        @Test
        @DisplayName("종료된 정기 결제의 결제 취소가 거절되면 5분마다 반복하지 않고 간격을 늘려 다시 요청하며, 환급 행을 추가하지 않는다")
        void followup_cancelRejected_retriesWithGrowingInterval() {
            // Given
            long id = endedWithRejectedCancel();
            List<Long> first = recorded();

            // When
            followUpAfter(Duration.ZERO, Duration.ofMinutes(5), Duration.ofMinutes(5), Duration.ofMinutes(5));
            List<Long> early = recorded();
            int waiting = uncancelled();
            rejectNextRefund();
            followUpAfter(Duration.ofMinutes(16));
            List<Long> second = recorded();
            followUpAfter(Duration.ofMinutes(31), Duration.ofMinutes(5));
            List<Long> beforeThird = recorded();
            List<String> rows = recurring.refunds(id);
            followUpAfter(Duration.ofMinutes(25));

            // Then
            assertThat(first).containsExactly(1L, 1L, 1L);
            assertThat(early).isEqualTo(first);
            assertThat(waiting).isEqualTo(1);
            assertThat(second).containsExactly(2L, 1L, 2L);
            assertThat(beforeThird).isEqualTo(second);
            assertThat(rows).containsExactly("2 PAYMENT_CANCEL 9900 FAILED");
            recurring.awaitRefunds(id, "2 PAYMENT_CANCEL 9900 SUCCEEDED");
            assertThat(uncancelled()).isZero();
        }

        @Test
        @DisplayName("다시 요청할 수 없는 결제 취소는 반복하지 않고, 돌려줄 금액이 남아 있는 동안 관리자의 알림에 남는다")
        void followup_cancelNotRetryable_staysInAlerts() {
            // Given
            long id = endedWithRejectedCancel();
            long orderId = CommerceFixtures.superuser()
                    .sql("SELECT order_id FROM kasl.commerce_refund")
                    .query(Long.class)
                    .single();
            String reference = CommerceFixtures.superuser()
                    .sql("SELECT attempt_ref FROM kasl.commerce_payment WHERE order_id = :id")
                    .param("id", orderId)
                    .query(String.class)
                    .single();
            provider.refundAtProvider(reference, 900);
            context.getBean(PaymentOperations.class)
                    .recheck(orderId);
            recurring.awaitRefunds(id, "2 PAYMENT_CANCEL 9900 FAILED", "2 OTHER 900 SUCCEEDED");
            List<Long> before = recorded();

            // When
            followUpAfter(Duration.ofMinutes(5), Duration.ofHours(1), Duration.ofDays(2), Duration.ofDays(2));

            // Then
            assertThat(recorded()).isEqualTo(before);
            assertThat(recurring.refunds(id)).hasSize(2);
            assertThat(uncancelled()).isEqualTo(1);
        }

        @Test
        @DisplayName("결제에 실패해 다시 시도하는 중에 해지하면 더 시도하지 않는다")
        void cancel_whilePaymentFailed_stopsRetries() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.declineCharges(true);
            recurring.runChargesOn("2026-02-01");

            // When
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.runChargesOn("2026-02-02");
            recurring.runChargesOn("2026-02-03");

            // Then
            assertThat(recurring.view(id)
                    .status()).isEqualTo(SubscriptionStatus.ENDED);
            assertThat(provider.calls("charge")).isEqualTo(2);
            assertThat(recurring.cycles(id)).endsWith("2 VOID 9900 FAILED");
        }

        @Test
        @DisplayName("업체가 결제했지만 주문을 확인하지 못한 회차가 있으면, 먼저 확인한 뒤 그 회차를 기준으로 환급한다")
        void cancel_paidButUnconfirmed_confirmsFirst() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            context.getBean(TestOrderHandler.class)
                    .failNext(1);
            recurring.runChargesOn("2026-02-01");

            // When
            cancel(id, CancellationChoice.IMMEDIATE_REFUND);

            // Then
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_REFUND 2 ");
            recurring.awaitRefunds(id, "2 SUBSCRIPTION_CANCEL 9900 SUCCEEDED");
        }
    }

    @Nested
    @DisplayName("회원 탈퇴 테스트")
    class MemberLeftTest {

        @Test
        @DisplayName("탈퇴하면 이용 중이거나 해지를 예약한 정기 결제를 모두 바로 종료하고 환급하며, 그 뒤에는 결제하지 않는다")
        void withdraw_member_endsAllAndRefunds() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, context.getBean(CapturedMails.class), "leaver");
            long member = CommerceFixtures.memberId("leaver");
            long active = recurring.subscribe(recurring.place(member, RecurringSupport.PRICE, RecurringSupport.monthly()
                    .build()));
            long scheduled = recurring.subscribe(recurring.place(member, 5_000, RecurringSupport.monthly()
                    .introCycles(1)
                    .build()));
            cancel(scheduled, CancellationChoice.PERIOD_END);

            // When
            String notices = buyer.json(buyer.get("/api/member/me/withdrawal-notices"))
                    .toString();
            int left = WithdrawalTestSupport.leave(buyer);

            // Then
            assertThat(notices).contains("정기 결제 2건", "14,900원");
            assertThat(left).isLessThan(300);
            assertThat(recurring.state(active)).startsWith("ENDED MEMBER_LEFT 1 ");
            assertThat(recurring.state(scheduled)).startsWith("ENDED MEMBER_LEFT 1 ");
            recurring.awaitRefunds(active, "1 SUBSCRIPTION_CANCEL 9900 SUCCEEDED");
            recurring.awaitRefunds(scheduled, "1 SUBSCRIPTION_CANCEL 5000 SUCCEEDED");
            recurring.chargeOn("2026-02-01");
            recurring.runFollowups();
            assertThat(provider.calls("charge")).isEqualTo(2);
            assertThat(provider.liveCredentials()).isEmpty();
        }
    }

    @Nested
    @DisplayName("청약철회 테스트")
    class WithdrawalTest {

        private void acceptWhole(long orderId, long refundWon) {
            Withdrawals withdrawals = context.getBean(Withdrawals.class);
            WithdrawalView requested = withdrawals.request(WithdrawalRequest.builder(orderId,
                    WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                    .build());
            withdrawals.accept(requested.id(), WithdrawalAcceptance.whole(refundWon));
        }

        @Test
        @DisplayName("지금 회차 전체의 청약철회를 수락하면 정기 결제가 종료되고, 청약철회의 환급만 한 번 하며 이후 회차를 결제하지 않는다")
        void accept_wholeCurrentCycle_endsWithoutSecondRefund() {
            // Given
            long id = recurring.subscribe();
            recurring.moveTo("2026-01-05");
            recurring.deliver();

            // When
            acceptWhole(recurring.view(id)
                    .firstOrderId(), RecurringSupport.PRICE);
            // 등록한 결제 수단은 환급이 끝난 뒤의 주기 작업에서 폐기한다
            recurring.awaitRefunds(id, "1 WITHDRAWAL 9900 SUCCEEDED");
            List<String> mails = recurring.deliveredSubjects();
            recurring.chargeOn("2026-02-01");
            recurring.runFollowups();
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(recurring.state(id)).startsWith("ENDED WITHDRAWAL 1 ");
            assertThat(mails).contains("정기 결제 종료 안내: 이용권");
            assertThat(recurring.cycles(id)).containsExactly("1 CANCELLED 9900 PAID");
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(provider.liveCredentials()).isEmpty();
        }

        @Test
        @DisplayName("청약철회의 환급이 끝나기 전에 이용 기간이 지나도 그 회차의 주문을 이용 완료로 변경하지 않는다")
        void runCharges_refundOfWithdrawalPending_keepsOrderConfirmed() {
            // Given
            long id = recurring.subscribe();
            provider.nextRefund(order -> {
                throw FakePaymentProvider.lost();
            });
            acceptWhole(recurring.view(id)
                    .firstOrderId(), RecurringSupport.PRICE);
            recurring.awaitRefunds(id, "1 WITHDRAWAL 9900 UNKNOWN");

            // When
            recurring.chargeOn("2026-02-01");

            // Then
            assertThat(recurring.cycles(id)).containsExactly("1 CONFIRMED 9900 PAID");
        }

        @Test
        @DisplayName("앞선 회차의 청약철회를 수락해도 지금 이용하는 기간의 정기 결제는 계속된다")
        void accept_previousCycle_keepsSubscription() {
            // Given
            long id = recurring.subscribe();
            recurring.chargeOn("2026-02-01");

            // When
            acceptWhole(recurring.view(id)
                    .firstOrderId(), RecurringSupport.PRICE);

            // Then
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            recurring.awaitRefunds(id, "1 WITHDRAWAL 9900 SUCCEEDED");
        }

        @Test
        @DisplayName("회차의 결제 작업이 정기 결제를 처리하는 동안에는 청약철회의 수락이 기다렸다가 처리된다")
        void accept_whileSubscriptionIsLocked_waits() {
            // Given
            long id = recurring.subscribe();
            long orderId = recurring.view(id)
                    .firstOrderId();

            // When
            List<Object> outcomes = CommerceFixtures.race(recurring.payments.transaction(),
                    () -> recurring.subscriptions
                            .cancel(id, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END)),
                    List.of(() -> {
                        acceptWhole(orderId, RecurringSupport.PRICE);
                        return "accepted";
                    }));

            // Then
            assertThat(outcomes).containsExactly("accepted");
            assertThat(recurring.state(id)).startsWith("ENDED WITHDRAWAL 1 ");
        }
    }

    @Nested
    @DisplayName("구매자 API 테스트")
    class BuyerApiTest {

        @Test
        @DisplayName("다른 회원의 정기 결제는 조회, 해지, 결제 수단 변경, 동의가 모두 없는 것과 같은 404이고 상태가 달라지지 않는다")
        void subscriptionApis_otherMember_areNotFound() {
            // Given
            AdminBrowser other = CommerceFixtures.login(admins, context.getBean(CapturedMails.class), "other");
            long id = recurring.subscribe();
            String path = SubscriptionBuyerController.BASE + "/" + id;
            String hash = "{\"textHash\":\"x\"}";

            // When & Then
            assertThat(List.of(other.get(path)
                    .getStatus(),
                    other.get(path + "/cancellation")
                            .getStatus(),
                    other.postJson(path + "/cancel", "{\"choice\":\"IMMEDIATE_REFUND\",\"refundWon\":9900}")
                            .getStatus(),
                    other.post(path + "/cancel/undo")
                            .getStatus(),
                    other.post(path + "/payment-method")
                            .getStatus(),
                    other.get(path + "/price-change")
                            .getStatus(),
                    other.postJson(path + "/price-change/consent", hash)
                            .getStatus(),
                    other.postJson(path + "/price-change/decline", hash)
                            .getStatus()))
                    .containsOnly(404);
            assertThat(admins.newBrowser()
                    .get(path)
                    .getStatus()).isEqualTo(401);
            assertThat(other.json(other.get(SubscriptionBuyerController.BASE))
                    .toString()).doesNotContain("이용권");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 1 2026-01-31 next=2026-02-01");
        }

        @Test
        @DisplayName("구매자는 자기 정기 결제를 조회하고 해지할 수 있으며, 응답에 식별값과 등록의 참조 번호가 없다")
        void cancel_ownSubscription_succeedsWithoutSecrets() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, context.getBean(CapturedMails.class), "owner");
            long id = recurring.subscribe(recurring.place(CommerceFixtures.memberId("owner"), RecurringSupport.PRICE,
                    RecurringSupport.monthly()
                            .build()));
            String path = SubscriptionBuyerController.BASE + "/" + id;

            // When
            String detail = buyer.json(buyer.get(path))
                    .toString();
            String cancellation = buyer.json(buyer.get(path + "/cancellation"))
                    .toString();
            MockHttpServletResponse cancelled = buyer.postJson(path + "/cancel",
                    "{\"choice\":\"IMMEDIATE_REFUND\",\"refundWon\":9900}");

            // Then
            String reference = provider.credentials()
                    .getFirst()
                    .substring("stored-".length());
            assertThat(detail).contains("예시카드 0199", "2026-02-01")
                    .doesNotContain(reference);
            assertThat(cancellation).contains("PERIOD_END", "IMMEDIATE_REFUND", "9900");
            assertThat(cancelled.getStatus()).isEqualTo(200);
            assertThat(buyer.json(cancelled)
                    .toString()).contains("BUYER_REFUND")
                    .doesNotContain(reference);
        }

        @Test
        @DisplayName("해지 화면을 표시한 뒤 자정이 지나 환급액이 달라지면 해지하지 않고 새 금액을 알리며, 그 금액을 확인하면 확인한 금액을 환급한다")
        void cancel_shownRefundChangedAtMidnight_asksAgain() {
            // Given
            recurring.clock.set(Instant.parse("2026-01-01T14:55:00Z"));
            AdminBrowser buyer = CommerceFixtures.login(admins, context.getBean(CapturedMails.class), "owner");
            long id = recurring.subscribe(recurring.place(CommerceFixtures.memberId("owner"), RecurringSupport.PRICE,
                    RecurringSupport.monthly()
                            .build()));
            String path = SubscriptionBuyerController.BASE + "/" + id + "/cancel";

            // When
            MockHttpServletResponse missing = buyer.postJson(path, "{\"choice\":\"IMMEDIATE_REFUND\"}");
            recurring.clock.set(Instant.parse("2026-01-01T15:01:00Z"));
            MockHttpServletResponse stale = buyer.postJson(path, confirmed(9900));
            String afterStale = recurring.state(id);
            long refundWon = buyer.json(stale)
                    .get("refundWon")
                    .asLong();
            MockHttpServletResponse agreed = buyer.postJson(path, confirmed(refundWon));

            // Then
            assertThat(List.of(missing.getStatus(), stale.getStatus(), agreed.getStatus())).containsExactly(400, 409,
                    200);
            assertThat(buyer.json(stale)
                    .get("code")
                    .asString()).isEqualTo("refund-changed");
            assertThat(afterStale).startsWith("ACTIVE 1 ");
            assertThat(refundWon).isLessThan(9900);
            recurring.awaitRefunds(id, "1 SUBSCRIPTION_CANCEL " + refundWon + " SUCCEEDED");
        }

        private static String confirmed(long refundWon) {
            return "{\"choice\":\"IMMEDIATE_REFUND\",\"refundWon\":" + refundWon + "}";
        }
    }

    @Nested
    @DisplayName("관리자 API 테스트")
    class AdminApiTest {

        private static final String PRICE_CHANGES = SubscriptionAdminController.BASE + "/price-changes";

        private static final String PREVIEW = PRICE_CHANGES + "/preview";

        private static String announcement(long id) {
            return announcement(id, 12_900, ",\"expectedTargets\":1");
        }

        private static String announcement(long id, long priceWon, String more) {
            return "{\"subscriptionIds\":[" + id + "],\"newPriceWon\":" + priceWon
                    + ",\"effectiveOn\":\"2026-02-01\",\"withoutConsent\":\"END\",\"reason\":\"제공 비용 상승\"" + more + "}";
        }

        @Test
        @DisplayName("관리자가 금액 변경을 예고하려면 확인한 대상의 수를 보내야 하고, 실제와 다르면 지금의 수를 알리며 예고하지 않는다")
        void announce_expectedTargets_requiredAndCompared() {
            // Given
            long id = recurring.subscribe();
            AdminBrowser admin = admins.loginWith(permission(PermissionAction.VIEW), permission(
                    PermissionAction.UPDATE));

            // When
            MockHttpServletResponse missing = admin.postJson(PRICE_CHANGES, announcement(id, 12_900, ""));
            MockHttpServletResponse changed = admin.postJson(PRICE_CHANGES, announcement(id, 12_900,
                    ",\"expectedTargets\":2"));
            boolean keptAfterRefusal = recurring.operations.get(id)
                    .priceConsents()
                    .isEmpty();
            MockHttpServletResponse matched = admin.postJson(PRICE_CHANGES, announcement(id));

            // Then
            assertThat(List.of(missing.getStatus(), changed.getStatus(), matched.getStatus())).containsExactly(400,
                    409, 201);
            assertThat(admin.json(changed)
                    .get("code")
                    .asString()).isEqualTo("price-change-targets-changed");
            assertThat(admin.json(changed)
                    .get("targets")
                    .asInt()).isEqualTo(1);
            assertThat(keptAfterRefusal).isTrue();
            assertThat(RecurringSupport.consents(id)).isEqualTo("2 9900>12900 PENDING");
        }

        @Test
        @DisplayName("미리 보기는 예고와 같은 입력 오류와 대상 없음으로 응답하고, 대상이 있으면 대상과 적용일을 알려 준다")
        void previewPriceChange_sameValidationAsAnnounce() {
            // Given
            long id = recurring.subscribe();
            AdminBrowser admin = admins.loginWith(permission(PermissionAction.VIEW), permission(
                    PermissionAction.UPDATE));

            // When
            MockHttpServletResponse both = admin.postJson(PREVIEW, announcement(id, 12_900,
                    ",\"siteItemReference\":\"plan-a\""));
            MockHttpServletResponse noTarget = admin.postJson(PREVIEW, announcement(id, RecurringSupport.PRICE, ""));
            MockHttpServletResponse past = admin.postJson(PREVIEW, announcement(id, 12_900, "").replace("2026-02-01",
                    "2025-12-31"));
            MockHttpServletResponse found = admin.postJson(PREVIEW, announcement(id, 12_900, ""));

            // Then
            assertThat(List.of(both.getStatus(), noTarget.getStatus(), past.getStatus(), found.getStatus()))
                    .containsExactly(400, 409, 400, 200);
            assertThat(admin.json(found)
                    .get("groups")
                    .get(0)
                    .get("firstAppliesOn")
                    .asString()).isEqualTo("2026-02-01");
        }

        @Test
        @DisplayName("수정 권한이 없는 관리자는 해지하거나 금액 변경을 미리 보거나 예고할 수 없다")
        void adminApis_viewOnly_areForbidden() {
            // Given
            long id = recurring.subscribe();
            AdminBrowser viewer = admins.loginWith(permission(PermissionAction.VIEW));
            viewer.reauthenticate();

            // When & Then
            assertThat(viewer.get(SubscriptionAdminController.BASE + "/" + id)
                    .getStatus()).isEqualTo(200);
            assertThat(viewer.postJson(SubscriptionAdminController.BASE + "/" + id + "/cancel",
                    "{\"reason\":\"서비스 종료\",\"refundWon\":9900}")
                    .getStatus()).isEqualTo(403);
            assertThat(viewer.postJson(PRICE_CHANGES, announcement(id))
                    .getStatus()).isEqualTo(403);
            assertThat(viewer.postJson(PREVIEW, announcement(id, 12_900, ""))
                    .getStatus()).isEqualTo(403);
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 1 2026-01-31 next=2026-02-01");
        }

        private String permission(PermissionAction action) {
            return CommerceFeature.SUBSCRIPTIONS_MENU + ":" + action.name();
        }

        @Test
        @DisplayName("판매자가 해지하면 바로 종료하고 환급하며, 이유가 구매자의 메일에 있고 처리한 관리자가 감사 로그에 남는다")
        void cancelBySeller_withReason_endsRefundsAndNotifies() {
            // Given
            long id = recurring.subscribe();
            AdminBrowser admin = admins.loginWith(permission(PermissionAction.VIEW), permission(
                    PermissionAction.UPDATE));
            admin.reauthenticate();
            recurring.deliver();

            // When
            MockHttpServletResponse announced = admin.postJson(PRICE_CHANGES, announcement(id));
            MockHttpServletResponse blank = admin.postJson(SubscriptionAdminController.BASE + "/" + id + "/cancel",
                    "{\"reason\":\" \",\"refundWon\":9900}");
            MockHttpServletResponse stale = admin.postJson(SubscriptionAdminController.BASE + "/" + id + "/cancel",
                    "{\"reason\":\"서비스 종료\",\"refundWon\":9000}");
            MockHttpServletResponse cancelled = admin.postJson(SubscriptionAdminController.BASE + "/" + id + "/cancel",
                    "{\"reason\":\"서비스 종료\",\"refundWon\":9900}");

            // Then
            assertThat(List.of(announced.getStatus(), blank.getStatus(), stale.getStatus(), cancelled.getStatus()))
                    .containsExactly(201, 400, 409, 200);
            String detail = admin.json(cancelled)
                    .toString();
            assertThat(detail).contains("SELLER", "서비스 종료", PriceConsentStatus.LAPSED.name())
                    .doesNotContain(provider.credentials()
                            .getFirst());
            recurring.awaitRefunds(id, "1 SUBSCRIPTION_CANCEL 9900 SUCCEEDED");
            assertThat(recurring.deliver()).filteredOn(mail -> RecurringSupport.subject(mail)
                    .startsWith("정기 결제 종료 안내:"))
                    .singleElement()
                    .extracting(MailMessage::text)
                    .asString()
                    .contains("판매자가 정기 결제를 해지했습니다", "서비스 종료");
            assertThat(CommerceFixtures.audits()).contains("commerce.subscription.price-announce",
                    "commerce.subscription.end");
        }

        @Test
        @DisplayName("지금 결제와 지금 통지를 사용할 수 없는 환경이면 상세가 그렇게 알리고, 두 API도 404로 거부해 결제하지 않는다")
        void developmentActions_denied_detailAndApisAgree() {
            // Given
            long id = recurring.subscribe();
            AdminBrowser admin = admins.loginWith(permission(PermissionAction.VIEW), permission(
                    PermissionAction.UPDATE));
            String path = SubscriptionAdminController.BASE + "/" + id;
            boolean allowed = admin.json(admin.get(path))
                    .get("developmentActions")
                    .asBoolean();

            // When: 운영 환경인지의 판단은 DevelopmentActionsTest가 확인한다
            ReflectionTestUtils.setField(recurring.operations, "developmentActions", false);
            try {
                assertThat(admin.json(admin.get(path))
                        .get("developmentActions")
                        .asBoolean()).isFalse();
                assertThat(List.of(admin.post(path + "/charge-now")
                        .getStatus(),
                        admin.post(path + "/notices-now")
                                .getStatus()))
                        .containsOnly(404);
            } finally {
                ReflectionTestUtils.setField(recurring.operations, "developmentActions", true);
            }
            int notified = admin.post(path + "/notices-now")
                    .getStatus();

            // Then
            assertThat(allowed).isTrue();
            assertThat(notified).isEqualTo(200);
            assertThat(provider.calls("charge")).isEqualTo(1);
        }
    }
}
