package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeExtension;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberEmailRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityStart;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberInviteAcceptRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberInviteInfo;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberLoginRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberMe;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasskeyLoginRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasskeyOptions;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasswordResetRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberResetCheck;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupCodeRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupCodeVerified;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupOptions;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupResult;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialCallbackRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialLoginStartRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialStart;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSuspendedContent;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSuspendedWithdrawRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTokenRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepCode;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepPasskeyRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepStatus;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberWithdrawalNotice;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianResult;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianStartRequest;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianVerifyRequest;
import dev.isaacwell.kasl.member.internal.MemberExceptions.MemberNotActiveException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TwoStepRequiredException;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.CsrfTokenIssuer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인 없이 부르는 회원 API: 가입(인증 코드), 로그인, 재설정, 초대. 모두 예외 목록에 등록돼 있고 IP별 횟수 제한과 CSRF 검사가 걸린다.
 *
 * <p>
 * 토큰은 주소가 아니라 요청 본문으로 받는다(링크의 {@code #} 뒤에 있던 값을 화면이 읽어 보낸다).
 */
@RestController
public class MemberAuthController {

    /** 가입 화면의 설정을 받는 주소. */
    public static final String SIGNUP_OPTIONS_PATH = "/api/member/auth/signup-options";

    /** 가입의 첫 단계: 이메일로 인증 코드를 받는 주소. */
    public static final String SIGNUP_CODE_PATH = "/api/member/auth/signup/code";

    /** 가입의 둘째 단계: 받은 코드를 보내는 주소. */
    public static final String SIGNUP_CODE_VERIFY_PATH = "/api/member/auth/signup/code/verify";

    /** 가입 코드의 기한을 늘리는 주소. */
    public static final String SIGNUP_CODE_EXTEND_PATH = "/api/member/auth/signup/code/extend";

    /** 가입의 확인된 상태(코드를 맞힌 뒤 가입을 마쳐야 하는 기한)를 늘리는 주소. */
    public static final String SIGNUP_EXTEND_PATH = "/api/member/auth/signup/extend";

    /** 가입의 마지막 단계: 정보를 보내 계정을 만드는 주소. */
    public static final String SIGNUP_PATH = "/api/member/auth/signup";

    /** 로그인 주소. */
    public static final String LOGIN_PATH = "/api/member/auth/login";

    /** 로그아웃 주소. */
    public static final String LOGOUT_PATH = "/api/member/auth/logout";

    /** 재설정 요청 주소. */
    public static final String RESET_REQUEST_PATH = "/api/member/auth/password-reset/request";

    /** 재설정 링크를 쓸 수 있는지 보는 주소. */
    public static final String RESET_CHECK_PATH = "/api/member/auth/password-reset/check";

    /** 재설정 완료 주소. */
    public static final String RESET_CONFIRM_PATH = "/api/member/auth/password-reset/confirm";

    /** 초대 링크의 내용을 보는 주소. */
    public static final String INVITE_CHECK_PATH = "/api/member/auth/invite/check";

    /** 초대 링크로 가입하는 주소. */
    public static final String INVITE_ACCEPT_PATH = "/api/member/auth/invite/accept";

    /** 보호자(법정대리인)의 휴대폰 본인인증을 시작하는 주소. */
    public static final String GUARDIAN_START_PATH = "/api/member/auth/guardian/start";

    /** 보호자의 본인인증 결과로 그 자리에서 동의하는 주소. */
    public static final String GUARDIAN_VERIFY_PATH = "/api/member/auth/guardian/verify";

    /** 패스키 로그인의 옵션을 받는 주소. */
    public static final String PASSKEY_OPTIONS_PATH = "/api/member/auth/passkey/options";

    /** 패스키 로그인의 응답을 보내는 주소. */
    public static final String PASSKEY_VERIFY_PATH = "/api/member/auth/passkey/verify";

    /** 이용이 정지된 회원이 로그인 화면에서 본인 확인을 한 뒤 쓰는 주소들의 앞부분. */
    public static final String SUSPENDED_PREFIX = "/api/member/auth/suspended/";

    /** 정지된 회원이 자기 글을 보는 주소. */
    public static final String SUSPENDED_CONTENT_PATH = SUSPENDED_PREFIX + "content";

    /** 정지된 회원이 자기 글을 지우는 주소. */
    public static final String SUSPENDED_CONTENT_ITEM_PATH = SUSPENDED_CONTENT_PATH + "/{handler}/{id}";

    /** 정지된 회원이 탈퇴하는 주소. */
    public static final String SUSPENDED_WITHDRAWAL_PATH = SUSPENDED_PREFIX + "withdrawal";

    /** 이용이 정지된 회원의 탈퇴 화면에 표시할 기능의 안내. */
    public static final String SUSPENDED_WITHDRAWAL_NOTICES_PATH = SUSPENDED_PREFIX + "withdrawal-notices";

    /** 2단계 로그인의 두 번째 확인을 기다리는지 보는 주소이자, 첫 확인을 마친 브라우저만 쓰는 주소들의 앞부분. */
    public static final String TWO_STEP_PATH = "/api/member/auth/two-step";

    /** 두 번째 확인의 인증 코드를 이메일로 받는 주소. */
    public static final String TWO_STEP_CODE_PATH = TWO_STEP_PATH + "/email-code";

    /** 두 번째 확인의 인증 코드를 보내는 주소. */
    public static final String TWO_STEP_CODE_VERIFY_PATH = TWO_STEP_CODE_PATH + "/verify";

    /** 두 번째 확인의 인증 코드의 기한을 늘리는 주소. */
    public static final String TWO_STEP_CODE_EXTEND_PATH = TWO_STEP_CODE_PATH + "/extend";

    /** 패스키로 하는 두 번째 확인의 옵션을 받는 주소. */
    public static final String TWO_STEP_PASSKEY_OPTIONS_PATH = TWO_STEP_PATH + "/passkey/options";

    /** 패스키로 하는 두 번째 확인의 응답을 보내는 주소. */
    public static final String TWO_STEP_PASSKEY_VERIFY_PATH = TWO_STEP_PATH + "/passkey/verify";

    private final MemberAccounts accounts;

    /** 소셜 로그인을 시작하는 주소. */
    public static final String SOCIAL_START_PATH = "/api/member/auth/social/{provider}/start";

    /** 제공자에서 돌아온 값을 보내는 주소. */
    public static final String SOCIAL_CALLBACK_PATH = "/api/member/auth/social/{provider}/callback";

    /** 이 사이트가 쓰는 소셜 로그인 제공자를 받는 주소. */
    public static final String SOCIAL_PROVIDERS_PATH = "/api/member/auth/social/providers";

    private final MemberPasskeys passkeys;

    private final MemberSocials socials;

    private final MemberGuardians guardians;

    private final MemberSuspendedAccess suspendedAccess;

    private final MemberOwnContents ownContents;

    private final MemberWithdrawalNotices withdrawalNotices;

    private final MemberTwoSteps twoSteps;

    private final ClientIpResolver clientIpResolver;

    private final CsrfTokenIssuer csrfTokenIssuer;

    private final KaslLocales locales;

    /**
     * @param accounts
     *            회원 서비스
     * @param passkeys
     *            패스키
     * @param socials
     *            소셜 로그인
     * @param guardians
     *            만 14세 미만의 그 자리 보호자 동의
     * @param suspendedAccess
     *            정지된 회원의 탈퇴·삭제를 여는 표
     * @param ownContents
     *            회원이 쓴 글의 목록과 삭제
     * @param withdrawalNotices
     *            탈퇴 화면에 표시하는 기능의 안내
     * @param twoSteps
     *            2단계 로그인의 두 번째 확인
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param csrfTokenIssuer
     *            CSRF 토큰 발급(로그인하면 새 값으로 바꾼다)
     * @param locales
     *            켠 언어
     */
    public MemberAuthController(MemberAccounts accounts, MemberPasskeys passkeys,
            MemberSocials socials, MemberGuardians guardians, MemberSuspendedAccess suspendedAccess,
            MemberOwnContents ownContents, MemberWithdrawalNotices withdrawalNotices, MemberTwoSteps twoSteps,
            ClientIpResolver clientIpResolver,
            CsrfTokenIssuer csrfTokenIssuer, KaslLocales locales) {
        this.twoSteps = twoSteps;
        this.socials = socials;
        this.guardians = guardians;
        this.suspendedAccess = suspendedAccess;
        this.ownContents = ownContents;
        this.withdrawalNotices = withdrawalNotices;
        this.passkeys = passkeys;
        this.accounts = accounts;
        this.clientIpResolver = clientIpResolver;
        this.csrfTokenIssuer = csrfTokenIssuer;
        this.locales = locales;
    }

    /**
     * 가입 화면이 알아야 할 것(가입 방식, 비밀번호 길이, 선택 동의 항목).
     */
    @GetMapping(SIGNUP_OPTIONS_PATH)
    ResponseEntity<MemberSignupOptions> signupOptions(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.signupOptions(locales.resolve(request)));
    }

    /**
     * 가입의 첫 단계: 그 주소로 6자리 인증 코드를 보낸다. 그 주소의 계정이 이미 있든 없든 204다(이미 있으면 그 주소로 안내만 간다).
     */
    @PostMapping(SIGNUP_CODE_PATH)
    ResponseEntity<Void> requestSignupCode(@Valid @RequestBody MemberSignupCodeRequest body,
            HttpServletRequest request) {
        accounts.requestSignupCode(body.email(), body.locale(), locales.resolve(request), request, ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 가입의 둘째 단계: 코드를 비교한다. 맞으면 확인한 주소가 오고 이 브라우저에서 30분 안에 가입을 마칠 수 있다. 틀리면 400 {@code code-invalid}(남은 입력 수
     * {@code attemptsLeft}), 쓸 수 있는 코드가 없으면 400 {@code code-expired}.
     */
    @PostMapping(SIGNUP_CODE_VERIFY_PATH)
    ResponseEntity<MemberSignupCodeVerified> verifySignupCode(@Valid @RequestBody MemberCodeRequest body,
            HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.verifySignupCode(body.code(), request));
    }

    /**
     * 가입 코드의 기한을 지금부터 10분으로 늘린다 (KWCAG 6.2.1). 같은 코드다(새로 보내거나 알려 주지 않는다). 코드 하나에 10번까지이고 처음 보낸 때부터 100분을 넘지 않는다. 더 늘릴 수
     * 없으면 409 {@code code-extension-limit}, 쓸 수 있는 코드가 없으면 400 {@code code-expired}.
     */
    @PostMapping(SIGNUP_CODE_EXTEND_PATH)
    ResponseEntity<MemberCodeExtension> extendSignupCode(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.extendSignupCode(request));
    }

    /**
     * 가입의 확인된 상태를 지금부터 30분으로 늘린다 (KWCAG 6.2.1). 10번까지, 코드를 맞힌 때부터 300분까지다. 더 늘릴 수 없으면 409 {@code code-extension-limit},
     * 이 브라우저에서 확인하지 않았거나 기한이 지났으면 409 {@code verification-required}.
     */
    @PostMapping(SIGNUP_EXTEND_PATH)
    ResponseEntity<MemberCodeExtension> extendSignup(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.extendVerifiedSignup(request));
    }

    /**
     * 가입의 마지막 단계: 코드로 확인한 주소로 계정을 만든다. 확인을 마치지 않았으면 409 {@code verification-required}.
     */
    @PostMapping(SIGNUP_PATH)
    MemberSignupResult signUp(@Valid @RequestBody MemberSignupRequest body, HttpServletRequest request) {
        return new MemberSignupResult(accounts.signUp(body, locales.resolve(request), request));
    }

    /**
     * 이 사이트가 쓰는 소셜 로그인 제공자의 이름들. 비었으면 소셜 로그인 버튼을 그리지 않는다.
     */
    @GetMapping(SOCIAL_PROVIDERS_PATH)
    List<String> socialProviders() {
        return socials.providers();
    }

    /**
     * 소셜 로그인을 시작한다: 화면이 이동할 제공자의 주소를 준다. 없는 제공자는 404다.
     */
    @PostMapping(SOCIAL_START_PATH)
    ResponseEntity<MemberSocialStart> socialStart(@PathVariable String provider,
            @RequestBody(required = false) @Nullable MemberSocialLoginStartRequest body, HttpServletRequest request) {
        boolean keepLogin = body != null && Boolean.TRUE.equals(body.keepLogin());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new MemberSocialStart(socials.startLogin(provider, keepLogin, request)));
    }

    /**
     * 제공자에서 돌아온 로그인을 마친다. 연결된 회원이 있으면 비밀번호 로그인과 같은 응답이 오고, 없으면 404 {@code social-not-linked}다(계정을 만들지 않는다). 2단계 로그인을 켠
     * 회원이면 비밀번호 로그인과 같은 403 {@code two-step-required}다.
     */
    @PostMapping(SOCIAL_CALLBACK_PATH)
    ResponseEntity<MemberMe> socialCallback(@PathVariable String provider,
            @Valid @RequestBody MemberSocialCallbackRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        MemberMe me = signIn(() -> socials.finishLogin(provider, body.code(), body.state(), request, response, ip(
                request)), request, response);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(me);
    }

    /**
     * 패스키 로그인의 옵션. 이메일 없이 시작한다.
     */
    @PostMapping(PASSKEY_OPTIONS_PATH)
    ResponseEntity<MemberPasskeyOptions> passkeyOptions(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new MemberPasskeyOptions(passkeys.loginOptions(request)));
    }

    /**
     * 패스키 로그인. 성공하면 비밀번호 로그인과 같은 응답이 온다. 실패는 사유와 관계없이 401 {@code login-failed}다. 보낸 패스키가 등록되어 있지 않으면
     * {@code unknownCredential: true}가 붙는다.
     */
    @PostMapping(PASSKEY_VERIFY_PATH)
    ResponseEntity<MemberMe> passkeyVerify(@Valid @RequestBody MemberPasskeyLoginRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        MemberMe me = signIn(() -> passkeys.login(body.credential(), Boolean.TRUE.equals(body.keepLogin()), request,
                response, ip(request)), request, response);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(me);
    }

    /**
     * 로그인. 성공하면 회원 세션 쿠키와 새 CSRF 토큰이 함께 온다. 활성이 아닌 회원은 403 {@code member-not-active}다. 이용이 정지된 회원이 본인으로 확인되면
     * {@code selfServiceAvailable: true}가 붙고, 이 브라우저에서 15분 동안 탈퇴와 자기 글 삭제({@code /api/member/auth/suspended/**})를 할 수
     * 있다. 장애 복구 뒤 본인 확인이 필요한 정지면 {@code identityCheck: true}만 붙는다. 2단계 로그인을 켠 회원이면 비밀번호가 맞아도 세션을 열지 않고 403
     * {@code two-step-required}다. 이 브라우저에서 {@code /api/member/auth/two-step/**}로 한 번 더 확인해야 로그인된다.
     */
    @PostMapping(LOGIN_PATH)
    ResponseEntity<MemberMe> login(@Valid @RequestBody MemberLoginRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        MemberMe me = signIn(() -> accounts.login(body.email(), body.password(), Boolean.TRUE.equals(body
                .keepLogin()), request, response, ip(request)), request, response);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(me);
    }

    /**
     * 이 브라우저가 두 번째 확인을 기다리는 중이면 200, 아니면 204다. 새로 고친 로그인 화면이 코드를 다시 보내지 않고 이어 가는 데 쓴다.
     */
    @GetMapping(TWO_STEP_PATH)
    ResponseEntity<MemberTwoStepStatus> twoStepStatus(HttpServletRequest request) {
        return twoSteps.status(request)
                .map(status -> ResponseEntity.ok()
                        .cacheControl(CacheControl.noStore())
                        .body(status))
                .orElseGet(() -> ResponseEntity.noContent()
                        .cacheControl(CacheControl.noStore())
                        .build());
    }

    /**
     * 두 번째 확인에 쓸 6자리 인증 코드를 회원의 지금 이메일로 보낸다. 그 회원이 앞서 받은 로그인 코드는 다른 브라우저의 것까지 쓸 수 없다. 첫 확인을 하지 않았거나 시간이 지났으면 401
     * {@code two-step-expired}, 두 번째 확인이 잠겼으면 401 {@code two-step-locked}이다(두 번째 확인의 다른 주소도 같다).
     */
    @PostMapping(TWO_STEP_CODE_PATH)
    ResponseEntity<MemberTwoStepCode> sendTwoStepCode(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(twoSteps.sendCode(request, ip(request)));
    }

    /**
     * 받은 코드로 두 번째 확인을 하고 로그인한다. 성공하면 비밀번호 로그인과 같은 응답이 온다. 틀리면 400 {@code code-invalid}, 쓸 수 있는 코드가 없으면 400
     * {@code code-expired}, 코드 하나를 다섯 번 틀리면 두 번째 확인과 비밀번호 로그인을 잠그고 401 {@code two-step-locked}이다.
     */
    @PostMapping(TWO_STEP_CODE_VERIFY_PATH)
    ResponseEntity<MemberMe> verifyTwoStepCode(@Valid @RequestBody MemberCodeRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        MemberMe me = signIn(() -> twoSteps.verifyCode(body.code(), request, response, ip(request)), request, response);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(me);
    }

    /**
     * 두 번째 확인의 코드의 기한을 지금부터 10분으로 늘린다 (KWCAG 6.2.1). 한도와 응답은 가입 코드의 연장과 같다.
     */
    @PostMapping(TWO_STEP_CODE_EXTEND_PATH)
    ResponseEntity<MemberCodeExtension> extendTwoStepCode(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(twoSteps.extendCode(request));
    }

    /**
     * 패스키로 하는 두 번째 확인의 옵션. 그 회원의 패스키만 쓸 수 있다. 등록한 패스키가 없으면 404다.
     */
    @PostMapping(TWO_STEP_PASSKEY_OPTIONS_PATH)
    ResponseEntity<MemberPasskeyOptions> twoStepPasskeyOptions(HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new MemberPasskeyOptions(twoSteps.passkeyOptions(request)));
    }

    /**
     * 패스키로 두 번째 확인을 하고 로그인한다. 확인하지 못하면 401 {@code login-failed}이고, 다시 하거나 이메일 코드로 확인할 수 있다.
     */
    @PostMapping(TWO_STEP_PASSKEY_VERIFY_PATH)
    ResponseEntity<MemberMe> verifyTwoStepPasskey(@Valid @RequestBody MemberTwoStepPasskeyRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        MemberMe me = signIn(() -> twoSteps.verifyPasskey(body.credential(), request, response, ip(request)), request,
                response);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(me);
    }

    /**
     * 로그아웃. 로그인하지 않은 브라우저가 불러도 204다.
     */
    @PostMapping(LOGOUT_PATH)
    ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        accounts.logout(request, response);
        csrfTokenIssuer.rotate(request, response);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 재설정 링크를 요청한다. 응답은 늘 204다.
     */
    @PostMapping(RESET_REQUEST_PATH)
    ResponseEntity<Void> requestReset(@Valid @RequestBody MemberEmailRequest body, HttpServletRequest request) {
        accounts.requestPasswordReset(body.email(), ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 재설정 링크를 쓸 수 있는지 본다(토큰을 쓰지 않는다). 화면이 새 비밀번호를 받기 전에 부른다. 쓸 수 있으면 기한이 오고, 쓸 수 없으면 까닭과 관계없이 404다.
     */
    @PostMapping(RESET_CHECK_PATH)
    ResponseEntity<MemberResetCheck> checkReset(@Valid @RequestBody MemberTokenRequest body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.checkPasswordReset(body.token()));
    }

    /**
     * 재설정 링크로 새 비밀번호를 정한다. 쓸 수 없는 링크면 404, 규칙을 어긴 비밀번호면 400이다(같은 링크로 다시 보낼 수 있다).
     */
    @PostMapping(RESET_CONFIRM_PATH)
    ResponseEntity<Void> confirmReset(@Valid @RequestBody MemberPasswordResetRequest body,
            HttpServletRequest request) {
        accounts.resetPassword(body.token(), body.password(), ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 초대 링크의 내용. 쓸 수 없는 링크는 404다.
     */
    @PostMapping(INVITE_CHECK_PATH)
    ResponseEntity<MemberInviteInfo> checkInvite(@Valid @RequestBody MemberTokenRequest body) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.inviteInfo(body.token()));
    }

    /**
     * 초대 링크로 가입한다. 바로 활성이 되고 로그인은 따로 한다.
     */
    @PostMapping(INVITE_ACCEPT_PATH)
    ResponseEntity<Void> acceptInvite(@Valid @RequestBody MemberInviteAcceptRequest body) {
        accounts.acceptInvite(body);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 보호자(법정대리인)의 휴대폰 본인인증을 시작한다(시행령 제17조의2 ① 3호). 보호자가 확인 문구를 직접 체크했을 때만 화면이 부른다. 가입({@code SIGNUP})은 아동의 정보를 받기 전에,
     * 되살리기({@code RESTORE})는 "만 14세 미만 확인됨" 계정이 이 브라우저에서 비밀번호를 맞힌 뒤에 한다. 요청 번호는 이 브라우저에 묶이고 10분 동안 한 번만 쓸 수 있다. 만 14세
     * 미만을 받지 않는 사이트는 403 {@code under-14-not-allowed}, 없는 업체는 404다.
     */
    @PostMapping(GUARDIAN_START_PATH)
    ResponseEntity<MemberIdentityStart> startGuardian(@Valid @RequestBody MemberGuardianStartRequest body,
            HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(guardians.start(body.purpose(), body.provider(), body.statementVersion(), request));
    }

    /**
     * 보호자의 본인인증 결과를 받는다. 결과가 성인이어야 한다(아니면 400, {@code errors[].field}는 {@code response}). 시작한 요청이 없으면
     * 400({@code request}). 가입이면 동의를 이 브라우저에 30분 묶어 두고(아직 아무것도 저장하지 않는다), 되살리기면 계정을 활성으로 돌린다.
     */
    @PostMapping(GUARDIAN_VERIFY_PATH)
    ResponseEntity<MemberGuardianResult> verifyGuardian(@Valid @RequestBody MemberGuardianVerifyRequest body,
            HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(guardians.verify(body.purpose(), body.provider(), body.response(), request));
    }

    /**
     * 이용이 정지된 회원이 쓴 글 가운데 지울 수 있는 것. 로그인 화면에서 본인 확인을 한 브라우저만 쓸 수 있고, 아니면 401 {@code suspended-login-again}이다.
     *
     * @param handler
     *            한 기능만 볼 때 그 이름. 비우면 모든 기능의 첫 쪽
     */
    @GetMapping(SUSPENDED_CONTENT_PATH)
    ResponseEntity<MemberSuspendedContent> suspendedContent(@RequestParam(required = false) @Nullable String handler,
            @RequestParam(defaultValue = "1") int page, HttpServletRequest request) {
        long memberId = suspendedAccess.require(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ownContents.list(memberId, handler, page, locales.resolve(request)));
    }

    /**
     * 이용이 정지된 회원이 자기 글 하나를 지운다. 활성 회원의 본인 삭제와 같게 처리한다. 남의 글이나 없는 글이면 404다.
     */
    @DeleteMapping(SUSPENDED_CONTENT_ITEM_PATH)
    ResponseEntity<Void> deleteSuspendedContent(@PathVariable String handler, @PathVariable long id,
            HttpServletRequest request) {
        ownContents.delete(suspendedAccess.require(request), handler, id);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * 이용이 정지된 회원의 탈퇴 화면에 표시할 기능의 안내. {@link #suspendedContent}와 같은 브라우저만 받는다.
     */
    @GetMapping(SUSPENDED_WITHDRAWAL_NOTICES_PATH)
    ResponseEntity<List<MemberWithdrawalNotice>> suspendedWithdrawalNotices(HttpServletRequest request) {
        long memberId = suspendedAccess.require(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(withdrawalNotices.list(memberId, locales.resolve(request)));
    }

    /**
     * 이용이 정지된 회원이 탈퇴한다. 그 사이 정지가 풀렸으면 401이나 409다.
     */
    @PostMapping(SUSPENDED_WITHDRAWAL_PATH)
    ResponseEntity<Void> withdrawSuspended(@Valid @RequestBody MemberSuspendedWithdrawRequest body,
            HttpServletRequest request) {
        accounts.withdrawSuspended(suspendedAccess.require(request), body.contentChoice(), request);
        return ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore())
                .build();
    }

    /**
     * 로그인하고 CSRF 토큰을 새 값으로 바꾼다: 로그인 전에 받은 토큰은 로그인한 뒤에 쓸 수 없게 한다. 정지된 회원에게 탈퇴·삭제를 열어 준 실패와 두 번째 확인을 열어 준 실패도 권한이 생긴 것이라
     * 같게 한다.
     */
    private MemberMe signIn(Supplier<MemberMe> login, HttpServletRequest request, HttpServletResponse response) {
        try {
            MemberMe me = login.get();
            csrfTokenIssuer.rotate(request, response);
            return me;
        } catch (MemberNotActiveException e) {
            if (e.selfServiceAvailable()) {
                csrfTokenIssuer.rotate(request, response);
            }
            throw e;
        } catch (TwoStepRequiredException e) {
            csrfTokenIssuer.rotate(request, response);
            throw e;
        }
    }

    private String ip(HttpServletRequest request) {
        return clientIpResolver.resolve(request)
                .ip();
    }
}
