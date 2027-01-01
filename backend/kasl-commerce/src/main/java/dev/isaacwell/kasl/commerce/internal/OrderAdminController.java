package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminOrderDetail;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminOrderSummary;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderFilter;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderSupplyRequest;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.PaymentCancelRequest;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.validation.Valid;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자의 주문 API. */
@RestController
public class OrderAdminController {

    /** 주소. */
    public static final String BASE = CommerceFeature.ADMIN_API + "/orders";

    private final OrderAdmin admin;

    private final OrderViews views;

    private final OrderListQueries queries;

    private final Supplier<@Nullable PaymentOperations> payments;

    private final Supplier<@Nullable RefundOperations> refunds;

    private final Supplier<@Nullable ContractDocuments> contracts;

    /**
     * @param admin
     *            관리자의 처리
     * @param views
     *            화면의 응답
     * @param queries
     *            목록
     * @param payments
     *            결제의 실행
     * @param refunds
     *            환급의 실행
     * @param contracts
     *            계약 문서
     */
    public OrderAdminController(OrderAdmin admin, OrderViews views, OrderListQueries queries,
            Supplier<@Nullable PaymentOperations> payments, Supplier<@Nullable RefundOperations> refunds,
            Supplier<@Nullable ContractDocuments> contracts) {
        this.admin = admin;
        this.views = views;
        this.queries = queries;
        this.payments = payments;
        this.refunds = refunds;
        this.contracts = contracts;
    }

    /** 목록. */
    @GetMapping(BASE)
    @RequiresPermission(menu = CommerceFeature.ORDERS_MENU, action = PermissionAction.VIEW)
    PageResponse<AdminOrderSummary> list(@RequestParam(defaultValue = "ALL") OrderFilter filter,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return queries.list(filter, q, page);
    }

    /** 상세. */
    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = CommerceFeature.ORDERS_MENU, action = PermissionAction.VIEW)
    AdminOrderDetail get(@PathVariable long id) {
        return views.detail(id);
    }

    /** 공급의 기록. */
    @PostMapping(BASE + "/{id}/supply")
    @RequiresPermission(menu = CommerceFeature.ORDERS_MENU, action = PermissionAction.UPDATE)
    AdminOrderDetail supply(@PathVariable long id, @Valid @RequestBody OrderSupplyRequest body) {
        return admin.supply(id, body);
    }

    /** 결제 상태를 업체에 다시 확인한다. */
    @PostMapping(BASE + "/{id}/payment-check")
    @RequiresPermission(menu = CommerceFeature.ORDERS_MENU, action = PermissionAction.UPDATE)
    AdminOrderDetail checkPayment(@PathVariable long id) {
        Operations.require(payments)
                .recheck(id);
        return views.detail(id);
    }

    /** 결제된 주문의 처리를 다시 시도한다. */
    @PostMapping(BASE + "/{id}/retry")
    @RequiresPermission(menu = CommerceFeature.ORDERS_MENU, action = PermissionAction.UPDATE)
    AdminOrderDetail retry(@PathVariable long id) {
        return admin.retry(id);
    }

    /** 결제되었지만 확인하지 못한 주문의 결제를 취소한다. */
    @PostMapping(BASE + "/{id}/cancel-payment")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminOrderDetail cancelPayment(@PathVariable long id, @Valid @RequestBody PaymentCancelRequest body) {
        Operations.require(refunds)
                .cancelPayment(id, body.reason());
        return views.detail(id);
    }

    /** 계약 문서를 구매자에게 다시 보낸다. */
    @PostMapping(BASE + "/{id}/contract/resend")
    @RequiresPermission(menu = CommerceFeature.ORDERS_MENU, action = PermissionAction.UPDATE)
    AdminOrderDetail resendContract(@PathVariable long id) {
        Operations.require(contracts)
                .resend(id);
        return views.detail(id);
    }
}
