package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.payment.internal.PaymentJobs;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** 서버 명령에서 요청한 환급: 명령은 업체를 호출하지 않고, 앱의 주기 작업이 처리한다. */
@PaymentIntegrationTest
@Import(DeferredRefundTest.CommandMode.class)
class DeferredRefundTest {

    private static final long AMOUNT = 10_000;

    @Autowired
    private PaymentTestSupport.Payments payments;

    @Autowired
    private Refunds refunds;

    @Autowired
    private PaymentJobs jobs;

    @Autowired
    private FakePaymentProvider provider;

    /** 서버 명령의 구성: 업체 호출을 미룬다. */
    @TestConfiguration(proxyBeanMethods = false)
    static class CommandMode {

        @Bean
        @Primary
        PaymentTasks commandModePaymentTasks() {
            return new PaymentTasks(false);
        }
    }

    @BeforeEach
    void resetSharedTestState() {
        payments.reset();
    }

    @Test
    @DisplayName("서버 명령이 요청한 환급은 요청으로만 남고, 앱의 주기 작업이 업체에 요청해 끝낸다")
    void refund_fromCommand_isRequestedByScheduledJob() {
        // Given
        PaymentTestSupport.Opened opened = payments.paid(AMOUNT);

        // When
        refunds.refund(RefundRequest.forOrder(opened.order()
                .id())
                .amountWon(AMOUNT)
                .reason(RefundReason.AGREEMENT, "합의")
                .build());
        List<String> afterCommand = payments.refunds(opened);
        long calls = provider.calls("refund") + provider.calls("inquire");
        jobs.runRefunds();

        // Then
        assertThat(afterCommand).containsExactly("REQUESTED module 10000");
        assertThat(calls).isZero();
        payments.awaitRefunds(opened, "SUCCEEDED module 10000");
        assertThat(payments.state(opened)).isEqualTo("PAID/CANCELLED");
    }
}
