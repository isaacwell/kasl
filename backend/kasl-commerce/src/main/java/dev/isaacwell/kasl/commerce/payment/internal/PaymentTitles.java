package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import java.util.Locale;
import org.springframework.context.MessageSource;

/** 결제창과 카드 명세서에 표시하도록 업체에 보내는 상품 이름. */
public class PaymentTitles {

    private final MessageSource messages;

    /**
     * @param messages
     *            문구 사전
     */
    public PaymentTitles(MessageSource messages) {
        this.messages = messages;
    }

    /** 첫 상품의 이름과 나머지 상품의 수. */
    public String of(StoredOrder order, Locale locale) {
        String first = order.lines()
                .getFirst()
                .name();
        int others = order.lines()
                .size() - 1;
        return others == 0
                ? first
                : messages.getMessage("kasl.commerce.payment.title", new Object[]{first, others}, locale);
    }
}
