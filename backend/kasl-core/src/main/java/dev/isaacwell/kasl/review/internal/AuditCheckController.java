package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.review.AuditCheckViews.AuditCheckEntry;
import dev.isaacwell.kasl.review.AuditCheckViews.AuditCheckHistory;
import dev.isaacwell.kasl.review.AuditCheckViews.ExplanationRequestView;
import dev.isaacwell.kasl.review.AuditCheckViews.HolidayList;
import dev.isaacwell.kasl.review.AuditCheckViews.HolidayView;
import dev.isaacwell.kasl.review.SiteHolidayRequest;
import dev.isaacwell.kasl.review.WorkCalendar;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 감사 기록의 확인 결과·사유 확인(소명)과 근무 시간 외 판정의 휴무일 API.
 *
 * <p>
 * 확인 결과와 소명 요청은 감사 로그를 보는 사람(최고관리자)만 적는다. 감사 로그 조회와 접속기록 점검처럼 재인증은 없다. 소명은 요청받은 관리자 본인이 적는다(역할과 메뉴에 관계없이 로그인한 관리자). 휴일을
 * 더하거나 지우는 것은 점검 날짜를 바꾸는 것과 같이 재인증이 필요하다: 근무 시간 외 판정이 달라지기 때문이다. 오늘 전의 휴일은 더한 그날에만 지울 수 있다.
 */
@RestController
public class AuditCheckController {

    /** 감사 기록 하나의 확인 이력. */
    public static final String CHECKS = "/api/admin/audit-logs/{id}/checks";

    /** 감사 기록 하나의 당사자에게 사유 확인(소명)을 요청하는 주소. */
    public static final String EXPLANATION_REQUESTS = "/api/admin/audit-logs/{id}/explanation-requests";

    /** 로그인한 관리자가 받은 소명 요청. */
    public static final String EXPLANATIONS = "/api/admin/audit-explanations";

    /** 근무 시간 외 판정의 휴일. */
    public static final String HOLIDAYS = "/api/admin/reviews/holidays";

    private final AuditChecks checks;

    private final WorkCalendar calendar;

    /**
     * @param checks
     *            확인 결과와 소명
     * @param calendar
     *            근무 시간 외 판정의 달력
     */
    public AuditCheckController(AuditChecks checks, WorkCalendar calendar) {
        this.checks = checks;
        this.calendar = calendar;
    }

    /**
     * 감사 기록 하나의 확인 이력(확인 결과, 소명 요청, 소명)과 소명을 요청할 수 있는지. 조회한 사실이 감사 로그에 남는다.
     */
    @GetMapping(CHECKS)
    @SuperAdminOnly
    AuditCheckHistory history(@CurrentAdmin AdminPrincipal admin, @PathVariable long id) {
        return checks.history(admin, id);
    }

    /**
     * 확인 결과를 적는다. 판단이 바뀌면 다시 불러 덧붙인다(고치거나 지우는 API는 없다).
     */
    @PostMapping(CHECKS)
    @SuperAdminOnly
    ResponseEntity<AuditCheckEntry> record(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody AuditCheckRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(checks.record(admin, id, body));
    }

    /**
     * 그 기록을 한 관리자에게 사유 확인(소명)을 요청한다. 그 관리자의 대시보드 "할 일"에 소명 입력이 뜬다.
     */
    @PostMapping(EXPLANATION_REQUESTS)
    @SuperAdminOnly
    ResponseEntity<AuditCheckEntry> requestExplanation(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody AuditNoteRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(checks.requestExplanation(admin, id, body));
    }

    /**
     * 로그인한 관리자가 받은 소명 요청(답하지 않은 것 먼저).
     */
    @GetMapping(EXPLANATIONS)
    @AuthenticatedOnly
    List<ExplanationRequestView> explanations(@CurrentAdmin AdminPrincipal admin) {
        return checks.requestsFor(admin);
    }

    /**
     * 받은 요청에 소명을 적는다. 요청 하나에 한 번만 적는다.
     */
    @PostMapping(EXPLANATIONS + "/{requestId}")
    @AuthenticatedOnly
    ResponseEntity<AuditCheckEntry> explain(@CurrentAdmin AdminPrincipal admin, @PathVariable long requestId,
            @Valid @RequestBody AuditNoteRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(checks.explain(admin, requestId, body));
    }

    /**
     * 근무 시간 외 판정의 휴일: KASL이 규칙으로 넣은 공휴일과 최고관리자가 더한 날, 해마다의 공휴일 확인.
     */
    @GetMapping(HOLIDAYS)
    @SuperAdminOnly
    HolidayList holidays() {
        return calendar.holidays();
    }

    /**
     * 휴일(기관 휴무일, 임시공휴일, 선거일)을 더한다.
     */
    @PostMapping(HOLIDAYS)
    @SuperAdminOnly
    @RequiresReauth
    ResponseEntity<HolidayView> addHoliday(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody SiteHolidayRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(calendar.add(admin, body));
    }

    /**
     * 최고관리자가 더한 휴일을 지운다. KASL이 넣은 공휴일은 409다. 오늘 전의 날도 409다(지난 기록의 판정이 바뀌지 않게). 다만 잘못 적은 날을 바로잡을 수 있게 더한 그날에는 지울 수 있다.
     */
    @DeleteMapping(HOLIDAYS + "/{id}")
    @SuperAdminOnly
    @RequiresReauth
    ResponseEntity<Void> removeHoliday(@PathVariable long id) {
        calendar.remove(id);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 그 해의 공휴일(선거일·임시공휴일)을 확인했다고 적는다. 판정을 바꾸지 않으므로 재인증은 없다.
     */
    @PostMapping(HOLIDAYS + "/checks")
    @SuperAdminOnly
    HolidayList confirmHolidayYear(@CurrentAdmin AdminPrincipal admin, @RequestBody HolidayCheckRequest body) {
        return calendar.confirmYear(admin, body.year());
    }
}
