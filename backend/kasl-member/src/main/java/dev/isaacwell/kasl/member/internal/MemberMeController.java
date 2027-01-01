package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeExtension;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberEmailChangeRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityStart;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityStartRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberIdentityState;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberKeepLoginDevice;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberMe;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasskeyOptions;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasskeyOptionsRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasskeyRegisterRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasskeyView;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPasswordChangeRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberProfileRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSecondCheckExtendRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSecondCheckRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSessionState;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialCallbackRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialLinkStartRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialStart;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSocialState;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsAgreementRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepConfirmRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberWithdrawRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberWithdrawalNotice;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianItemStartRequest;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 로그인한 회원의 API: 내 정보 열람·수정, 비밀번호 변경, 동의와 철회, 탈퇴. 회원 세션이 없으면 401이다.
 */
@RestController
public class MemberMeController {

    /** 내 정보 주소. */
    public static final String ME_PATH = "/api/member/me";

    private final MemberAccounts accounts;

    private final ClientIpResolver clientIpResolver;

    private final MemberWithdrawalNotices withdrawalNotices;

    private final KaslLocales locales;

    private final MemberEmailChanges emailChanges;

    private final MemberPasskeys passkeys;

    private final MemberIdentities identities;

    private final MemberSocials socials;

    private final MemberGuardians guardians;

    private final MemberTwoSteps twoSteps;

    private final MemberSecondChecks secondChecks;

    /**
     * @param accounts
     *            회원 서비스
     * @param guardians
     *            만 14세가 되기 전의 보호자 동의
     * @param twoSteps
     *            2단계 로그인을 켜고 끄는 일
     * @param secondChecks
     *            로그인 수단을 바꾸기 전에 한 번 더 하는 확인
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param withdrawalNotices
     *            탈퇴 화면에 표시하는 기능의 안내
     * @param locales
     *            켠 언어
     */
    public MemberMeController(MemberAccounts accounts, MemberEmailChanges emailChanges, MemberPasskeys passkeys,
            MemberIdentities identities, MemberSocials socials, MemberGuardians guardians,
            MemberTwoSteps twoSteps, MemberSecondChecks secondChecks, ClientIpResolver clientIpResolver,
            MemberWithdrawalNotices withdrawalNotices, KaslLocales locales) {
        this.withdrawalNotices = withdrawalNotices;
        this.locales = locales;
        this.twoSteps = twoSteps;
        this.secondChecks = secondChecks;
        this.guardians = guardians;
        this.identities = identities;
        this.socials = socials;
        this.passkeys = passkeys;
        this.emailChanges = emailChanges;
        this.accounts = accounts;
        this.clientIpResolver = clientIpResolver;
    }

    private @Nullable String ip(HttpServletRequest request) {
        return clientIpResolver.resolve(request)
                .ip();
    }

    private static ResponseEntity<MemberMe> noStore(MemberMe me) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(me);
    }

    /**
     * 내 정보.
     */
    @GetMapping(ME_PATH)
    ResponseEntity<MemberMe> me(@CurrentMember MemberPrincipal member) {
        return noStore(accounts.me(member));
    }

    /**
     * 닉네임과 언어를 바꾼다. 화면이 읽은 뒤에 다른 곳에서 먼저 바꿨으면 409다.
     */
    @PutMapping(ME_PATH)
    ResponseEntity<MemberMe> update(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberProfileRequest body) {
        return noStore(accounts.updateProfile(member, body.nickname(), body.locale(), body.version()));
    }

    /**
     * 활동 신호: 세션의 비활동 만료를 미룬다. 화면이 사용자의 입력이 있었을 때와 만료 경고의 [계속]에서 부른다.
     */
    @PostMapping(ME_PATH + "/keepalive")
    ResponseEntity<MemberSessionState> keepalive(@CurrentMember MemberPrincipal member) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.sessionState(member));
    }

    /**
     * "로그인 유지"를 켠 기기의 목록. 최근에 쓴 순서이고 이 브라우저의 것에 {@code current}가 붙는다. IP는 내지 않는다.
     */
    @GetMapping(ME_PATH + "/devices")
    ResponseEntity<List<MemberKeepLoginDevice>> devices(@CurrentMember MemberPrincipal member,
            HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accounts.keepLoginDevices(member, request));
    }

    /**
     * 기기 하나의 로그인 유지를 끊는다. 그 기기의 세션도 끝난다. 이 브라우저의 것이면 지금 세션은 남는다. 그 회원의 기기가 아니면 404다.
     */
    @DeleteMapping(ME_PATH + "/devices/{id}")
    ResponseEntity<Void> endDevice(@CurrentMember MemberPrincipal member, @PathVariable long id,
            HttpServletRequest request, HttpServletResponse response) {
        accounts.endKeepLogin(member, id, request, response);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 모든 기기의 로그인 유지를 끊는다("모두 끊기"). 그 기기들의 세션도 끝난다. 지금 세션은 남는다.
     */
    @DeleteMapping(ME_PATH + "/devices")
    ResponseEntity<Void> endAllDevices(@CurrentMember MemberPrincipal member, HttpServletResponse response) {
        accounts.endAllKeepLogins(member, response);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 비밀번호를 바꾼다. 다른 기기의 세션은 끝난다.
     */
    @PostMapping(ME_PATH + "/password")
    ResponseEntity<Void> changePassword(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberPasswordChangeRequest body, HttpServletRequest request) {
        accounts.changePassword(member, body.currentPassword(), body.newPassword(), clientIpResolver.resolve(request)
                .ip());
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 로그인 수단을 바꾸기 전에 지금 비밀번호를 확인하고 지금 이메일로 6자리 인증 코드를 받는다: 2단계 로그인을 켜거나 끌 때, 2단계 로그인을 켠 회원이 패스키를 등록하거나 이메일을 변경할 때. 코드는
     * 요청한 일에만 쓸 수 있다.
     */
    @PostMapping(ME_PATH + "/two-step/code")
    ResponseEntity<Void> requestTwoStepCode(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberSecondCheckRequest body, HttpServletRequest request) {
        secondChecks.sendCode(member, body.currentPassword(), body.action(), request, ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 코드 대신 등록한 패스키로 확인하는 옵션. 지금 비밀번호를 확인한다. 등록한 패스키가 없거나 2단계 로그인을 켜려는 때면 404다.
     */
    @PostMapping(ME_PATH + "/two-step/passkey/options")
    MemberPasskeyOptions twoStepPasskeyOptions(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberSecondCheckRequest body, HttpServletRequest request) {
        return new MemberPasskeyOptions(secondChecks.passkeyOptions(member, body.currentPassword(), body.action(),
                request, ip(request)));
    }

    /**
     * 받은 코드로 2단계 로그인을 켜거나 끈다. 끌 때는 등록한 패스키로 확인해도 된다. 켜면 다른 기기의 세션과 모든 기기의 로그인 유지가 끝난다. 코드가 틀리면 400
     * {@code code-invalid}, 쓸 수 있는 코드가 없으면 400 {@code code-expired}, 확인한 것이 없으면 403 {@code second-check-required}.
     */
    @PostMapping(ME_PATH + "/two-step/confirm")
    ResponseEntity<MemberMe> confirmTwoStep(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberTwoStepConfirmRequest body, HttpServletRequest request,
            HttpServletResponse response) {
        return noStore(twoSteps.confirmSetting(member, new MemberSecondChecks.Proof(body.code(), body.credential()),
                body.enabled(), request, response, ip(request)));
    }

    /**
     * 로그인 수단을 바꾸기 전에 받은 코드의 기한을 지금부터 10분으로 늘린다 (KWCAG 6.2.1). 한도와 응답은 이메일 변경 코드의 연장과 같다.
     */
    @PostMapping(ME_PATH + "/two-step/extend")
    ResponseEntity<MemberCodeExtension> extendTwoStepCode(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberSecondCheckExtendRequest body, HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(secondChecks.extendCode(member, body.action(), request));
    }

    /**
     * 이메일 변경을 요청한다: 지금 비밀번호를 확인하고(2단계 로그인을 켠 회원이면 비밀번호를 확인한 뒤에 지금 이메일로 받은 코드나 등록한 패스키를 확인하고) 새 주소로 6자리 인증 코드를 보낸다. 새
     * 주소가 이미 가입된 주소여도 204다(그 주소로 안내만 간다).
     */
    @PostMapping(ME_PATH + "/email")
    ResponseEntity<Void> changeEmail(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberEmailChangeRequest body, HttpServletRequest request) {
        emailChanges.request(member, body.newEmail(), () -> secondChecks.confirmIdentity(member, body.currentPassword(),
                MemberSecondChecks.Action.EMAIL_CHANGE, new MemberSecondChecks.Proof(body.code(), body.credential()),
                request, ip(request)), request, ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 새 주소로 받은 코드를 보내 이메일을 바꾼다. 바뀌면 그 회원의 세션이 모두 끝나고 이 브라우저의 쿠키도 지운다(새 이메일로 다시 로그인한다). 틀리면 400 {@code code-invalid}, 쓸
     * 수 있는 코드가 없으면 400 {@code code-expired}, 그사이 그 주소의 계정이 생겼으면 409 {@code email-taken}.
     */
    @PostMapping(ME_PATH + "/email/confirm")
    ResponseEntity<Void> confirmEmailChange(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberCodeRequest body, HttpServletRequest request, HttpServletResponse response) {
        emailChanges.confirm(member, body.code(), request, clientIpResolver.resolve(request)
                .ip());
        accounts.logout(request, response);
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 이메일 변경 코드의 기한을 지금부터 10분으로 늘린다 (KWCAG 6.2.1). 같은 코드다(새로 보내거나 알려 주지 않는다). 코드 하나에 10번까지이고 처음 보낸 때부터 100분을 넘지 않는다. 더
     * 늘릴 수 없으면 409 {@code code-extension-limit}, 쓸 수 있는 코드가 없으면 400 {@code code-expired}.
     */
    @PostMapping(ME_PATH + "/email/extend")
    ResponseEntity<MemberCodeExtension> extendEmailChangeCode(@CurrentMember MemberPrincipal member,
            HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(emailChanges.extend(member, request));
    }

    /**
     * 사이트 부가 정보 하나를 고친다. 본문은 부가 정보의 값 그대로라 화면이 읽은 버전은 주소의 {@code version}으로 받는다. 읽은 뒤에 다른 곳에서 먼저 바꿨거나 버전이 없으면 409다.
     */
    @PutMapping(ME_PATH + "/extensions/{key}")
    ResponseEntity<MemberMe> updateExtension(@CurrentMember MemberPrincipal member, @PathVariable String key,
            @RequestParam(required = false) @Nullable Long version, @RequestBody JsonNode body) {
        return noStore(accounts.updateExtension(member, key, body, version));
    }

    /**
     * 선택 항목에 동의한다.
     */
    @PutMapping(ME_PATH + "/consents/{item}")
    ResponseEntity<MemberMe> agree(@CurrentMember MemberPrincipal member, @PathVariable String item) {
        return noStore(accounts.agreeConsent(member, item));
    }

    /**
     * 선택 항목의 동의를 철회한다.
     */
    @DeleteMapping(ME_PATH + "/consents/{item}")
    ResponseEntity<MemberMe> withdrawConsent(@CurrentMember MemberPrincipal member, @PathVariable String item) {
        return noStore(accounts.withdrawConsent(member, item));
    }

    /**
     * 만 14세가 되기 전의 아동 회원이 선택 항목에 동의하려고 보호자의 휴대폰 본인인증을 시작한다. 보호자가 확인 문구를 직접 체크했을 때만 화면이 부른다. 보호자 동의가 필요한 회원이 아니면 409다.
     */
    @PostMapping(ME_PATH + "/guardian/start")
    ResponseEntity<MemberIdentityStart> startGuardian(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberGuardianItemStartRequest body, HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(guardians.startConsent(member, body.item(), body.provider(), body.statementVersion(),
                        request));
    }

    /**
     * 보호자의 본인인증 결과로 시작할 때 고른 항목에 동의한다. 결과가 성인이어야 한다(아니면 400).
     */
    @PostMapping(ME_PATH + "/guardian/consent")
    ResponseEntity<MemberMe> guardianConsent(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberIdentityRequest body, HttpServletRequest request) {
        guardians.verifyConsent(member, body.provider(), body.response(), request);
        return noStore(accounts.me(member));
    }

    /**
     * 아동으로 가입한 회원이 "만 14세가 되었습니다"로 바꾼다. 그 시각을 남기고, 그 뒤의 동의는 본인이 한다. 아동 가입이 아니거나 이미 바꿨으면 409다.
     */
    @PostMapping(ME_PATH + "/turned-14")
    ResponseEntity<MemberMe> turned14(@CurrentMember MemberPrincipal member) {
        guardians.turned14(member);
        return noStore(accounts.me(member));
    }

    /**
     * 지금 시행 중인 처리방침을 확인했다고 적는다.
     */
    @PostMapping(ME_PATH + "/policy-acknowledgement")
    ResponseEntity<MemberMe> acknowledgePolicy(@CurrentMember MemberPrincipal member) {
        return noStore(accounts.acknowledgePolicy(member));
    }

    /**
     * 바뀐 이용약관에 다시 동의한다. 화면이 보여 준 버전이 지금 시행 중인 버전이 아니면 409 {@code terms-changed}다(화면은 내 정보를 다시 읽어 새 버전으로 다시 묻는다).
     */
    @PostMapping(ME_PATH + "/terms-agreement")
    ResponseEntity<MemberMe> agreeTerms(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberTermsAgreementRequest body) {
        return noStore(accounts.agreeTerms(member, body.version()));
    }

    /**
     * 등록한 패스키의 목록.
     */
    @GetMapping(ME_PATH + "/passkeys")
    List<MemberPasskeyView> passkeys(@CurrentMember MemberPrincipal member) {
        return passkeys.list(member);
    }

    /**
     * 패스키 등록의 옵션. 지금 비밀번호를 다시 받는다. 2단계 로그인을 켠 회원이면 지금 이메일로 받은 코드나 이미 등록한 패스키를 확인하고, 비밀번호만 오면 403
     * {@code second-check-required}다.
     */
    @PostMapping(ME_PATH + "/passkeys/options")
    MemberPasskeyOptions passkeyOptions(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberPasskeyOptionsRequest body, HttpServletRequest request) {
        return new MemberPasskeyOptions(secondChecks.passkeyRegistrationOptions(member, body.currentPassword(),
                new MemberSecondChecks.Proof(body.code(), body.credential()), request, ip(request)));
    }

    /**
     * 패스키를 등록한다. 등록한 뒤의 목록이 온다.
     */
    @PostMapping(ME_PATH + "/passkeys")
    ResponseEntity<List<MemberPasskeyView>> registerPasskey(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberPasskeyRegisterRequest body, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(passkeys.register(member, body.name(), body.credential(), request, ip(request)));
    }

    /**
     * 패스키를 지운다.
     */
    @DeleteMapping(ME_PATH + "/passkeys/{id}")
    ResponseEntity<Void> deletePasskey(@CurrentMember MemberPrincipal member, @PathVariable long id,
            HttpServletRequest request) {
        passkeys.delete(member, id, ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 본인인증 상태: 이 사이트가 쓰는 업체와 보관한 결과.
     */
    @GetMapping(ME_PATH + "/identity")
    MemberIdentityState identity(@CurrentMember MemberPrincipal member) {
        return new MemberIdentityState(identities.providers(), identities.find(member.id())
                .orElse(null));
    }

    /**
     * 본인인증을 시작한다: 서버가 요청 번호를 만들어 이 회원과 세션에 묶어 둔다. 본인인증을 쓰지 않는 사이트에서는 404다.
     */
    @PostMapping(ME_PATH + "/identity/start")
    ResponseEntity<MemberIdentityStart> startIdentity(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberIdentityStartRequest body, HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(identities.start(member, body.provider(), request));
    }

    /**
     * 업체가 돌려준 본인인증 결과를 보낸다. 서버가 검증해 사이트가 고른 항목만 보관한다. 이 회원이 이 세션에서 시작한 요청의 결과만 받는다(시작하지 않았거나 기한이 지났으면 400). 본인인증을 쓰지 않는
     * 사이트에서는 404다.
     */
    @PostMapping(ME_PATH + "/identity")
    MemberIdentityState verifyIdentity(@CurrentMember MemberPrincipal member,
            @Valid @RequestBody MemberIdentityRequest body, HttpServletRequest request) {
        return new MemberIdentityState(identities.providers(), identities.verify(member, body.provider(), body
                .response(), request));
    }

    /**
     * 소셜 계정 연결 상태.
     */
    @GetMapping(ME_PATH + "/social")
    MemberSocialState social(@CurrentMember MemberPrincipal member) {
        return new MemberSocialState(socials.providers(), socials.links(member));
    }

    /**
     * 소셜 계정 연결을 시작한다: 화면이 이동할 제공자의 주소를 준다. 지금 비밀번호를 다시 받는다.
     */
    @PostMapping(ME_PATH + "/social/{provider}/start")
    MemberSocialStart startSocialLink(@CurrentMember MemberPrincipal member, @PathVariable String provider,
            @Valid @RequestBody MemberSocialLinkStartRequest body, HttpServletRequest request) {
        return new MemberSocialStart(socials.startLink(member, provider, body.currentPassword(), request, ip(
                request)));
    }

    /**
     * 제공자에서 돌아온 연결을 마친다. 같은 이메일이어도 자동으로 잇지 않으므로 연결은 이 흐름으로만 생긴다.
     */
    @PostMapping(ME_PATH + "/social/{provider}/callback")
    MemberSocialState finishSocialLink(@CurrentMember MemberPrincipal member, @PathVariable String provider,
            @Valid @RequestBody MemberSocialCallbackRequest body, HttpServletRequest request) {
        return new MemberSocialState(socials.providers(), socials.finishLink(member, provider, body.code(), body
                .state(), request, ip(request)));
    }

    /**
     * 소셜 계정의 연결을 푼다.
     */
    @DeleteMapping(ME_PATH + "/social/{provider}")
    ResponseEntity<Void> unlinkSocial(@CurrentMember MemberPrincipal member, @PathVariable String provider,
            HttpServletRequest request) {
        socials.unlink(member, provider, ip(request));
        return ResponseEntity.noContent()
                .build();
    }

    /**
     * 탈퇴 화면에 표시할 기능의 안내: 회원의 선택과 관계없이 남는 것과 그 이유 등.
     */
    @GetMapping(ME_PATH + "/withdrawal-notices")
    ResponseEntity<List<MemberWithdrawalNotice>> withdrawalNotices(@CurrentMember MemberPrincipal member,
            HttpServletRequest request) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(withdrawalNotices.list(member.id(), locales.resolve(request)));
    }

    /**
     * 탈퇴. 계정과 딸린 정보를 바로 파기한다. 2단계 로그인을 켠 회원은 비밀번호를 확인한 뒤에 지금 이메일로 받은 코드나 등록한 패스키를 보낸다. 비밀번호만 보내면 403
     * {@code second-check-required}다.
     */
    @PostMapping(ME_PATH + "/withdrawal")
    ResponseEntity<Void> withdraw(@CurrentMember MemberPrincipal member, @Valid @RequestBody MemberWithdrawRequest body,
            HttpServletRequest request, HttpServletResponse response) {
        MemberSecondChecks.Confirmed confirmed = secondChecks.confirmIdentity(member, body.currentPassword(),
                MemberSecondChecks.Action.WITHDRAW, new MemberSecondChecks.Proof(body.code(), body.credential()),
                request, ip(request));
        accounts.withdraw(confirmed, body.contentChoice(), request, response);
        return ResponseEntity.noContent()
                .build();
    }
}
