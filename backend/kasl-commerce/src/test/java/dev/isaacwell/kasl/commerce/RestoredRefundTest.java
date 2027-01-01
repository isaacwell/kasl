package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionOptions;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionResult;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionSettlement;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;

/** 백업 뒤에 처리한 환급의 기록이 없는 결제의 환급: 업체에 있는 환급을 확인해 두 번 환급하지 않는다. */
@PaymentIntegrationTest
@ExtendWith(CommerceBackup.class)
class RestoredRefundTest {

    private static final long AMOUNT = 10_000;

    @Autowired
    private PaymentTestSupport.Payments payments;

    @Autowired
    private Refunds refunds;

    @Autowired
    private RefundOperations operations;

    @Autowired
    private CorrectionOperations corrections;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private RestoreGuard guard;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        payments.reset();
    }

    private long refund(PaymentTestSupport.Opened opened, RefundReason reason, long amountWon) {
        return refunds.refund(RefundRequest.forOrder(opened.order()
                .id())
                .amountWon(amountWon)
                .reason(reason, "설명")
                .build())
                .id();
    }

    private void restored() {
        CommerceBackup.restore();
        clock.advance(Duration.ofHours(1));
        guard.finish(new ReplayReport(false, List.of(), List.of(), List.of()));
        clock.advance(Duration.ofHours(1));
    }

    /** 백업한 뒤 3,000원을 환급하고 복원한 결제. 환급의 기록은 없고 업체에는 있다. */
    private PaymentTestSupport.Opened refundedThenRestored() {
        PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
        CommerceBackup.take();
        provider.reportRefundsAt(clock.instant());
        refund(opened, RefundReason.AGREEMENT, 3_000);
        payments.awaitRefunds(opened, "SUCCEEDED module 3000");
        restored();
        return opened;
    }

    private static String failure(long refundId) {
        return CommerceFixtures.superuser()
                .sql("SELECT status || ' ' || coalesce(failure_category, '-') FROM kasl.commerce_refund WHERE id = :id")
                .param("id", refundId)
                .query(String.class)
                .single();
    }

    @Test
    @DisplayName("복원 전에 처리한 환급과 금액이 같으면 업체에 요청하지 않고 끝내며, 그렇게 확인한 것을 기록한다")
    void refund_sameAmountBeforeRestore_isMatchedWithoutRequest() {
        // Given
        PaymentTestSupport.Opened opened = refundedThenRestored();

        // When
        long id = refund(opened, RefundReason.AGREEMENT, 3_000);
        payments.awaitRefunds(opened, "SUCCEEDED module 3000");

        // Then
        assertThat(provider.calls("refund")).isEqualTo(1);
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(3_000);
        assertThat(operations.get(id)
                .restoreMatchedAt()).isNotNull();
    }

    @Test
    @DisplayName("업체가 환급한 시각을 알려 주지 않으면 금액이 같아도 지급된 것으로 처리하지 않고 관리자가 확인하게 한다")
    void refund_sameAmountWithoutTime_waitsForAdministrator() {
        // Given
        PaymentTestSupport.Opened opened = refundedThenRestored();
        provider.reportRefundsAt(null);

        // When
        long id = refund(opened, RefundReason.AGREEMENT, 3_000);
        payments.awaitRefunds(opened, "FAILED module 3000", "SUCCEEDED provider-side 3000");

        // Then
        assertThat(failure(id)).isEqualTo("FAILED FOUND_AFTER_RESTORE");
        assertThat(provider.calls("refund")).isEqualTo(1);
    }

    @Test
    @DisplayName("복원 전에 처리한 환급과 금액이 다르면 요청하지 않고 끝내며 발견한 환급을 기록하고, 새 환급은 남은 금액 안에서 한다")
    void refund_otherAmountBeforeRestore_isNotRequested() {
        // Given
        PaymentTestSupport.Opened opened = refundedThenRestored();

        // When
        long id = refund(opened, RefundReason.AGREEMENT, 4_000);
        PaymentTestSupport.await(() -> failure(id).startsWith("FAILED") && payments.refunds(opened)
                .size() == 2, () -> payments.refunds(opened)
                        .toString());
        String failed = failure(id);
        List<String> found = payments.refunds(opened);
        corrections.confirmProviderRefund(id);
        refund(opened, RefundReason.AGREEMENT, 7_000);
        payments.awaitRefunds(opened, "FAILED module 4000", "SUCCEEDED provider-side 3000", "SUCCEEDED module 7000");

        // Then
        assertThat(failed).isEqualTo("FAILED FOUND_AFTER_RESTORE");
        assertThat(found).containsExactly("FAILED module 4000", "SUCCEEDED provider-side 3000");
        assertThat(provider.calls("refund")).isEqualTo(2);
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
    }

    @Test
    @DisplayName("법에 따른 환급이 복원 전의 환급 때문에 끝나지 않았으면, 이미 환급했다는 근거로 정정해 닫을 수 있다")
    void correct_foundAfterRestore_closesMandatoryRefund() {
        // Given
        PaymentTestSupport.Opened opened = refundedThenRestored();
        long id = refund(opened, RefundReason.MISMATCH, 3_500);
        PaymentTestSupport.await(() -> failure(id).startsWith("FAILED"), () -> failure(id));
        corrections.confirmProviderRefund(id);

        // When
        corrections.correct(id, new CorrectionRequest(corrections.options(id)
                .owedWon(), 0L, RefundCorrectionBasis.REFUNDED_BEFORE_RESTORE, "업체의 내역에서 3,000원의 환급을 확인함", null, null));

        // Then
        assertThat(operations.get(id)
                .correctedBasis()).isEqualTo(RefundCorrectionBasis.REFUNDED_BEFORE_RESTORE);
        assertThat(operations.get(id)
                .correctable()).isFalse();
        assertThat(operations.get(id)
                .correctedSuccessorId()).isNull();
        assertThat(provider.calls("refund")).isEqualTo(1);
    }

    @Test
    @DisplayName("복원 전에 환급한 금액을 제외한 나머지를 적게 정정하면, 정정한 금액만 새 환급으로 요청하고 두 환급을 연결한다")
    void correct_foundAfterRestorePartly_refundsRemainder() {
        // Given
        PaymentTestSupport.Opened opened = refundedThenRestored();
        long id = refund(opened, RefundReason.MISMATCH, 5_000);
        PaymentTestSupport.await(() -> failure(id).startsWith("FAILED") && payments.refunds(opened)
                .size() == 2, () -> payments.refunds(opened)
                        .toString());
        corrections.confirmProviderRefund(id);

        // When
        CorrectionResult result = corrections.correct(id, new CorrectionRequest(corrections.options(id)
                .owedWon(), 1_500L, RefundCorrectionBasis.REFUNDED_BEFORE_RESTORE, "업체의 내역에서 3,000원의 환급을 확인함",
                CorrectionSettlement.REQUEST, null));
        payments.awaitRefunds(opened, "FAILED module 5000", "SUCCEEDED provider-side 3000", "SUCCEEDED module 1500");

        // Then
        assertThat(operations.get(id)
                .correctedSuccessorId()).isNotNull()
                .isEqualTo(Objects.requireNonNull(result.successor())
                        .id());
        assertThat(provider.calls("refund")).isEqualTo(2);
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(4_500);
    }

    @Test
    @DisplayName("복원 전에 환급한 금액은 이미 환급한 금액에 포함하고, 그 뒤 같은 결제의 청약철회로 환급한 금액은 포함하지 않는다")
    void options_foundAfterRestoreWithWithdrawal_countsOwnRefundOnly() {
        // Given
        PaymentTestSupport.Opened opened = refundedThenRestored();
        long id = refund(opened, RefundReason.MISMATCH, 9_000);
        PaymentTestSupport.await(() -> failure(id).startsWith("FAILED") && payments.refunds(opened)
                .size() == 2, () -> payments.refunds(opened)
                        .toString());
        corrections.confirmProviderRefund(id);
        WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(opened.order()
                .id(), WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.EMAIL)
                .build());
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(2_000)
                .withShortfall(RefundShortfallBasis.OTHER, "일부를 이용함"));
        payments.awaitRefunds(opened, "FAILED module 9000", "SUCCEEDED provider-side 3000", "SUCCEEDED module 2000");

        // When
        CorrectionOptions options = corrections.options(id);

        // Then
        assertThat(List.of(options.owedWon(), options.refundedWon(), options.beforeWon())).containsExactly(5_000L,
                3_000L, 9_000L);
    }

    @Test
    @DisplayName("복원을 감지한 뒤 업체의 관리 화면에서 환급한 것은 금액이 같아도 끝난 것으로 하지 않고, 관리자가 다시 시도하면 진행한다")
    void refund_consoleRefundAfterRestore_proceedsAfterRetry() {
        // Given
        PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
        CommerceBackup.take();
        restored();
        provider.refundAtProvider(opened.reference(), 3_000);
        provider.reportRefundsAt(clock.instant());

        // When
        long id = refund(opened, RefundReason.AGREEMENT, 3_000);
        payments.awaitRefunds(opened, "FAILED module 3000", "SUCCEEDED provider-side 3000");
        String failed = failure(id);
        operations.retry(id);
        payments.awaitRefunds(opened, "SUCCEEDED module 3000", "SUCCEEDED provider-side 3000");

        // Then
        assertThat(failed).isEqualTo("FAILED PROVIDER_REFUND_FOUND");
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(6_000);
    }

    @Test
    @DisplayName("복원한 뒤에 만든 결제의 환급은 업체의 관리 화면에서 환급한 금액을 복원과 관계없는 환급으로 기록한다")
    void refund_paymentAfterRestore_behavesAsUsual() {
        // Given
        CommerceBackup.take();
        restored();
        PaymentTestSupport.Opened opened = payments.paid(AMOUNT);
        provider.refundAtProvider(opened.reference(), 3_000);

        // When
        long id = refund(opened, RefundReason.AGREEMENT, 3_000);
        payments.awaitRefunds(opened, "FAILED module 3000", "SUCCEEDED provider-side 3000");

        // Then
        assertThat(failure(id)).isEqualTo("FAILED PROVIDER_REFUND_FOUND");
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(3_000);
        assertThat(operations.get(id)
                .restoreMatchedAt()).isNull();
    }
}
