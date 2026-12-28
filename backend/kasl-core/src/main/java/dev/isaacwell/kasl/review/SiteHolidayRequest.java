package dev.isaacwell.kasl.review;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 근무 시간 외 판정에 더할 휴일.
 *
 * @param date
 *            날짜(한국 시간)
 * @param kind
 *            종류: 기관 휴무일, 임시공휴일, 선거일 가운데 하나
 * @param name
 *            이름(예: 창립기념일, 임시공휴일)
 */
@ModuleApi
public record SiteHolidayRequest(@NotNull LocalDate date, @NotNull HolidayKind kind,
        @NotBlank @Size(max = 100) String name) {
}
