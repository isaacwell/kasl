package dev.isaacwell.kasl.commerce.internal.record;

import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepDuty;
import dev.isaacwell.kasl.review.LaunchStepStatus;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** 사이트 공개 준비: 환급 기한의 "영업일"에서 토요일의 처리. 선택하기 전에는 운영 환경에서 주문을 받지 않는다. */
public final class SaturdayLaunchStep {

    private static final String CODE = "sales-business-days";

    /** 사업자 정보 다음 순서. */
    private static final int ORDER = 455;

    private SaturdayLaunchStep() {
    }

    /**
     * 할 일을 만든다.
     *
     * @param days
     *            운영 주체의 선택
     */
    public static LaunchStep of(Supplier<@Nullable SalesBusinessDays> days) {
        return new LaunchStep(CODE, ORDER, LaunchStepDuty.REQUIRED, "kasl.launch.step." + CODE,
                "kasl.launch.basis.ecomm-18-2", "site-settings", List.of(), () -> {
                    SalesBusinessDays choice = days.get();
                    return choice != null && choice.saturday()
                            .isPresent() ? LaunchStepStatus.done() : LaunchStepStatus.open();
                });
    }
}
