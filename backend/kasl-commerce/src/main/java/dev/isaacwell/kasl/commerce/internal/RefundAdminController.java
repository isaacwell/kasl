package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.commerce.ManualRefund;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.RefundRequest;
import dev.isaacwell.kasl.commerce.Refunds;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.AdminRefund;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.ManualRefundCreateRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.RefundCreateRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.RefundFilter;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReleaseRequest;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.validation.Valid;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자의 환급 API. 돈이 이동하는 처리는 관리자의 재인증이 필요하다. */
@RestController
public class RefundAdminController {

    /** 주소. */
    public static final String BASE = CommerceFeature.ADMIN_API + "/refunds";

    /** 모듈의 처리만 사용하는 이유. 청약철회의 환급은 청약철회의 수락으로 한다. */
    private static final Set<RefundReason> NOT_SELECTABLE = Set.of(RefundReason.WITHDRAWAL, RefundReason.AUTO_CANCEL,
            RefundReason.PAYMENT_CANCEL, RefundReason.SUBSCRIPTION_CANCEL);

    private final Supplier<@Nullable Refunds> refunds;

    private final Supplier<@Nullable RefundOperations> operations;

    private final Supplier<@Nullable CorrectionOperations> corrections;

    private final Supplier<@Nullable RestoreOperations> restores;

    /**
     * @param refunds
     *            환급
     * @param operations
     *            환급의 조회와 다시 시도
     * @param corrections
     *            금액의 정정
     * @param restores
     *            복원의 안내
     */
    public RefundAdminController(Supplier<@Nullable Refunds> refunds,
            Supplier<@Nullable RefundOperations> operations,
            Supplier<@Nullable CorrectionOperations> corrections, Supplier<@Nullable RestoreOperations> restores) {
        this.refunds = refunds;
        this.operations = operations;
        this.corrections = corrections;
        this.restores = restores;
    }

    /** 목록. */
    @GetMapping(BASE)
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.VIEW)
    PageResponse<AdminRefund> list(@RequestParam(defaultValue = "ALL") RefundFilter filter,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return Operations.require(operations)
                .list(filter, q, page);
    }

    /** 환급한다. */
    @PostMapping(BASE)
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    ResponseEntity<AdminRefund> create(@Valid @RequestBody RefundCreateRequest body) {
        requireReason(body.reason(), body.reasonText());
        long id = Operations.require(refunds)
                .refund(RefundRequest.forOrder(body.orderId()).amountWon(body.amountWon())
                        .reason(body.reason(), body.reasonText()).build())
                .id();
        return created(id);
    }

    /** 결제대행 업체를 거치지 않은 환급을 기록한다. */
    @PostMapping(BASE + "/manual")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    ResponseEntity<AdminRefund> recordManual(@Valid @RequestBody ManualRefundCreateRequest body) {
        requireReason(body.reason(), body.reasonText());
        long id = Operations.require(refunds)
                .recordManual(ManualRefund.forOrder(body.orderId()).amountWon(body.amountWon())
                        .refundedOn(body.refundedOn()).method(body.method()).reason(body.reason(), body.reasonText())
                        .delayInterestWon(body.delayInterestWon()).build())
                .id();
        return created(id);
    }

    /** 실패한 환급을 다시 요청한다. */
    @PostMapping(BASE + "/{id}/retry")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminRefund retry(@PathVariable long id) {
        RefundOperations found = Operations.require(operations);
        found.retry(id);
        return found.get(id);
    }

    /** 실패한 환급을 업체를 거치지 않고 직접 환급한 사실을 기록한다. */
    @PostMapping(BASE + "/{id}/manual-replacement")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    ResponseEntity<AdminRefund> recordManualReplacement(@PathVariable long id,
            @Valid @RequestBody RefundDtos.ManualReplacementRequest body) {
        return created(Operations.require(operations)
                .recordManualReplacement(id, body.amountWon(), body.refundedOn(), body.method(), body
                        .delayInterestWon()));
    }

    /** 실패한 환급을 환급하지 않기로 하고 끝낸다. 법에 따라 돌려주어야 하는 환급은 거부한다. */
    @PostMapping(BASE + "/{id}/dismissal")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminRefund dismiss(@PathVariable long id, @Valid @RequestBody RefundDtos.RefundDismissalRequest body) {
        RefundOperations found = Operations.require(operations);
        found.dismiss(id, body.reason());
        return found.get(id);
    }

    /** 금액을 정정하기 전에 확인할 금액과 선택할 수 있는 근거. */
    @GetMapping(BASE + "/{id}/correction")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.VIEW)
    RefundDtos.CorrectionOptions correctionOptions(@PathVariable long id) {
        return Operations.require(corrections)
                .options(id);
    }

    /** 법에 따라 돌려주어야 하는 환급이 실패했을 때 금액을 정정한다. */
    @PostMapping(BASE + "/{id}/correction")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    RefundDtos.CorrectionResult correct(@PathVariable long id,
            @Valid @RequestBody RefundDtos.CorrectionRequest body) {
        return Operations.require(corrections)
                .correct(id, body);
    }

    /** 결제대행 업체의 관리 화면에서 한 환급이 이 실패한 환급과 같은 것임을 확인한다. */
    @PostMapping(BASE + "/{id}/provider-refund-confirmation")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminRefund confirmProviderRefund(@PathVariable long id) {
        return Operations.require(corrections)
                .confirmProviderRefund(id);
    }

    /** 지연배상금을 따로 지급한 사실을 기록한다. */
    @PostMapping(BASE + "/{id}/delay-interest-payment")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminRefund recordDelayInterestPayment(@PathVariable long id,
            @Valid @RequestBody RefundDtos.DelayInterestPaymentRequest body) {
        RefundOperations found = Operations.require(operations);
        found.recordDelayInterestPayment(id, body.paidOn(), body.method());
        return found.get(id);
    }

    /** 백업에서 복원한 뒤 확인할 환급. 복원한 적이 없으면 source가 null이다. */
    @GetMapping(BASE + "/restore")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.VIEW)
    @NotPersonalData("주문 번호와 금액, 건수뿐이다")
    RefundDtos.RestoreNotice restoreNotice() {
        return Operations.require(restores)
                .notice();
    }

    /** 복원의 안내를 확인했음을 기록한다. 정기 결제를 제공하는 사이트이면 정기 결제 화면에서 해제해야 하므로 409로 응답한다. */
    @PostMapping(BASE + "/restore/release")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @NotPersonalData("주문 번호와 금액, 건수뿐이다")
    RefundDtos.RestoreNotice releaseRestore(@Valid @RequestBody RestoreReleaseRequest body) {
        return Operations.require(restores)
                .release(body.detectedAt());
    }

    /** 적용하지 못한 직접 환급을 업체의 내역이나 주문과 대조해 확인했음을 기록한다. 목록에서 사라지고 다시 표시되지 않는다. */
    @PostMapping(BASE + "/restore/unapplied/{id}/confirm")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @NotPersonalData("주문 번호와 금액, 건수뿐이다")
    RefundDtos.RestoreNotice confirmUnapplied(@PathVariable long id) {
        return Operations.require(restores)
                .confirmUnapplied(id);
    }

    private ResponseEntity<AdminRefund> created(long id) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Operations.require(operations)
                        .get(id));
    }

    private static void requireReason(RefundReason reason, @Nullable String text) {
        if (NOT_SELECTABLE.contains(reason)) {
            throw InvalidInputException.of("reason", "kasl.commerce.error.refund-reason");
        }
        if (reason == RefundReason.OTHER && (text == null || text.isBlank())) {
            throw InvalidInputException.of("reasonText", "kasl.commerce.error.reason-required");
        }
    }
}
