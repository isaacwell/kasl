package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** 정기 결제의 구매자에게 알릴 주소를 찾는다. */
class SubscriptionAddresses {

    private final OrderStore orders;

    private final Supplier<@Nullable SubscriptionContacts> contacts;

    SubscriptionAddresses(OrderStore orders, Supplier<@Nullable SubscriptionContacts> contacts) {
        this.orders = orders;
        this.contacts = contacts;
    }

    /** 회원의 지금 주소. 없으면 첫 주문의 주소이고, 거래 기록을 분리 보관해 그것도 없으면 비어 있다. */
    Optional<BuyerAddress> of(StoredSubscription subscription) {
        SubscriptionContacts source = contacts.get();
        Long memberId = subscription.memberIdOrNull();
        if (source != null && memberId != null) {
            Optional<BuyerAddress> current = source.find(memberId)
                    .map(contact -> new BuyerAddress(contact.email(), contact.locale()));
            if (current.isPresent()) {
                return current;
            }
        }
        StoredOrder first = orders.require(subscription.firstOrderId());
        String email = first.person()
                .buyerEmail();
        return email == null ? Optional.empty() : Optional.of(new BuyerAddress(email, first.locale()));
    }
}
