package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingSummary;
import dev.isaacwell.kasl.settings.SettingTypes;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.support.DefaultMessageSourceResolvable;

/**
 * 개인정보취급자 교육 일정의 설정 저장소 키. 교육 의무(보호법 제28조 ②)는 내부 관리계획을 생략한 곳에도 남으므로 계획과 따로 둔다. 최고관리자가 교육 화면에서 바꾸고(전용 API) 변경은 감사 로그에
 * 남는다.
 */
public final class PrivacyTrainingSettingKeys {

    /** 교육 화면의 관리자 주소. */
    public static final String SCREEN = "/reviews/training";

    /** 교육 방법의 이름. 내부 관리계획의 달라진 설정을 보이는 이름과 같다. */
    private static final String METHOD_NAME = "kasl.policy.fact.review.training-methods.value.";

    private static final String METHOD_NAMES_JOINED = "kasl.settings.key.kasl.privacy-training.methods.summary.joined";

    /** 정기 교육 주기. */
    public static final SettingKey<PrivacyTrainingInterval> INTERVAL = SettingKey
            .builder("kasl.privacy-training.interval", SettingTypes.enumOf(PrivacyTrainingInterval.class),
                    PrivacyTrainingInterval.YEARLY)
            .group(SettingGroup.REVIEW)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .screen(SCREEN)
            .build();

    /** 새 관리자의 첫 교육 시기. */
    public static final SettingKey<PrivacyTrainingStart> FIRST_TRAINING = SettingKey
            .builder("kasl.privacy-training.first-training", SettingTypes.enumOf(PrivacyTrainingStart.class),
                    PrivacyTrainingStart.BEFORE_ACCESS)
            .group(SettingGroup.REVIEW)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .screen(SCREEN)
            .build();

    /** 교육 방법. 하나 이상. */
    public static final SettingKey<List<PrivacyTrainingMethod>> METHODS = SettingKey
            .builder("kasl.privacy-training.methods",
                    SettingTypes.listOf(SettingTypes.enumOf(PrivacyTrainingMethod.class)),
                    List.of(PrivacyTrainingMethod.ONLINE))
            .group(SettingGroup.REVIEW)
            .access(SettingAccess.superAdmin())
            .readOnly()
            .screen(SCREEN)
            .summary(PrivacyTrainingSettingKeys::methodNames)
            .validator(methods -> methods.isEmpty() ? "kasl.review.error.training-methods-required" : null)
            .build();

    private PrivacyTrainingSettingKeys() {
    }

    /** 고른 교육 방법의 이름을 쉼표로 이은 글. 수만 보이면 무엇인지 알 수 없다. */
    private static @Nullable SettingSummary methodNames(List<PrivacyTrainingMethod> methods) {
        return methods.stream()
                .map(method -> new DefaultMessageSourceResolvable(METHOD_NAME + method.name()))
                .reduce((names, name) -> new DefaultMessageSourceResolvable(new String[]{METHOD_NAMES_JOINED},
                        new Object[]{names, name}))
                .map(names -> SettingSummary.of("kasl.settings.key.kasl.privacy-training.methods.summary", names))
                .orElse(null);
    }

    /**
     * 이 영역이 등록하는 키 전부.
     */
    public static List<SettingKey<?>> all() {
        return List.of(INTERVAL, FIRST_TRAINING, METHODS);
    }
}
