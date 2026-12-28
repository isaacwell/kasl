package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormSubmissionDetail;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormSubmissionSummary;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormSummary;
import dev.isaacwell.kasl.forms.PublicForm;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import jakarta.validation.Valid;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공개 폼의 관리자 API: 폼 목록, 제출 목록·상세, 처리 상태 변경, 답변, 목록에서 제목 가리기, 파기.
 *
 * <p>
 * 권한 선언이 {@code @AuthenticatedOnly}인 이유: 메뉴가 폼마다 하나({@code form-<이름>})라 주소의 폼 이름으로 정해지고, 애너테이션에는 고정된 메뉴만 적을 수 있다. 서비스가
 * 받은 관리자의 그 폼 권한(조회·수정·삭제)을 직접 보고 없으면 403으로 답한다.
 */
@RestController
public class FormAdminController {

    /** 폼 목록의 주소. */
    public static final String BASE = "/api/admin/forms";

    private static final String SUBMISSIONS = BASE + "/{key}/submissions";

    /** 폼마다 하나인 메뉴 키. 개인정보를 받는 폼이면 코어가 목록·상세 열람을 자동으로 기록한다. */
    private static final String MENU = PublicForm.MENU_PREFIX + "{key}";

    private final FormSubmissionService submissions;

    /**
     * @param submissions
     *            제출 서비스
     */
    public FormAdminController(FormSubmissionService submissions) {
        this.submissions = submissions;
    }

    /** 이 관리자가 조회 권한을 가진 폼과 상태별 제출 수. */
    @GetMapping(BASE)
    @AuthenticatedOnly
    List<FormSummary> forms(@CurrentAdmin AdminPrincipal admin) {
        return submissions.summaries(admin);
    }

    /** 제출 목록(최근 것부터). 열람이 감사 로그에 남는다. */
    @GetMapping(SUBMISSIONS)
    @AuthenticatedOnly
    @PersonalDataMenu(MENU)
    PageResponse<FormSubmissionSummary> list(@CurrentAdmin AdminPrincipal admin, @PathVariable String key,
            @RequestParam(required = false) @Nullable FormSubmissionStatus status, PageRequestParams page) {
        return submissions.list(admin, key, status, page);
    }

    /** 제출 상세. 열람이 감사 로그에 남는다. */
    @GetMapping(SUBMISSIONS + "/{id}")
    @AuthenticatedOnly
    @PersonalDataMenu(MENU)
    FormSubmissionDetail get(@CurrentAdmin AdminPrincipal admin, @PathVariable String key, @PathVariable long id) {
        return submissions.get(admin, key, id);
    }

    /** 처리 상태 변경(접수, 처리 중, 종료). */
    @PostMapping(SUBMISSIONS + "/{id}/status")
    @AuthenticatedOnly
    FormSubmissionDetail changeStatus(@CurrentAdmin AdminPrincipal admin, @PathVariable String key,
            @PathVariable long id, @Valid @RequestBody FormStatusRequest request) {
        return submissions.changeStatus(admin, key, id, request);
    }

    /** 답변을 쓰거나 고친다. 처음 쓰면 상태가 "답변 완료"가 되고 문의자에게 알린다. */
    @PutMapping(SUBMISSIONS + "/{id}/reply")
    @AuthenticatedOnly
    FormSubmissionDetail reply(@CurrentAdmin AdminPrincipal admin, @PathVariable String key, @PathVariable long id,
            @Valid @RequestBody FormReplyRequest request) {
        return submissions.reply(admin, key, id, request);
    }

    /** 접수 목록에서 제목을 가리거나 다시 보인다. 원문은 상세에 남는다. 처리 상태 변경과 같은 수정 권한이다. */
    @PutMapping(SUBMISSIONS + "/{id}/list-title-hidden")
    @AuthenticatedOnly
    FormSubmissionDetail hideListTitle(@CurrentAdmin AdminPrincipal admin, @PathVariable String key,
            @PathVariable long id, @RequestBody FormListTitleHiddenRequest request) {
        return submissions.hideListTitle(admin, key, id, request.hidden());
    }

    /**
     * 파기의 요청 본문. 본문이 없으면 까닭의 종류가 없는 것으로 보고 400으로 답한다.
     *
     * @param cause
     *            파기하는 까닭의 종류. 없으면 400이다
     * @param reason
     *            까닭의 글. 종류가 "기타"이거나 근거가 "기타"인 자동 삭제 보류가 걸린 제출을 파기할 때 꼭 보낸다(감사 로그에 남는다)
     */
    record FormPurgeRequest(@Nullable FormPurgeCause cause, @Nullable String reason) {
    }

    /**
     * 파기: 바로 지운다(되돌릴 수 없다). 계약 없이 끝난 상담과 정보주체의 삭제 요구에 쓴다. 근거가 "기타"인 자동 삭제 보류가 걸린 제출은 까닭의 글이 없으면 400이다. 근거가 영장·법원 명령이나
     * 법령상 보존 의무인 보류는 걸 때 사본을 떠 두므로 파기를 막지 않는다.
     */
    @DeleteMapping(SUBMISSIONS + "/{id}")
    @AuthenticatedOnly
    ResponseEntity<Void> purge(@CurrentAdmin AdminPrincipal admin, @PathVariable String key, @PathVariable long id,
            @RequestBody(required = false) @Nullable FormPurgeRequest request) {
        submissions.purge(admin, key, id, request == null ? null : request.cause(), request == null
                ? null
                : request.reason());
        return ResponseEntity.noContent()
                .build();
    }
}
