package dev.isaacwell.kasl.commerce.mock.internal.recurring;

import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.mock.internal.MockPayment;
import dev.isaacwell.kasl.commerce.mock.internal.MockScenario;
import dev.isaacwell.kasl.commerce.payment.EnrollmentBegin;
import dev.isaacwell.kasl.commerce.payment.RecurringCharge;
import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 모의 결제의 등록과, 저장한 결제 수단으로 한 결제의 저장. */
public class MockEnrollmentStore {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public MockEnrollmentStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 등록 창을 연다. 같은 참조 번호로 다시 열면 이미 있는 등록을 사용한다. */
    MockEnrollment open(EnrollmentBegin request, String enrollKey, String windowKey, String credential, Instant now) {
        jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_mock_enrollment (enroll_ref, enroll_key, window_key, credential, title, amount,
                            cycle_unit, cycle_count, return_url, cancel_url, status, created_at)
                        VALUES (:reference, :enrollKey, :windowKey, :credential, :title, :amount, :unit, :count, :returnUrl,
                            :cancelUrl, 'READY', :now)
                        ON CONFLICT (enroll_ref) DO NOTHING
                        """)
                .param("reference", request.enrollRef())
                .param("enrollKey", enrollKey)
                .param("windowKey", windowKey)
                .param("credential", credential)
                .param("title", request.title())
                .param("amount", request.amountWon())
                .param("unit", request.cycleUnit()
                        .name())
                .param("count", request.cycleCount())
                .param("returnUrl", request.returnUrl()
                        .toString())
                .param("cancelUrl", request.cancelUrl()
                        .toString())
                .param("now", timestamp(now))
                .update();
        return find(request.enrollRef()).orElseThrow();
    }

    /** 참조 번호의 등록. */
    public Optional<MockEnrollment> find(String enrollRef) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_mock_enrollment WHERE enroll_ref = :reference")
                .param("reference", enrollRef)
                .query(MockEnrollmentStore::of)
                .optional();
    }

    /** 참조 번호의 등록을 잠근다. */
    Optional<MockEnrollment> lock(String enrollRef) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_mock_enrollment WHERE enroll_ref = :reference FOR UPDATE")
                .param("reference", enrollRef)
                .query(MockEnrollmentStore::of)
                .optional();
    }

    /** 식별값의 등록을 잠근다. */
    Optional<MockEnrollment> lockByCredential(String credential) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_mock_enrollment WHERE credential = :credential FOR UPDATE")
                .param("credential", credential)
                .query(MockEnrollmentStore::of)
                .optional();
    }

    /** 등록 창 주소의 등록. */
    Optional<MockEnrollment> findByWindow(String windowKey) {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_mock_enrollment WHERE window_key = :window")
                .param("window", windowKey)
                .query(MockEnrollmentStore::of)
                .optional();
    }

    /** 구매자가 등록 창에서 선택한 결과를 저장한다. */
    void choose(long id, MockEnrollment.Status status, RecurringScenario scenario, int skipCharges) {
        jdbcClient.sql("""
                UPDATE kasl.commerce_mock_enrollment SET status = :status, scenario = :scenario, skip_charges = :skip
                 WHERE id = :id
                """)
                .param("id", id)
                .param("status", status.name())
                .param("scenario", scenario.name())
                .param("skip", skipCharges)
                .update();
    }

    /** 정상으로 처리할 결제 하나를 처리했다. */
    void consumeSkip(long id) {
        jdbcClient.sql("UPDATE kasl.commerce_mock_enrollment SET skip_charges = skip_charges - 1 WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 한 번만 적용하는 결과를 적용했다. */
    void markUsed(long id) {
        jdbcClient.sql("UPDATE kasl.commerce_mock_enrollment SET scenario_used = true WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 식별값을 폐기한다. */
    void revoke(long id) {
        jdbcClient.sql("UPDATE kasl.commerce_mock_enrollment SET status = 'REVOKED' WHERE id = :id")
                .param("id", id)
                .update();
    }

    /**
     * 저장한 결제 수단으로 한 결제를 저장한다. 구매자가 직접 하는 결제와 같은 표에 저장하므로 조회와 환급이 같다. 결제창이 없어 돌아갈 주소가 비어 있다.
     *
     * @param charge
     *            요청
     * @param paymentKey
     *            결제 번호
     * @param windowKey
     *            사용하지 않는 결제창의 주소 값
     * @param approvalNumber
     *            승인 번호. 거절이면 null
     * @param now
     *            처리한 때
     */
    void insertCharge(RecurringCharge charge, String paymentKey, String windowKey, @Nullable String approvalNumber,
            Instant now) {
        boolean paid = approvalNumber != null;
        jdbcClient.sql("""
                INSERT INTO kasl.commerce_mock_payment (attempt_ref, payment_key, window_key, title, amount, return_url,
                    cancel_url, status, scenario, captured_amount, installment_months, approval_number, approved_at,
                    created_at)
                VALUES (:reference, :paymentKey, :windowKey, :title, :amount, '', '', :status, :scenario,
                    CAST(:captured AS bigint), 0, CAST(:approval AS text), CAST(:approvedAt AS timestamptz), :now)
                """)
                .param("reference", charge.attemptRef())
                .param("paymentKey", paymentKey)
                .param("windowKey", windowKey)
                .param("title", charge.title())
                .param("amount", charge.amountWon())
                .param("status", (paid ? MockPayment.Status.PAID : MockPayment.Status.DECLINED).name())
                .param("scenario", (paid ? MockScenario.APPROVE : MockScenario.DECLINED_BALANCE).name())
                .param("captured", paid ? charge.amountWon() : null)
                .param("approval", approvalNumber)
                .param("approvedAt", paid ? timestamp(now) : null)
                .param("now", timestamp(now))
                .update();
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static MockEnrollment of(ResultSet result, int rowNumber) throws SQLException {
        String scenario = result.getString("scenario");
        return new MockEnrollment(result.getLong("id"), result.getString("enroll_ref"), result.getString("enroll_key"),
                result.getString("window_key"), result.getString("credential"), result.getString("title"), result
                        .getLong("amount"),
                CycleUnit.valueOf(result.getString("cycle_unit")), result.getInt(
                        "cycle_count"),
                URI.create(result.getString("return_url")), URI.create(result.getString(
                        "cancel_url")),
                MockEnrollment.Status.valueOf(result.getString("status")), scenario == null
                        ? null
                        : RecurringScenario.valueOf(scenario),
                result.getInt("skip_charges"), result.getBoolean(
                        "scenario_used"));
    }
}
