package org.example.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.GenericApplicationContext;

import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.test.KaslContractCoverage;
import dev.isaacwell.kasl.test.PaymentProviderContractTest;

/** 사이트가 등록한 결제대행 업체의 구현에 계약 테스트가 있는지를 시작 계약 테스트가 확인한다. 사이트의 패키지에 있는 구현만 보므로 이 테스트도 사이트의 패키지에 둔다. */
class PaymentContractCoverageTest {

    /** 사이트의 구현. */
    abstract static class SiteProvider implements PaymentProvider {
    }

    /** 정기 결제를 지원하는 사이트의 구현. */
    abstract static class SiteRecurringProvider implements RecurringPaymentProvider {
    }

    /** {@code covered}의 계약 테스트. 있는지만 확인하는 견본이므로, JUnit이 테스트로 찾아 건너뛴 테스트로 집계하지 않게 {@code private}으로 둔다. */
    @SuppressWarnings("unused")
    private static class CoveredContractTest extends PaymentProviderContractTest {

        @Override
        protected String providerKey() {
            return "covered";
        }

        @Override
        protected PaymentProvider provider() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected Optional<URI> serverUri() {
            return Optional.empty();
        }

        @Override
        protected long requestCount() {
            return 0;
        }

        @Override
        protected Map<String, String> approve(PaymentBegin request, PaymentLaunch launch) {
            return Map.of();
        }

        @Override
        protected void loseNextResponse(String attemptRef) {
        }

        @Override
        protected List<String> secrets() {
            return List.of();
        }

        @Override
        protected Optional<String> amountParameter() {
            return Optional.empty();
        }
    }

    private static List<String> findProblems(Class<? extends PaymentProvider> type, String key) {
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            PaymentProvider provider = mock(type);
            when(provider.key()).thenReturn(key);
            context.registerBean("provider", PaymentProvider.class, () -> provider);
            context.refresh();
            return KaslContractCoverage.findProblems(context);
        }
    }

    @Nested
    @DisplayName("findProblems 테스트")
    class FindProblemsTest {

        @Test
        @DisplayName("사이트의 구현에 계약 테스트가 있으면 통과하고, 없으면 상속할 테스트를 알린다")
        void findProblems_siteProvider_requiresContract() {
            // When
            List<String> covered = findProblems(SiteProvider.class, "covered");
            List<String> missing = findProblems(SiteProvider.class, "missing");

            // Then
            assertThat(covered).isEmpty();
            assertThat(missing).singleElement()
                    .asString()
                    .contains("'missing'", "PaymentProviderContractTest를 상속하고 providerKey()가");
        }

        @Test
        @DisplayName("정기 결제를 지원하는 구현은 정기 결제의 계약 테스트도 있어야 한다")
        void findProblems_recurringProvider_requiresBothContracts() {
            // When
            List<String> problems = findProblems(SiteRecurringProvider.class, "covered");

            // Then
            assertThat(problems).singleElement()
                    .asString()
                    .contains("정기 결제를 지원하는", "'covered'", "RecurringPaymentProviderContractTest");
        }

        @Test
        @DisplayName("KASL의 구현(모의 결제)만 있으면 계약 테스트를 요구하지 않는다")
        void findProblems_frameworkProvider_requiresNothing() {
            // When
            List<String> problems = findProblems(PaymentProvider.class, "mock");

            // Then
            assertThat(problems).isEmpty();
        }
    }
}
