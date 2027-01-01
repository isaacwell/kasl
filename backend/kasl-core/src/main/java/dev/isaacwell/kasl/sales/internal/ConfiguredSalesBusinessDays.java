package dev.isaacwell.kasl.sales.internal;

import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import dev.isaacwell.kasl.settings.SettingAccess;
import dev.isaacwell.kasl.settings.SettingGroup;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.SettingTypes;
import dev.isaacwell.kasl.settings.Settings;
import java.time.LocalDate;
import java.util.Optional;

/** 사이트 설정에 저장한 토요일의 선택으로 영업일을 계산한다. */
public final class ConfiguredSalesBusinessDays implements SalesBusinessDays {

    /** 토요일을 영업일로 계산하는지. 법령이 정하지 않아 기본값은 "아직 선택하지 않음"이고, 선택한 이유를 감사 로그에 남긴다. */
    public static final SettingKey<SaturdayChoice> SATURDAY = SettingKey
            .builder("kasl.sales.business-days-saturday", SettingTypes.enumOf(SaturdayChoice.class),
                    SaturdayChoice.UNDECIDED)
            .group(SettingGroup.BASIC)
            .access(SettingAccess.superAdmin())
            .requiresReason()
            .build();

    private final Settings settings;

    private final BusinessDays businessDays;

    /**
     * @param settings
     *            설정 저장소
     * @param businessDays
     *            공휴일을 반영한 영업일 계산
     */
    public ConfiguredSalesBusinessDays(Settings settings, BusinessDays businessDays) {
        this.settings = settings;
        this.businessDays = businessDays;
    }

    @Override
    public Optional<BusinessDays.Saturday> saturday() {
        return switch (settings.get(SATURDAY)) {
            case UNDECIDED -> Optional.empty();
            case BUSINESS_DAY -> Optional.of(BusinessDays.Saturday.BUSINESS_DAY);
            case DAY_OFF -> Optional.of(BusinessDays.Saturday.DAY_OFF);
        };
    }

    @Override
    public Optional<LocalDate> add(LocalDate start, int days) {
        return saturday().map(saturday -> businessDays.add(start, days, saturday));
    }
}
