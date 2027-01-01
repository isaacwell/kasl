package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.SubscriptionAdminController;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.internal.subscription.SubscriptionReviewAlertType;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpServletResponse;

/** 백업에서 복원한 뒤의 회차 결제: 복원한 것을 감지하지 못해도 업체에 이미 있는 결제를 다시 요청하지 않는다. */
@PaymentIntegrationTest
@ExtendWith(CommerceBackup.class)
class RestoredCycleTest {

    private static final String HOLD = SubscriptionAdminController.BASE + "/restore-hold";

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private RestoreGuard guard;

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

    /** 회차마다 결제 시도의 참조 번호와 순번. 만든 순서다. */
    private static List<String> references(long subscriptionId) {
        return CommerceFixtures.superuser()
                .sql("""
                        SELECT p.attempt_ref || '#' || p.cycle_attempt_no FROM kasl.commerce_payment p
                          JOIN kasl.commerce_order o ON o.id = p.order_id
                         WHERE o.subscription_id = :id AND p.cycle_attempt_no IS NOT NULL ORDER BY p.id
                        """)
                .param("id", subscriptionId)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static String reference(long subscriptionId, int index) {
        String numbered = references(subscriptionId).get(index);
        return numbered.substring(0, numbered.indexOf('#'));
    }

    /** 확인이 필요한 이유와 회차. */
    private static String review(long subscriptionId) {
        return CommerceFixtures.superuser()
                .sql("SELECT concat_ws(' ', restore_review, restore_review_cycle_no) FROM kasl.commerce_subscription WHERE id = :id")
                .param("id", subscriptionId)
                .query(String.class)
                .single();
    }

    /** 2회차를 결제하기 직전에 백업하고, 2회차를 결제한 뒤 복원한다. */
    private long renewedThenRestored() {
        long id = renewed();
        CommerceBackup.restore();
        return id;
    }

    private long renewed() {
        long id = recurring.subscribe();
        recurring.notifyBefore("2026-02-01");
        CommerceBackup.take();
        recurring.runChargesOn("2026-02-01");
        recurring.deliver();
        return id;
    }

    private void hold() {
        guard.finish(new ReplayReport(false, List.of(), List.of(), List.of()));
    }

    private void release() {
        guard.release(Objects.requireNonNull(guard.status()
                .detectedAt()), "test", Map.of());
    }

    private List<String> alerts() {
        return context.getBeansOfType(ReviewAlertProvider.class)
                .values()
                .stream()
                .flatMap(found -> found.reviewAlerts()
                        .stream())
                .filter(alert -> alert.type() instanceof SubscriptionReviewAlertType)
                .map(alert -> alert.type()
                        .code() + " " + alert.reason() + " " + alert.count())
                .toList();
    }

    private AdminBrowser operator() {
        return admins.loginWith("commerce-subscriptions:" + PermissionAction.VIEW, "commerce-subscriptions:"
                + PermissionAction.UPDATE)
                .reauthenticate();
    }

    @Nested
    @DisplayName("이미 결제한 회차의 반영")
    class Adopting {

        @Test
        @DisplayName("회차를 결제한 뒤 복원하면 업체에 다시 요청하지 않고 같은 참조 번호로 반영하며, 추가로 결제되지 않았음을 알리는 계약 문서만 한 번 발송하고 새 결제를 보류한다")
        void runCharges_paidBeforeRestore_adoptsWithoutCharge() {
            // Given
            long id = renewed();
            List<String> before = references(id);
            CommerceBackup.restore();

            // When
            recurring.jobs.runCharges();
            recurring.runFollowups();
            List<MailMessage> mails = recurring.deliver();
            recurring.jobs.runCharges();
            recurring.runFollowups();
            List<String> again = recurring.deliveredSubjects();
            String adopted = recurring.state(id);
            recurring.chargeOn("2026-03-01");

            // Then
            assertThat(before).hasSize(1);
            assertThat(references(id)).isEqualTo(before);
            assertThat(adopted).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(recurring.cycles(id)).endsWith("2 COMPLETED 9900 PAID");
            assertThat(mails).as("결제 완료 이메일은 생략하고 계약 문서만 발송함")
                    .singleElement()
                    .satisfies(mail -> {
                        assertThat(mail.subject()).contains("주문이 확인되었습니다");
                        assertThat(mail.text()).contains("추가로 결제된 금액은 없습니다");
                    });
            assertThat(again).isEmpty();
            assertThat(CommerceFixtures.superuser()
                    .sql("""
                            SELECT count(*) FROM kasl.commerce_contract_document d JOIN kasl.commerce_order o ON o.id = d.order_id
                             WHERE o.cycle_no = 2 AND d.mail_id IS NOT NULL AND d.body_text NOT LIKE '%추가로 결제된%'
                            """)
                    .query(Long.class)
                    .single()).isEqualTo(1);
            assertThat(guard.status()).satisfies(status -> {
                assertThat(status.held()).isTrue();
                assertThat(status.source()).hasToString("PROVIDER");
                assertThat(status.adopted()).isEqualTo(1);
            });
            assertThat(renewals()).as("보류하는 동안 3회차를 결제하지 않음")
                    .isEqualTo(1);
            assertThat(CommerceFixtures.audits()).contains("commerce.restore.hold",
                    "commerce.subscription.restore-adopt");
        }

        @Test
        @DisplayName("거절된 첫 시도를 업체가 보관하지 않아도 재시도의 참조 번호를 조회해 반영한다")
        void runCharges_paidByRetryBeforeRestore_adoptsRetry() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            CommerceBackup.take();
            provider.declineCharges(true);
            recurring.runChargesOn("2026-02-01");
            provider.declineCharges(false);
            recurring.runChargesOn("2026-02-02");
            String paid = reference(id, 1);
            CommerceBackup.restore();
            provider.forgetDeclined();

            // When
            recurring.jobs.runCharges();

            // Then
            assertThat(references(id)).containsExactly(paid + "#2");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(renewals()).isEqualTo(2);
        }

        @Test
        @DisplayName("두 회차가 지난 백업으로 복원하면 두 회차를 차례로 반영한다")
        void runCharges_twoCyclesBehind_adoptsBoth() {
            // Given
            long id = renewed();
            recurring.chargeOn("2026-03-01");
            recurring.deliver();
            CommerceBackup.restore();

            // When
            recurring.jobs.runCharges();
            recurring.jobs.runCharges();
            recurring.jobs.runCharges();

            // Then
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 3 2026-03-31 next=2026-04-01");
            assertThat(guard.status()
                    .adopted()).isEqualTo(2);
            assertThat(renewals()).isEqualTo(2);
        }

        @Test
        @DisplayName("백업 뒤에 회차를 결제하고 해지를 예약했으면 결제한 회차가 끝날 때 종료한다")
        void runCharges_cancelScheduledAfterRenewal_endsAfterPaidCycle() {
            // Given: 해지의 예약만 복원한 DB에 다시 적용되어 있다
            long id = renewedThenRestored();
            recurring.moveTo("2026-01-30");
            recurring.subscriptions.cancel(id, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));
            recurring.moveTo("2026-02-10");
            hold();

            // When
            recurring.jobs.runCharges();
            String adopted = recurring.state(id);
            recurring.runChargesOn("2026-03-01");

            // Then
            assertThat(adopted).isEqualTo("CANCEL_SCHEDULED 2 2026-02-28");
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_PERIOD_END 2 ");
            assertThat(renewals()).isEqualTo(1);
        }

        @Test
        @DisplayName("다른 인스턴스가 지금 결제한 것을 발견하면 복원으로 판단하지 않고 한 번만 결제한다")
        void runCharges_paidByOtherInstance_isNotRestore() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.beforeInquiry(recurring.jobs::runCharges);

            // When
            recurring.runChargesOn("2026-02-01");

            // Then
            assertThat(renewals()).isEqualTo(1);
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(guard.held()).isFalse();
        }

        @Test
        @DisplayName("조회한 뒤에 다른 인스턴스가 결제하면 다시 결제하지 않는다")
        void runCharges_otherInstanceChargesAfterInquiry_chargesOnce() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.duringInquiry(recurring.jobs::runCharges);

            // When
            recurring.runChargesOn("2026-02-01");

            // Then
            assertThat(renewals()).isEqualTo(1);
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 9900 PAID");
            assertThat(guard.held()).isFalse();
        }
    }

    @Nested
    @DisplayName("결제되었는지 알 수 없는 회차")
    class Unknown {

        @Test
        @DisplayName("업체에 조회하지 못하면 결제하지 않고 실패로 알리지도 않으며, 하루가 지나면 관리자에게 알리고, 조회할 수 있게 되면 결제한다")
        void runCharges_inquiryFails_waitsAndAlerts() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.failInquiries(FakePaymentProvider.lost());

            // When
            recurring.runChargesOn("2026-02-01");
            List<String> firstDay = alerts();
            String waiting = recurring.state(id);
            recurring.clock.advance(Duration.ofHours(25));
            recurring.jobs.runCharges();
            List<String> secondDay = alerts();
            List<String> notices = recurring.notices(id);
            provider.failInquiries(null);
            recurring.jobs.runCharges();

            // Then
            assertThat(waiting).isEqualTo("ACTIVE 1 2026-01-31 next=2026-02-01");
            assertThat(notices).containsExactly("PRE_CHARGE 2 1");
            assertThat(firstDay).isEmpty();
            assertThat(secondDay).containsExactly("commerce-subscription-followup inquiry-failed 1");
            assertThat(alerts()).isEmpty();
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(renewals()).isEqualTo(1);
        }

        @Test
        @DisplayName("업체에 거절로 남은 참조 번호는 건너뛰고 새 번호로 결제한다")
        void runCharges_declinedBeforeRestore_usesNextNumber() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            CommerceBackup.take();
            provider.declineCharges(true);
            recurring.runChargesOn("2026-02-01");
            String declined = reference(id, 0);
            provider.declineCharges(false);
            CommerceBackup.restore();

            // When
            recurring.jobs.runCharges();

            // Then
            assertThat(references(id)).singleElement()
                    .asString()
                    .endsWith("#2")
                    .doesNotContain(declined);
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }

        @Test
        @DisplayName("구매자가 결제 수단을 여러 번 변경해도 바로 시도하는 것은 제한하고, 예정된 재시도는 모두 실행한다")
        void changePaymentMethod_repeated_keepsNumbersForScheduledRetries() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.declineCharges(true);
            recurring.runChargesOn("2026-02-01");

            // When
            for (int attempt = 2; attempt <= 8; attempt++) {
                String path = recurring.operations.changePaymentMethod(recurring.memberOf(id), id, Locale.KOREAN);
                recurring.comeBack(RecurringSupport.base(path));
                int expected = Math.min(attempt, 6);
                PaymentTestSupport.await(() -> recurring.notices(id)
                        .contains("CHARGE_FAILED 2 " + expected), () -> references(id).toString());
            }
            recurring.runChargesOn("2026-02-02");
            recurring.runChargesOn("2026-02-03");
            recurring.runChargesOn("2026-02-04");

            // Then
            assertThat(references(id)).hasSize(9)
                    .last()
                    .asString()
                    .endsWith("#9");
            assertThat(recurring.state(id)).startsWith("ENDED PAYMENT_FAILED 1 ");
        }
    }

    @Nested
    @DisplayName("관리자가 확인할 결제")
    class Reviewing {

        private String clear(AdminBrowser admin, long id) {
            return CommerceFixtures.result(admin, admin.postJson(SubscriptionAdminController.BASE + "/" + id
                    + "/restore-review/clear", "{}"));
        }

        @Test
        @DisplayName("업체의 금액이 다르면 결제하지 않고 확인하게 하며, 그 결제를 모두 환급한 뒤에만 새 참조 번호로 결제한다")
        void runCharges_amountDiffers_isReviewedThenChargedWithNewNumber() {
            // Given
            long id = renewed();
            String paid = reference(id, 0);
            CommerceBackup.restore();
            provider.pay(paid, 11_000);

            // When
            recurring.jobs.runCharges();
            recurring.jobs.runCharges();
            String reviewed = review(id);
            long requested = renewals();
            AdminBrowser admin = operator();
            String detail = admin.json(admin.get(SubscriptionAdminController.BASE + "/" + id))
                    .get("restoreReview")
                    .toString();
            String refused = clear(admin, id);
            provider.failInquiries(FakePaymentProvider.lost());
            String unavailable = clear(admin, id);
            provider.failInquiries(null);
            provider.refundAtProvider(paid, 11_000);
            String cleared = clear(admin, id);
            recurring.jobs.runCharges();
            long whileHeld = renewals();
            release();
            recurring.jobs.runCharges();

            // Then
            assertThat(reviewed).isEqualTo("AMOUNT_MISMATCH 2");
            assertThat(requested).isEqualTo(1);
            assertThat(detail).contains(paid, "11000", "9900");
            assertThat(refused).isEqualTo("409 restore-review-not-refunded");
            assertThat(unavailable).isEqualTo("409 restore-review-unavailable");
            assertThat(cleared).isEqualTo("200");
            assertThat(whileHeld).isEqualTo(1);
            assertThat(renewals()).isEqualTo(2);
            assertThat(references(id)).singleElement()
                    .asString()
                    .endsWith("#2");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        }

        @Test
        @DisplayName("업체에서 일부를 환급한 결제나 둘 이상의 결제를 발견하면 반영하지 않고 확인하게 하며, 보류를 해제해도 결제하지 않는다")
        void runCharges_refundedOrMultiple_isReviewed() {
            // Given
            long refunded = renewed();
            provider.refundAtProvider(reference(refunded, 0), 1_000);
            CommerceBackup.restore();
            recurring.jobs.runCharges();
            String first = review(refunded);
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-03-01");
            CommerceBackup.take();
            release();
            provider.declineCharges(true);
            recurring.runChargesOn("2026-03-01");
            provider.declineCharges(false);
            recurring.runChargesOn("2026-03-02");
            provider.pay(reference(id, 0), RecurringSupport.PRICE);
            CommerceBackup.restore();

            // When
            recurring.jobs.runCharges();
            release();
            long before = renewals();
            recurring.jobs.runCharges();

            // Then
            assertThat(first).isEqualTo("REFUNDED 2");
            assertThat(review(id)).isEqualTo("MULTIPLE 2");
            assertThat(renewals()).isEqualTo(before);
            assertThat(alerts()).containsExactly("commerce-restore-hold review 2");
        }

        @Test
        @DisplayName("종료한 정기 결제의 확인을 끝낼 때도 업체에 조회하고, 결제가 남아 있으면 그 내용을 환급 여부 확인으로 넘긴다")
        void clear_endedSubscription_movesRemainingPaymentToRefundCheck() {
            // Given
            long id = renewed();
            String paid = reference(id, 0);
            provider.pay(paid, 11_000);
            CommerceBackup.restore();
            recurring.jobs.runCharges();
            recurring.subscriptions.cancel(id, CancellationRequest.bySeller("복원 뒤의 확인"));
            AdminBrowser admin = operator();

            // When
            provider.failInquiries(FakePaymentProvider.lost());
            String unavailable = clear(admin, id);
            String kept = review(id);
            provider.failInquiries(null);
            String closed = clear(admin, id);
            String check = admin.json(admin.get(SubscriptionAdminController.BASE + "/" + id))
                    .get("refundCheck")
                    .toString();

            // Then
            assertThat(unavailable).isEqualTo("409 restore-review-unavailable");
            assertThat(kept).isEqualTo("AMOUNT_MISMATCH 2");
            assertThat(closed).isEqualTo("200");
            assertThat(review(id)).isEmpty();
            assertThat(check).contains(paid, "\"paidWon\":11000", "\"checkedAt\":null");
            assertThat(alerts()).contains("commerce-restore-hold refund-check 1");
        }

        @Test
        @DisplayName("종료한 정기 결제의 결제를 업체에서 모두 환급했으면 확인할 환급을 남기지 않는다")
        void clear_endedAndRefunded_closes() {
            // Given
            long id = renewed();
            String paid = reference(id, 0);
            provider.pay(paid, 11_000);
            CommerceBackup.restore();
            recurring.jobs.runCharges();
            recurring.subscriptions.cancel(id, CancellationRequest.bySeller("복원 뒤의 확인"));
            provider.refundAtProvider(paid, 11_000);

            // When
            String closed = clear(operator(), id);

            // Then
            assertThat(closed).isEqualTo("200");
            assertThat(alerts()).noneMatch(alert -> alert.contains("refund-check") || alert.contains("review"));
        }
    }

    @Nested
    @DisplayName("자동 결제의 보류")
    class Holding {

        @Test
        @DisplayName("보류하는 동안 새로 결제하거나 결제 실패로 종료하지 않고, 해지를 예약한 것은 종료하며, 해제하면 결제한다")
        void runCharges_held_neitherChargesNorEnds() {
            // Given: 해지를 예약한 것, 결제할 것, 마지막 재시도가 남은 것
            provider.declineCharges(false);
            long failing = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.declineCharges(true);
            recurring.runChargesOn("2026-02-01");
            recurring.runChargesOn("2026-02-02");
            recurring.runChargesOn("2026-02-03");
            provider.declineCharges(false);
            long due = recurring.subscribe();
            long scheduled = recurring.subscribe();
            recurring.subscriptions.cancel(scheduled, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));
            recurring.notifyBefore("2026-03-03");
            hold();
            long before = provider.calls("charge");

            // When
            recurring.runChargesOn("2026-03-03");
            long held = provider.calls("charge");
            List<String> states = List.of(recurring.state(failing), recurring.state(due));
            List<String> alerts = alerts();
            release();
            recurring.jobs.runCharges();

            // Then
            assertThat(held).isEqualTo(before);
            assertThat(states).containsExactly("PAYMENT_FAILED 1 2026-01-31 retry=2026-02-04#3",
                    "ACTIVE 1 2026-03-02 next=2026-03-03");
            assertThat(recurring.state(scheduled)).startsWith("ENDED BUYER_PERIOD_END");
            assertThat(alerts).containsExactly("commerce-restore-hold held null");
            assertThat(provider.calls("charge")).isEqualTo(before + 2);
            assertThat(recurring.state(due)).startsWith("ACTIVE 2 ");
        }

        @Test
        @DisplayName("보류의 해제는 확인했다는 값과 화면에서 본 보류의 시각이 있어야 하고, 권한이 없으면 거부하며, 감사 로그에 기록한다")
        void release_checksConfirmationAndPermission() {
            // Given
            hold();
            AdminBrowser viewer = admins.loginWith("commerce-subscriptions:" + PermissionAction.VIEW);
            AdminBrowser admin = operator();
            String detectedAt = admin.json(admin.get(HOLD))
                    .get("detectedAt")
                    .asString();
            String confirmed = "{\"confirmed\":true,\"detectedAt\":\"" + detectedAt + "\"}";

            // When
            MockHttpServletResponse forbidden = viewer.postJson(HOLD + "/release", confirmed);
            MockHttpServletResponse unconfirmed = admin.postJson(HOLD + "/release", confirmed.replace("true",
                    "false"));
            MockHttpServletResponse stale = admin.postJson(HOLD + "/release", confirmed.replace(detectedAt,
                    "2025-12-31T00:00:00Z"));
            MockHttpServletResponse released = admin.postJson(HOLD + "/release", confirmed);

            // Then
            assertThat(List.of(forbidden.getStatus(), unconfirmed.getStatus())).containsExactly(403, 400);
            assertThat(CommerceFixtures.result(admin, stale)).isEqualTo("409 restore-hold-changed");
            assertThat(admin.json(released)
                    .get("held")
                    .asBoolean()).isFalse();
            assertThat(admin.json(released)
                    .get("releasedBy")
                    .asString()).isNotBlank();
            assertThat(CommerceFixtures.audits()).contains("commerce.restore.release");
        }

        @Test
        @DisplayName("정상 운영에서 처음 조회하면 상태가 없어도 보류하지 않는다")
        void restoreHold_neverRestored_isNotHeld() {
            // When
            AdminBrowser admin = operator();
            String body = admin.json(admin.get(HOLD))
                    .toString();

            // Then
            assertThat(body).contains("\"held\":false")
                    .contains("\"adopted\":0");
        }
    }
}
