package dev.isaacwell.kasl.commerce.mock.internal;

import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

/** 모의 결제의 저장. */
public class MockPaymentStore {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public MockPaymentStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 결제창을 연다. 같은 참조 번호로 다시 열면 이미 있는 결제를 사용한다. */
    MockPayment open(PaymentBegin request, String paymentKey, String windowKey, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.commerce_mock_payment (attempt_ref, payment_key, window_key, title, amount, return_url,
                    cancel_url, status, created_at)
                VALUES (:reference, :paymentKey, :windowKey, :title, :amount, :returnUrl, :cancelUrl, 'READY', :now)
                ON CONFLICT (attempt_ref) DO NOTHING
                """)
                .param("reference", request.attemptRef())
                .param("paymentKey", paymentKey)
                .param("windowKey", windowKey)
                .param("title", request.title())
                .param("amount", request.amountWon())
                .param("returnUrl", request.returnUrl()
                        .toString())
                .param("cancelUrl", request.cancelUrl()
                        .toString())
                .param("now", timestamp(now))
                .update();
        return find(request.attemptRef()).orElseThrow();
    }

    /** 참조 번호의 결제. */
    public Optional<MockPayment> find(String attemptRef) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_mock_payment WHERE attempt_ref = :reference")
                .param("reference", attemptRef)
                .query(MockPaymentStore::of)
                .optional();
    }

    /** 참조 번호의 결제를 잠근다. */
    Optional<MockPayment> lock(String attemptRef) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_mock_payment WHERE attempt_ref = :reference FOR UPDATE")
                .param("reference", attemptRef)
                .query(MockPaymentStore::of)
                .optional();
    }

    /** 결제창 주소의 결제. */
    Optional<MockPayment> findByWindow(String windowKey) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_mock_payment WHERE window_key = :window")
                .param("window", windowKey)
                .query(MockPaymentStore::of)
                .optional();
    }

    /** 구매자가 결제창에서 선택한 결과를 저장한다. */
    void choose(String attemptRef, MockPayment.Status status, MockScenario scenario, int installmentMonths,
            NextRefund nextRefund, int noticeDelaySeconds) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_mock_payment
                   SET status = :status, scenario = :scenario, installment_months = :months, next_refund = :refund,
                       notice_delay_seconds = :delay, site_failure = :siteFailure
                 WHERE attempt_ref = :reference
                """)
                .param("reference", attemptRef)
                .param("status", status.name())
                .param("scenario", scenario.name())
                .param("months", installmentMonths)
                .param("refund", nextRefund.name())
                .param("delay", noticeDelaySeconds)
                .param("siteFailure", scenario == MockScenario.SITE_FAILURE)
                .update();
    }

    /** 대금을 확정한다. */
    void capture(String attemptRef, long amountWon, String approvalNumber, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_mock_payment
                   SET status = 'PAID', captured_amount = :amount, approval_number = :approval, approved_at = :now
                 WHERE attempt_ref = :reference
                """)
                .param("reference", attemptRef)
                .param("amount", amountWon)
                .param("approval", approvalNumber)
                .param("now", timestamp(now))
                .update();
    }

    /** 다음 환급의 결과를 지정한다. */
    public void nextRefund(String attemptRef, NextRefund next) {
        jdbcClient.sql("UPDATE kasl.commerce_mock_payment SET next_refund = :next WHERE attempt_ref = :reference")
                .param("reference", attemptRef)
                .param("next", next.name())
                .update();
    }

    /** 환급을 추가한다. */
    void addRefund(MockPayment payment, MockPayment.Refund refund) {
        List<MockPayment.Refund> refunds = new ArrayList<>(payment.refunds());
        refunds.add(refund);
        jdbcClient.sql("""
                UPDATE kasl.commerce_mock_payment SET refunds = CAST(:refunds AS jsonb) WHERE attempt_ref = :reference
                """)
                .param("reference", payment.attemptRef())
                .param("refunds", JSON.writeValueAsString(refunds))
                .update();
    }

    /** 이 주문의 처리를 실패하게 선택했으면 선택을 지우고 참을 돌려준다. */
    boolean takeSiteFailure(long orderId) {
        return jdbcClient.sql("""
                UPDATE kasl.commerce_mock_payment m SET site_failure = false
                  FROM kasl.commerce_payment p
                 WHERE p.attempt_ref = m.attempt_ref AND p.order_id = :order AND p.status = 'PAID' AND m.site_failure
                """)
                .param("order", orderId)
                .update() > 0;
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static MockPayment of(ResultSet result, int rowNumber) throws SQLException {
        String scenario = result.getString("scenario");
        OffsetDateTime approvedAt = result.getObject("approved_at", OffsetDateTime.class);
        return new MockPayment(result.getString("attempt_ref"), result.getString("payment_key"), result.getString(
                "window_key"), result.getString("title"), result.getLong("amount"),
                URI.create(result.getString(
                        "return_url")),
                URI.create(result.getString("cancel_url")), MockPayment.Status.valueOf(result
                        .getString("status")),
                scenario == null ? null : MockScenario.valueOf(scenario), result
                        .getLong("captured_amount"),
                result.getObject("installment_months",
                        Integer.class),
                result.getString("approval_number"), approvedAt == null
                        ? null
                        : approvedAt.toInstant(),
                NextRefund.valueOf(result.getString(
                        "next_refund")),
                List.of(JSON.readValue(result
                        .getString("refunds"),
                        MockPayment.Refund[].class)),
                result.getInt(
                        "notice_delay_seconds"));
    }
}
