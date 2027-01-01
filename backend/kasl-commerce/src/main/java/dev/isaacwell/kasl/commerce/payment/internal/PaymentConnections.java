package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.OrderGuardStage;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.OrderGuards;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.ProviderConnections;
import dev.isaacwell.kasl.commerce.internal.ProviderFailure;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.payment.PaymentBridge;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.ReturnedFailure;
import dev.isaacwell.kasl.core.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 결제창으로 이동하고 돌아온 요청의 처리. 돌아온 요청의 값은 누구나 만들 수 있으므로 업체의 결제 번호만 저장하고, 결과는 업체의 응답으로만 정한다.
 *
 * <p>
 * 확정은 시도마다 한 번만 요청한다: 주문 행과 결제 행을 잠그고 {@code READY}에서 {@code CONFIRMING}으로 변경한 요청만 업체를 호출한다.
 */
public class PaymentConnections implements ProviderConnections.Payments {

    private static final int MAX_PROVIDER_ID = 200;

    private static final Logger log = LoggerFactory.getLogger(PaymentConnections.class);

    private final AttemptStore attempts;

    private final PaymentGateway gateway;

    private final PaymentReconciler reconciler;

    private final PaymentExecution execution;

    private final OrderStore orders;

    private final OrderGuards guards;

    private final PaymentTitles titles;

    private final PaymentPages pages;

    private final MessageSource messages;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param attempts
     *            결제 시도
     * @param gateway
     *            업체 구현
     * @param reconciler
     *            응답의 반영
     * @param execution
     *            조회와 이어서 할 일
     * @param orders
     *            주문
     * @param guards
     *            승인 전 사이트의 확인
     * @param titles
     *            업체에 보내는 상품 이름
     * @param pages
     *            응답
     * @param messages
     *            문구 사전
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public PaymentConnections(AttemptStore attempts, PaymentGateway gateway, PaymentReconciler reconciler,
            PaymentExecution execution, OrderStore orders, OrderGuards guards, PaymentTitles titles,
            PaymentPages pages, MessageSource messages, PlatformTransactionManager transactionManager, Clock clock) {
        this.attempts = attempts;
        this.gateway = gateway;
        this.reconciler = reconciler;
        this.execution = execution;
        this.orders = orders;
        this.guards = guards;
        this.titles = titles;
        this.pages = pages;
        this.messages = messages;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public ResponseEntity<String> launch(String token, HttpServletRequest request, Locale locale) {
        Attempt attempt = find(token);
        PaymentProvider provider = gateway.require(attempt.provider());
        Instant now = clock.instant();
        boolean open = Boolean.TRUE.equals(transaction.execute(status -> {
            StoredOrder order = orders.lock(attempt.orderId());
            Instant until = order.payableUntilOrNull();
            boolean payable = order.status() == OrderStatus.PENDING && (until == null || until.isAfter(now)) && attempts
                    .lock(order.id(), attempt.id())
                    .status() == AttemptStatus.READY;
            if (payable) {
                // 대금이 확정될 수 있는 시간은 결제창을 연 때부터 계산한다
                Instant settlesBy = now.plus(provider.settlementWindow());
                attempts.extendWindow(attempt.id(), settlesBy, PaymentPages.firstCheck(now, settlesBy));
            }
            return payable;
        }));
        StoredOrder order = orders.require(attempt.orderId());
        if (!open) {
            return pages.toResult(order);
        }
        try {
            PaymentValues.Begin begin = new PaymentValues.Begin(attempt.reference(), attempt.amountWon(),
                    titles.of(order, order.locale()), PaymentValues.servicePeriod(order), pages.url(token, "return"),
                    pages.url(token, "cancel"), order.locale(), Set.of(PaymentMethodKind.values()), PaymentValues.buyer(
                            order, provider));
            PaymentLaunch launch = ProviderFailure.guard(() -> provider.begin(begin));
            URI redirect = launch.redirect();
            if (redirect != null) {
                return pages.redirect(redirect);
            }
            PaymentBridge bridge = provider.bridge()
                    .orElseThrow(() -> new IllegalStateException("결제대행 업체의 구현이 연결 페이지의 내용(bridge)을 선언하지 않았습니다: "
                            + provider.key()));
            return pages.bridge(request, order, token, provider.key(), bridge, launch);
        } catch (RuntimeException e) {
            log.error("결제창을 열지 못했습니다: 주문 {}, 결제 {}, {}", order.id(), attempt.id(), FailureTexts.of(e));
            boolean rejected = e instanceof PaymentProviderException;
            failReady(attempt, null, rejected
                    ? PaymentReconciler.categoryOf((PaymentProviderException) e)
                    : PaymentFailureCategory.PROVIDER_ERROR, null,
                    rejected
                            ? ((PaymentProviderException) e).buyerText()
                            : null);
            return pages.toResult(order);
        }
    }

    @Override
    public ResponseEntity<String> returned(String token, Map<String, List<String>> parameters) {
        return back(find(token), parameters, false);
    }

    @Override
    public ResponseEntity<String> cancelled(String token, Map<String, List<String>> parameters) {
        return back(find(token), parameters, true);
    }

    private Attempt find(String token) {
        return attempts.findByToken(LaunchToken.hashOf(token))
                .orElseThrow(NotFoundException::new);
    }

    private ResponseEntity<String> back(Attempt attempt, Map<String, List<String>> parameters, boolean cancelUrl) {
        PaymentProvider provider = gateway.require(attempt.provider());
        PaymentReturn returned = PaymentValues.returned(attempt, parameters);
        String providerId = read(attempt, () -> provider.providerPaymentId(returned)
                .filter(id -> !id.isBlank() && id.length() <= MAX_PROVIDER_ID));
        ReturnedFailure failure = read(attempt, () -> provider.returnedFailure(returned));
        StoredOrder order = orders.require(attempt.orderId());
        remember(attempt, providerId);
        if (failure != null && failure.kind() != ReturnedFailure.Kind.BUYER_CANCELLED) {
            failReady(attempt, providerId, failure.kind() == ReturnedFailure.Kind.REJECTED
                    ? PaymentFailureCategory.REJECTED
                    : PaymentFailureCategory.OTHER, null, failure.buyerText());
            return pages.toResult(order);
        }
        if (failure != null || cancelUrl) {
            return attempt.status() == AttemptStatus.READY && order.status() == OrderStatus.PENDING && nothingPaid(
                    order)
                            ? pages.toConfirmation(order)
                            : pages.toResult(order);
        }
        if (PaymentGateway.supports(provider, PaymentCapability.CAPTURED_BEFORE_RETURN)) {
            checkCaptured(attempt);
        } else {
            confirm(attempt, order, provider, returned, providerId);
        }
        execution.completeReturned(attempt);
        return pages.toResult(order);
    }

    /** 돌아온 요청의 값을 읽는다. 값은 누구나 만들 수 있으므로 읽지 못해도 오류로 응답하지 않고, 값이 없는 것으로 처리한다. */
    private static <T> @Nullable T read(Attempt attempt, Supplier<Optional<T>> reader) {
        try {
            return reader.get()
                    .orElse(null);
        } catch (RuntimeException e) {
            log.warn("결제창에서 돌아온 요청의 값을 읽지 못했습니다: 결제 {}, {}", attempt.id(), e.getClass()
                    .getSimpleName());
            return null;
        }
    }

    /**
     * 확정하지 않게 되더라도 업체의 결제 번호를 저장한다: 참조 번호로 조회하지 못하는 업체에서는 이 번호가 뒤늦은 결제를 찾는 유일한 방법이다. 이미 저장한 번호는 변경하지 않는다.
     */
    private void remember(Attempt attempt, @Nullable String providerId) {
        if (providerId != null && attempt.providerPaymentId() == null) {
            transaction.executeWithoutResult(status -> {
                orders.lock(attempt.orderId());
                if (attempts.lock(attempt.orderId(), attempt.id())
                        .providerPaymentId() == null) {
                    attempts.rememberProviderId(attempt.id(), providerId);
                }
            });
        }
    }

    private void failReady(Attempt attempt, @Nullable String providerId, PaymentFailureCategory category,
            @Nullable String code, @Nullable String text) {
        transaction.executeWithoutResult(status -> {
            orders.lock(attempt.orderId());
            Attempt locked = attempts.lock(attempt.orderId(), attempt.id());
            if (locked.status() != AttemptStatus.READY) {
                return;
            }
            if (providerId != null) {
                attempts.rememberProviderId(attempt.id(), providerId);
            }
            attempts.markFailed(attempt.id(), category, code, text);
        });
    }

    /** 돌아오기 전에 대금이 확정되는 업체: 결과를 확인하는 상태로 변경해 다시 결제하지 못하게 하고 조회한다. 승인 전의 확인은 이미 늦었으므로 호출하지 않는다. */
    private void checkCaptured(Attempt attempt) {
        markChecking(attempt);
        if (attempts.require(attempt.id())
                .closedAt() == null) {
            execution.inquireNow(attempt.id());
        }
    }

    private void markChecking(Attempt attempt) {
        transaction.executeWithoutResult(status -> {
            StoredOrder order = orders.lock(attempt.orderId());
            if (order.status() == OrderStatus.PENDING && startable(attempt)) {
                Instant now = clock.instant();
                attempts.markChecking(attempt.id(), AttemptStatus.UNKNOWN, now, now.plus(
                        PaymentExecution.CONFIRM_LIMIT));
            }
        });
    }

    /**
     * 결제창을 닫은 주문에 결제된 금액이 없는지. 돌아온 뒤 확정을 요청해야 하는 업체는 요청하지 않았으면 결제되지 않았다. 돌아오기 전에 대금이 확정되는 업체는 취소하고 돌아와도 결제되었을 수 있어
     * 조회한다. 조회하지 못하면 결과를 확인하는 상태로 변경한다: 결제되지 않았다고 안내하거나 다시 결제하게 하지 않는다.
     */
    private boolean nothingPaid(StoredOrder order) {
        for (Attempt candidate : attempts.ofOrder(order.id())) {
            if (candidate.status() == AttemptStatus.READY && capturedBeforeReturn(candidate) && !execution
                    .inquireAnswered(candidate.id())) {
                markChecking(candidate);
            }
        }
        return attempts.ofOrder(order.id())
                .stream()
                .noneMatch(candidate -> candidate.status()
                        .checking() || candidate.status() == AttemptStatus.PAID || candidate.rejected());
    }

    /** 구현이 없어진 업체의 시도는 조회할 수 없으므로 결제되었을 수 있는 것으로 다룬다. */
    private boolean capturedBeforeReturn(Attempt attempt) {
        return gateway.find(attempt.provider())
                .map(provider -> PaymentGateway.supports(provider, PaymentCapability.CAPTURED_BEFORE_RETURN))
                .orElse(true);
    }

    /** 잠근 주문의 시도를 진행할 수 있는지: 이 시도가 열려 있고, 다른 시도를 확인하는 중이거나 결제하지 않았다. */
    private boolean startable(Attempt attempt) {
        List<Attempt> all = attempts.lockOfOrder(attempt.orderId());
        return all.stream()
                .allMatch(candidate -> candidate.id() == attempt.id()
                        ? candidate.status() == AttemptStatus.READY
                        : !candidate.status()
                                .checking() && candidate.status() != AttemptStatus.PAID);
    }

    private void confirm(Attempt attempt, StoredOrder order, PaymentProvider provider, PaymentReturn returned,
            @Nullable String providerId) {
        if (attempt.status() != AttemptStatus.READY || order.status() != OrderStatus.PENDING) {
            return;
        }
        Instant now = clock.instant();
        if (now.isAfter(attempt.settlesBy()
                .minus(PaymentExecution.confirmLimit(provider)))) {
            failReady(attempt, providerId, PaymentFailureCategory.WINDOW_EXPIRED, "window-closed", null);
            return;
        }
        if (providerId == null && !PaymentGateway.supports(provider, PaymentCapability.INQUIRE_BY_ATTEMPT_REF)) {
            // 확정의 응답을 받지 못하면 조회할 방법이 없다
            failReady(attempt, null, PaymentFailureCategory.OTHER, PaymentReconciler.MISMATCH, null);
            return;
        }
        OrderGuards.Outcome outcome = guards.check(order.id(), OrderGuardStage.PAYMENT_APPROVAL);
        if (outcome.refused()) {
            failReady(attempt, providerId, PaymentFailureCategory.OTHER, CommerceErrors.SITE_REFUSED, messages
                    .getMessage(outcome.messageKey(), outcome.arguments()
                            .toArray(), order.locale()));
            return;
        }
        if (!startConfirm(attempt, providerId, PaymentExecution.confirmLimit(provider))) {
            return;
        }
        PaymentReconciler.Result result;
        try {
            result = reconciler.apply(attempt.id(), ProviderFailure.guard(() -> provider.complete(returned)), now);
        } catch (RuntimeException e) {
            log.warn("결제의 확정이 끝나지 못했습니다: 주문 {}, 결제 {}, {}", order.id(), attempt.id(), FailureTexts.of(e));
            result = reconciler.failed(attempt.id(), e);
        }
        execution.follow(result);
    }

    /** 확정을 요청하는 상태로 변경한다. 같은 시도나 같은 주문의 다른 시도가 먼저 시작했으면 거짓이다. */
    private boolean startConfirm(Attempt attempt, @Nullable String providerId, Duration limit) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            StoredOrder order = orders.lock(attempt.orderId());
            boolean startable = startable(attempt);
            if (order.status() != OrderStatus.PENDING) {
                return Boolean.FALSE;
            }
            Attempt locked = attempts.require(attempt.id());
            if (locked.status() != AttemptStatus.READY) {
                return Boolean.FALSE;
            }
            boolean usedByOther = providerId != null && attempts.usedByOther(attempt, providerId);
            if (!startable || usedByOther) {
                attempts.markFailed(attempt.id(), PaymentFailureCategory.OTHER, startable
                        ? PaymentReconciler.MISMATCH
                        : "duplicate", null);
                return Boolean.FALSE;
            }
            if (providerId != null) {
                attempts.rememberProviderId(attempt.id(), providerId);
            }
            Instant now = clock.instant();
            attempts.markChecking(attempt.id(), AttemptStatus.CONFIRMING, now, now.plus(limit));
            return Boolean.TRUE;
        }));
    }

    @Override
    public ResponseEntity<byte[]> script(String providerKey) {
        String location = gateway.find(providerKey)
                .flatMap(PaymentProvider::bridge)
                .map(PaymentBridge::localScript)
                .orElseThrow(NotFoundException::new);
        PaymentProvider provider = gateway.require(providerKey);
        ClassPathResource resource = new ClassPathResource(location, provider.getClass()
                .getClassLoader());
        try {
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noCache())
                    .contentType(new MediaType("text", "javascript", StandardCharsets.UTF_8))
                    .body(resource.getContentAsByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException("연결 페이지의 스크립트를 읽지 못했습니다: " + location, e);
        }
    }
}
