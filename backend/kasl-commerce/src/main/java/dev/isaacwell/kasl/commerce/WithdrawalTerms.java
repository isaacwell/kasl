package dev.isaacwell.kasl.commerce;

import org.jspecify.annotations.Nullable;

/**
 * 청약철회를 제한할 수 있는 상품의 선언(전자상거래법 제17조 제2항). 선언하지 않은 상품은 청약철회를 제한할 수 없고, 선언한 문구는 주문 확인 화면과 계약 내용을 적은 문서에 표시된다.
 *
 * <p>
 * 문구는 사이트의 문구 사전에 있는 키로 넘긴다. 기간을 7일보다 짧게 하거나 효과를 줄이는 지정은 없다(제35조).
 */
public final class WithdrawalTerms {

    /** 선언의 종류. 값이 추가될 수 있다. */
    public enum Rule {

        /** 제한하지 않는다. */
        UNRESTRICTED,

        /** 주문에 따라 따로 생산하는 상품. */
        MADE_TO_ORDER,

        /** 제공을 시작하면 제한되는 용역. */
        SERVICE_ONCE_STARTED,

        /** 제공을 시작하면 제한되는 디지털 콘텐츠. */
        DIGITAL_ONCE_STARTED,

        /** 사용, 시간의 경과, 포장의 훼손으로 제한되는 상품. */
        CONDITIONAL
    }

    private static final WithdrawalTerms UNRESTRICTED = new WithdrawalTerms(Rule.UNRESTRICTED, null, null, null, null);

    private final Rule rule;

    private final @Nullable String noticeKey;

    private final @Nullable String harmReasonKey;

    private final @Nullable TrialMethod trial;

    private final @Nullable WithdrawalLimit limit;

    private WithdrawalTerms(Rule rule, @Nullable String noticeKey, @Nullable String harmReasonKey,
            @Nullable TrialMethod trial, @Nullable WithdrawalLimit limit) {
        this.rule = rule;
        this.noticeKey = noticeKey == null ? null : InputTexts.messageKey("청약철회 제한의 안내", noticeKey);
        this.harmReasonKey = harmReasonKey == null
                ? null
                : InputTexts.messageKey("회복할 수 없는 중대한 피해가 예상되는 이유", harmReasonKey);
        this.trial = trial;
        this.limit = limit;
    }

    /** 제한하지 않는다. 조건을 지정하지 않은 상품과 같다. */
    public static WithdrawalTerms unrestricted() {
        return UNRESTRICTED;
    }

    /**
     * 주문에 따라 따로 생산하는 상품(시행령 제21조). 주문 확인 화면이 별도로 알리고 구매자의 동의를 받는다.
     *
     * <p>
     * 따로 생산한다는 사실만으로는 제한할 수 없다. 청약철회를 인정하면 판매자에게 회복할 수 없는 중대한 피해가 예상되는 이유를 함께 넘겨야 하고, 그 이유는 주문 확인 화면, 계약 문서, 관리자의 거절
     * 화면에 표시된다.
     *
     * @param noticeKey
     *            청약철회가 제한된다는 안내의 문구 키
     * @param harmReasonKey
     *            회복할 수 없는 중대한 피해가 예상되는 이유의 문구 키
     */
    public static WithdrawalTerms madeToOrder(String noticeKey, String harmReasonKey) {
        return new WithdrawalTerms(Rule.MADE_TO_ORDER, noticeKey, harmReasonKey, null, null);
    }

    /** 제공을 시작하면 제한되는 용역(제17조 제2항 제5호). 주문 확인 화면이 이 사실을 표시한다. */
    public static WithdrawalTerms serviceOnceStarted(String noticeKey) {
        return new WithdrawalTerms(Rule.SERVICE_ONCE_STARTED, noticeKey, null, null, null);
    }

    /** 제공을 시작하면 제한되는 디지털 콘텐츠(같은 호, 제17조 제6항 단서). 미리 사용해 보는 방법을 함께 선언한다. */
    public static WithdrawalTerms digitalOnceStarted(String noticeKey, TrialMethod trial) {
        return new WithdrawalTerms(Rule.DIGITAL_ONCE_STARTED, noticeKey, null, trial, null);
    }

    /** 사용, 시간의 경과, 포장의 훼손으로 제한되는 상품(제17조 제2항 제2호부터 제4호까지). */
    public static WithdrawalTerms conditional(WithdrawalLimit limit, String noticeKey) {
        return new WithdrawalTerms(Rule.CONDITIONAL, noticeKey, null, null, limit);
    }

    /** 선언의 종류. */
    public Rule rule() {
        return rule;
    }

    /** 구매자에게 표시하는 안내의 문구 키. 제한하지 않으면 {@code null}. */
    public @Nullable String noticeKey() {
        return noticeKey;
    }

    /** 회복할 수 없는 중대한 피해가 예상되는 이유의 문구 키. 주문 제작 상품에만 있다. */
    public @Nullable String harmReasonKey() {
        return harmReasonKey;
    }

    /** 미리 사용해 보는 방법. 디지털 콘텐츠에만 있다. */
    public @Nullable TrialMethod trial() {
        return trial;
    }

    /** 제한하는 상태. {@link Rule#CONDITIONAL}에만 있다. */
    public @Nullable WithdrawalLimit limit() {
        return limit;
    }
}
