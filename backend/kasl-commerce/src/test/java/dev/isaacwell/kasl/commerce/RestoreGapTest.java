package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.OrderJobs;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RefundAdminController;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionResult;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionSettlement;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.RestoreNotice;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.RestoreOperations;
import dev.isaacwell.kasl.commerce.internal.SubscriptionAdminController;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayResult;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayTarget;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.FileSystemUtils;

/** 복원한 DB에서 결과를 바로 정할 수 없는 결제와 환급: 정해질 때까지 기다리거나 관리자가 확인하게 하고, 기록 없이 끝내지 않는다. */
@PaymentIntegrationTest
@TestPropertySource(properties = "kasl.replay.dir=build/tmp/commerce-restore-gap/${random.uuid}")
@ExtendWith(CommerceBackup.class)
class RestoreGapTest {

    private static final long AMOUNT = 10_000;

    private static final String NOTICE = RefundAdminController.BASE + "/restore";

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private RestoreGuard guard;

    @Autowired
    private ReplayRunner runner;

    @Autowired
    private KaslProperties properties;

    private RecurringSupport recurring;

    private FakePaymentProvider provider;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/commerce-restore-gap"));
    }

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
        provider = recurring.provider;
        // 앱이 열어 둔 파일이므로 삭제하지 않고 비운다
        try (Stream<Path> files = Files.list(dir())) {
            for (Path file : files.toList()) {
                Files.writeString(file, "", StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path dir() {
        return Objects.requireNonNull(properties.replay()
                .dir());
    }

    private static ReplayOptions options() {
        return new ReplayOptions(MutableClock.INITIAL, false, Set.of(), true, true);
    }

    /** 복원하고 다시 적용한다. */
    private ReplayReport restoreAndReplay() {
        recurring.clock.advance(Duration.ofMinutes(1));
        CommerceBackup.restore();
        return runner.run(options());
    }

    /** 이 종류의 기록을 적용한 결과와 설명. */
    private static List<String> outcomes(ReplayReport report, String kind) {
        return report.outcomes()
                .stream()
                .filter(outcome -> outcome.record()
                        .kind()
                        .equals(kind))
                .map(outcome -> outcome.status() + " " + outcome.note())
                .toList();
    }

    private void followUp(Duration after) {
        recurring.clock.advance(after);
        recurring.runFollowups();
        context.getBean(OrderJobs.class)
                .runExpiry();
        recurring.runFollowups();
    }

    private static List<String> texts(String sql, long id) {
        return CommerceFixtures.superuser()
                .sql(sql)
                .param("id", id)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 주문의 결제 시도와 주문의 상태. */
    private static List<String> attempts(long orderId) {
        return texts("SELECT p.status || ' ' || p.refunded_amount || ' ' || o.status FROM kasl.commerce_payment p"
                + " JOIN kasl.commerce_order o ON o.id = p.order_id WHERE o.id = :id ORDER BY p.id",
                orderId);
    }

    private AdminBrowser operator() {
        return admins.loginWith("commerce-refunds:VIEW", "commerce-refunds:UPDATE", "commerce-subscriptions:VIEW",
                "commerce-subscriptions:UPDATE")
                .reauthenticate();
    }

    private void refundManually(long orderId, long amountWon) {
        context.getBean(Refunds.class)
                .recordManual(ManualRefund.forOrder(orderId)
                        .amountWon(amountWon)
                        .refundedOn(KstTime.today(recurring.clock))
                        .method("계좌 이체")
                        .reason(RefundReason.AGREEMENT, "구매자와 합의함")
                        .build());
    }

    private long refund(long orderId, RefundReason reason, long amountWon) {
        return context.getBean(Refunds.class)
                .refund(RefundRequest.forOrder(orderId)
                        .amountWon(amountWon)
                        .reason(reason, "설명")
                        .build())
                .id();
    }

    private static String refundState(long refundId) {
        return texts("SELECT status || ' ' || coalesce(failure_category, '-') FROM kasl.commerce_refund WHERE id = :id",
                refundId).getFirst();
    }

    /** 환급이 끝나고 주문에 반영될 때까지 기다린다. 구매자의 이메일은 반영할 때 등록하므로, 그 전에 발송하거나 복원하면 복원 전의 이메일이 뒤에 남는다. */
    private static void awaitDone(long refundId) {
        PaymentTestSupport.await(() -> (refundState(refundId).startsWith("SUCCEEDED") || refundState(refundId)
                .startsWith("FAILED")) && TrackedPaymentTasks.idle(), () -> refundState(refundId));
    }

    private static String review(long subscriptionId) {
        return texts(
                "SELECT concat_ws(' ', restore_review, restore_review_cycle_no) FROM kasl.commerce_subscription WHERE id = :id",
                subscriptionId).getFirst();
    }

    @Nested
    @DisplayName("같은 주문의 결제 시도가 둘 이상일 때")
    class Attempts {

        /** 백업한 뒤 결제창을 열었다가 닫고, 다시 열어 결제했다. 먼저 연 시도를 돌려준다. */
        private PaymentTestSupport.Opened reopenedAndPaid(OrderView order) {
            PaymentTestSupport.Opened closed = recurring.payments.open(order);
            recurring.payments.launch(closed);
            recurring.clock.advance(Duration.ofMinutes(1));
            PaymentTestSupport.Opened paid = recurring.payments.open(order);
            recurring.payments.launch(paid);
            recurring.payments.comeBack(paid);
            return closed;
        }

        @Test
        @DisplayName("결제창을 닫은 시도의 결과를 아직 모르면 결제된 시도를 중복으로 판단하지 않고, 결과가 정해지면 주문을 확인한다")
        void replay_windowReopened_keepsPaidAttempt() {
            // Given
            OrderView order = recurring.payments.place(AMOUNT);
            CommerceBackup.take();
            reopenedAndPaid(order);

            // When
            restoreAndReplay();
            followUp(Duration.ofMinutes(2));
            long early = provider.calls("refund");
            followUp(Duration.ofDays(3));
            followUp(Duration.ofDays(1));

            // Then
            assertThat(early).isZero();
            assertThat(provider.calls("refund")).isZero();
            assertThat(attempts(order.id())).containsExactlyInAnyOrder("FAILED 0 CONFIRMED", "PAID 0 CONFIRMED");
        }

        @Test
        @DisplayName("두 시도가 모두 결제된 것으로 확인되면 하나만 취소한다")
        void replay_bothPaid_cancelsOne() {
            // Given
            OrderView order = recurring.payments.place(AMOUNT);
            CommerceBackup.take();
            provider.pay(reopenedAndPaid(order).reference(), AMOUNT);

            // When
            restoreAndReplay();
            followUp(Duration.ofMinutes(2));
            followUp(Duration.ofHours(1));
            followUp(Duration.ofHours(1));

            // Then
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(attempts(order.id())).containsExactlyInAnyOrder("FAILED 10000 CONFIRMED", "PAID 0 CONFIRMED");
        }

        @Test
        @DisplayName("백업 전에 연 결제창에서 백업 뒤에 결제했으면, 결제 기한이 지났어도 업체에 조회한 뒤에 주문의 만료를 판단한다")
        void expire_openedBeforeBackup_waitsForInquiry() {
            // Given
            OrderView order = context.getBean(Orders.class)
                    .place(CommerceFixtures.service(CommerceFixtures.member("expire"), AMOUNT)
                            .payableUntil(recurring.clock.instant()
                                    .plus(Duration.ofHours(1)))
                            .build());
            PaymentTestSupport.Opened opened = recurring.payments.open(order);
            recurring.payments.launch(opened);
            CommerceBackup.take();
            // 구매자가 돌아오지 않아 업체에 조회해 확인한 결제는 다시 적용할 기록이 없다
            provider.pay(opened.reference(), AMOUNT);
            followUp(Duration.ofMinutes(20));
            assertThat(attempts(order.id())).containsExactly("PAID 0 CONFIRMED");
            restoreAndReplay();

            // When: 결제의 조회보다 만료의 작업이 먼저 실행된다
            recurring.clock.advance(Duration.ofDays(3));
            context.getBean(OrderJobs.class)
                    .runExpiry();
            followUp(Duration.ofMinutes(2));

            // Then
            assertThat(provider.calls("refund")).isZero();
            assertThat(attempts(order.id())).containsExactly("PAID 0 CONFIRMED");
        }
    }

    @Nested
    @DisplayName("해지를 예약한 정기 결제의 회차")
    class Scheduled {

        /** 2회차의 결제가 실패한 때에 백업했다. */
        private long failedAtBackup() {
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            provider.declineCharges(true);
            recurring.runChargesOn("2026-02-01");
            provider.declineCharges(false);
            CommerceBackup.take();
            return id;
        }

        @Test
        @DisplayName("백업할 때 실패한 결제만 있던 회차를 백업 뒤에 결제하고 해지를 예약했으면, 업체에서 발견한 결제를 그 회차에 반영하고 예약을 유지한다")
        void replay_retriedThenScheduled_adoptsCycle() {
            // Given
            long id = failedAtBackup();
            recurring.runChargesOn("2026-02-02");
            recurring.subscriptions.cancel(id, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));
            assertThat(recurring.state(id)).startsWith("CANCEL_SCHEDULED 2 ");
            long charges = provider.calls("charge");

            // When
            restoreAndReplay();
            followUp(Duration.ofMinutes(10));
            recurring.jobs.runCharges();
            followUp(Duration.ofMinutes(10));

            // Then
            assertThat(recurring.state(id)).startsWith("CANCEL_SCHEDULED 2 ");
            assertThat(provider.calls("charge")).isEqualTo(charges);
            assertThat(provider.calls("refund")).isZero();
        }

        @Test
        @DisplayName("회차의 주문이 이미 무효여서 발견한 결제를 반영할 수 없으면 관리자가 확인하게 한다")
        void check_orderAlreadyVoid_isReviewed() {
            // Given
            long id = failedAtBackup();
            recurring.runChargesOn("2026-02-02");
            CommerceBackup.restore();
            CommerceFixtures.superuser()
                    .sql("UPDATE kasl.commerce_order SET status = 'VOID', void_cause = 'PAYMENT_FAILED', voided_at = now(),"
                            + " buyer_name = NULL, buyer_email = NULL, buyer_phone = NULL"
                            + " WHERE subscription_id = :id AND cycle_no = 2")
                    .param("id", id)
                    .update();

            // When
            recurring.jobs.runCharges();

            // Then
            assertThat(review(id)).isEqualTo("AMOUNT_MISMATCH 2");
        }
    }

    @Nested
    @DisplayName("백업 뒤에 직접 환급한 기록")
    class ManualRefunds {

        @Test
        @DisplayName("결제가 아직 확인되지 않았으면 저장해 두고, 결제를 확인할 때 한 번만 적용한다")
        void replay_paymentNotConfirmed_appliesWhenConfirmed() {
            // Given
            OrderView order = recurring.payments.place(AMOUNT);
            CommerceBackup.take();
            PaymentTestSupport.Opened opened = recurring.payments.open(order);
            recurring.payments.launch(opened);
            recurring.payments.comeBack(opened);
            refundManually(order.id(), 3_000);
            recurring.payments.awaitRefunds(opened, "SUCCEEDED manual 3000");
            recurring.deliver();

            // When
            ReplayReport report = restoreAndReplay();
            ReplayReport again = runner.run(options());
            followUp(Duration.ofMinutes(2));
            PaymentTestSupport.await(() -> attempts(order.id()).contains("PAID 3000 CONFIRMED"), () -> attempts(order
                    .id()).toString());

            // Then
            assertThat(outcomes(report, CommerceReplay.REFUND_MANUAL)).singleElement()
                    .asString()
                    .startsWith("APPLIED_CLOSED")
                    .contains(order.orderNumber(), "3000원");
            assertThat(outcomes(again, CommerceReplay.REFUND_MANUAL)).singleElement()
                    .asString()
                    .startsWith("SKIPPED");
            assertThat(report.clean()).isTrue();
            assertThat(recurring.payments.refunds(opened)).containsExactly("SUCCEEDED manual 3000");
            assertThat(provider.calls("refund")).isZero();
            assertThat(recurring.deliveredSubjects()).noneMatch(subject -> subject.contains("환급"));
            AdminBrowser admin = operator();
            assertThat(admin.json(admin.get(NOTICE))
                    .get("unapplied")
                    .size()).isZero();
        }

        @Test
        @DisplayName("주문 번호가 달라진 회차에도 같은 결제이면 적용한다")
        void replay_adoptedCycle_appliesByPayment() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            CommerceBackup.take();
            recurring.runChargesOn("2026-02-01");
            refundManually(cycleOrder(id), 1_000);

            // When
            restoreAndReplay();
            recurring.jobs.runCharges();
            followUp(Duration.ofMinutes(10));
            followUp(Duration.ofMinutes(10));

            // Then
            assertThat(recurring.state(id)).startsWith("ACTIVE 2 ");
            assertThat(attempts(cycleOrder(id))).containsExactly("PAID 1000 CONFIRMED");
        }

        @Test
        @DisplayName("확인되지 않은 회차를 전액 환급한 기록은 주문을 확인한 뒤에 적용해 정기 결제를 종료하지 않는다")
        void replay_wholeCycle_keepsSubscription() {
            // Given
            long id = recurring.subscribe();
            recurring.notifyBefore("2026-02-01");
            CommerceBackup.take();
            recurring.runChargesOn("2026-02-01");
            refundManually(cycleOrder(id), RecurringSupport.PRICE);

            // When
            restoreAndReplay();
            recurring.jobs.runCharges();
            followUp(Duration.ofMinutes(10));
            followUp(Duration.ofMinutes(10));

            // Then
            assertThat(recurring.state(id)).startsWith("ACTIVE 2 ");
            assertThat(attempts(cycleOrder(id))).containsExactly("PAID 9900 CANCELLED");
        }

        private static long cycleOrder(long id) {
            return Long.parseLong(texts(
                    "SELECT id::text FROM kasl.commerce_order WHERE subscription_id = :id AND cycle_no = 2", id)
                    .getFirst());
        }

        @Test
        @DisplayName("대응하는 결제를 찾지 못하면 환급 화면의 안내와 점검 알림에 표시하고, 관리자가 확인하면 목록에서 제외한다")
        void replay_orderLost_waitsForAdministrator() {
            // Given
            CommerceBackup.take();
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            refundManually(opened.order()
                    .id(), 3_000);
            recurring.payments.awaitRefunds(opened, "SUCCEEDED manual 3000");

            // When
            ReplayReport report = restoreAndReplay();
            AdminBrowser admin = operator();
            String notice = admin.json(admin.get(NOTICE))
                    .toString();
            long unapplied = admin.json(admin.get(NOTICE))
                    .get("unapplied")
                    .get(0)
                    .get("id")
                    .asLong();
            long held = admin.json(admin.get(SubscriptionAdminController.BASE + "/restore-hold"))
                    .get("unappliedRefunds")
                    .asLong();
            List<String> alerted = RestoredSaleTest.alerts(context);
            String confirmed = CommerceFixtures.result(admin, admin.postJson(NOTICE + "/unapplied/" + unapplied
                    + "/confirm", "{}"));
            String repeated = CommerceFixtures.result(admin, admin.postJson(NOTICE + "/unapplied/" + unapplied
                    + "/confirm", "{}"));
            String released = CommerceFixtures.result(admin, admin.postJson(NOTICE + "/release",
                    "{\"confirmed\":true,\"detectedAt\":\"" + guard.detectedAt() + "\"}"));

            // Then
            assertThat(report.clean()).isTrue();
            assertThat(notice).contains(opened.order()
                    .orderNumber(), opened.reference(), "\"amountWon\":3000", "NOT_FOUND", "\"releasable\":false");
            assertThat(held).isEqualTo(1);
            assertThat(alerted).contains("unapplied-refund 1");
            assertThat(confirmed).isEqualTo("200");
            assertThat(repeated).startsWith("404");
            assertThat(released).as("정기 결제를 제공하면 정기 결제 화면에서 해제함")
                    .startsWith("409");
            assertThat(RestoredSaleTest.alerts(context)).doesNotContain("unapplied-refund 1");
        }
    }

    @Nested
    @DisplayName("복원으로 사라진 환급의 범위")
    class LostRefunds {

        @Test
        @DisplayName("감지하기 직전의 표시보다 먼저 업체에서 환급한 금액은 사라진 기록이 아니므로, 금액이 같아도 지급된 것으로 처리하지 않고 관리자가 다시 시도하면 지급한다")
        void refund_consoleRefundBeforeMark_isPaid() {
            // Given
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            provider.refundAtProvider(opened.reference(), 3_000);
            provider.reportRefundsAt(recurring.clock.instant());
            recurring.clock.advance(Duration.ofHours(1));
            guard.check();
            CommerceBackup.take();
            restoreAndReplay();
            recurring.clock.advance(Duration.ofHours(1));

            // When
            long id = refund(opened.order()
                    .id(), RefundReason.AGREEMENT, 3_000);
            awaitDone(id);
            String found = refundState(id);
            retry(id);

            // Then
            assertThat(found).isEqualTo("FAILED PROVIDER_REFUND_FOUND");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(6_000);
            assertThat(notice().matchedRefunds()).isZero();
        }

        @Test
        @DisplayName("표시보다 먼저 만든 결제라도 표시 뒤에 환급한 금액과 같으면 업체에 다시 요청하지 않는다")
        void refund_afterMark_isMatched() {
            // Given
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            guard.check();
            CommerceBackup.take();
            recurring.clock.advance(Duration.ofMinutes(30));
            provider.reportRefundsAt(recurring.clock.instant());
            awaitDone(refund(opened.order()
                    .id(), RefundReason.AGREEMENT, 3_000));
            restoreAndReplay();

            // When
            long id = refund(opened.order()
                    .id(), RefundReason.AGREEMENT, 3_000);
            awaitDone(id);

            // Then
            assertThat(refundState(id)).isEqualTo("SUCCEEDED -");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(3_000);
        }

        @Test
        @DisplayName("다시 적용을 두 번 실행해도 감지한 시각과 사라진 기간을 변경하지 않아, 그 사이에 업체에서 환급한 금액을 사라진 기록으로 다루지 않는다")
        void finish_repeated_keepsWindow() {
            // Given
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            guard.check();
            CommerceBackup.take();
            restoreAndReplay();
            Instant detectedAt = guard.detectedAt();
            recurring.clock.advance(Duration.ofHours(1));
            provider.refundAtProvider(opened.reference(), 3_000);
            provider.reportRefundsAt(recurring.clock.instant());
            recurring.clock.advance(Duration.ofHours(1));

            // When
            runner.run(options());
            Instant repeated = guard.detectedAt();
            long id = refund(opened.order()
                    .id(), RefundReason.AGREEMENT, 3_000);
            awaitDone(id);

            // Then
            assertThat(repeated).isEqualTo(detectedAt);
            assertThat(refundState(id)).isEqualTo("FAILED PROVIDER_REFUND_FOUND");
            assertThat(notice().matchedRefunds()).isZero();
        }

        @Test
        @DisplayName("같은 환급인지 알 수 없어 요청하지 않은 환급은 안내의 건수에 포함하고, 관리자가 같은 환급으로 확인하면 지급하지 않고 건수에서 제외한다")
        void notice_confirmedAsSame_isSettledWithoutPayment() {
            // Given
            PaymentTestSupport.Opened opened = lostRefund(3_000);
            provider.reportRefundsAt(null);

            // When
            long id = refund(opened.order()
                    .id(), RefundReason.AGREEMENT, 3_000);
            awaitDone(id);
            String stopped = refundState(id);
            RestoreNotice before = notice();
            context.getBean(CorrectionOperations.class)
                    .confirmProviderRefund(id);
            RestoreNotice after = notice();

            // Then
            assertThat(stopped).isEqualTo("FAILED FOUND_AFTER_RESTORE");
            assertThat(List.of(before.matchedRefunds(), before.stoppedRefunds())).containsExactly(1, 1);
            assertThat(List.of(after.matchedRefunds(), after.stoppedRefunds())).containsExactly(1, 0);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(3_000);
            assertThat(recurring.deliveredSubjects()).noneMatch(subject -> subject.contains("환급"));
        }

        @Test
        @DisplayName("업체에 조회해 먼저 기록한 복원 전의 환급도, 그 뒤에 같은 금액의 환급을 요청하면 관리자가 확인하게 한다")
        void refund_recordedBeforeRequest_waitsForAdministrator() {
            // Given
            PaymentTestSupport.Opened opened = lostRefund(3_000);
            context.getBean(PaymentOperations.class)
                    .reconcile(paymentId(opened));

            // When
            long id = refund(opened.order()
                    .id(), RefundReason.AGREEMENT, 3_000);
            awaitDone(id);

            // Then
            assertThat(refundState(id)).isEqualTo("FAILED FOUND_AFTER_RESTORE");
            assertThat(notice().stoppedRefunds()).isEqualTo(1);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(3_000);
        }

        @Test
        @DisplayName("복원 전의 환급 한 건을 실패한 환급 여럿에 나누어 기록해도 하나로 세고, 구매자에게 이메일을 다시 보내지 않는다")
        void reconcile_dividedRefund_isCountedOnceWithoutMail() {
            // Given
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            for (RefundReason reason : List.of(RefundReason.MISMATCH, RefundReason.AGREEMENT)) {
                provider.nextRefund(order -> {
                    throw FakePaymentProvider.rejected();
                });
                awaitDone(refund(opened.order()
                        .id(), reason, 2_000));
            }
            recurring.deliver();
            guard.check();
            CommerceBackup.take();
            recurring.clock.advance(Duration.ofMinutes(30));
            provider.refundAtProvider(opened.reference(), 4_000);
            provider.reportRefundsAt(recurring.clock.instant());
            restoreAndReplay();

            // When
            context.getBean(PaymentOperations.class)
                    .reconcile(paymentId(opened));
            followUp(Duration.ofMinutes(1));

            // Then
            assertThat(texts("SELECT amount || ' ' || (restore_matched_at IS NOT NULL) FROM kasl.commerce_refund"
                    + " WHERE order_id = :id AND origin = 'provider-side' ORDER BY id",
                    opened.order()
                            .id()))
                    .containsExactly("2000 true", "2000 true");
            assertThat(notice().matchedRefunds()).isEqualTo(1);
            assertThat(recurring.deliveredSubjects()).noneMatch(subject -> subject.contains("환급"));
        }

        /** 표시를 남긴 뒤에 업체를 통해 환급하고 복원한 결제. 환급의 기록은 없고 업체에는 있다. */
        private PaymentTestSupport.Opened lostRefund(long amountWon) {
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            guard.check();
            CommerceBackup.take();
            recurring.clock.advance(Duration.ofMinutes(30));
            provider.reportRefundsAt(recurring.clock.instant());
            awaitDone(refund(opened.order()
                    .id(), RefundReason.AGREEMENT, amountWon));
            recurring.deliver();
            restoreAndReplay();
            return opened;
        }

        private static long paymentId(PaymentTestSupport.Opened opened) {
            return Long
                    .parseLong(texts("SELECT id::text FROM kasl.commerce_payment WHERE order_id = :id", opened.order()
                            .id()).getFirst());
        }

        private RestoreNotice notice() {
            return context.getBean(RestoreOperations.class)
                    .notice();
        }

        private void retry(long refundId) {
            context.getBean(RefundOperations.class)
                    .retry(refundId);
            awaitDone(refundId);
            assertThat(refundState(refundId)).startsWith("SUCCEEDED");
        }

        @Test
        @DisplayName("업체를 통해 환급하면 표시를 남겨, 환급한 뒤에 과거의 DB로 복원한 것을 감지한다")
        void check_onlyProviderRefundAfterBackup_isDetected() {
            // Given
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            guard.check();
            CommerceBackup.take();
            awaitDone(refund(opened.order()
                    .id(), RefundReason.AGREEMENT, 3_000));
            CommerceBackup.restore();

            // When
            guard.check();

            // Then
            assertThat(guard.held()).isTrue();
        }
    }

    @Nested
    @DisplayName("환급 금액의 정정")
    class Corrections {

        @Test
        @DisplayName("백업 뒤에 정정한 환급은 자동으로 정정하지 않고, 다시 정정해야 할 주문과 환급과 금액을 복구 보고에 표시한다")
        void replay_correctedAfterBackup_isReported() {
            // Given
            PaymentTestSupport.Opened opened = recurring.payments.paid(AMOUNT);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            long id = refund(opened.order()
                    .id(), RefundReason.MISMATCH, 4_000);
            awaitDone(id);
            CommerceBackup.take();
            CorrectionOperations corrections = context.getBean(CorrectionOperations.class);
            CorrectionResult corrected = corrections.correct(id, new CorrectionRequest(corrections.options(id)
                    .owedWon(), 1_000L, RefundCorrectionBasis.ENTRY_MISTAKE, "금액을 잘못 입력함", CorrectionSettlement.REQUEST,
                    null));
            awaitDone(Objects.requireNonNull(corrected.successor())
                    .id());

            // When
            List<String> before = outcomes(runner.run(options()), "commerce.refund.correct");
            ReplayReport report = restoreAndReplay();

            // Then
            assertThat(before).singleElement()
                    .asString()
                    .startsWith("SKIPPED");
            assertThat(outcomes(report, "commerce.refund.correct")).singleElement()
                    .asString()
                    .startsWith("APPLIED_CLOSED 관리자가 다시 정정해야 합니다")
                    .contains(opened.order()
                            .orderNumber(), "환급 " + id, "1000원");
            assertThat(refundState(id)).isEqualTo("FAILED REJECTED");
        }
    }

    @Nested
    @DisplayName("기록이 사라진 회차와 종료")
    class LostRecords {

        @Test
        @DisplayName("DB에서 결제할 금액이 없는 회차도 복원한 뒤에는 업체에 조회하고, 결제가 있으면 관리자가 확인하게 한다")
        void charge_freeCycleAfterRestore_isInquired() {
            // Given
            long id = recurring.subscribe(recurring.place(CommerceFixtures.member("free"), 0, RecurringSupport
                    .monthly()
                    .introCycles(3)
                    .build()));
            recurring.moveTo("2026-02-01");
            CommerceBackup.take();
            restoreAndReplay();
            provider.paidBeforeInquiry(RecurringSupport.PRICE);

            // When
            recurring.jobs.runCharges();

            // Then
            assertThat(review(id)).isEqualTo("AMOUNT_MISMATCH 2");
            assertThat(recurring.state(id)).startsWith("ACTIVE 1 ");
        }

        @Test
        @DisplayName("회원의 탈퇴를 다시 적용할 때 정기 결제의 종료 기록이 적용되지 않았으면, 환급을 요청하지 않고 환급 여부를 확인하게 한다")
        void replay_memberLeftWithoutEndRecord_waitsForRefundCheck() {
            // Given
            long id = recurring.subscribe();
            long member = recurring.memberOf(id);
            recurring.moveTo("2026-01-11");
            recurring.payments.transaction()
                    .executeWithoutResult(status -> context.getBean(ReplayLog.class)
                            .record("test.member-left", ReplayTarget.of("member", member), Map.of()));
            recurring.moveTo("2026-01-15");
            recurring.deliver();
            ReplayRunner leaving = new ReplayRunner(dir(), List.of(new ReplayHandler() {

                @Override
                public String kind() {
                    return "test.member-left";
                }

                @Override
                public ReplayResult apply(ReplayRecord record) {
                    context.getBeansOfType(MemberContentHandler.class)
                            .values()
                            .forEach(handler -> handler.detach(member, MemberContentChoice.KEEP));
                    return ReplayResult.applied();
                }
            }), List.of(), context.getBean(PlatformTransactionManager.class));

            // When
            leaving.run(options());
            recurring.runFollowups();

            // Then
            assertThat(recurring.state(id)).startsWith("ENDED MEMBER_LEFT 1 ");
            assertThat(recurring.refunds(id)).isEmpty();
            assertThat(recurring.deliveredSubjects()).isEmpty();
            assertThat(
                    texts("SELECT (refund_check_since IS NOT NULL) || ' ' || (ended_at AT TIME ZONE 'Asia/Seoul')::date"
                            + " FROM kasl.commerce_subscription WHERE id = :id", id))
                    .containsExactly("true 2026-01-11");
        }
    }
}
