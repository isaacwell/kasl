package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminTokenKind;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 링크로 설정: 초대·재설정 링크의 토큰으로 식별한 계정에 첫 패스키를 등록한다.
 *
 * <p>
 * 로그인 없이 부르는 API라 경로 규칙의 예외 목록에 있다(CSRF 검사와 IP 횟수 제한을 받는다). 토큰은 링크의 fragment에 있고 화면이 읽어 요청 본문으로 보낸다. 주소나 헤더로는 받지 않는다(서버
 * 로그와 Referer에 남지 않게).
 */
@RestController
public class AdminSetupController {

    /** 등록 옵션을 받는 주소. */
    public static final String OPTIONS_PATH = "/api/admin/setup/options";

    /** 등록 응답을 보내는 주소. */
    public static final String REGISTER_PATH = "/api/admin/setup/register";

    private final PasskeyCeremonies ceremonies;

    private final AdminMails mails;

    private final ClientIpResolver clientIpResolver;

    private final Clock clock;

    /**
     * @param ceremonies
     *            패스키 절차
     * @param mails
     *            이메일 확인 메일
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param clock
     *            현재 시각의 출처
     */
    public AdminSetupController(PasskeyCeremonies ceremonies, AdminMails mails, ClientIpResolver clientIpResolver,
            Clock clock) {
        this.ceremonies = ceremonies;
        this.mails = mails;
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
    }

    /**
     * 링크를 확인하고 등록 옵션을 내준다. 토큰을 쓸 수 없으면 사유와 관계없이 404다.
     */
    @PostMapping(OPTIONS_PATH)
    ResponseEntity<SetupOptionsResponse> options(@Valid @RequestBody TokenRequest body, HttpServletRequest request) {
        PasskeyCeremonies.SetupOptions options = ceremonies.setupOptions(body.token(), request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new SetupOptionsResponse(new AccountView(options.username(), options.displayName()),
                        options.kind(), options.emailRequired(), options.publicKey()));
    }

    /**
     * 패스키를 등록하고 계정을 사용 중으로 바꾼다. 로그인은 되지 않는다. 등록한 패스키로 로그인한다.
     *
     * <p>
     * 응답에 복구 코드 10개가 <b>한 번만</b> 실린다. 화면은 인쇄하거나 안전한 곳에 보관하라고 안내한다. 이메일이 없던 계정이 주소를 함께 보냈으면 그 주소로 확인 메일을 보낸다.
     */
    @PostMapping(REGISTER_PATH)
    ResponseEntity<SetupRegisterResponse> register(@Valid @RequestBody RegisterRequest body,
            HttpServletRequest request) {
        PasskeyCeremonies.SetupResult result = ceremonies.setupRegister(body.token(), body.name(), body.email(),
                body.credential(), request);
        EmailVerification verification = result.emailVerification();
        if (verification != null) {
            mails.sendEmailVerification(verification, clientIpResolver.resolve(request)
                    .ip(), clock.instant());
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new SetupRegisterResponse(result.recoveryCodes(), verification != null));
    }

    /**
     * 토큰만 담은 요청.
     *
     * @param token
     *            링크의 토큰
     */
    public record TokenRequest(@NotBlank @Size(max = 200) String token) {

        /**
         * 토큰이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "TokenRequest[token=****]";
        }
    }

    /**
     * 등록 요청.
     *
     * @param token
     *            링크의 토큰
     * @param name
     *            패스키에 붙일 이름(예: "내 휴대폰")
     * @param email
     *            계정에 이메일이 없을 때({@code emailRequired}) 등록할 주소. 확인 메일의 링크를 눌러야 확인된다
     * @param credential
     *            브라우저의 {@code PublicKeyCredential.toJSON()} 결과
     */
    public record RegisterRequest(@NotBlank @Size(max = 200) String token, @NotBlank @Size(max = 50) String name,
            @Size(max = 254) @Nullable String email, @NotNull JsonNode credential) {

        /**
         * 토큰이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "RegisterRequest[token=****, name=" + name + "]";
        }
    }

    /**
     * 등록 옵션 응답.
     *
     * @param account
     *            설정할 계정
     * @param kind
     *            링크의 종류({@code INVITE}, {@code RESET}, {@code ADD_DEVICE}, {@code RECOVERY_CONFIRM}). 화면이 종류에 맞는 안내를 보여
     *            준다
     * @param emailRequired
     *            계정에 이메일이 없어 등록할 때 주소를 함께 받아야 하는지(첫 관리자)
     * @param publicKey
     *            WebAuthn 등록 옵션의 JSON 모양
     */
    public record SetupOptionsResponse(AccountView account, AdminTokenKind kind, boolean emailRequired,
            Map<String, Object> publicKey) {
    }

    /**
     * 설정을 마친 응답.
     *
     * @param recoveryCodes
     *            복구 코드 10개({@code XXXX-XXXX-XXXX}). 다시 볼 수 없다
     * @param emailVerificationSent
     *            함께 보낸 주소로 확인 메일을 보냈는지
     */
    public record SetupRegisterResponse(List<String> recoveryCodes, boolean emailVerificationSent) {

        /**
         * 복구 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "SetupRegisterResponse[recoveryCodes=****]";
        }
    }

    /**
     * 설정할 계정.
     *
     * @param username
     *            아이디
     * @param displayName
     *            표시 이름
     */
    public record AccountView(String username, String displayName) {
    }
}
