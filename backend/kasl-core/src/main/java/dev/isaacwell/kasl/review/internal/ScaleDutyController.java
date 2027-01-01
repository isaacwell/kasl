package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.review.ReviewViews.ScaleDutyRecord;
import dev.isaacwell.kasl.review.ReviewViews.ScaleDutyView;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)의 이행 기록 API. "운영 주체의 법적 성격" 화면이 쓰고 최고관리자 전용이다.
 */
@RestController
@SuperAdminOnly
public class ScaleDutyController {

    /** 이행 기록의 주소. */
    public static final String BASE = "/api/admin/legal-profile/scale-duties";

    private final ScaleDuties duties;

    /**
     * @param duties
     *            규모에 따른 의무
     */
    public ScaleDutyController(ScaleDuties duties) {
        this.duties = duties;
    }

    /** 이 운영 주체가 대상인 의무와 마지막 답. 대상이 아닌 의무는 없다. */
    @GetMapping(BASE)
    List<ScaleDutyView> scaleDuties() {
        return duties.list();
    }

    /** 의무 하나의 답을 적는다. 대상이 아닌 의무면 409. */
    @PostMapping(BASE)
    ResponseEntity<ScaleDutyRecord> saveScaleDuty(@CurrentAdmin AdminPrincipal admin,
            @RequestBody ScaleDutyRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(duties.save(admin, body));
    }
}
