package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.review.WorkHoursViews.ExemptionView;
import dev.isaacwell.kasl.review.WorkHoursViews.WorkHoursPage;
import dev.isaacwell.kasl.review.WorkHoursViews.WorkHoursVersion;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 근무 시간 외 판정의 기관 근무 시간과 계정별 제외 API.
 *
 * <p>
 * 최고관리자만 쓴다. 보기는 휴일 목록처럼 재인증이 없고, 바꾸는 것(새 기준, 앞으로 적용될 기준 지우기, 계정 빼기와 다시 판정하기)은 휴일을 더하는 것과 같이 재인증이 필요하다: 근무 시간 외 판정이 달라져
 * 이상 징후를 숨길 수 있기 때문이다.
 */
@RestController
public class WorkHoursController {

    /** 기관 근무 시간. */
    public static final String WORK_HOURS = "/api/admin/reviews/work-hours";

    /** 판정에서 뺀 계정. */
    public static final String EXEMPTIONS = WORK_HOURS + "/exemptions";

    private final WorkHours workHours;

    /**
     * @param workHours
     *            기관 근무 시간과 계정별 제외
     */
    public WorkHoursController(WorkHours workHours) {
        this.workHours = workHours;
    }

    /**
     * 지금 기준, 기준 이력, 판정에서 뺀 계정과 뺄 수 있는 계정.
     */
    @GetMapping(WORK_HOURS)
    @SuperAdminOnly
    WorkHoursPage page() {
        return workHours.page();
    }

    /**
     * 새 기준을 적용 시작일과 함께 더한다(기관 전체 끄기도 여기서, 사유와 함께).
     */
    @PostMapping(WORK_HOURS)
    @SuperAdminOnly
    @RequiresReauth
    ResponseEntity<WorkHoursVersion> change(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody WorkHoursRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workHours.change(admin, body));
    }

    /**
     * 아직 적용되지 않은 기준을 지운다. 이미 적용된 기준은 409다(지난 기록의 판정이 바뀌지 않게).
     */
    @DeleteMapping(WORK_HOURS + "/{id}")
    @SuperAdminOnly
    @RequiresReauth
    ResponseEntity<Void> remove(@PathVariable long id) {
        workHours.remove(id);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 관리자 계정 하나를 지금부터 판정에서 뺀다(사유 필수).
     */
    @PostMapping(EXEMPTIONS)
    @SuperAdminOnly
    @RequiresReauth
    ResponseEntity<ExemptionView> exempt(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody WorkHoursExemptionRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workHours.exempt(admin, body));
    }

    /**
     * 판정에서 뺀 계정을 지금부터 다시 판정하게 한다.
     */
    @PostMapping(EXEMPTIONS + "/{id}/end")
    @SuperAdminOnly
    @RequiresReauth
    ExemptionView endExemption(@CurrentAdmin AdminPrincipal admin, @PathVariable long id) {
        return workHours.endExemption(admin, id);
    }
}
