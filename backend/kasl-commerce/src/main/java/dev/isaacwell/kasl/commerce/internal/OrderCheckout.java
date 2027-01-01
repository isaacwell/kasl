package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.OrderGuardStage;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 구매자가 주문 확인 화면에서 "결제"나 "주문 확정"을 누른 때의 처리.
 */
public class OrderCheckout {

    /** 주문 하나의 결제를 시작하는 횟수. */
    static final RateLimitPolicy START = RateLimitPolicy.of("commerce.checkout-start", 5, Duration.ofMinutes(1));

    private final OrderStore store;

    private final OrderNotices notices;

    private final OrderGuards guards;

    private final OrderReadiness readiness;

    private final OrderCompletion completion;

    private final Supplier<List<CheckoutStarter>> starters;

    private final RateLimiter rateLimiter;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            주문
     * @param notices
     *            확인하는 문구
     * @param guards
     *            결제 전 사이트의 확인
     * @param readiness
     *            주문을 받을 준비
     * @param completion
     *            주문의 확인
     * @param starters
     *            결제창과 등록 창
     * @param rateLimiter
     *            횟수 제한
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public OrderCheckout(OrderStore store, OrderNotices notices, OrderGuards guards, OrderReadiness readiness,
            OrderCompletion completion, Supplier<List<CheckoutStarter>> starters, RateLimiter rateLimiter,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.notices = notices;
        this.guards = guards;
        this.readiness = readiness;
        this.completion = completion;
        this.starters = starters;
        this.rateLimiter = rateLimiter;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 구매자가 확인한 항목.
     *
     * @param item
     *            항목
     * @param lineSeq
     *            상품에 대한 항목이면 상품의 순서
     * @param textHash
     *            화면이 표시한 문구의 해시
     */
    public record Confirmed(String item, @Nullable Integer lineSeq, String textHash) {
    }

    /** 결제하는 방법. 주문 확인 화면의 버튼을 정한다. */
    public enum Action {

        /** 결제할 금액이 없어 바로 확정한다. */
        CONFIRM,

        /** 결제창으로 이동한다. */
        PAY,

        /** 지금은 결제할 수 없다. */
        UNAVAILABLE
    }

    /** 구매자의 주문 확인 화면. */
    public record Page(StoredOrder order, List<OrderNotices.Notice> notices, Action action) {

        /** 이 주문에 적용될 이용약관의 버전. 시행 중인 약관이 없으면 {@code null}이다. */
        public @Nullable Integer termsVersion() {
            return notices.stream()
                    .map(OrderNotices.Notice::terms)
                    .filter(Objects::nonNull)
                    .map(OrderTerms::version)
                    .findFirst()
                    .orElse(null);
        }
    }

    /**
     * 구매자가 주문을 확인하는 화면의 내용. 확인할 수 없는 주문이면 이유를 알리고 거부한다.
     *
     * @param orderNumber
     *            주문 번호
     * @param memberId
     *            구매자인 회원
     * @param locale
     *            구매자의 언어
     */
    public Page page(String orderNumber, long memberId, Locale locale) {
        StoredOrder order = store.requireOwn(orderNumber, memberId);
        requirePayable(order);
        return new Page(order, notices.ofConfirmation(order, locale), actionOf(order));
    }

    /** 그 주문을 확인하는 화면의 버튼. */
    public Action actionOf(StoredOrder order) {
        if (order.totalWon() == 0 && order.recurringOrNull() == null) {
            return Action.CONFIRM;
        }
        return starterOf(order) == null ? Action.UNAVAILABLE : Action.PAY;
    }

    /**
     * 구매자의 확인을 기록하고 결제를 시작한다. 결제할 금액이 없으면 바로 주문을 확인한다.
     *
     * @param orderNumber
     *            주문 번호
     * @param memberId
     *            구매자인 회원
     * @param confirmed
     *            구매자가 확인한 항목
     * @param locale
     *            구매자의 언어
     * @return 구매자가 이동할 주소. 바로 확인했으면 {@code null}이다
     */
    public @Nullable String confirm(String orderNumber, long memberId, List<Confirmed> confirmed, Locale locale) {
        StoredOrder order = store.requireOwn(orderNumber, memberId);
        requirePayable(order);
        List<OrderNotices.Notice> required = matched(order, confirmed, locale);
        readiness.require(order.recurringOrNull() != null);
        Action action = actionOf(order);
        CheckoutStarter starter = action == Action.PAY ? starterOf(order) : null;
        if (action == Action.UNAVAILABLE) {
            throw CommerceErrors.coded(CommerceErrors.PAYMENT_UNAVAILABLE, "payment-unavailable");
        }
        if (starter != null) {
            starter.requireStartable(order);
        }
        requireWithinLimit(order.id());
        requireSiteApproval(order.id());
        if (starter == null) {
            confirmFree(order.id(), required);
            return null;
        }
        Supplier<String> launch = transaction.execute(status -> open(order.id(), required, starter, locale));
        return Objects.requireNonNull(launch, "launch")
                .get();
    }

    private Supplier<String> open(long orderId, List<OrderNotices.Notice> confirmed, CheckoutStarter starter,
            Locale locale) {
        StoredOrder locked = store.lock(orderId);
        requirePayable(locked);
        Instant now = clock.instant();
        store.recordConfirmations(orderId, confirmed, now);
        return starter.open(locked, locale);
    }

    private void confirmFree(long orderId, List<OrderNotices.Notice> confirmed) {
        switch (completion.completeFree(orderId, confirmed)) {
            case CONFIRMED -> {
            }
            case ALREADY_CONFIRMED -> throw CommerceErrors.coded(CommerceErrors.ALREADY_CONFIRMED, "order-confirmed");
            case NOT_CONFIRMABLE -> throw changed(store.require(orderId));
            case FAILED -> throw CommerceErrors.conflict("confirm-failed");
        }
    }

    /** 확인·결제할 수 있는 주문인지. 결과를 확인하는 중이거나 결제한 주문은 다시 결제하지 못한다. */
    private void requirePayable(StoredOrder order) {
        if (order.status() == OrderStatus.VOID) {
            throw changed(order);
        }
        if (order.status() != OrderStatus.PENDING) {
            throw CommerceErrors.coded(CommerceErrors.ALREADY_CONFIRMED, "order-confirmed");
        }
        Instant until = order.payableUntilOrNull();
        if (until != null && !until.isAfter(clock.instant())) {
            throw CommerceErrors.conflict("payable-expired");
        }
        List<AttemptStatus> attempts = store.attempts(order.id());
        if (attempts.contains(AttemptStatus.PAID)) {
            throw CommerceErrors.coded(CommerceErrors.PAYMENT_IN_PROGRESS, "payment-processing");
        }
        if (attempts.stream()
                .anyMatch(AttemptStatus::checking)) {
            throw CommerceErrors.coded(CommerceErrors.PAYMENT_IN_PROGRESS, "payment-checking");
        }
    }

    private RuntimeException changed(StoredOrder order) {
        return CommerceErrors.orderChanged(store.replacementNumber(order));
    }

    /** 필요한 항목을 모두 확인했고, 화면이 표시한 문구가 지금의 문구와 같은지. */
    private List<OrderNotices.Notice> matched(StoredOrder order, List<Confirmed> confirmed, Locale locale) {
        List<OrderNotices.Notice> required = notices.ofConfirmation(order, locale);
        for (OrderNotices.Notice notice : required) {
            Confirmed found = confirmed.stream()
                    .filter(item -> item.item()
                            .equals(notice.item()) && Objects.equals(item.lineSeq(), notice.lineSeq()))
                    .findFirst()
                    .orElse(null);
            if (found == null) {
                String field = notice.lineSeq() == null
                        ? "confirmed." + notice.item()
                        : "confirmed." + notice.item() + "." + notice.lineSeq();
                throw InvalidInputException.of(field, "kasl.commerce.error.confirmation-required");
            }
            if (!found.textHash()
                    .equals(notice.textHash())) {
                throw CommerceErrors.coded(CommerceErrors.NOTICES_CHANGED, "notices-changed");
            }
        }
        return required;
    }

    private void requireWithinLimit(long orderId) {
        RateLimitResult result = rateLimiter.hit(START, String.valueOf(orderId));
        if (!result.allowed()) {
            throw new RateLimitExceededException(result);
        }
    }

    private void requireSiteApproval(long orderId) {
        OrderGuards.Outcome outcome = guards.check(orderId, OrderGuardStage.CONFIRM);
        if (outcome.refused()) {
            throw CommerceErrors.refusedBySite(outcome.messageKey(), outcome.arguments()
                    .toArray());
        }
    }

    private @Nullable CheckoutStarter starterOf(StoredOrder order) {
        return starters.get()
                .stream()
                .filter(starter -> starter.supports(order))
                .findFirst()
                .orElse(null);
    }
}
