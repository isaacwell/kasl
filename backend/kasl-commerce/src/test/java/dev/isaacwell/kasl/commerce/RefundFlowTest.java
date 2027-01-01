package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.mock.web.MockHttpServletResponse;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** 환급: 결제한 금액보다 많이 환급하지 않고, 응답이 유실되거나 업체의 관리 화면에서 환급해도 같은 금액을 두 번 환급하지 않는다. */
@PaymentIntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class RefundFlowTest {

    private static final long AMOUNT = 10_000;

    private static final String REFUNDS = "/api/admin/commerce/refunds";

    @Autowired
    private PaymentTestSupport.Payments payments;

    @Autowired
    private PaymentTestSupport.RefundRecorder refunded;

    @Autowired
    private Refunds refunds;

    @Autowired
    private RefundOperations operations;

    @Autowired
    private RefundRunner runner;

    @Autowired
    private RefundStore store;

    @Autowired
    private PaymentOperations paymentOperations;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        payments.reset();
    }

    private static RefundRequest request(PaymentTestSupport.Opened opened, long amountWon) {
        return RefundRequest.forOrder(opened.order()
                .id())
                .amountWon(amountWon)
                .reason(RefundReason.AGREEMENT, "합의")
                .build();
    }

    private ManualRefund manual(PaymentTestSupport.Opened opened, long amountWon) {
        return ManualRefund.forOrder(opened.order()
                .id())
                .amountWon(amountWon)
                .refundedOn(KstTime.today(clock))
                .method("계좌 이체")
                .reason(RefundReason.AGREEMENT, "합의")
                .build();
    }

    private static RefundRequest unavailable(PaymentTestSupport.Opened opened) {
        return RefundRequest.forOrder(opened.order()
                .id())
                .amountWon(AMOUNT)
                .reason(RefundReason.SUPPLY_IMPOSSIBLE, "재고 없음")
                .build();
    }

    /** 환급의 법정 기한과 지연배상금. */
    private static String deadline(long refundId) {
        return CommerceFixtures.superuser()
                .sql("SELECT due_on || ' ' || coalesce(delay_interest::text, '-') FROM kasl.commerce_refund WHERE id = :id")
                .param("id", refundId)
                .query(String.class)
                .single();
    }

    /** 다음에 확인할 때까지 시간을 보내고 주기 작업을 실행한다. */
    private void runLater() {
        clock.advance(Duration.ofMinutes(5));
        runner.runDue();
    }

    private static String failure(long refundId) {
        return CommerceFixtures.superuser()
                .sql("SELECT status || ' ' || coalesce(failure_category, '-') FROM kasl.commerce_refund WHERE id = :id")
                .param("id", refundId)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("요청과 상한")
    class Requesting {

        @Test
        @DisplayName("나누어 환급하면 환급마다 사이트의 처리를 한 번 호출하고, 모두 환급하면 주문이 취소되며, 그 뒤의 환급은 거부한다")
        void refund_partialThenRest_cancelsOrder() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);

            // When
            refunds.refund(request(opened, 3_000));
            payments.awaitRefunds(opened, "SUCCEEDED module 3000");
            String partly = payments.state(opened);
            refunds.refund(request(opened, 7_000));
            payments.awaitRefunds(opened, "SUCCEEDED module 3000", "SUCCEEDED module 7000");

            // Then
            assertThat(partly).isEqualTo("PAID/CONFIRMED");
            assertThat(payments.state(opened)).isEqualTo("PAID/CANCELLED");
            assertThat(refunded.amounts()).containsExactly(3_000L, 7_000L);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
            assertThatThrownBy(() -> refunds.refund(request(opened, 1))).satisfies(thrown -> PaymentTestSupport
                    .assertCode(thrown, "refund-exceeds"));
        }

        @Test
        @DisplayName("환급과 수동 기록이 동시에 요청되면 먼저 잠근 하나만 접수되고 합계가 결제한 금액을 넘지 않는다")
        void refund_concurrentWithManual_acceptsOne() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);

            // When
            List<Object> outcomes = CommerceFixtures.race(payments.transaction(), () -> refunds.recordManual(manual(
                    opened, 6_000)), List.of(() -> refunds.refund(request(opened, 6_000)),
                            () -> refunds.recordManual(
                                    manual(opened, 6_000))));

            // Then
            assertThat(outcomes).hasSize(2)
                    .allSatisfy(outcome -> PaymentTestSupport.assertCode(outcome, "refund-exceeds"));
            payments.awaitRefunds(opened, "SUCCEEDED manual 6000");
            assertThat(provider.calls("refund")).isZero();
        }

        @Test
        @DisplayName("공급할 수 없어 환급하면 결제한 날부터 3영업일을 기한으로 기록하고, 기한 안에 끝나면 지연배상금이 없다")
        void refund_supplyImpossible_recordsDeadlineFromPaymentDate() {
            // Given: 2026-01-01(목, 공휴일)에 결제했고 토요일의 처리를 선택하지 않아 영업일로 센다
            clock.set(MutableClock.INITIAL);
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);

            // When
            long id = refunds.refund(unavailable(opened))
                    .id();
            payments.awaitRefunds(opened, "SUCCEEDED module 10000");

            // Then
            assertThat(deadline(id)).isEqualTo("2026-01-05 -");
        }

        @Test
        @DisplayName("기한이 지나 요청한 환급이 실패하고 며칠 뒤 성공하면 끝난 날까지의 지연배상금을 기록하고, 업체에는 결제한 금액만 요청한다")
        void refund_failedThenSucceededLater_recordsInterestUntilCompletion() {
            // Given
            clock.set(MutableClock.INITIAL);
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(9)));
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            long id = refunds.refund(unavailable(opened))
                    .id();
            payments.awaitRefunds(opened, "FAILED module 10000");

            // When
            Long requested = operations.get(id)
                    .delayInterestWon();
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(11)));
            Long waiting = operations.get(id)
                    .delayInterestWon();
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(14)));
            operations.retry(id);
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(30)));

            // Then: 10,000원 × 15% ÷ 365 = 하루 4.1원. 5일이면 20.5원, 7일이면 28.8원, 10일이면 41.1원이고 1원 미만은 올린다
            assertThat(List.of(requested, waiting, operations.get(id)
                    .delayInterestWon())).containsExactly(21L, 29L, 42L);
            assertThat(deadline(id)).isEqualTo("2026-01-05 42");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
            assertThat(payments.state(opened)).isEqualTo("PAID/CANCELLED");
        }

        @Test
        @DisplayName("업체가 처리하고 응답이 유실된 환급은 며칠 뒤에 확인해도 업체가 처리한 날까지의 지연배상금을 기록한다")
        void refund_responseLost_recordsInterestUntilProviderDate() {
            // Given
            clock.set(MutableClock.INITIAL);
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(9)));
            provider.nextRefund(order -> {
                provider.doRefund(order);
                provider.reportRefundsAt(clock.instant());
                throw FakePaymentProvider.lost();
            });
            long id = refunds.refund(unavailable(opened))
                    .id();
            payments.awaitRefunds(opened, "UNKNOWN module 10000");

            // When
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(14)));
            runner.runDue();

            // Then
            assertThat(deadline(id)).isEqualTo("2026-01-05 21");
        }

        @Test
        @DisplayName("공급할 수 없어 업체를 거치지 않고 환급한 기록에도 결제한 날부터 계산한 기한과 돌려준 날까지의 지연배상금을 남긴다")
        void recordManual_supplyImpossible_recordsDeadline() {
            // Given
            clock.set(MutableClock.INITIAL);
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);

            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(14)));

            // When
            long id = refunds.recordManual(ManualRefund.forOrder(opened.order()
                    .id())
                    .amountWon(AMOUNT)
                    .refundedOn(LocalDate.of(2026, 1, 10))
                    .method("계좌 이체")
                    .reason(RefundReason.SUPPLY_IMPOSSIBLE, "재고 없음")
                    .build())
                    .id();

            // Then
            assertThat(deadline(id)).isEqualTo("2026-01-05 21");
        }

        @Test
        @DisplayName("한 환급이 진행 중이면 동시에 요청한 환급과 수동 기록을 거부한다")
        void refund_concurrent_acceptsOne() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            CountDownLatch release = new CountDownLatch(1);
            provider.nextRefund(order -> {
                PaymentTestSupport.await(() -> release.getCount() == 0, () -> "업체의 응답을 보내지 않았습니다");
                return provider.doRefund(order);
            });

            // When
            List<Object> outcomes = CommerceFixtures.race(payments.transaction(), () -> refunds.refund(request(opened,
                    4_000)), List.of(() -> refunds.refund(request(opened, 4_000)),
                            () -> refunds.recordManual(manual(
                                    opened, 4_000))));
            release.countDown();

            // Then
            assertThat(outcomes).allSatisfy(outcome -> PaymentTestSupport.assertCode(outcome, "refund-in-progress"));
            payments.awaitRefunds(opened, "SUCCEEDED module 4000");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }

        @Test
        @DisplayName("사이트의 트랜잭션을 되돌리면 환급의 기록도 업체에 대한 요청도 없다")
        void refund_rolledBack_leavesNothing() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);

            // When
            payments.transaction()
                    .executeWithoutResult(status -> {
                        refunds.refund(request(opened, 1_000));
                        status.setRollbackOnly();
                    });
            runLater();

            // Then
            assertThat(payments.refunds(opened)).isEmpty();
            assertThat(provider.calls("refund")).isZero();
        }

        @Test
        @DisplayName("커밋한 직후 앱이 종료되어 요청하지 못한 환급은 주기 작업이 한 번 요청한다")
        void runDue_requestedButNotSent_sendsOnce() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = CommerceFixtures.refund(opened.id(), "REQUESTED", 2_000);
            CommerceFixtures.superuser()
                    .sql("UPDATE kasl.commerce_refund SET next_check_at = :now WHERE id = :id")
                    .param("now", clock.instant()
                            .atOffset(ZoneOffset.UTC))
                    .param("id", id)
                    .update();

            // When
            runLater();
            runLater();

            // Then
            payments.awaitRefunds(opened, "SUCCEEDED module 2000");
            assertThat(provider.calls("refund")).isEqualTo(1);
        }

        @Test
        @DisplayName("일부 환급을 지원하지 않는 업체이면 관리자의 요청은 거부하고, 정기 결제의 해지는 실패한 환급으로 남긴다")
        void request_partialUnsupported_refusesAdminAndRecordsCancellation() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            provider.capabilities(PaymentCapability.INQUIRE_BY_ATTEMPT_REF);

            // When
            long id = operations.request(new RefundOperations.Command(opened.order()
                    .id(), 5_000, RefundReason.SUBSCRIPTION_CANCEL, null, null, RefundDue.NONE, null, null, "system"));

            // Then
            assertThat(failure(id)).isEqualTo("FAILED PARTIAL_UNSUPPORTED");
            assertThatThrownBy(() -> refunds.refund(request(opened, 5_000))).satisfies(thrown -> PaymentTestSupport
                    .assertCode(thrown, "refund-partial-unsupported"));
            assertThat(provider.calls("refund")).isZero();
        }

        @Test
        @DisplayName("사이트의 처리가 실패해도 환급한 사실은 남고, 다시 반영해도 업체에 요청하지 않는다")
        void refund_siteHandlerFails_isAppliedLater() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            refunded.failNext(1);

            // When
            refunds.refund(request(opened, AMOUNT));
            PaymentTestSupport.await(() -> CommerceFixtures.audits()
                    .contains("commerce.refund.followup-failed"), () -> String.valueOf(CommerceFixtures.audits()));
            String failed = payments.refunds(opened) + " " + payments.state(opened);
            clock.advance(Duration.ofHours(1));
            runner.runDue();

            // Then
            assertThat(failed).isEqualTo("[SUCCEEDED module 10000] PAID/CONFIRMED");
            payments.awaitRefunds(opened, "SUCCEEDED module 10000");
            assertThat(payments.state(opened)).isEqualTo("PAID/CANCELLED");
            assertThat(refunded.amounts()).containsExactly(AMOUNT);
            assertThat(provider.calls("refund")).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("응답의 유실과 업체의 관리 화면에서 한 환급")
    class LostAndConsole {

        private long requestLost(PaymentTestSupport.Opened opened, boolean processed) {
            provider.nextRefund(order -> {
                if (processed) {
                    provider.doRefund(order);
                }
                throw FakePaymentProvider.lost();
            });
            long id = refunds.refund(request(opened, 4_000))
                    .id();
            PaymentTestSupport.await(() -> CommerceFixtures.superuser()
                    .sql("SELECT failure_text IS NOT NULL FROM kasl.commerce_refund WHERE id = :id")
                    .param("id", id)
                    .query(Boolean.class)
                    .single(), () -> failure(id));
            return id;
        }

        @Test
        @DisplayName("업체가 처리했지만 응답이 유실되었으면 누적 환급액으로 확인하고 다시 요청하지 않는다")
        void runDue_lostButProcessed_succeedsWithoutRequest() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            requestLost(opened, true);

            // When
            runLater();

            // Then
            payments.awaitRefunds(opened, "SUCCEEDED module 4000");
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }

        @Test
        @DisplayName("업체가 처리하지 않았으면 같은 요청 키로 다시 요청해 한 번만 환급한다")
        void runDue_lostAndNotProcessed_requestsAgainWithSameKey() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = requestLost(opened, false);
            AtomicReference<String> key = new AtomicReference<>("");
            provider.nextRefund(order -> {
                key.set(order.requestKey());
                return provider.doRefund(order);
            });

            // When
            runLater();

            // Then
            payments.awaitRefunds(opened, "SUCCEEDED module 4000");
            assertThat(key.get()).isEqualTo(CommerceFixtures.superuser()
                    .sql("SELECT request_key FROM kasl.commerce_refund WHERE id = :id")
                    .param("id", id)
                    .query(String.class)
                    .single());
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }

        @Test
        @DisplayName("누적 환급액이 이 환급의 금액으로 설명되지 않으면 실패로 하고 늘어난 금액을 기록하며 다시 요청하지 않는다")
        void runDue_lostAndOtherAmount_failsAndRecordsDifference() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = requestLost(opened, false);
            provider.refundAtProvider(opened.reference(), 1_500);

            // When
            runLater();
            runLater();

            // Then
            payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED provider-side 1500");
            assertThat(failure(id)).isEqualTo("FAILED AMOUNT_CHANGED");
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThatThrownBy(() -> operations.retry(id)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                    "refund-not-retryable"));
        }

        @Test
        @DisplayName("업체의 관리 화면에서 전액을 환급했으면 다시 확인할 때 한 번만 기록하고 주문을 취소한다")
        void recheck_refundedAtProvider_isRecordedOnce() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            provider.refundAtProvider(opened.reference(), AMOUNT);

            // When
            for (int i = 0; i < 2; i++) {
                clock.advance(Duration.ofMinutes(1));
                paymentOperations.recheck(opened.order()
                        .id());
            }

            // Then
            payments.awaitRefunds(opened, "SUCCEEDED provider-side 10000");
            assertThat(payments.state(opened)).isEqualTo("PAID/CANCELLED");
            assertThat(refunded.amounts()).containsExactly(AMOUNT);
        }

        @Test
        @DisplayName("처음 요청하는 환급 전에 업체의 관리 화면에서 환급한 금액이 있으면 기록만 하고, 같은 환급인지 확인하기 전에는 요청하지 않는다")
        void refund_afterConsoleRefund_isNotRequestedBeforeConfirmation() {
            // Given
            PaymentTestSupport.Opened within = payments.paid(AMOUNT);
            PaymentTestSupport.Opened beyond = payments.paid(AMOUNT);
            provider.refundAtProvider(within.reference(), 3_000);
            provider.refundAtProvider(beyond.reference(), 8_000);

            // When
            long asked = refunds.refund(request(within, 5_000))
                    .id();
            long exceeded = refunds.refund(request(beyond, 5_000))
                    .id();

            // Then
            payments.awaitRefunds(within, "FAILED module 5000", "SUCCEEDED provider-side 3000");
            payments.awaitRefunds(beyond, "FAILED module 5000", "SUCCEEDED provider-side 8000");
            assertThat(failure(exceeded)).isEqualTo("FAILED PROVIDER_REFUND_FOUND");
            assertThat(failure(asked)).isEqualTo("FAILED PROVIDER_REFUND_FOUND");
            assertThat(provider.calls("refund")).isZero();
            assertThat(provider.refundedWon(within.reference())).isEqualTo(3_000);
            assertThat(provider.refundedWon(beyond.reference())).isEqualTo(8_000);
        }
    }

    @Nested
    @DisplayName("거절된 환급의 다시 시도")
    class Retrying {

        private long rejected(PaymentTestSupport.Opened opened) {
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            long id = refunds.refund(request(opened, 4_000))
                    .id();
            payments.awaitRefunds(opened, "FAILED module 4000");
            return id;
        }

        private String retried(long failedId) {
            operations.retry(failedId);
            return "다시 시도함";
        }

        private Object replace(long failedId) {
            return operations.recordManualReplacement(failedId, 4_000, KstTime.today(clock), "계좌 이체", null);
        }

        @Test
        @DisplayName("직접 환급의 기록이 먼저 주문을 잠그면 동시에 요청한 다시 시도는 거부되어 업체에 요청하지 않는다")
        void recordManualReplacement_concurrentRetry_refundsOnce() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long failed = rejected(opened);
            long before = provider.calls("refund");

            // When
            List<Object> outcomes = CommerceFixtures.race(payments.transaction(), () -> replace(failed), List.of(
                    () -> retried(failed), () -> replace(failed)));

            // Then
            PaymentTestSupport.assertCode(outcomes.get(0), "refund-not-retryable");
            PaymentTestSupport.assertCode(outcomes.get(1), "manual-not-failed");
            payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED manual 4000");
            assertThat(failure(failed)).isEqualTo("FAILED REPLACED_BY_MANUAL");
            assertThat(provider.calls("refund")).isEqualTo(before);
            assertThat(refunded.amounts()).containsExactly(4_000L);
        }

        @Test
        @DisplayName("다시 시도하는 중이거나 결과를 알 수 없는 환급은 직접 환급한 것으로 기록할 수 없다")
        void recordManualReplacement_retryRunningOrUnknown_isRefused() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long failed = rejected(opened);
            List<Throwable> whileRequesting = new CopyOnWriteArrayList<>();
            provider.nextRefund(order -> {
                whileRequesting.add(CompletableFuture.supplyAsync(() -> catchThrowable(() -> replace(failed)))
                        .join());
                provider.doRefund(order);
                throw FakePaymentProvider.lost();
            });

            // When
            operations.retry(failed);
            Throwable whileUnknown = catchThrowable(() -> replace(failed));
            runLater();

            // Then
            assertThat(whileRequesting).hasSize(1);
            PaymentTestSupport.assertCode(whileRequesting.getFirst(), "refund-in-progress");
            PaymentTestSupport.assertCode(whileUnknown, "refund-in-progress");
            payments.awaitRefunds(opened, "SUCCEEDED module 4000");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }

        @Test
        @DisplayName("직접 환급한 금액은 실패한 환급의 금액과 같아야 하고, 같은 금액의 직접 환급을 따로 기록해도 실패한 환급을 다시 시도할 수 없다")
        void recordManual_sameAmountAsFailed_stopsRetry() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long failed = rejected(opened);

            // When
            List<Throwable> different = Stream.of(3_999L, 4_001L)
                    .map(won -> catchThrowable(() -> operations.recordManualReplacement(failed, won, KstTime.today(
                            clock), "계좌 이체", null)))
                    .toList();
            refunds.recordManual(manual(opened, 4_000));

            // Then
            assertThat(different).hasSize(2)
                    .allSatisfy(thrown -> PaymentTestSupport.assertCode(thrown, "manual-amount-differs"));
            assertThatThrownBy(() -> operations.retry(failed)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                    "refund-not-retryable"));
            assertThat(provider.refundedWon(opened.reference())).isZero();
        }

        @Test
        @DisplayName("조회가 오래 걸려 다른 곳에서 같은 환급을 이어서 요청했으면 먼저 조회한 쪽은 요청하지 않는다")
        void run_slowInquiry_doesNotRequestTwice() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = rejected(opened);
            long before = provider.calls("refund");
            provider.duringInquiry(() -> {
                clock.advance(Duration.ofMinutes(4));
                provider.nextRefund(order -> {
                    throw FakePaymentProvider.lost();
                });
                runner.run(id);
            });

            // When
            operations.retry(id);

            // Then
            assertThat(payments.refunds(opened)).containsExactly("UNKNOWN module 4000");
            assertThat(provider.calls("refund") - before).isEqualTo(1);
        }

        @Test
        @DisplayName("업체의 구현이 던진 예외의 메시지는 로그, 감사 로그, 환급 기록에 남지 않고 오류 코드와 종류만 남는다")
        void refund_providerThrowsPersonalData_isNotRecorded(CapturedOutput output) {
            // Given
            PaymentTestSupport.Opened rejected = payments.paid(AMOUNT);
            PaymentTestSupport.Opened broken = payments.paid(AMOUNT);

            // When
            provider.nextRefund(order -> {
                throw new PaymentProviderException(PaymentProviderException.Kind.REJECTED, "박환급 고객의 요청을 거절함", "R-77",
                        null, null);
            });
            refunds.refund(request(rejected, 4_000));
            payments.awaitRefunds(rejected, "FAILED module 4000");
            provider.nextRefund(order -> {
                throw new IllegalStateException("박환급 고객의 응답을 읽지 못함");
            });
            refunds.refund(request(broken, 4_000));
            payments.awaitRefunds(broken, "UNKNOWN module 4000");
            PaymentTestSupport.await(() -> output.getAll()
                    .contains("결제대행 업체 구현의 예외 IllegalStateException"), output::getAll);

            // Then
            String recorded = CommerceFixtures.superuser()
                    .sql("SELECT string_agg(to_jsonb(r)::text, ' ') FROM kasl.commerce_refund r")
                    .query(String.class)
                    .single()
                    + CommerceFixtures.superuser()
                            .sql("SELECT string_agg(to_jsonb(a)::text, ' ') FROM kasl_audit.audit_log a")
                            .query(String.class)
                            .single();
            assertThat(output.getAll()).contains("오류 코드 R-77")
                    .doesNotContain("박환급");
            assertThat(recorded).contains("오류 코드 R-77")
                    .doesNotContain("박환급");
        }

        @Test
        @DisplayName("기한이 있는 실패한 환급이 남아 있으면 더 많은 금액의 환급은 거부하고, 남은 금액 이하의 환급은 기한을 이어받는다")
        void refund_moreThanFailedWithDeadline_isRefused() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            long failed = refunds.refund(RefundRequest.forOrder(opened.order()
                    .id())
                    .amountWon(4_000)
                    .reason(RefundReason.SUPPLY_IMPOSSIBLE, "일부 재고 없음")
                    .build())
                    .id();
            payments.awaitRefunds(opened, "FAILED module 4000");

            // When
            Throwable more = catchThrowable(() -> refunds.refund(request(opened, 5_000)));
            long next = refunds.refund(request(opened, 4_000))
                    .id();
            payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED module 4000");
            refunds.refund(request(opened, 1_000));
            payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED module 4000", "SUCCEEDED module 1000");

            // Then
            PaymentTestSupport.assertCode(more, "refund-failed-remains");
            assertThat(operations.get(next)
                    .dueOn()).isNotNull()
                    .isEqualTo(operations.get(failed)
                            .dueOn());
            assertThat(operations.get(failed)
                    .manuallyReplaceable()).isFalse();
            assertThat(operations.ofOrder(opened.order()
                    .id())).filteredOn(refund -> refund.amountWon() == 1_000)
                    .singleElement()
                    .extracting(RefundDtos.AdminRefund::dueOn)
                    .isNull();
        }

        @Test
        @DisplayName("거절된 환급은 자동으로 다시 요청하지 않고, 관리자가 다시 시도하면 한 번 환급한다")
        void retry_rejected_refundsOnce() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = rejected(opened);
            clock.advance(Duration.ofDays(1));
            runner.runDue();
            long automatic = provider.calls("refund");

            // When
            operations.retry(id);

            // Then
            assertThat(automatic).isEqualTo(1);
            payments.awaitRefunds(opened, "SUCCEEDED module 4000");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
            assertThatThrownBy(() -> operations.retry(id)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                    "refund-retry-status"));
        }

        @Test
        @DisplayName("실패한 뒤 업체의 관리 화면에서 같은 금액을 환급했으면 다시 시도해도 두 번 환급하지 않는다")
        void retry_refundedAtProviderMeanwhile_doesNotRefundTwice() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = rejected(opened);
            provider.refundAtProvider(opened.reference(), 4_000);

            // When
            operations.retry(id);

            // Then
            payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED provider-side 4000");
            assertThat(failure(id)).isEqualTo("FAILED REFUNDED_AT_PROVIDER");
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }

        @Test
        @DisplayName("거절로 답한 환급을 업체가 처리한 것이 조회로 먼저 기록되었어도, 다시 시도할 때 업체에 두 번 요청하지 않는다")
        void retry_foundByRecheckFirst_doesNotRefundTwice() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = rejected(opened);
            provider.refundAtProvider(opened.reference(), 4_000);
            clock.advance(Duration.ofMinutes(1));
            paymentOperations.recheck(opened.order()
                    .id());
            payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED provider-side 4000");

            // When & Then
            assertThat(operations.get(id)).satisfies(refund -> {
                assertThat(refund.failureCategory()).isEqualTo("REFUNDED_AT_PROVIDER");
                assertThat(refund.failureText()).contains("다시 시도할 수 없습니다");
                assertThat(refund.retryable()).isFalse();
            });
            assertThatThrownBy(() -> operations.retry(id)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                    "refund-not-retryable"));
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }
    }

    @Nested
    @DisplayName("환급하지 않기로 함")
    class Dismissing {

        private long failed(PaymentTestSupport.Opened opened, RefundReason reason, long amountWon) {
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            long id = refunds.refund(RefundRequest.forOrder(opened.order()
                    .id())
                    .amountWon(amountWon)
                    .reason(reason, "설명")
                    .build())
                    .id();
            payments.awaitRefunds(opened, "FAILED module " + amountWon);
            return id;
        }

        private int refundFailed() {
            return store.pending(clock.instant())
                    .refundFailed();
        }

        @Test
        @DisplayName("합의한 환급을 이유와 함께 끝내면 알림에서 사라지고 다시 시도하거나 직접 환급으로 기록할 수 없으며, 새 환급은 요청할 수 있다")
        void dismiss_agreement_endsFailedRefund() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = failed(opened, RefundReason.AGREEMENT, 4_000);
            AdminBrowser manager = admins.loginWith("commerce-refunds:VIEW", "commerce-refunds:UPDATE")
                    .reauthenticate();
            String path = REFUNDS + "/" + id + "/dismissal";
            boolean shown = operations.get(id)
                    .dismissible();
            int waiting = refundFailed();

            // When
            List<String> refused = Stream.of(" ", "010-1234-5678로 연락함", "buyer@example.com과 합의함")
                    .map(reason -> CommerceFixtures.result(manager, manager.postJson(path, "{\"reason\":\"" + reason
                            + "\"}")))
                    .toList();
            MockHttpServletResponse dismissed = manager.postJson(path, "{\"reason\":\"합의가 취소됨\"}");
            String again = CommerceFixtures.result(manager, manager.postJson(path, "{\"reason\":\"다시\"}"));

            // Then
            assertThat(shown).isTrue();
            assertThat(waiting).isEqualTo(1);
            assertThat(refused).allSatisfy(result -> assertThat(result).startsWith("400"));
            assertThat(dismissed.getStatus()).isEqualTo(200);
            assertThat(manager.json(dismissed)
                    .toString()).contains("\"failureCategory\":\"DISMISSED\"", "\"dismissedReason\":\"합의가 취소됨\"",
                            "\"dismissible\":false", "\"retryable\":false", "\"manuallyReplaceable\":false");
            assertThat(again).isEqualTo("409 conflict");
            PaymentTestSupport.assertCode(catchThrowable(() -> operations.dismiss(id, "다시")),
                    "refund-dismiss-nothing");
            assertThat(refundFailed()).isZero();
            PaymentTestSupport.assertCode(catchThrowable(() -> operations.retry(id)), "refund-not-retryable");
            PaymentTestSupport.assertCode(catchThrowable(() -> operations.recordManualReplacement(id, 4_000, KstTime
                    .today(clock), "계좌 이체", null)), "manual-not-failed");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'commerce.refund.dismiss'")
                    .query(String.class)
                    .single()).contains("합의가 취소됨", "4000");
            refunds.refund(request(opened, 4_000));
            payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED module 4000");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }

        @ParameterizedTest
        @EnumSource(value = RefundReason.class, names = {"MISMATCH", "SUPPLY_IMPOSSIBLE", "MINOR_CANCEL"})
        @DisplayName("법에 따라 돌려주어야 하는 환급은 끝낼 수 없고, 이유를 합의로 하여 이어서 환급해도 끝낼 수 없다")
        void dismiss_mandatory_isRefused(RefundReason reason) {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = failed(opened, reason, 4_000);

            // When & Then
            assertThat(operations.get(id)
                    .dismissible()).isFalse();
            PaymentTestSupport.assertCode(catchThrowable(() -> operations.dismiss(id, "환급하지 않음")),
                    "refund-dismiss-mandatory");
            assertThat(failure(id)).isEqualTo("FAILED REJECTED");
            if (reason == RefundReason.SUPPLY_IMPOSSIBLE) {
                provider.nextRefund(order -> {
                    throw FakePaymentProvider.rejected();
                });
                long continued = refunds.refund(request(opened, 4_000))
                        .id();
                payments.awaitRefunds(opened, "FAILED module 4000", "FAILED module 4000");
                PaymentTestSupport.assertCode(catchThrowable(() -> operations.dismiss(continued, "환급하지 않음")),
                        "refund-dismiss-mandatory");
            }
        }

        @Test
        @DisplayName("업체의 응답을 받지 못한 환급은 끝낼 수 없고, 끝내는 요청과 다시 시도가 겹치면 하나만 처리한다")
        void dismiss_unknownOrConcurrentRetry_isRefused() {
            // Given
            PaymentTestSupport.Opened unknown = payments.paid(AMOUNT);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.lost();
            });
            long lost = refunds.refund(request(unknown, 4_000))
                    .id();
            payments.awaitRefunds(unknown, "UNKNOWN module 4000");
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long id = failed(opened, RefundReason.AGREEMENT, 4_000);
            long before = provider.calls("refund");

            // When
            List<Object> outcomes = CommerceFixtures.race(payments.transaction(), () -> dismissed(id), List.of(() -> {
                operations.retry(id);
                return "다시 시도함";
            }, () -> dismissed(id)));

            // Then
            PaymentTestSupport.assertCode(catchThrowable(() -> operations.dismiss(lost, "환급하지 않음")),
                    "refund-in-progress");
            PaymentTestSupport.assertCode(outcomes.get(0), "refund-not-retryable");
            PaymentTestSupport.assertCode(outcomes.get(1), "refund-dismiss-nothing");
            assertThat(provider.calls("refund")).isEqualTo(before);
        }

        private Object dismissed(long id) {
            operations.dismiss(id, "합의가 취소됨");
            return "끝냄";
        }

        @Test
        @DisplayName("이어서 한 환급도 실패한 뒤 처음 환급을 다시 시도해 끝나면, 이어서 한 환급은 남은 금액이 없어 두 번 환급하지 않는다")
        void retry_firstOfTwoFailed_settlesBoth() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            long first = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 4_000);
            clock.advance(Duration.ofMinutes(1));
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            long second = refunds.refund(request(opened, 4_000))
                    .id();
            payments.awaitRefunds(opened, "FAILED module 4000", "FAILED module 4000");
            clock.advance(Duration.ofMinutes(1));

            // When
            operations.retry(first);
            payments.awaitRefunds(opened, "SUCCEEDED module 4000", "FAILED module 4000");

            // Then
            PaymentTestSupport.assertCode(catchThrowable(() -> operations.retry(second)), "refund-not-retryable");
            assertThat(refundFailed()).isZero();
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_000);
        }
    }

    @Nested
    @DisplayName("관리자의 요청")
    class ByAdministrator {

        private String body(PaymentTestSupport.Opened opened) {
            return "{\"orderId\":" + opened.order()
                    .id() + ",\"amountWon\":1000,\"reason\":\"AGREEMENT\",\"reasonText\":\"합의\"";
        }

        private String manualBody(PaymentTestSupport.Opened opened) {
            return body(opened) + ",\"refundedOn\":\"" + KstTime.today(clock) + "\",\"method\":\"계좌 이체\"}";
        }

        @Test
        @DisplayName("환급, 수동 기록, 다시 시도, 지연배상금 지급의 기록, 결제 취소는 권한이나 재인증이 없으면 거부하고 업체를 호출하지 않는다")
        void refundActions_withoutPermissionOrReauth_areRefused() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            Map<String, String> requests = Map.of(REFUNDS, body(opened) + "}", REFUNDS + "/manual", manualBody(opened),
                    REFUNDS + "/1/retry", "{}", REFUNDS + "/1/manual-replacement",
                    "{\"amountWon\":1000,\"refundedOn\":\"2026-01-01\",\"method\":\"계좌 이체\"}", REFUNDS + "/1/dismissal",
                    "{\"reason\":\"합의가 취소됨\"}", REFUNDS
                            + "/1/delay-interest-payment",
                    "{\"paidOn\":\"2026-01-01\",\"method\":\"계좌 이체\"}",
                    CommerceFixtures.ADMIN_ORDERS + "/" + opened.order()
                            .id() + "/cancel-payment",
                    "{\"reason\":\"처리할 수 없음\"}");
            AdminBrowser viewer = admins.loginWith("commerce-refunds:VIEW", "commerce-orders:VIEW",
                    "commerce-orders:UPDATE");
            AdminBrowser manager = admins.loginWith("commerce-refunds:VIEW", "commerce-refunds:UPDATE");
            clock.advance(Duration.ofMinutes(6));

            // When & Then
            requests.forEach((path, body) -> {
                assertThat(CommerceFixtures.result(viewer, viewer.postJson(path, body))).as("권한이 없는 요청 %s", path)
                        .isEqualTo("403 forbidden");
                assertThat(CommerceFixtures.result(manager, manager.postJson(path, body))).as("재인증하지 않은 요청 %s", path)
                        .isEqualTo("403 reauth-required");
            });
            assertThat(payments.refunds(opened)).isEmpty();
            assertThat(provider.calls("refund")).isZero();
        }

        private String interestPayment(String paidOn, String method) {
            return "{\"paidOn\":\"" + paidOn + "\",\"method\":\"" + method + "\"}";
        }

        @Test
        @DisplayName("끝난 환급의 지연배상금을 지급한 사실은 한 번만 기록하고, 잘못된 날짜와 계좌번호를 거부하며, 누적 환급액은 그대로다")
        void recordDelayInterestPayment_completedLate_isRecordedOnce() {
            // Given
            clock.set(MutableClock.INITIAL);
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(9)));
            long id = refunds.refund(unavailable(opened))
                    .id();
            payments.awaitRefunds(opened, "SUCCEEDED module 10000");
            AdminBrowser manager = admins.loginWith("commerce-refunds:VIEW", "commerce-refunds:UPDATE")
                    .reauthenticate();
            String path = REFUNDS + "/" + id + "/delay-interest-payment";

            // When
            List<String> refused = Stream.of(interestPayment("2026-01-11", "계좌 이체"), interestPayment("2025-12-31",
                    "계좌 이체"), interestPayment("2026-01-10", "국민 123-456-789012"))
                    .map(body -> CommerceFixtures.result(manager, manager.postJson(path, body)))
                    .toList();
            MockHttpServletResponse recorded = manager.postJson(path, interestPayment("2026-01-10", "계좌 이체"));
            String again = CommerceFixtures.result(manager, manager.postJson(path, interestPayment("2026-01-10",
                    "현금")));

            // Then
            assertThat(refused).allSatisfy(result -> assertThat(result).startsWith("400"));
            assertThat(recorded.getStatus()).isEqualTo(200);
            assertThat(manager.json(recorded)
                    .toString()).contains("\"delayInterestWon\":21", "\"delayInterestPaidOn\":\"2026-01-10\"",
                            "\"delayInterestMethod\":\"계좌 이체\"");
            assertThat(again).isEqualTo("409 delay-interest-recorded");
            assertThat(CommerceFixtures.audits()).contains("commerce.refund.delay-interest-paid");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT refunded_amount FROM kasl.commerce_payment WHERE order_id = :id")
                    .param("id", opened.order()
                            .id())
                    .query(Long.class)
                    .single()).isEqualTo(AMOUNT);
        }

        @Test
        @DisplayName("지연배상금이 없거나 끝나지 않은 환급에는 지급한 사실을 기록할 수 없고, 직접 환급에 입력한 지연배상금은 같은 날 지급한 것으로 기록한다")
        void recordDelayInterestPayment_nothingOwed_isRefused() {
            // Given
            clock.set(MutableClock.INITIAL);
            PaymentTestSupport.Opened inTime = payments.paid(AMOUNT);
            PaymentTestSupport.Opened late = payments.paid(AMOUNT);
            PaymentTestSupport.Opened direct = payments.paid(AMOUNT);
            long none = refunds.refund(unavailable(inTime))
                    .id();
            payments.awaitRefunds(inTime, "SUCCEEDED module 10000");
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(9)));
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            long failed = refunds.refund(unavailable(late))
                    .id();
            payments.awaitRefunds(late, "FAILED module 10000");
            LocalDate today = KstTime.today(clock);
            String longMethod = "구매자가 요청한 계좌로 이체함. ".repeat(4)
                    .strip();

            // When
            Throwable withAccount = catchThrowable(() -> refunds.recordManual(together(direct, "110-123-456789로 이체")));
            RefundDtos.AdminRefund together = operations.get(refunds.recordManual(together(direct, longMethod))
                    .id());

            // Then
            for (long id : List.of(none, failed)) {
                assertThatThrownBy(() -> operations.recordDelayInterestPayment(id, today, "계좌 이체")).satisfies(
                        thrown -> PaymentTestSupport.assertCode(thrown, "delay-interest-none"));
            }
            assertThat(List.of(Objects.requireNonNull(together.delayInterestWon()), Objects.requireNonNull(together
                    .delayInterestPaidOn()), Objects.requireNonNull(together.delayInterestMethod()))).containsExactly(
                            30L, today, longMethod);
            assertThat(withAccount).isInstanceOf(InvalidInputException.class);
        }

        private ManualRefund together(PaymentTestSupport.Opened opened, String method) {
            return ManualRefund.forOrder(opened.order()
                    .id())
                    .amountWon(AMOUNT)
                    .refundedOn(KstTime.today(clock))
                    .method(method)
                    .reason(RefundReason.SUPPLY_IMPOSSIBLE, "재고 없음")
                    .delayInterestWon(30L)
                    .build();
        }

        @Test
        @DisplayName("권한이 있는 관리자가 재인증하면 환급하고, 업체를 거치지 않은 환급도 결제한 금액 안에서 기록한다")
        void refundAndManual_reauthenticated_areRecorded() {
            // Given
            PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
            AdminBrowser manager = admins.loginWith("commerce-refunds:VIEW", "commerce-refunds:UPDATE")
                    .reauthenticate();

            // When
            int created = manager.postJson(REFUNDS, body(opened) + "}")
                    .getStatus();
            payments.awaitRefunds(opened, "SUCCEEDED module 1000");
            int recorded = manager.postJson(REFUNDS + "/manual", manualBody(opened))
                    .getStatus();

            // Then
            assertThat(List.of(created, recorded)).containsOnly(201);
            payments.awaitRefunds(opened, "SUCCEEDED module 1000", "SUCCEEDED manual 1000");
            assertThat(manager.json(manager.get(REFUNDS))
                    .get("items")
                    .size()).isEqualTo(2);
            assertThat(CommerceFixtures.audits()).contains("commerce.refund.request", "commerce.refund.manual",
                    "commerce.refund.complete");
        }
    }
}
