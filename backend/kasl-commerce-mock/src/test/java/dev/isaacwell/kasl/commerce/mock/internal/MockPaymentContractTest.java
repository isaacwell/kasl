package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.commerce.mock.testapp.MockTestApplication;
import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.PaymentProviderContractTest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.util.UriComponentsBuilder;

/** 모의 결제가 결제대행 업체 구현의 계약을 지킨다. */
@KaslIntegrationTest(classes = MockTestApplication.class)
class MockPaymentContractTest extends PaymentProviderContractTest {

    @Autowired
    private MockPaymentProvider provider;

    @Autowired
    private MockPaymentStore store;

    @Autowired
    private JdbcClient jdbcClient;

    @Override
    protected String providerKey() {
        return "mock";
    }

    @Override
    protected PaymentProvider provider() {
        return provider;
    }

    @Override
    protected Optional<URI> serverUri() {
        return Optional.empty();
    }

    @Override
    protected long requestCount() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.commerce_mock_payment")
                .query(Long.class)
                .single();
    }

    @Override
    protected Map<String, String> approve(PaymentBegin request, PaymentLaunch launch) {
        URI location = provider.choose(store.find(request.attemptRef())
                .orElseThrow(), MockScenario.APPROVE, 0, NextRefund.NORMAL, 0)
                .orElseThrow();
        return UriComponentsBuilder.fromUri(location)
                .build()
                .getQueryParams()
                .toSingleValueMap();
    }

    @Override
    protected void loseNextResponse(String attemptRef) {
        if (store.find(attemptRef)
                .orElseThrow()
                .status() == MockPayment.Status.PAID) {
            store.nextRefund(attemptRef, NextRefund.LOST);
            return;
        }
        jdbcClient.sql("UPDATE kasl.commerce_mock_payment SET scenario = 'RESPONSE_LOST' WHERE attempt_ref = :ref")
                .param("ref", attemptRef)
                .update();
    }

    @Override
    protected List<String> secrets() {
        return List.of(MockNoticeVerifier.DEVELOPMENT_SECRET);
    }

    @Override
    protected Optional<String> amountParameter() {
        return Optional.of(MockPaymentProvider.AMOUNT);
    }
}
