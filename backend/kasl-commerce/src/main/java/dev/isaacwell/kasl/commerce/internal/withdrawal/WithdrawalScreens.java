package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.OrderLineView;
import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalAcceptance;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalRejection;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalRequest;
import dev.isaacwell.kasl.commerce.WithdrawalStatus;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderViews;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.AdminWithdrawalDetail;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.AdminWithdrawalItem;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.AdminWithdrawalSummary;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.MyWithdrawal;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.MyWithdrawalInfo;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.OrdinaryRejection;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.RejectionOption;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.ShortfallOption;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalFilter;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalItem;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalQuantity;
import dev.isaacwell.kasl.commerce.internal.WithdrawalOperations;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/** 구매자와 관리자의 화면이 사용하는 청약철회의 조회와 처리. */
public class WithdrawalScreens implements WithdrawalOperations {

    private final WithdrawalService service;

    private final WithdrawalStore store;

    private final OrderStore orders;

    private final WithdrawalRules rules;

    private final RefundDeadlines deadlines;

    private final Supplier<OrderViews> views;

    private final Supplier<@Nullable RefundOperations> refunds;

    private final MessageSource messages;

    private final Clock clock;

    /**
     * @param service
     *            접수와 처리
     * @param store
     *            청약철회
     * @param orders
     *            주문
     * @param rules
     *            거절의 근거
     * @param deadlines
     *            환급 기한
     * @param views
     *            상품과 비용의 응답
     * @param refunds
     *            환급의 이력
     * @param messages
     *            문구
     * @param clock
     *            시각
     */
    public WithdrawalScreens(WithdrawalService service, WithdrawalStore store, OrderStore orders, WithdrawalRules rules,
            RefundDeadlines deadlines, Supplier<OrderViews> views, Supplier<@Nullable RefundOperations> refunds,
            MessageSource messages, Clock clock) {
        this.service = service;
        this.store = store;
        this.orders = orders;
        this.rules = rules;
        this.deadlines = deadlines;
        this.views = views;
        this.refunds = refunds;
        this.messages = messages;
        this.clock = clock;
    }

    @Override
    public MyWithdrawalInfo infoOf(StoredOrder order) {
        StoredEligibility eligibility = service.eligibility(order);
        return new MyWithdrawalInfo(eligibility.open(), eligibility.untilOrNull(), eligibility
                .untilNotAsAgreedOrNull(),
                eligibility.restrictedLines()
                        .stream()
                        .map(OrderLineView::seq)
                        .toList(),
                eligibility.available()
                        .entrySet()
                        .stream()
                        .map(entry -> new WithdrawalQuantity(entry.getKey(), entry.getValue()))
                        .toList(),
                store.load(order)
                        .stream()
                        .map(this::mine)
                        .toList());
    }

    private MyWithdrawal mine(StoredWithdrawal withdrawal) {
        StoredWithdrawal.Decision decision = withdrawal.decision();
        return new MyWithdrawal(withdrawal.id(), withdrawal.ground(), withdrawal.status(), withdrawal.declaredOn(),
                withdrawal.receivedAt(), withdrawal.items()
                        .stream()
                        .map(WithdrawalScreens::item)
                        .toList(),
                withdrawal.partlyRejected(), RefundDeadlines.rule(withdrawal.refundLines()), withdrawal
                        .refundDueOnOrNull(),
                withdrawal.refundDueUnknown(), withdrawal.returnedOnOrNull(), decision.acceptedWon(), decision
                        .decidedAt(),
                withdrawal.closedAtOrNull(), decision.acceptedGround(), decision.acceptedGroundReason(), decision
                        .shortfallBasis(),
                decision.shortfallReason(), store.corrections(withdrawal));
    }

    private static WithdrawalItem item(StoredWithdrawal.Item item) {
        return new WithdrawalItem(item.line()
                .seq(),
                item.line()
                        .name(),
                item.line()
                        .optionOrNull(),
                item.line()
                        .unitPriceWon(),
                item.quantity(), item.acceptedQuantity(), item.rejectedQuantity(), item.rejectBasis(), item
                        .rejectReason(),
                item.ordinaryBasis(), item.ordinaryReason());
    }

    @Override
    public MyWithdrawal requestByBuyer(long memberId, WithdrawalRequest request) {
        if (!Objects.equals(orders.require(request.orderId())
                .memberIdOrNull(), memberId)) {
            throw new NotFoundException();
        }
        return mine(service.request(request, OrderActors.member(memberId)));
    }

    @Override
    public MyWithdrawal cancelByBuyer(long memberId, long withdrawalId) {
        return mine(service.cancel(memberId, withdrawalId));
    }

    @Override
    public PageResponse<AdminWithdrawalSummary> list(WithdrawalFilter filter, @Nullable String query,
            PageRequestParams page) {
        PageResponse<StoredWithdrawal> found = store.list(filter, query, page);
        return new PageResponse<>(found.items()
                .stream()
                .map(this::summary)
                .toList(), found.page(), found.size(), found.totalItems(), found.totalPages());
    }

    @Override
    public List<AdminWithdrawalSummary> ofOrder(long orderId) {
        return store.load(orders.require(orderId))
                .stream()
                .map(this::summary)
                .toList();
    }

    @Override
    public AdminWithdrawalDetail get(long withdrawalId) {
        return detail(store.require(withdrawalId));
    }

    @Override
    public AdminWithdrawalDetail register(WithdrawalRequest request) {
        return get(service.request(request)
                .id());
    }

    @Override
    public AdminWithdrawalDetail accept(long withdrawalId, WithdrawalAcceptance acceptance) {
        service.accept(withdrawalId, acceptance);
        return get(withdrawalId);
    }

    @Override
    public AdminWithdrawalDetail reject(long withdrawalId, Map<Integer, WithdrawalRejection> rejections) {
        service.reject(withdrawalId, rejections);
        return get(withdrawalId);
    }

    @Override
    public AdminWithdrawalDetail recordReturned(long withdrawalId, LocalDate returnedOn) {
        service.recordReturned(withdrawalId, returnedOn);
        return get(withdrawalId);
    }

    @Override
    public AdminWithdrawalDetail redeliver(long withdrawalId) {
        service.redeliver(withdrawalId);
        return get(withdrawalId);
    }

    private AdminWithdrawalSummary summary(StoredWithdrawal withdrawal) {
        LocalDate dueOn = withdrawal.refundDueOnOrNull();
        return new AdminWithdrawalSummary(withdrawal.id(), withdrawal.order()
                .id(),
                withdrawal.order()
                        .orderNumber(),
                withdrawal.status(), withdrawal.ground(), withdrawal.channel(), withdrawal.declaredOn(), withdrawal
                        .receivedAt(),
                withdrawal.partlyRejected(), withdrawal.returnedOnOrNull(), RefundDeadlines.rule(withdrawal
                        .refundLines()),
                dueOn, withdrawal.refundDueUnknown(), dueOn == null || !unfinished(withdrawal)
                        ? null
                        : deadlines.daysLeft(KstTime.today(clock), dueOn)
                                .orElse(null),
                withdrawal.closedAtOrNull(), withdrawal.undelivered() && withdrawal.delivery()
                        .failedAt() != null);
    }

    private static boolean unfinished(StoredWithdrawal withdrawal) {
        return withdrawal.status() == WithdrawalStatus.REQUESTED || withdrawal.refunding();
    }

    private AdminWithdrawalDetail detail(StoredWithdrawal withdrawal) {
        StoredOrder order = withdrawal.order();
        StoredWithdrawal.Decision decision = withdrawal.decision();
        WithdrawalStore.Paid paid = store.paid(order.id());
        RefundOperations operations = refunds.get();
        List<RefundDtos.AdminRefund> refunded = operations == null
                ? List.of()
                : operations.ofOrder(order.id())
                        .stream()
                        .filter(refund -> Objects.equals(refund.withdrawalId(), withdrawal.id()))
                        .toList();
        return new AdminWithdrawalDetail(summary(withdrawal), withdrawal.detail(), withdrawal.knownOn(), withdrawal
                .registeredBy(),
                withdrawal.contact()
                        .name(),
                withdrawal.contact()
                        .email(),
                paid.paidWon(), paid.refundedWon(), paid.pendingWon(), paid.remainingWon(), delayInterest(withdrawal,
                        paid, refunded),
                adminItems(withdrawal), views.get()
                        .lines(order, KaslLocales.ADMIN_LOCALE),
                views.get()
                        .charges(order, KaslLocales.ADMIN_LOCALE),
                OrderViews.returnCost(order), shortfallOptions(), decision.acceptedWon(), decision.shortfallBasis(),
                decision
                        .shortfallReason(),
                decision.decidedBy(), decision.decidedAt(), refunded,
                withdrawal.delivery()
                        .error(),
                withdrawal.delivery()
                        .failedAt(),
                decision.acceptedGround(), decision.acceptedGroundReason());
    }

    /**
     * 남은 금액을 오늘 환급한다고 가정한 지연배상금. 기한이 지나지 않았거나 처리가 끝났으면 {@code null}. 수락한 뒤에는 환급에 저장한 기한으로 계산해 환급이 끝날 때 확정하는 금액과 같다.
     */
    private @Nullable Long delayInterest(StoredWithdrawal withdrawal, WithdrawalStore.Paid paid,
            List<RefundDtos.AdminRefund> refunds) {
        LocalDate today = KstTime.today(clock);
        if (withdrawal.status() == WithdrawalStatus.REQUESTED) {
            long amount = paid.remainingWon();
            return deadlines.ofRefund(withdrawal, amount)
                    .interest(amount, today);
        }
        int corrected = -1;
        for (int i = 0; i < refunds.size(); i++) {
            if (refunds.get(i)
                    .correctedAt() != null) {
                corrected = i;
            }
        }
        if (!withdrawal.refunding() || corrected + 1 >= refunds.size()) {
            return null;
        }
        // 처음 접수한 환급이 수락한 금액 전체의 기한을 가지고 있다. 금액을 정정했으면 정정한 뒤에 접수한 환급이 가지고 있다
        RefundDtos.AdminRefund first = refunds.get(corrected + 1);
        long left = Math.max(0, withdrawal.acceptedRefundWon()
                .orElse(0L) - store.refundedSince(withdrawal));
        return new RefundDue(first.dueOn(), first.goodsAmountWon() == null ? 0 : first.goodsAmountWon(), first
                .goodsDueOn()).remaining(left)
                .interest(left, today);
    }

    private List<AdminWithdrawalItem> adminItems(StoredWithdrawal withdrawal) {
        boolean open = withdrawal.status() == WithdrawalStatus.REQUESTED;
        WithdrawalRules.Facts facts = service.facts(withdrawal);
        return withdrawal.items()
                .stream()
                .map(item -> new AdminWithdrawalItem(item(item), open
                        ? rejectionOptions(rules.options(facts, item.line()))
                        : List.of(),
                        open && withdrawal.ground() == WithdrawalGround.NOT_AS_AGREED
                                ? ordinaryRejection(facts, item.line())
                                : null))
                .toList();
    }

    private List<RejectionOption> rejectionOptions(List<WithdrawalRules.Option> options) {
        return options.stream()
                .map(option -> new RejectionOption(option.basis(), option.selectable(), option.refusal() == null
                        ? null
                        : text("kasl.commerce.error.withdrawal-refused." + option.refusal()),
                        guide(option.basis())))
                .toList();
    }

    private List<ShortfallOption> shortfallOptions() {
        return Arrays.stream(RefundShortfallBasis.values())
                .map(basis -> new ShortfallOption(basis, !WithdrawalRules.sellerBears(basis), text(
                        "kasl.commerce.withdrawal.shortfall-guide." + basis.name())))
                .toList();
    }

    /** 법령의 단서로 거절할 수 없는 경우의 안내. */
    private @Nullable String guide(WithdrawalRejectionBasis basis) {
        return switch (basis) {
            case DAMAGED_BY_BUYER, SUPPLY_STARTED -> text("kasl.commerce.withdrawal.reject-guide." + basis.name());
            default -> null;
        };
    }

    /** 표시·광고나 계약의 내용과 다르지 않다고 그 상품을 거절할 때 함께 정하는 근거. */
    private OrdinaryRejection ordinaryRejection(WithdrawalRules.Facts facts, StoredOrder.Line line) {
        return rules.ordinaryPassed(facts)
                ? new OrdinaryRejection(WithdrawalRejectionBasis.PERIOD_PASSED, List.of())
                : new OrdinaryRejection(null, rejectionOptions(rules.ordinaryOptions(facts, line)));
    }

    private String text(String key) {
        return messages.getMessage(key, null, KaslLocales.ADMIN_LOCALE);
    }
}
