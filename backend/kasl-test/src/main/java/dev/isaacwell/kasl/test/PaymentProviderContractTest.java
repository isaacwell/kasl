package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentBuyer;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentInquiry;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RefundOrder;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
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
 * 결제대행 업체 구현({@link PaymentProvider})의 계약 테스트. 구현마다 하나씩 상속해, 업체의 서버를 대신하는 테스트용 서버에 연결한 구현과 그 서버를 조작하는 메소드를 제공한다. 실제 업체의
 * 서버는 호출하지 않는다: 업체의 테스트 환경을 사용해도 결과가 달라지거나 응답의 유실을 재현할 수 없다.
 *
 * <pre>
 * class ExamplePaymentContractTest extends PaymentProviderContractTest {
 *     // providerKey(), provider(), serverUri(), requestCount(), approve(…), loseNextResponse(…), secrets()
 * }
 * </pre>
 *
 * <p>
 * 검사하는 것: 결제를 시작·확정·환급하는 요청이 반복되어도 한 번만 처리되는지, 금액이나 결제가 다른 복귀를 결제로 답하지 않는지, 결과를 알 수 없는 경우의 예외의 종류와 그 뒤의 조회, 일부 환급의 합계,
 * 이름과 전화번호가 없는 구매자, 최소 금액, 로그에 비밀 값과 구매자의 정보가 남지 않는지. 모듈은 구현의 답을 그대로 돈의 기록으로 사용하므로, 여기서 어긋나면 대금이 두 번 결제되거나 환급된다.
 */
@ExtendWith(OutputCaptureExtension.class)
public abstract class PaymentProviderContractTest {

    /** 테스트가 사용하는 금액. 최소 금액이 이보다 크면 최소 금액의 배수를 사용한다. */
    private static final long AMOUNT = 10_000;

    private static final String BUYER_NAME = "계약테스트구매자";

    private static final String BUYER_EMAIL = "contract-buyer-0199@example.com";

    /** 돌아갈 주소. 구현이 이 주소로 요청을 보내도 다른 프로그램에 도달하지 않게, 사용하지 않는 포트를 지정한다. */
    private static final String SITE = "http://localhost:1/payments/";

    private static final String RETURN_TOKEN = UUID.randomUUID()
            .toString();

    /**
     * 이 테스트가 검사하는 구현의 이름({@link PaymentProvider#key()}). 구현마다 계약 테스트가 있는지를 시작 계약 테스트({@link SiteStartupTest})가 이 값으로
     * 확인하므로, 테스트용 서버를 준비하기 전에도 돌려줄 수 있는 고정된 값이어야 한다.
     */
    protected abstract String providerKey();

    /** 테스트용 서버에 연결한 구현. */
    protected abstract PaymentProvider provider();

    /** 테스트용 서버의 주소. 외부 요청을 보내지 않는 구현이면 비어 있다. 이 PC의 주소가 아니면 테스트가 실패한다. */
    protected abstract Optional<URI> serverUri();

    /** 지금까지 구현이 업체에 보낸 요청의 수. 외부 요청을 보내지 않는 구현이면 만든 결제의 수를 돌려준다. */
    protected abstract long requestCount();

    /**
     * 구매자가 결제창에서 결제를 승인한 것으로 만들고, 결제창에서 돌아오는 요청의 값을 돌려준다.
     *
     * @param request
     *            결제를 시작한 요청
     * @param launch
     *            구현이 만든 결제창으로 가는 방법
     */
    protected abstract Map<String, String> approve(PaymentBegin request, PaymentLaunch launch);

    /** 이 결제의 다음 확정이나 환급을 업체가 처리한 뒤 응답을 보내지 않게 한다. {@link #approve} 뒤에 호출된다. */
    protected abstract void loseNextResponse(String attemptRef);

    /** 로그에 남으면 안 되는 비밀 값과, 테스트용 서버가 응답의 본문에만 넣는 값. */
    protected abstract List<String> secrets();

    /** 복귀 요청의 값에서 금액을 표시하는 이름. 금액을 보내지 않는 업체이면 비어 있다. */
    protected abstract Optional<String> amountParameter();

    private long amount() {
        return Math.max(AMOUNT, provider().minimumAmountWon() * 10);
    }

    private static PaymentBegin begin(long amountWon, boolean withPerson) {
        return new Begin("contract-" + UUID.randomUUID(), amountWon, withPerson
                ? new Buyer(Optional.of(BUYER_NAME), Optional.of(BUYER_EMAIL), Optional.of("010-0000-0199"))
                : new Buyer(Optional.empty(), Optional.empty(), Optional.empty()));
    }

    private static PaymentReturn returned(PaymentBegin request, Map<String, String> parameters) {
        Map<String, List<String>> values = new HashMap<>();
        parameters.forEach((name, value) -> values.put(name, List.of(value)));
        return new Returned(request.attemptRef(), request.amountWon(), "pay-" + request.attemptRef(), Map.copyOf(
                values));
    }

    /** 결제창을 열고 구매자가 승인한 뒤 돌아온 요청. */
    private PaymentReturn approved(PaymentBegin request) {
        return returned(request, approve(request, provider().begin(request)));
    }

    /** 결제된 요청. */
    private PaymentReturn paid() {
        PaymentReturn returned = approved(begin(amount(), true));
        assertThat(provider().complete(returned)
                .state()).isEqualTo(PaymentReport.State.PAID);
        return returned;
    }

    private PaymentReport inquire(PaymentReturn returned) {
        return provider().inquire(new Inquiry(returned.attemptRef(), provider().providerPaymentId(returned)));
    }

    private RefundOrder refund(PaymentReturn returned, long amountWon, long refundedWon, String key) {
        return new Refund(returned.attemptRef(), provider().providerPaymentId(returned), amountWon,
                amountWon == returned
                        .amountWon(),
                returned.amountWon() - refundedWon, key);
    }

    /** 응답을 받지 못한 요청: 선언한 제한 시간 안에 결과를 알 수 없다고 답해야 한다. */
    private void assertUnknown(ThrowingCallable call) {
        long started = System.nanoTime();
        assertThatThrownBy(call).isInstanceOfSatisfying(PaymentProviderException.class, e -> assertThat(e.kind())
                .isEqualTo(PaymentProviderException.Kind.UNKNOWN_RESULT));
        assertThat(Duration.ofNanos(System.nanoTime() - started)).as("응답을 받지 못한 호출이 끝나는 시간(callTimeout)")
                .isLessThanOrEqualTo(provider().callTimeout());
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
    @DisplayName("호출의 제한 시간을 선언하고 모듈이 정한 상한을 넘지 않는다")
    void callTimeout_isWithinLimit() {
        assertThat(provider().callTimeout()).isPositive()
                .isLessThanOrEqualTo(PaymentProvider.MAX_CALL_TIMEOUT);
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
    @DisplayName("같은 참조 번호로 결제창을 여러 번 열어도 결제는 하나이고, 확정한 결제의 참조 번호와 금액이 조회와 같다")
    void begin_repeated_makesOnePayment() {
        // Given
        PaymentBegin request = begin(amount(), true);
        provider().begin(request);

        // When
        PaymentReturn returned = approved(request);
        PaymentReport before = inquire(returned);
        PaymentReport completed = provider().complete(returned);
        PaymentReport inquired = inquire(returned);

        // Then
        assertThat(before.attemptRef()).isEqualTo(request.attemptRef());
        if (!provider().capabilities()
                .contains(PaymentCapability.CAPTURED_BEFORE_RETURN)) {
            assertThat(before.state()).as("확정하기 전의 상태")
                    .isNotEqualTo(PaymentReport.State.PAID);
        }
        for (PaymentReport report : List.of(completed, inquired)) {
            assertThat(report.state()).isEqualTo(PaymentReport.State.PAID);
            assertThat(report.attemptRef()).isEqualTo(request.attemptRef());
            assertThat(List.of(report.paidWon(), report.refundedWon())).containsExactly(request.amountWon(), 0L);
        }
        assertThat(inquired.providerPaymentId()).as("업체의 결제 번호")
                .isPresent()
                .isEqualTo(completed.providerPaymentId());
    }

    @Test
    @DisplayName("결제하지 않은 시도의 조회는 결제로 답하지 않는다")
    void inquire_unknownPayment_isNotPaid() {
        // Given
        String reference = "contract-" + UUID.randomUUID();

        // When
        PaymentReport report = provider().inquire(new Inquiry(reference, Optional.empty()));

        // Then
        assertThat(report.state()).isNotEqualTo(PaymentReport.State.PAID);
        assertThat(report.attemptRef()).isEqualTo(reference);
    }

    @Test
    @DisplayName("이름, 전자우편주소, 전화번호가 없는 구매자도 결제한다")
    void begin_buyerWithoutPersonalData_isPayable() {
        // When
        PaymentReport report = provider().complete(approved(begin(amount(), false)));

        // Then
        assertThat(report.state()).isEqualTo(PaymentReport.State.PAID);
    }

    @Test
    @DisplayName("최소 금액보다 적으면 업체를 호출하지 않고 조건에 맞지 않는 요청으로 거부한다")
    void begin_belowMinimum_isRefusedWithoutRequest() {
        // Given
        long minimum = provider().minimumAmountWon();
        assumeTrue(minimum > 1, "최소 금액이 1원인 구현입니다");
        long before = requestCount();

        // When & Then
        assertThatThrownBy(() -> provider().begin(begin(minimum - 1, true))).isInstanceOfSatisfying(
                PaymentProviderException.class, e -> assertThat(e.kind()).isEqualTo(
                        PaymentProviderException.Kind.INVALID_REQUEST));
        assertThat(requestCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("같은 요청 키로 확정을 다시 요청해도 한 번만 결제하고 같은 결과로 답한다")
    void complete_repeated_paysOnce() {
        // Given
        PaymentReturn returned = paid();

        // When
        PaymentReport again = provider().complete(returned);

        // Then
        assertThat(again.state()).isEqualTo(PaymentReport.State.PAID);
        assertThat(List.of(again.paidWon(), inquire(returned).paidWon())).containsOnly(returned.amountWon());
        assertThat(again.providerPaymentId()).isEqualTo(inquire(returned).providerPaymentId());
    }

    @Test
    @DisplayName("복귀한 요청의 금액이 주문의 금액과 다르면 확정하지 않는다")
    void complete_amountChanged_isNotPaid() {
        // Given
        String name = amountParameter().orElse(null);
        assumeTrue(name != null, "복귀 요청에 금액을 보내지 않는 업체입니다");
        PaymentBegin request = begin(amount(), true);
        Map<String, String> parameters = new HashMap<>(approve(request, provider().begin(request)));
        parameters.put(name, String.valueOf(request.amountWon() - 1));
        PaymentReturn returned = returned(request, parameters);

        // When
        PaymentReport report = provider().complete(returned);

        // Then
        assertThat(report.state()).isEqualTo(PaymentReport.State.FAILED);
        if (!provider().capabilities()
                .contains(PaymentCapability.CAPTURED_BEFORE_RETURN)) {
            assertThat(inquire(returned).state()).isNotEqualTo(PaymentReport.State.PAID);
        }
    }

    @Test
    @DisplayName("다른 결제의 값으로 돌아온 요청을 이 시도의 결제로 답하지 않는다")
    void complete_valuesOfOtherPayment_isNotPaid() {
        // Given
        PaymentBegin mine = begin(amount(), true);
        provider().begin(mine);
        PaymentBegin other = begin(amount(), true);
        Map<String, String> values = approve(other, provider().begin(other));

        // When
        PaymentReport report = provider().complete(returned(mine, values));

        // Then
        assertThat(report.state() == PaymentReport.State.PAID && report.attemptRef()
                .equals(mine.attemptRef())).as("다른 결제를 이 시도의 결제로 답했는지")
                .isFalse();
    }

    @Test
    @DisplayName("돌아온 요청은 항상 조회할 수 있다: 복귀의 값에 결제 번호가 있거나 참조 번호로 조회하는 기능을 선언한다")
    void providerPaymentId_returned_isInquirable() {
        // When
        PaymentReturn returned = approved(begin(amount(), true));

        // Then
        assertThat(provider().capabilities()
                .contains(PaymentCapability.INQUIRE_BY_ATTEMPT_REF)
                || provider().providerPaymentId(returned)
                        .isPresent())
                .isTrue();
    }

    @Test
    @DisplayName("업체가 확정한 뒤 응답을 받지 못하면 결과를 알 수 없다는 예외를 던지고, 조회는 결제로 답한다")
    void complete_responseLost_isUnknownAndInquirable() {
        // Given
        PaymentReturn returned = approved(begin(amount(), true));
        loseNextResponse(returned.attemptRef());

        // When & Then
        assertUnknown(() -> provider().complete(returned));
        assertThat(inquire(returned)).satisfies(report -> {
            assertThat(report.state()).isEqualTo(PaymentReport.State.PAID);
            assertThat(report.paidWon()).isEqualTo(returned.amountWon());
        });
    }

    @Test
    @DisplayName("전액 환급을 같은 요청 키로 다시 요청해도 한 번만 환급한다")
    void refund_repeated_refundsOnce() {
        // Given
        PaymentReturn returned = paid();
        RefundOrder order = refund(returned, returned.amountWon(), 0, "refund-" + UUID.randomUUID());

        // When
        provider().refund(order);
        provider().refund(order);

        // Then
        PaymentReport report = inquire(returned);
        assertThat(report.state()).as("환급한 결제의 상태")
                .isEqualTo(PaymentReport.State.PAID);
        assertThat(List.of(report.paidWon(), report.refundedWon())).containsOnly(returned.amountWon());
    }

    @Test
    @DisplayName("일부 환급을 같은 요청 키로 다시 요청하면 응답을 받았거나 받지 못했거나 한 번만 환급하고, 다른 키이면 따로 환급한다")
    void refund_partialRepeated_refundsOnce() {
        // Given
        assumeTrue(provider().capabilities()
                .contains(PaymentCapability.PARTIAL_REFUND), "일부 환급을 지원하지 않는 구현입니다");
        PaymentReturn returned = paid();
        long part = returned.amountWon() / 10 * 2;
        RefundOrder answered = refund(returned, part, 0, "refund-" + UUID.randomUUID());
        RefundOrder lost = refund(returned, part, part, "refund-" + UUID.randomUUID());

        // When
        provider().refund(answered);
        provider().refund(answered);
        long afterRepeat = inquire(returned).refundedWon();
        loseNextResponse(returned.attemptRef());
        assertUnknown(() -> provider().refund(lost));
        provider().refund(lost);

        // Then
        assertThat(afterRepeat).isEqualTo(part);
        assertThat(inquire(returned).refundedWon()).isEqualTo(part * 2);
    }

    @Test
    @DisplayName("나누어 환급하면 조회의 누적 환급액이 합계와 같고, 남은 금액을 넘는 환급은 거절한다")
    void refund_partial_accumulates() {
        // Given
        assumeTrue(provider().capabilities()
                .contains(PaymentCapability.PARTIAL_REFUND), "일부 환급을 지원하지 않는 구현입니다");
        PaymentReturn returned = paid();
        long first = returned.amountWon() / 10 * 3;
        long second = returned.amountWon() / 10 * 2;

        // When
        provider().refund(refund(returned, first, 0, "refund-" + UUID.randomUUID()));
        provider().refund(refund(returned, second, first, "refund-" + UUID.randomUUID()));

        // Then
        assertThat(inquire(returned).refundedWon()).isEqualTo(first + second);
        assertThatThrownBy(() -> provider().refund(refund(returned, returned.amountWon(), first + second, "refund-"
                + UUID.randomUUID()))).isInstanceOfSatisfying(PaymentProviderException.class, e -> assertThat(e.kind())
                        .isIn(PaymentProviderException.Kind.REJECTED, PaymentProviderException.Kind.INVALID_REQUEST));
        assertThat(inquire(returned).refundedWon()).isEqualTo(first + second);
    }

    @Test
    @DisplayName("업체가 환급한 뒤 응답을 받지 못하면 결과를 알 수 없다는 예외를 던지고, 같은 키로 다시 요청해도 한 번만 환급한다")
    void refund_responseLost_isUnknownAndRepeatable() {
        // Given
        PaymentReturn returned = paid();
        RefundOrder order = refund(returned, returned.amountWon(), 0, "refund-" + UUID.randomUUID());
        loseNextResponse(returned.attemptRef());

        // When & Then
        assertUnknown(() -> provider().refund(order));
        assertThat(inquire(returned).refundedWon()).isEqualTo(returned.amountWon());
        provider().refund(order);
        assertThat(inquire(returned).refundedWon()).isEqualTo(returned.amountWon());
    }

    @Test
    @DisplayName("결제, 응답의 유실, 환급을 거쳐도 로그에 비밀 값, 응답의 본문, 구매자의 정보, 복귀 주소의 토큰이 없다")
    void anyCall_logs_hideSecretsAndPersonalData(CapturedOutput output) {
        // Given
        PaymentReturn returned = approved(begin(amount(), true));
        loseNextResponse(returned.attemptRef());

        // When
        assertUnknown(() -> provider().complete(returned));
        inquire(returned);
        provider().refund(refund(returned, returned.amountWon(), 0, "refund-" + UUID.randomUUID()));

        // Then
        List<String> hidden = new ArrayList<>(secrets());
        hidden.addAll(List.of(BUYER_NAME, BUYER_EMAIL, RETURN_TOKEN));
        assertThat(hidden).noneMatch(output.getAll()::contains);
    }

    private record Buyer(Optional<String> name, Optional<String> email,
            Optional<String> phone) implements PaymentBuyer {
    }

    private record Begin(String attemptRef, long amountWon, PaymentBuyer buyer) implements PaymentBegin {

        @Override
        public String title() {
            return "계약 테스트 상품";
        }

        @Override
        public Optional<String> servicePeriod() {
            return Optional.empty();
        }

        @Override
        public URI returnUrl() {
            return URI.create(SITE + RETURN_TOKEN + "/return");
        }

        @Override
        public URI cancelUrl() {
            return URI.create(SITE + RETURN_TOKEN + "/cancel");
        }

        @Override
        public Locale locale() {
            return Locale.KOREAN;
        }

        @Override
        public Set<PaymentMethodKind> methods() {
            return Set.of(PaymentMethodKind.values());
        }
    }

    private record Returned(String attemptRef, long amountWon, String requestKey,
            Map<String, List<String>> parameters) implements PaymentReturn {
    }

    private record Inquiry(String attemptRef, Optional<String> providerPaymentId) implements PaymentInquiry {

        @Override
        public PaymentOrigin origin() {
            return PaymentOrigin.CHECKOUT;
        }
    }

    private record Refund(String attemptRef, Optional<String> providerPaymentId, long amountWon, boolean whole,
            long refundableBeforeWon, String requestKey) implements RefundOrder {

        @Override
        public PaymentOrigin origin() {
            return PaymentOrigin.CHECKOUT;
        }

        @Override
        public String reason() {
            return "계약 테스트";
        }
    }
}
