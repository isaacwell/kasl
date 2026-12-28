package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberDecisionRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberDetail;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberForceWithdrawRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberInviteRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberInviteView;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberMailLimitResetRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberReasonRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberStats;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSummary;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSuspendRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsCancelRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepDisableRequest;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.validation.Valid;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원 관리 API ({@code /api/admin/members}). 메뉴는 {@code members}("개인정보 처리" 메뉴)라 조회와 열람이 감사 로그에 자동으로 남는다.
 *
 * <p>
 * 이메일을 가린 목록과 집계는 재인증 없이 보고, 이메일 원문이 든 상세와 모든 변경은 재인증이 필요하다. 내려받기는 없다.
 */
@RestController
public class MemberAdminController {

    /** 회원 관리 API의 주소. */
    public static final String BASE = "/api/admin/members";

    private final MemberAdminService service;

    /**
     * @param service
     *            회원 관리 서비스
     */
    public MemberAdminController(MemberAdminService service) {
        this.service = service;
    }

    /**
     * 회원 목록(최근 가입 순). 이메일은 가려서 나온다.
     */
    @GetMapping(BASE)
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.VIEW)
    PageResponse<MemberSummary> list(@RequestParam(required = false) @Nullable MemberStatus status,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return service.list(status, q, page);
    }

    /**
     * 회원 수 집계.
     */
    @GetMapping(BASE + "/stats")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.VIEW)
    @NotPersonalData("상태별 회원 수만 낸다")
    MemberStats stats() {
        return service.stats();
    }

    /**
     * 회원 상세. 이메일 원문이 들어 있다.
     */
    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.VIEW)
    @RequiresReauth
    MemberDetail get(@PathVariable long id) {
        return service.get(id);
    }

    /**
     * 가입 승인.
     */
    @PostMapping(BASE + "/{id}/approve")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberDetail approve(@PathVariable long id, @Valid @RequestBody MemberDecisionRequest body) {
        return service.approve(id, body.version());
    }

    /**
     * 가입 거절. 신청 정보를 바로 파기한다.
     */
    @PostMapping(BASE + "/{id}/reject")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    ResponseEntity<Void> reject(@PathVariable long id, @Valid @RequestBody MemberDecisionRequest body) {
        service.reject(id, body.version(), body.reason());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 한 주소의 메일 발송 한도(한 시간 5통·하루 30통, 2단계 로그인 코드는 따로 한 시간 10통·하루 50통)를 초기화한다. 회원이 아닌 가입 시도의 주소도 된다. 응답은 그 주소가 회원의 것인지와
     * 관계없이 204다.
     */
    @PostMapping(BASE + "/mail-limits/reset")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    ResponseEntity<Void> resetMailLimit(@Valid @RequestBody MemberMailLimitResetRequest body) {
        service.resetMailLimit(body.email(), body.reason()
                .strip());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 정지. 알릴 사유를 회원의 이메일로 보낸다.
     */
    @PostMapping(BASE + "/{id}/suspend")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberDetail suspend(@PathVariable long id, @Valid @RequestBody MemberSuspendRequest body) {
        return service.suspend(id, body.version(), body.reason()
                .strip(),
                body.memberNotice()
                        .strip());
    }

    /**
     * 정지 해제.
     */
    @PostMapping(BASE + "/{id}/resume")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberDetail resume(@PathVariable long id, @Valid @RequestBody MemberDecisionRequest body) {
        return service.resume(id, body.version(), body.reason());
    }

    /**
     * 메일함도 패스키도 쓸 수 없는 회원의 2단계 로그인을 본인인지 확인한 뒤 끈다. 사용하지 않는 회원이면 409다. 켜는 주소는 없다(회원이 스스로 켠다).
     */
    @PostMapping(BASE + "/{id}/two-step/disable")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberDetail disableTwoStep(@PathVariable long id, @Valid @RequestBody MemberTwoStepDisableRequest body) {
        return service.disableTwoStep(id, body.version(), body.reason()
                .strip(),
                body.verification()
                        .strip());
    }

    /**
     * 바뀐 이용약관에 다시 동의한 것을 본인이나 법정대리인의 요청으로 취소하고 전에 동의한 버전으로 되돌린다. 취소한 것 뒤의 재동의도 함께 취소한다. 취소할 재동의가 없으면 409다.
     */
    @PostMapping(BASE + "/{id}/terms-agreement/cancel")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberDetail cancelTermsAgreement(@PathVariable long id, @Valid @RequestBody MemberTermsCancelRequest body) {
        return service.cancelTermsAgreement(id, body.version(), body.agreedVersion(), body.termsVersion(),
                body.requestedBy(),
                body.verification()
                        .strip());
    }

    /**
     * "만 14세 미만 확인됨"으로 표시한다. 계정을 바로 멈추고 회원에게 보호자 동의의 기한과 방법을 알린다.
     */
    @PostMapping(BASE + "/{id}/under-14")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberDetail markUnder14(@PathVariable long id, @Valid @RequestBody MemberReasonRequest body) {
        return service.markUnder14(id, body.version(), body.reason()
                .strip());
    }

    /**
     * "만 14세 미만 확인됨" 표시를 기한 안에 되돌린다.
     */
    @PostMapping(BASE + "/{id}/under-14/revert")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    MemberDetail revertUnder14(@PathVariable long id, @Valid @RequestBody MemberReasonRequest body) {
        return service.revertUnder14(id, body.version(), body.reason()
                .strip());
    }

    /**
     * 강제 탈퇴. 알릴 사유를 회원의 이메일로 보내고 계정과 딸린 정보를 바로 파기한다.
     */
    @DeleteMapping(BASE + "/{id}")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.DELETE)
    @RequiresReauth
    ResponseEntity<Void> forceWithdraw(@PathVariable long id, @Valid @RequestBody MemberForceWithdrawRequest body) {
        String earlyReason = body.earlyReason();
        service.forceWithdraw(id, body.reason()
                .strip(), body.contentChoice(),
                body.memberNotice()
                        .strip(),
                earlyReason == null || earlyReason.isBlank() ? null : earlyReason.strip());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 기한이 남은 초대.
     */
    @GetMapping(BASE + "/invites")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.VIEW)
    List<MemberInviteView> invites() {
        return service.invites();
    }

    /**
     * 초대 메일을 보낸다(가입 방식 {@code invite}).
     */
    @PostMapping(BASE + "/invites")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    ResponseEntity<Void> invite(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody MemberInviteRequest body) {
        service.invite(body.email(), body.locale(), admin.id());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 초대를 취소한다.
     */
    @DeleteMapping(BASE + "/invites/{id}")
    @RequiresPermission(menu = MemberFeature.MENU, action = PermissionAction.UPDATE)
    @RequiresReauth
    ResponseEntity<Void> cancelInvite(@PathVariable long id) {
        service.cancelInvite(id);
        return ResponseEntity.noContent()
                .build();
    }
}
