package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.CancellationPage;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.LaunchPath;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MyPriceChange;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MySubscriptionDetail;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MySubscriptionSummary;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentRequest;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentResult;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SubscriptionCancelRequest;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 구매자(회원)의 정기 결제 API. 없는 정기 결제와 다른 회원의 정기 결제는 같은 404다. */
@RestController
public class SubscriptionBuyerController {

    /** 주소. */
    public static final String BASE = CommerceFeature.BUYER_API + "/subscriptions";

    private final Supplier<@Nullable SubscriptionOperations> operations;

    /**
     * @param operations
     *            정기 결제의 처리
     */
    public SubscriptionBuyerController(Supplier<@Nullable SubscriptionOperations> operations) {
        this.operations = operations;
    }

    /** 내 정기 결제. */
    @GetMapping(BASE)
    ResponseEntity<List<MySubscriptionSummary>> list(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member) {
        return BuyerResponses.noStore(operations().mine(member.id()));
    }

    /** 상세. */
    @GetMapping(BASE + "/{id}")
    ResponseEntity<MySubscriptionDetail> get(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id,
            Locale locale) {
        return BuyerResponses.noStore(operations().myDetail(member.id(), id, locale));
    }

    /** 해지 화면: 방법마다 종료일과 환급액. */
    @GetMapping(BASE + "/{id}/cancellation")
    ResponseEntity<CancellationPage> cancellation(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id) {
        return BuyerResponses.noStore(operations().cancellation(member.id(), id));
    }

    /** 해지한다. */
    @PostMapping(BASE + "/{id}/cancel")
    ResponseEntity<MySubscriptionDetail> cancel(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id,
            @Valid @RequestBody SubscriptionCancelRequest body, Locale locale) {
        return BuyerResponses.noStore(operations().cancel(member.id(), id, body, locale));
    }

    /** 해지 예약을 취소한다. */
    @PostMapping(BASE + "/{id}/cancel/undo")
    ResponseEntity<MySubscriptionDetail> undoCancel(@CurrentMember MemberPrincipal member, @PathVariable long id,
            Locale locale) {
        return BuyerResponses.noStore(operations().undoCancel(member.id(), id, locale));
    }

    /** 결제 수단을 변경한다. 등록 창으로 이동할 주소를 돌려준다. */
    @PostMapping(BASE + "/{id}/payment-method")
    ResponseEntity<LaunchPath> changePaymentMethod(@CurrentMember MemberPrincipal member, @PathVariable long id,
            Locale locale) {
        return BuyerResponses.noStore(new LaunchPath(operations().changePaymentMethod(member.id(), id, locale)));
    }

    /** 응답을 기다리는 금액 변경. */
    @GetMapping(BASE + "/{id}/price-change")
    ResponseEntity<MyPriceChange> priceChange(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id,
            Locale locale) {
        return BuyerResponses.noStore(operations().priceChange(member.id(), id, locale));
    }

    /** 금액 변경에 동의한다. */
    @PostMapping(BASE + "/{id}/price-change/consent")
    ResponseEntity<PriceConsentResult> consent(@CurrentMember MemberPrincipal member, @PathVariable long id,
            @Valid @RequestBody PriceConsentRequest body, Locale locale) {
        return BuyerResponses.noStore(operations().consent(member.id(), id, body.textHash(), locale));
    }

    /** 금액 변경에 동의하지 않는다. */
    @PostMapping(BASE + "/{id}/price-change/decline")
    ResponseEntity<PriceConsentResult> decline(
            @CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id,
            @Valid @RequestBody PriceConsentRequest body, Locale locale) {
        return BuyerResponses.noStore(operations().decline(member.id(), id, body.textHash(), locale));
    }

    private SubscriptionOperations operations() {
        return Operations.require(operations);
    }
}
