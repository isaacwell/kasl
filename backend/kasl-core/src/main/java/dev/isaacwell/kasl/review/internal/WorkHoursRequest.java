package dev.isaacwell.kasl.review.internal;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 근무 시간 외 판정의 새 근무 시간. 지금 기준을 고치지 않고 적용 시작일과 함께 이력에 더한다.
 *
 * @param effectiveOn
 *            적용 시작일(한국 시간). 오늘이면 저장한 때부터, 앞날이면 그날 0시부터다. 오늘 전은 안 된다
 * @param enabled
 *            근무 시간 외 판정을 하는지. 거짓이면 모든 계정의 판정을 끈다(24시간 운영하는 곳 등)
 * @param reason
 *            끄는 사유. 끌 때 꼭 있다(500자)
 * @param holidaysOff
 *            휴일 표의 날(공휴일·자체 휴무일 등)을 종일 근무 시간 외로 보는지
 * @param days
 *            근무하는 요일과 그날의 근무 시간. 없는 요일은 쉬는 요일이다
 */
public record WorkHoursRequest(@NotNull LocalDate effectiveOn, boolean enabled,
        @Nullable @Size(max = 500) String reason,
        boolean holidaysOff, @NotNull @Size(max = 7) List<@Valid @NotNull WorkDay> days) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public WorkHoursRequest {
        days = List.copyOf(days);
    }

    /**
     * 근무하는 요일 하나의 근무 시간(한국 시간, 하루에 시간대 하나).
     *
     * @param day
     *            요일
     * @param start
     *            시작({@code HH:mm})
     * @param end
     *            끝({@code HH:mm}, 이 시각부터 근무 시간 외. 자정까지면 {@code 24:00})
     */
    public record WorkDay(@NotNull DayOfWeek day, @NotNull String start, @NotNull String end) {
    }
}
