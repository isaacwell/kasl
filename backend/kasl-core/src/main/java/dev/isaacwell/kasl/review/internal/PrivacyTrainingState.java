package dev.isaacwell.kasl.review.internal;

import org.jspecify.annotations.Nullable;

/**
 * 관리자 한 사람의 교육 상태. 저장하지 않고 교육 기록과 교육 일정에서 센다. 차례는 급한 것부터이고 화면과 알림이 이 차례를 쓴다.
 */
public enum PrivacyTrainingState {

    /** 계정을 만든 뒤 교육 기록이 있었던 적이 없고, 첫 교육의 기한이 지났다. */
    FIRST_OVERDUE("first-overdue"),

    /** 다음 정기 교육의 기한이 지났다. */
    OVERDUE("overdue"),

    /**
     * 교육 기록이 없는데, 계정을 만든 지 오래되어 교육한 기록이 보관 기간이 지나 파기되었을 수 있다. 한 번도 교육받지 않은 것인지 구별할 수 없으므로 첫 교육이라고 하지 않고, 기한도 세지 않는다.
     */
    NO_RECORD("no-record"),

    /** 교육 기록이 없고, 개인정보를 다루기 전에 받아야 한다. */
    FIRST_NEEDED("first-needed"),

    /** 교육 기록이 없고, 첫 교육의 기한이 남았다. */
    FIRST_SOON("first-soon"),

    /** 다음 정기 교육의 기한이 한 달 안이다. */
    SOON("soon"),

    /** 다음 정기 교육의 기한이 한 달 넘게 남았다. */
    DONE(null);

    /** 직원 없이 대표자 혼자 운영해 교육이 법정 의무가 아닌 사이트의 사유: 교육 기록이 없다. */
    private static final String RECOMMENDED_FIRST = "recommended-first";

    /** 같은 사이트의 사유: 다음 교육을 받을 시기다. */
    private static final String RECOMMENDED_AGAIN = "recommended-again";

    private final @Nullable String reason;

    PrivacyTrainingState(@Nullable String reason) {
        this.reason = reason;
    }

    /** 점검 알림의 사유. 알리지 않는 상태면 {@code null}. */
    public @Nullable String alertReason() {
        return reason;
    }

    /** 교육이 법정 의무가 아닌 사이트에서 의무처럼 적지 않는 점검 알림의 사유. 알리지 않는 상태면 {@code null}. */
    @Nullable
    String recommendedReason() {
        return switch (this) {
            case FIRST_OVERDUE, NO_RECORD, FIRST_NEEDED, FIRST_SOON -> RECOMMENDED_FIRST;
            case OVERDUE, SOON -> RECOMMENDED_AGAIN;
            case DONE -> null;
        };
    }

    /** 교육 기록이 없거나 정기 교육의 기한이 지났는지. */
    boolean untrained() {
        return switch (this) {
            case FIRST_OVERDUE, NO_RECORD, FIRST_NEEDED, FIRST_SOON, OVERDUE -> true;
            case SOON, DONE -> false;
        };
    }
}
