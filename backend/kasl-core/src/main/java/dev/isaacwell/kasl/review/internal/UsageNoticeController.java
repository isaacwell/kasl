package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeForm;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeRecord;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeTargetAnswer;
import dev.isaacwell.kasl.review.UsageNoticeRequest;
import dev.isaacwell.kasl.review.UsageNoticeTargetRequest;
import dev.isaacwell.kasl.review.UsageNotices;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 개인정보 이용·제공 내역 통지(개인정보 보호법 제20조의2)의 관리 API. 최고관리자 전용이다. 회원 메일처럼 이 사이트가 직접 보내는 경로의 API는 그 모듈이 이 주소 아래에 둔다.
 */
@RestController
@SuperAdminOnly
public class UsageNoticeController {

    /** 통지 기록의 주소. */
    public static final String BASE = "/api/admin/usage-notices";

    private final UsageNotices notices;

    /**
     * @param notices
     *            이용·제공 내역 통지
     */
    public UsageNoticeController(UsageNotices notices) {
        this.notices = notices;
    }

    /** 화면의 자료: 올해와 앞선 답, 이 사이트가 개인정보를 보관하는 사람의 수, 보내는 경로. */
    @GetMapping(BASE + "/form")
    UsageNoticeForm usageNoticeForm() {
        return notices.form();
    }

    /** 올해 알릴 의무가 있는지의 답을 적는다. 화면이 물은 해가 지금의 해와 다르면 409. */
    @PostMapping(BASE + "/target")
    ResponseEntity<UsageNoticeTargetAnswer> saveUsageNoticeTarget(@CurrentAdmin AdminPrincipal admin,
            @RequestBody UsageNoticeTargetRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(notices.saveTarget(admin, body));
    }

    /** 통지 기록(통지일이 최근인 것부터). */
    @GetMapping(BASE)
    PageResponse<UsageNoticeRecord> usageNotices(PageRequestParams page) {
        return notices.list(page);
    }

    /** 이 사이트 밖에서 한 통지를 적는다. 통지 경로(회원 메일)로 보낸 것은 그 경로가 적는다. */
    @PostMapping(BASE)
    ResponseEntity<UsageNoticeRecord> saveUsageNotice(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody UsageNoticeRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(notices.save(admin, body));
    }
}
