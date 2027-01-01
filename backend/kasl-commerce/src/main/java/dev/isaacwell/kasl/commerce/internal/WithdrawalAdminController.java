package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.WithdrawalAcceptance;
import dev.isaacwell.kasl.commerce.WithdrawalChannel;
import dev.isaacwell.kasl.commerce.WithdrawalRequest;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.AdminWithdrawalDetail;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.AdminWithdrawalSummary;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalAcceptRequest;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalFilter;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalRegisterRequest;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalRejectRequest;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.WithdrawalReturnedRequest;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.validation.Valid;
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

/** 관리자의 청약철회 API. */
@RestController
public class WithdrawalAdminController {

    /** 주소. */
    public static final String BASE = CommerceFeature.ADMIN_API + "/withdrawals";

    private final Supplier<@Nullable WithdrawalOperations> operations;

    /**
     * @param operations
     *            청약철회의 처리
     */
    public WithdrawalAdminController(Supplier<@Nullable WithdrawalOperations> operations) {
        this.operations = operations;
    }

    /** 목록. */
    @GetMapping(BASE)
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.VIEW)
    PageResponse<AdminWithdrawalSummary> list(@RequestParam(defaultValue = "ALL") WithdrawalFilter filter,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return Operations.require(operations)
                .list(filter, q, page);
    }

    /** 상세. */
    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.VIEW)
    AdminWithdrawalDetail get(@PathVariable long id) {
        return Operations.require(operations)
                .get(id);
    }

    /** 화면 밖에서 받은 신청을 등록한다. */
    @PostMapping(BASE)
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    ResponseEntity<AdminWithdrawalDetail> register(@Valid @RequestBody WithdrawalRegisterRequest body) {
        if (body.channel() == WithdrawalChannel.SCREEN) {
            throw InvalidInputException.of("channel", "kasl.commerce.error.withdrawal-channel");
        }
        WithdrawalRequest.Builder request = WithdrawalRequest.builder(body.orderId(), body.ground(), body.channel())
                .declaredOn(body.declaredOn())
                .detail(body.detail());
        if (body.knownOn() != null) {
            request.knownOn(body.knownOn());
        }
        if (body.contactEmail() != null && !body.contactEmail()
                .isBlank()) {
            request.contact(body.contactName(), body.contactEmail());
        }
        WithdrawalInputs.items(request, body.items());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(Operations.require(operations)
                        .register(request.build()));
    }

    /** 수락하고 환급을 시작한다. */
    @PostMapping(BASE + "/{id}/accept")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    AdminWithdrawalDetail accept(@PathVariable long id, @Valid @RequestBody WithdrawalAcceptRequest body) {
        WithdrawalAcceptance acceptance = WithdrawalInputs.rejecting(WithdrawalAcceptance.whole(body.refundWon()),
                body.rejections());
        RefundShortfallBasis basis = body.shortfallBasis();
        if (basis != null) {
            if (basis == RefundShortfallBasis.OTHER && (body.shortfallReason() == null || body.shortfallReason()
                    .isBlank())) {
                throw InvalidInputException.of("shortfallReason", "kasl.commerce.error.reason-required");
            }
            acceptance = acceptance.withShortfall(basis, body.shortfallReason());
        }
        if (Boolean.TRUE.equals(body.asChangeOfMind())) {
            String reason = body.asChangeOfMindReason();
            if (reason == null || reason.isBlank()) {
                throw InvalidInputException.of("asChangeOfMindReason", "kasl.commerce.error.reason-required");
            }
            acceptance = acceptance.asChangeOfMind(reason);
        }
        return Operations.require(operations)
                .accept(id, acceptance);
    }

    /** 신청한 상품을 모두 거절한다. */
    @PostMapping(BASE + "/{id}/reject")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    AdminWithdrawalDetail reject(@PathVariable long id, @Valid @RequestBody WithdrawalRejectRequest body) {
        return Operations.require(operations)
                .reject(id, WithdrawalInputs.rejections(body.rejections()));
    }

    /** 돌려받은 날을 기록한다. */
    @PostMapping(BASE + "/{id}/returned")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    AdminWithdrawalDetail returned(@PathVariable long id, @Valid @RequestBody WithdrawalReturnedRequest body) {
        return Operations.require(operations)
                .recordReturned(id, body.returnedOn());
    }

    /** 사이트의 처리에 다시 전달한다. */
    @PostMapping(BASE + "/{id}/redeliver")
    @RequiresPermission(menu = CommerceFeature.REFUNDS_MENU, action = PermissionAction.UPDATE)
    AdminWithdrawalDetail redeliver(@PathVariable long id) {
        return Operations.require(operations)
                .redeliver(id);
    }
}
