package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.review.ReviewViews.AccessReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AccessReviewSummary;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewCurrent;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewSchedule;
import dev.isaacwell.kasl.review.ReviewViews.DormantAccountList;
import dev.isaacwell.kasl.review.ReviewViews.DormantKeepRecord;
import dev.isaacwell.kasl.review.ReviewViews.PlanFollowUp;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewDetail;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewForm;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.ReviewRetentionView;
import dev.isaacwell.kasl.review.internal.ReviewExports.ReviewExportFile;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 정기 점검 API. 모두 최고관리자 전용이다(점검하는 사람과 점검받는 사람의 분리).
 *
 * <p>
 * 재인증: 계정의 권한을 바꾸거나 유지하기로 정하는 권한 점검·장기 미사용 계정·점검 날짜와 내려받기는 재인증이 필요하다(계정 관리 API와 같은 수준). 접속기록 점검과 이행 점검은 감사 로그 조회처럼 재인증
 * 없이 부른다. 이행 점검 화면은 확인할 문장 옆에 정지하지 않은 계정의 표시 이름, 역할, 마지막 로그인과 만든 시각을 읽기만 하게 보인다: 아이디·연락처는 주지 않고, 최고관리자가 재인증 없이 보는 감사
 * 로그에 이미 있는 정도의 정보다. 접속기록 점검 화면의 [이 IP 차단]은 IP 접근 제어 API({@code POST /api/admin/access-rules}, 재인증 필요)를 부른다.
 */
@RestController
@SuperAdminOnly
public class ReviewController {

    private static final String BASE = "/api/admin/reviews";

    /** 접속기록 점검의 주소. */
    public static final String ACCESS = BASE + "/access";

    /** 정기 권한 점검의 주소. */
    public static final String ACCOUNTS = BASE + "/accounts";

    /** 장기 미사용 계정의 주소. */
    public static final String DORMANT = BASE + "/dormant-accounts";

    /** 내부 관리계획 이행 점검의 주소. */
    public static final String PLAN = BASE + "/plan";

    /** 점검 기록 보관 기간의 주소. */
    public static final String RETENTION = BASE + "/retention";

    /** 점검 기록 내려받기의 주소. */
    public static final String EXPORT = BASE + "/export";

    private final AccessReviews accessReviews;

    private final AccountReviews accountReviews;

    private final DormantAccounts dormantAccounts;

    private final PlanReviews planReviews;

    private final ReviewExports exports;

    private final ReviewRecords records;

    /**
     * @param accessReviews
     *            접속기록 점검
     * @param accountReviews
     *            정기 권한 점검
     * @param dormantAccounts
     *            장기 미사용 계정
     * @param planReviews
     *            내부 관리계획 이행 점검
     * @param exports
     *            점검 기록 내보내기
     * @param records
     *            점검 기록의 보관
     */
    public ReviewController(AccessReviews accessReviews, AccountReviews accountReviews,
            DormantAccounts dormantAccounts, PlanReviews planReviews, ReviewExports exports, ReviewRecords records) {
        this.accessReviews = accessReviews;
        this.accountReviews = accountReviews;
        this.dormantAccounts = dormantAccounts;
        this.planReviews = planReviews;
        this.exports = exports;
        this.records = records;
    }

    // ---- 보관 기간 ----

    /**
     * 점검 기록의 보관 기간: 고른 값, 정기 권한 점검에 적용하는 값, 이유, 감사 로그를 따르는 고정 기간, 설정 파일의 마지막 변경. 값은 설정 파일에만 있어 바꾸는 API는 없다. 정기 점검 탭과 점검
     * 화면의 "보관" 문구가 쓴다.
     */
    @GetMapping(RETENTION)
    ReviewRetentionView retention() {
        return records.retentionView();
    }

    // ---- 접속기록 점검 ----

    /**
     * 접속기록 점검 화면의 자료: 이상 징후, IP별 로그인 현황, 막힌 접속, 내려받기 현황. 기간을 주지 않으면 아직 점검하지 않은 끝난 달들이다({@link AccessReviews#summary}).
     * 조회한 사실이 감사 로그에 남는다.
     *
     * @param from
     *            기간의 시작(포함)
     * @param to
     *            기간의 끝(제외)
     */
    @GetMapping(ACCESS + "/summary")
    AccessReviewSummary accessSummary(@RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to) {
        return accessReviews.summary(from, to);
    }

    /**
     * 접속기록 점검 기록(최근 것부터).
     */
    @GetMapping(ACCESS)
    PageResponse<AccessReviewRecord> accessReviews(PageRequestParams page) {
        return accessReviews.list(page);
    }

    /**
     * 접속기록 점검을 저장한다. 이상 징후 건수는 서버가 다시 계산한다. 한 달에 여러 번 저장해도 된다.
     */
    @PostMapping(ACCESS)
    ResponseEntity<AccessReviewRecord> saveAccessReview(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody AccessReviewRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accessReviews.save(admin, body));
    }

    // ---- 정기 권한 점검 ----

    /**
     * 권한 점검 화면의 자료: 중지되지 않은 모든 계정과 점검이 필요한지.
     */
    @GetMapping(ACCOUNTS + "/current")
    @RequiresReauth
    AccountReviewCurrent accountReviewCurrent() {
        return accountReviews.current();
    }

    /**
     * 권한 점검 기록(최근 것부터, 계정별 결정 포함).
     */
    @GetMapping(ACCOUNTS)
    @RequiresReauth
    PageResponse<AccountReviewRecord> accountReviews(PageRequestParams page) {
        return accountReviews.list(page);
    }

    /**
     * 권한 점검을 저장하고 결정(역할 변경, 중지)을 적용한다. 모든 계정에 결정과 사유가 있어야 한다. 자기 자신을 중지하거나 자기 역할을 바꾸면 403, 마지막 최고관리자면 409이고 그때는 아무것도
     * 저장되지 않는다.
     */
    @PostMapping(ACCOUNTS)
    @RequiresReauth
    ResponseEntity<AccountReviewRecord> saveAccountReview(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody AccountReviewRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accountReviews.save(admin, body));
    }

    /**
     * 권한 점검의 날짜 설정.
     */
    @GetMapping(ACCOUNTS + "/schedule")
    AccountReviewSchedule accountReviewSchedule() {
        return accountReviews.schedule();
    }

    /**
     * 권한 점검 날짜를 바꾼다. 변경은 감사 로그에 남는다. 빈 목록이면 yaml의 기본값으로 돌아간다.
     */
    @PutMapping(ACCOUNTS + "/schedule")
    @RequiresReauth
    AccountReviewSchedule changeAccountReviewSchedule(@Valid @RequestBody AccountReviewScheduleRequest body) {
        return accountReviews.changeSchedule(body);
    }

    // ---- 장기 미사용 계정 ----

    /**
     * 장기 미사용 계정과 설정을 마치지 않은 계정. 유지 사유로 숨긴 계정은 없다. 중지는 계정 API({@code POST /api/admin/accounts/{id}/suspend})로 한다.
     */
    @GetMapping(DORMANT)
    @RequiresReauth
    DormantAccountList dormantAccounts() {
        return dormantAccounts.list();
    }

    /**
     * 계정을 유지하기로 하고 사유를 남긴다. 안내 기간이 다시 지날 때까지 안내에 나오지 않는다. 지금 안내 대상이 아니면 409다.
     */
    @PostMapping(DORMANT + "/{id}/keep")
    @RequiresReauth
    ResponseEntity<DormantKeepRecord> keepDormantAccount(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody DormantKeepRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dormantAccounts.keep(admin, id, body));
    }

    // ---- 내부 관리계획 이행 점검 ----

    /**
     * 이행 점검 기록(점검일이 최근인 것부터).
     */
    @GetMapping(PLAN)
    PageResponse<PlanReviewRecord> planReviews(PageRequestParams page) {
        return planReviews.list(page);
    }

    /**
     * 이행 점검 기록 한 건의 항목과 바로 앞 점검의 답.
     */
    @GetMapping(PLAN + "/{id:\\d+}")
    PlanReviewDetail planReview(@PathVariable long id) {
        return planReviews.detail(id);
    }

    /**
     * 이행 점검 화면이 무엇을 물을지: 체크리스트의 항목과 지난 답.
     */
    @GetMapping(PLAN + "/form")
    PlanReviewForm planReviewForm() {
        return planReviews.form();
    }

    /**
     * 이행 점검을 저장한다. 18개 항목의 답이 꼭 있다(없으면 400). 항목 목록의 버전이 다르면 409.
     */
    @PostMapping(PLAN)
    ResponseEntity<PlanReviewRecord> savePlanReview(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody PlanReviewRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(planReviews.save(admin, body));
    }

    /**
     * 가장 최근 이행 점검의 미흡 항목에 조치 기록(조치 완료, 기한 변경, 완료 취소)을 덧붙인다. 그 항목의 새 조치 상태를 돌려준다. 칸이 틀리면 400, 없는 항목이면 404, 미흡 항목이 아니거나 더
     * 최근 점검이 있거나 상태와 맞지 않는 종류면 409.
     */
    @PostMapping(PLAN + "/items/{itemId:\\d+}/actions")
    ResponseEntity<PlanFollowUp> recordPlanAction(@CurrentAdmin AdminPrincipal admin, @PathVariable long itemId,
            @RequestBody PlanActionRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(planReviews.recordAction(admin, itemId, body));
    }

    // ---- 점검 기록 내보내기 ----

    /**
     * 점검 기록을 종류별 CSV(UTF-8 BOM)를 묶은 zip으로 내려받는다. 내려받은 사실이 사유와 함께 감사 로그에 남는다.
     *
     * @param from
     *            기간의 첫날(한국 시간, {@code YYYY-MM-DD}). 없으면 끝날의 12개월 전
     * @param to
     *            기간의 끝날. 없으면 오늘
     * @param kinds
     *            내보낼 종류. 여러 번 적는다. 없으면 전부
     * @param reason
     *            내려받는 사유(500자 이하). 없으면 400
     */
    @GetMapping(EXPORT)
    @RequiresReauth
    ResponseEntity<ByteArrayResource> export(@RequestParam(required = false) @Nullable LocalDate from,
            @RequestParam(required = false) @Nullable LocalDate to,
            @RequestParam(required = false) @Nullable List<ReviewExportKind> kinds,
            @RequestParam(required = false) @Nullable String reason) {
        ReviewExportFile file = exports.export(from, to, kinds, reason);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .cacheControl(CacheControl.noStore()
                        .cachePrivate())
                .header("Content-Disposition", ContentDisposition.attachment()
                        .filename(file.getFilename())
                        .build()
                        .toString())
                .body(file);
    }
}
