package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminTokenKind;
import dev.isaacwell.kasl.auth.internal.AdminSetupController.AccountView;
import dev.isaacwell.kasl.auth.internal.AdminSetupController.SetupOptionsResponse;
import dev.isaacwell.kasl.auth.internal.AdminSetupController.TokenRequest;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 복구 코드로 하는 복구와 이메일 확인의 API.
 *
 * <p>
 * 모두 로그인 없이 부르는 API라 경로 규칙의 예외 목록에 있고 CSRF 검사와 IP 횟수 제한을 받는다. 복구 요청은 그와 별개로 아이디 + IP 단위의 실패 횟수 제한을 받는다.
 *
 * <ul>
 * <li>{@code request}: 아이디 + 복구 코드 → 204("메일을 확인하세요"). 계정이 없거나 코드가 틀려도 같은 204다. 메일 장애 상태이면 503
 * {@code recovery-mail-unavailable}, 너무 많이 틀렸으면 429다.
 * <li>{@code confirm}: 메일의 링크에 든 토큰 → 15분짜리 제한 세션. 쓸 수 없는 링크는 404다.
 * <li>{@code extend}: 제한 세션의 끝나는 시각을 지금부터 15분으로 늘린다(10번까지, 시작부터 165분까지). 제한 세션이 없거나 끝났으면 401
 * {@code recovery-session-expired}, 더 늘릴 수 없으면 409 {@code recovery-extension-limit}이다.
 * <li>{@code options}, {@code register}: 제한 세션에서 새 패스키 등록. 제한 세션이 없거나 끝났으면 401 {@code recovery-session-expired}다. 등록하면
 * 기존 패스키·세션·복구 코드가 모두 무효가 되고 응답(200)에 새 복구 코드가 실린다.
 * </ul>
 */
@RestController
public class AdminRecoveryController {

    /** 복구를 요청하는 주소. */
    public static final String REQUEST_PATH = "/api/admin/auth/recovery/request";

    /** 확인 링크의 토큰을 보내는 주소. */
    public static final String CONFIRM_PATH = "/api/admin/auth/recovery/confirm";

    /** 제한 세션을 연장하는 주소. */
    public static final String EXTEND_PATH = "/api/admin/auth/recovery/extend";

    /** 제한 세션의 등록 옵션을 받는 주소. */
    public static final String OPTIONS_PATH = "/api/admin/auth/recovery/options";

    /** 제한 세션의 등록 응답을 보내는 주소. */
    public static final String REGISTER_PATH = "/api/admin/auth/recovery/register";

    /** 이메일 확인 링크의 토큰을 보내는 주소. */
    public static final String EMAIL_VERIFY_PATH = "/api/admin/auth/email/verify";

    private final AdminRecovery recovery;

    private final AdminSelfService selfService;

    private final ClientIpResolver clientIpResolver;

    private final AdminLoginSessions loginSessions;

    private final Clock clock;

    /**
     * @param recovery
     *            복구 절차
     * @param selfService
     *            이메일 확인
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param loginSessions
     *            복구를 마친 브라우저의 세션을 끝내는 데 쓴다
     * @param clock
     *            남은 초를 재는 데 쓴다
     */
    public AdminRecoveryController(AdminRecovery recovery, AdminSelfService selfService,
            ClientIpResolver clientIpResolver, AdminLoginSessions loginSessions, Clock clock) {
        this.loginSessions = loginSessions;
        this.clock = clock;
        this.recovery = recovery;
        this.selfService = selfService;
        this.clientIpResolver = clientIpResolver;
    }

    /**
     * 복구를 요청한다. 204이면 화면은 "등록된 이메일을 확인하세요"를 보여 준다. 실제로 메일을 보냈는지는 응답으로 알 수 없다.
     */
    @PostMapping(REQUEST_PATH)
    ResponseEntity<Void> request(@Valid @RequestBody RecoveryRequest body, HttpServletRequest request) {
        recovery.request(body.username(), body.code(), clientIpResolver.resolve(request));
        return noContent();
    }

    /**
     * 확인 링크를 열었다. 복구 코드가 사용 처리되고 이 브라우저에 제한 세션이 시작된다.
     */
    @PostMapping(CONFIRM_PATH)
    ResponseEntity<RecoverySessionResponse> confirm(@Valid @RequestBody TokenRequest body,
            HttpServletRequest request) {
        AdminRecovery.RecoverySession session = recovery.confirm(body.token(), request,
                clientIpResolver.resolve(request));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RecoverySessionResponse(new AccountView(session.username(), session.displayName()),
                        session.expiresAt(), expiresInSeconds(session.expiresAt()), session.extensionsLeft()));
    }

    /**
     * 제한 세션을 연장한다 (KWCAG 6.2.1). 끝나는 시각이 지금부터 15분이 된다. 감사 로그를 남긴다.
     */
    @PostMapping(EXTEND_PATH)
    ResponseEntity<RecoveryExtension> extend(HttpServletRequest request) {
        AdminRecovery.Extension extension = recovery.extend(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RecoveryExtension(extension.expiresAt(), expiresInSeconds(extension.expiresAt()),
                        extension.extensionsLeft()));
    }

    private long expiresInSeconds(Instant expiresAt) {
        return Math.max(0, Duration.between(clock.instant(), expiresAt)
                .toSeconds());
    }

    /**
     * 제한 세션의 패스키 등록 옵션.
     */
    @PostMapping(OPTIONS_PATH)
    ResponseEntity<SetupOptionsResponse> options(HttpServletRequest request) {
        PasskeyCeremonies.SetupOptions options = recovery.options(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new SetupOptionsResponse(new AccountView(options.username(), options.displayName()),
                        AdminTokenKind.RECOVERY_CONFIRM, false, options.publicKey()));
    }

    /**
     * 제한 세션에서 새 패스키를 등록해 복구를 마친다. 그 계정의 기존 패스키와 세션, 복구 코드는 모두 무효가 되고 새 복구 코드가 이 응답에 한 번만 실린다. 제한 세션은 여기서 끝난다. 로그인은 되지
     * 않는다(새 패스키로 로그인한다).
     */
    @PostMapping(REGISTER_PATH)
    ResponseEntity<RecoveryRegisterResponse> register(@Valid @RequestBody RecoveryRegisterRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        List<String> codes = recovery.register(body.name(), body.credential(), request,
                clientIpResolver.resolve(request));
        // 이 브라우저의 세션을 통째로 버린다(세션 무효, 인증 정보와 CSRF 쿠키 지움). 같은 브라우저에 옛 패스키로 로그인한 상태가 남아 있었더라도 이어지지 않는다.
        loginSessions.end(request, response);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new RecoveryRegisterResponse(codes));
    }

    /**
     * 이메일 확인 링크를 눌렀다. 주소가 확인되고, 변경 요청이었으면 주소가 바뀐다. 쓸 수 없는 링크는 404다.
     */
    @PostMapping(EMAIL_VERIFY_PATH)
    ResponseEntity<Void> verifyEmail(@Valid @RequestBody TokenRequest body, HttpServletRequest request) {
        selfService.verifyEmail(body.token(), clientIpResolver.resolve(request)
                .ip());
        return noContent();
    }

    private static ResponseEntity<Void> noContent() {
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * 복구 요청.
     *
     * @param username
     *            아이디
     * @param code
     *            복구 코드({@code XXXX-XXXX-XXXX}. 붙임표와 대소문자는 가리지 않는다)
     */
    public record RecoveryRequest(@NotBlank @Size(max = 64) String username, @NotBlank @Size(max = 40) String code) {

        /**
         * 복구 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "RecoveryRequest[username=" + username + ", code=****]";
        }
    }

    /**
     * 제한 세션의 등록 요청.
     *
     * @param name
     *            패스키에 붙일 이름
     * @param credential
     *            브라우저의 {@code PublicKeyCredential.toJSON()} 결과
     */
    public record RecoveryRegisterRequest(@NotBlank @Size(max = 50) String name, @NotNull JsonNode credential) {
    }

    /**
     * 복구를 마친 결과.
     *
     * @param recoveryCodes
     *            새 복구 코드 10개. 이 응답에서만 볼 수 있다. 이전 코드는 모두 무효다
     */
    public record RecoveryRegisterResponse(List<String> recoveryCodes) {

        /**
         * 복구 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "RecoveryRegisterResponse[recoveryCodes=****]";
        }
    }

    /**
     * 시작한 제한 세션.
     *
     * @param account
     *            복구하는 계정
     * @param expiresAt
     *            제한 세션이 끝나는 시각(시작한 때부터 15분)
     * @param expiresInSeconds
     *            끝날 때까지 남은 초. 화면은 기기의 시계 대신 이것으로 잰다
     * @param extensionsLeft
     *            더 연장할 수 있는 수
     */
    public record RecoverySessionResponse(AccountView account, Instant expiresAt, long expiresInSeconds,
            int extensionsLeft) {
    }

    /**
     * 제한 세션을 연장한 결과.
     *
     * @param expiresAt
     *            새로 끝나는 시각
     * @param expiresInSeconds
     *            끝날 때까지 남은 초
     * @param extensionsLeft
     *            더 연장할 수 있는 수
     */
    public record RecoveryExtension(Instant expiresAt, long expiresInSeconds, int extensionsLeft) {
    }
}
