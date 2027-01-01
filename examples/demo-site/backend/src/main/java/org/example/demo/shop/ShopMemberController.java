package org.example.demo.shop;

import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import org.example.demo.shop.ShopDtos.ShopContent;
import org.example.demo.shop.ShopDtos.ShopEntitlementItem;
import org.example.demo.shop.ShopDtos.ShopOrderPlaced;
import org.example.demo.shop.ShopDtos.ShopOrderRequest;
import org.example.demo.shop.ShopDtos.ShopQuoteRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 회원의 주문, 견적 요청, 이용 권한. 주문 확인과 주문 내역의 API는 주문·결제 모듈에 있다. */
@RestController
@Profile(ShopFeature.SELLING)
public class ShopMemberController {

    /** 회원 API의 주소. */
    public static final String BASE = "/api/member/shop";

    private final ShopService shop;

    private final ShopQuoteService quotes;

    private final ShopEntitlements entitlements;

    ShopMemberController(ShopService shop, ShopQuoteService quotes, ShopEntitlements entitlements) {
        this.shop = shop;
        this.quotes = quotes;
        this.entitlements = entitlements;
    }

    /** 주문을 만든다. 화면은 응답의 주소로 이동한다. */
    @PostMapping(BASE + "/orders")
    ResponseEntity<ShopOrderPlaced> order(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody ShopOrderRequest request, Locale locale) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(shop.place(member, request, locale));
    }

    /** 견적을 요청한다. 관리자가 금액을 확정하면 회원의 주문 내역에 주문이 표시된다. */
    @PostMapping(BASE + "/quotes")
    ResponseEntity<Void> quote(@CurrentMember MemberPrincipal member, @Valid @RequestBody ShopQuoteRequest request) {
        quotes.request(member, request);
        return ResponseEntity.noContent()
                .build();
    }

    @GetMapping(BASE + "/entitlements")
    List<ShopEntitlementItem> entitlements(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member,
            Locale locale) {
        return entitlements.mine(member, locale);
    }

    /** 내용을 열람한다. 처음 열람한 때를 기록하므로 GET이 아니다. */
    @PostMapping(BASE + "/entitlements/{id}/open")
    ShopContent open(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member, @PathVariable long id,
            Locale locale) {
        return entitlements.open(member, id, locale);
    }
}
