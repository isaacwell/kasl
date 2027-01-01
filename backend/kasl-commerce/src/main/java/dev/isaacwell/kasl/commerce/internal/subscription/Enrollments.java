package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.OrderGuardStage;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CheckoutStarter;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderGuards;
import dev.isaacwell.kasl.commerce.internal.OrderNumbers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.ProviderConnections;
import dev.isaacwell.kasl.commerce.internal.ProviderFailure;
import dev.isaacwell.kasl.commerce.internal.RecurringOrders;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.payment.internal.CredentialSeal;
import dev.isaacwell.kasl.commerce.payment.internal.LaunchToken;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentPages;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTitles;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentValues;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.payment.EnrollmentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentFailure;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.commerce.payment.ReturnedFailure;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 결제 수단의 등록과 폐기. 등록 창에서 돌아오면 식별값을 발급받아 암호화해 저장하고, 첫 주문이면 이어서 첫 회차를 결제한다. 업체는 트랜잭션 밖에서만 호출한다.
 *
 * <p>
 * 발급받았지만 사용하지 않게 된 식별값도 저장한다. 저장하지 않으면 업체에 남은 값을 폐기할 방법이 없다.
 */
class Enrollments implements CheckoutStarter, ProviderConnections.Enrollments, RecurringOrders, EnrollmentResults {

    /** 등록 창에서 돌아오지 않은 등록을 닫는 때. */
    static final Duration OPEN_LIMIT = Duration.ofHours(24);

    /** 등록했지만 첫 결제로 이어지지 않은 식별값을 폐기하는 때. */
    private static final Duration UNUSED_LIMIT = Duration.ofHours(1);

    /** 등록 하나에서 식별값의 발급을 요청하는 횟수. */
    private static final int COMPLETE_CALLS = 2;

    /** 이어서 처리한 요청도 없어 발급의 결과를 알 수 없는 것으로 닫는 때. {@link #resumeAfter}보다 길다. 돌아온 요청의 값은 저장하지 않으므로 서버가 스스로 다시 요청할 수 없다. */
    static final Duration STALLED_LIMIT = Duration.ofMinutes(10);

    private static final int BATCH = 50;

    private static final Logger log = LoggerFactory.getLogger(Enrollments.class);

    private final CredentialStore credentials;

    private final SubscriptionStore store;

    private final PriceConsentStore consents;

    private final RecurringProviders providers;

    private final CredentialSeal vault;

    private final EnrollmentPages pages;

    private final PaymentTitles titles;

    private final SubscriptionCycles cycles;

    private final OrderStore orders;

    private final OrderNumbers numbers;

    private final OrderGuards guards;

    private final OrderCompletion completion;

    private final Supplier<PaymentOperations> payments;

    private final PaymentTasks tasks;

    private final MessageSource messages;

    private final CommerceReplay replay;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    Enrollments(CredentialStore credentials, SubscriptionStore store, PriceConsentStore consents,
            RecurringProviders providers, CredentialSeal vault, EnrollmentPages pages, PaymentTitles titles,
            SubscriptionCycles cycles,
            OrderStore orders, OrderNumbers numbers, OrderGuards guards, OrderCompletion completion,
            Supplier<PaymentOperations> payments, PaymentTasks tasks, MessageSource messages, CommerceReplay replay,
            AuditLog auditLog,
            TransactionTemplate transaction, Clock clock) {
        this.credentials = credentials;
        this.store = store;
        this.consents = consents;
        this.providers = providers;
        this.vault = vault;
        this.pages = pages;
        this.titles = titles;
        this.cycles = cycles;
        this.orders = orders;
        this.numbers = numbers;
        this.guards = guards;
        this.completion = completion;
        this.payments = payments;
        this.tasks = tasks;
        this.messages = messages;
        this.replay = replay;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    @Override
    public void requireOrderable() {
        if (providers.current()
                .isEmpty()) {
            throw CommerceErrors.conflict("recurring-unavailable");
        }
    }

    @Override
    public boolean supports(StoredOrder order) {
        return order.recurringOrNull() != null && providers.current()
                .isPresent();
    }

    @Override
    public void requireStartable(StoredOrder order) {
        providers.requireChargeable(order.totalWon());
        RecurringTerms terms = order.recurringOrNull();
        if (terms != null) {
            providers.requireChargeable(terms.regularPriceWon());
        }
    }

    @Override
    public Supplier<String> open(StoredOrder order, Locale locale) {
        String path = begin(order.id(), null)
                .path();
        return () -> path;
    }

    /**
     * 시작한 등록.
     *
     * @param path
     *            구매자가 이동할 주소
     */
    record Started(long credentialId, String path) {
    }

    /** 등록을 시작한다. 업체는 구매자가 주소를 열 때 호출한다. */
    Started begin(long firstOrderId, @Nullable Long subscriptionId) {
        LaunchToken token = LaunchToken.create();
        long id = credentials.insert(providers.requireCurrent()
                .key(), firstOrderId, subscriptionId, numbers.reference(), token.hash(), clock.instant());
        return new Started(id, EnrollmentPages.path(token.value(), "launch"));
    }

    @Override
    public Optional<Failure> lastFailure(long orderId) {
        return credentials.lastFailure(orderId);
    }

    /** 등록하는 조건: 화면에 표시하는 이름, 금액, 주기와 돌아갈 화면. */
    private record Purpose(StoredOrder first, @Nullable StoredSubscription subscription, long amountWon,
            CycleUnit unit, int count, boolean open) {
    }

    private Purpose purpose(Credential credential) {
        StoredOrder first = orders.require(credential.orderId());
        Long subscriptionId = credential.subscriptionId();
        boolean pending = credential.status() == Credential.Status.PENDING || credential
                .status() == Credential.Status.COMPLETING;
        if (subscriptionId == null) {
            RecurringTerms terms = first.recurringOrNull();
            if (terms == null) {
                throw new IllegalStateException("정기 결제의 조건이 없는 주문입니다: 주문 " + first.id());
            }
            return new Purpose(first, null, terms.regularPriceWon(), terms.cycleUnit(), terms.cycleCount(), pending
                    && payable(first));
        }
        StoredSubscription subscription = store.require(subscriptionId);
        long amount = consents.findByCredential(credential.id())
                .map(PriceConsent::newWon)
                .orElse(subscription.amountWon());
        return new Purpose(first, subscription, amount, subscription.cycleUnit(), subscription.cycleCount(), pending
                && subscription.renewing());
    }

    private boolean payable(StoredOrder order) {
        Instant until = order.payableUntilOrNull();
        return order.status() == OrderStatus.PENDING && (until == null || until.isAfter(clock.instant())) && orders
                .attempts(order.id())
                .stream()
                .noneMatch(attempt -> attempt.checking() || attempt == AttemptStatus.PAID);
    }

    /** 끝난 뒤의 화면: 첫 주문이면 결제 결과, 아니면 정기 결제의 상세다. */
    private String finished(Purpose purpose) {
        StoredSubscription subscription = purpose.subscription();
        return subscription == null
                ? pages.order(purpose.first(), "/result")
                : pages.subscription(subscription.id(), locale(purpose));
    }

    /** 등록 창을 닫고 돌아가는 화면. */
    private String back(Purpose purpose) {
        return purpose.subscription() == null ? pages.order(purpose.first(), "/confirm") : finished(purpose);
    }

    private static Locale locale(Purpose purpose) {
        return purpose.first()
                .locale();
    }

    private ResponseEntity<String> toFinished(Purpose purpose) {
        return pages.redirect(finished(purpose));
    }

    private Credential require(String token) {
        return credentials.findByToken(LaunchToken.hashOf(token))
                .orElseThrow(NotFoundException::new);
    }

    @Override
    public ResponseEntity<String> launch(String token, HttpServletRequest request, Locale locale) {
        Credential credential = require(token);
        Purpose purpose = purpose(credential);
        if (!purpose.open() || credential.status() == Credential.Status.COMPLETING) {
            return toFinished(purpose);
        }
        RecurringPaymentProvider provider = providers.require(credential.provider());
        try {
            EnrollmentValues.Begin begin = new EnrollmentValues.Begin(credential.enrollRef(), titles.of(purpose.first(),
                    locale(purpose)), purpose.amountWon(), purpose.unit(), purpose.count(), pages.url(token, "return"),
                    pages.url(token, "cancel"), locale(purpose), Set.of(PaymentMethodKind.values()), PaymentValues
                            .buyer(purpose.first(), provider));
            return pages.open(request, locale(purpose), EnrollmentPages.path(token, "cancel"), provider,
                    ProviderFailure.guard(() -> provider
                            .beginEnrollment(begin)));
        } catch (RuntimeException e) {
            log.error("결제 수단의 등록 창을 열지 못했습니다: 등록 {}, {}", credential.id(), FailureTexts.of(e));
            Refusal refusal = Refusal.of(e);
            credentials.closeWaiting(credential.id(), refusal.category(), null, refusal.text());
            return toFinished(purpose);
        }
    }

    @Override
    public ResponseEntity<String> returned(String token, Map<String, List<String>> parameters) {
        return back(token, parameters, false);
    }

    @Override
    public ResponseEntity<String> cancelled(String token, Map<String, List<String>> parameters) {
        return back(token, parameters, true);
    }

    private ResponseEntity<String> back(String token, Map<String, List<String>> parameters, boolean cancelUrl) {
        Credential credential = require(token);
        Purpose purpose = purpose(credential);
        RecurringPaymentProvider provider = providers.require(credential.provider());
        PaymentReturn returned = EnrollmentValues.returned(credential.enrollRef(), purpose.amountWon(), parameters);
        ReturnedFailure failure = returnedFailure(credential, provider, returned);
        if (failure != null && failure.kind() != ReturnedFailure.Kind.BUYER_CANCELLED) {
            credentials.closeWaiting(credential.id(), failure.kind() == ReturnedFailure.Kind.REJECTED
                    ? PaymentFailureCategory.REJECTED
                    : PaymentFailureCategory.OTHER, null, failure.buyerText());
            return toFinished(purpose);
        }
        if (failure != null || cancelUrl) {
            // 같은 주소로 다시 열 수 있게 등록을 닫지 않는다. 다른 요청이 등록을 처리하는 중이면 취소했다고 안내하지 않는다
            return purpose.open() && credential.status() == Credential.Status.PENDING
                    ? pages.redirect(back(purpose) + PaymentPages.WINDOW_CLOSED)
                    : toFinished(purpose);
        }
        if (!purpose.open()) {
            credentials.closeWaiting(credential.id(), PaymentFailureCategory.OTHER, "closed", null);
            return toFinished(purpose);
        }
        Instant now = clock.instant();
        if (!credentials.claim(credential.id(), now, now.minus(resumeAfter(provider)))) {
            // 같은 등록의 다른 요청이 처리하는 중이거나 이미 처리했다
            return toFinished(purpose);
        }
        EnrollmentReport report = complete(credential, provider, returned);
        if (report != null) {
            accept(credential, report);
        }
        return toFinished(purpose);
    }

    /** 돌아온 요청의 값은 누구나 만들 수 있으므로 읽지 못해도 오류로 응답하지 않는다. */
    private static @Nullable ReturnedFailure returnedFailure(Credential credential, RecurringPaymentProvider provider,
            PaymentReturn returned) {
        try {
            return provider.returnedFailure(returned)
                    .orElse(null);
        } catch (RuntimeException e) {
            log.warn("등록 창에서 돌아온 요청의 값을 읽지 못했습니다: 등록 {}, {}", credential.id(), e.getClass()
                    .getSimpleName());
            return null;
        }
    }

    /** 식별값을 발급받는다. 결과를 모르면 같은 요청 키로 한 번 더 요청한다. 그래도 모르면 등록을 닫는다: 발급된 값을 알 수 없어 폐기할 수 없으므로 관리자에게 알린다. */
    private @Nullable EnrollmentReport complete(Credential credential, RecurringPaymentProvider provider,
            PaymentReturn returned) {
        for (int attempt = 0; attempt < COMPLETE_CALLS; attempt++) {
            try {
                return ProviderFailure.guard(() -> provider.completeEnrollment(returned));
            } catch (RuntimeException e) {
                log.warn("결제 수단의 등록이 끝나지 못했습니다: 등록 {}, {}", credential.id(), FailureTexts.of(e));
                if (e instanceof PaymentProviderException known && known
                        .kind() != PaymentProviderException.Kind.UNKNOWN_RESULT) {
                    Refusal refusal = Refusal.of(e);
                    credentials.markFailed(credential.id(), refusal.category(), null, refusal.text());
                    return null;
                }
            }
        }
        closeUnknown(credential);
        return null;
    }

    /** 발급을 요청한 앱이 종료된 것으로 보고, 다시 돌아온 요청이 같은 요청 키로 이어서 처리하는 때. 끝나지 않은 호출과 겹치지 않게 업체 호출의 제한 시간으로 정한다. */
    private static Duration resumeAfter(RecurringPaymentProvider provider) {
        return provider.callTimeout()
                .multipliedBy(COMPLETE_CALLS)
                .plusMinutes(1);
    }

    private void closeUnknown(Credential credential) {
        if (credentials.markFailed(credential.id(), PaymentFailureCategory.PROVIDER_ERROR,
                CredentialStore.UNKNOWN_RESULT, null)) {
            auditLog.recordInNewTransaction(AuditEntry.builder(SubscriptionAuditAction.CREDENTIAL_UNKNOWN)
                    .actor(AuditActor.system())
                    .target(CommerceAuditAction.ORDER, credential.orderId())
                    .detail("enrollment", credential.enrollRef())
                    .detail("provider", credential.provider())
                    .build());
        }
    }

    /** 업체의 예외에서 읽은, 등록하지 못한 이유. */
    private record Refusal(PaymentFailureCategory category, @Nullable String text) {

        static Refusal of(RuntimeException failure) {
            if (!(failure instanceof PaymentProviderException known)) {
                return new Refusal(PaymentFailureCategory.PROVIDER_ERROR, null);
            }
            return new Refusal(known.kind() == PaymentProviderException.Kind.REJECTED
                    ? PaymentFailureCategory.REJECTED
                    : PaymentFailureCategory.PROVIDER_ERROR, known.buyerText());
        }
    }

    private void accept(Credential credential, EnrollmentReport report) {
        if (!report.enrollRef()
                .equals(credential.enrollRef())) {
            mismatched(credential);
            return;
        }
        StoredCredential value = report.credential()
                .orElse(null);
        if (value == null) {
            PaymentFailure failure = report.failure()
                    .orElseThrow();
            credentials.markFailed(credential.id(), failure.category(), null, failure.buyerText());
            return;
        }
        String sealed = vault.seal(credential.id(), value);
        String label = report.displayLabel()
                .orElse(null);
        Long subscriptionId = credential.subscriptionId();
        if (subscriptionId == null) {
            if (Boolean.TRUE.equals(transaction.execute(status -> activateFirst(credential, sealed, label)))) {
                pay(credential.id(), credential.orderId());
            }
        } else {
            transaction.executeWithoutResult(status -> replace(credential.id(), subscriptionId, sealed, label));
        }
        tasks.afterCommit(this::revokeDue);
    }

    /** 다른 등록의 응답이다. 다른 구매자의 결제 수단으로 결제하거나 그 결제 수단을 폐기하지 않게 식별값을 저장하지 않는다. */
    private void mismatched(Credential credential) {
        log.error("결제대행 업체의 응답이 요청한 등록과 다릅니다. 결제 수단을 저장하지 않습니다: 등록 {}", credential.id());
        credentials.markFailed(credential.id(), PaymentFailureCategory.PROVIDER_ERROR, CredentialStore.MISMATCH, null);
        auditLog.recordInNewTransaction(AuditEntry.builder(SubscriptionAuditAction.CREDENTIAL_MISMATCH)
                .actor(AuditActor.system())
                .target(CommerceAuditAction.ORDER, credential.orderId())
                .detail("enrollment", credential.enrollRef())
                .detail("provider", credential.provider())
                .build());
    }

    /** 첫 주문의 결제 수단을 저장한다. 다른 창에서 먼저 등록했거나 주문이 끝났으면 폐기할 값으로 저장한다. */
    private boolean activateFirst(Credential credential, String sealed, @Nullable String label) {
        StoredOrder order = orders.lock(credential.orderId());
        Credential locked = credentials.lock(credential.id());
        if (locked.status() == Credential.Status.ACTIVE || locked.status() == Credential.Status.REVOKED) {
            return false;
        }
        boolean discard = locked.status() == Credential.Status.FAILED || !payable(order) || credentials.findUnlinked(
                order.id())
                .isPresent();
        credentials.activate(credential.id(), sealed, label, discard, clock.instant());
        return !discard;
    }

    /** 첫 회차를 결제하고 주문을 확인한다. */
    private void pay(long credentialId, long orderId) {
        OrderGuards.Outcome outcome = guards.check(orderId, OrderGuardStage.PAYMENT_APPROVAL);
        StoredOrder order = orders.require(orderId);
        if (outcome.refused()) {
            discard(credentialId, messages.getMessage(outcome.messageKey(), outcome.arguments()
                    .toArray(), order.locale()));
            return;
        }
        if (order.totalWon() == 0) {
            // 사이트의 처리는 이 요청의 응답과 관계가 없다. 공개 응답을 만드는 범위 밖의 스레드에서 실행한다
            OrderCompletion.Result result = CompletableFuture.supplyAsync(() -> completion.completeFree(orderId, List
                    .of()), task -> Thread.ofVirtual()
                            .start(task))
                    .join();
            if (result != OrderCompletion.Result.CONFIRMED && result != OrderCompletion.Result.ALREADY_CONFIRMED) {
                discard(credentialId, null);
            }
            return;
        }
        Long paymentId = transaction.execute(status -> {
            StoredOrder locked = orders.lock(orderId);
            orders.lockAttempts(orderId);
            return payable(locked) && credentials.lock(credentialId)
                    .usable()
                            ? payments.get()
                                    .openServerCharge(locked, credentialId, null)
                            : null;
        });
        if (paymentId == null || payments.get()
                .charge(paymentId) == AttemptStatus.FAILED) {
            // 구매자가 다시 결제하면 새로 등록한다
            credentials.requestRevoke(credentialId, clock.instant());
        }
    }

    private void discard(long credentialId, @Nullable String refusal) {
        transaction.executeWithoutResult(status -> {
            if (refusal != null) {
                credentials.recordRefusal(credentialId, CommerceErrors.SITE_REFUSED, refusal);
            }
            credentials.requestRevoke(credentialId, clock.instant());
        });
    }

    /** 정기 결제의 결제 수단을 변경한다. 금액 변경에 동의하면서 등록한 것이면 여기서 동의가 끝난다. */
    private void replace(long credentialId, long subscriptionId, String sealed, @Nullable String label) {
        store.lock(subscriptionId);
        StoredSubscription subscription = store.lockRow(subscriptionId);
        Credential locked = credentials.lock(credentialId);
        if (locked.status() == Credential.Status.ACTIVE || locked.status() == Credential.Status.REVOKED) {
            return;
        }
        Instant now = clock.instant();
        PriceConsent consent = consents.findByCredential(credentialId)
                .orElse(null);
        boolean lateConsent = consent != null && (consent.status() != PriceConsentStatus.PENDING || consent
                .answerFrom()
                .isAfter(KstTime.today(clock)));
        if (locked.status() == Credential.Status.FAILED || !subscription.renewing() || lateConsent) {
            credentials.activate(credentialId, sealed, label, true, now);
            return;
        }
        Long previous = subscription.credentialId();
        if (previous != null) {
            credentials.requestRevoke(previous, now);
            replay.subscription(CommerceReplay.CREDENTIAL_REPLACE, subscriptionId, Map.of("orderNumber", subscription
                    .firstOrderNumber(), "revokedCredentialId", previous));
        }
        credentials.activate(credentialId, sealed, label, false, now);
        store.useCredential(subscriptionId, credentialId);
        if (consent != null) {
            consents.markConsented(consent.id(), now);
            auditLog.record(PriceChanges.answered(subscription, consent, PriceConsentStatus.CONSENTED));
        }
        tasks.afterCommit(() -> cycles.retry(subscriptionId, false));
    }

    /** 돌아오지 않은 등록을 닫고, 사용하지 않게 된 식별값에 폐기를 요청한 뒤 폐기한다. 트랜잭션 밖에서 호출한다. */
    void cleanUp() {
        Instant now = clock.instant();
        credentials.expirePending(now.minus(OPEN_LIMIT));
        for (Credential stalled : credentials.findStalled(now.minus(STALLED_LIMIT), BATCH)) {
            log.warn("결제 수단의 등록을 요청하던 중에 중단되어 결과를 알 수 없습니다: 등록 {}", stalled.id());
            closeUnknown(stalled);
        }
        credentials.requestRevokeOfUnused(now, now.minus(UNUSED_LIMIT));
        credentials.requestRevokeOfEnded(now);
        revokeDue();
    }

    /** 폐기를 요청한 식별값을 업체에서 폐기한다. 실패하면 값을 유지하고 다음 작업에서 다시 요청한다. */
    void revokeDue() {
        for (long id : credentials.findRevokable(BATCH)) {
            Credential credential = credentials.find(id)
                    .orElse(null);
            if (credential == null || credential.sealed() == null) {
                continue;
            }
            try {
                StoredCredential value = vault.open(id, credential.sealed())
                        .orElseThrow(() -> new IllegalStateException("결제 수단의 식별값을 복호화하지 못했습니다. 서버의 마스터 키를 확인하세요"));
                RecurringPaymentProvider provider = providers.require(credential.provider());
                ProviderFailure.guard(() -> {
                    provider.revoke(value);
                    return value;
                });
                credentials.markRevoked(id, clock.instant());
            } catch (RuntimeException e) {
                revokeFailed(credential, e);
            }
        }
    }

    private void revokeFailed(Credential credential, RuntimeException failure) {
        int failures = credentials.recordRevokeFailure(credential.id());
        log.warn("결제 수단의 식별값을 폐기하지 못해 다시 시도합니다: 등록 {}, {}번째, {}", credential.id(), failures, FailureTexts.of(
                failure));
        if (failures == 1) {
            auditLog.recordInNewTransaction(AuditEntry.builder(SubscriptionAuditAction.REVOKE_FAILED)
                    .actor(AuditActor.system())
                    .target(CommerceAuditAction.ORDER, credential.orderId())
                    .detail("enrollment", credential.enrollRef())
                    .detail("provider", credential.provider())
                    .build());
        }
    }
}
