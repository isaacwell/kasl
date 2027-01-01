package dev.isaacwell.kasl.commerce.internal.document;

import dev.isaacwell.kasl.commerce.OrderChargeKind;
import dev.isaacwell.kasl.commerce.OrderLineInfo;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.commerce.internal.OrderNotices;
import dev.isaacwell.kasl.commerce.internal.OrderTerms;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.sales.PublicBusinessInfo;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 계약 내용을 적은 문서의 본문. 전자상거래법 제13조 제2항 각 호와 시행령 제20조의 항목을 조문의 순서로 작성하고, 해당하지 않는 항목은 해당하지 않는다고 표시한다. 일반 텍스트라 메일과 화면의 내용이
 * 같다.
 */
class ContractText {

    private static final String KEY = "kasl.commerce.contract.";

    /** 본문에서 판매자의 정보가 들어갈 자리. 상품 정보와 겹치지 않게 사용자 정의 영역의 문자로 표시한다. */
    private static final String REWRITTEN = "\uE000";

    private static final String SELLER = "\uE001";

    private static final String SELLER_NAME = "\uE002";

    private static final String DISPUTE = "\uE003";

    private static final String SAFETY = "\uE004";

    private final MessageSource messages;

    private final OrderNotices notices;

    private final BiFunction<Integer, Locale, String> termsUrl;

    /**
     * @param messages
     *            문구
     * @param notices
     *            구매자가 주문할 때 확인한 안내
     * @param termsUrl
     *            이용약관의 버전과 언어로 그 버전을 공개하는 화면의 주소를 만드는 방법
     */
    ContractText(MessageSource messages, OrderNotices notices, BiFunction<Integer, Locale, String> termsUrl) {
        this.messages = messages;
        this.notices = notices;
        this.termsUrl = termsUrl;
    }

    /**
     * 판매자의 정보가 들어갈 자리를 비워 둔 본문을 작성한다. 구매자에게 보내는 본문은 {@link #fill}로 완성한다.
     *
     * @param order
     *            확인된 주문
     * @param paidAt
     *            결제한 때. 결제한 금액이 없으면 {@code null}
     */
    String template(StoredOrder order, @Nullable Instant paidAt) {
        Page page = new Page(order.locale());
        head(page, order);
        page.section("seller");
        page.place(SELLER);
        page.section("items");
        order.lines()
                .forEach(line -> item(page, line));
        page.section("price");
        price(page, order, paidAt);
        page.section("supply");
        supply(page, order);
        page.section("withdrawal");
        withdrawal(page, order);
        page.section("exchange");
        page.line("exchange.mismatch");
        page.line("exchange.standard");
        page.line("exchange.delay", ComplianceDefaults.REFUND_BUSINESS_DAYS,
                ComplianceDefaults.REFUND_DELAY_INTEREST_PERCENT);
        page.section("technical");
        page.line(has(order, SalesKind.DIGITAL) ? "technical.digital" : "technical.none");
        page.section("dispute");
        page.place(DISPUTE);
        page.line("dispute.agency");
        page.section("terms");
        terms(page, order);
        page.section("safety");
        if (order.totalWon() == 0 || !has(order, SalesKind.GOODS)) {
            page.line("safety.not-applicable");
        } else {
            page.place(SAFETY);
        }
        page.section("minor");
        notice(page, order, OrderNotices.MINOR);
        if (order.recurringOrNull() != null) {
            page.section("recurring");
            notice(page, order, OrderNotices.RECURRING_TERMS);
        }
        return page.toString();
    }

    /**
     * 비워 둔 자리에 판매자의 정보를 기재해 본문을 완성한다. 나머지 내용은 변경하지 않는다.
     *
     * @param template
     *            {@link #template}이 작성한 본문
     * @param locale
     *            본문을 작성한 언어
     * @param seller
     *            판매자의 정보. 입력하지 않은 개발 환경에서는 {@code null}
     * @param rewrittenAt
     *            판매자의 정보를 추가해 다시 작성한 때. 주문을 확인할 때 작성하면 {@code null}
     */
    String fill(String template, Locale locale, @Nullable PublicBusinessInfo seller, @Nullable Instant rewrittenAt) {
        return template.replace(REWRITTEN, part(locale, page -> {
            if (rewrittenAt != null) {
                page.line("rewritten-at", KstTime.format(rewrittenAt, locale));
            }
        }))
                .replace(SELLER, part(locale, page -> seller(page, seller)))
                .replace(SELLER_NAME, seller == null ? "" : sellerName(seller))
                .replace(DISPUTE, part(locale, page -> dispute(page, seller)))
                .replace(SAFETY, part(locale, page -> safety(page, seller)))
                .strip();
    }

    private String part(Locale locale, Consumer<Page> writer) {
        Page page = new Page(locale);
        writer.accept(page);
        return page.text.toString();
    }

    private static void head(Page page, StoredOrder order) {
        StoredOrder.Person person = order.person();
        page.line("title");
        page.line("order-number", order.orderNumber());
        order.confirmedAt()
                .ifPresent(at -> page.line("confirmed-at", KstTime.format(at, page.locale)));
        page.place(REWRITTEN);
        page.line("buyer", person.buyerName() == null ? String.valueOf(person.buyerEmail()) : person.buyerName());
        if (person.recipientAddress() != null) {
            page.line("recipient", String.valueOf(person.recipientName()), person.recipientAddress());
        }
        Integer cycle = order.cycleNoOrNull();
        if (order.subscriptionIdOrNull() != null && cycle != null) {
            page.line("cycle", cycle);
        }
    }

    private static void seller(Page page, @Nullable PublicBusinessInfo seller) {
        if (seller == null) {
            page.line("seller.missing");
            return;
        }
        page.optional("seller.trade-name", seller.tradeName());
        page.line("seller.representative", seller.representative());
        page.line("seller.address", seller.address());
        page.line("seller.phone", seller.phone());
        page.line("seller.email", seller.email());
        page.line("seller.registration-number", seller.registrationNumber());
        PublicBusinessInfo.MailOrder report = seller.mailOrder();
        if (report != null && report.exempt()) {
            page.line("seller.mail-order-exempt");
        } else if (report != null && report.number() != null) {
            page.line("seller.mail-order", report.number(), report.agency() == null ? "" : report.agency());
        }
        page.line("seller.supplier");
    }

    private void item(Page page, StoredOrder.Line line) {
        String name = line.optionOrNull() == null ? line.name() : line.name() + " (" + line.optionOrNull() + ")";
        page.line("items.line", line.seq(), name, messages.getMessage(KEY + "kind." + line.kind()
                .name(), null, page.locale), line.unitPriceWon(), line.quantity(), line.amountWon());
        for (OrderLineInfo info : line.info()) {
            page.line("items.info", messages.getMessage(info.labelKey(), null, page.locale), info.value());
        }
    }

    private void price(Page page, StoredOrder order, @Nullable Instant paidAt) {
        order.charges()
                .forEach(charge -> page.line(
                        charge.kind() == OrderChargeKind.DISCOUNT ? "price.discount" : "price.charge",
                        messages.getMessage(charge.labelKey(), null,
                                page.locale),
                        charge.amountWon()));
        page.line("price.total", order.totalWon());
        if (order.totalWon() == 0) {
            page.line("price.free");
        } else {
            page.line("price.paid", KstTime.format(paidAt == null ? order.placedAt() : paidAt, page.locale));
        }
        ReturnCost cost = order.returnCostOrNull();
        page.line("price.additional." + (cost == null
                ? "NONE"
                : cost.kind()
                        .name()),
                cost == null ? "" : OrderNotices.costArgument(cost));
    }

    /** 거래에 관한 약관과 그 내용을 확인할 수 있는 방법(제13조 제2항 제9호). 약관이 변경된 뒤에도 주문할 때의 내용을 확인할 수 있게 그 버전의 주소를 기재한다. */
    private void terms(Page page, StoredOrder order) {
        OrderTerms terms = order.termsOrNull();
        if (terms == null) {
            page.line("terms.none");
            return;
        }
        page.line("terms.version", terms.version(), KstTime.formatDate(KstTime.toDate(terms.effectiveFrom()),
                page.locale), termsUrl.apply(terms.version(), page.locale));
    }

    private static void supply(Page page, StoredOrder order) {
        for (StoredOrder.Line line : order.lines()) {
            if (line.supplyTermsOrNull() == null) {
                page.line("supply.default", line.name());
            } else {
                page.line("supply.line", line.name(), line.supplyTermsOrNull());
            }
        }
        page.line("supply.limits");
    }

    private void withdrawal(Page page, StoredOrder order) {
        notice(page, order, OrderNotices.WITHDRAWAL_PERIOD);
        notice(page, order, OrderNotices.WITHDRAWAL_LIMIT);
        notice(page, order, OrderNotices.MADE_TO_ORDER);
        page.line("withdrawal.written");
        if (has(order, SalesKind.GOODS)) {
            page.line("withdrawal.return", ComplianceDefaults.REFUND_BUSINESS_DAYS);
            notice(page, order, OrderNotices.RETURN_COST);
            page.line("withdrawal.cost-seller");
        }
        if (has(order, SalesKind.SERVICE) || has(order, SalesKind.DIGITAL)) {
            page.line("withdrawal.refund", ComplianceDefaults.REFUND_BUSINESS_DAYS);
        }
        page.line("withdrawal.no-penalty");
        page.line("withdrawal.form", SELLER_NAME, order.orderNumber(), order.lines()
                .stream()
                .map(StoredOrder.Line::name)
                .collect(Collectors.joining(", ")));
    }

    private static void dispute(Page page, @Nullable PublicBusinessInfo seller) {
        if (seller != null) {
            page.line("dispute.contact", seller.phone(), seller.email());
            page.optional("dispute.address", seller.complaintAddress());
        }
    }

    private static void safety(Page page, @Nullable PublicBusinessInfo seller) {
        PublicBusinessInfo.SafePurchase safety = seller == null ? null : seller.purchaseSafety();
        if (safety == null) {
            page.line("safety.none");
        } else {
            page.line("safety.provider", safety.provider(), safety.registrationNumber() == null
                    ? "-"
                    : safety.registrationNumber(), safety.url());
        }
    }

    private static String sellerName(PublicBusinessInfo seller) {
        return seller.tradeName() == null ? seller.representative() : seller.tradeName();
    }

    private void notice(Page page, StoredOrder order, String item) {
        List<OrderNotices.Notice> found = notices.of(order, order.locale());
        found.stream()
                .filter(notice -> notice.item()
                        .equals(item))
                .forEach(notice -> {
                    if (notice.checkbox()) {
                        // 확인란의 문구는 구매자의 말이므로("이 내용을 확인했습니다") 판매자의 안내와 구분한다
                        page.line("confirmed", notice.text());
                    } else {
                        page.text("- " + notice.text());
                    }
                });
    }

    private static boolean has(StoredOrder order, SalesKind kind) {
        return order.lines()
                .stream()
                .anyMatch(line -> line.kind() == kind);
    }

    /** 작성하는 중인 본문. */
    private final class Page {

        private final Locale locale;

        private final StringBuilder text = new StringBuilder();

        private int number;

        Page(Locale locale) {
            this.locale = locale;
        }

        void section(String name) {
            number++;
            text.append('\n')
                    .append(number)
                    .append(". ")
                    .append(messages.getMessage(KEY + name + ".heading", null, locale))
                    .append('\n');
        }

        void line(String name, Object... arguments) {
            text(messages.getMessage(KEY + name, arguments, locale));
        }

        void optional(String name, @Nullable String value) {
            if (value != null) {
                line(name, value);
            }
        }

        /** 나중에 채울 자리. 채우는 내용이 줄바꿈으로 끝나므로 줄바꿈을 추가하지 않는다. */
        void place(String mark) {
            text.append(mark);
        }

        void text(String line) {
            text.append(line)
                    .append('\n');
        }

        @Override
        public String toString() {
            return text.toString()
                    .strip();
        }
    }
}
