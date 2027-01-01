package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import dev.isaacwell.kasl.commerce.payment.internal.CredentialSeal;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentExecution;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 서버가 시작하는 결제: 업체에 요청하기 직전에 주문을 다시 확인하고, 한 시도는 한 번만 요청하며, 응답이 유실되어도 결제를 잃지 않는다. */
@PaymentIntegrationTest
class ServerChargeTest {

    private static final long AMOUNT = 9_900;

    @Autowired
    private PaymentTestSupport.Payments payments;

    @Autowired
    private PaymentOperations operations;

    @Autowired
    private PaymentExecution execution;

    @Autowired
    private OrderVoids voids;

    @Autowired
    private CredentialSeal seal;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        payments.reset();
    }

    private long credential(OrderView order) {
        long id = CommerceFixtures.superuser().sql("""
                INSERT INTO kasl.commerce_payment_credential (provider, owner_order_id, enroll_ref, status, created_at)
                VALUES ('fake', :order, :ref, 'PENDING', now()) RETURNING id
                """)
                .param("order", order.id())
                .param("ref", "enroll-" + order.id())
                .query(Long.class)
                .single();
        CommerceFixtures.superuser().sql("""
                UPDATE kasl.commerce_payment_credential SET status = 'ACTIVE', sealed_value = :value WHERE id = :id
                """)
                .param("id", id)
                .param("value", seal.seal(id, StoredCredential.of("stored-value-0199")))
                .update();
        return id;
    }

    private PaymentTestSupport.Opened prepare() {
        OrderView order = payments.place(AMOUNT);
        long credentialId = credential(order);
        long id = Objects.requireNonNull(payments.transaction()
                .execute(status -> operations.openServerCharge(payments.store()
                        .lock(order.id()), credentialId, null)));
        String reference = CommerceFixtures.superuser()
                .sql("SELECT attempt_ref FROM kasl.commerce_payment WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
        return new PaymentTestSupport.Opened(order, id, reference, "");
    }

    private void voidOrder(PaymentTestSupport.Opened opened) {
        voids.voidSettled(opened.order()
                .id(), VoidCause.PAYMENT_FAILED, "회차를 결제하지 못함", "system");
    }

    @Test
    @DisplayName("서버가 결제를 요청하면 복호화한 식별값과 금액이 업체에 전달되고 주문이 확인되며, 다시 호출해도 업체에 한 번만 요청한다")
    void charge_calledTwice_requestsOnceAndConfirmsOrder() {
        // Given
        PaymentTestSupport.Opened opened = prepare();
        AtomicReference<String> sent = new AtomicReference<>("");
        provider.nextCharge(charge -> {
            sent.set(charge.credential()
                    .value() + " " + charge.amountWon());
            provider.pay(charge.attemptRef(), charge.amountWon());
            return provider.report(charge.attemptRef());
        });

        // When
        AttemptStatus first = operations.charge(opened.id());
        AttemptStatus second = operations.charge(opened.id());

        // Then
        assertThat(List.of(first, second)).containsOnly(AttemptStatus.PAID);
        assertThat(sent.get()).isEqualTo("stored-value-0199 9900");
        assertThat(provider.calls("charge")).isEqualTo(1);
        assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
    }

    @Test
    @DisplayName("주문의 무효가 먼저 주문을 잠그면 결제 요청은 그 결과를 보고 업체를 호출하지 않은 채 시도를 닫는다")
    void charge_orderVoidedFirst_closesAttemptWithoutRequest() {
        // Given
        PaymentTestSupport.Opened opened = prepare();

        // When
        List<Object> outcomes = CommerceFixtures.race(payments.transaction(), () -> voidOrder(opened), List.of(
                () -> operations.charge(opened.id())));

        // Then
        assertThat(outcomes).containsExactly(AttemptStatus.FAILED);
        assertThat(provider.calls("charge")).isZero();
        assertThat(payments.state(opened)).isEqualTo("FAILED/VOID");
    }

    @Test
    @DisplayName("업체에 요청하는 동안 주문이 무효가 되면 승인된 결제를 자동으로 취소한다")
    void charge_orderVoidedDuringRequest_cancelsPayment() {
        // Given
        PaymentTestSupport.Opened opened = prepare();
        provider.nextCharge(charge -> {
            payments.transaction()
                    .executeWithoutResult(status -> voidOrder(opened));
            provider.pay(charge.attemptRef(), charge.amountWon());
            return provider.report(charge.attemptRef());
        });

        // When
        AttemptStatus status = operations.charge(opened.id());

        // Then
        assertThat(status).isEqualTo(AttemptStatus.FAILED);
        payments.awaitRefunds(opened, "SUCCEEDED auto-cancel 9900");
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
        assertThat(payments.state(opened)).isEqualTo("FAILED/VOID");
    }

    @Test
    @DisplayName("응답이 유실된 결제는 다시 요청하지 않고 조회로 확인해 주문을 확인한다")
    void charge_responseLost_isConfirmedByInquiry() {
        // Given
        PaymentTestSupport.Opened opened = prepare();
        provider.nextCharge(charge -> {
            provider.pay(charge.attemptRef(), charge.amountWon());
            throw FakePaymentProvider.lost();
        });

        // When
        AttemptStatus lost = operations.charge(opened.id());
        clock.advance(Duration.ofMinutes(2));
        execution.runDue();

        // Then
        assertThat(lost).isEqualTo(AttemptStatus.UNKNOWN);
        assertThat(payments.state(opened)).isEqualTo("PAID/CONFIRMED");
        assertThat(provider.calls("charge")).isEqualTo(1);
    }

    @Test
    @DisplayName("응답이 유실된 회차의 주문이 무효가 된 뒤에도 조회를 계속해, 나중에 발견된 결제를 자동으로 취소한다")
    void runDue_paidAfterOrderVoided_cancelsPayment() {
        // Given
        PaymentTestSupport.Opened opened = prepare();
        provider.nextCharge(charge -> {
            throw FakePaymentProvider.lost();
        });
        operations.charge(opened.id());
        payments.transaction()
                .executeWithoutResult(status -> voidOrder(opened));
        provider.pay(opened.reference(), AMOUNT);

        // When
        clock.advance(Duration.ofMinutes(2));
        execution.runDue();

        // Then
        payments.awaitRefunds(opened, "SUCCEEDED auto-cancel 9900");
        assertThat(provider.refundedWon(opened.reference())).isEqualTo(AMOUNT);
        assertThat(payments.state(opened)).isEqualTo("FAILED/VOID");
    }

    @Test
    @DisplayName("업체에 요청하기 전에 앱이 종료된 시도는 다시 요청하지 않고, 대금이 확정될 수 없게 된 뒤의 조회로 실패가 된다")
    void runDue_neverRequested_failsAfterWindow() {
        // Given
        PaymentTestSupport.Opened opened = prepare();
        provider.unpaidState(PaymentReport.State.NOT_FOUND);

        // When
        clock.advance(Duration.ofMinutes(2));
        execution.runDue();
        String during = payments.state(opened);
        clock.advance(FakePaymentProvider.WINDOW);
        execution.runDue();

        // Then
        assertThat(during).isEqualTo("UNKNOWN/PENDING");
        assertThat(payments.state(opened)).isEqualTo("FAILED/PENDING");
        assertThat(provider.calls("charge")).isZero();
    }

    @Test
    @DisplayName("폐기를 요청한 결제 수단의 시도는 업체에 요청하지 않고 결제 실패로 끝낸다: 시도를 만든 뒤에 폐기를 요청해도 같다")
    void charge_credentialRevoked_isNotRequested() {
        // Given
        PaymentTestSupport.Opened opened = prepare();
        long credentialId = CommerceFixtures.superuser()
                .sql("SELECT credential_id FROM kasl.commerce_payment WHERE id = :id")
                .param("id", opened.id())
                .query(Long.class)
                .single();
        CommerceFixtures.superuser()
                .sql("UPDATE kasl.commerce_payment_credential SET revoke_requested_at = now() WHERE id = :id")
                .param("id", credentialId)
                .update();
        OrderView other = payments.place(AMOUNT);
        long later = Objects.requireNonNull(payments.transaction()
                .execute(running -> operations.openServerCharge(payments.store()
                        .lock(other.id()), credentialId, null)));

        // When
        AttemptStatus status = operations.charge(opened.id());

        // Then
        assertThat(status).isEqualTo(AttemptStatus.FAILED);
        assertThat(provider.calls("charge")).isZero();
        assertThat(operations.charge(later)).isEqualTo(AttemptStatus.FAILED);
        assertThat(provider.calls("charge")).isZero();
    }

    @Test
    @DisplayName("트랜잭션 안에서 결제를 요청하면 업체를 호출하지 않고 예외가 발생한다")
    void charge_insideTransaction_isRefused() {
        // Given
        PaymentTestSupport.Opened opened = prepare();

        // When & Then
        assertThatThrownBy(() -> payments.transaction()
                .execute(status -> operations.charge(opened.id()))).isInstanceOf(IllegalStateException.class);
        assertThat(provider.calls("charge")).isZero();
    }
}
