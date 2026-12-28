package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 정기 권한 점검이 지금 필요한 이유.
 *
 * <p>
 * 응답({@code AccountReviewCurrent.dueReason})에는 이 이름 그대로 실리고, 점검 알림의 {@code reason}과 메시지 키에는 {@link #code()}를 쓴다.
 */
@ModuleApi
public enum AccountReviewDueReason {

    /** 지정한 점검 날짜가 됐는데 그 날짜부터의 점검이 없다. */
    DATE_PASSED("date-passed"),

    /** 마지막 점검 뒤 최대 간격이 지났다. */
    MAX_INTERVAL("max-interval");

    private final String code;

    AccountReviewDueReason(String code) {
        this.code = code;
    }

    /**
     * 점검 알림의 사유 이름(메시지 키의 끝).
     */
    public String code() {
        return code;
    }
}
