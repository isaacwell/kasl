package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.WithdrawalChannel;
import dev.isaacwell.kasl.commerce.WithdrawalRequest;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.ContractDocumentView;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.MyOrderDetail;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.MyOrderSummary;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderConfirmRequest;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderConfirmResult;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderConfirmationPage;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.PaymentStatusView;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.MyWithdrawal;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalCreateRequest;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import jakarta.validation.Valid;
import java.util.Locale;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 구매자(회원)의 주문 API. 없는 주문과 다른 회원의 주문은 같은 404다. */
@RestController
public class OrderBuyerController {

    /** 주소. */
    public static final String BASE = CommerceFeature.BUYER_API + "/orders";

    /** 신청한 청약철회의 취소. */
    public static final String WITHDRAWAL_CANCEL = CommerceFeature.BUYER_API + "/withdrawals/{id}/cancel";

    private final OrderViews views;

    private final OrderCheckout checkout;

    private final OrderStore store;

    private final Supplier<@Nullable ContractDocuments> contracts;

    private final Supplier<@Nullable WithdrawalOperations> withdrawals;

    /**
     * @param views
     *            화면의 응답
     * @param checkout
     *            확인과 결제의 시작
     * @param store
     *            주문
     * @param contracts
     *            계약 문서
     * @param withdrawals
     *            청약철회
     */
    public OrderBuyerController(OrderViews views, OrderCheckout checkout, OrderStore store,
            Supplier<@Nullable ContractDocuments> contracts, Supplier<@Nullable WithdrawalOperations> withdrawals) {
        this.views = views;
        this.checkout = checkout;
        this.store = store;
        this.contracts = contracts;
        this.withdrawals = withdrawals;
    }

    /** 내 주문. */
    @GetMapping(BASE)
    ResponseEntity<PageResponse<MyOrderSummary>> list(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, PageRequestParams page) {
        return BuyerResponses.noStore(views.mine(member.id(), page));
    }

    /** 상세. */
    @GetMapping(BASE + "/{orderNumber}")
    ResponseEntity<MyOrderDetail> get(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable String orderNumber, Locale locale) {
        return BuyerResponses.noStore(views.myDetail(orderNumber, member.id(), locale));
    }

    /** 주문 확인 화면의 내용과 확인할 문구. 확인할 수 없는 주문이면 409와 이유다. */
    @GetMapping(BASE + "/{orderNumber}/confirmation")
    ResponseEntity<OrderConfirmationPage> confirmation(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable String orderNumber, Locale locale) {
        return BuyerResponses.noStore(views.confirmation(checkout.page(orderNumber, member.id(), locale),
                locale));
    }

    /** 주문을 확인한다. 결제할 금액이 없으면 확정하고, 그 밖에는 결제를 시작해 이동할 주소를 돌려준다. */
    @PostMapping(BASE + "/{orderNumber}/confirm")
    ResponseEntity<OrderConfirmResult> confirm(@CurrentMember MemberPrincipal member,
            @PathVariable String orderNumber, @Valid @RequestBody OrderConfirmRequest body, Locale locale) {
        String launchPath = checkout.confirm(orderNumber, member.id(), body.confirmed()
                .stream()
                .map(item -> new OrderCheckout.Confirmed(item.item(), item.lineSeq(), item.textHash()))
                .toList(), locale);
        return BuyerResponses.noStore(new OrderConfirmResult(launchPath == null, launchPath));
    }

    /** 결제의 결과. 결과를 확인하는 동안 화면이 반복해서 조회한다. */
    @GetMapping(BASE + "/{orderNumber}/payment")
    ResponseEntity<PaymentStatusView> payment(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable String orderNumber) {
        return BuyerResponses.noStore(views.paymentStatus(orderNumber, member.id()));
    }

    /** 계약 내용을 적은 문서. */
    @GetMapping(BASE + "/{orderNumber}/contract")
    ResponseEntity<ContractDocumentView> contract(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable String orderNumber) {
        StoredOrder order = store.requireOwn(orderNumber, member.id());
        return BuyerResponses.noStore(Operations.require(contracts)
                .find(order.id())
                .orElseThrow(NotFoundException::new));
    }

    /** 청약철회를 신청한다. */
    @PostMapping(BASE + "/{orderNumber}/withdrawals")
    ResponseEntity<MyWithdrawal> requestWithdrawal(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            @PathVariable String orderNumber, @Valid @RequestBody WithdrawalCreateRequest body) {
        StoredOrder order = store.requireOwn(orderNumber, member.id());
        WithdrawalRequest.Builder request = WithdrawalRequest.builder(order.id(), body.ground(),
                WithdrawalChannel.SCREEN)
                .detail(body.detail());
        if (body.knownOn() != null) {
            request.knownOn(body.knownOn());
        }
        WithdrawalInputs.items(request, body.items());
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore()
                        .cachePrivate())
                .body(Operations.require(withdrawals)
                        .requestByBuyer(member.id(), request.build()));
    }

    /** 처리 전의 청약철회 신청을 취소한다. */
    @PostMapping(WITHDRAWAL_CANCEL)
    ResponseEntity<MyWithdrawal> cancelWithdrawal(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id) {
        return BuyerResponses.noStore(Operations.require(withdrawals)
                .cancelByBuyer(member.id(), id));
    }
}
