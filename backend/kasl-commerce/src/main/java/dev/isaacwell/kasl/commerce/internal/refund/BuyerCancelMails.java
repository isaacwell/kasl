package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** 결제가 취소되었음을 구매자에게 알리는 메일. 링크를 넣지 않는다: 본문이 발송함에 저장된다. */
public class BuyerCancelMails {

    private static final String KEY = "kasl.commerce.mail.";

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final Supplier<@Nullable MemberEmails> members;

    /**
     * @param composer
     *            메일의 작성
     * @param outbox
     *            발송함
     * @param members
     *            회원의 주소. 회원 모듈이 없으면 {@code null}을 돌려준다
     */
    public BuyerCancelMails(MailComposer composer, MailOutbox outbox, Supplier<@Nullable MemberEmails> members) {
        this.composer = composer;
        this.outbox = outbox;
        this.members = members;
    }

    /** 회원의 전자우편주소의 조회. */
    @FunctionalInterface
    public interface MemberEmails {

        /** 회원의 주소. 탈퇴했으면 {@code null}이다. */
        @Nullable
        String emailOf(long memberId);
    }

    /**
     * 취소한 결제를 알린다. 무효가 된 주문에는 구매자의 정보가 없으므로 연결된 회원의 주소로 보낸다. 보낼 주소가 없으면 보내지 않는다.
     *
     * @param order
     *            주문. 무효로 변경하기 전의 값이면 주문할 때의 주소를 사용한다
     * @param refund
     *            끝난 환급
     * @param paidWon
     *            전액 환급한 결제의 금액
     */
    void cancelled(StoredOrder order, RefundRow refund, long paidWon) {
        String address = address(order);
        if (address == null) {
            return;
        }
        boolean byAdministrator = refund.reason() == RefundReason.PAYMENT_CANCEL;
        String name = byAdministrator ? "payment-cancelled" : "auto-cancelled";
        Locale locale = order.locale();
        String amount = NumberFormat.getIntegerInstance(locale)
                .format(paidWon);
        MailTemplate.Builder template = MailTemplate.builder(KEY + name + ".subject")
                .paragraph(KEY + name + ".body")
                .fact(KEY + "order-number", order.orderNumber());
        order.lines()
                .stream()
                .findFirst()
                .ifPresent(line -> template.fact(KEY + "item", line.name()));
        template.paragraph(KEY + "refund-amount", amount)
                .paragraph(KEY + "refund-timing");
        if (!byAdministrator && order.voidCauseOrNull() == VoidCause.REPLACED) {
            template.paragraph(KEY + "order-replaced");
        }
        if (byAdministrator) {
            outbox.enqueue("commerce.payment-cancelled", composer.compose(address, locale, template.build()));
        } else {
            outbox.enqueue("commerce.auto-cancelled", composer.compose(address, locale, template.build()));
        }
    }

    private @Nullable String address(StoredOrder order) {
        String ordered = order.person()
                .buyerEmail();
        Long memberId = order.memberIdOrNull();
        MemberEmails found = members.get();
        if (ordered != null || memberId == null || found == null) {
            return ordered;
        }
        return found.emailOf(memberId);
    }
}
