package dev.isaacwell.kasl.commerce;

/**
 * 정기 결제의 조건. 첫 주문의 총금액이 첫 회차의 금액이다. 기간으로 제공하는 용역과 디지털 콘텐츠만 지원한다.
 */
public final class RecurringTerms {

    private static final int MAX_CYCLE_COUNT = 120;

    private static final int MAX_INTRO_CYCLES = 1_200;

    private final CycleUnit cycleUnit;

    private final int cycleCount;

    private final long regularPriceWon;

    private final int introCycles;

    private final NoConsentAction introEndAction;

    private RecurringTerms(Builder builder) {
        this.cycleUnit = builder.cycleUnit;
        this.cycleCount = builder.cycleCount;
        this.regularPriceWon = builder.regularPriceWon;
        this.introCycles = builder.introCycles;
        this.introEndAction = builder.introEndAction;
    }

    /**
     * 조건을 만들기 시작한다.
     *
     * @param unit
     *            주기의 단위
     * @param count
     *            주기의 개수(3이고 단위가 월이면 3개월마다)
     * @param regularPriceWon
     *            한 회차의 정상 금액(원)
     */
    public static Builder builder(CycleUnit unit, int count, long regularPriceWon) {
        return new Builder(unit, count, regularPriceWon);
    }

    /** 주기의 단위. */
    public CycleUnit cycleUnit() {
        return cycleUnit;
    }

    /** 주기의 개수. */
    public int cycleCount() {
        return cycleCount;
    }

    /** 한 회차의 정상 금액(원). */
    public long regularPriceWon() {
        return regularPriceWon;
    }

    /** 첫 주문의 금액이 적용되는 회차 수. 처음부터 정상 금액이면 0이다. */
    public int introCycles() {
        return introCycles;
    }

    /** 처음 약정한 할인·무료 기간이 끝날 때 구매자가 정상 금액에 동의하지 않은 경우의 처리. */
    public NoConsentAction introEndAction() {
        return introEndAction;
    }

    /**
     * {@link RecurringTerms}를 만든다.
     */
    public static final class Builder {

        private final CycleUnit cycleUnit;

        private final int cycleCount;

        private final long regularPriceWon;

        private int introCycles;

        private NoConsentAction introEndAction = NoConsentAction.END;

        private Builder(CycleUnit unit, int count, long regularPriceWon) {
            if (count < 1 || count > MAX_CYCLE_COUNT) {
                throw new IllegalArgumentException("정기 결제 주기의 개수는 1부터 " + MAX_CYCLE_COUNT + "까지 지정할 수 있습니다");
            }
            if (regularPriceWon < 1) {
                throw new IllegalArgumentException("정기 결제의 정상 금액은 1원 이상이어야 합니다");
            }
            this.cycleUnit = unit;
            this.cycleCount = count;
            this.regularPriceWon = regularPriceWon;
        }

        /** 첫 주문의 금액(할인, 0원)이 적용되는 회차 수. 정상 금액으로 변경하기 전에 구매자의 동의를 다시 받는다. */
        public Builder introCycles(int cycles) {
            if (cycles < 1 || cycles > MAX_INTRO_CYCLES) {
                throw new IllegalArgumentException("할인·무료 기간의 회차 수는 1부터 " + MAX_INTRO_CYCLES + "까지 지정할 수 있습니다");
            }
            this.introCycles = cycles;
            return this;
        }

        /** 할인·무료 기간이 끝날 때 구매자가 동의하지 않은 경우의 처리. 지정하지 않으면 {@link NoConsentAction#END}다. */
        public Builder whenIntroEndsWithoutConsent(NoConsentAction action) {
            this.introEndAction = action;
            return this;
        }

        /** 값을 만든다. */
        public RecurringTerms build() {
            return new RecurringTerms(this);
        }
    }
}
