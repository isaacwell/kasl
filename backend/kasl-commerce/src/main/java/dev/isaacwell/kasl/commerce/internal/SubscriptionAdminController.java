package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheckDecision;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheckRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReleaseRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreHold;
import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminSubscriptionDetail;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminSubscriptionSummary;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.DateAdvanceRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangeCreateRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreview;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceChangePreviewRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SellerCancelRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SubscriptionFilter;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.validation.Valid;
import java.util.List;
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

/** 관리자의 정기 결제 API. */
@RestController
public class SubscriptionAdminController {

    /** 주소. */
    public static final String BASE = CommerceFeature.ADMIN_API + "/subscriptions";

    private final Supplier<@Nullable SubscriptionOperations> operations;

    /**
     * @param operations
     *            정기 결제의 처리
     */
    public SubscriptionAdminController(Supplier<@Nullable SubscriptionOperations> operations) {
        this.operations = operations;
    }

    /** 목록. */
    @GetMapping(BASE)
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.VIEW)
    PageResponse<AdminSubscriptionSummary> list(@RequestParam(defaultValue = "ALL") SubscriptionFilter filter,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return Operations.require(operations)
                .list(filter, q, page);
    }

    /** 상세. */
    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.VIEW)
    AdminSubscriptionDetail get(@PathVariable long id) {
        return Operations.require(operations)
                .get(id);
    }

    /** 판매자가 해지한다. 바로 종료하고 이용하지 않은 기간의 금액을 환급한다. */
    @PostMapping(BASE + "/{id}/cancel")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminSubscriptionDetail cancel(@PathVariable long id, @Valid @RequestBody SellerCancelRequest body) {
        return Operations.require(operations)
                .cancelBySeller(id, body);
    }

    /** 복원 뒤의 자동 결제 보류와 확인할 일. */
    @GetMapping(BASE + "/restore-hold")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.VIEW)
    @NotPersonalData("보류의 상태와 건수뿐이다")
    RestoreHold restoreHold() {
        return Operations.require(operations)
                .restoreHold();
    }

    /** 자동 결제의 보류를 해제한다. 결제일이 지난 정기 결제는 다음 정각 이후의 작업이 결제한다. */
    @PostMapping(BASE + "/restore-hold/release")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    @NotPersonalData("보류의 상태와 건수뿐이다")
    RestoreHold releaseRestoreHold(@Valid @RequestBody RestoreReleaseRequest body) {
        return Operations.require(operations)
                .releaseRestoreHold(body);
    }

    /** 확인 필요를 닫는다. 이용 중이면 발견한 결제를 업체에서 모두 환급했을 때만 닫고 그 회차를 새로 결제한다. */
    @PostMapping(BASE + "/{id}/restore-review/clear")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminSubscriptionDetail clearRestoreReview(@PathVariable long id) {
        return Operations.require(operations)
                .clearRestoreReview(id);
    }

    /** 다시 적용으로 종료한 정기 결제의 환급을 확인한다: 환급을 요청하거나 환급할 것이 없음을 기록한다. */
    @PostMapping(BASE + "/{id}/refund-check")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminSubscriptionDetail checkRefund(@PathVariable long id, @Valid @RequestBody RefundCheckRequest body) {
        if ((body.decision() == RefundCheckDecision.REQUESTED) != (body.refundWon() != null)) {
            throw InvalidInputException.of("refundWon", "kasl.commerce.error.refund-check-amount");
        }
        return Operations.require(operations)
                .checkRefund(id, body);
    }

    /** 금액 변경의 예고와 동의 현황. */
    @GetMapping(BASE + "/price-changes")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.VIEW)
    @NotPersonalData("금액 변경의 내용과 동의한 건수뿐이다")
    PageResponse<AdminPriceChange> priceChanges(PageRequestParams page) {
        return Operations.require(operations)
                .priceChanges(page);
    }

    /** 금액 변경을 예고하기 전에 대상과 적용일을 확인한다. 예고할 수 있는 관리자만 확인한다. */
    @PostMapping(BASE + "/price-changes/preview")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    PriceChangePreview previewPriceChange(@Valid @RequestBody PriceChangePreviewRequest body) {
        requireOneTarget(body);
        return Operations.require(operations)
                .previewPriceChange(body);
    }

    private static void requireOneTarget(PriceChangePreviewRequest body) {
        List<Long> ids = body.subscriptionIds();
        String reference = body.siteItemReference();
        boolean byIds = ids != null && !ids.isEmpty();
        boolean byReference = reference != null && !reference.isBlank();
        if (byIds == byReference) {
            throw InvalidInputException.of("subscriptionIds", "kasl.commerce.error.price-change-target");
        }
    }

    /** 금액 변경을 예고한다. */
    @PostMapping(BASE + "/price-changes")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    ResponseEntity<AdminPriceChange> announce(@Valid @RequestBody PriceChangeCreateRequest body) {
        requireOneTarget(body.content());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Operations.require(operations)
                        .announce(body));
    }

    /** 개발 환경에서만: 다음 회차를 지금 결제한다. */
    @PostMapping(BASE + "/{id}/charge-now")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    AdminSubscriptionDetail chargeNow(@PathVariable long id) {
        return Operations.require(this::developmentOnly)
                .chargeNow(id);
    }

    /** 개발 환경에서만: 금액 변경의 동의 요청, 결제 전 알림, 종료일 통지를 지금 보낸다. */
    @PostMapping(BASE + "/{id}/notices-now")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    AdminSubscriptionDetail noticesNow(@PathVariable long id) {
        return Operations.require(this::developmentOnly)
                .sendNoticesNow(id);
    }

    /** 개발 환경에서만: 정기 결제의 날짜를 앞당긴다. */
    @PostMapping(BASE + "/{id}/advance-dates")
    @RequiresPermission(menu = CommerceFeature.SUBSCRIPTIONS_MENU, action = PermissionAction.UPDATE)
    AdminSubscriptionDetail advanceDates(@PathVariable long id, @Valid @RequestBody DateAdvanceRequest body) {
        return Operations.require(this::developmentOnly)
                .advanceDates(id, body);
    }

    private @Nullable SubscriptionOperations developmentOnly() {
        SubscriptionOperations found = operations.get();
        return found != null && found.developmentActions() ? found : null;
    }
}
