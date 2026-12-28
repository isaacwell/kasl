package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeMailRequest;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeMails;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticePreview;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeRequest;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeRecord;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.validation.Valid;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원에게 보내는 개인정보 이용·제공 내역 통지 API ({@code /api/admin/usage-notices/member-mail}). 최고관리자 전용이고 재인증이 필요하다(유출 통지 발송과 같은 권한).
 * 응답에는 회원의 개인정보가 없고 건수와 문안만 있다. 메일 발송이나 이행 점검이 없는 구성이면 경로가 없어 404다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class MemberUsageNoticeController {

    /** 주소. */
    public static final String PATH = "/api/admin/usage-notices/" + MemberUsageNotices.KEY;

    private final Supplier<@Nullable MemberUsageNotices> notices;

    /**
     * @param notices
     *            회원 메일 경로. 없는 구성이면 {@code null}을 준다
     */
    public MemberUsageNoticeController(Supplier<@Nullable MemberUsageNotices> notices) {
        this.notices = notices;
    }

    private MemberUsageNotices notices() {
        MemberUsageNotices found = notices.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 대상 수와 처리방침에서 미리 채운 문안(메일 주소는 내놓지 않는다). */
    @GetMapping(PATH)
    MemberUsageNoticePreview preview() {
        return notices().preview();
    }

    /** 화면의 문안으로 받는 회원이 보게 될 메일을 만든다. 저장하지도 보내지도 않는다. */
    @PostMapping(PATH + "/preview-mail")
    MemberUsageNoticeMails previewMails(@Valid @RequestBody MemberUsageNoticeMailRequest body) {
        return notices().previewMails(body);
    }

    /** 화면의 문안으로 만든 메일을 로그인한 관리자 자신에게 보낸다. */
    @PostMapping(PATH + "/test-send")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void testSend(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody MemberUsageNoticeMailRequest body) {
        notices().testSend(admin, body);
    }

    /**
     * 보낸다. 통지 기록 하나가 이행 점검의 통지 기록에 더해진다. 대상이 아니거나, 확인한 뒤에 통지가 이미 나갔거나, 메일의 내용이나 받는 회원의 수가 확인한 것과 다르면 409이고 아무에게도 보내지
     * 않는다. 문안이 비었으면 400.
     */
    @PostMapping(PATH)
    ResponseEntity<UsageNoticeRecord> send(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody MemberUsageNoticeRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(notices().send(admin, body));
    }
}
