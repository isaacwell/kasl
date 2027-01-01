package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.commerce.payment.BuyerField;
import dev.isaacwell.kasl.commerce.payment.EnrollmentBegin;
import dev.isaacwell.kasl.commerce.payment.EnrollmentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentBridge;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentFailure;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentInquiry;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RecurringCharge;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.commerce.payment.RefundOrder;
import dev.isaacwell.kasl.commerce.payment.RefundReport;
import dev.isaacwell.kasl.commerce.payment.ReturnedFailure;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * 메모리에 결제를 기록하는 업체. 테스트가 기능의 선언과 다음 요청의 결과를 지정한다. 업체가 처리한 뒤 응답만 유실되는 경우를 만들 수 있다.
 */
final class FakePaymentProvider implements RecurringPaymentProvider {

    static final String KEY = "fake";

    static final Duration WINDOW = Duration.ofMinutes(30);

    /** 업체가 알고 있는 결제. */
    static final class Payment {

        private final String providerId;

        private final long amountWon;

        /** 환급한 순서대로 담는다. 테스트가 기다리며 조회하는 동안 환급을 요청하는 스레드가 추가할 수 있다. */
        private final Map<String, Long> refunds = Collections.synchronizedMap(new LinkedHashMap<>());

        Payment(String providerId, long amountWon) {
            this.providerId = providerId;
            this.amountWon = amountWon;
        }

        long refundedWon() {
            synchronized (refunds) {
                return refunds.values()
                        .stream()
                        .mapToLong(Long::longValue)
                        .sum();
            }
        }
    }

    private final Map<String, Payment> payments = new ConcurrentHashMap<>();

    private final List<String> calls = new CopyOnWriteArrayList<>();

    private final AtomicReference<Set<PaymentCapability>> capabilities = new AtomicReference<>();

    private final AtomicReference<@Nullable Function<PaymentReturn, PaymentReport>> nextComplete = new AtomicReference<>();

    private final AtomicReference<@Nullable Function<RecurringCharge, PaymentReport>> nextCharge = new AtomicReference<>();

    private final AtomicReference<@Nullable Function<RefundOrder, RefundReport>> nextRefund = new AtomicReference<>();

    private final AtomicReference<@Nullable RuntimeException> inquiryFailure = new AtomicReference<>();

    private final AtomicReference<@Nullable Runnable> duringInquiry = new AtomicReference<>();

    private final AtomicReference<@Nullable Runnable> beforeInquiry = new AtomicReference<>();

    private final AtomicReference<@Nullable Long> payOnInquiry = new AtomicReference<>();

    private final AtomicReference<PaymentReport.State> unpaidState = new AtomicReference<>();

    private final AtomicReference<@Nullable PaymentBegin> lastBegin = new AtomicReference<>();

    private final AtomicReference<@Nullable RuntimeException> beginFailure = new AtomicReference<>();

    private final AtomicReference<@Nullable Instant> refundedAt = new AtomicReference<>();

    private final AtomicReference<Boolean> bridged = new AtomicReference<>(false);

    /** 등록의 참조 번호마다 발급한 식별값. */
    private final Map<String, String> credentials = new ConcurrentHashMap<>();

    private final Set<String> revoked = ConcurrentHashMap.newKeySet();

    private final AtomicReference<@Nullable Function<PaymentReturn, EnrollmentReport>> nextEnrollment = new AtomicReference<>();

    private final AtomicReference<@Nullable RuntimeException> revokeFailure = new AtomicReference<>();

    private final AtomicReference<Boolean> declining = new AtomicReference<>(false);

    /** 결제 창을 열었거나 결제를 요청받은 참조 번호. */
    private final Set<String> known = ConcurrentHashMap.newKeySet();

    private final Set<String> declined = ConcurrentHashMap.newKeySet();

    FakePaymentProvider() {
        reset();
    }

    void reset() {
        payments.clear();
        calls.clear();
        capabilities.set(Set.of(PaymentCapability.PARTIAL_REFUND, PaymentCapability.INQUIRE_BY_ATTEMPT_REF));
        nextComplete.set(null);
        nextCharge.set(null);
        nextRefund.set(null);
        inquiryFailure.set(null);
        duringInquiry.set(null);
        beforeInquiry.set(null);
        payOnInquiry.set(null);
        unpaidState.set(PaymentReport.State.PENDING);
        refundedAt.set(null);
        lastBegin.set(null);
        beginFailure.set(null);
        bridged.set(false);
        credentials.clear();
        revoked.clear();
        nextEnrollment.set(null);
        revokeFailure.set(null);
        declining.set(false);
        known.clear();
        declined.clear();
    }

    /** 돌아오기 전에 대금이 확정되는 업체로 동작한다. */
    void captureBeforeReturn() {
        capabilities.set(Set.of(PaymentCapability.PARTIAL_REFUND, PaymentCapability.INQUIRE_BY_ATTEMPT_REF,
                PaymentCapability.CAPTURED_BEFORE_RETURN));
    }

    void capabilities(PaymentCapability... declared) {
        capabilities.set(Set.of(declared));
    }

    /** 구매자가 결제를 마쳤다. */
    Payment pay(String attemptRef, long amountWon) {
        Payment payment = new Payment("P-" + attemptRef, amountWon);
        payments.put(attemptRef, payment);
        return payment;
    }

    /** 다음에 조회하는 참조 번호로 이미 결제된 것으로 답한다. 복원으로 DB에서 사라진 결제다. */
    void paidBeforeInquiry(long amountWon) {
        payOnInquiry.set(amountWon);
    }

    /** 업체의 관리 화면에서 환급했다. */
    void refundAtProvider(String attemptRef, long amountWon) {
        Payment payment = require(attemptRef);
        payment.refunds.put("console-" + payment.refunds.size(), amountWon);
    }

    long refundedWon(String attemptRef) {
        return require(attemptRef).refundedWon();
    }

    private Payment require(String attemptRef) {
        return Objects.requireNonNull(payments.get(attemptRef), attemptRef);
    }

    void nextComplete(Function<PaymentReturn, PaymentReport> behavior) {
        nextComplete.set(behavior);
    }

    void nextCharge(Function<RecurringCharge, PaymentReport> behavior) {
        nextCharge.set(behavior);
    }

    void nextRefund(Function<RefundOrder, RefundReport> behavior) {
        nextRefund.set(behavior);
    }

    void failInquiries(@Nullable RuntimeException failure) {
        inquiryFailure.set(failure);
    }

    /** 다음 조회의 응답을 받기 전에 일어나는 일을 지정한다. */
    void duringInquiry(Runnable work) {
        duringInquiry.set(work);
    }

    /** 다음 조회를 업체가 받기 전에 일어나는 일을 지정한다. */
    void beforeInquiry(Runnable work) {
        beforeInquiry.set(work);
    }

    void unpaidState(PaymentReport.State state) {
        unpaidState.set(state);
    }

    void failBegin(RuntimeException failure) {
        beginFailure.set(failure);
    }

    void bridged() {
        bridged.set(true);
    }

    @Nullable
    PaymentBegin lastBegin() {
        return lastBegin.get();
    }

    void nextEnrollment(Function<PaymentReturn, EnrollmentReport> behavior) {
        nextEnrollment.set(behavior);
    }

    void failRevokes(@Nullable RuntimeException failure) {
        revokeFailure.set(failure);
    }

    /** 저장한 결제 수단의 결제를 모두 거절한다. */
    void declineCharges(boolean decline) {
        declining.set(decline);
    }

    /** 거절한 결제를 보관하지 않는 업체로 동작한다: 거절한 참조 번호를 조회해도 결제가 없다고 답한다. */
    void forgetDeclined() {
        known.removeAll(declined);
        declined.clear();
    }

    /** 발급한 식별값. */
    List<String> credentials() {
        return List.copyOf(credentials.values());
    }

    /** 폐기하지 않은 식별값. */
    List<String> liveCredentials() {
        return credentials.values()
                .stream()
                .filter(value -> !revoked.contains(value))
                .toList();
    }

    /** 이 종류의 호출의 수. */
    long calls(String kind) {
        return calls.stream()
                .filter(kind::equals)
                .count();
    }

    static PaymentProviderException lost() {
        return new PaymentProviderException(PaymentProviderException.Kind.UNKNOWN_RESULT, "응답을 받지 못했습니다", null);
    }

    static PaymentProviderException rejected() {
        return new PaymentProviderException(PaymentProviderException.Kind.REJECTED, "업체가 거절했습니다", null);
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public Set<PaymentCapability> capabilities() {
        return capabilities.get();
    }

    @Override
    public Duration settlementWindow() {
        return WINDOW;
    }

    @Override
    public Duration callTimeout() {
        return Duration.ofSeconds(30);
    }

    @Override
    public long minimumAmountWon() {
        return 100;
    }

    @Override
    public Set<BuyerField> buyerFields() {
        return Set.of(BuyerField.NAME, BuyerField.EMAIL);
    }

    @Override
    public Optional<String> providerPaymentId(PaymentReturn returned) {
        return Optional.ofNullable(returned.parameter("paymentId"));
    }

    @Override
    public Optional<ReturnedFailure> returnedFailure(PaymentReturn returned) {
        String failure = returned.parameter("failure");
        return failure == null
                ? Optional.empty()
                : Optional.of(ReturnedFailure.of(ReturnedFailure.Kind.valueOf(failure), "카드사가 거절했습니다"));
    }

    @Override
    public Optional<PaymentBridge> bridge() {
        return Optional.of(PaymentBridge.builder()
                .script(URI.create("https://pay.example.com/v1/window.js"))
                .localScript("payment-test/bridge.js")
                .allow("frame-src", "https://frame.example.com")
                .allow("connect-src", "https://pay.example.com")
                .build());
    }

    @Override
    public PaymentLaunch begin(PaymentBegin request) {
        calls.add("begin");
        lastBegin.set(request);
        known.add(request.attemptRef());
        RuntimeException failure = beginFailure.get();
        if (failure != null) {
            throw failure;
        }
        return bridged.get()
                ? PaymentLaunch.bridge(Map.of("title", "\"><script>alert(1)</script>"))
                : PaymentLaunch.redirect(URI.create("https://pay.example.com/window"));
    }

    @Override
    public PaymentReport complete(PaymentReturn returned) {
        calls.add("complete");
        Function<PaymentReturn, PaymentReport> behavior = nextComplete.getAndSet(null);
        if (behavior != null) {
            return behavior.apply(returned);
        }
        pay(returned.attemptRef(), returned.amountWon());
        return report(returned.attemptRef());
    }

    @Override
    public PaymentReport inquire(PaymentInquiry inquiry) {
        calls.add("inquire");
        Runnable before = beforeInquiry.getAndSet(null);
        if (before != null) {
            before.run();
        }
        RuntimeException failure = inquiryFailure.get();
        if (failure != null) {
            throw failure;
        }
        Long unseen = payOnInquiry.getAndSet(null);
        if (unseen != null) {
            pay(inquiry.attemptRef(), unseen);
        }
        PaymentReport report = report(inquiry.attemptRef());
        Runnable work = duringInquiry.getAndSet(null);
        if (work != null) {
            work.run();
        }
        return report;
    }

    PaymentReport report(String attemptRef) {
        Payment payment = payments.get(attemptRef);
        if (payment == null && declined.contains(attemptRef)) {
            return PaymentReport.failed(attemptRef, PaymentFailure.of(PaymentFailureCategory.REJECTED, "한도를 초과했습니다"))
                    .build();
        }
        if (payment == null && !known.contains(attemptRef)) {
            return PaymentReport.notFound(attemptRef);
        }
        if (payment == null) {
            return switch (unpaidState.get()) {
                case FAILED -> PaymentReport.failed(attemptRef, PaymentFailure.of(PaymentFailureCategory.REJECTED,
                        "한도를 초과했습니다"))
                        .build();
                case NOT_FOUND -> PaymentReport.notFound(attemptRef);
                default -> PaymentReport.pending(attemptRef)
                        .build();
            };
        }
        PaymentReport.Builder report = PaymentReport.paid(attemptRef, payment.amountWon, payment.refundedWon())
                .providerPaymentId(payment.providerId)
                .methodKind(PaymentMethodKind.CARD)
                .installmentMonths(0)
                .approvalNumber("12345678");
        Instant at = refundedAt.get();
        if (at != null) {
            payment.refunds.forEach((key, amountWon) -> report.refund("R-" + key, amountWon, at));
        }
        return report.build();
    }

    /** 조회의 답에 환급의 내역을 이 시각에 처리한 것으로 포함한다. */
    void reportRefundsAt(@Nullable Instant at) {
        refundedAt.set(at);
    }

    @Override
    public RefundReport refund(RefundOrder order) {
        calls.add("refund");
        Function<RefundOrder, RefundReport> behavior = nextRefund.getAndSet(null);
        return behavior == null ? doRefund(order) : behavior.apply(order);
    }

    /** 환급을 처리한다. 같은 요청 키는 한 번만 처리한다. */
    RefundReport doRefund(RefundOrder order) {
        require(order.attemptRef()).refunds.putIfAbsent(order.requestKey(), order.amountWon());
        return RefundReport.refunded("R-" + order.requestKey(), null);
    }

    @Override
    public PaymentReport charge(RecurringCharge charge) {
        calls.add("charge");
        known.add(charge.attemptRef());
        Function<RecurringCharge, PaymentReport> behavior = nextCharge.getAndSet(null);
        if (behavior != null) {
            return behavior.apply(charge);
        }
        if (declining.get() || revoked.contains(charge.credential()
                .value())) {
            declined.add(charge.attemptRef());
            return PaymentReport.failed(charge.attemptRef(), PaymentFailure.of(PaymentFailureCategory.REJECTED,
                    "한도를 초과했습니다"))
                    .build();
        }
        pay(charge.attemptRef(), charge.amountWon());
        return report(charge.attemptRef());
    }

    @Override
    public PaymentLaunch beginEnrollment(EnrollmentBegin request) {
        calls.add("beginEnrollment " + request.enrollRef() + " " + request.amountWon());
        RuntimeException failure = beginFailure.get();
        if (failure != null) {
            throw failure;
        }
        return PaymentLaunch.redirect(URI.create("https://pay.example.com/enroll"));
    }

    /** 시작한 등록의 참조 번호와 금액. 호출한 순서다. */
    List<String> begunEnrollments() {
        return calls.stream()
                .filter(call -> call.startsWith("beginEnrollment "))
                .map(call -> call.substring("beginEnrollment ".length()))
                .toList();
    }

    @Override
    public EnrollmentReport completeEnrollment(PaymentReturn returned) {
        calls.add("completeEnrollment");
        Function<PaymentReturn, EnrollmentReport> behavior = nextEnrollment.getAndSet(null);
        return behavior == null ? enroll(returned) : behavior.apply(returned);
    }

    /** 식별값을 발급한다. 같은 등록이면 같은 식별값이다. */
    EnrollmentReport enroll(PaymentReturn returned) {
        String value = credentials.computeIfAbsent(returned.attemptRef(), reference -> "stored-" + reference);
        LogLeakMarkers.register(value);
        return EnrollmentReport.enrolled(returned.attemptRef(), StoredCredential.of(value), "예시카드 0199");
    }

    @Override
    public void revoke(StoredCredential credential) {
        calls.add("revoke");
        RuntimeException failure = revokeFailure.get();
        if (failure != null) {
            throw failure;
        }
        revoked.add(credential.value());
    }
}
