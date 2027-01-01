package dev.isaacwell.kasl.commerce.mock.internal.recurring;

import dev.isaacwell.kasl.commerce.mock.internal.MockNotices;
import dev.isaacwell.kasl.commerce.mock.internal.MockPayment;
import dev.isaacwell.kasl.commerce.mock.internal.MockPaymentProvider;
import dev.isaacwell.kasl.commerce.mock.internal.MockPaymentStore;
import dev.isaacwell.kasl.commerce.payment.EnrollmentBegin;
import dev.isaacwell.kasl.commerce.payment.EnrollmentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentFailure;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RecurringCharge;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 정기 결제를 지원하는 모의 결제. 등록 창에서 선택한 결과대로 이후 회차의 결제와 식별값의 폐기에 답한다. 등록 창이 상품 이름, 금액, 주기를 표시하므로 금액 인상에 동의한 구매자는 이 창에서 변경된 금액을
 * 확인하고 다시 등록한다.
 */
public class MockRecurringProvider extends MockPaymentProvider implements RecurringPaymentProvider {

    static final String ENROLL_KEY = "enrollKey";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final MockPaymentStore payments;

    private final MockEnrollmentStore enrollments;

    private final MockNotices notices;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param payments
     *            결제의 저장
     * @param enrollments
     *            등록의 저장
     * @param notices
     *            통지
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public MockRecurringProvider(MockPaymentStore payments, MockEnrollmentStore enrollments, MockNotices notices,
            PlatformTransactionManager transactionManager, Clock clock) {
        super(payments, notices, transactionManager, clock);
        this.payments = payments;
        this.enrollments = enrollments;
        this.notices = notices;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public Set<PaymentCapability> capabilities() {
        Set<PaymentCapability> capabilities = EnumSet.copyOf(super.capabilities());
        capabilities.add(PaymentCapability.ENROLLMENT_SHOWS_TERMS);
        return Set.copyOf(capabilities);
    }

    @Override
    public PaymentLaunch beginEnrollment(EnrollmentBegin request) {
        requireMinimum(request.amountWon());
        MockEnrollment enrollment = enrollments.open(request, "mock-enroll-" + random(), random(), "mock-credential-"
                + random(), clock.instant());
        return PaymentLaunch.redirect(request.returnUrl()
                .resolve(MockEnrollmentController.path(enrollment.windowKey())));
    }

    private void requireMinimum(long amountWon) {
        if (amountWon < minimumAmountWon()) {
            throw new PaymentProviderException(PaymentProviderException.Kind.INVALID_REQUEST, "모의 결제의 최소 금액은 "
                    + minimumAmountWon() + "원입니다", null);
        }
    }

    /**
     * 구매자가 등록 창에서 결과를 선택했다. 이미 처리한 등록이면 처음 선택한 결과로 돌아간다.
     *
     * @param window
     *            등록
     * @param scenario
     *            선택한 결과
     * @param skipCharges
     *            선택한 결과를 적용하기 전에 정상으로 처리할 결제의 수
     * @return 이동할 주소
     */
    URI choose(MockEnrollment window, RecurringScenario scenario, int skipCharges) {
        if (scenario == RecurringScenario.BUYER_CANCELLED) {
            return window.cancelUrl();
        }
        MockEnrollment chosen = Objects.requireNonNull(transaction.execute(status -> {
            MockEnrollment enrollment = enrollments.lock(window.enrollRef())
                    .orElseThrow();
            if (enrollment.status() == MockEnrollment.Status.READY) {
                enrollments.choose(enrollment.id(), scenario == RecurringScenario.DECLINED
                        ? MockEnrollment.Status.DECLINED
                        : MockEnrollment.Status.APPROVED, scenario, skipCharges);
            }
            return enrollments.find(window.enrollRef())
                    .orElseThrow();
        }));
        UriComponentsBuilder location = UriComponentsBuilder.fromUri(chosen.returnUrl());
        return (chosen.status() == MockEnrollment.Status.DECLINED
                ? location.queryParam(REASON, "issuer")
                : location.queryParam(ENROLL_KEY, chosen.enrollKey())).build()
                .toUri();
    }

    @Override
    public EnrollmentReport completeEnrollment(PaymentReturn returned) {
        boolean[] lost = {false};
        MockEnrollment approved = transaction.execute(status -> {
            MockEnrollment enrollment = enrollments.lock(returned.attemptRef())
                    .filter(found -> found.status() == MockEnrollment.Status.APPROVED && found.enrollKey()
                            .equals(returned.parameter(ENROLL_KEY)))
                    .orElse(null);
            if (enrollment != null && enrollment.pending(RecurringScenario.ENROLL_RESPONSE_LOST)) {
                enrollments.markUsed(enrollment.id());
                lost[0] = true;
            }
            return enrollment;
        });
        if (lost[0]) {
            throw lost("모의 결제: 등록했지만 응답을 보내지 않습니다");
        }
        return approved == null
                ? EnrollmentReport.failed(returned.attemptRef(),
                        PaymentFailure.of(PaymentFailureCategory.REJECTED, null))
                : EnrollmentReport.enrolled(approved.enrollRef(), StoredCredential.of(approved.credential()),
                        approved.displayLabel());
    }

    /** 결제 요청의 처리. {@code paid}는 이번 요청으로 결제했는지, {@code lost}는 응답을 보내지 않는지다. */
    private record Charged(@Nullable MockPayment payment, boolean paid, boolean lost) {
    }

    @Override
    public PaymentReport charge(RecurringCharge charge) {
        requireMinimum(charge.amountWon());
        Charged charged = Objects.requireNonNull(transaction.execute(status -> chargeLocked(charge)));
        MockPayment payment = charged.payment();
        if (charged.lost() || payment == null) {
            throw lost("모의 결제: 회차 결제의 응답을 보내지 않습니다");
        }
        if (charged.paid()) {
            notices.send(payment, Duration.ZERO);
        }
        return report(payment);
    }

    /** 등록을 잠그므로 같은 결제를 동시에 요청해도 하나만 처리된다. */
    private Charged chargeLocked(RecurringCharge charge) {
        MockEnrollment enrollment = enrollments.lockByCredential(charge.credential()
                .value())
                .orElse(null);
        MockPayment done = payments.find(charge.attemptRef())
                .orElse(null);
        if (done != null) {
            return new Charged(done, false, false);
        }
        if (enrollment == null || enrollment.status() != MockEnrollment.Status.APPROVED) {
            return new Charged(insert(charge, false), false, false);
        }
        if (enrollment.skipCharges() > 0) {
            enrollments.consumeSkip(enrollment.id());
            return new Charged(insert(charge, true), true, false);
        }
        if (enrollment.scenario() == RecurringScenario.DECLINE_ALWAYS) {
            return new Charged(insert(charge, false), false, false);
        }
        boolean declined = enrollment.pending(RecurringScenario.DECLINE_ONCE);
        boolean lostPaid = enrollment.pending(RecurringScenario.CHARGE_LOST_PAID);
        boolean lostUnpaid = enrollment.pending(RecurringScenario.CHARGE_LOST_UNPAID);
        if (declined || lostPaid || lostUnpaid) {
            enrollments.markUsed(enrollment.id());
        }
        return lostUnpaid
                ? new Charged(null, false, true)
                : new Charged(insert(charge, !declined), !declined, lostPaid);
    }

    private MockPayment insert(RecurringCharge charge, boolean paid) {
        enrollments.insertCharge(charge, "mock-" + random(), random(), paid
                ? String.format(Locale.ROOT, "%08d", RANDOM.nextInt(100_000_000))
                : null, clock.instant());
        return payments.find(charge.attemptRef())
                .orElseThrow();
    }

    @Override
    public void revoke(StoredCredential credential) {
        Boolean failed = transaction.execute(status -> {
            MockEnrollment enrollment = enrollments.lockByCredential(credential.value())
                    .orElse(null);
            if (enrollment == null || enrollment.status() == MockEnrollment.Status.REVOKED) {
                return false;
            }
            if (enrollment.pending(RecurringScenario.REVOKE_FAILS)) {
                enrollments.markUsed(enrollment.id());
                return true;
            }
            enrollments.revoke(enrollment.id());
            return false;
        });
        if (Boolean.TRUE.equals(failed)) {
            throw new PaymentProviderException(PaymentProviderException.Kind.UNAVAILABLE,
                    "모의 결제가 식별값의 폐기를 한 번 처리하지 않았습니다", null);
        }
    }
}
