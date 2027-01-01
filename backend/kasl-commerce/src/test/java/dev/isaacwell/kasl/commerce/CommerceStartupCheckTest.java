package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.CommerceStartupCheck;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.testapp.TestPaymentProvider;
import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesBuyers;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.legal.SalesLookup;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * 앱이 시작할 때 판매의 선언, 결제대행 업체의 설정, 등록된 구현이 맞는지 검사한다.
 */
class CommerceStartupCheckTest {

    private record Sales(Set<SalesKind> kinds, Optional<SalesBuyers> buyers,
            RecurringPayment recurring) implements SalesLookup {
    }

    private static final Sales MEMBERS = new Sales(Set.of(SalesKind.SERVICE), Optional.of(SalesBuyers.MEMBERS),
            RecurringPayment.NONE);

    private static final Sales RECURRING = new Sales(Set.of(SalesKind.SERVICE), Optional.of(SalesBuyers.MEMBERS),
            RecurringPayment.PERIOD_END_OR_REFUND);

    /** 값을 지정한 구현. */
    private static class Provider extends TestPaymentProvider {

        private final String key;

        private final Set<PaymentCapability> capabilities;

        private final Duration window;

        private final Duration timeout;

        Provider(String key, Set<PaymentCapability> capabilities, Duration window) {
            this(key, capabilities, window, Duration.ofSeconds(30));
        }

        Provider(String key, Set<PaymentCapability> capabilities, Duration window, Duration timeout) {
            this.timeout = timeout;
            this.key = key;
            this.capabilities = capabilities;
            this.window = window;
        }

        @Override
        public String key() {
            return key;
        }

        @Override
        public Set<PaymentCapability> capabilities() {
            return capabilities;
        }

        @Override
        public Duration settlementWindow() {
            return window;
        }

        @Override
        public Duration callTimeout() {
            return timeout;
        }
    }

    private static Provider provider(String key, PaymentCapability... capabilities) {
        return new Provider(key, Set.of(capabilities), Duration.ofMinutes(10));
    }

    private static void assertProblem(SalesLookup sales, @Nullable String selected, List<PaymentProvider> providers,
            String... texts) {
        assertThat(CommerceStartupCheck.problems(sales, selected, providers, true)).singleElement()
                .asString()
                .contains(texts);
    }

    @Nested
    @DisplayName("problems 테스트")
    class ProblemsTest {

        @Test
        @DisplayName("선언과 구현이 맞거나 결제를 연결하지 않는다고 지정하면 문제가 없다")
        void problems_matchingSettings_isEmpty() {
            // Given
            List<PaymentProvider> providers = List.of(new TestPaymentProvider());

            // When & Then
            assertThat(CommerceStartupCheck.problems(MEMBERS, "test", providers, true)).isEmpty();
            assertThat(CommerceStartupCheck.problems(RECURRING, "test", providers, true)).isEmpty();
            assertThat(CommerceStartupCheck.problems(MEMBERS, "none", List.of(), false)).isEmpty();
        }

        @Test
        @DisplayName("판매하지 않거나 비회원의 주문을 받는 사이트는 시작하지 않는다")
        void problems_unsupportedSales_areReported() {
            // Given
            Sales none = new Sales(Set.of(), Optional.empty(), RecurringPayment.NONE);
            Sales anyone = new Sales(Set.of(SalesKind.SERVICE), Optional.of(SalesBuyers.ANYONE), RecurringPayment.NONE);

            // When & Then
            assertProblem(none, "none", List.of(), "kasl.legal.sales.kinds");
            assertProblem(anyone, "none", List.of(), "kasl.legal.sales.buyers", "members");
        }

        @Test
        @DisplayName("업체를 지정하지 않거나 등록하지 않은 구현을 지정하면 등록된 구현의 이름과 함께 알린다")
        void problems_missingProvider_areReported() {
            // Given
            List<PaymentProvider> providers = List.of(new TestPaymentProvider());

            // When & Then
            assertProblem(MEMBERS, null, providers, "kasl.commerce.payment.provider가 없습니다", "test", "none");
            assertProblem(MEMBERS, "other", providers, "\"other\"", "등록된 구현: test");
        }

        @Test
        @DisplayName("구현의 이름이 겹치거나 사용할 수 없는 이름이면 알린다")
        void problems_invalidKeys_areReported() {
            // Given
            List<PaymentProvider> duplicated = List.of(provider("card"), provider("card"));

            // When & Then
            assertProblem(MEMBERS, "card", duplicated, "둘 이상");
            assertProblem(MEMBERS, "none", List.of(provider("manual")), "PaymentProvider.key()", "\"manual\"");
            assertProblem(MEMBERS, "none", List.of(provider("Card Pay")), "PaymentProvider.key()");
            assertProblem(MEMBERS, "none", List.of(provider("a".repeat(31))), "PaymentProvider.key()", "30자까지");
            assertThat(CommerceStartupCheck.problems(MEMBERS, "none", List.of(provider("a".repeat(30))), true))
                    .isEmpty();
        }

        @Test
        @DisplayName("대금이 확정될 수 있는 시간이 없거나, 돌아오기 전에 확정되는데 조회할 수 없는 구현은 알린다")
        void problems_invalidProvider_areReported() {
            // Given
            PaymentProvider withoutWindow = new Provider("card", Set.of(), Duration.ZERO);
            PaymentProvider withoutInquiry = provider("card", PaymentCapability.CAPTURED_BEFORE_RETURN);

            // When & Then
            assertProblem(MEMBERS, "card", List.of(withoutWindow), "settlementWindow()");
            assertProblem(MEMBERS, "card", List.of(withoutInquiry), "INQUIRE_BY_ATTEMPT_REF");
        }

        @Test
        @DisplayName("호출의 제한 시간이 없거나 상한보다 긴 구현은 시작할 때 알린다")
        void problems_callTimeoutOutOfRange_isReported() {
            for (Duration timeout : List.of(Duration.ZERO, PaymentProvider.MAX_CALL_TIMEOUT.plusMillis(1))) {
                assertProblem(MEMBERS, "card", List.of(new Provider("card", Set.of(), Duration.ofMinutes(10), timeout)),
                        "callTimeout()", "120초");
            }
            assertThat(CommerceStartupCheck.problems(MEMBERS, "card", List.of(new Provider("card", Set.of(), Duration
                    .ofMinutes(10), PaymentProvider.MAX_CALL_TIMEOUT)), true)).isEmpty();
        }

        @Test
        @DisplayName("정기 결제를 제공하면 선택한 구현이 정기 결제와 참조 번호의 조회를 지원해야 한다")
        void problems_recurringWithoutSupport_areReported() {
            // Given
            PaymentProvider single = Mockito.mock(PaymentProvider.class);
            Mockito.when(single.key())
                    .thenReturn("single");
            Mockito.when(single.settlementWindow())
                    .thenReturn(Duration.ofMinutes(10));
            Mockito.when(single.callTimeout())
                    .thenReturn(Duration.ofSeconds(30));
            Mockito.when(single.minimumAmountWon())
                    .thenReturn(1L);

            // When & Then
            assertProblem(RECURRING, "single", List.of(single), "RecurringPaymentProvider");
            assertProblem(RECURRING, "card", List.of(provider("card")), "INQUIRE_BY_ATTEMPT_REF");
        }

        @Test
        @DisplayName("정기 결제를 제공하는데 청약철회와 함께 정기 결제를 끝내는 처리가 없으면 알린다")
        void problems_recurringWithoutSubscriptionLink_isReported() {
            // Given
            List<PaymentProvider> providers = List.of(new TestPaymentProvider());

            // When & Then
            assertThat(CommerceStartupCheck.problems(RECURRING, "test", providers, false)).singleElement()
                    .asString()
                    .contains("SubscriptionLink", "period-end-or-refund");
            assertThat(CommerceStartupCheck.problems(RECURRING, "none", List.of(), false)).hasSize(1);
            assertThat(CommerceStartupCheck.problems(MEMBERS, "test", providers, false)).isEmpty();
        }
    }
}
