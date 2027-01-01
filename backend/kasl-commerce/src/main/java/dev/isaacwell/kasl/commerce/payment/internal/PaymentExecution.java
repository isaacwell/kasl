package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.ProviderFailure;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.RecurringCharge;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import dev.isaacwell.kasl.core.NotFoundException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 결제의 실행과 조회. 업체는 트랜잭션 밖에서 호출하고, 응답은 {@link PaymentReconciler}만 반영한다. */
public class PaymentExecution implements PaymentOperations {

    /** 확정을 요청한 뒤 결과를 조회하기까지 기다리는 가장 짧은 시간. */
    static final Duration CONFIRM_LIMIT = Duration.ofMinutes(1);

    private static final int BATCH = 50;

    private static final Logger log = LoggerFactory.getLogger(PaymentExecution.class);

    private final AttemptStore attempts;

    private final PaymentGateway gateway;

    private final PaymentReconciler reconciler;

    private final OrderStore orders;

    private final OrderCompletion completion;

    private final RefundRunner refunds;

    private final PaymentTasks tasks;

    private final PaymentTitles titles;

    private final CredentialSeal credentials;

    private final AuditLog auditLog;

    private final JdbcClient jdbcClient;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param attempts
     *            결제 시도
     * @param gateway
     *            업체 구현
     * @param reconciler
     *            응답의 반영
     * @param orders
     *            주문
     * @param completion
     *            주문의 확인
     * @param refunds
     *            환급의 요청과 반영
     * @param tasks
     *            요청 처리 밖의 실행
     * @param titles
     *            업체에 보내는 상품 이름
     * @param credentials
     *            결제 수단의 식별값
     * @param auditLog
     *            감사 로그
     * @param jdbcClient
     *            DB
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public PaymentExecution(AttemptStore attempts, PaymentGateway gateway, PaymentReconciler reconciler,
            OrderStore orders, OrderCompletion completion, RefundRunner refunds, PaymentTasks tasks,
            PaymentTitles titles, CredentialSeal credentials, AuditLog auditLog, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.attempts = attempts;
        this.gateway = gateway;
        this.reconciler = reconciler;
        this.orders = orders;
        this.completion = completion;
        this.refunds = refunds;
        this.tasks = tasks;
        this.titles = titles;
        this.credentials = credentials;
        this.auditLog = auditLog;
        this.jdbcClient = jdbcClient;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** 확정 요청의 제한 시간. 이만큼 남지 않았으면 확정을 요청하지 않는다: 요청하는 동안 유효 시간이 지나면 결과를 단정할 수 없다. */
    static Duration confirmLimit(PaymentProvider provider) {
        return provider.callTimeout()
                .compareTo(CONFIRM_LIMIT) > 0 ? provider.callTimeout() : CONFIRM_LIMIT;
    }

    @Override
    public long openServerCharge(StoredOrder order, long credentialId, @Nullable CycleAttempt cycle) {
        requireTransaction();
        // 사용할 수 없는 결제 수단이어도 시도를 만든다: 실패한 시도가 있어야 구매자에게 결제하지 못한 사실을 알리고 다시 등록하게 할 수 있다
        PaymentProvider provider = gateway.require(credential(credentialId).provider());
        requireMinimum(provider, order.totalWon());
        Instant now = clock.instant();
        Instant settlesBy = now.plus(provider.settlementWindow());
        Instant nextCheck = now.plus(confirmLimit(provider));
        return cycle == null
                ? attempts.insert(order.id(), PaymentOrigin.RECURRING, provider.key(), AttemptStatus.CONFIRMING, order
                        .totalWon(), null, credentialId, now, settlesBy, nextCheck)
                : attempts.insertCycle(order.id(), provider.key(), AttemptStatus.CONFIRMING, order.totalWon(),
                        credentialId, cycle, false, now, settlesBy, nextCheck);
    }

    @Override
    public long openRestored(StoredOrder order, String provider, @Nullable Long credentialId, CycleAttempt cycle) {
        requireTransaction();
        Instant now = clock.instant();
        return attempts.insertCycle(order.id(), provider, AttemptStatus.UNKNOWN, order.totalWon(), credentialId, cycle,
                true, now, now.plus(gateway.require(provider)
                        .settlementWindow()),
                now);
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("서버가 시작하는 결제 시도는 주문 행을 잠근 트랜잭션에서 만듭니다");
        }
    }

    /** 업체가 결제할 수 있는 최소 금액인지 검사한다. */
    static void requireMinimum(PaymentProvider provider, long amountWon) {
        if (amountWon < provider.minimumAmountWon()) {
            throw CommerceErrors.coded(CommerceErrors.PAYMENT_UNAVAILABLE, "payment-minimum", provider
                    .minimumAmountWon());
        }
    }

    @Override
    public AttemptStatus charge(long paymentId) {
        PaymentGateway.requireOutsideTransaction();
        Instant now = clock.instant();
        boolean started = Boolean.TRUE.equals(transaction.execute(status -> startCharge(paymentId, now)));
        Attempt attempt = attempts.require(paymentId);
        if (!started) {
            return attempt.status();
        }
        PaymentReconciler.Result result;
        try {
            StoredOrder order = orders.require(attempt.orderId());
            PaymentProvider provider = gateway.require(attempt.provider());
            if (!(provider instanceof RecurringPaymentProvider recurring)) {
                throw notSent("recurring-unsupported");
            }
            RecurringCharge charge = new PaymentValues.Charge(attempt.reference(), attempt.amountWon(), titles.of(order,
                    order.locale()), PaymentValues.servicePeriod(order), PaymentValues.requestKey(attempt),
                    openCredential(attempt), PaymentValues.buyer(order, provider));
            result = reconciler.apply(paymentId, ProviderFailure.guard(() -> recurring.charge(charge)), now);
        } catch (RuntimeException e) {
            log.warn("정기 결제의 요청이 끝나지 못했습니다: 결제 {}, {}", paymentId, FailureTexts.of(e));
            result = reconciler.failed(paymentId, e);
        }
        return follow(result);
    }

    /** 업체에 요청하기 직전의 검사. 주문이 무효가 되었거나 시간이 지났으면 요청하지 않고 시도를 닫는다. */
    private boolean startCharge(long paymentId, Instant now) {
        long orderId = attempts.require(paymentId)
                .orderId();
        StoredOrder order = orders.lock(orderId);
        Attempt attempt = attempts.lock(orderId, paymentId);
        if (attempt.status() != AttemptStatus.CONFIRMING || !attempts.startCharge(paymentId, now)) {
            return false;
        }
        boolean late = now.isAfter(attempt.settlesBy()
                .minus(gateway.find(attempt.provider())
                        .map(PaymentExecution::confirmLimit)
                        .orElse(CONFIRM_LIMIT)));
        if (order.status() == OrderStatus.PENDING && !late) {
            return true;
        }
        attempts.markFailed(paymentId, PaymentFailureCategory.OTHER, late ? "window-closed" : "order-changed", null);
        attempts.close(paymentId, now);
        return false;
    }

    /** 업체에 요청하지 않았음이 확실한 실패. 이유는 로그에 남는 코드로 전달한다. */
    private static PaymentProviderException notSent(String code) {
        return new PaymentProviderException(PaymentProviderException.Kind.UNAVAILABLE, code, code, null, null);
    }

    private StoredCredential openCredential(Attempt attempt) {
        Long id = attempt.credentialId();
        String sealed = id == null ? null : credential(id).sealedValue();
        if (id == null || sealed == null) {
            throw notSent("credential-missing");
        }
        return credentials.open(id, sealed)
                .orElseThrow(() -> {
                    log.error("결제 수단의 식별값을 복호화하지 못했습니다. 서버의 마스터 키를 확인하세요: 결제 {}", attempt.id());
                    return notSent("credential-unreadable");
                });
    }

    private Credential credential(long credentialId) {
        return jdbcClient
                .sql("""
                        SELECT provider, CASE WHEN status = 'ACTIVE' AND revoke_requested_at IS NULL THEN sealed_value END AS value
                          FROM kasl.commerce_payment_credential WHERE id = :id
                        """)
                .param("id", credentialId)
                .query((result, rowNumber) -> new Credential(result.getString("provider"), result.getString("value")))
                .optional()
                .orElseThrow(NotFoundException::new);
    }

    /** 저장된 결제 수단. 사용할 수 없는 상태이면 값이 비어 있다. */
    private record Credential(String provider, @Nullable String sealedValue) {

        @Override
        public String toString() {
            return "Credential[" + provider + "]";
        }
    }

    @Override
    public AttemptStatus reconcile(long paymentId) {
        PaymentGateway.requireOutsideTransaction();
        Instant now = clock.instant();
        boolean started = Boolean.TRUE.equals(transaction.execute(status -> attempts.startCheck(paymentId, now)));
        return started
                ? inquire(paymentId, now)
                : attempts.require(paymentId)
                        .status();
    }

    /** 간격의 하한과 관계없이 조회한다. 구매자가 돌아온 때처럼 한 번만 일어나는 일에 사용한다. */
    AttemptStatus inquireNow(long paymentId) {
        return inquire(paymentId, clock.instant());
    }

    /**
     * 바로 조회해 반영한다.
     *
     * @return 업체가 답했는지. 답하지 않았으면 결제되었는지 알 수 없다
     */
    boolean inquireAnswered(long paymentId) {
        return inquireOrNull(paymentId, clock.instant()) != null;
    }

    private AttemptStatus inquire(long paymentId, Instant askedAt) {
        AttemptStatus status = inquireOrNull(paymentId, askedAt);
        return status == null
                ? attempts.require(paymentId)
                        .status()
                : status;
    }

    /** 업체가 답하지 않았으면 다음 조회를 예약하고 {@code null}을 돌려준다. */
    private @Nullable AttemptStatus inquireOrNull(long paymentId, Instant askedAt) {
        Attempt attempt = attempts.require(paymentId);
        PaymentReconciler.Result result;
        try {
            if (!gateway.canInquire(attempt)) {
                return closeWhenOver(attempt, askedAt);
            }
            result = reconciler.apply(paymentId, gateway.inquire(attempt), askedAt);
        } catch (RuntimeException e) {
            log.warn("결제의 상태를 조회하지 못해 다시 조회합니다: 결제 {}, {}", paymentId, FailureTexts.of(e));
            transaction.executeWithoutResult(status -> attempts.scheduleNext(attempt, askedAt));
            return null;
        }
        return follow(result);
    }

    private AttemptStatus closeWhenOver(Attempt attempt, Instant now) {
        if (now.isBefore(attempt.settlesBy())) {
            transaction.executeWithoutResult(status -> attempts.scheduleNext(attempt, now));
            return attempt.status();
        }
        return reconciler.closeUnreturned(attempt)
                .status();
    }

    /**
     * 구매자가 돌아왔을 때 결제는 이미 확인되었지만 주문의 확인이 끝나지 않았으면 이어서 확인하고 끝날 때까지 기다린다: 통지가 먼저 도착하면 통지를 처리하는 곳에서 주문을 확인하는 중이다. 한 번 실패한
     * 주문은 간격을 두고 주기 작업이 다시 처리한다.
     */
    void completeReturned(Attempt attempt) {
        StoredOrder order = orders.require(attempt.orderId());
        if (order.status() == OrderStatus.PENDING && order.followup()
                .failures() == 0 && attempts.require(attempt.id())
                        .status() == AttemptStatus.PAID) {
            completion.completePaid(order.id());
        }
    }

    /** 반영한 뒤에 이어서 할 일: 주문의 확인, 자동 취소의 요청, 발견한 환급의 반영. 실패해도 주기 작업이 이어서 처리한다. */
    AttemptStatus follow(PaymentReconciler.Result result) {
        if (result.settled()) {
            completion.completePaid(result.orderId());
        }
        result.refunds()
                .toRun()
                .forEach(id -> tasks.submit(() -> refunds.run(id)));
        result.refunds()
                .toApply()
                .forEach(id -> tasks.submit(() -> refunds.apply(id)));
        return result.status();
    }

    @Override
    public void recheck(long orderId) {
        PaymentGateway.requireOutsideTransaction();
        orders.require(orderId);
        auditLog.recordInNewTransaction(AuditEntry.builder(PaymentAuditAction.CHECK)
                .target(CommerceAuditAction.ORDER, orderId)
                .build());
        attempts.ofOrder(orderId)
                .forEach(attempt -> reconcile(attempt.id()));
    }

    /** 조회할 때가 된 시도를 모두 조회한다. 하나가 실패해도 나머지를 계속 처리한다. */
    public void runDue() {
        for (long paymentId : attempts.due(clock.instant(), BATCH)) {
            try {
                reconcile(paymentId);
            } catch (RuntimeException e) {
                log.error("결제의 상태를 반영하지 못했습니다. 다시 처리합니다: 결제 {}, {}", paymentId, FailureTexts.of(e));
            }
        }
    }
}
