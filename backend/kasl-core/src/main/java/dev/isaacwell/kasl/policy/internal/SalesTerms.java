package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.legal.RecurringPayment;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 물건이나 유료 서비스를 파는 사이트의 이용약관에 더하는 조: 판매자, 주문과 계약, 결제, 공급, 청약철회, 반환과 환급, 정기 결제, 미성년자, 거래 기록, 분쟁. 앞의 조와 그 조를 가리키는 번호를 건드리지
 * 않게 끝에 더하고, 조의 번호와 서로 가리키는 번호를 계산한다. 문장은 문구 사전의 {@code kasl.terms.template.sales.*}에 있다.
 *
 * <p>
 * 근거: 「전자상거래 등에서의 소비자보호에 관한 법률」 제6조·제7조·제8조·제10조·제13조~제15조·제17조·제18조·제24조·제36조와 시행령, 「콘텐츠산업 진흥법」 제27조·제28조와 시행령 제30조,
 * 「방문판매 등에 관한 법률」 제30조~제32조, 「할부거래에 관한 법률」 제2조·제8조·제10조와 시행령 제6조, 「민법」 제5조·제6조·제17조. 조문마다의 근거는 문구 사전에 적었다. 표준약관의 문장을
 * 옮기지 않았다.
 *
 * <p>
 * 조항을 고칠 때 지키는 것: 청약철회와 환급을 법보다 구매자에게 불리하게 적은 문장은 효력이 없다(전자상거래법 제35조). 약관이 한다고 적는 일 가운데 사이트 개발자가 만드는 것은 안내서
 * ({@code docs/site-guide/selling.md})의 "이용약관의 문장과 개발자가 만들 것"과 맞춘다.
 */
final class SalesTerms {

    private static final String KEY = "sales.";

    /** 청약철회를 할 수 없는 경우 가운데 배송하는 물건에만 있는 것(전자상거래법 제17조 ② 1호~4호). */
    private static final List<String> GOODS_EXCLUSIONS = List.of("damaged", "used", "aged", "copied");

    /** 청약철회의 조에서 신용카드 할부의 청약철회를 적은 항의 번호. 그 조의 마지막 항이다. */
    private static final int INSTALLMENT_CLAUSE = 8;

    /** 할부가격을 약관에 적는 단위(만 원). */
    private static final int TEN_THOUSAND_WON = 10_000;

    private static final String PERIOD_END_OR_REFUND = RecurringPayment.PERIOD_END_OR_REFUND.code();

    private final TermsTemplates out;

    private final Map<String, String> facts;

    private final int first;

    private final boolean goods;

    private final boolean digital;

    private final boolean service;

    private final String recurring;

    private int next;

    /**
     * @param out
     *            조를 쌓을 약관
     * @param facts
     *            지금의 사실과 초안 작성 도우미의 답
     * @param first
     *            첫 조의 번호
     */
    SalesTerms(TermsTemplates out, Map<String, String> facts, int first) {
        this.out = out;
        this.facts = facts;
        this.first = first;
        this.next = first;
        this.goods = SalesFacts.sells(facts, SalesFacts.GOODS);
        this.digital = SalesFacts.sells(facts, SalesFacts.DIGITAL);
        this.service = SalesFacts.sells(facts, SalesFacts.SERVICE);
        this.recurring = facts.getOrDefault(SalesFacts.RECURRING, SalesFacts.NO_RECURRING);
    }

    /** 마지막 조의 번호. */
    int last() {
        return first + (recurring() ? 9 : 8);
    }

    /** 구매자의 문의를 받는 연락처와 구매에 관한 소송의 관할을 적은 조의 번호. */
    int disputesArticle() {
        return last();
    }

    /** 그 조에서 소송의 관할을 적은 항의 번호. 디지털 콘텐츠를 팔면 결함의 항이 앞에 하나 더 있다. */
    int courtClause() {
        return digital ? 5 : 4;
    }

    /** 파는 것의 이름을 쉼표로 이은 것. */
    String kindNames() {
        return String.join(", ", SalesFacts.kinds(facts)
                .stream()
                .map(kind -> out.message(KEY + "kind." + kind))
                .toList());
    }

    /**
     * 판매의 조를 모두 쌓는다.
     *
     * @param guests
     *            가입하지 않고 주문한 구매자에게 적용하는 앞의 조항을 적은 문장의 키. 구매자가 모두 회원이거나 약관이 구매자만 다루면 {@code null}
     */
    void write(@Nullable String guests) {
        seller(guests);
        order();
        payment();
        supply();
        withdrawal();
        refund();
        if (recurring()) {
            recurringArticle();
        }
        article("minors").text(KEY + "minors.text");
        records();
        disputes();
    }

    /** 청약철회 기간의 항(번호와 굵은 글씨의 표시 없이). 도우미의 미리보기가 답이 어떤 문장이 되는지 보인다. */
    String withdrawalPeriod() {
        String days = withdrawalDays();
        return out.message(KEY + "withdrawal.period", orderArticle(), days);
    }

    private boolean recurring() {
        return !recurring.equals(SalesFacts.NO_RECURRING);
    }

    private int orderArticle() {
        return first + 1;
    }

    /** 대금을 미리 받고 공급하지 못할 때의 환급(제2항)을 적은 조의 번호. */
    int supplyArticle() {
        return first + 3;
    }

    private int withdrawalArticle() {
        return first + 4;
    }

    private int refundArticle() {
        return first + 5;
    }

    private void seller(@Nullable String guests) {
        article("seller").clause(KEY + "seller.own")
                .clause(KEY + "seller.identity")
                .clause(KEY + "seller.display")
                .clause(KEY + "seller.applied-terms");
        if (guests != null) {
            out.clause(guests, first, last());
        }
    }

    private void order() {
        article("order").clause(KEY + (goods ? "order.confirm-goods" : "order.confirm"))
                .clause(KEY + "order.received")
                .clause(KEY + "order.formed")
                .clause(KEY + "order.refused", supplyArticle())
                .numbered(out.message(KEY + "order.document", documentExtras()));
    }

    /** 계약 내용 문서에 파는 것과 결제에 따라 더 적는 것(전자상거래법 제13조 ② 7호·10호). 없으면 빈 글. */
    private String documentExtras() {
        List<String> extras = new ArrayList<>();
        if (digital) {
            extras.add(out.message(KEY + "order.document.digital"));
        }
        if (SalesFacts.escrow(facts)) {
            extras.add(out.message(KEY + "order.document.escrow"));
        }
        return extras.stream()
                .map(extra -> extra + ", ")
                .collect(Collectors.joining());
    }

    private void payment() {
        article("payment").clause(KEY + "payment.method")
                .clause(KEY + (service || recurring() ? "payment.confirm-period" : "payment.confirm"))
                .clause(KEY + "payment.notice");
        if (SalesFacts.escrow(facts)) {
            out.clause(KEY + "payment.escrow");
        }
        if (digital) {
            out.clause(KEY + "payment.overpaid");
        }
    }

    private void supply() {
        article("supply").clause(KEY + "supply.term", ComplianceDefaults.SUPPLY_ACTION_DAYS,
                ComplianceDefaults.PREPAID_SUPPLY_BUSINESS_DAYS)
                .clause(KEY + "supply.unable", ComplianceDefaults.PREPAID_SUPPLY_BUSINESS_DAYS, refundArticle())
                .clause(KEY + "supply.progress");
    }

    private void withdrawal() {
        List<String> exclusions = new ArrayList<>();
        if (goods) {
            exclusions.addAll(GOODS_EXCLUSIONS);
        }
        if (digital || service) {
            exclusions.add(digital && service ? "started" : digital ? "started-digital" : "started-service");
        }
        // 표시해야 청약철회를 막을 수 있는 것은 2호부터 5호까지다(법 제17조 ⑥): 물건의 훼손(1호)과 주문 제작(6호)은 뺀다
        int marked = exclusions.size();
        exclusions.add("custom");
        article("withdrawal").numbered(withdrawalPeriod())
                .clause(KEY + "withdrawal.late", withdrawalDays())
                .clause(KEY + "withdrawal.mismatch",
                        out.period(ComplianceDefaults.PURCHASE_WITHDRAWAL_MISMATCH_FROM_SUPPLY),
                        ComplianceDefaults.PURCHASE_WITHDRAWAL_MISMATCH_FROM_KNOWN_DAYS)
                .clause(KEY + "withdrawal.excluded")
                .list(KEY + "withdrawal.excluded.", exclusions.toArray(String[]::new));
        String marks = goods
                ? out.message(KEY + "withdrawal.marked-range", 2, marked)
                : out.message(KEY + "withdrawal.marked-one", marked);
        List<String> measures = new ArrayList<>(List.of(out.message(KEY + "withdrawal.marked", marks)));
        if (digital) {
            measures.add(out.message(KEY + "withdrawal.trial"));
        }
        measures.add(out.message(KEY + "withdrawal.unmarked"));
        out.numbered(String.join(" ", measures))
                .clause(KEY + "withdrawal.how", disputesArticle())
                .clause(KEY + "withdrawal.proof")
                .numbered(installment());
    }

    /**
     * 신용카드 할부의 청약철회(할부거래법 제8조). 구매자가 할부를 고르는지는 주문마다 달라 조건문으로 적는다. 돌려보낼 물건이 없는 사이트에는 반환 비용의 문장이 없다.
     */
    private String installment() {
        String text = out.message(KEY + "withdrawal.installment", ComplianceDefaults.INSTALLMENT_MIN_MONTHS,
                ComplianceDefaults.INSTALLMENT_MIN_PAYMENTS,
                ComplianceDefaults.CARD_INSTALLMENT_WITHDRAWAL_MIN_WON / TEN_THOUSAND_WON,
                ComplianceDefaults.INSTALLMENT_WITHDRAWAL_DAYS);
        return goods ? text + " " + out.message(KEY + "withdrawal.installment-return") : text;
    }

    /** 청약철회 기간의 날수. 답하기 전에는 작성할 자리다: 더 긴 기간을 약속했는지는 사이트만 안다. */
    private String withdrawalDays() {
        String choice = facts.get(TermsTemplates.ANSWER_WITHDRAWAL);
        String days = "longer".equals(choice)
                ? facts.get(TermsTemplates.ANSWER_WITHDRAWAL + ".withdrawal-days")
                : "statutory".equals(choice)
                        ? Integer.toString(ComplianceDefaults.PURCHASE_WITHDRAWAL_DAYS)
                        : null;
        return days == null
                ? out.placeholder(TermsTemplates.TERMS + "sales-withdrawal")
                : out.message(KEY + "days", days);
    }

    /** 구매자의 문의와 불만을 받는 연락처: 사업자 정보의 값이다. 아직 적지 않았으면 작성할 자리로 남긴다. */
    private String contact() {
        String contact = SalesFacts.buyerContact(facts);
        return contact == null ? out.placeholder(TermsTemplates.TERMS + "sales-contact") : contact;
    }

    private void refund() {
        List<String> returns = new ArrayList<>();
        if (goods) {
            returns.add(out.message(KEY + "refund.return-goods"));
        }
        if (service) {
            returns.add(out.message(KEY + "refund.return-service"));
        }
        if (digital) {
            returns.add(out.message(KEY + "refund.return-digital"));
        }
        String within = !goods
                ? "refund.within-no-goods"
                : digital || service ? "refund.within-mixed" : "refund.within-goods";
        article("refund").numbered(String.join(" ", returns))
                .clause(KEY + within, ComplianceDefaults.REFUND_BUSINESS_DAYS,
                        ComplianceDefaults.REFUND_DELAY_INTEREST_PERCENT)
                .clause(KEY + "refund.card");
        if (goods) {
            out.clause(KEY + "refund.cost", withdrawalArticle(), INSTALLMENT_CLAUSE)
                    .numbered(shipping())
                    .clause(KEY + "refund.consumed");
        }
        out.clause(KEY + "refund.no-penalty");
    }

    /**
     * 주문할 때 지급한 배송비의 항(번호 없이). 마음을 바꾼 청약철회의 부담은 지침이 약정에 맡겨, 답하기 전에는 작성할 자리다. 도우미의 미리보기가 답이 어떤 문장이 되는지 보인다.
     */
    String shipping() {
        String choice = facts.get(TermsTemplates.ANSWER_SHIPPING);
        String rule = choice == null
                ? out.message(KEY + "refund.shipping.undecided", out.placeholder(TermsTemplates.TERMS
                        + "sales-shipping"))
                : out.message(KEY + "refund.shipping." + choice);
        return out.message(KEY + "refund.shipping", withdrawalArticle(), rule);
    }

    /** 배송하는 물건을 파는지. */
    boolean goods() {
        return goods;
    }

    private void recurringArticle() {
        article("recurring").clause(KEY + "recurring.cycle")
                .clause(KEY + "recurring.cancel", disputesArticle());
        String digitalRefund = digital
                ? out.message(KEY + "recurring.refund-digital", ComplianceDefaults.REFUND_BUSINESS_DAYS)
                : null;
        if (recurring.equals(PERIOD_END_OR_REFUND)) {
            periodEndOrRefund(digitalRefund);
        } else {
            out.clauseAnd(KEY + "recurring." + recurring, digitalRefund);
        }
        if (digital) {
            out.clause(KEY + "recurring.digital-notice");
        }
        out.clause(KEY + "recurring.increase", ComplianceDefaults.RECURRING_CHANGE_CONSENT_DAYS)
                .clause(KEY + "recurring.withdrawal", withdrawalArticle(), refundArticle());
    }

    /**
     * 해지하는 두 방법을 같은 모양의 호로 나란히 적고, 해당하면 자동 갱신 계약의 종료일 통지를 더한다. 종료일 통지는 용역의 계약에만 있는 의무라(방문판매법 제30조 ③) 물건만 파는 사이트에는 없다.
     */
    private void periodEndOrRefund(@Nullable String digitalRefund) {
        String key = KEY + "recurring." + PERIOD_END_OR_REFUND;
        String delay = out.message(key + ".delay");
        out.clause(key)
                .items(List.of(out.message(key + ".period-end"), String.join(" ", out.message(key + ".refund"),
                        digitalRefund == null ? delay : digitalRefund + " " + delay)))
                .clause(key + ".change");
        if (digital || service) {
            String kinds = SalesFacts.kinds(facts)
                    .stream()
                    .filter(kind -> !kind.equals(SalesFacts.GOODS))
                    .map(kind -> out.message(KEY + "kind." + kind))
                    .collect(Collectors.joining(", "));
            out.clause(KEY + "recurring.expiry-notice",
                    ComplianceDefaults.CONTINUOUS_TRADE_EXPIRY_NOTICE_EXEMPT_MONTHS,
                    ComplianceDefaults.CONTINUOUS_TRADE_EXPIRY_NOTICE_FROM_DAYS,
                    ComplianceDefaults.CONTINUOUS_TRADE_EXPIRY_NOTICE_UNTIL_DAYS, kinds);
        }
    }

    private void records() {
        article("records").clause(KEY + "records.retention",
                out.period(ComplianceDefaults.TRADE_CONTRACT_RECORD_RETENTION),
                out.period(ComplianceDefaults.TRADE_COMPLAINT_RECORD_RETENTION),
                out.period(ComplianceDefaults.TRADE_ADVERTISEMENT_RECORD_RETENTION));
        if (facts.containsKey(PolicyTemplates.MEMBER_SIGNUP_MODE)) {
            out.numbered(String.join(" ", out.message(KEY + "records.view", disputesArticle()),
                    out.message(KEY + "records.view-withdrawn")))
                    .clause(KEY + (SalesFacts.guestBuyers(facts) ? "records.separate-both" : "records.separate"));
        } else {
            out.clause(KEY + "records.view", disputesArticle())
                    .clause(KEY + "records.separate-guests");
        }
    }

    private void disputes() {
        article("disputes").clause(KEY + "disputes.complaints", contact());
        if (digital) {
            out.clause(KEY + "disputes.defect", ComplianceDefaults.REFUND_BUSINESS_DAYS);
        }
        out.clause(KEY + "disputes.standard")
                .clause(KEY + (digital ? "disputes.mediation-digital" : "disputes.mediation"))
                .clause(KEY + "disputes.court");
    }

    private TermsTemplates article(String name) {
        return out.article(KEY + name, next++);
    }
}
