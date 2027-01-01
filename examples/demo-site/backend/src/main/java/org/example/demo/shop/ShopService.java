package org.example.demo.shop;

import dev.isaacwell.kasl.commerce.Buyer;
import dev.isaacwell.kasl.commerce.OrderCharge;
import dev.isaacwell.kasl.commerce.OrderLine;
import dev.isaacwell.kasl.commerce.OrderRequest;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.commerce.Recipient;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberContact;
import dev.isaacwell.kasl.member.MemberLookup;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.example.demo.shop.ShopDtos.ShopOrderPlaced;
import org.example.demo.shop.ShopDtos.ShopOrderRequest;
import org.example.demo.shop.ShopDtos.ShopRecipient;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

/**
 * 정해진 금액의 상품을 주문한다. 금액은 화면이 보낸 값을 받지 않고 {@link ShopProduct}에서 정한다. 주문을 만든 뒤에는 모듈의 주문 확인 화면이 확인과 결제를 받는다.
 */
@Service
@Profile(ShopFeature.SELLING)
public class ShopService {

    /** 새길 이름의 최대 글자 수. */
    static final int MAX_ENGRAVING = 10;

    /** 확인하지 않은 주문을 유지하는 기간. 지나면 모듈이 무효로 한다. */
    private static final Duration PAYABLE_FOR = Duration.ofDays(1);

    private static final RateLimitPolicy PLACE = RateLimitPolicy.of("shop-order", 30, Duration.ofMinutes(10));

    private final Orders orders;

    private final MemberLookup members;

    private final ShopTexts texts;

    private final RateLimiter rateLimiter;

    private final Clock clock;

    ShopService(Orders orders, MemberLookup members, ShopTexts texts, RateLimiter rateLimiter, Clock clock) {
        this.orders = orders;
        this.members = members;
        this.texts = texts;
        this.rateLimiter = rateLimiter;
        this.clock = clock;
    }

    /**
     * 주문을 만든다.
     *
     * @throws NotFoundException
     *             없는 상품일 때
     * @throws InvalidInputException
     *             수량, 새길 이름, 배송받는 사람이 상품과 맞지 않을 때
     */
    public ShopOrderPlaced place(MemberPrincipal member, ShopOrderRequest input, Locale locale) {
        ShopProduct product = ShopProduct.find(input.product())
                .orElseThrow(NotFoundException::new);
        if (product.method() == ShopSaleMethod.QUOTE) {
            // 관리자가 금액을 확정한 뒤에만 주문이 만들어진다
            throw new ConflictException("site.shop.error.quote-only");
        }
        limit(member);
        if (input.quantity() > product.maxQuantity()) {
            throw InvalidInputException.of("quantity", "site.shop.error.quantity", product.maxQuantity());
        }
        OrderLine.Builder line = line(product, input.quantity(), locale);
        if (product.engraved()) {
            line.option(texts.text("site.shop.engraving", locale) + ": " + requireEngraving(input.engraving()));
        }
        OrderRequest.Builder request = OrderRequest.builder(buyer(member.id()))
                .line(line.build())
                .payableUntil(clock.instant()
                        .plus(PAYABLE_FOR))
                .locale(locale);
        for (ShopProduct companion : companions(product, input.companions())) {
            request.line(line(companion, 1, locale).build());
        }
        if (product.shippingWon() > 0) {
            request.charge(OrderCharge.shipping(product.shippingWon()))
                    .returnCost(ReturnCost.buyerPays(ShopProduct.RETURN_COST_WON))
                    .recipient(requireRecipient(input.recipient()));
        }
        if (product.cycle() != null) {
            request.recurring(RecurringTerms.builder(product.cycle(), 1, product.priceWon())
                    .build());
        }
        return new ShopOrderPlaced(orders.place(request.build())
                .confirmationPath());
    }

    /** 주문서의 상품 한 줄. */
    private OrderLine.Builder line(ShopProduct product, int quantity, Locale locale) {
        OrderLine.Builder line = OrderLine.builder(product.kind(), texts.name(product, locale), product.priceWon(),
                quantity)
                .siteItemReference(product.id())
                .supplyTerms(texts.supply(product, locale))
                .withdrawal(product.withdrawal());
        for (String fact : product.facts()) {
            line.info(ShopTexts.factLabelKey(fact), texts.factValue(product, fact, locale));
        }
        return line;
    }

    /** 함께 주문할 상품. 상품이 정한 것만 받는다. */
    private static List<ShopProduct> companions(ShopProduct product, @Nullable Set<String> requested) {
        if (requested == null) {
            return List.of();
        }
        List<ShopProduct> companions = product.companions()
                .stream()
                .filter(companion -> requested.contains(companion.id()))
                .toList();
        if (companions.size() != requested.size()) {
            throw InvalidInputException.of("companions", "site.shop.error.companions");
        }
        return companions;
    }

    /** 주문하는 회원. 계약 내용을 적은 문서와 안내 메일은 회원의 이메일 주소로 보낸다. */
    Buyer buyer(long memberId) {
        MemberContact contact = members.contact(memberId)
                .orElseThrow(() -> new ConflictException("site.shop.error.member-inactive"));
        return Buyer.member(memberId, contact.email());
    }

    void limit(MemberPrincipal member) {
        RateLimitResult result = rateLimiter.hit(PLACE, "member:" + member.id());
        if (!result.allowed()) {
            throw new RateLimitExceededException(result);
        }
    }

    private static String requireEngraving(@Nullable String engraving) {
        if (engraving == null || engraving.isBlank()) {
            throw InvalidInputException.of("engraving", "site.shop.error.engraving");
        }
        return engraving.strip();
    }

    private static Recipient requireRecipient(@Nullable ShopRecipient recipient) {
        if (recipient == null) {
            throw InvalidInputException.of("recipient", "site.shop.error.recipient");
        }
        return Recipient.of(recipient.name(), recipient.phone(), recipient.address());
    }
}
