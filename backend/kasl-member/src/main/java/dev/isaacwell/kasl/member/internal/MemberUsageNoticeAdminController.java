package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeAdminState;
import dev.isaacwell.kasl.member.internal.MemberUsageNotices.MemberUsageNoticeProxyRequest;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.validation.Valid;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 상세의 "개인정보 이용·제공 내역 통지" ({@code /api/admin/members/{id}/usage-notice}). 전화·서면·메일 답장·방문으로 받은 거부(시행령 제15조의3 ② 1호)를
 * 관리자가 대신 적는다. 회원 상세와 같이 회원 관리 권한과 재인증이 필요하다(보기는 {@code VIEW}, 적기는 {@code UPDATE}). 이행 점검이 없는 구성이면 404다.
 */
@RestController
public class MemberUsageNoticeAdminController {

    /** 주소. */
    public static final String PATH = MemberAdminController.BASE + "/{id}/usage-notice";

    private final Supplier<@Nullable MemberUsageNotices> notices;

    /**
     * @param notices
     *            이용·제공 내역 통지. 없는 구성이면 {@code null}을 준다
     */
    public MemberUsageNoticeAdminController(Supplier<@Nullable MemberUsageNotices> notices) {
        this.notices = notices;
    }

    private MemberUsageNotices notices() {
        MemberUsageNotices found = notices.get();
        if (found == null) {
            throw new NotFoundException();
        }
        return found;
    }

    /** 사이트가 통지 대상인지와 그 회원의 거부 상태. */
    @GetMapping(PATH)
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.VIEW)
    @RequiresReauth
    MemberUsageNoticeAdminState get(@PathVariable long id) {
        return notices().adminState(id);
    }

    /** 정보주체가 밝힌 거부(또는 다시 받겠다는 뜻)를 받은 방법·날과 함께 적는다. 대상이 아니면 409, 칸이 비었으면 400. */
    @PostMapping(PATH)
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberUsageNoticeAdminState choose(@PathVariable long id, @Valid @RequestBody MemberUsageNoticeProxyRequest body) {
        return notices().chooseByAdmin(id, body);
    }
}
