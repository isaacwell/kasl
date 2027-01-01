package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.commerce.RefundOrigin;
import dev.isaacwell.kasl.commerce.RefundView;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos.RefundDueRule;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import java.time.LocalDate;
import java.util.Locale;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 청약철회와 환급의 결과를 구매자에게 알리는 메일. 결과를 저장하는 트랜잭션에서 발송함에 넣는다. 거래 기록을 분리 보관한 주문은 분리한 주소를 다시 사용하지 않으므로, 신청하면서 새로 알린 주소가 없으면 보내지
 * 않는다.
 */
public class WithdrawalMails {

    private static final String KEY = "kasl.commerce.mail.";

    private static final String GROUND = "kasl.commerce.withdrawal.ground.";

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final MessageSource messages;

    private final BiFunction<String, Locale, String> url;

    /**
     * @param composer
     *            메일의 작성
     * @param outbox
     *            발송함
     * @param messages
     *            문구
     * @param url
     *            공개 화면의 경로와 언어로 주소를 만드는 방법
     */
    public WithdrawalMails(MailComposer composer, MailOutbox outbox, MessageSource messages,
            BiFunction<String, Locale, String> url) {
        this.composer = composer;
        this.outbox = outbox;
        this.messages = messages;
        this.url = url;
    }

    /** 신청을 접수했다. */
    void received(StoredWithdrawal withdrawal) {
        String key = KEY + "withdrawal-received.";
        MailTemplate.Builder mail = start(key, withdrawal);
        withdrawal.items()
                .forEach(item -> mail.paragraph(KEY + "withdrawal-item", name(item.line()), item.quantity()));
        due(mail, withdrawal);
        if (withdrawal.shippedGoods()) {
            mail.paragraph(key + "return");
            mail.paragraph(key + (withdrawal.ground() == WithdrawalGround.NOT_AS_AGREED
                    ? "cost-not-as-agreed"
                    : "cost-change-of-mind"));
        }
        send("commerce.withdrawal-received", withdrawal, mail);
    }

    /** 구매자가 신청을 취소했다. */
    void cancelled(StoredWithdrawal withdrawal) {
        send("commerce.withdrawal-cancelled", withdrawal, start(KEY + "withdrawal-cancelled.", withdrawal));
    }

    /** 수락했다. */
    void accepted(StoredWithdrawal withdrawal) {
        String key = KEY + "withdrawal-accepted.";
        StoredWithdrawal.Decision decision = withdrawal.decision();
        MailTemplate.Builder mail = start(key, withdrawal);
        Locale locale = withdrawal.order()
                .locale();
        long refundWon = withdrawal.acceptedRefundWon()
                .orElse(0L);
        mail.fact(key + "scope", text(key + (withdrawal.partlyRejected() ? "scope-part" : "scope-whole"), locale));
        mail.fact(KEY + "refunded-amount", text(KEY + "won", locale, refundWon));
        withdrawal.items()
                .stream()
                .filter(item -> item.acceptedQuantity() > 0)
                .forEach(item -> mail.paragraph(key + "item", name(item.line()), item.acceptedQuantity()));
        if (withdrawal.partlyRejected()) {
            mail.paragraph(key + "part-rejected");
            rejectedItems(mail, withdrawal);
        }
        if (decision.acceptedGround() != withdrawal.ground() && decision.acceptedGroundReason() != null) {
            mail.paragraph(key + "as-change-of-mind");
            mail.paragraph(key + "as-change-of-mind-reason", decision.acceptedGroundReason());
        }
        if (decision.shortfallBasis() != null) {
            mail.paragraph(key + "shortfall", text("kasl.commerce.withdrawal.shortfall-basis." + decision
                    .shortfallBasis()
                    .name(), locale));
            if (decision.shortfallReason() != null) {
                mail.paragraph(KEY + "seller-reason", decision.shortfallReason());
            }
        }
        if (withdrawal.shippedGoods()) {
            mail.paragraph(key + (decision.acceptedGround() == WithdrawalGround.NOT_AS_AGREED
                    ? "cost-seller"
                    : "cost-buyer"));
            if (withdrawal.returnedOnOrNull() == null) {
                mail.paragraph(key + "return");
            }
        }
        if (refundWon > 0) {
            due(mail, withdrawal);
            mail.paragraph(key + "refund-notice");
        }
        if (withdrawal.partlyRejected()) {
            mail.paragraph(KEY + "withdrawal-rejected.dispute");
        }
        send("commerce.withdrawal-accepted", withdrawal, mail);
    }

    /** 거절했다. */
    void rejected(StoredWithdrawal withdrawal) {
        String key = KEY + "withdrawal-rejected.";
        MailTemplate.Builder mail = start(key, withdrawal);
        rejectedItems(mail, withdrawal);
        mail.paragraph(key + "dispute");
        send("commerce.withdrawal-rejected", withdrawal, mail);
    }

    /** 거절한 상품마다의 수량, 근거, 이유. */
    private void rejectedItems(MailTemplate.Builder mail, StoredWithdrawal withdrawal) {
        String key = KEY + "withdrawal-rejected.";
        Locale locale = withdrawal.order()
                .locale();
        for (StoredWithdrawal.Item item : withdrawal.items()) {
            if (item.rejectBasis() == null || item.rejectReason() == null) {
                continue;
            }
            mail.paragraph(key + "item", name(item.line()), item.rejectedQuantity());
            mail.paragraph(key + "basis", basis(item.rejectBasis(), locale));
            mail.paragraph(KEY + "seller-reason", item.rejectReason());
            if (item.ordinaryBasis() != null) {
                mail.paragraph(key + "ordinary-basis", basis(item.ordinaryBasis(), locale));
                if (item.ordinaryReason() != null) {
                    mail.paragraph(KEY + "seller-reason", item.ordinaryReason());
                }
            }
        }
    }

    private String basis(WithdrawalRejectionBasis basis, Locale locale) {
        return text("kasl.commerce.withdrawal.reject-basis." + basis.name(), locale);
    }

    private static String name(StoredOrder.Line line) {
        return line.optionOrNull() == null ? line.name() : line.name() + " (" + line.optionOrNull() + ")";
    }

    /** 환급 기한의 기준과, 정해졌으면 날짜. 물건과 그 밖의 상품이 함께 있으면 날짜는 그 밖의 상품의 기한이다. */
    private void due(MailTemplate.Builder mail, StoredWithdrawal withdrawal) {
        RefundDueRule rule = RefundDeadlines.rule(withdrawal.refundLines());
        mail.paragraph(KEY + "refund-due-rule." + rule.name(), ComplianceDefaults.REFUND_BUSINESS_DAYS);
        LocalDate dueOn = withdrawal.refundDueOnOrNull();
        if (dueOn != null) {
            mail.paragraph(KEY + (rule == RefundDueRule.MIXED ? "refund-due-other" : "refund-due"), date(dueOn,
                    withdrawal.order()));
        }
    }

    /**
     * 확인된 주문의 환급이 끝났다. 대금을 결제업자에게 환급한 사실은 구매자에게 알려야 한다(전자상거래법 제18조 제3항).
     *
     * @param order
     *            주문
     * @param refund
     *            끝난 환급
     * @param withdrawal
     *            그 환급이 속한 청약철회. 다른 이유의 환급이면 {@code null}
     * @param notice
     *            알릴 금액과 확정된 지연배상금(제18조 제2항). 업체의 환급 한 건을 나누어 기록했으면 합계이고, 입금이 여러 번인 것으로 오해하지 않게 한 번만 알린다
     */
    void refunded(StoredOrder order, RefundView refund, @Nullable StoredWithdrawal withdrawal,
            WithdrawalStore.RefundNotice notice) {
        String buyer = order.person()
                .buyerEmail();
        // 여러 환급에 나누어 기록했으면 한 청약철회의 연락처가 아니라 주문의 구매자에게 알린다
        String to = withdrawal == null || (notice.divided() && buyer != null) ? buyer : withdrawal.notifyTo();
        if (to == null) {
            return;
        }
        long delayInterestWon = notice.delayInterestWon();
        String key = KEY + "refunded.";
        MailTemplate.Builder mail = MailTemplate.builder(key + "subject", order.orderNumber())
                .paragraph(key + "lead")
                .fact(KEY + "order-number", order.orderNumber())
                .fact(KEY + "refunded-amount", text(KEY + "won", order.locale(), notice.amountWon()))
                .fact(key + "completed-on", refund.completedAt()
                        .map(at -> date(KstTime.toDate(at), order))
                        .orElse(null))
                .paragraph(key + (refund.origin() == RefundOrigin.MANUAL ? "manual" : "method"));
        if (delayInterestWon > 0) {
            // 카드 취소로는 결제한 금액보다 많이 지급할 수 없어 따로 지급한다
            mail.fact(key + "delay-interest", text(KEY + "won", order.locale(), delayInterestWon));
            mail.paragraph(key + "delay-interest-guide", ComplianceDefaults.REFUND_DELAY_INTEREST_PERCENT);
        }
        link(mail, order);
        outbox.enqueue("commerce.refunded", composer.compose(to, order.locale(), mail.build()));
    }

    /**
     * 실패한 환급의 금액을 정정했다. 구매자는 앞서 알린 금액을 알고 있으므로, 달라진 금액과 근거를 알려 이의를 제기할 수 있게 한다.
     *
     * @return 이메일을 보냈는지. 보낼 주소가 없으면 거짓이다
     */
    boolean corrected(StoredOrder order, @Nullable StoredWithdrawal withdrawal, WithdrawalCorrections.Notice notice) {
        String to = withdrawal == null
                ? order.person()
                        .buyerEmail()
                : withdrawal.notifyTo();
        if (to == null) {
            return false;
        }
        String key = KEY + "refund-corrected.";
        Locale locale = order.locale();
        boolean ended = notice.totalWon() == notice.refundedWon();
        MailTemplate.Builder mail = MailTemplate.builder(key + "subject", order.orderNumber())
                .paragraph(key + "lead")
                .fact(KEY + "order-number", order.orderNumber())
                .fact(key + "before", text(KEY + "won", locale, notice.beforeWon()))
                .fact(key + "after", text(KEY + "won", locale, notice.totalWon()))
                .fact(key + "refunded", text(KEY + "won", locale, notice.refundedWon()))
                .paragraph(key + "basis", text("kasl.commerce.refund.correction.basis." + notice.basis()
                        .name(), locale))
                .paragraph(KEY + "seller-reason", notice.reason())
                .paragraph(key + (ended ? "ended" : "due"))
                .paragraph(key + "dispute");
        link(mail, order);
        outbox.enqueue("commerce.refund-corrected", composer.compose(to, locale, mail.build()));
        return true;
    }

    private MailTemplate.Builder start(String key, StoredWithdrawal withdrawal) {
        StoredOrder order = withdrawal.order();
        return MailTemplate.builder(key + "subject", order.orderNumber())
                .paragraph(key + "lead")
                .fact(KEY + "order-number", order.orderNumber())
                .fact(KEY + "declared-on", date(withdrawal.declaredOn(), order))
                .fact(KEY + "ground", text(GROUND + withdrawal.ground()
                        .name(), order.locale()));
    }

    private void send(String kind, StoredWithdrawal withdrawal, MailTemplate.Builder mail) {
        String to = withdrawal.notifyTo();
        if (to == null) {
            return;
        }
        StoredOrder order = withdrawal.order();
        link(mail, order);
        outbox.enqueue(kind, composer.compose(to, order.locale(), mail.build()));
    }

    /** 회원의 주문이면 주문 내역의 주소. 탈퇴한 회원은 화면을 볼 수 없으므로 표시하지 않는다. */
    private void link(MailTemplate.Builder mail, StoredOrder order) {
        if (order.memberIdOrNull() != null) {
            mail.link(KEY + "order-link", url.apply(CommerceFeature.PAGES + "/" + order.orderNumber(), order
                    .locale()));
        }
    }

    private String text(String key, Locale locale, Object... arguments) {
        return messages.getMessage(key, arguments, locale);
    }

    private static String date(LocalDate date, StoredOrder order) {
        return KstTime.formatDate(date, order.locale());
    }
}
