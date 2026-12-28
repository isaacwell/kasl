package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import java.time.Period;

/**
 * 정기 교육의 주기. 1년보다 긴 값은 두지 않는다: 「개인정보의 안전성 확보조치 기준」 안내서가 연 1회 이상으로 풀이한다.
 */
public enum PrivacyTrainingInterval {

    /** 1년마다. 기본값. */
    YEARLY(ComplianceDefaults.PRIVACY_TRAINING_INTERVAL),

    /** 6개월마다. */
    HALF_YEARLY(Period.ofMonths(6));

    private final Period period;

    PrivacyTrainingInterval(Period period) {
        this.period = period;
    }

    /** 마지막 교육일부터 다음 교육의 기한까지. */
    public Period period() {
        return period;
    }
}
