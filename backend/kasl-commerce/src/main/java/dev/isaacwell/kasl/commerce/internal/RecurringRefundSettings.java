package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import dev.isaacwell.kasl.settings.Settings;
import java.util.List;

/**
 * 정기 결제를 바로 종료할 때의 환급액 계산에서 운영 주체가 선택하는 두 가지. 법령이 정하지 않아 기본값은 "아직 선택하지 않음"이고, 선택한 이유를 감사 로그에 남긴다.
 */
public class RecurringRefundSettings {

    /** 해지한 날의 처리. */
    public enum CancelDay {

        /** 아직 선택하지 않음. */
        UNDECIDED,

        /** 이용한 날에 포함함. */
        USED,

        /** 이용한 날에 포함하지 않음(환급액이 더 많음). */
        UNUSED
    }

    /** 환급액에서 1원보다 작은 금액의 처리. */
    public enum Rounding {

        /** 아직 선택하지 않음. */
        UNDECIDED,

        /** 올림(환급액이 더 많음). */
        UP,

        /** 버림. */
        DOWN
    }

    /** 해지한 날을 이용한 날에 포함하는지. */
    public static final SettingKey<CancelDay> CANCEL_DAY = SettingKey
            .builder("kasl.commerce.recurring-refund.cancel-day", SettingTypes.enumOf(CancelDay.class),
                    CancelDay.UNDECIDED)
            .group(SettingGroup.BASIC)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .build();

    /** 1원보다 작은 금액의 처리. */
    public static final SettingKey<Rounding> ROUNDING = SettingKey
            .builder("kasl.commerce.recurring-refund.rounding", SettingTypes.enumOf(Rounding.class), Rounding.UNDECIDED)
            .group(SettingGroup.BASIC)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .build();

    private final Settings settings;

    /**
     * @param settings
     *            설정 저장소
     */
    public RecurringRefundSettings(Settings settings) {
        this.settings = settings;
    }

    /** 설정의 키. 정기 결제를 사용하는 사이트에만 등록한다. */
    public static List<SettingKey<?>> keys() {
        return List.of(CANCEL_DAY, ROUNDING);
    }

    /** 두 가지를 모두 선택했는지. */
    public boolean decided() {
        return settings.get(CANCEL_DAY) != CancelDay.UNDECIDED && settings.get(ROUNDING) != Rounding.UNDECIDED;
    }

    /** 해지한 날을 이용한 날로 계산하는지. 선택하기 전에는 구매자에게 유리하게 포함하지 않는다. */
    public boolean cancelDayUsed() {
        return settings.get(CANCEL_DAY) == CancelDay.USED;
    }

    /** 1원보다 작은 금액을 올리는지. 선택하기 전에는 구매자에게 유리하게 올린다. */
    public boolean roundedUp() {
        return settings.get(ROUNDING) != Rounding.DOWN;
    }
}
