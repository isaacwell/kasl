package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RateLimitExceededException;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequiresReauth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 내 계정의 패스키와 세션 관리 ({@code /api/admin/me/**}).
 *
 * <p>
 * 로그인한 누구나 자기 것만 다룬다({@code @AuthenticatedOnly}). 패스키 목록과 남은 복구 코드 수의 조회를 뺀 모든 요청은 재인증이 필요하다({@code @RequiresReauth}).
 */
@RestController
public class AdminMeController {

    /** 계정 하나가 1시간에 보낼 수 있는 확인 이메일의 수. 요청한 주소로 메일이 나가므로 반복 발송을 막는다. */
    static final RateLimitPolicy EMAIL_REQUEST_POLICY = RateLimitPolicy.of("admin-email-request", 5,
            Duration.ofHours(1));

    private final AdminPasskeys passkeys;

    private final PasskeyCeremonies ceremonies;

    private final AdminSessions sessions;

    private final AdminLoginSessions loginSessions;

    private final TransactionTemplate transaction;

    private final AdminSelfService selfService;

    private final AdminRecoveryCodes recoveryCodes;

    private final AdminMails mails;

    private final ClientIpResolver clientIpResolver;

    private final RateLimiter rateLimiter;

    private final Clock clock;

    /**
     * @param passkeys
     *            패스키 관리
     * @param ceremonies
     *            패스키 절차
     * @param sessions
     *            세션 종료 도구
     * @param loginSessions
     *            로그인 세션 처리
     * @param transactionManager
     *            세션 종료를 묶는 데 쓴다
     * @param selfService
     *            기기 추가 링크, 이메일 변경, 로그인 기록
     * @param recoveryCodes
     *            복구 코드
     * @param mails
     *            이메일 확인 메일
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param rateLimiter
     *            확인 이메일의 횟수 제한
     * @param clock
     *            현재 시각의 출처
     */
    public AdminMeController(AdminPasskeys passkeys, PasskeyCeremonies ceremonies, AdminSessions sessions,
            AdminLoginSessions loginSessions, PlatformTransactionManager transactionManager,
            AdminSelfService selfService, AdminRecoveryCodes recoveryCodes, AdminMails mails,
            ClientIpResolver clientIpResolver, RateLimiter rateLimiter, Clock clock) {
        this.rateLimiter = rateLimiter;
        this.selfService = selfService;
        this.recoveryCodes = recoveryCodes;
        this.mails = mails;
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
        this.passkeys = passkeys;
        this.ceremonies = ceremonies;
        this.sessions = sessions;
        this.loginSessions = loginSessions;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * 내 패스키 목록.
     */
    @GetMapping("/api/admin/me/passkeys")
    @AuthenticatedOnly
    List<AdminPasskey> list(@CurrentAdmin AdminPrincipal admin) {
        return passkeys.list(admin.id(), admin.credentialId());
    }

    /**
     * 지금 쓰는 기기에 패스키를 하나 더 만들기 위한 등록 옵션.
     */
    @PostMapping("/api/admin/me/passkeys/options")
    @AuthenticatedOnly
    @RequiresReauth
    AdminAuthController.PasskeyOptions addOptions(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request) {
        return new AdminAuthController.PasskeyOptions(ceremonies.addOptions(admin.id(), request));
    }

    /**
     * 패스키를 하나 더 등록한다.
     */
    @PostMapping("/api/admin/me/passkeys/register")
    @AuthenticatedOnly
    @RequiresReauth
    AdminPasskey addRegister(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody AddRequest body,
            HttpServletRequest request) {
        long created = ceremonies.addRegister(admin.id(), body.name(), body.credential(), request);
        return passkeys.list(admin.id(), admin.credentialId())
                .stream()
                .filter(passkey -> passkey.id() == created)
                .findFirst()
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 패스키의 이름을 바꾼다.
     */
    @PatchMapping("/api/admin/me/passkeys/{id}")
    @AuthenticatedOnly
    @RequiresReauth
    AdminPasskey rename(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody RenameRequest body) {
        return passkeys.rename(admin.id(), id, body.name());
    }

    /**
     * 패스키를 지운다. 그 패스키로 로그인한 세션이 끝난다. 지금 세션을 만든 패스키였다면 이 세션도 끝난다. 마지막 패스키는 지울 수 없다(409).
     */
    @DeleteMapping("/api/admin/me/passkeys/{id}")
    @AuthenticatedOnly
    @RequiresReauth
    ResponseEntity<Void> delete(@CurrentAdmin AdminPrincipal admin, @PathVariable long id, HttpServletRequest request,
            HttpServletResponse response) {
        passkeys.delete(admin.id(), id);
        endIfCurrent(admin, id, request, response);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 패스키를 일시 중지한다. 그 패스키로 로그인한 세션이 끝난다.
     */
    @PostMapping("/api/admin/me/passkeys/{id}/suspend")
    @AuthenticatedOnly
    @RequiresReauth
    AdminPasskey suspend(@CurrentAdmin AdminPrincipal admin, @PathVariable long id, HttpServletRequest request,
            HttpServletResponse response) {
        AdminPasskey suspended = passkeys.suspend(admin.id(), id);
        endIfCurrent(admin, id, request, response);
        return suspended;
    }

    /**
     * 패스키의 일시 중지를 푼다.
     */
    @PostMapping("/api/admin/me/passkeys/{id}/resume")
    @AuthenticatedOnly
    @RequiresReauth
    AdminPasskey resume(@CurrentAdmin AdminPrincipal admin, @PathVariable long id) {
        return passkeys.resume(admin.id(), id);
    }

    /**
     * 전체 로그아웃: 지금 세션만 남기고 내 다른 세션을 모두 끝낸다.
     */
    @PostMapping("/api/admin/me/sessions/terminate-others")
    @AuthenticatedOnly
    @RequiresReauth
    TerminatedResponse terminateOtherSessions(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request) {
        String currentSessionId = request.getSession()
                .getId();
        Integer ended = transaction.execute(status -> sessions.terminateOthers(admin.id(), currentSessionId));
        return new TerminatedResponse(ended == null ? 0 : ended);
    }

    /**
     * 다른 기기를 추가할 10분짜리 일회용 링크를 발급한다. 화면은 이 주소를 QR 코드로 보여 주고, 새 기기가 그 주소에서 패스키를 등록한다. 다시 부르면 앞의 링크는 취소된다.
     */
    @PostMapping("/api/admin/me/device-link")
    @AuthenticatedOnly
    @RequiresReauth
    ResponseEntity<AdminSelfService.DeviceLink> deviceLink(@CurrentAdmin AdminPrincipal admin) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(selfService.issueDeviceLink(admin.id()));
    }

    /**
     * 남은 복구 코드의 수. 3개 이하이면 화면이 재발급을 안내한다. 재인증 없이 볼 수 있다.
     */
    @GetMapping("/api/admin/me/recovery-codes")
    @AuthenticatedOnly
    RecoveryCodeStatus recoveryCodeStatus(@CurrentAdmin AdminPrincipal admin) {
        int remaining = recoveryCodes.remaining(admin.id());
        return new RecoveryCodeStatus(remaining, remaining <= AdminRecoveryCodes.LOW_THRESHOLD);
    }

    /**
     * 복구 코드를 다시 발급한다. 이전 코드는 모두 무효가 되고, 새 코드 10개가 이 응답에 한 번만 실린다.
     */
    @PostMapping("/api/admin/me/recovery-codes/regenerate")
    @AuthenticatedOnly
    @RequiresReauth
    ResponseEntity<RecoveryCodesResponse> regenerateRecoveryCodes(@CurrentAdmin AdminPrincipal admin) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RecoveryCodesResponse(recoveryCodes.regenerate(admin.id())));
    }

    /**
     * 이메일 변경을 요청한다. 새 주소로 확인 메일을 보내고, 그 링크를 눌러야 주소가 바뀐다(바뀌면 옛 주소에도 알린다). 지금 주소나 확인을 기다리는 주소를 그대로 보내면 확인 메일을 다시 보내고, 앞서
     * 보낸 링크는 쓸 수 없게 된다. 계정마다 1시간에 5번까지 보낸다(넘으면 429).
     */
    @PostMapping("/api/admin/me/email")
    @AuthenticatedOnly
    @RequiresReauth
    ResponseEntity<Void> changeEmail(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody EmailRequest body,
            HttpServletRequest request) {
        String email = AdminAccounts.requireEmail(body.email());
        RateLimitResult limit = rateLimiter.hit(EMAIL_REQUEST_POLICY, Long.toString(admin.id()));
        if (!limit.allowed()) {
            throw new RateLimitExceededException(limit);
        }
        EmailVerification verification = selfService.requestEmailChange(admin.id(), email);
        mails.sendEmailVerification(verification, clientIpResolver.resolve(request)
                .ip(), clock.instant());
        return ResponseEntity.accepted()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * 내 로그인 기록: 로그인 성공과 실패의 시각, IP, 실패 사유(최신 순).
     */
    @GetMapping("/api/admin/me/login-history")
    @AuthenticatedOnly
    @RequiresReauth
    PageResponse<AdminSelfService.LoginRecord> loginHistory(@CurrentAdmin AdminPrincipal admin,
            PageRequestParams page) {
        return selfService.loginHistory(admin.id(), page);
    }

    private void endIfCurrent(AdminPrincipal admin, long passkeyId, HttpServletRequest request,
            HttpServletResponse response) {
        Long current = admin.credentialId();
        if (current != null && current == passkeyId) {
            loginSessions.end(request, response);
        }
    }

    /**
     * 패스키 추가 요청.
     *
     * @param name
     *            패스키에 붙일 이름
     * @param credential
     *            브라우저의 {@code PublicKeyCredential.toJSON()} 결과
     */
    public record AddRequest(@NotBlank @Size(max = 50) String name, @NotNull JsonNode credential) {
    }

    /**
     * 이름 변경 요청.
     *
     * @param name
     *            새 이름
     */
    public record RenameRequest(@NotBlank @Size(max = 50) String name) {
    }

    /**
     * 이메일 변경 요청.
     *
     * @param email
     *            새 이메일 주소
     */
    public record EmailRequest(@NotBlank @Size(max = 254) String email) {
    }

    /**
     * 복구 코드의 상태.
     *
     * @param remaining
     *            아직 쓰지 않은 코드의 수
     * @param low
     *            재발급을 안내할 만큼 적은지(3개 이하)
     */
    public record RecoveryCodeStatus(int remaining, boolean low) {
    }

    /**
     * 새로 발급한 복구 코드.
     *
     * @param codes
     *            복구 코드 10개({@code XXXX-XXXX-XXXX}). 다시 볼 수 없다
     */
    public record RecoveryCodesResponse(List<String> codes) {

        /**
         * 복구 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "RecoveryCodesResponse[codes=****]";
        }
    }

    /**
     * 세션 종료 결과.
     *
     * @param terminated
     *            끝낸 세션 수
     */
    public record TerminatedResponse(int terminated) {
    }
}
