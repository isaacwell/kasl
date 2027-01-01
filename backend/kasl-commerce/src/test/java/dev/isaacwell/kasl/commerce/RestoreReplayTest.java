package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionSettlement;
import dev.isaacwell.kasl.commerce.internal.SubscriptionAdminController;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.FileSystemUtils;

/** 백업에서 복원한 뒤의 다시 적용과 복원의 감지. 기록 폴더가 있는 앱에서 실제로 기록한 것을 복원한 DB에 적용한다. */
@PaymentIntegrationTest
@TestPropertySource(properties = "kasl.replay.dir=build/tmp/commerce-replay/${random.uuid}")
@ExtendWith(CommerceBackup.class)
class RestoreReplayTest {

    private static final long AMOUNT = 10_000;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private RestoreGuard guard;

    @Autowired
    private ReplayRunner runner;

    @Autowired
    private ReplayLog log;

    /** 앱이 실제로 기록하는 폴더는 여기서 읽는다(설정의 {@code random.uuid}는 읽을 때마다 값이 달라진다). */
    @Autowired
    private KaslProperties properties;

    private RecurringSupport recurring;

    private FakePaymentProvider provider;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/commerce-replay"));
    }

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
        provider = recurring.provider;
        writeAll("");
    }

    private List<Path> files() {
        try (Stream<Path> found = Files.list(Objects.requireNonNull(properties.replay()
                .dir()))) {
            return found.toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 기록 파일의 내용을 바꾼다. 앱이 열어 둔 파일이므로 삭제하지 않는다. */
    private void writeAll(String content) {
        try {
            for (Path file : files()) {
                Files.writeString(file, content, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ReplayReport replay(boolean dryRun) {
        return runner.run(new ReplayOptions(MutableClock.INITIAL, dryRun, Set.of(), true, true));
    }

    private ReplayReport replay() {
        return replay(false);
    }

    /** 이 종류의 기록을 적용한 결과. */
    private static List<ReplayStatus> statuses(ReplayReport report, String kind) {
        return report.outcomes()
                .stream()
                .filter(outcome -> outcome.record()
                        .kind()
                        .equals(kind))
                .map(ReplayReport.Outcome::status)
                .toList();
    }

    private void release() {
        guard.release(Objects.requireNonNull(guard.status()
                .detectedAt()), "test", Map.of());
    }

    private void cancel(long id, CancellationChoice choice) {
        recurring.subscriptions.cancel(id, CancellationRequest.byBuyer(choice));
    }

    /** 이 사이트에서 환급하고 끝날 때까지 기다린다. */
    private void refundOrder(long orderId, long amountWon) {
        context.getBean(Refunds.class)
                .refund(RefundRequest.forOrder(orderId)
                        .amountWon(amountWon)
                        .reason(RefundReason.AGREEMENT, "구매자와 합의함")
                        .build());
        PaymentTestSupport.await(() -> count("SELECT count(*) FROM kasl.commerce_refund WHERE order_id = :id"
                + " AND status = 'SUCCEEDED' AND applied_at IS NOT NULL", orderId) == 1, () -> "환급이 끝나지 않음");
    }

    private static long count(String sql, long id) {
        return CommerceFixtures.superuser()
                .sql(sql)
                .param("id", id)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("정기 결제의 다시 적용")
    class Subscriptions {

        @Test
        @DisplayName("백업 뒤에 해지한 정기 결제는 다시 종료되어 결제하지 않고, 통지와 환급을 다시 만들지 않으며, 관리자가 확인해도 두 번 환급하지 않는다")
        void replay_cancelledAfterBackup_endsWithoutChargeOrSecondRefund() {
            // Given
            long id = recurring.subscribe();
            recurring.deliver();
            CommerceBackup.take();
            recurring.moveTo("2026-01-11");
            provider.reportRefundsAt(recurring.clock.instant());
            cancel(id, CancellationChoice.IMMEDIATE_REFUND);
            PaymentTestSupport.await(() -> recurring.refunds(id)
                    .toString()
                    .contains("SUCCEEDED"),
                    () -> recurring.refunds(id)
                            .toString());
            String refunded = recurring.refunds(id)
                    .getFirst();
            recurring.deliver();
            CommerceBackup.restore();

            // When
            ReplayReport report = replay();
            ReplayReport again = replay();
            List<String> mails = recurring.deliveredSubjects();
            List<String> refunds = recurring.refunds(id);
            release();
            recurring.chargeOn("2026-02-01");
            recurring.runFollowups();

            // Then
            assertThat(report.clean()).isTrue();
            assertThat(statuses(report, CommerceReplay.SUBSCRIPTION_END)).containsExactly(ReplayStatus.APPLIED);
            assertThat(statuses(again, CommerceReplay.SUBSCRIPTION_END)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(mails).isEmpty();
            assertThat(refunds).isEmpty();
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_REFUND 1 ");
            assertThat(provider.calls("charge")).isEqualTo(1);

            // 관리자가 환급을 요청하면 업체의 환급과 같은 것으로 확인하고 업체에 다시 요청하지 않는다
            AdminBrowser admin = admins.loginWith("commerce-subscriptions:VIEW", "commerce-subscriptions:UPDATE")
                    .reauthenticate();
            String path = SubscriptionAdminController.BASE + "/" + id;
            long owed = admin.json(admin.get(path))
                    .get("refundCheck")
                    .get("refundWon")
                    .asLong();
            String body = "{\"decision\":\"REQUESTED\",\"refundWon\":";
            assertThat(CommerceFixtures.result(admin, admin.postJson(path + "/refund-check", body + (owed + 1) + "}")))
                    .isEqualTo("409 refund-changed");
            assertThat(CommerceFixtures.result(admin, admin.postJson(path + "/refund-check", body + owed + "}")))
                    .isEqualTo("200");
            recurring.awaitRefunds(id, refunded);
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(CommerceFixtures.result(admin, admin.postJson(path + "/refund-check", body + owed + "}")))
                    .startsWith("409");
            assertThat(admin.json(admin.get(path))
                    .get("refundCheck")
                    .get("checkedBy")
                    .asString()).isNotBlank();
        }

        @Test
        @DisplayName("백업 뒤에 해지를 예약했으면 다시 예약되어 기간이 끝나면 결제하지 않고 종료하며, 통지를 다시 발송하지 않는다")
        void replay_cancelScheduledAfterBackup_endsAtPeriodEnd() {
            // Given
            long id = recurring.subscribe();
            CommerceBackup.take();
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.deliver();
            CommerceBackup.restore();

            // When
            ReplayReport report = replay();
            ReplayReport again = replay();
            List<String> mails = recurring.deliveredSubjects();
            String scheduled = recurring.state(id);
            recurring.chargeOn("2026-02-01");

            // Then
            assertThat(statuses(report, CommerceReplay.CANCEL_SCHEDULE)).containsExactly(ReplayStatus.APPLIED);
            assertThat(statuses(again, CommerceReplay.CANCEL_SCHEDULE)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(mails).isEmpty();
            assertThat(scheduled).isEqualTo("CANCEL_SCHEDULED 1 2026-01-31");
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_PERIOD_END 1 ");
            assertThat(provider.calls("charge")).isEqualTo(1);
        }

        @Test
        @DisplayName("백업 뒤에 결제 수단을 변경했으면 이전 결제 수단으로 결제하지 않고, 결제 실패를 구매자에게 알려 다시 등록하게 한다")
        void replay_methodChangedAfterBackup_neverUsesOldMethod() {
            // Given
            long id = recurring.subscribe();
            long order = recurring.view(id)
                    .firstOrderId();
            CommerceBackup.take();
            String path = recurring.operations.changePaymentMethod(recurring.memberOf(id), id, Locale.KOREAN);
            recurring.comeBack(RecurringSupport.base(path));
            recurring.awaitCredentials(order, "REVOKED", "ACTIVE");
            recurring.deliver();
            CommerceBackup.restore();

            // When
            ReplayReport report = replay();
            List<String> credentials = recurring.credentials(order);
            ReplayReport again = replay();
            release();
            recurring.notifyBefore("2026-02-01");
            recurring.deliver();
            recurring.runChargesOn("2026-02-01");

            // Then
            assertThat(statuses(report, CommerceReplay.CREDENTIAL_REPLACE)).containsExactly(
                    ReplayStatus.APPLIED_CLOSED);
            assertThat(credentials).containsExactly("ACTIVE!");
            assertThat(statuses(again, CommerceReplay.CREDENTIAL_REPLACE)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(provider.calls("charge")).isEqualTo(1);
            assertThat(recurring.state(id)).isEqualTo("PAYMENT_FAILED 1 2026-01-31 retry=2026-02-02#1");
            assertThat(recurring.deliveredSubjects()).containsExactly("결제 실패 안내: 이용권");
        }

        @Test
        @DisplayName("백업 뒤에 금액 변경에 동의하지 않은 응답은 다시 적용하고, 정기 결제의 번호를 다른 구매자가 받았으면 적용하지 않는다")
        void replay_declinedAfterBackup_isDeclinedAgain() {
            // Given
            long id = recurring.subscribe();
            recurring.announce(id, 12_900, "2026-03-01", NoConsentAction.KEEP_PRICE);
            recurring.notifyBefore("2026-03-01");
            CommerceBackup.take();
            recurring.decline(id);
            CommerceBackup.restore();

            // When
            ReplayReport report = replay();
            String declined = RecurringSupport.consents(id);
            ReplayReport again = replay();

            // Then
            assertThat(statuses(report, CommerceReplay.CONSENT_DECLINE)).containsExactly(ReplayStatus.APPLIED);
            assertThat(declined).endsWith("9900>12900 DECLINED");
            assertThat(statuses(again, CommerceReplay.CONSENT_DECLINE)).containsExactly(ReplayStatus.SKIPPED);
        }

        @Test
        @DisplayName("기록한 정기 결제가 복원한 DB에 없거나 같은 번호를 다른 정기 결제가 받았으면 적용하지 않는다")
        void replay_idReused_isSkipped() {
            // Given
            CommerceBackup.take();
            long ended = recurring.subscribe();
            cancel(ended, CancellationChoice.PERIOD_END);
            CommerceBackup.restore();
            ReplayReport missing = replay();
            long other = recurring.subscribe();

            // When
            ReplayReport reused = replay();

            // Then
            assertThat(other).isEqualTo(ended);
            assertThat(missing.clean()).isTrue();
            assertThat(statuses(missing, CommerceReplay.CANCEL_SCHEDULE)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(statuses(reused, CommerceReplay.CANCEL_SCHEDULE)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(recurring.state(other)).startsWith("ACTIVE 1 ");
        }
    }

    @Nested
    @DisplayName("백업할 때 결제 중이던 회차")
    class ChargingAtBackup {

        /** 2회차의 결제를 업체가 승인했지만 응답을 받지 못한 때에 백업하고, 그 뒤 결제를 확인한 정기 결제. */
        private long renewedAfterBackup() {
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.nextCharge(charge -> {
                provider.pay(charge.attemptRef(), charge.amountWon());
                throw FakePaymentProvider.lost();
            });
            recurring.runChargesOn("2026-02-01");
            CommerceBackup.take();
            recurring.clock.advance(Duration.ofMinutes(10));
            recurring.runFollowups();
            assertThat(recurring.state(id)).startsWith("ACTIVE 2 ");
            return id;
        }

        private void confirmAfterReplay() {
            recurring.clock.advance(Duration.ofMinutes(10));
            recurring.runFollowups();
            recurring.runFollowups();
        }

        private static String cycle(long id) {
            return CommerceFixtures.superuser()
                    .sql("SELECT o.status || ' ' || p.status || ' ' || p.refunded_amount FROM kasl.commerce_order o"
                            + " JOIN kasl.commerce_payment p ON p.order_id = o.id WHERE o.subscription_id = :id AND o.cycle_no = 2"
                            + " ORDER BY p.id LIMIT 1")
                    .param("id", id)
                    .query(String.class)
                    .single();
        }

        private static String check(long id) {
            return CommerceFixtures.superuser()
                    .sql("SELECT (refund_check_since IS NOT NULL) || ' ' || coalesce(refund_check_decision, '-')"
                            + " FROM kasl.commerce_subscription WHERE id = :id")
                    .param("id", id)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("그 뒤에 결제되고 환급하며 종료했으면, 업체에 남은 결제를 취소하지 않고 회차를 확인해 환급 여부 확인으로 넘긴다")
        void replay_endedWithRefund_keepsPaymentForCheck() {
            // Given
            long id = renewedAfterBackup();
            recurring.moveTo("2026-02-10");
            cancel(id, CancellationChoice.IMMEDIATE_REFUND);
            PaymentTestSupport.await(() -> recurring.refunds(id)
                    .toString()
                    .contains("SUCCEEDED"),
                    () -> recurring.refunds(id)
                            .toString());
            String refunded = cycle(id).substring("CONFIRMED".length());
            recurring.deliver();
            CommerceBackup.restore();

            // When
            replay();
            confirmAfterReplay();
            PaymentTestSupport.await(() -> cycle(id).endsWith(refunded), () -> cycle(id));

            // Then
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(cycle(id)).isIn("CONFIRMED" + refunded, "COMPLETED" + refunded);
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_REFUND 2 ");
            assertThat(check(id)).isEqualTo("true -");
            assertThat(recurring.view(id)
                    .endReason()).contains(EndReason.BUYER_REFUND);
            AdminBrowser admin = admins.loginWith("commerce-subscriptions:VIEW");
            assertThat(admin.json(admin.get(SubscriptionAdminController.BASE + "/" + id))
                    .get("refundCheck")
                    .get("refundWon")
                    .asLong()).as("종료할 때의 환급이 이미 끝남")
                    .isZero();
            assertThat(recurring.deliveredSubjects()).noneMatch(subject -> subject.contains("결제 완료"));
        }

        @Test
        @DisplayName("결제한 기간이 끝나 종료했으면 결제를 취소하지 않고, 먼저 확인을 끝냈어도 결제가 확정되면 다시 확인하게 한다")
        void replay_endedAtPeriodEnd_keepsPaymentAndReopensCheck() {
            // Given
            long id = renewedAfterBackup();
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.chargeOn("2026-03-01");
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_PERIOD_END 2 ");
            CommerceBackup.restore();

            // When
            replay();
            String waiting = cycle(id);
            AdminBrowser admin = admins.loginWith("commerce-subscriptions:VIEW", "commerce-subscriptions:UPDATE")
                    .reauthenticate();
            String confirmed = CommerceFixtures.result(admin, admin.postJson(SubscriptionAdminController.BASE + "/" + id
                    + "/refund-check", "{\"decision\":\"CONFIRMED\"}"));
            confirmAfterReplay();

            // Then
            assertThat(waiting).isEqualTo("PENDING UNKNOWN 0");
            assertThat(confirmed).isEqualTo("200");
            assertThat(cycle(id)).isIn("CONFIRMED PAID 0", "COMPLETED PAID 0");
            assertThat(provider.calls("refund")).isZero();
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_PERIOD_END 2 ");
            assertThat(check(id)).isEqualTo("true -");
        }

        @Test
        @DisplayName("해지를 예약했으면 결제한 회차를 확인하고 해지 예약을 유지하며, 결제를 취소하지 않는다")
        void replay_cancelScheduled_keepsPayment() {
            // Given
            long id = renewedAfterBackup();
            cancel(id, CancellationChoice.PERIOD_END);
            CommerceBackup.restore();

            // When
            replay();
            confirmAfterReplay();

            // Then
            assertThat(cycle(id)).isEqualTo("CONFIRMED PAID 0");
            assertThat(recurring.state(id)).startsWith("CANCEL_SCHEDULED 2 ");
            assertThat(provider.calls("refund")).isZero();
        }

        /** 2회차의 결제에서 환급한 뒤 복원하고 다시 적용했다. */
        private long refundedThenReplayed(long amountWon) {
            long id = renewedAfterBackup();
            refundOrder(cycleOrder(id), amountWon);
            CommerceBackup.restore();
            replay();
            confirmAfterReplay();
            return id;
        }

        private static long cycleOrder(long id) {
            return count("SELECT id FROM kasl.commerce_order WHERE subscription_id = :id AND cycle_no = 2", id);
        }

        private static String review(long id) {
            return CommerceFixtures.superuser()
                    .sql("SELECT coalesce(restore_review || ' ' || restore_review_cycle_no, '-')"
                            + " FROM kasl.commerce_subscription WHERE id = :id")
                    .param("id", id)
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("이용 중인 정기 결제의 회차에서 일부를 환급했으면 나머지를 취소하지 않고 회차를 확인한다")
        void replay_activeCyclePartlyRefunded_isConfirmed() {
            // When
            long id = refundedThenReplayed(3_000);
            PaymentTestSupport.await(() -> cycle(id).endsWith(" 3000"), () -> cycle(id));

            // Then
            assertThat(cycle(id)).isEqualTo("CONFIRMED PAID 3000");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(provider.calls("refund")).isEqualTo(1);
        }

        @Test
        @DisplayName("이용 중인 정기 결제의 회차를 전액 환급했으면 확인하지도 다시 결제하지도 않고, 관리자가 확인을 끝낸 뒤에만 새로 결제한다")
        void replay_activeCycleFullyRefunded_waitsForAdministrator() {
            // Given
            long id = refundedThenReplayed(RecurringSupport.PRICE);
            long charges = provider.calls("charge");
            recurring.deliver();

            // When
            release();
            recurring.chargeOn("2026-02-03");
            recurring.runFollowups();
            recurring.chargeOn("2026-02-04");
            String waiting = cycle(id);
            String review = review(id);
            long afterWaiting = provider.calls("charge");
            AdminBrowser admin = admins.loginWith("commerce-subscriptions:VIEW", "commerce-subscriptions:UPDATE")
                    .reauthenticate();
            String cleared = CommerceFixtures.result(admin, admin.postJson(SubscriptionAdminController.BASE + "/" + id
                    + "/restore-review/clear", "{}"));
            recurring.runFollowups();
            recurring.chargeOn("2026-02-05");

            // Then
            assertThat(waiting).isEqualTo("PENDING FAILED 9900");
            assertThat(review).isEqualTo("REFUNDED 2");
            assertThat(afterWaiting).isEqualTo(charges);
            assertThat(cleared).isEqualTo("200");
            assertThat(provider.calls("charge")).isEqualTo(charges + 1);
            assertThat(recurring.state(id)).startsWith("ACTIVE 2 ");
        }

        @Test
        @DisplayName("결제되지 않은 것으로 확인되면 회차 주문을 무효로 하고, 환급하지 않는 종료이면 환급 여부 확인도 끝낸다")
        void replay_cycleNotPaid_voidsOrder() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.nextCharge(charge -> {
                throw FakePaymentProvider.lost();
            });
            recurring.runChargesOn("2026-02-01");
            CommerceBackup.take();
            cancel(id, CancellationChoice.PERIOD_END);
            recurring.chargeOn("2026-02-02");
            assertThat(recurring.state(id)).startsWith("ENDED BUYER_PERIOD_END 1 ");
            CommerceBackup.restore();

            // When
            replay();
            String waiting = check(id);
            recurring.clock.advance(Duration.ofDays(3));
            recurring.runFollowups();
            recurring.runFollowups();

            // Then
            assertThat(waiting).isEqualTo("true -");
            assertThat(cycle(id)).isEqualTo("VOID FAILED 0");
            assertThat(check(id)).isEqualTo("false -");
            assertThat(provider.calls("refund")).isZero();
        }

        @Test
        @DisplayName("복원과 관계없이 결제 중에 종료한 정기 결제는 뒤늦게 확인한 결제를 전액 취소한다")
        void end_withoutRestore_stillCancelsLatePayment() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.nextCharge(charge -> {
                provider.pay(charge.attemptRef(), charge.amountWon());
                throw FakePaymentProvider.lost();
            });
            recurring.runChargesOn("2026-02-01");

            // When
            recurring.subscriptions.cancel(id, CancellationRequest.bySeller("판매를 중단함"));
            confirmAfterReplay();
            PaymentTestSupport.await(() -> cycle(id).endsWith(" 9900"), () -> cycle(id));

            // Then
            assertThat(cycle(id)).isEqualTo("VOID FAILED 9900");
        }
    }

    @Nested
    @DisplayName("결제와 환급의 다시 적용")
    class Payments {

        @Test
        @DisplayName("백업 전에 만든 주문을 백업 뒤에 결제했으면 결제 시도를 되살려 조회로 확정하고, 다시 적용해도 하나다")
        void replay_paidAfterBackup_isConfirmedByInquiry() {
            // Given
            OrderView order = recurring.payments.place(AMOUNT);
            CommerceBackup.take();
            PaymentTestSupport.Opened opened = recurring.payments.open(order);
            recurring.payments.launch(opened);
            recurring.payments.comeBack(opened);
            CommerceBackup.restore();

            // When
            ReplayReport report = replay();
            ReplayReport again = replay();
            long inquiries = provider.calls("inquire");
            recurring.clock.advance(Duration.ofMinutes(2));
            recurring.runFollowups();

            // Then
            assertThat(inquiries).as("명령은 업체를 호출하지 않음")
                    .isZero();
            assertThat(statuses(report, CommerceReplay.PAYMENT_OPEN)).containsExactly(ReplayStatus.APPLIED);
            assertThat(statuses(again, CommerceReplay.PAYMENT_OPEN)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT p.attempt_ref || ' ' || p.status || ' ' || o.status FROM kasl.commerce_payment p"
                            + " JOIN kasl.commerce_order o ON o.id = p.order_id WHERE o.id = :id")
                    .param("id", order.id())
                    .query(String.class)
                    .list()).containsExactly(opened.reference() + " PAID CONFIRMED");
        }

        @Test
        @DisplayName("같은 번호를 다른 주문이 받았으면 결제 시도를 추가하지 않는다")
        void replay_orderIdReused_addsNothing() {
            // Given
            CommerceBackup.take();
            PaymentTestSupport.Opened opened = recurring.payments.open(AMOUNT);
            CommerceBackup.restore();
            OrderView other = recurring.payments.place(AMOUNT);

            // When
            ReplayReport report = replay();

            // Then
            assertThat(other.id()).isEqualTo(opened.order()
                    .id());
            assertThat(statuses(report, CommerceReplay.PAYMENT_OPEN)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(CommerceFixtures.count("commerce_payment", other.id())).isZero();
        }

        @Test
        @DisplayName("백업 뒤에 기록한 직접 환급은 같은 요청 키로 한 번만 추가되어 환급할 수 있는 금액이 줄어든다")
        void replay_manualRefundAfterBackup_isAddedOnce() {
            // Given
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            CommerceBackup.take();
            context.getBean(Refunds.class)
                    .recordManual(ManualRefund.forOrder(opened.order()
                            .id())
                            .amountWon(6_000)
                            .refundedOn(LocalDate.of(2026, 1, 1))
                            .method("계좌 이체: 예시은행 김구매")
                            .reason(RefundReason.AGREEMENT, "구매자와 합의함")
                            .build());
            String key = requestKey(opened);
            recurring.payments.awaitRefunds(opened, "SUCCEEDED manual 6000");
            recurring.deliver();
            CommerceBackup.restore();

            // When: 주문에 반영하는 것은 앱의 주기 작업이 한다
            ReplayReport report = replay();
            ReplayReport again = replay();
            recurring.runFollowups();
            recurring.payments.awaitRefunds(opened, "SUCCEEDED manual 6000");
            PaymentTestSupport.await(() -> applied(opened), () -> "주문에 반영하지 않음");

            // Then
            assertThat(recurring.deliveredSubjects()).as("구매자는 백업 뒤에 이미 환급 완료 이메일을 받음")
                    .isEmpty();
            assertThat(statuses(report, CommerceReplay.REFUND_MANUAL)).containsExactly(ReplayStatus.APPLIED);
            assertThat(statuses(again, CommerceReplay.REFUND_MANUAL)).containsExactly(ReplayStatus.SKIPPED);
            assertThat(recurring.payments.refunds(opened)).containsExactly("SUCCEEDED manual 6000");
            assertThat(requestKey(opened)).isEqualTo(key);
            assertThat(count("SELECT refundable_won FROM (SELECT p.amount - sum(r.amount) AS refundable_won"
                    + " FROM kasl.commerce_payment p JOIN kasl.commerce_refund r ON r.payment_id = p.id WHERE p.id = :id"
                    + " GROUP BY p.amount) t", opened.id())).isEqualTo(4_000);
        }

        /** 백업 전에 만든 주문을 백업 뒤에 결제하고 환급한 다음 복원하고 다시 적용했다. */
        private PaymentTestSupport.Opened refundedThenReplayed(long amountWon) {
            OrderView order = recurring.payments.place(AMOUNT);
            CommerceBackup.take();
            PaymentTestSupport.Opened opened = recurring.payments.open(order);
            recurring.payments.launch(opened);
            recurring.payments.comeBack(opened);
            refundOrder(order.id(), amountWon);
            recurring.deliver();
            recurring.clock.advance(Duration.ofMinutes(1));
            CommerceBackup.restore();
            replay();
            recurring.clock.advance(Duration.ofMinutes(2));
            recurring.runFollowups();
            recurring.runFollowups();
            return opened;
        }

        private static List<String> orderStates(PaymentTestSupport.Opened opened) {
            return CommerceFixtures.superuser()
                    .sql("SELECT p.status || ' ' || p.refunded_amount || ' ' || o.status FROM kasl.commerce_payment p"
                            + " JOIN kasl.commerce_order o ON o.id = p.order_id WHERE o.id = :id")
                    .param("id", opened.order()
                            .id())
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();
        }

        private boolean refundMailed() {
            return recurring.deliveredSubjects()
                    .stream()
                    .anyMatch(subject -> subject.contains("환급") || subject.contains("취소"));
        }

        @Test
        @DisplayName("백업 뒤에 결제하고 일부를 환급한 주문은 나머지를 취소하지 않고 환급을 기록해 확인하며, 구매자에게 환급 완료 이메일을 다시 보내지 않는다")
        void replay_partlyRefundedAfterBackup_isConfirmed() {
            // When
            PaymentTestSupport.Opened opened = refundedThenReplayed(3_000);
            PaymentTestSupport.await(() -> !orderStates(opened).getFirst()
                    .contains(" 0 "), () -> orderStates(opened).toString());

            // Then
            assertThat(orderStates(opened)).containsExactly("PAID 3000 CONFIRMED");
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(3_000);
            assertThat(refundMailed()).isFalse();
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT origin || ' ' || reason_text || ' ' || (restore_matched_at IS NOT NULL)"
                            + " FROM kasl.commerce_refund WHERE order_id = :id")
                    .param("id", opened.order()
                            .id())
                    .query(String.class)
                    .list()).as("관리자 화면에 표시하는 내용")
                    .singleElement()
                    .asString()
                    .startsWith("provider-side ")
                    .contains("복원 전에 이 사이트에서 처리한 환급")
                    .endsWith(" true");
        }

        @Test
        @DisplayName("백업 뒤에 결제하고 전액 환급한 주문은 확인하지 않고 무효로 하며, 구매자에게 취소 이메일을 다시 보내지 않는다")
        void replay_fullyRefundedAfterBackup_isVoided() {
            // When
            PaymentTestSupport.Opened opened = refundedThenReplayed(AMOUNT);
            PaymentTestSupport.await(() -> orderStates(opened).getFirst()
                    .contains(" 10000 "), () -> orderStates(opened).toString());

            // Then
            assertThat(orderStates(opened)).containsExactly("PAID 10000 VOID");
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(refundMailed()).isFalse();
        }

        @Test
        @DisplayName("확인하지 못한 주문을 백업 뒤에 직접 전액 환급했으면, 다시 적용해 무효로 하고 결제 취소 이메일을 다시 보내지 않는다")
        void replay_manualWholeRefundOfUnconfirmedOrder_voidsWithoutMail() {
            // Given
            context.getBean(TestOrderHandler.class)
                    .failNext(1);
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            assertThat(orderStates(opened)).containsExactly("PAID 0 PENDING");
            CommerceBackup.take();
            context.getBean(Refunds.class)
                    .recordManual(ManualRefund.forOrder(opened.order()
                            .id())
                            .amountWon(AMOUNT)
                            .refundedOn(KstTime.today(recurring.clock))
                            .method("계좌 이체")
                            .reason(RefundReason.AGREEMENT, "구매자와 합의함")
                            .build());
            recurring.payments.awaitRefunds(opened, "SUCCEEDED manual 10000");
            boolean mailedBefore = refundMailed();
            CommerceBackup.restore();

            // When
            replay();
            recurring.runFollowups();
            recurring.payments.awaitRefunds(opened, "SUCCEEDED manual 10000");

            // Then
            assertThat(mailedBefore).isTrue();
            assertThat(orderStates(opened)).containsExactly("PAID 10000 VOID");
            assertThat(refundMailed()).isFalse();
        }

        private static boolean applied(PaymentTestSupport.Opened opened) {
            return count("SELECT count(*) FROM kasl.commerce_refund WHERE payment_id = :id AND applied_at IS NOT NULL",
                    opened.id()) == 1;
        }

        private static String requestKey(PaymentTestSupport.Opened opened) {
            return CommerceFixtures.superuser()
                    .sql("SELECT request_key FROM kasl.commerce_refund WHERE payment_id = :id")
                    .param("id", opened.id())
                    .query(String.class)
                    .single();
        }
    }

    @Nested
    @DisplayName("다시 적용을 마친 뒤의 보류")
    class Finishing {

        @Test
        @DisplayName("다시 적용하면 보류가 시작되고 마지막 기록의 시각을 남기며, 미리 보기는 아무것도 변경하지 않고, 앱이 같은 복원을 다시 감지하지 않는다")
        void finish_afterReplay_holdsOnce() {
            // Given
            long id = recurring.subscribe();
            CommerceBackup.take();
            recurring.moveTo("2026-01-05");
            cancel(id, CancellationChoice.PERIOD_END);
            Instant last = recurring.clock.instant();
            CommerceBackup.restore();
            recurring.moveTo("2026-01-06");

            // When
            replay(true);
            boolean afterPreview = guard.held();
            replay();
            RestoreGuard.Status first = guard.status();
            replay();
            Instant logUntil = guard.status()
                    .logUntil();
            release();
            guard.check();
            recurring.jobs.runCharges();

            // Then
            assertThat(afterPreview).isFalse();
            assertThat(first.held()).isTrue();
            assertThat(first.source()).hasToString("REPLAY");
            assertThat(first.logUntil()).isEqualTo(last);
            assertThat(logUntil).isAfterOrEqualTo(last);
            assertThat(guard.held()).isFalse();
        }
    }

    @Nested
    @DisplayName("표시의 비교")
    class Comparing {

        @Test
        @DisplayName("정상 운영에서 여러 번 비교하고 해지해도 보류하지 않는다")
        void check_normalOperation_doesNotHold() {
            // Given
            long id = recurring.subscribe();

            // When
            guard.check();
            cancel(id, CancellationChoice.PERIOD_END);
            guard.check();
            recurring.moveTo("2026-01-20");
            recurring.jobs.runCharges();

            // Then
            assertThat(guard.held()).isFalse();
        }

        @Test
        @DisplayName("다시 적용하지 않고 앱을 시작하면 표시가 달라 보류하고, 해제한 뒤에는 같은 복원을 다시 감지하지 않는다")
        void check_databaseRestored_holdsOnce() {
            // Given
            long id = recurring.subscribe();
            guard.check();
            CommerceBackup.take();
            cancel(id, CancellationChoice.PERIOD_END);
            CommerceBackup.restore();

            // When
            guard.check();
            RestoreGuard.Status detected = guard.status();
            release();
            guard.check();

            // Then
            assertThat(detected.held()).isTrue();
            assertThat(detected.source()).hasToString("MARK");
            assertThat(detected.logUntil()).isNull();
            assertThat(guard.held()).isFalse();
        }

        @Test
        @DisplayName("기록 폴더를 잃었으면 표시가 달라 보류한다")
        void check_filesLost_holds() {
            // Given
            guard.check();
            guard.check();
            writeAll("");

            // When
            guard.check();

            // Then
            assertThat(guard.status()
                    .source()).hasToString("MARK");
        }

        @Test
        @DisplayName("해지를 처리하는 트랜잭션과 비교가 겹쳐도 복원으로 판단하지 않고, 직접 환급의 기록과 겹쳐도 서로 기다리지 않는다")
        void check_concurrentChanges_neitherHoldsNorDeadlocks() {
            // Given
            long id = recurring.subscribe();
            long other = recurring.subscribe();
            long order = recurring.view(other)
                    .firstOrderId();
            guard.check();

            // When: 종료와 직접 환급이 모두 표시의 행을 마지막에 잠근다
            List<Object> outcomes = CommerceFixtures.race(recurring.payments.transaction(), () -> {
                cancel(id, CancellationChoice.PERIOD_END);
                lockState();
            }, List.of(() -> {
                guard.check();
                return "비교함";
            }, () -> {
                cancel(other, CancellationChoice.IMMEDIATE_REFUND);
                return "종료함";
            }, () -> context.getBean(Refunds.class)
                    .recordManual(ManualRefund.forOrder(order)
                            .amountWon(100)
                            .refundedOn(LocalDate.of(2026, 1, 1))
                            .method("계좌 이체")
                            .reason(RefundReason.AGREEMENT, "합의")
                            .build())));

            // Then
            assertThat(outcomes).allSatisfy(outcome -> assertThat(outcome).isNotInstanceOfAny(
                    DataAccessException.class, IllegalStateException.class));
            assertThat(guard.held()).isFalse();
            assertThat(recurring.state(other)).startsWith("ENDED BUYER_REFUND");
        }

        private void lockState() {
            context.getBean(JdbcClient.class)
                    .sql("SELECT mark FROM kasl.commerce_restore_state FOR UPDATE")
                    .query(Long.class)
                    .single();
        }
    }

    @Nested
    @DisplayName("기록의 내용")
    class Recording {

        /** 종류마다 기록하는 값의 이름. 구매자의 정보, 결제 수단의 식별값, 사람이 입력한 설명은 기록하지 않는다. */
        private static final Map<String, Set<String>> ALLOWED = Map.of(CommerceReplay.SUBSCRIPTION_END, Set.of(
                "orderNumber", "reason", "endedAt", "mark"), CommerceReplay.CANCEL_SCHEDULE,
                Set.of("orderNumber",
                        "requestedAt", "mark"),
                CommerceReplay.CREDENTIAL_REPLACE, Set.of("orderNumber",
                        "revokedCredentialId", "mark"),
                CommerceReplay.CONSENT_DECLINE, Set.of("orderNumber",
                        "messageKey", "textHash", "locale", "respondedAt", "mark"),
                CommerceReplay.PAYMENT_OPEN,
                Set.of("orderNumber", "attemptRef", "provider", "origin", "amount", "createdAt", "settlesBy"),
                CommerceReplay.PAYMENT_CONFIRM, Set.of("attemptRef", "providerPaymentId"),
                CommerceReplay.REFUND_MANUAL, Set.of("orderNumber", "requestKey", "attemptRef", "amount", "reasonKind",
                        "completedAt", "mark"),
                CommerceReplay.REFUND_CORRECT, Set.of("orderNumber", "requestKey", "amount", "mark"),
                CommerceReplay.MARK, Set.of("mark"));

        @Test
        @DisplayName("기록하는 모든 종류에 처리기가 있고 허용한 값만 기록하며, 구매자의 정보와 결제 수단의 식별값과 입력한 설명이 없다")
        void record_everyKind_hasHandlerAndNoPersonalData() throws IOException {
            // Given
            long id = recurring.subscribe();
            recurring.announce(id, 12_900, "2026-03-01", NoConsentAction.KEEP_PRICE);
            recurring.notifyBefore("2026-03-01");
            recurring.decline(id);
            String path = recurring.operations.changePaymentMethod(recurring.memberOf(id), id, Locale.KOREAN);
            recurring.comeBack(RecurringSupport.base(path));
            long other = recurring.subscribe();
            cancel(other, CancellationChoice.PERIOD_END);
            recurring.subscriptions.cancel(other, CancellationRequest.bySeller("김구매 님의 전화 요청"));
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            context.getBean(Refunds.class)
                    .recordManual(ManualRefund.forOrder(opened.order()
                            .id())
                            .amountWon(1_000)
                            .refundedOn(KstTime.today(recurring.clock))
                            .method("예시은행 110-0000-0199")
                            .reason(RefundReason.AGREEMENT, "김구매 님과 합의")
                            .build());
            // 판매자가 해지한 정기 결제의 환급이 아래에서 정하는 응답을 대신 받지 않게 한다
            TrackedPaymentTasks.awaitIdle();
            provider.nextRefund(refund -> {
                throw FakePaymentProvider.rejected();
            });
            long failed = context.getBean(Refunds.class)
                    .refund(RefundRequest.forOrder(opened.order()
                            .id())
                            .amountWon(2_000)
                            .reason(RefundReason.MISMATCH, "김구매 님의 상품이 다름")
                            .build())
                    .id();
            PaymentTestSupport.await(() -> count(
                    "SELECT count(*) FROM kasl.commerce_refund WHERE id = :id AND status = 'FAILED'", failed) == 1,
                    () -> "환급이 끝나지 않음");
            context.getBean(CorrectionOperations.class)
                    .correct(failed, new CorrectionRequest(2_000L, 1_000L, RefundCorrectionBasis.ENTRY_MISTAKE,
                            "김구매 님의 금액을 잘못 입력함", CorrectionSettlement.REQUEST, null));
            guard.check();

            // When
            List<ReplayRecord> records = log.readSince(Instant.EPOCH);
            Set<String> handled = new TreeSet<>();
            context.getBeansOfType(ReplayHandler.class)
                    .values()
                    .forEach(handler -> handled.add(handler.kind()));
            StringBuilder lines = new StringBuilder();
            for (Path file : files()) {
                lines.append(Files.readString(file));
            }

            // Then
            assertThat(records.stream()
                    .map(ReplayRecord::kind)
                    .filter(kind -> kind.startsWith("commerce."))).containsAll(ALLOWED.keySet())
                    .allSatisfy(kind -> assertThat(ALLOWED).containsKey(kind));
            assertThat(handled).containsAll(ALLOWED.keySet());
            assertThat(records).filteredOn(record -> ALLOWED.containsKey(record.kind()))
                    .allSatisfy(record -> assertThat(ALLOWED.get(record.kind())).containsAll(record.payload()
                            .keySet()));
            assertThat(lines.toString()).doesNotContain("buyer@example.com", "stored-", "김구매", "예시은행", "합의",
                    "0000-0199");
        }
    }
}
