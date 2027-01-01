package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.payment.EnrollmentBegin;
import dev.isaacwell.kasl.commerce.payment.EnrollmentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentBuyer;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentInquiry;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RecurringCharge;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 정기 결제를 지원하는 결제대행 업체 구현({@link RecurringPaymentProvider})의 계약 테스트. 구매자가 직접 하는 결제와 환급은
 * {@link PaymentProviderContractTest}가 검사하므로 두 테스트를 모두 상속한다. 실제 업체의 서버는 호출하지 않고, 이 PC에 있는 테스트용 서버에 연결한다.
 *
 * <pre>
 * class ExampleRecurringContractTest extends RecurringPaymentProviderContractTest {
 *     // providerKey(), provider(), serverUri(), requestCount(), approve(…), loseNextResponse(…), secrets()
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것: 등록이 대금을 확정하지 않는지, 등록과 결제의 요청이 반복되어도 한 번만 처리되는지, 응답을 받지 못한 결제를 참조 번호로 조회할 수 있는지, 사용한 적이 없는 참조 번호에 결제가 없다고
 * 답하는지, 폐기한 식별값의 결제 거부, 이미 폐기한 식별값의 폐기, 최소 금액, 로그에 식별값과 비밀 값이 남지 않는지. 구매자가 화면을 보지 않는 결제라, 여기서 어긋나면 구매자가 모르게 두 번 결제되거나
 * 해지한 뒤에 결제된다.
 */
@ExtendWith(OutputCaptureExtension.class)
public abstract class RecurringPaymentProviderContractTest {

    /** 테스트가 사용하는 금액. 최소 금액이 이보다 크면 최소 금액의 배수를 사용한다. */
    private static final long AMOUNT = 9_900;

    private static final String BUYER_NAME = "정기계약테스트구매자";

    private static final String BUYER_EMAIL = "contract-recurring-0199@example.com";

    /** 돌아갈 주소. 구현이 이 주소로 요청을 보내도 다른 프로그램에 도달하지 않게, 사용하지 않는 포트를 지정한다. */
    private static final String SITE = "http://localhost:1/enrollments/";

    private static final String RETURN_PATH = "contract-enroll-0199";

    private static final int REFERENCE_LENGTH = 24;

    /**
     * 이 테스트가 검사하는 구현의 이름({@link RecurringPaymentProvider#key()}). 구현마다 계약 테스트가 있는지를 시작 계약 테스트({@link SiteStartupTest})가
     * 이 값으로 확인하므로, 테스트용 서버를 준비하기 전에도 돌려줄 수 있는 고정된 값이어야 한다.
     */
    protected abstract String providerKey();

    /** 테스트용 서버에 연결한 구현. */
    protected abstract RecurringPaymentProvider provider();

    /** 테스트용 서버의 주소. 외부 요청을 보내지 않는 구현이면 비어 있다. 이 PC의 주소가 아니면 테스트가 실패한다. */
    protected abstract Optional<URI> serverUri();

    /** 지금까지 구현이 업체에 보낸 요청의 수. 외부 요청을 보내지 않는 구현이면 만든 등록과 결제의 수를 돌려준다. */
    protected abstract long requestCount();

    /**
     * 구매자가 등록 창에서 결제 수단을 등록한 것으로 만들고, 등록 창에서 돌아오는 요청의 값을 돌려준다.
     *
     * @param request
     *            등록을 시작한 요청
     * @param launch
     *            구현이 만든 등록 창으로 가는 방법
     */
    protected abstract Map<String, String> approve(EnrollmentBegin request, PaymentLaunch launch);

    /**
     * 다음 결제나 식별값 발급을 업체가 처리한 뒤 응답을 보내지 않게 한다.
     *
     * @param reference
     *            결제 시도나 등록의 참조 번호
     */
    protected abstract void loseNextResponse(String reference);

    /** 로그에 남으면 안 되는 비밀 값과, 테스트용 서버가 응답의 본문에만 넣는 값. 식별값은 테스트가 따로 확인한다. */
    protected abstract List<String> secrets();

    private long amount() {
        return Math.max(AMOUNT, provider().minimumAmountWon() * 10);
    }

    private static String reference() {
        return UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, REFERENCE_LENGTH)
                .toUpperCase(Locale.ROOT);
    }

    /** 등록 창에서 등록하고 돌아온 요청. */
    private PaymentReturn approved() {
        EnrollmentBegin request = new Begin(reference(), amount());
        Map<String, List<String>> values = new HashMap<>();
        approve(request, provider().beginEnrollment(request)).forEach((name, value) -> values.put(name, List.of(
                value)));
        return new Returned(request.enrollRef(), request.amountWon(), "enroll-" + request.enrollRef(), Map.copyOf(
                values));
    }

    private static StoredCredential credential(EnrollmentReport report) {
        assertThat(report.credential()).as("발급한 식별값")
                .isPresent();
        return report.credential()
                .orElseThrow();
    }

    private StoredCredential enrolled() {
        return credential(provider().completeEnrollment(approved()));
    }

    private static RecurringCharge charge(StoredCredential credential, long amountWon) {
        String reference = reference();
        return new Charge(reference, amountWon, "charge-" + reference, credential);
    }

    private PaymentReport inquire(RecurringCharge charge) {
        return provider().inquire(new Inquiry(charge.attemptRef()));
    }

    private static void assertUnknown(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(PaymentProviderException.class, e -> assertThat(e.kind())
                .isEqualTo(PaymentProviderException.Kind.UNKNOWN_RESULT));
    }

    @Test
    @DisplayName("계약 테스트에 적은 이름이 구현의 이름과 같다")
    void key_contract_matchesProviderKey() {
        // When
        String key = provider().key();

        // Then
        assertThat(key).isEqualTo(providerKey());
    }

    @Test
    @DisplayName("업체를 대신하는 서버는 이 PC에 있다")
    void serverUri_isLoopback() throws UnknownHostException {
        URI server = serverUri().orElse(null);
        if (server != null) {
            assertThat(InetAddress.getByName(server.getHost())
                    .isLoopbackAddress()).as("업체의 서버를 호출하지 않습니다: %s", server)
                    .isTrue();
        }
    }

    @Test
    @DisplayName("참조 번호로 조회하는 기능을 선언한다: 서버가 요청한 결제는 돌아오는 요청이 없어 다른 방법으로 결과를 확인할 수 없다")
    void capabilities_inquireByAttemptRef_isDeclared() {
        assertThat(provider().capabilities()).contains(PaymentCapability.INQUIRE_BY_ATTEMPT_REF);
    }

    @Test
    @DisplayName("같은 참조 번호로 등록 창을 여러 번 열어도 등록할 수 있고, 등록만으로는 결제되지 않는다")
    void beginEnrollment_repeated_enrollsWithoutPayment() {
        // Given
        EnrollmentBegin request = new Begin(reference(), amount());
        provider().beginEnrollment(request);
        Map<String, List<String>> values = new HashMap<>();
        approve(request, provider().beginEnrollment(request)).forEach((name, value) -> values.put(name, List.of(
                value)));

        // When
        EnrollmentReport report = provider().completeEnrollment(new Returned(request.enrollRef(), request.amountWon(),
                "enroll-" + request.enrollRef(), Map.copyOf(values)));

        // Then
        credential(report);
        assertThat(report.enrollRef()).as("업체가 응답에 돌려준 등록의 참조 번호")
                .isEqualTo(request.enrollRef());
        assertThat(report.displayLabel()).as("구매자에게 표시할 이름")
                .isPresent();
        assertThat(provider().inquire(new Inquiry(request.enrollRef()))
                .state()).isNotEqualTo(PaymentReport.State.PAID);
    }

    @Test
    @DisplayName("같은 요청 키로 등록을 다시 마치면 같은 식별값을 돌려준다")
    void completeEnrollment_repeated_returnsSameCredential() {
        // Given
        PaymentReturn returned = approved();

        // When
        StoredCredential first = credential(provider().completeEnrollment(returned));
        StoredCredential second = credential(provider().completeEnrollment(returned));

        // Then
        assertThat(second.value()
                .equals(first.value())).as("같은 식별값인지")
                .isTrue();
    }

    @Test
    @DisplayName("업체가 식별값을 발급한 뒤 응답을 받지 못하면 결과를 알 수 없다는 예외를 던지고, 다시 요청하면 결제할 수 있는 식별값을 받는다")
    void completeEnrollment_responseLost_isUnknownAndRepeatable() {
        // Given
        PaymentReturn returned = approved();
        loseNextResponse(returned.attemptRef());

        // When & Then
        assertUnknown(() -> provider().completeEnrollment(returned));
        StoredCredential credential = credential(provider().completeEnrollment(returned));
        assertThat(provider().charge(charge(credential, amount()))
                .state()).isEqualTo(PaymentReport.State.PAID);
    }

    @Test
    @DisplayName("같은 요청 키로 결제를 다시 요청해도 한 번만 결제하고, 참조 번호로 조회한 결과가 같다")
    void charge_repeated_paysOnce() {
        // Given
        RecurringCharge charge = charge(enrolled(), amount());

        // When
        PaymentReport first = provider().charge(charge);
        PaymentReport second = provider().charge(charge);
        PaymentReport inquired = inquire(charge);

        // Then
        for (PaymentReport report : List.of(first, second, inquired)) {
            assertThat(report.state()).isEqualTo(PaymentReport.State.PAID);
            assertThat(report.attemptRef()).isEqualTo(charge.attemptRef());
            assertThat(List.of(report.paidWon(), report.refundedWon())).containsExactly(charge.amountWon(), 0L);
            assertThat(report.providerPaymentId()).as("업체의 결제 번호")
                    .isPresent()
                    .isEqualTo(first.providerPaymentId());
        }
    }

    @Test
    @DisplayName("저장한 결제 수단 하나로 회차마다 따로 결제한다")
    void charge_twoCycles_makesTwoPayments() {
        // Given
        StoredCredential credential = enrolled();

        // When
        PaymentReport first = provider().charge(charge(credential, amount()));
        PaymentReport second = provider().charge(charge(credential, amount()));

        // Then
        assertThat(List.of(first.state(), second.state())).containsOnly(PaymentReport.State.PAID);
        assertThat(second.providerPaymentId()).isNotEqualTo(first.providerPaymentId());
    }

    @Test
    @DisplayName("업체가 결제한 뒤 응답을 받지 못하면 결과를 알 수 없다는 예외를 던지고, 참조 번호의 조회는 결제로 답한다")
    void charge_responseLost_isUnknownAndInquirable() {
        // Given
        RecurringCharge charge = charge(enrolled(), amount());
        loseNextResponse(charge.attemptRef());

        // When & Then
        assertUnknown(() -> provider().charge(charge));
        PaymentReport report = inquire(charge);
        assertThat(report.state()).isEqualTo(PaymentReport.State.PAID);
        assertThat(report.paidWon()).isEqualTo(charge.amountWon());
    }

    @Test
    @DisplayName("사용한 적이 없는 참조 번호를 조회하면 결제가 없다고 답한다: 회차를 결제하기 전에 이미 결제한 회차인지 확인하는 방법이다")
    void inquire_unusedReference_isNotFound() {
        // Given: 같은 결제 수단의 다른 결제가 있어도 그 결제로 답하지 않는다
        StoredCredential credential = enrolled();
        provider().charge(charge(credential, amount()));

        // When
        PaymentReport report = inquire(charge(credential, amount()));

        // Then
        assertThat(report.state()).isEqualTo(PaymentReport.State.NOT_FOUND);
    }

    @Test
    @DisplayName("폐기한 식별값으로는 결제하지 않고, 이미 폐기한 식별값을 다시 폐기해도 예외가 없다")
    void revoke_thenCharge_isRefused() {
        // Given
        StoredCredential credential = enrolled();
        provider().revoke(credential);
        RecurringCharge charge = charge(credential, amount());

        // When & Then
        assertThatCode(() -> provider().revoke(credential)).doesNotThrowAnyException();
        assertNotPaid(charge);
        assertThat(inquire(charge).state()).isNotEqualTo(PaymentReport.State.PAID);
    }

    /** 거절은 실패로 답하는 것이 규칙이지만, 업체가 요청 자체를 거부하는 구현도 결제하지 않는 것은 같다. */
    private void assertNotPaid(RecurringCharge charge) {
        try {
            assertThat(provider().charge(charge)
                    .state()).isEqualTo(PaymentReport.State.FAILED);
        } catch (PaymentProviderException e) {
            assertThat(e.kind()).isIn(PaymentProviderException.Kind.REJECTED,
                    PaymentProviderException.Kind.INVALID_REQUEST);
        }
    }

    @Test
    @DisplayName("최소 금액보다 적으면 업체를 호출하지 않고 조건에 맞지 않는 요청으로 거부한다")
    void charge_belowMinimum_isRefusedWithoutRequest() {
        // Given
        long minimum = provider().minimumAmountWon();
        assumeTrue(minimum > 1, "최소 금액이 1원인 구현입니다");
        StoredCredential credential = enrolled();
        long before = requestCount();

        // When & Then
        assertThatThrownBy(() -> provider().charge(charge(credential, minimum - 1))).isInstanceOfSatisfying(
                PaymentProviderException.class, e -> assertThat(e.kind()).isEqualTo(
                        PaymentProviderException.Kind.INVALID_REQUEST));
        assertThat(requestCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("등록, 결제, 응답의 유실, 폐기를 거쳐도 로그에 식별값, 비밀 값, 구매자의 정보, 복귀 주소의 토큰이 없다")
    void anyCall_logs_hideCredentialAndPersonalData(CapturedOutput output) {
        // Given
        StoredCredential credential = enrolled();
        RecurringCharge charge = charge(credential, amount());
        loseNextResponse(charge.attemptRef());

        // When
        assertUnknown(() -> provider().charge(charge));
        inquire(charge);
        provider().revoke(credential);

        // Then
        List<String> hidden = new ArrayList<>(secrets());
        hidden.addAll(List.of(credential.value(), BUYER_NAME, BUYER_EMAIL, RETURN_PATH));
        assertThat(hidden.stream()
                .filter(output.getAll()::contains)
                .count()).as("로그에 있는 비밀 값의 수")
                .isZero();
    }

    private record Buyer() implements PaymentBuyer {

        @Override
        public Optional<String> name() {
            return Optional.of(BUYER_NAME);
        }

        @Override
        public Optional<String> email() {
            return Optional.of(BUYER_EMAIL);
        }

        @Override
        public Optional<String> phone() {
            return Optional.empty();
        }
    }

    private record Begin(String enrollRef, long amountWon) implements EnrollmentBegin {

        @Override
        public String title() {
            return "계약 테스트 이용권";
        }

        @Override
        public CycleUnit cycleUnit() {
            return CycleUnit.MONTH;
        }

        @Override
        public int cycleCount() {
            return 1;
        }

        @Override
        public URI returnUrl() {
            return URI.create(SITE + RETURN_PATH + "/return");
        }

        @Override
        public URI cancelUrl() {
            return URI.create(SITE + RETURN_PATH + "/cancel");
        }

        @Override
        public Locale locale() {
            return Locale.KOREAN;
        }

        @Override
        public Set<PaymentMethodKind> methods() {
            return Set.of(PaymentMethodKind.values());
        }

        @Override
        public PaymentBuyer buyer() {
            return new Buyer();
        }
    }

    private record Returned(String attemptRef, long amountWon, String requestKey,
            Map<String, List<String>> parameters) implements PaymentReturn {
    }

    private record Charge(String attemptRef, long amountWon, String requestKey,
            StoredCredential credential) implements RecurringCharge {

        @Override
        public String title() {
            return "계약 테스트 이용권";
        }

        @Override
        public Optional<String> servicePeriod() {
            return Optional.of("2026-01-01 ~ 2026-01-31");
        }

        @Override
        public PaymentBuyer buyer() {
            return new Buyer();
        }
    }

    private record Inquiry(String attemptRef) implements PaymentInquiry {

        @Override
        public Optional<String> providerPaymentId() {
            return Optional.empty();
        }

        @Override
        public PaymentOrigin origin() {
            return PaymentOrigin.RECURRING;
        }
    }
}
