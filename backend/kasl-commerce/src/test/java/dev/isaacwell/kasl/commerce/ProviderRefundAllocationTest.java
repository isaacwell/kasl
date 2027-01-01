package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.single;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionOptions;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionSettlement;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/** 돌려주어야 하는 환급이 여럿 실패한 결제를 업체의 관리 화면에서 환급한 경우: 그 금액을 한 번만, 기한이 빠른 환급부터 제외한다. */
@WithdrawalIntegrationTest
class ProviderRefundAllocationTest {

    private static final long PRICE = 5_000;

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private Refunds refunds;

    @Autowired
    private RefundOperations operations;

    @Autowired
    private CorrectionOperations corrections;

    @Autowired
    private PaymentOperations payments;

    @Autowired
    private RefundStore store;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        shop.reset();
        clock.set(MutableClock.INITIAL);
    }

    /** 5,000원짜리 물건 네 개를 결제한 주문. */
    private PaymentTestSupport.Opened paid() {
        return shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.member("m" + System.nanoTime()), PRICE, 4));
    }

    private void rejectNext() {
        provider.nextRefund(order -> {
            throw FakePaymentProvider.rejected();
        });
    }

    private static long last(PaymentTestSupport.Opened opened) {
        return Long.parseLong(single("SELECT max(id)::text FROM kasl.commerce_refund WHERE payment_id = :id", opened
                .id()));
    }

    private long awaitFailed(PaymentTestSupport.Opened opened) {
        long id = last(opened);
        PaymentTestSupport.await(() -> operations.get(id)
                .status() == RefundStatus.FAILED, () -> String.valueOf(operations.get(id)));
        TrackedPaymentTasks.awaitIdle();
        clock.advance(Duration.ofMinutes(1));
        return id;
    }

    private long failed(PaymentTestSupport.Opened opened, RefundReason reason, long amountWon) {
        rejectNext();
        refunds.refund(RefundRequest.forOrder(opened.order()
                .id())
                .amountWon(amountWon)
                .reason(reason, "설명")
                .build());
        return awaitFailed(opened);
    }

    /** 물건 하나의 청약철회를 수락했지만 환급이 실패한 상태. */
    private long failedWithdrawal(PaymentTestSupport.Opened opened) {
        WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(opened.order()
                .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                .item(1, 1)
                .build());
        rejectNext();
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(PRICE));
        return awaitFailed(opened);
    }

    private void refundAtProvider(PaymentTestSupport.Opened opened, long amountWon) {
        provider.refundAtProvider(opened.reference(), amountWon);
        clock.advance(Duration.ofMinutes(1));
        payments.recheck(opened.order()
                .id());
        // 발견한 환급을 주문에 반영한 뒤에 확인한다. 반영하기 전에 나누면 나뉜 기록은 주기 작업이 반영하는데, 테스트에서는 실행되지 않는다
        TrackedPaymentTasks.awaitIdle();
        clock.advance(Duration.ofMinutes(1));
    }

    /** 실패한 환급마다 남은 금액. */
    private List<Long> owed(long... refundIds) {
        return LongStream.of(refundIds)
                .mapToObj(id -> {
                    Long won = operations.get(id)
                            .manualAmountWon();
                    return won == null ? 0L : won;
                })
                .toList();
    }

    private static String withdrawalState(long refundId) {
        return single(
                "SELECT CASE WHEN w.closed_at IS NULL THEN 'open' ELSE 'closed' END FROM kasl.commerce_withdrawal w"
                        + " JOIN kasl.commerce_refund r ON r.withdrawal_id = w.id WHERE r.id = :id",
                refundId);
    }

    private int refundFailed() {
        return store.pending(clock.instant())
                .refundFailed();
    }

    @Test
    @DisplayName("청약철회와 공급 불가가 함께 실패하면 기한이 빠른 쪽에서만 제외하고, 다른 쪽은 알림에 남으며 청약철회도 끝내지 않는다")
    void reconcile_withdrawalAndUnavailable_deductsEarlierOnly() {
        // Given: 공급 불가는 결제한 날부터, 청약철회는 이틀 뒤부터 기한을 계산한다
        PaymentTestSupport.Opened opened = paid();
        long unavailable = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 5_000);
        clock.advance(Duration.ofDays(4));
        long withdrawn = failedWithdrawal(opened);

        // When
        refundAtProvider(opened, 5_000);

        // Then
        assertThat(operations.get(unavailable)
                .dueOn()).isBefore(operations.get(withdrawn)
                        .dueOn());
        assertThat(owed(unavailable, withdrawn)).containsExactly(0L, 5_000L);
        assertThat(withdrawalState(withdrawn)).isEqualTo("open");
        assertThat(refundFailed()).isEqualTo(1);
    }

    @Test
    @DisplayName("의무가 셋이면 기한이 빠른 환급부터 남은 금액만큼 차례로 제외하고, 나머지만 다음 환급에서 제외한다")
    void reconcile_threeDuties_deductsInOrder() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long mismatch = failed(opened, RefundReason.MISMATCH, 4_000);
        long unavailable = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 3_000);
        clock.advance(Duration.ofDays(4));
        long withdrawn = failedWithdrawal(opened);

        // When
        refundAtProvider(opened, 6_000);
        List<Long> first = owed(unavailable, withdrawn, mismatch);
        refundAtProvider(opened, 3_500);

        // Then
        assertThat(first).containsExactly(0L, 2_000L, 4_000L);
        assertThat(owed(unavailable, withdrawn, mismatch)).containsExactly(0L, 0L, 2_500L);
        PaymentTestSupport.await(() -> withdrawalState(withdrawn).equals("closed"), () -> withdrawalState(withdrawn));
        assertThat(refundFailed()).isEqualTo(1);
    }

    @Test
    @DisplayName("기한이 없는 미성년자의 취소와 계약 내용과 다름은 먼저 발생한 환급부터 제외한다")
    void reconcile_withoutDeadline_deductsOlderFirst() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long minor = failed(opened, RefundReason.MINOR_CANCEL, 4_000);
        long mismatch = failed(opened, RefundReason.MISMATCH, 4_000);

        // When
        refundAtProvider(opened, 4_000);

        // Then
        assertThat(owed(minor, mismatch)).containsExactly(0L, 4_000L);
        assertThat(refundFailed()).isEqualTo(1);
    }

    /** 업체의 관리 화면에서 먼저 환급한 주문에서 물건 하나의 청약철회를 수락한 상태. recorded이면 그 환급을 이미 기록했다. */
    private long acceptedAfterProvider(PaymentTestSupport.Opened opened, long providerWon, boolean recorded) {
        if (recorded) {
            refundAtProvider(opened, providerWon);
        } else {
            provider.refundAtProvider(opened.reference(), providerWon);
        }
        WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(opened.order()
                .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                .item(1, 1)
                .build());
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(PRICE));
        long id = Long.parseLong(single("SELECT max(id)::text FROM kasl.commerce_refund WHERE withdrawal_id = :id",
                withdrawal.id()));
        PaymentTestSupport.await(() -> operations.get(id)
                .status() == RefundStatus.FAILED && unmatched(opened) > 0, () -> String.valueOf(operations.get(id)));
        TrackedPaymentTasks.awaitIdle();
        return id;
    }

    private static long unmatched(PaymentTestSupport.Opened opened) {
        return Long.parseLong(single("SELECT coalesce(sum(amount), 0)::text FROM kasl.commerce_refund"
                + " WHERE payment_id = :id AND provider_match = 'UNMATCHED'", opened.id()));
    }

    private static String providerRows(PaymentTestSupport.Opened opened) {
        return single("SELECT string_agg(amount || ' ' || provider_match, ', ' ORDER BY id) FROM kasl.commerce_refund"
                + " WHERE payment_id = :id AND origin = 'provider-side'", opened.id());
    }

    private static String refundedTotal(PaymentTestSupport.Opened opened) {
        return single("SELECT refunded_amount::text FROM kasl.commerce_payment WHERE id = :id", opened.id());
    }

    @ParameterizedTest(name = "이미 기록함: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("업체의 관리 화면에서 환급한 뒤 같은 청약철회를 수락하면 요청하지 않고, 같은 환급으로 확인하면 청약철회를 끝낸다")
    void accept_afterProviderRefund_closesOnConfirmation(boolean recorded) {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long id = acceptedAfterProvider(opened, PRICE, recorded);
        RefundDtos.AdminRefund asked = operations.get(id);
        String before = withdrawalState(id);

        // When
        RefundDtos.AdminRefund confirmed = corrections.confirmProviderRefund(id);

        // Then
        assertThat(asked.failureCategory()).isEqualTo("PROVIDER_REFUND_FOUND");
        assertThat(asked.manualAmountWon()).isEqualTo(PRICE);
        assertThat(asked.confirmableWon()).isEqualTo(PRICE);
        assertThat(before).isEqualTo("open");
        assertThat(confirmed.confirmableWon()).isNull();
        assertThat(confirmed.retryable()).isFalse();
        assertThat(withdrawalState(id)).isEqualTo("closed");
        assertThat(provider.calls("refund")).isZero();
        assertThat(providerRows(opened)).isEqualTo("5000 CONFIRMED");
        assertThat(refundFailed()).isZero();
        PaymentTestSupport.assertCode(catchThrowable(() -> corrections.confirmProviderRefund(id)),
                "refund-confirm-nothing");
    }

    @ParameterizedTest(name = "이미 기록함: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("업체의 관리 화면에서 한 환급이 다른 환급이면 관리자가 다시 시도할 때 요청한다")
    void accept_afterOtherProviderRefund_proceedsOnRetry(boolean recorded) {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long id = acceptedAfterProvider(opened, 3_000, recorded);

        // When
        operations.retry(id);

        // Then
        PaymentTestSupport.await(() -> withdrawalState(id).equals("closed"), () -> String.valueOf(operations.get(id)));
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(8_000);
        assertThat(providerRows(opened)).isEqualTo("3000 UNMATCHED");
    }

    @Test
    @DisplayName("같은 환급인지 확인하지 않고 금액을 정정하면 정정한 금액도 확인하기 전에는 요청하지 않는다")
    void correct_beforeConfirmation_isAskedAgain() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long id = acceptedAfterProvider(opened, 3_000, true);

        // When
        corrections.correct(id, new CorrectionRequest(PRICE, 4_000L, RefundCorrectionBasis.PARTIAL_USE, "일부를 사용함",
                CorrectionSettlement.REQUEST, null));
        long successor = awaitFailed(opened);

        // Then
        assertThat(operations.get(successor)).satisfies(refund -> {
            assertThat(refund.failureCategory()).isEqualTo("PROVIDER_REFUND_FOUND");
            assertThat(refund.confirmableWon()).isEqualTo(3_000L);
        });
        assertThat(provider.calls("refund")).isZero();
    }

    @Test
    @DisplayName("업체의 관리 화면에서 일부만 환급했으면 확인한 뒤 나머지만 환급한다")
    void confirm_partly_leavesRest() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long id = acceptedAfterProvider(opened, 3_000, false);

        // When
        corrections.confirmProviderRefund(id);
        List<Long> rest = owed(id);
        refunds.refund(RefundRequest.forOrder(opened.order()
                .id())
                .amountWon(2_000)
                .reason(RefundReason.AGREEMENT, "나머지")
                .build());

        // Then
        PaymentTestSupport.await(() -> withdrawalState(id).equals("closed"), () -> String.valueOf(operations.get(id)));
        assertThat(rest).containsExactly(2_000L);
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(PRICE);
    }

    @Test
    @DisplayName("업체의 관리 화면에서 두 청약철회를 한 번에 환급했으면 확인한 금액만 나누고, 다음 청약철회에서도 나머지를 확인한다")
    void confirm_largerProviderRefund_splitsAndKeepsRest() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long first = acceptedAfterProvider(opened, 10_000, true);
        corrections.confirmProviderRefund(first);
        String rows = providerRows(opened);
        long known = unmatched(opened);

        // When: 나머지 금액도 다음 환급과 같은 것일 수 있다
        WithdrawalView next = withdrawals.request(WithdrawalRequest.builder(opened.order()
                .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                .item(1, 1)
                .build());
        withdrawals.accept(next.id(), WithdrawalAcceptance.whole(PRICE));
        long second = awaitFailed(opened);
        corrections.confirmProviderRefund(second);
        clock.advance(Duration.ofMinutes(1));
        payments.recheck(opened.order()
                .id());

        // Then
        assertThat(rows).isEqualTo("5000 UNMATCHED, 5000 CONFIRMED");
        assertThat(known).isEqualTo(PRICE);
        assertThat(withdrawalState(second)).isEqualTo("closed");
        assertThat(providerRows(opened)).isEqualTo("5000 CONFIRMED, 5000 CONFIRMED");
        assertThat(provider.calls("refund")).isZero();
        assertThat(refundedTotal(opened)).isEqualTo("10000");
        assertThat(refundedMails()).singleElement()
                .asString()
                .contains("10,000원");
    }

    @Test
    @DisplayName("처음 요청하기 전에 발견한 업체의 환급이 실패한 다른 환급에서 모두 제외되면 새 환급은 그대로 요청한다")
    void refund_foundRefundCoversOther_isRequested() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long unavailable = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 5_000);
        provider.refundAtProvider(opened.reference(), 5_000);

        // When
        WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(opened.order()
                .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                .item(1, 1)
                .build());
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(PRICE));

        // Then
        PaymentTestSupport.await(() -> provider.refundedWon(opened.reference()) == 10_000, () -> String.valueOf(shop
                .payments()
                .refunds(opened)));
        PaymentTestSupport.await(() -> single("SELECT (closed_at IS NOT NULL)::text FROM kasl.commerce_withdrawal"
                + " WHERE id = :id", withdrawal.id()).equals("true"), () -> providerRows(opened));
        assertThat(owed(unavailable)).containsExactly(0L);
        assertThat(providerRows(opened)).isEqualTo("5000 SINGLE");
    }

    @Test
    @DisplayName("업체에서 결제한 금액을 모두 환급한 뒤 수락한 청약철회는 더 환급할 금액이 없으므로 확인하지 않고 끝낸다")
    void accept_wholeRefundedAtProvider_closes() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        provider.refundAtProvider(opened.reference(), 20_000);

        // When
        WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(opened.order()
                .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                .build());
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(20_000));

        // Then
        PaymentTestSupport.await(() -> single("SELECT (closed_at IS NOT NULL)::text FROM kasl.commerce_withdrawal"
                + " WHERE id = :id", withdrawal.id()).equals("true"), () -> String.valueOf(shop.payments()
                        .refunds(opened)));
        assertThat(provider.calls("refund")).isZero();
        assertThat(refundFailed()).isZero();
    }

    private List<String> refundedMails() {
        PaymentTestSupport.await(() -> single("SELECT count(*)::text FROM kasl.commerce_refund"
                + " WHERE status = 'SUCCEEDED' AND applied_at IS NULL AND id > :id", 0L).equals("0"), () -> "반영 대기");
        return shop.mailsToBuyer()
                .stream()
                .filter(mail -> mail.subject()
                        .contains("판매자가 대금을 환급했습니다"))
                .map(MailMessage::text)
                .toList();
    }

    @ParameterizedTest(name = "업체가 환급 번호를 제공함: {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("업체의 환급 한 건을 나누어 기록해도 구매자에게는 합계로 한 통만 알리고, 다시 발견해도 행과 이메일이 늘어나지 않는다")
    void reconcile_divided_notifiesOnceAndIsNotRepeated(boolean numbered) {
        // Given
        PaymentTestSupport.Opened opened = paid();
        failed(opened, RefundReason.MISMATCH, 2_000);
        failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 3_000);
        if (numbered) {
            provider.reportRefundsAt(clock.instant());
        }

        // When
        refundAtProvider(opened, 6_000);
        String rows = providerRows(opened);
        for (int i = 0; i < 2; i++) {
            clock.advance(Duration.ofMinutes(1));
            payments.recheck(opened.order()
                    .id());
        }

        // Then
        assertThat(rows).isEqualTo("3000 ORDERED, 2000 ORDERED, 1000 UNMATCHED");
        assertThat(providerRows(opened)).isEqualTo(rows);
        assertThat(refundedTotal(opened)).isEqualTo("6000");
        assertThat(refundedMails()).singleElement()
                .asString()
                .contains("6,000원");
        assertThat(single("SELECT count(DISTINCT provider_refund_id)::text FROM kasl.commerce_refund"
                + " WHERE payment_id = :id AND origin = 'provider-side'", opened.id())).isEqualTo(numbered ? "1" : "0");
    }

    @Test
    @DisplayName("나누어 기록하는 중에 실패하면 일부만 저장하지 않고, 다음에 확인할 때 모두 기록한다")
    void reconcile_failsMidway_savesNothing() {
        // Given: 두 번째 행만 저장하지 못한다
        PaymentTestSupport.Opened opened = paid();
        failed(opened, RefundReason.MISMATCH, 2_000);
        failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 3_000);
        CommerceFixtures.superuser()
                .sql("ALTER TABLE kasl.commerce_refund ADD CONSTRAINT allocation_test_ck CHECK (provider_first_id IS NULL)")
                .update();

        // When
        try {
            refundAtProvider(opened, 5_000);
        } finally {
            CommerceFixtures.superuser()
                    .sql("ALTER TABLE kasl.commerce_refund DROP CONSTRAINT allocation_test_ck")
                    .update();
        }
        String afterFailure = single("SELECT count(*)::text FROM kasl.commerce_refund WHERE payment_id = :id"
                + " AND origin = 'provider-side'", opened.id());
        String total = refundedTotal(opened);
        clock.advance(Duration.ofMinutes(2));
        payments.recheck(opened.order()
                .id());

        // Then
        assertThat(afterFailure).isEqualTo("0");
        assertThat(total).isEqualTo("0");
        assertThat(providerRows(opened)).isEqualTo("3000 ORDERED, 2000 ORDERED");
    }

    @Test
    @DisplayName("제외된 환급이 실제로는 다른 환급이었어도, 남은 환급을 처리한 뒤 새로 환급해 받지 못한 금액을 돌려줄 수 있다")
    void refund_afterWrongDeduction_canRefundAgain() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long unavailable = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 5_000);
        clock.advance(Duration.ofDays(4));
        long withdrawn = failedWithdrawal(opened);
        refundAtProvider(opened, 5_000);

        // When
        for (long amount : List.of(5_000L, 5_000L)) {
            refunds.refund(RefundRequest.forOrder(opened.order()
                    .id())
                    .amountWon(amount)
                    .reason(RefundReason.AGREEMENT, "남은 금액")
                    .build());
            long id = last(opened);
            PaymentTestSupport.await(() -> operations.get(id)
                    .status() == RefundStatus.SUCCEEDED, () -> String.valueOf(operations.get(id)));
        }

        // Then
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(15_000);
        assertThat(owed(unavailable, withdrawn)).containsExactly(0L, 0L);
        assertThat(withdrawalState(withdrawn)).isEqualTo("closed");
    }

    @Test
    @DisplayName("제외한 뒤 남은 환급을 다시 환급하면 모두 끝나고, 구매자가 받은 합계는 돌려주어야 하는 금액과 같다")
    void refund_restAfterDeduction_settlesAll() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long unavailable = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 5_000);
        clock.advance(Duration.ofDays(4));
        long withdrawn = failedWithdrawal(opened);
        refundAtProvider(opened, 7_000);

        // When
        operations.recordManualReplacement(withdrawn, 3_000, KstTime.today(clock), "계좌 이체", null);

        // Then
        PaymentTestSupport.await(() -> withdrawalState(withdrawn).equals("closed"), () -> withdrawalState(withdrawn));
        assertThat(owed(unavailable, withdrawn)).containsExactly(0L, 0L);
        assertThat(refundFailed()).isZero();
        assertThat(single("SELECT refunded_amount::text FROM kasl.commerce_payment WHERE id = :id", opened.id()))
                .isEqualTo("10000");
    }

    @Test
    @DisplayName("제외한 뒤 남은 환급을 정정하면 그 의무로 환급한 금액만 이미 환급한 금액이고, 먼저 끝난 환급은 달라지지 않는다")
    void correct_afterDeduction_keepsOtherDuty() {
        // Given
        PaymentTestSupport.Opened opened = paid();
        long unavailable = failed(opened, RefundReason.SUPPLY_IMPOSSIBLE, 5_000);
        clock.advance(Duration.ofDays(4));
        long withdrawn = failedWithdrawal(opened);
        refundAtProvider(opened, 7_000);

        // When
        CorrectionOptions options = corrections.options(withdrawn);
        corrections.correct(withdrawn, new CorrectionRequest(options.owedWon(), 1_000L,
                RefundCorrectionBasis.PARTIAL_USE, "일부를 사용함", CorrectionSettlement.REQUEST, null));
        PaymentTestSupport.await(() -> withdrawalState(withdrawn).equals("closed"), () -> withdrawalState(withdrawn));

        // Then
        assertThat(List.of(options.owedWon(), options.refundedWon(), options.beforeWon())).containsExactly(3_000L,
                2_000L, 5_000L);
        assertThat(owed(unavailable, withdrawn)).containsExactly(0L, 0L);
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(8_000);
    }
}
