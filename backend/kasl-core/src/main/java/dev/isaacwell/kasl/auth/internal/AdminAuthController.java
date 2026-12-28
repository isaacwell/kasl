package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Clock;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 관리자 로그인, 재인증, 로그아웃, 활동 신호, 현재 사용자.
 *
 * <p>
 * 로그인 시작과 완료는 로그인 없이 부르는 API라 경로 규칙의 예외 목록에 있고(CSRF 검사와 IP 횟수 제한을 받는다), 나머지는 {@code @AuthenticatedOnly}다.
 */
@RestController
public class AdminAuthController {

    /** 로그인 옵션을 받는 주소. */
    public static final String LOGIN_OPTIONS_PATH = "/api/admin/auth/login/options";

    /** 로그인 응답을 보내는 주소. */
    public static final String LOGIN_VERIFY_PATH = "/api/admin/auth/login/verify";

    private final PasskeyCeremonies ceremonies;

    private final AdminLoginSessions loginSessions;

    private final CurrentAdmins currentAdmins;

    private final AdminSessionViews views;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * @param ceremonies
     *            패스키 절차
     * @param loginSessions
     *            로그인 세션 처리
     * @param currentAdmins
     *            로그인한 관리자를 푸는 곳
     * @param views
     *            응답을 만드는 곳
     * @param auditLog
     *            감사 로그
     * @param clock
     *            현재 시각의 출처
     */
    public AdminAuthController(PasskeyCeremonies ceremonies, AdminLoginSessions loginSessions,
            CurrentAdmins currentAdmins, AdminSessionViews views, AuditLog auditLog, Clock clock) {
        this.ceremonies = ceremonies;
        this.loginSessions = loginSessions;
        this.currentAdmins = currentAdmins;
        this.views = views;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /**
     * 로그인 시작. 사용자 이름을 받지 않는다. 응답의 {@code publicKey}를 {@code navigator.credentials.get()}에 넘긴다.
     */
    @PostMapping(LOGIN_OPTIONS_PATH)
    ResponseEntity<PasskeyOptions> loginOptions(HttpServletRequest request) {
        return noStore(new PasskeyOptions(ceremonies.loginOptions(request)));
    }

    /**
     * 로그인 완료. 성공하면 세션 ID와 CSRF 토큰이 바뀌고(새 쿠키가 이 응답에 실린다) 현재 사용자를 돌려준다. 실패하면 사유와 관계없이 같은 401이다. 보낸 패스키가 등록되어 있지 않을 때만
     * {@code unknownCredential: true}가 붙는다 ({@link AuthExceptions.LoginFailedException}).
     */
    @PostMapping(LOGIN_VERIFY_PATH)
    ResponseEntity<AdminSessionViews.Me> loginVerify(@Valid @RequestBody CredentialRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        PasskeyCeremonies.Verified verified = ceremonies.login(body.credential(), request);
        AdminAuthentication authentication = loginSessions.establish(verified, request, response);
        AdminPrincipal admin = currentAdmins.resolve(authentication, request)
                .orElseThrow(ceremonies::loginFailed);
        return noStore(views.me(admin, request));
    }

    /**
     * 재인증 시작. 로그인한 계정의 패스키만 허용한다.
     */
    @PostMapping("/api/admin/auth/reauth/options")
    @AuthenticatedOnly
    ResponseEntity<PasskeyOptions> reauthOptions(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request) {
        return noStore(new PasskeyOptions(ceremonies.reauthOptions(admin.id(), request)));
    }

    /**
     * 재인증 완료. 성공하면 5분 동안 {@code @RequiresReauth} API를 부를 수 있다. 실패하면 403 {@code reauth-failed}다.
     */
    @PostMapping("/api/admin/auth/reauth/verify")
    @AuthenticatedOnly
    ResponseEntity<AdminSessionViews.SessionView> reauthVerify(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody CredentialRequest body, HttpServletRequest request) {
        ceremonies.reauth(admin.id(), body.credential(), request);
        HttpSession session = request.getSession();
        AdminSessionState.reauthenticated(session, clock.instant());
        return noStore(views.session(request));
    }

    /**
     * 로그아웃.
     */
    @PostMapping("/api/admin/auth/logout")
    @AuthenticatedOnly
    ResponseEntity<Void> logout(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request,
            HttpServletResponse response) {
        auditLog.recordInNewTransaction(AuditEntry.builder(AuthAuditAction.LOGOUT)
                .target(AuthSupport.TARGET_ADMIN, admin.id(), admin.username())
                .build());
        loginSessions.end(request, response);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * 활동 신호. 사용자의 입력이 있었을 때 프론트가 최대 1분에 한 번 보낸다. 마지막 활동 시각은 세션 활동 필터가 갱신하고, 여기서는 갱신된 시각 값을 돌려준다.
     */
    @PostMapping(SessionActivityFilter.KEEPALIVE_PATH)
    @AuthenticatedOnly
    ResponseEntity<AdminSessionViews.SessionView> keepalive(HttpServletRequest request) {
        return noStore(views.session(request));
    }

    /**
     * 현재 사용자와 권한, 그릴 메뉴, 세션의 시각 값.
     */
    @GetMapping("/api/admin/auth/me")
    @AuthenticatedOnly
    ResponseEntity<AdminSessionViews.Me> me(@CurrentAdmin AdminPrincipal admin, HttpServletRequest request) {
        return noStore(views.me(admin, request));
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(body);
    }

    /**
     * 패스키 옵션 응답.
     *
     * @param publicKey
     *            WebAuthn 옵션의 JSON 모양. {@code PublicKeyCredential.parseRequestOptionsFromJSON()}이나
     *            {@code parseCreationOptionsFromJSON()}에 그대로 넘긴다
     */
    public record PasskeyOptions(Map<String, Object> publicKey) {
    }

    /**
     * 패스키 응답을 담은 요청.
     *
     * @param credential
     *            브라우저의 {@code PublicKeyCredential.toJSON()} 결과
     */
    public record CredentialRequest(@NotNull JsonNode credential) {
    }
}
