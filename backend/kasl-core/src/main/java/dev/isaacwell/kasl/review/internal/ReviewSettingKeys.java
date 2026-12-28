package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 정기 점검의 설정 저장소 키.
 */
public final class ReviewSettingKeys {

    /** 권한 점검 날짜를 이보다 많이 둘 수 없다(매달 하나면 충분하다). */
    public static final int MAX_ACCOUNT_REVIEW_DATES = 12;

    /** 정기 권한 점검 화면의 관리자 주소. 점검 날짜는 그 화면에서 바꾼다. */
    public static final String ACCOUNT_REVIEW_SCREEN = "/reviews/accounts";

    /**
     * 정기 권한 점검 날짜({@code MM-dd}, 한국 시간). 최고관리자가 정기 권한 점검 화면에서 바꾸고(전용 API, 사이트 설정 화면에서는 볼 수만 있다) 변경은 감사 로그에 남는다. <b>저장된
     * 값이 없거나 비어 있으면 yaml의 기본값</b>({@code kasl.account-review.dates}, 기본값 공급자)을 쓴다. 2월 29일은 쓸 수 없다.
     */
    public static final SettingKey<List<String>> ACCOUNT_REVIEW_DATES = SettingKey
            .builder("kasl.account-review.dates", SettingTypes.listOf(SettingTypes.STRING), List.<String>of())
            .defaultFrom(binder -> binder.bindOrCreate("kasl.account-review", KaslProperties.AccountReview.class)
                    .dates())
            .group(SettingGroup.REVIEW)
            .access(SettingAccess.superAdmin())
            .requiresReauthentication()
            .readOnly()
            .screen(ACCOUNT_REVIEW_SCREEN)
            .validator(ReviewSettingKeys::validateDates)
            .build();

    private ReviewSettingKeys() {
    }

    /**
     * 이 영역이 등록하는 키 전부.
     */
    public static List<SettingKey<?>> all() {
        return List.of(ACCOUNT_REVIEW_DATES);
    }

    private static @Nullable String validateDates(List<String> values) {
        if (values.size() > MAX_ACCOUNT_REVIEW_DATES) {
            return "kasl.review.error.too-many-dates";
        }
        try {
            ReviewSettings.parseDates(values);
        } catch (IllegalArgumentException e) {
            return "kasl.review.error.invalid-date";
        }
        return null;
    }
}
