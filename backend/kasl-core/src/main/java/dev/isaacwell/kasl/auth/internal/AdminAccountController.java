package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.PersonalDataMenu;
import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccountDraft;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminLink;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 계정 관리 API ({@code /api/admin/accounts/**}).
 *
 * <p>
 * 최고관리자 전용이고 재인증이 필요하다. 모든 변경은 사유가 필수다(없으면 400). 수정 요청에는 화면이 읽은 {@code version}을 함께 보내고, 그 사이에 다른 사람이 고쳤으면 409다.
 *
 * <p>
 * 초대 링크와 재설정 링크는 응답에 싣지 않고 <b>그 계정의 이메일로 보낸다</b>. 발송은 응답 뒤에 일어나므로 결과는 계정의 {@code linkMailStatus}로 본다({@code SENDING} →
 * {@code SENT}나 {@code FAILED}). 실패하면 링크의 토큰이 버려지므로 [다시 보내기]로 새 링크를 보낸다.
 */
@RestController
@SuperAdminOnly
@RequiresReauth
public class AdminAccountController {

    private static final String BASE = "/api/admin/accounts";

    /** 계정 관리 화면의 열람 기록에 쓰는 대상 종류. 메뉴가 아니라 최고관리자 기능이다. */
    public static final String PERSONAL_DATA_SCREEN = "accounts";

    private final AdminAccounts accounts;

    private final AdminSelfService selfService;

    private final AdminMails mails;

    private final ClientIpResolver clientIpResolver;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param accounts
     *            계정 관리
     * @param selfService
     *            이메일 확인 메일의 값
     * @param mails
     *            링크 메일
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param transactionManager
     *            버전 확인과 변경을 묶는 데 쓴다
     * @param clock
     *            현재 시각의 출처
     */
    public AdminAccountController(AdminAccounts accounts, AdminSelfService selfService, AdminMails mails,
            ClientIpResolver clientIpResolver, PlatformTransactionManager transactionManager, Clock clock) {
        this.accounts = accounts;
        this.selfService = selfService;
        this.mails = mails;
        this.clientIpResolver = clientIpResolver;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 계정 목록(아이디 순). {@code q}가 있으면 아이디, 표시 이름, 이메일에서 찾는다. 관리자의 이름·이메일도 개인정보라 열람 기록이 남는다(대상 종류 {@code accounts}).
     */
    @GetMapping(BASE)
    @PersonalDataMenu(value = PERSONAL_DATA_SCREEN, superAdminScreen = true)
    PageResponse<AdminAccount> list(@RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return accounts.search(q, page);
    }

    /**
     * 사용 중인 최고관리자 계정의 수. 1이면 계정 관리 화면이 한 명을 더 두라고 권한다: 하나뿐인 최고관리자가 패스키와 복구 코드를 모두 잃으면 재설정 링크를 줄 사람이 없어 운영자에게 요청해야 한다.
     * 이름 등은 담지 않아 열람 기록을 남기지 않는다.
     */
    @GetMapping(BASE + "/super-admins/active-count")
    CountResponse activeSuperAdminCount() {
        return new CountResponse(Math.toIntExact(accounts.activeSuperAdmins()
                .stream()
                .filter(account -> account.status() == AdminAccountStatus.ACTIVE)
                .count()));
    }

    /**
     * 계정 하나. 열람 기록이 남는다.
     */
    @GetMapping(BASE + "/{id}")
    @PersonalDataMenu(value = PERSONAL_DATA_SCREEN, superAdminScreen = true)
    AdminAccount get(@PathVariable long id) {
        return accounts.get(id);
    }

    /**
     * 계정을 만들고 48시간짜리 초대 링크를 그 이메일로 보낸다.
     */
    @PostMapping(BASE)
    ResponseEntity<AdminAccount> create(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody CreateRequest body, HttpServletRequest request) {
        AdminAccounts.requireEmail(body.email());
        AdminLink link = accounts.invite(new AdminAccountDraft(body.username(), body.displayName(), body.email(),
                body.roleId(), body.expiresOn()), body.reason());
        sendLink(link, admin, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(accounts.get(link.adminUserId()));
    }

    /**
     * 표시 이름, 이메일, 사용 기간을 고친다. 이메일을 바꾸면 확인 상태가 풀리고 앞서 보낸 링크가 취소되며 새 주소로 확인 메일을 보낸다(확인된 옛 주소에도 알린다). 초대를 기다리는 계정에는 확인 메일
     * 대신 초대 링크를 새 주소로 다시 보낸다: 그 링크로 설정을 마치면 주소도 확인된다.
     */
    @PatchMapping(BASE + "/{id}")
    AdminAccount update(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody UpdateRequest body, HttpServletRequest request) {
        AdminAccount before = accounts.get(id);
        AdminAccount after = versioned(id, body.version(), () -> accounts.update(id, body.displayName(), body.email(),
                body.expiresOn(), body.reason()));
        String newEmail = after.email();
        if (newEmail != null && !newEmail.equals(before.email())) {
            String ip = clientIpResolver.resolve(request)
                    .ip();
            transaction.executeWithoutResult(status -> mails.emailChanged(after.username(), before.email(),
                    before.emailVerified(), newEmail, clock.instant(), ip));
            if (accounts.canReissueInvite(id)) {
                sendLink(accounts.reissueInvite(id, body.reason()), admin, request);
                return accounts.get(id);
            }
            EmailVerification verification = selfService.issueVerificationForCurrentEmail(id);
            mails.sendEmailVerification(verification, ip, clock.instant());
        }
        return after;
    }

    /**
     * 역할을 바꾼다. 그 계정의 세션이 모두 끝난다. 자기 역할은 바꿀 수 없고(403) 마지막 최고관리자는 바꿀 수 없다(409).
     */
    @PutMapping(BASE + "/{id}/role")
    AdminAccount changeRole(@PathVariable long id,
            @Valid @RequestBody AccountRoleRequest body) {
        return versioned(id, body.version(), () -> accounts.changeRole(id, body.roleId(), body.reason()));
    }

    /**
     * 사용 기간의 마지막 날을 바꾼다. {@code expiresOn}이 없으면 기간 제한을 없앤다.
     */
    @PutMapping(BASE + "/{id}/expiry")
    AdminAccount changeExpiry(@PathVariable long id,
            @Valid @RequestBody ExpiryRequest body) {
        return versioned(id, body.version(), () -> {
            AdminAccount current = accounts.get(id);
            return accounts.update(id, current.displayName(), current.email(), body.expiresOn(), body.reason());
        });
    }

    /**
     * 계정을 중지한다. 세션이 모두 끝나고 발급한 링크가 취소된다. 자기 자신(403)과 마지막 최고관리자(409)는 중지할 수 없다.
     */
    @PostMapping(BASE + "/{id}/suspend")
    AdminAccount suspend(@PathVariable long id,
            @Valid @RequestBody ReasonRequest body) {
        return versioned(id, body.version(), () -> accounts.suspend(id, body.reason()));
    }

    /**
     * 중지한 계정을 다시 쓰게 한다.
     */
    @PostMapping(BASE + "/{id}/resume")
    AdminAccount resume(@PathVariable long id,
            @Valid @RequestBody ReasonRequest body) {
        return versioned(id, body.version(), () -> accounts.resume(id, body.reason()));
    }

    /**
     * 초대 링크를 다시 발급해 보낸다. 이전 링크는 취소된다. 이미 설정을 마친 계정이면 409다(재설정 링크를 쓴다).
     */
    @PostMapping(BASE + "/{id}/invite/resend")
    AdminAccount resendInvite(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ReasonRequest body, HttpServletRequest request) {
        requireEmailOf(id);
        sendLink(accounts.reissueInvite(id, body.reason()), admin, request);
        return accounts.get(id);
    }

    /**
     * 재설정 링크를 발급해 그 계정의 이메일로 보낸다. <b>발급하는 즉시</b> 그 계정의 패스키, 복구 코드, 세션이 무효가 된다. 이메일이 없는 계정(409)은 서버 명령
     * {@code issue-reset-link}로 발급한다.
     */
    @PostMapping(BASE + "/{id}/reset-link")
    AdminAccount issueResetLink(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ReasonRequest body, HttpServletRequest request) {
        requireEmailOf(id);
        sendLink(accounts.issueResetLink(id, body.reason()), admin, request);
        return accounts.get(id);
    }

    /**
     * 그 계정에 발급한, 아직 쓰지 않은 링크를 모두 취소한다.
     */
    @PostMapping(BASE + "/{id}/links/revoke")
    CountResponse revokeLinks(@PathVariable long id,
            @Valid @RequestBody ReasonRequest body) {
        return new CountResponse(accounts.revokeLinks(id, body.reason()));
    }

    /**
     * 그 계정의 세션을 모두 끝낸다.
     */
    @PostMapping(BASE + "/{id}/sessions/terminate")
    CountResponse terminateSessions(@PathVariable long id,
            @Valid @RequestBody ReasonRequest body) {
        return new CountResponse(accounts.terminateSessions(id, body.reason()));
    }

    /** 버전 확인과 변경을 한 트랜잭션으로 묶는다. 버전을 보내지 않았으면 확인하지 않는다. */
    private AdminAccount versioned(long id, @Nullable Long version, Supplier<AdminAccount> change) {
        return Objects.requireNonNull(transaction.execute(status -> {
            if (version != null) {
                accounts.requireVersion(id, version);
            }
            return change.get();
        }));
    }

    private void requireEmailOf(long id) {
        if (accounts.get(id)
                .email() == null) {
            throw new ConflictException("kasl.auth.error.no-email");
        }
    }

    private void sendLink(AdminLink link, AdminPrincipal admin, HttpServletRequest request) {
        mails.sendSetupLink(link, admin.displayName(), clientIpResolver.resolve(request)
                .ip(), clock.instant());
    }

    /**
     * 계정 생성 요청.
     *
     * @param username
     *            아이디. 소문자, 숫자, {@code . _ -}로 3~32자
     * @param displayName
     *            표시 이름
     * @param email
     *            초대와 보안 알림을 받을 주소
     * @param roleId
     *            줄 역할
     * @param expiresOn
     *            사용 기간의 마지막 날(임시 콘텐츠 담당자용). 없으면 기간 제한이 없다
     * @param reason
     *            권한을 주는 사유
     */
    public record CreateRequest(@NotBlank @Size(max = 32) String username, @NotBlank @Size(max = 50) String displayName,
            @NotBlank @Size(max = 254) String email, @NotNull Long roleId, @Nullable LocalDate expiresOn,
            @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 계정 수정 요청.
     *
     * @param displayName
     *            표시 이름
     * @param email
     *            이메일. 비우면 주소를 지운다
     * @param expiresOn
     *            사용 기간의 마지막 날. 없으면 기간 제한이 없다
     * @param version
     *            화면이 읽은 버전
     * @param reason
     *            사유
     */
    public record UpdateRequest(@NotBlank @Size(max = 50) String displayName, @Size(max = 254) @Nullable String email,
            @Nullable LocalDate expiresOn, @NotNull Long version, @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 역할 변경 요청.
     *
     * @param roleId
     *            바꿀 역할
     * @param version
     *            화면이 읽은 버전
     * @param reason
     *            사유
     */
    public record AccountRoleRequest(@NotNull Long roleId, @NotNull Long version,
            @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 사용 기간 변경 요청.
     *
     * @param expiresOn
     *            사용 기간의 마지막 날. 없으면 기간 제한을 없앤다
     * @param version
     *            화면이 읽은 버전
     * @param reason
     *            사유
     */
    public record ExpiryRequest(@Nullable LocalDate expiresOn, @NotNull Long version,
            @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 사유만 받는 요청(중지, 재개, 링크 발급·취소, 세션 종료).
     *
     * @param reason
     *            사유
     * @param version
     *            화면이 읽은 버전. 중지와 재개에는 꼭 보낸다. 그 밖에는 쓰지 않는다
     */
    public record ReasonRequest(@NotBlank @Size(max = 500) String reason, @Nullable Long version) {
    }

    /**
     * 처리한 수.
     *
     * @param count
     *            취소한 링크나 끝낸 세션의 수
     */
    public record CountResponse(int count) {
    }
}
