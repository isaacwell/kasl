package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.forms.FormReplies;
import dev.isaacwell.kasl.forms.internal.FormSubmissionViews.FormReceipt;
import dev.isaacwell.kasl.forms.FormViews.InquiryView;
import dev.isaacwell.kasl.forms.FormViews.PublicFormView;
import dev.isaacwell.kasl.forms.PublicForm;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 공개 폼의 방문자용 API: 폼 정의 조회와 제출, 비회원이 답변을 보는 링크와 그 링크 다시 받기.
 *
 * <p>
 * 제출은 {@code /api/public}의 "GET만" 규칙의 예외다. 코어가 예외 목록에 등록해 CSRF 검사와 방문자 IP별 횟수 제한을 건다.
 */
@RestController
public class FormPublicController {

    /** 폼 정의의 주소. */
    public static final String FORM = PublicForm.PUBLIC_API_PREFIX + "{key}";

    /** 제출의 주소. */
    public static final String SUBMISSIONS = FORM + "/submissions";

    /** 비회원이 링크의 토큰으로 자기 문의를 여는 주소. 토큰을 본문으로 받으려고 POST다. */
    public static final String REPLY_VIEW = "/api/public/form-replies/view";

    /** 답변을 보는 링크를 다시 받는 주소. */
    public static final String REPLY_LINKS = "/api/public/form-replies/links";

    private final FormSubmissionService submissions;

    private final FormReplies replies;

    /**
     * @param submissions
     *            제출 서비스
     * @param replies
     *            답변 서비스
     */
    public FormPublicController(FormSubmissionService submissions, FormReplies replies) {
        this.submissions = submissions;
        this.replies = replies;
    }

    /** 폼의 정의(항목, 목적, 보유 기간, 동의 안내). 화면의 폼 부품이 이 값으로 동의 체크박스와 안내 문구를 넣는다. */
    @GetMapping(FORM)
    PublicFormView describe(@PathVariable String key, Locale locale) {
        return submissions.describe(key, locale);
    }

    /** 제출. 값이 정의에 맞지 않거나 필요한 동의가 없으면 400이다. */
    @PostMapping(SUBMISSIONS)
    ResponseEntity<FormReceipt> submit(@PathVariable String key, @Valid @RequestBody FormSubmissionRequest request,
            Locale locale, HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(submissions.submit(key, request, locale, replies.submitter(key, httpRequest)));
    }

    /** 링크로 자기 문의(질문과 답변)를 연다. 쓸 수 없는 링크면 404다. */
    @PostMapping(REPLY_VIEW)
    InquiryView viewReply(@Valid @RequestBody FormReplyLinkRequest request, Locale locale) {
        return replies.viewByLink(request.token(), locale);
    }

    /** 링크를 다시 받는다. 그 주소로 낸 문의가 있든 없든 204다. */
    @PostMapping(REPLY_LINKS)
    ResponseEntity<Void> resendLinks(@Valid @RequestBody FormReplyResendRequest request, Locale locale) {
        replies.resendLinks(request.email(), locale);
        return ResponseEntity.noContent()
                .build();
    }
}
