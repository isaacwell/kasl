package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.retention.RetentionSchedule;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Period;
import org.jspecify.annotations.Nullable;

/** 기한 삭제 선언의 지금 보관 기간. 삭제하는 작업과 처리방침이 같은 계산을 사용한다. */
public final class RetentionPeriods {

    private RetentionPeriods() {
    }

    /**
     * 지금 적용하는 기간. 설정으로 정하는 선언이면 설정의 지금 값이다.
     *
     * @param settings
     *            설정 저장소. 설정으로 정한 선언이 없으면 {@code null}이어도 된다
     */
    public static Period current(RetentionSchedule schedule, @Nullable Settings settings) {
        Period period = schedule.keep()
                .period();
        if (period != null) {
            return period;
        }
        SettingKey<Long> key = schedule.keep()
                .days();
        if (key == null || settings == null) {
            throw new IllegalStateException("기한 삭제 선언 " + schedule.name() + "의 보관 기간을 읽을 설정 저장소가 없습니다");
        }
        long days = settings.get(key);
        if (days < 1) {
            // 최솟값 검사를 통과한 뒤에도 설정 파일의 기본값이 잘못될 수 있다: 모든 행이 삭제되지 않게 한다
            throw new IllegalStateException("설정 " + key.name() + "의 보관 일수가 1보다 작습니다: " + days);
        }
        return Period.ofDays(Math.toIntExact(days));
    }
}
