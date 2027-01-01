package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.commerce.SupplyReport;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminOrderDetail;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderSupplyRequest;
import dev.isaacwell.kasl.core.InvalidInputException;
import java.time.Clock;
import org.springframework.transaction.support.TransactionTemplate;

/** 관리자가 주문 화면에서 하는 처리. */
public class OrderAdmin {

    private final Orders orders;

    private final OrderStore store;

    private final OrderCompletion completion;

    private final OrderViews views;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param orders
     *            주문
     * @param store
     *            주문의 저장소
     * @param completion
     *            주문의 확인
     * @param views
     *            화면의 응답
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param clock
     *            시계
     */
    public OrderAdmin(Orders orders, OrderStore store, OrderCompletion completion, OrderViews views, AuditLog auditLog,
            TransactionTemplate transaction, Clock clock) {
        this.orders = orders;
        this.store = store;
        this.completion = completion;
        this.views = views;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** 공급의 시작이나 끝을 기록한다. */
    public AdminOrderDetail supply(long orderId, OrderSupplyRequest request) {
        StoredOrder order = store.require(orderId);
        if (request.at()
                .isAfter(clock.instant())) {
            throw InvalidInputException.of("at", "kasl.commerce.error.supply-in-future");
        }
        if (order.confirmedAtOrNull() == null) {
            throw CommerceErrors.conflict("supply-status");
        }
        SupplyReport report = request.completed()
                ? SupplyReport.completed(orderId, request.at())
                : SupplyReport.started(orderId, request.at());
        Integer lineSeq = request.lineSeq();
        orders.reportSupply(lineSeq == null ? report : report.line(lineSeq));
        return views.detail(orderId);
    }

    /** 결제되었지만 확인하지 못한 주문을 다시 처리한다. */
    public AdminOrderDetail retry(long orderId) {
        StoredOrder order = store.require(orderId);
        if (order.status() != OrderStatus.PENDING || !store.hasSettledPayment(orderId)) {
            throw CommerceErrors.conflict("retry-status");
        }
        transaction
                .executeWithoutResult(status -> auditLog.record(AuditEntry.builder(CommerceAuditAction.FOLLOWUP_RETRY)
                        .target(CommerceAuditAction.ORDER, orderId, order.orderNumber())
                        .build()));
        if (completion.completePaid(orderId) == OrderCompletion.Result.FAILED) {
            throw CommerceErrors.conflict("retry-failed");
        }
        return views.detail(orderId);
    }
}
