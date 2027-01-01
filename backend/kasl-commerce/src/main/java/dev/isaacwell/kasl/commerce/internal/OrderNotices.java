package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.i18n.KstTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/**
 * 구매자가 주문 확인 화면에서 확인하는 문구. 서버가 문구와 해시를 내려 주고, 확인 요청이 같은 해시를 보냈는지 대조한다: 화면을 직접 만든 사이트도 고지를 생략하지 못한다.
 */
public class OrderNotices {

    /** 주문 내용과 총금액(전자상거래법 제14조 제2항). */
    public static final String CONTENTS = "order-contents";

    /** 미성년자가 체결한 계약의 취소(제13조 제3항). 나이를 묻지 않고 모든 구매자에게 표시한다. */
    public static final String MINOR = "minor-notice";

    /** 청약철회의 기간과 방법(제13조 제2항 제5호). */
    public static final String WITHDRAWAL_PERIOD = "withdrawal-period";

    /** 단순 변심으로 물건을 반환할 때의 비용(시행령 제20조 제1호). 주문을 만들 때 지정한 값이다. */
    public static final String RETURN_COST = "return-cost";

    /** 청약철회가 제한되는 상품과 이유(제17조 제6항). */
    public static final String WITHDRAWAL_LIMIT = "withdrawal-limit";

    /** 주문 제작 상품의 청약철회 제한에 대한 별도의 동의(시행령 제21조). */
    public static final String MADE_TO_ORDER = "made-to-order";

    /** 정기 결제의 금액, 주기, 다음 결제일, 해지의 방법과 효과. */
    public static final String RECURRING_TERMS = "recurring-terms";

    /** 이 주문에 적용될 이용약관(제13조 제2항 제9호). 버전이 변경되면 문구도 달라져, 구매자가 보지 않은 약관이 적용되지 않는다. */
    public static final String TERMS_OF_USE = "terms-of-use";

    private static final String PREFIX = "kasl.commerce.notice.";

    private final MessageSource messages;

    private final SalesLookup sales;

    private final Supplier<@Nullable OrderTerms> terms;

    private final Clock clock;

    /**
     * @param messages
     *            문구
     * @param sales
     *            판매의 선언(정기 결제의 해지 방법)
     * @param terms
     *            지금 시행 중인 이용약관. 없으면 {@code null}을 돌려준다
     * @param clock
     *            시계
     */
    public OrderNotices(MessageSource messages, SalesLookup sales, Supplier<@Nullable OrderTerms> terms,
            Clock clock) {
        this.messages = messages;
        this.sales = sales;
        this.terms = terms;
        this.clock = clock;
    }

    /**
     * 확인하는 문구 하나.
     *
     * @param item
     *            항목
     * @param lineSeq
     *            상품에 대한 문구이면 상품의 순서
     * @param lineId
     *            상품에 대한 문구이면 상품 행의 번호
     * @param checkbox
     *            구매자가 직접 선택하는 확인란인지. 아니면 표시만 한다
     * @param messageKey
     *            문구의 키. 사이트의 안내가 포함된 문구이면 사이트의 키다
     * @param text
     *            문구
     * @param textHash
     *            문구의 해시(언어와 키 포함)
     * @param locale
     *            문구의 언어
     * @param terms
     *            이용약관의 문구이면 표시한 약관. 시행 중인 약관이 없거나 다른 문구이면 {@code null}이다
     */
    public record Notice(String item, @Nullable Integer lineSeq, @Nullable Long lineId, boolean checkbox,
            String messageKey, String text, String textHash, Locale locale, @Nullable OrderTerms terms) {
    }

    /**
     * 구매자가 주문을 확인할 때 필요한 문구 전체: 계약의 내용과 지금 시행 중인 이용약관. 순서대로 표시한다.
     *
     * @param order
     *            주문
     * @param locale
     *            구매자가 보는 언어
     */
    public List<Notice> ofConfirmation(StoredOrder order, Locale locale) {
        List<Notice> notices = new ArrayList<>(of(order, locale));
        notices.add(termsOfUse(locale));
        return List.copyOf(notices);
    }

    private Notice termsOfUse(Locale locale) {
        OrderTerms current = terms.get();
        String key = PREFIX + (current == null ? "terms-of-use-none" : "terms-of-use");
        String text = current == null
                ? messages.getMessage(key, null, locale)
                : messages.getMessage(key, new Object[]{current.version(), KstTime.formatDate(KstTime.toDate(current
                        .effectiveFrom()), locale)}, locale);
        return new Notice(TERMS_OF_USE, null, null, false, key, text, hash(locale, key, text), locale, current);
    }

    /**
     * 그 주문의 계약 내용에 대한 문구. 순서대로 표시한다. 계약 문서는 주문에 저장된 약관을 기재하므로 여기에는 이용약관이 없다.
     *
     * @param order
     *            주문
     * @param locale
     *            구매자가 보는 언어
     */
    public List<Notice> of(StoredOrder order, Locale locale) {
        List<Notice> notices = new ArrayList<>();
        notices.add(notice(CONTENTS, null, true, PREFIX + (order.totalWon() == 0
                ? "order-contents-free"
                : "order-contents"), locale, order.totalWon()));
        notices.add(notice(MINOR, null, false, PREFIX + "minor", locale));
        addWithdrawalPeriods(order, locale, notices);
        ReturnCost cost = order.returnCostOrNull();
        if (cost != null) {
            notices.add(notice(RETURN_COST, null, false, PREFIX + "return-cost." + cost.kind()
                    .name(), locale, costArgument(cost)));
        }
        for (StoredOrder.Line line : order.lines()) {
            addWithdrawalLimit(line, locale, notices);
        }
        RecurringTerms recurring = order.recurringOrNull();
        if (recurring != null) {
            notices.add(recurringTerms(order.totalWon(), recurring, locale));
        }
        return List.copyOf(notices);
    }

    /** 반환 비용의 문구에 표시하는 값: 금액이나 산정하는 방법. 판매자가 부담하면 문구에 값이 없다. */
    public static Object costArgument(ReturnCost cost) {
        Long amount = cost.amountWon();
        String method = cost.method();
        return amount != null ? amount : method == null ? "" : method;
    }

    private void addWithdrawalPeriods(StoredOrder order, Locale locale, List<Notice> notices) {
        long periods = order.lines()
                .stream()
                .mapToInt(StoredOrder.Line::withdrawalDays)
                .distinct()
                .count();
        if (periods == 1) {
            notices.add(notice(WITHDRAWAL_PERIOD, null, false, PREFIX + "withdrawal-period", locale, order.lines()
                    .getFirst()
                    .withdrawalDays()));
            return;
        }
        for (StoredOrder.Line line : order.lines()) {
            notices.add(notice(WITHDRAWAL_PERIOD, line, false, PREFIX + "withdrawal-period-line", locale, line.name(),
                    line.withdrawalDays()));
        }
    }

    private void addWithdrawalLimit(StoredOrder.Line line, Locale locale, List<Notice> notices) {
        WithdrawalTerms terms = line.withdrawalTerms();
        String noticeKey = terms.noticeKey();
        if (noticeKey == null) {
            return;
        }
        String siteText = messages.getMessage(noticeKey, null, locale);
        String harmKey = terms.harmReasonKey();
        if (harmKey == null) {
            String text = messages.getMessage(PREFIX + "withdrawal-limit", new Object[]{line.name(), siteText}, locale);
            notices.add(notice(WITHDRAWAL_LIMIT, line, noticeKey, text, locale));
            return;
        }
        String text = messages.getMessage(PREFIX + "made-to-order", new Object[]{line.name(), siteText, messages
                .getMessage(harmKey, null, locale)}, locale);
        notices.add(notice(MADE_TO_ORDER, line, noticeKey, text, locale));
    }

    private Notice recurringTerms(long firstWon, RecurringTerms terms, Locale locale) {
        LocalDate today = LocalDate.now(clock.withZone(CommerceFeature.ZONE));
        LocalDate next = CyclePeriods.starting(today, terms)
                .startOf(2);
        LocalDate regular = CyclePeriods.regularChargeOn(today, terms);
        String cancellation = messages.getMessage(PREFIX + "recurring-cancel." + (sales
                .recurring() == RecurringPayment.PERIOD_END_OR_REFUND ? "period-end-or-refund" : "prorated-refund"),
                null, locale);
        String cycle = messages.getMessage(PREFIX + "recurring-cycle." + terms.cycleUnit()
                .name(), new Object[]{terms.cycleCount()}, locale);
        return notice(RECURRING_TERMS, null, true, PREFIX + recurringKey(firstWon, terms), locale, cycle, terms
                .regularPriceWon(), KstTime.formatDate(next, locale), cancellation, firstWon, terms.introCycles(),
                regular == null
                        ? ""
                        : KstTime.formatDate(regular, locale));
    }

    /** 무료인 회차에는 결제하는 금액이 없으므로 2회차의 날짜를 결제일로 표시하지 않는다. */
    private static String recurringKey(long firstWon, RecurringTerms terms) {
        if (terms.introCycles() == 0 || firstWon == terms.regularPriceWon()) {
            return "recurring-terms";
        }
        if (firstWon == 0) {
            return "recurring-terms-free";
        }
        return terms.introCycles() == 1 ? "recurring-terms-discount-once" : "recurring-terms-discount";
    }

    private Notice notice(String item, StoredOrder.@Nullable Line line, boolean checkbox, String key, Locale locale,
            Object... arguments) {
        String text = messages.getMessage(key, arguments, locale);
        return new Notice(item, line == null ? null : line.seq(), line == null ? null : line.lineId(), checkbox, key,
                text, hash(locale, key, text), locale, null);
    }

    private static Notice notice(String item, StoredOrder.Line line, String key, String text, Locale locale) {
        return new Notice(item, line.seq(), line.lineId(), true, key, text, hash(locale, key, text), locale, null);
    }

    private static String hash(Locale locale, String key, String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((locale.toLanguageTag() + "\n" + key + "\n" + text).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of()
                    .formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다", e);
        }
    }
}
