package dev.isaacwell.kasl.commerce.mock.internal.recurring;

import dev.isaacwell.kasl.commerce.mock.internal.MockNoticeVerifier;
import dev.isaacwell.kasl.commerce.mock.testapp.MockTestApplication;
import dev.isaacwell.kasl.commerce.payment.EnrollmentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.RecurringPaymentProviderContractTest;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.util.UriComponentsBuilder;

/** 모의 결제가 정기 결제를 지원하는 구현의 계약을 지킨다. */
@KaslIntegrationTest(classes = MockTestApplication.class)
class MockRecurringContractTest extends RecurringPaymentProviderContractTest {

    @Autowired
    private MockRecurringProvider provider;

    @Autowired
    private MockEnrollmentStore store;

    @Autowired
    private JdbcClient jdbcClient;

    @Override
    protected String providerKey() {
        return "mock";
    }

    @Override
    protected RecurringPaymentProvider provider() {
        return provider;
    }

    @Override
    protected Optional<URI> serverUri() {
        return Optional.empty();
    }

    @Override
    protected long requestCount() {
        return jdbcClient.sql("SELECT (SELECT count(*) FROM kasl.commerce_mock_enrollment)"
                + " + (SELECT count(*) FROM kasl.commerce_mock_payment)")
                .query(Long.class)
                .single();
    }

    @Override
    protected Map<String, String> approve(EnrollmentBegin request, PaymentLaunch launch) {
        URI location = provider.choose(store.find(request.enrollRef())
                .orElseThrow(), RecurringScenario.ENROLL, 0);
        return UriComponentsBuilder.fromUri(location)
                .build()
                .getQueryParams()
                .toSingleValueMap();
    }

    /** 등록의 참조 번호가 아니면 마지막에 등록한 결제 수단의 다음 결제다. */
    @Override
    protected void loseNextResponse(String reference) {
        MockEnrollment enrollment = store.find(reference)
                .orElse(null);
        jdbcClient.sql("""
                UPDATE kasl.commerce_mock_enrollment SET scenario = :scenario
                 WHERE id = coalesce(CAST(:id AS bigint), (SELECT max(id) FROM kasl.commerce_mock_enrollment))
                """)
                .param("scenario", (enrollment == null
                        ? RecurringScenario.CHARGE_LOST_PAID
                        : RecurringScenario.ENROLL_RESPONSE_LOST).name())
                .param("id", enrollment == null ? null : enrollment.id())
                .update();
    }

    @Override
    protected List<String> secrets() {
        return List.of(MockNoticeVerifier.DEVELOPMENT_SECRET);
    }
}
