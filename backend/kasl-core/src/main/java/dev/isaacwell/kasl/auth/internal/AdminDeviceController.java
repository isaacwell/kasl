package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.internal.AdminSetupController.AccountView;
import dev.isaacwell.kasl.auth.internal.AdminSetupController.SetupOptionsResponse;
import dev.isaacwell.kasl.auth.internal.AdminSetupController.TokenRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * 기기 추가: 로그인한 기기에서 받은 10분짜리 일회용 링크로 새 기기의 패스키를 등록한다.
 *
 * <p>
 * 새 기기에는 아직 패스키가 없으므로 로그인 없이 부르는 API다. 경로 규칙의 예외 목록에 있고 CSRF 검사와 IP 횟수 제한을 받는다. 토큰은 링크의 fragment에 있고 화면이 읽어 요청 본문으로
 * 보낸다. 링크는 발급한 계정에만, 한 번만 쓸 수 있다.
 */
@RestController
public class AdminDeviceController {

    /** 등록 옵션을 받는 주소. */
    public static final String OPTIONS_PATH = "/api/admin/device/options";

    /** 등록 응답을 보내는 주소. */
    public static final String REGISTER_PATH = "/api/admin/device/register";

    private final PasskeyCeremonies ceremonies;

    /**
     * @param ceremonies
     *            패스키 절차
     */
    public AdminDeviceController(PasskeyCeremonies ceremonies) {
        this.ceremonies = ceremonies;
    }

    /**
     * 링크를 확인하고 등록 옵션을 내준다. 토큰을 쓸 수 없으면 사유와 관계없이 404다.
     */
    @PostMapping(OPTIONS_PATH)
    ResponseEntity<SetupOptionsResponse> options(@Valid @RequestBody TokenRequest body, HttpServletRequest request) {
        PasskeyCeremonies.SetupOptions options = ceremonies.deviceOptions(body.token(), request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new SetupOptionsResponse(new AccountView(options.username(), options.displayName()),
                        options.kind(), options.emailRequired(), options.publicKey()));
    }

    /**
     * 새 기기의 패스키를 등록한다. 로그인은 되지 않는다. 등록한 패스키로 로그인한다.
     */
    @PostMapping(REGISTER_PATH)
    ResponseEntity<Void> register(@Valid @RequestBody DeviceRegisterRequest body, HttpServletRequest request) {
        ceremonies.deviceRegister(body.token(), body.name(), body.credential(), request);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * 기기 추가 등록 요청.
     *
     * @param token
     *            링크의 토큰
     * @param name
     *            패스키에 붙일 이름(예: "내 휴대폰")
     * @param credential
     *            브라우저의 {@code PublicKeyCredential.toJSON()} 결과
     */
    public record DeviceRegisterRequest(@NotBlank @Size(max = 200) String token,
            @NotBlank @Size(max = 50) String name, @NotNull JsonNode credential) {

        /**
         * 토큰이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "DeviceRegisterRequest[token=****, name=" + name + "]";
        }
    }
}
