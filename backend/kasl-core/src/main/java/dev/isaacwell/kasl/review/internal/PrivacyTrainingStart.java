package dev.isaacwell.kasl.review.internal;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 새 관리자가 첫 교육을 받을 시기. 법령에 정한 날수는 없고 운영 주체가 고른다.
 */
public enum PrivacyTrainingStart {

    /** 개인정보를 다루기 전. 기본값. 날짜로 된 기한이 없다. */
    BEFORE_ACCESS(null),

    /** 계정을 만든 날부터 7일 안. */
    WITHIN_7_DAYS(7),

    /** 계정을 만든 날부터 30일 안. */
    WITHIN_30_DAYS(30);

    private final @Nullable Integer days;

    PrivacyTrainingStart(@Nullable Integer days) {
        this.days = days;
    }

    /** 계정을 만든 날부터의 날수. 개인정보를 다루기 전이면 {@code null}. */
    public @Nullable Integer days() {
        return days;
    }

    /**
     * 첫 교육의 기한.
     *
     * @param createdOn
     *            계정을 만든 날(한국 시간)
     * @return 기한. 날수로 정하지 않았으면 {@code null}
     */
    public @Nullable LocalDate dueOn(LocalDate createdOn) {
        return days == null ? null : createdOn.plusDays(days);
    }
}
