package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingOverview;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingRecord;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingSchedule;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개인정보취급자 교육 화면의 API. 모두 최고관리자 전용이고 재인증은 받지 않는다: 교육 현황은 관리자마다의 표시 이름, 아이디(표시 이름이 같은 사람을 가린다), 역할의 이름과 교육한 날짜뿐이고 연락처나 접속
 * 정보가 없으며, 권한을 바꾸지 않는다.
 */
@RestController
@SuperAdminOnly
public class PrivacyTrainingController {

    /** 교육 일정과 교육 현황의 주소. */
    public static final String TRAINING = "/api/admin/reviews/training";

    private final PrivacyTrainings trainings;

    /**
     * @param trainings
     *            개인정보취급자 교육
     */
    public PrivacyTrainingController(PrivacyTrainings trainings) {
        this.trainings = trainings;
    }

    /**
     * 교육 일정, 법정 의무인지, 관리자마다의 마지막 교육일과 기한.
     */
    @GetMapping(TRAINING)
    PrivacyTrainingOverview privacyTrainingOverview() {
        return trainings.overview();
    }

    /**
     * 교육 일정을 바꾼다. 변경은 감사 로그에 남는다.
     */
    @PutMapping(TRAINING + "/schedule")
    PrivacyTrainingSchedule changePrivacyTrainingSchedule(@Valid @RequestBody PrivacyTrainingScheduleRequest body) {
        return trainings.changeSchedule(body);
    }

    /**
     * 교육 기록(교육한 날짜가 최근인 것부터).
     */
    @GetMapping(TRAINING + "/records")
    PageResponse<PrivacyTrainingRecord> privacyTrainings(PageRequestParams page) {
        return trainings.list(page);
    }

    /**
     * 교육 한 번을 적는다. 교육받은 사람이 아무도 없거나 날짜가 미래면 400.
     */
    @PostMapping(TRAINING + "/records")
    ResponseEntity<PrivacyTrainingRecord> savePrivacyTraining(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody PrivacyTrainingRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(trainings.save(admin, body));
    }
}
