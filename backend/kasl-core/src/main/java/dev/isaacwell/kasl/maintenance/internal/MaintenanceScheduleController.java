package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 시스템 점검 예정 안내의 관리 API. 최고관리자 전용이다: 모든 공개 페이지에 보이는 안내라 사이트 설정 화면과 같은 권한에 둔다. 안내만 바꾸고 서버의 점검 모드는 건드리지 않아 재인증은 두지 않는다(옛
 * 주소 리다이렉트와 같다). 적기·고치기·지우기는 감사 로그에 남는다.
 */
@RestController
@SuperAdminOnly
public class MaintenanceScheduleController {

    /** 점검 일정 API의 주소. */
    public static final String BASE = "/api/admin/maintenance-schedule";

    private final MaintenanceSchedules schedules;

    /**
     * @param schedules
     *            점검 일정
     */
    public MaintenanceScheduleController(MaintenanceSchedules schedules) {
        this.schedules = schedules;
    }

    /** 적은 일정(없으면 {@code schedule}이 {@code null})과 안내를 보이기 시작하는 시간. */
    @GetMapping(BASE)
    MaintenanceScheduleState maintenanceSchedule() {
        return new MaintenanceScheduleState(schedules.current()
                .orElse(null),
                schedules.leadTime()
                        .toMinutes());
    }

    /** 일정을 적거나 고친다. 고칠 때는 읽었을 때의 버전({@code version})을 함께 보낸다. */
    @PutMapping(BASE)
    MaintenanceSchedule saveMaintenanceSchedule(@Valid @RequestBody MaintenanceScheduleRequest body) {
        Map<String, @Nullable String> reasons = body.reasons();
        return schedules.save(new MaintenanceSchedules.Draft(body.startsAt(), body.endsAt(), reasons == null
                ? Map.of()
                : reasons), body.version());
    }

    /** 일정을 지운다. 안내가 바로 사라진다. */
    @DeleteMapping(BASE)
    ResponseEntity<Void> deleteMaintenanceSchedule() {
        schedules.delete();
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 점검 일정 화면의 상태.
     *
     * @param schedule
     *            적은 일정. 없으면 {@code null}
     * @param leadTimeMinutes
     *            시작 전 몇 분부터 안내를 보이는지({@code kasl.maintenance.notice-lead-time})
     */
    public record MaintenanceScheduleState(@Nullable MaintenanceSchedule schedule, long leadTimeMinutes) {
    }

    /**
     * 일정을 적는 요청.
     *
     * @param startsAt
     *            시작 예정 시각
     * @param endsAt
     *            끝 예정 시각
     * @param reasons
     *            방문자에게 보일 짧은 내용(한 줄, 100자 이하): 켠 언어(BCP 47) → 글. 적지 않은 언어의 화면에는 일시만 보인다
     * @param version
     *            고칠 때 읽었을 때의 버전. 새로 적을 때는 {@code null}
     */
    public record MaintenanceScheduleRequest(@NotNull Instant startsAt, @NotNull Instant endsAt,
            @Nullable @Size(max = 50) Map<String, @Nullable String> reasons, @Nullable Long version) {
    }
}
