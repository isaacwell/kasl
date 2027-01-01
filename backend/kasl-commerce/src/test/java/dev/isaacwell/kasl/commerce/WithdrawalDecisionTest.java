package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.alerts;
import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.request;
import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.single;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.commerce.internal.WithdrawalAdminController;
import tools.jackson.databind.JsonNode;
import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 청약철회의 수락과 거절: 수락과 환급의 요청은 함께 커밋되고, 환급이 실패해도 수락은 유지된다. */
@WithdrawalIntegrationTest
class WithdrawalDecisionTest {

    private static final long AMOUNT = 10_000;

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private PaymentTestSupport.RefundRecorder refunded;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private OrderCompletion completion;

    @Autowired
    private RefundOperations refunds;

    @Autowired
    private CorrectionOperations corrections;

    @Autowired
    private Refunds directRefunds;

    @Autowired
    private PaymentOperations payments;

    @Autowired
    private RefundRunner runner;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        shop.reset();
    }

    private PaymentTestSupport.Opened paid() {
        return shop.payments()
                .paid(AMOUNT);
    }

    private WithdrawalView requested(OrderView order, WithdrawalGround ground) {
        return withdrawals.request(request(order, ground));
    }

    private static String state(WithdrawalView withdrawal) {
        return single("SELECT status || CASE WHEN closed_at IS NULL THEN ' open' ELSE ' closed' END"
                + " FROM kasl.commerce_withdrawal WHERE id = :id", withdrawal.id());
    }

    private static void refuses(String code, Runnable work) {
        assertThatThrownBy(work::run).satisfies(thrown -> PaymentTestSupport.assertCode(thrown, code));
    }

    /** 구매자에게 보낸 메일의 제목. */
    private List<String> subjects() {
        return shop.mailsToBuyer()
                .stream()
                .map(MailMessage::subject)
                .toList();
    }

    @Nested
    @DisplayName("수락과 환급")
    class Accepting {

        @Test
        @DisplayName("주문 전체의 청약철회를 수락하면 사이트의 처리를 한 번 호출하고, 환급이 끝나면 청약철회도 끝나며 주문은 취소된 상태다")
        void accept_whole_refundsAndCancelsOrder() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);

            // When
            WithdrawalView accepted = withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 10000");

            // Then
            assertThat(accepted.status()).isEqualTo(WithdrawalStatus.ACCEPTED);
            assertThat(shop.recorder()
                    .calls()).containsExactly("requested", "accepted");
            assertThat(refunded.amounts()).containsExactly(AMOUNT);
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
            assertThat(shop.status(opened.order())).isEqualTo(OrderStatus.CANCELLED);
            assertThat(provider.calls("refund")).isEqualTo(1);
            assertThat(single("SELECT reason_kind || ' ' || due_on FROM kasl.commerce_refund WHERE order_id = :id",
                    opened
                            .order()
                            .id()))
                    .isEqualTo("WITHDRAWAL 2026-01-05");
            assertThat(subjects()).filteredOn(subject -> subject.contains("환급"))
                    .hasSize(1);
            assertThat(shop.mailsToBuyer()
                    .getLast()
                    .text()).contains("10,000원")
                    .doesNotContain("지연배상금");
            refuses("withdrawal-decided", () -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(0)));
        }

        @Test
        @DisplayName("0원 주문은 환급 없이 수락과 함께 끝난다")
        void accept_freeOrder_closesWithoutRefund() {
            // Given
            OrderView order = shop.payments()
                    .place(0);
            completion.completeFree(order.id(), List.of());
            WithdrawalView withdrawal = requested(order, WithdrawalGround.CHANGE_OF_MIND);

            // When
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(0));

            // Then
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
            assertThat(shop.status(order)).isEqualTo(OrderStatus.CANCELLED);
            assertThat(CommerceFixtures.count("commerce_refund", order.id())).isZero();
        }

        @Test
        @DisplayName("공급이 끝난 주문도 청약철회를 접수하고 수락하면 취소된 상태가 된다")
        void accept_completedOrder_isCancelled() {
            // Given
            PaymentTestSupport.Opened opened = shop.paidGoods(AMOUNT);
            shop.supply(opened.order());
            OrderStatus before = shop.status(opened.order());
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);

            // When
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 10000");

            // Then
            assertThat(List.of(before, shop.status(opened.order()))).containsExactly(OrderStatus.COMPLETED,
                    OrderStatus.CANCELLED);
            assertThat(shop.mailsToBuyer()).anySatisfy(mail -> assertThat(mail.text()).contains("판매자가 수락했습니다",
                    "비용은 구매자가 부담합니다"));
        }

        @Test
        @DisplayName("사이트의 트랜잭션에서 수락한 뒤 예외가 발생하면 수락과 환급이 남지 않고, 정상으로 커밋하면 업체에 한 번 요청한다")
        void accept_insideSiteTransaction_followsItsOutcome() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            WithdrawalAcceptance whole = WithdrawalAcceptance.whole(AMOUNT);

            // When
            assertThatThrownBy(() -> shop.payments()
                    .transaction()
                    .executeWithoutResult(status -> {
                        withdrawals.accept(withdrawal.id(), whole);
                        throw new IllegalStateException("사이트의 처리 실패");
                    })).isInstanceOf(IllegalStateException.class);
            String afterRollback = state(withdrawal) + " " + shop.payments()
                    .refunds(opened) + " " + provider.calls("refund");
            Long duringCommit = shop.payments()
                    .transaction()
                    .execute(status -> {
                        withdrawals.accept(withdrawal.id(), whole);
                        return provider.calls("refund");
                    });
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 10000");

            // Then
            assertThat(afterRollback).isEqualTo("REQUESTED open [] 0");
            assertThat(duringCommit).isZero();
            assertThat(provider.calls("refund")).isEqualTo(1);
        }

        @Test
        @DisplayName("사이트의 처리가 실패하면 수락과 환급을 되돌리고 다시 수락할 수 있다")
        void accept_handlerFails_isRolledBack() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            shop.recorder()
                    .failNext(1);

            // When
            assertThatThrownBy(() -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT)))
                    .isInstanceOf(IllegalStateException.class);

            // Then
            assertThat(state(withdrawal)).isEqualTo("REQUESTED open");
            assertThat(shop.payments()
                    .refunds(opened)).isEmpty();
            assertThat(shop.status(opened.order())).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("주문 전체를 철회하면서 적게 환급하려면 근거가 있어야 하고, 남은 금액보다 많이 환급할 수 없다")
        void accept_shortfall_requiresBasis() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            WithdrawalAcceptance less = WithdrawalAcceptance.whole(7_000);

            // When
            refuses("withdrawal-shortfall-basis", () -> withdrawals.accept(withdrawal.id(), less));
            refuses("withdrawal-refund-over",
                    () -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT
                            + 1)));
            withdrawals.accept(withdrawal.id(), less.withShortfall(RefundShortfallBasis.PARTIAL_USE, "3일을 이용함"));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 7000");

            // Then
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
            assertThat(shop.status(opened.order())).isEqualTo(OrderStatus.CANCELLED);
            assertThat(shop.mailsToBuyer()).anySatisfy(mail -> assertThat(mail.text()).contains("제18조 제8항",
                    "3일을 이용함"));
        }
    }

    @Nested
    @DisplayName("환급의 실패와 지연")
    class RefundProblems {

        @Test
        @DisplayName("업체가 환급을 거절해도 수락은 유지되고 기한이 지나면 알림이 계속되며, 다시 환급하면 끝난다")
        void accept_providerRejects_staysAcceptedAndAlerts() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });

            // When
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000");
            String afterRejection = state(withdrawal);
            clock.advance(Duration.ofDays(6));
            String alerts = alerts(admins.loginAsSuperAdmin());
            refunds.retry(Long.parseLong(single("SELECT id::text FROM kasl.commerce_refund WHERE order_id = :id", opened
                    .order()
                    .id())));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 10000");

            // Then
            assertThat(afterRejection).isEqualTo("ACCEPTED open");
            assertThat(alerts).contains("commerce-withdrawal-due", "기한이 지난 청약철회");
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
        }

        @Test
        @DisplayName("업체가 거절한 환급을 직접 환급한 것으로 기록하면 청약철회의 이유와 기한, 지연배상금을 이어받아 끝나고 구매자에게 알린다")
        void accept_rejectedThenRefundedDirectly_closesWithdrawal() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000");
            clock.advance(Duration.ofDays(14));
            long failed = Long.parseLong(single("SELECT id::text FROM kasl.commerce_refund WHERE order_id = :id", opened
                    .order()
                    .id()));

            // When
            RefundDtos.AdminRefund direct = refunds.get(refunds.recordManualReplacement(failed, AMOUNT, KstTime.today(
                    clock), "계좌 이체", null));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED manual 10000");

            // Then
            assertThat(List.of(direct.reason(), Objects.requireNonNull(direct.withdrawalId()), Objects.requireNonNull(
                    direct.delayInterestWon()))).containsExactly(RefundReason.WITHDRAWAL, withdrawal.id(), 42L);
            assertThat(direct.dueOn()).isNotNull()
                    .isEqualTo(refunds.get(failed)
                            .dueOn());
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
            assertThat(provider.refundedWon(opened.reference())).isZero();
            assertThat(shop.mailsToBuyer()).filteredOn(mail -> mail.subject()
                    .contains("판매자가 대금을 환급했습니다"))
                    .hasSize(1);
        }

        @Test
        @DisplayName("업체가 거절한 환급을 업체의 관리 화면에서 대신하면 발견한 환급이 청약철회의 기한과 지연배상금을 이어받는다")
        void accept_rejectedThenRefundedAtProvider_inheritsDeadline() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000");
            clock.advance(Duration.ofDays(14));

            // When
            provider.refundAtProvider(opened.reference(), AMOUNT);
            payments.recheck(opened.order()
                    .id());
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED provider-side 10000");

            // Then
            assertThat(refunds.ofOrder(opened.order()
                    .id())).filteredOn(refund -> refund.origin()
                            .equals("provider-side"))
                    .singleElement()
                    .satisfies(refund -> assertThat(List.of(Objects.requireNonNull(refund.withdrawalId()), Objects
                            .requireNonNull(refund.delayInterestWon()))).containsExactly(withdrawal.id(), 42L));
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
        }

        private long rejectedRefund(PaymentTestSupport.Opened opened) {
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000");
            clock.advance(Duration.ofDays(14));
            return refunds.ofOrder(opened.order()
                    .id())
                    .getFirst()
                    .id();
        }

        private ManualRefund manual(PaymentTestSupport.Opened opened, long amountWon) {
            return ManualRefund.forOrder(opened.order()
                    .id())
                    .amountWon(amountWon)
                    .refundedOn(KstTime.today(clock))
                    .method("계좌 이체")
                    .reason(RefundReason.OTHER, "직접 환급")
                    .build();
        }

        @Test
        @DisplayName("청약철회의 실패한 환급이 남아 있으면 다른 금액의 직접 환급은 기록하지 않고, 같은 금액이면 청약철회와 기한을 이어받는다")
        void accept_rejectedThenManualOfOtherAmount_isRefused() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            long failed = rejectedRefund(opened);

            // When
            Throwable part = catchThrowable(() -> directRefunds.recordManual(manual(opened, 4_000)));
            RefundDtos.AdminRefund whole = refunds.get(directRefunds.recordManual(manual(opened, AMOUNT))
                    .id());
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED manual 10000");

            // Then
            PaymentTestSupport.assertCode(part, "manual-failed-remains");
            assertThat(List.of(Objects.requireNonNull(whole.withdrawalId()), Objects.requireNonNull(whole.dueOn()),
                    Objects.requireNonNull(whole.delayInterestWon()))).containsExactly(Objects.requireNonNull(
                            refunds
                                    .get(failed)
                                    .withdrawalId()),
                            Objects.requireNonNull(refunds.get(failed)
                                    .dueOn()),
                            42L);
        }

        @Test
        @DisplayName("업체의 관리 화면에서 일부를 환급하면 나머지 금액만 직접 환급한 것으로 기록하고, 나누어 환급한 금액마다 기한을 이어받는다")
        void accept_rejectedThenPartlyRefundedAtProvider_keepsDeadlineOfRest() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            long failed = rejectedRefund(opened);
            provider.refundAtProvider(opened.reference(), 3_000);
            payments.recheck(opened.order()
                    .id());
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED provider-side 3000");

            // When
            RefundDtos.AdminRefund rest = refunds.get(failed);
            Throwable whole = catchThrowable(() -> refunds.recordManualReplacement(failed, AMOUNT, KstTime.today(clock),
                    "계좌 이체", null));
            refunds.recordManualReplacement(failed, 7_000, KstTime.today(clock), "계좌 이체", null);
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED provider-side 3000",
                            "SUCCEEDED manual 7000");

            // Then
            assertThat(rest.manualAmountWon()).isEqualTo(7_000L);
            PaymentTestSupport.assertCode(whole, "manual-amount-differs");
            assertThat(refunds.ofOrder(opened.order()
                    .id())).hasSize(3)
                    .allSatisfy(refund -> assertThat(refund.dueOn()).isEqualTo(rest.dueOn()))
                    .extracting(RefundDtos.AdminRefund::delayInterestWon)
                    .contains(13L, 29L);
            assertThat(single("SELECT (closed_at IS NOT NULL)::text FROM kasl.commerce_withdrawal WHERE order_id = :id",
                    opened.order()
                            .id()))
                    .isEqualTo("true");
        }

        @Test
        @DisplayName("실패한 청약철회의 환급을 새 환급으로 이어서 하면 청약철회와 기한을 이어받고, 실패한 환급은 다시 시도할 수 없다")
        void accept_rejectedThenRefundedAgain_inheritsDeadline() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            long failed = rejectedRefund(opened);

            // When
            directRefunds.refund(RefundRequest.forOrder(opened.order()
                    .id())
                    .amountWon(4_000)
                    .reason(RefundReason.OTHER, "나누어 환급")
                    .build());
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED module 4000");

            // Then
            RefundDtos.AdminRefund before = refunds.get(failed);
            assertThat(before.manualAmountWon()).isEqualTo(6_000L);
            assertThat(before.retryable()).isFalse();
            assertThat(refunds.ofOrder(opened.order()
                    .id())).extracting(RefundDtos.AdminRefund::dueOn)
                    .containsOnly(before.dueOn());
            PaymentTestSupport.assertCode(catchThrowable(() -> refunds.retry(failed)), "refund-exceeds");
        }

        @Test
        @DisplayName("업체의 응답이 유실되면 환급의 결과를 확인할 때까지 수락한 상태로 기다린다")
        void accept_responseLost_closesAfterInquiry() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            provider.nextRefund(order -> {
                provider.doRefund(order);
                throw FakePaymentProvider.lost();
            });

            // When
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "UNKNOWN module 10000");
            String waiting = state(withdrawal);
            clock.advance(Duration.ofMinutes(10));
            runner.runDue();
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 10000");

            // Then
            assertThat(waiting).isEqualTo("ACCEPTED open");
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
        }

        @Test
        @DisplayName("기한이 지난 뒤에 수락하면 지연배상금을 환급에 기록한다")
        void accept_afterDeadline_recordsDelayInterest() {
            // Given
            PaymentTestSupport.Opened opened = paid();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            clock.advance(Duration.ofDays(14));

            // When
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 10000");

            // Then: 10,000원 × 15% × 10일 ÷ 365일 = 41.09…원
            assertThat(
                    single("SELECT delay_interest::text FROM kasl.commerce_refund WHERE order_id = :id", opened.order()
                            .id()))
                    .isEqualTo("42");
            assertThat(shop.mailsToBuyer()
                    .getLast()
                    .text()).contains("지연배상금", "42원", "위의 환급 금액과 별도로 판매자가 지급합니다");
        }

        @Test
        @DisplayName("발송한 물건은 돌려받은 날을 입력해야 환급 기한이 정해지고, 지난 기한은 알림에 표시된다")
        void recordReturned_shippedGoods_setsDeadline() {
            // Given
            PaymentTestSupport.Opened opened = shop.paidGoods(AMOUNT);
            shop.supply(opened.order());
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String path = "/api/admin/commerce/withdrawals/" + withdrawal.id() + "/returned";

            // When
            int future = admin.postJson(path, "{\"returnedOn\":\"" + KstTime.today(clock)
                    .plusDays(1) + "\"}")
                    .getStatus();
            int returned = admin.postJson(path, "{\"returnedOn\":\"" + KstTime.today(clock) + "\"}")
                    .getStatus();

            // Then
            assertThat(withdrawal.refundDueOn()).isEmpty();
            assertThat(List.of(future, returned)).containsExactly(400, 200);
            assertThat(withdrawals.findOpen(opened.order()
                    .id())).singleElement()
                    .satisfies(open -> assertThat(open.refundDueOn()).contains(LocalDate.of(2026, 1, 5)));
        }
    }

    @Nested
    @DisplayName("수락한 뒤에 입력한 돌려받은 날")
    class ReturnedAfterAcceptance {

        private int returned(WithdrawalView withdrawal, LocalDate on) {
            return admins.loginAsSuperAdmin()
                    .postJson(WithdrawalAdminController.BASE + "/" + withdrawal.id() + "/returned",
                            "{\"returnedOn\":\"" + on + "\"}")
                    .getStatus();
        }

        private static String terms(PaymentTestSupport.Opened opened) {
            return single("SELECT coalesce(due_on::text, '-') || ' ' || coalesce(delay_interest::text, '-')"
                    + " FROM kasl.commerce_refund WHERE order_id = :id",
                    opened.order()
                            .id());
        }

        @Test
        @DisplayName("끝나지 않은 환급은 기한과 지연배상금을 다시 계산하고, 날짜를 수정하면 그 날짜를 기준으로 다시 계산한다")
        void recordReturned_unfinishedRefund_isRecalculated() {
            // Given
            PaymentTestSupport.Opened opened = shop.paidGoods(AMOUNT);
            shop.supply(opened.order());
            LocalDate supplied = KstTime.today(clock);
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000");
            String accepted = terms(opened);
            clock.advance(Duration.ofDays(14));

            // When
            int first = returned(withdrawal, supplied);
            String late = terms(opened);
            int second = returned(withdrawal, KstTime.today(clock));
            String corrected = terms(opened);

            // Then: 10,000원 × 15% × 10일 ÷ 365일 = 41.09…원
            assertThat(List.of(first, second)).containsExactly(200, 200);
            assertThat(accepted).isEqualTo("- -");
            assertThat(late).isEqualTo("2026-01-05 42");
            assertThat(corrected).startsWith("2026-01-")
                    .endsWith(" -")
                    .isNotEqualTo("2026-01-05 -");
        }

        @Test
        @DisplayName("이미 끝난 환급의 기한과 지연배상금은 변경하지 않는다")
        void recordReturned_finishedRefund_isKept() {
            // Given: 환급은 끝났고 청약철회에는 아직 반영하지 않은 상태
            PaymentTestSupport.Opened opened = shop.paidGoods(AMOUNT);
            shop.supply(opened.order());
            LocalDate supplied = KstTime.today(clock);
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 10000");
            CommerceFixtures.superuser()
                    .sql("UPDATE kasl.commerce_withdrawal SET closed_at = NULL WHERE id = :id")
                    .param("id", withdrawal.id())
                    .update();
            clock.advance(Duration.ofDays(14));

            // When
            int status = returned(withdrawal, supplied);

            // Then
            assertThat(status).isEqualTo(200);
            assertThat(terms(opened)).isEqualTo("- -");
        }
    }

    @Nested
    @DisplayName("표시·계약과 다르다는 신청의 처리")
    class NotAsAgreed {

        private PaymentTestSupport.Opened supplied() {
            shop.enterSeller();
            PaymentTestSupport.Opened opened = shop.paidGoods(AMOUNT);
            shop.supply(opened.order());
            shop.sendMails();
            return opened;
        }

        @Test
        @DisplayName("신청한 이유대로 수락하면 판매자가 반환 비용을 부담한다고 알리고, 그 비용을 환급액에서 제외할 수 없다")
        void accept_notAsAgreed_sellerBearsReturnCost() {
            // Given
            PaymentTestSupport.Opened opened = supplied();
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.NOT_AS_AGREED);

            // When
            refuses("withdrawal-return-cost",
                    () -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(7_000)
                            .withShortfall(RefundShortfallBasis.RETURN_COST_AGREED, null)));
            WithdrawalView accepted = withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));

            // Then
            assertThat(accepted.acceptedGround()).contains(WithdrawalGround.NOT_AS_AGREED);
            assertThat(shop.mailsToBuyer()).anySatisfy(mail -> assertThat(mail.text()).contains("판매자가 수락했습니다",
                    "비용은 판매자가 부담합니다")
                    .doesNotContain("일반 청약철회"));
            assertThat(single("SELECT reason_kind FROM kasl.commerce_refund WHERE order_id = :id", opened.order()
                    .id())).isEqualTo("MISMATCH");
        }

        @Test
        @DisplayName("일반 청약철회 기간 안이면 다르지 않다는 이유만으로 거절할 수 없고, 일반 청약철회로 수락하면 이유와 비용의 부담을 알린다")
        void accept_asChangeOfMindWithinPeriod_explainsCost() {
            // Given
            WithdrawalView withdrawal = requested(supplied().order(), WithdrawalGround.NOT_AS_AGREED);

            // When
            refuses("withdrawal-ordinary-basis",
                    () -> withdrawals.reject(withdrawal.id(), WithdrawalRejection.of(
                            WithdrawalRejectionBasis.AS_AGREED, "설명과 같음")));
            WithdrawalView accepted = withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT)
                    .asChangeOfMind("상세 설명의 색상과 같음"));

            // Then
            assertThat(accepted.acceptedGround()).contains(WithdrawalGround.CHANGE_OF_MIND);
            assertThat(shop.mailsToBuyer()).anySatisfy(mail -> assertThat(mail.text()).contains(
                    "다르다는 이유로는 청약철회를 받아들이지 않았고", "일반 청약철회로 받아들였습니다", "상세 설명의 색상과 같음",
                    "비용은 구매자가 부담합니다"));
            assertThat(single("SELECT ground || ' ' || accepted_ground || ' ' || accepted_ground_reason"
                    + " FROM kasl.commerce_withdrawal WHERE id = :id", withdrawal.id())).isEqualTo(
                            "NOT_AS_AGREED CHANGE_OF_MIND 상세 설명의 색상과 같음");
        }

        @Test
        @DisplayName("일반 청약철회 기간이 지났으면 일반 청약철회로 수락할 수 없고, 다르지 않다는 이유로 거절할 수 있다")
        void reject_asAgreedAfterPeriod_isRecorded() {
            // Given
            OrderView order = supplied().order();
            clock.advance(Duration.ofDays(20));
            WithdrawalView withdrawal = requested(order, WithdrawalGround.NOT_AS_AGREED);

            // When
            refuses("withdrawal-refused.ordinary-passed", () -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance
                    .whole(AMOUNT)
                    .asChangeOfMind("설명과 같음")));
            WithdrawalView rejected = withdrawals.reject(withdrawal.id(), WithdrawalRejection.of(
                    WithdrawalRejectionBasis.AS_AGREED, "상세 설명의 색상과 같음"));

            // Then
            assertThat(rejected.items()).singleElement()
                    .satisfies(item -> {
                        assertThat(item.rejectedQuantity()).isEqualTo(1);
                        assertThat(item.rejectionBasis()).contains(WithdrawalRejectionBasis.AS_AGREED);
                        assertThat(item.ordinaryRejectionBasis()).contains(WithdrawalRejectionBasis.PERIOD_PASSED);
                        assertThat(item.ordinaryRejectionReason()).isEmpty();
                    });
            assertThat(shop.recorder()
                    .calls()).containsExactly("requested", "rejected");
            assertThat(shop.mailsToBuyer()
                    .getLast()
                    .text()).contains("거절한 근거", "상세 설명의 색상과 같음", "일반 청약철회", "청약철회를 할 수 있는 기간이 지났습니다");
            assertThat(shop.status(order)).isEqualTo(OrderStatus.COMPLETED);
        }

        @Test
        @DisplayName("구매자가 훼손한 상품을 다르다고 신청하면 관리자가 일반 청약철회도 할 수 없는 근거와 이유를 선택해 거절하고 두 이유를 모두 알린다")
        void reject_damagedWithinPeriod_explainsBothReasons() {
            // Given
            WithdrawalView withdrawal = requested(supplied().order(), WithdrawalGround.NOT_AS_AGREED);
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String address = WithdrawalAdminController.BASE + "/" + withdrawal.id();
            JsonNode choice = admin.json(admin.get(address))
                    .get("items")
                    .get(0)
                    .get("ordinaryRejection");
            String request = """
                    {"rejections": [{"lineSeq": 1, "basis": "%s", "reason": "상세 설명의 색상과 같음",
                                     "ordinaryBasis": %s, "ordinaryReason": %s}]}""";

            // When
            int withoutReason = admin.postJson(address + "/reject", request.formatted("AS_AGREED",
                    "\"DAMAGED_BY_BUYER\"", "\" \""))
                    .getStatus();
            int otherBasis = admin.postJson(address + "/reject", request.formatted("DAMAGED_BY_BUYER",
                    "\"DAMAGED_BY_BUYER\"", "\"떨어뜨림\""))
                    .getStatus();
            int undeclared = admin.postJson(address + "/reject", request.formatted("AS_AGREED", "\"USED\"",
                    "\"사용함\""))
                    .getStatus();
            JsonNode rejected = admin.json(admin.postJson(address + "/reject", request.formatted("AS_AGREED",
                    "\"DAMAGED_BY_BUYER\"", "\"떨어뜨린 자국이 있음\"")));

            // Then
            assertThat(choice.get("decided")
                    .isNull()).isTrue();
            assertThat(choice.get("options")
                    .valueStream()
                    .filter(option -> option.get("selectable")
                            .asBoolean())
                    .map(Object::toString)).singleElement()
                    .asString()
                    .contains("DAMAGED_BY_BUYER", "포장 등을 훼손한 경우");
            assertThat(List.of(withoutReason, otherBasis, undeclared)).containsExactly(400, 400, 409);
            assertThat(rejected.get("items")
                    .get(0)
                    .get("item")
                    .get("ordinaryRejectionBasis")
                    .asString()).isEqualTo("DAMAGED_BY_BUYER");
            assertThat(shop.mailsToBuyer()
                    .getLast()
                    .text()).contains("다르지 않습니다", "상세 설명의 색상과 같음", "일반 청약철회", "구매자의 책임으로", "떨어뜨린 자국이 있음");
        }
    }

    @Nested
    @DisplayName("정기 결제의 회차")
    class Subscription {

        private PaymentTestSupport.Opened cycle(int quantity) {
            PaymentTestSupport.Opened opened = shop.pay(OrderRequest
                    .builder(Buyer.member(CommerceFixtures.member("cycle"),
                            WithdrawalTestSupport.BUYER))
                    .line(OrderLine.builder(SalesKind.SERVICE, "이용권", AMOUNT / quantity, quantity)
                            .build()));
            CommerceFixtures.superuser()
                    .sql("""
                            WITH added AS (
                                INSERT INTO kasl.commerce_subscription (first_order_id, status, cycle_unit, cycle_count, amount,
                                    regular_amount, intro_cycles, intro_no_consent, anchor_on, current_cycle_no,
                                    current_period_start, current_period_end, created_at, charge_seed)
                                VALUES (:order, 'ACTIVE', 'MONTH', 1, 10000, 10000, 0, 'END', DATE '2026-01-01', 1,
                                    DATE '2026-01-01', DATE '2026-01-31', now(), repeat('s', 32))
                                RETURNING id)
                            UPDATE kasl.commerce_order SET subscription_id = (SELECT id FROM added), cycle_no = 1 WHERE id = :order
                            """)
                    .param("order", opened.order()
                            .id())
                    .update();
            return opened;
        }

        @Test
        @DisplayName("회차 전체의 청약철회를 수락하면 주문을 잠그기 전에 정기 결제를 잠그고 같은 트랜잭션에서 종료를 요청한다")
        void accept_wholeCycle_endsSubscription() {
            // Given
            WithdrawalView withdrawal = requested(cycle(1).order(), WithdrawalGround.CHANGE_OF_MIND);

            // When
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));

            // Then
            assertThat(shop.link()
                    .calls()).containsExactly("lock", "withdrawn CONFIRMED");
        }

        @Test
        @DisplayName("회차의 실패한 환급을 정정할 때도 정기 결제를 잠그고, 종료를 다시 요청하지 않는다")
        void correct_cycleRefund_locksSubscription() {
            // Given
            PaymentTestSupport.Opened opened = cycle(1);
            WithdrawalView withdrawal = requested(opened.order(), WithdrawalGround.CHANGE_OF_MIND);
            provider.nextRefund(order -> {
                throw FakePaymentProvider.rejected();
            });
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000");
            long failed = Long.parseLong(single("SELECT id::text FROM kasl.commerce_refund WHERE order_id = :id", opened
                    .order()
                    .id()));

            // When
            corrections.correct(failed, new RefundDtos.CorrectionRequest(AMOUNT, 5_000L,
                    RefundCorrectionBasis.PARTIAL_USE, "일부를 사용함", RefundDtos.CorrectionSettlement.REQUEST, null));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 10000", "SUCCEEDED module 5000");

            // Then
            assertThat(shop.link()
                    .calls()).containsExactly("lock", "withdrawn CONFIRMED", "lock");
            assertThat(state(withdrawal)).isEqualTo("ACCEPTED closed");
        }

        @Test
        @DisplayName("회차의 상품을 두 신청에 나누어 모두 수락하면 마지막 수락에서 한 번만 종료를 요청하고, 정기 결제가 아닌 주문은 요청하지 않는다")
        void accept_splitCycle_endsSubscriptionOnce() {
            // Given
            PaymentTestSupport.Opened cycle = cycle(2);
            WithdrawalView first = withdrawals.request(WithdrawalRequest.builder(cycle.order()
                    .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                    .item(1, 1)
                    .build());
            WithdrawalView second = requested(cycle.order(), WithdrawalGround.CHANGE_OF_MIND);
            WithdrawalView ordinary = requested(paid().order(), WithdrawalGround.CHANGE_OF_MIND);

            // When
            withdrawals.accept(ordinary.id(), WithdrawalAcceptance.whole(AMOUNT));
            List<String> ordinaryCalls = shop.link()
                    .calls();
            withdrawals.accept(first.id(), WithdrawalAcceptance.whole(AMOUNT / 2));
            List<String> partCalls = shop.link()
                    .calls();
            shop.payments()
                    .awaitRefunds(cycle, "SUCCEEDED module 5000");
            withdrawals.accept(second.id(), WithdrawalAcceptance.whole(AMOUNT / 2));
            shop.payments()
                    .awaitRefunds(cycle, "SUCCEEDED module 5000", "SUCCEEDED module 5000");

            // Then
            assertThat(ordinaryCalls).isEmpty();
            assertThat(partCalls).containsExactly("lock");
            assertThat(shop.link()
                    .calls()).containsExactly("lock", "lock", "withdrawn CONFIRMED");
            assertThat(shop.status(cycle.order())).isEqualTo(OrderStatus.CANCELLED);
        }
    }
}
