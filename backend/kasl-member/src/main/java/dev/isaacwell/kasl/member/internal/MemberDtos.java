package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberChildState;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianState;
import dev.isaacwell.kasl.publishing.AdminPurgeCheck;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * 회원 API의 요청과 응답. 응답은 값이 없는 항목을 생략하지 않고 {@code null}로 낸다.
 */
public final class MemberDtos {

    private MemberDtos() {
    }

    // ---- 가입과 로그인 (/api/member/auth) ----

    /**
     * 가입·로그인 화면이 알아야 할 것.
     *
     * @param signupMode
     *            가입 방식
     * @param under14
     *            만 14세 미만의 가입
     * @param passwordMinLength
     *            비밀번호의 최소 길이
     * @param passwordMaxLength
     *            비밀번호의 최대 길이
     * @param consents
     *            선택 수집 항목의 동의(항목별 체크박스)
     * @param extensions
     *            사이트 부가 정보
     * @param policyVersion
     *            지금 시행 중인 처리방침의 버전 번호
     * @param privacyPolicyPending
     *            시행 중인 처리방침이 없어 지금은 가입을 받지 않는지. 참이면 가입 화면은 양식 대신 "준비 중"을 그린다(로그인은 그대로)
     * @param termsVersion
     *            지금 시행 중인 이용약관의 버전 번호. 가입할 때 동의한 버전으로 그대로 보낸다
     * @param termsEffectiveFrom
     *            그 버전의 시행 시각
     * @param termsPending
     *            시행 중인 이용약관이 없어 지금은 가입을 받지 않는지. 참이면 {@code privacyPolicyPending}과 같게 그린다
     * @param keepLoginDays
     *            "로그인 유지"의 기간(일, {@code kasl.member.keep-login.validity}). 로그인 화면의 안내가 쓴다
     * @param keepLoginEnabled
     *            사이트가 로그인 유지를 제공하는지({@code kasl.member.keep-login.enabled}). 거짓이면 로그인 화면은 선택을, 내 정보는 기기 목록을 그리지 않는다
     * @param loginLockMinutes
     *            로그인을 여러 번 틀렸을 때 막히는 시간(분, {@code kasl.member.login-lock-duration}). 로그인 실패 안내가 쓴다
     * @param guardianConsentAvailable
     *            만 14세 미만 가입을 법정대리인 동의로 받을 수 있는지. {@code under14}가 {@code GUARDIAN_CONSENT}여도 사이트가 본인인증 업체 연동을 등록하지
     *            않았으면 거짓이고, 가입 화면은 만 14세 미만 가입을 받을 수 없다고 알린다
     * @param guardianStatementVersion
     *            보호자가 체크하는 확인 문구(가입·되살리기는 가입 계약과 개인정보 처리의 둘)의 지금 버전. 보호자 본인인증을 시작할 때 그대로 보낸다
     * @param guardianProviders
     *            보호자 본인인증에 쓸 수 있는 업체의 이름. 보호자 동의를 받을 수 없으면({@code guardianConsentAvailable}이 거짓) 비어 있다
     */
    public record MemberSignupOptions(SignupMode signupMode, Under14Policy under14, int passwordMinLength,
            int passwordMaxLength, List<MemberConsentOption> consents, List<MemberExtensionOption> extensions,
            @Nullable String policyVersion, boolean privacyPolicyPending, @Nullable Integer termsVersion,
            @Nullable Instant termsEffectiveFrom, boolean termsPending, int keepLoginDays, boolean keepLoginEnabled,
            int loginLockMinutes,
            boolean guardianConsentAvailable, String guardianStatementVersion, List<String> guardianProviders) {
    }

    /**
     * 사이트 부가 정보 하나의 안내.
     *
     * @param key
     *            부가 정보의 이름. 요청과 응답의 {@code extensions.<key>}
     * @param requiredAtSignup
     *            가입할 때 꼭 보내야 하는지
     * @param sensitiveConsent
     *            민감정보 칸이 있으면 그 동의 항목의 이름({@code sensitive-<key>}), 없으면 {@code null}
     * @param fields
     *            칸
     */
    public record MemberExtensionOption(String key, boolean requiredAtSignup, @Nullable String sensitiveConsent,
            List<MemberExtensionField> fields) {
    }

    /**
     * 사이트 부가 정보의 칸.
     *
     * @param name
     *            JSON의 속성 이름
     * @param label
     *            화면에 보일 이름
     * @param sensitive
     *            민감정보인지. 참이면 동의 없이 값을 보낼 수 없다
     * @param required
     *            비워 두면 가입할 수 없는지
     * @param requiredToSave
     *            이 부가 정보를 저장하려면 채워야 하는지. 가입할 때 꼭 받지 않는 부가 정보에서는 다른 칸을 적었을 때와 내 정보에서 고칠 때만 필수다
     * @param type
     *            입력 형식
     * @param options
     *            선택 칸에서 고르는 값. 다른 형식이면 비어 있다
     * @param maxLength
     *            글의 길이 한도. 없으면 {@code null}
     * @param min
     *            받는 가장 작은 수. 없으면 {@code null}
     * @param max
     *            받는 가장 큰 수. 없으면 {@code null}
     */
    public record MemberExtensionField(String name, String label, boolean sensitive, boolean required,
            boolean requiredToSave, MemberFieldType type, List<MemberExtensionChoice> options,
            @Nullable Integer maxLength, @Nullable Long min, @Nullable Long max) {
    }

    /**
     * 선택 칸에서 고르는 값 하나.
     *
     * @param value
     *            요청과 응답에 쓰는 값(enum 상수의 이름)
     * @param label
     *            화면에 보일 이름
     */
    public record MemberExtensionChoice(String value, String label) {
    }

    /**
     * 선택 수집 항목 하나.
     *
     * @param item
     *            항목의 이름
     * @param label
     *            동의 문구
     * @param version
     *            문구의 버전
     * @param provision
     *            제공 동의 항목이면 알리는 사항(제17조 ②). 아니면 {@code null}
     */
    public record MemberConsentOption(String item, String label, String version,
            @Nullable MemberProvisionNotice provision) {
    }

    /**
     * 제공 동의 항목에서 알리는 사항 (개인정보 보호법 제17조 ② 1~5호). 제공받는 자 목록의 지금 버전에서 온다.
     *
     * @param recipient
     *            제공받는 자
     * @param contact
     *            제공받는 자의 연락처
     * @param purpose
     *            제공받는 자의 이용 목적
     * @param items
     *            제공하는 항목
     * @param retention
     *            제공받는 자의 보유·이용 기간
     * @param refusalDisadvantage
     *            동의를 거부할 권리가 있다는 사실과 거부할 때의 불이익
     */
    public record MemberProvisionNotice(String recipient, @Nullable String contact, String purpose, String items,
            @Nullable String retention, String refusalDisadvantage) {
    }

    /**
     * 가입의 첫 단계: 인증 코드를 받을 이메일.
     *
     * @param email
     *            로그인 아이디가 될 이메일
     * @param locale
     *            메일의 언어. 없으면 요청의 언어
     */
    public record MemberSignupCodeRequest(@NotBlank @Size(max = 254) String email,
            @Nullable @Size(max = 35) String locale) {

        /**
         * 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberSignupCodeRequest[****]";
        }
    }

    /**
     * 메일로 받은 인증 코드.
     *
     * @param code
     *            6자리 숫자
     */
    public record MemberCodeRequest(@NotBlank @Size(max = 20) String code) {

        /**
         * 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberCodeRequest[****]";
        }
    }

    /**
     * 가입 코드를 맞혔다. 이 브라우저에서 기한 안에 가입을 마쳐야 하고, 그 기한은 늘릴 수 있다. 화면은 {@code expiresInSeconds}로 남은 시간을 잰다.
     *
     * @param email
     *            확인한 주소
     * @param expiresAt
     *            가입을 마쳐야 하는 기한(맞힌 때부터 30분)
     * @param expiresInSeconds
     *            기한까지 남은 시간(초)
     * @param extensionsLeft
     *            기한을 더 늘릴 수 있는 수
     */
    public record MemberSignupCodeVerified(String email, Instant expiresAt, long expiresInSeconds, int extensionsLeft) {
    }

    /**
     * 이용이 정지된 회원이 로그인 화면에서 볼 수 있는 자기 글(기능별 한 쪽씩).
     *
     * @param groups
     *            글이 있는 기능들
     */
    public record MemberSuspendedContent(List<MemberSuspendedContentGroup> groups) {
    }

    /**
     * 한 기능에 쓴 글의 한 쪽.
     *
     * @param handler
     *            기능의 이름({@code MemberContentHandler.key})
     * @param name
     *            화면에 보이는 기능 이름
     * @param items
     *            글(최근 것부터)
     * @param page
     *            쪽(1부터)
     * @param hasNext
     *            다음 쪽이 있는지
     */
    public record MemberSuspendedContentGroup(String handler, String name, List<MemberSuspendedContentItem> items,
            int page, boolean hasNext) {
    }

    /**
     * 지울 수 있는 자기 글 하나.
     *
     * @param id
     *            기능 안의 id
     * @param summary
     *            제목이나 본문의 앞부분. 조치되어 내용을 보이지 않는 글이면 빈 문자열
     * @param writtenAt
     *            쓴 시각
     */
    public record MemberSuspendedContentItem(long id, String summary, Instant writtenAt) {
    }

    /**
     * 탈퇴 화면에 표시할 기능의 안내.
     *
     * @param handler
     *            기능의 이름({@code MemberContentHandler.key})
     * @param name
     *            화면에 표시하는 기능 이름
     * @param text
     *            안내 문구
     * @param kept
     *            회원의 선택과 관계없이 남는 것의 안내인지
     * @param count
     *            남는 것의 수. {@code kept}가 거짓이면 0
     */
    public record MemberWithdrawalNotice(String handler, String name, String text, boolean kept, long count) {
    }

    /**
     * 이용이 정지된 회원의 탈퇴. 본인 확인은 바로 앞의 로그인이 했다.
     *
     * @param contentChoice
     *            게시물을 남길지 지울지. 반드시 고른다
     */
    public record MemberSuspendedWithdrawRequest(@NotNull MemberContentChoice contentChoice) {
    }

    /**
     * 비밀번호 재설정 링크를 쓸 수 있다. 쓸 수 없는 링크는 까닭과 관계없이 404다.
     *
     * @param expiresAt
     *            링크를 쓸 수 있는 기한
     */
    public record MemberResetCheck(Instant expiresAt) {
    }

    /**
     * 인증 코드의 기한을 늘렸다. 기한은 이 기기의 시계와 어긋날 수 있으니 화면은 {@code expiresInSeconds}로 남은 시간을 잰다.
     *
     * @param expiresAt
     *            새 기한
     * @param expiresInSeconds
     *            새 기한까지 남은 시간(초)
     * @param extensionsLeft
     *            그 코드를 더 연장할 수 있는 수
     */
    public record MemberCodeExtension(Instant expiresAt, long expiresInSeconds, int extensionsLeft) {
    }

    /**
     * 가입의 마지막 단계(코드로 이메일을 확인한 뒤). 이메일은 받지 않는다: 이 브라우저에서 확인한 주소로 만든다.
     *
     * @param password
     *            비밀번호
     * @param nickname
     *            화면에 보이는 이름
     * @param locale
     *            메일의 언어. 없으면 요청의 언어
     * @param ageOver14
     *            만 14세 이상인지. 생년월일은 받지 않는다
     * @param termsVersion
     *            화면이 보여 주고 동의받은 이용약관의 버전 번호. 지금 시행 중인 버전과 같아야 한다
     * @param consents
     *            동의한 선택 항목의 이름
     * @param extensions
     *            사이트 부가 정보(이름 → 값). 모양은 사이트가 정한 record와 같다
     */
    public record MemberSignupRequest(@NotNull @Size(max = 128) String password,
            @NotBlank @Size(max = 30) String nickname,
            @Nullable @Size(max = 35) String locale, @NotNull Boolean ageOver14,
            @NotNull(message = "{kasl.member.error.terms-agreement}") Integer termsVersion,
            @Nullable List<String> consents,
            @Nullable Map<String, JsonNode> extensions) {

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberSignupRequest[****]";
        }
    }

    /**
     * 초대 링크로 가입.
     *
     * @param token
     *            초대 링크의 토큰
     * @param password
     *            비밀번호
     * @param nickname
     *            화면에 보이는 이름
     * @param locale
     *            메일의 언어. 없으면 초대의 언어
     * @param ageOver14
     *            만 14세 이상인지
     * @param termsVersion
     *            화면이 보여 주고 동의받은 이용약관의 버전 번호. 지금 시행 중인 버전과 같아야 한다
     * @param consents
     *            동의한 선택 항목의 이름
     * @param extensions
     *            사이트 부가 정보(이름 → 값). 모양은 사이트가 정한 record와 같다
     */
    public record MemberInviteAcceptRequest(@NotBlank @Size(max = 200) String token,
            @NotNull @Size(max = 128) String password, @NotBlank @Size(max = 30) String nickname,
            @Nullable @Size(max = 35) String locale, @NotNull Boolean ageOver14,
            @NotNull(message = "{kasl.member.error.terms-agreement}") Integer termsVersion,
            @Nullable List<String> consents,
            @Nullable Map<String, JsonNode> extensions) {

        /**
         * 토큰과 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberInviteAcceptRequest[****]";
        }
    }

    /**
     * 초대 링크의 내용.
     *
     * @param email
     *            초대받은 주소(로그인 아이디가 된다)
     * @param expiresAt
     *            링크의 기한
     */
    public record MemberInviteInfo(String email, Instant expiresAt) {
    }

    /**
     * 이메일 하나를 받는 요청(비밀번호 재설정 요청).
     *
     * @param email
     *            이메일
     */
    public record MemberEmailRequest(@NotBlank @Size(max = 254) String email) {

        /**
         * 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberEmailRequest[****]";
        }
    }

    /**
     * 링크의 토큰 하나를 받는 요청.
     *
     * @param token
     *            링크의 {@code #} 뒤에 있던 값
     */
    public record MemberTokenRequest(@NotBlank @Size(max = 200) String token) {

        /**
         * 토큰이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberTokenRequest[****]";
        }
    }

    /**
     * 가입의 결과.
     *
     * @param status
     *            만든 계정의 상태. {@code ACTIVE}면 바로 로그인할 수 있고 {@code APPROVAL_PENDING}이면 관리자의 승인을 기다린다
     */
    public record MemberSignupResult(MemberStatus status) {
    }

    /**
     * 로그인.
     *
     * @param email
     *            이메일
     * @param password
     *            비밀번호
     * @param keepLogin
     *            "로그인 유지"를 골랐는지. 없으면 거짓
     */
    public record MemberLoginRequest(@NotBlank @Size(max = 254) String email,
            @NotNull @Size(max = 1000) String password, @Nullable Boolean keepLogin) {

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberLoginRequest[****]";
        }
    }

    /**
     * 재설정 링크로 새 비밀번호를 정한다.
     *
     * @param token
     *            재설정 링크의 토큰
     * @param password
     *            새 비밀번호
     */
    public record MemberPasswordResetRequest(@NotBlank @Size(max = 200) String token,
            @NotNull @Size(max = 128) String password) {

        /**
         * 토큰과 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberPasswordResetRequest[****]";
        }
    }

    // ---- 내 정보 (/api/member/me) ----

    /**
     * 지금 로그인한 회원.
     *
     * @param id
     *            회원 id
     * @param email
     *            로그인 아이디
     * @param nickname
     *            화면에 보이는 이름
     * @param locale
     *            메일의 언어
     * @param status
     *            상태
     * @param createdAt
     *            가입 신청 시각
     * @param lastLoginAt
     *            마지막 로그인
     * @param consents
     *            선택 항목의 동의 상태
     * @param extensions
     *            사이트 부가 정보(이름 → 값, 없으면 {@code null})
     * @param unreadableExtensions
     *            저장된 값을 읽지 못한 부가 정보의 이름. {@code extensions}의 값은 {@code null}이지만 적지 않은 것이 아니다
     * @param policy
     *            처리방침 확인 상태
     * @param terms
     *            이용약관 동의 상태
     * @param session
     *            세션의 시각 값
     * @param child
     *            "아동 가입" 표시와 "만 14세가 되었습니다"로 바꾼 시각. 아동 가입이 아니면 {@code null}
     * @param twoStep
     *            2단계 로그인을 사용 중인지
     * @param version
     *            버전(닉네임·언어나 부가 정보를 고칠 때 함께 보낸다)
     */
    public record MemberMe(long id, String email, String nickname, String locale, MemberStatus status,
            Instant createdAt, @Nullable Instant lastLoginAt, List<MemberConsentState> consents,
            Map<String, @Nullable Object> extensions, List<String> unreadableExtensions, MemberPolicyState policy,
            MemberTermsState terms,
            MemberSessionState session,
            @Nullable MemberChildState child, MemberTwoStepState twoStep, long version) {

        /**
         * 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberMe[id=" + id + "]";
        }
    }

    /**
     * 2단계 로그인의 상태.
     *
     * @param enabled
     *            사용 중인지
     * @param enabledAt
     *            켠 시각. 사용하지 않으면 {@code null}
     */
    public record MemberTwoStepState(boolean enabled, @Nullable Instant enabledAt) {
    }

    /**
     * 로그인 수단을 바꾸기 전에 한 번 더 확인할 인증 코드나 패스키 옵션을 받는 요청.
     *
     * @param currentPassword
     *            지금 비밀번호
     * @param action
     *            하려는 일. 받은 코드와 옵션은 이 일에만 쓸 수 있다
     */
    public record MemberSecondCheckRequest(@NotBlank @Size(max = 200) String currentPassword,
            @NotNull MemberSecondChecks.Action action) {

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberSecondCheckRequest[currentPassword=****, action=" + action + "]";
        }
    }

    /**
     * 한 번 더 확인할 인증 코드의 기한을 늘리는 요청.
     *
     * @param action
     *            코드를 받은 일
     */
    public record MemberSecondCheckExtendRequest(@NotNull MemberSecondChecks.Action action) {
    }

    /**
     * 한 번 더 확인하고 2단계 로그인을 켜거나 끄는 요청.
     *
     * @param code
     *            지금 이메일로 받은 6자리 숫자. 패스키로 확인했으면 없다
     * @param credential
     *            끌 때 등록한 패스키로 확인했으면 그 응답({@code PublicKeyCredential.toJSON()})
     * @param enabled
     *            켜려면 참, 끄려면 거짓
     */
    public record MemberTwoStepConfirmRequest(@Nullable @Size(max = 20) String code, @Nullable JsonNode credential,
            @NotNull Boolean enabled) {

        /**
         * 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberTwoStepConfirmRequest[enabled=" + enabled + "]";
        }
    }

    /**
     * 이 브라우저가 로그인의 두 번째 확인을 기다리는 중이다.
     *
     * @param firstStep
     *            마친 첫 확인: {@code password} 또는 {@code social}
     * @param methods
     *            쓸 수 있는 방법: {@code passkey}, {@code email-code}
     * @param expiresInSeconds
     *            확인을 마쳐야 하는 남은 시간(초)
     * @param emailCode
     *            이미 보낸, 아직 쓸 수 있는 인증 코드. 없으면 {@code null}
     */
    public record MemberTwoStepStatus(String firstStep, List<String> methods, long expiresInSeconds,
            @Nullable MemberTwoStepCode emailCode) {
    }

    /**
     * 로그인의 두 번째 확인으로 보낸 인증 코드.
     *
     * @param emailHint
     *            코드를 보낸 주소를 가린 것. 첫 확인만 마친 사람에게 주소 전체를 알려 주지 않는다
     * @param expiresInSeconds
     *            코드의 남은 시간(초)
     * @param extensionsLeft
     *            그 코드를 더 연장할 수 있는 수
     */
    public record MemberTwoStepCode(String emailHint, long expiresInSeconds, int extensionsLeft) {
    }

    /**
     * 로그인의 두 번째 확인으로 보내는 패스키 응답.
     *
     * @param credential
     *            {@code PublicKeyCredential.toJSON()}
     */
    public record MemberTwoStepPasskeyRequest(@NotNull JsonNode credential) {
    }

    /**
     * 선택 항목 하나의 동의 상태.
     *
     * @param item
     *            항목의 이름
     * @param name
     *            항목의 짧은 이름(명사형). 상태 줄과 버튼에 쓴다
     * @param label
     *            지금의 동의 문구
     * @param version
     *            지금 문구의 버전
     * @param agreed
     *            동의한 상태인지
     * @param agreedAt
     *            동의한 시각
     * @param agreedVersion
     *            동의한 문구의 버전
     * @param reconsentRequired
     *            이전 버전에 동의했고 지금 버전에는 아직 동의하지 않았는지. 참이면 그 항목은 처리를 멈춘 상태다
     * @param provision
     *            제공 동의 항목이면 알리는 사항(제17조 ②). 아니면 {@code null}
     */
    public record MemberConsentState(String item, String name, String label, String version, boolean agreed,
            @Nullable Instant agreedAt, @Nullable String agreedVersion, boolean reconsentRequired,
            @Nullable MemberProvisionNotice provision) {
    }

    /**
     * 처리방침 확인 상태.
     *
     * @param agreedVersion
     *            가입하거나 마지막으로 확인한 버전 번호
     * @param currentVersion
     *            지금 시행 중인 버전 번호
     * @param reconsentRequired
     *            확인한 버전 뒤에 "다시 동의가 필요한 변경"이 시행됐는지. 참이면 화면이 변경을 알리고 확인을 받는다
     */
    public record MemberPolicyState(@Nullable String agreedVersion, @Nullable String currentVersion,
            boolean reconsentRequired) {
    }

    /**
     * 동의했던 이용약관 하나.
     *
     * @param version
     *            버전 번호
     * @param agreedAt
     *            동의한 시각
     */
    public record MemberTermsRecord(int version, Instant agreedAt) {
    }

    /**
     * 이용약관 동의 상태.
     *
     * @param currentVersion
     *            지금 시행 중인 버전 번호
     * @param currentEffectiveFrom
     *            지금 시행 중인 버전을 시행한 시각
     * @param agreedVersion
     *            동의한 버전 번호
     * @param agreedAt
     *            동의한 시각
     * @param agreementRequired
     *            동의한 버전 뒤에 회원에게 불리한 변경이 시행돼 다시 동의해야 하는지. 참이면 동의할 때까지 내 정보 밖의 회원 기능을 쓸 수 없다
     * @param upcomingAdverse
     *            시행 예정인 버전 가운데 회원에게 불리한 변경이 있는 것. 시행되면 다시 동의를 받는다. 없으면 {@code null}
     * @param previousAgreements
     *            지금 버전에 다시 동의하기 전에 동의했던 버전들. 뒤의 버전부터 나오고 마지막이 가입할 때의 동의다. 다시 동의한 적이 없거나 모두 취소했으면 비어 있다
     */
    public record MemberTermsState(@Nullable Integer currentVersion, @Nullable Instant currentEffectiveFrom,
            int agreedVersion, Instant agreedAt, boolean agreementRequired,
            @Nullable MemberTermsUpcoming upcomingAdverse, List<MemberTermsRecord> previousAgreements) {
    }

    /**
     * 시행 예정인 이용약관.
     *
     * @param version
     *            버전 번호
     * @param effectiveFrom
     *            시행일
     */
    public record MemberTermsUpcoming(int version, Instant effectiveFrom) {
    }

    /**
     * 바뀐 이용약관에 다시 동의하는 요청.
     *
     * @param version
     *            화면이 보여 주고 동의받은 버전 번호
     */
    public record MemberTermsAgreementRequest(@NotNull Integer version) {
    }

    /**
     * 세션의 시각 값. 화면이 만료 경고를 띄우는 데 쓴다.
     *
     * @param now
     *            서버의 지금 시각
     * @param idleExpiresAt
     *            더 활동이 없으면 세션이 끝나는 시각. 최대 유지 시간을 넘지 않는다
     * @param maxExpiresAt
     *            활동과 관계없이 세션이 끝나는 시각(세션을 연 때부터 최대 유지 시간)
     * @param keepLogin
     *            이 기기가 "로그인 유지"를 켰는지. 참이면 세션이 끝나도 다음 요청에서 새 세션이 열리므로 화면이 만료 경고를 띄우지 않는다
     */
    public record MemberSessionState(Instant now, Instant idleExpiresAt, Instant maxExpiresAt, boolean keepLogin) {
    }

    /**
     * 로그인 유지를 켠 기기 하나. IP와 User-Agent 원문은 두지 않는다.
     *
     * @param id
     *            기기의 id(끊을 때 쓴다)
     * @param label
     *            브라우저·운영체제의 이름(예: "Chrome · Windows"). 모르면 {@code null}
     * @param createdAt
     *            로그인 유지를 켠 시각
     * @param lastUsedAt
     *            마지막으로 쓴 시각
     * @param expiresAt
     *            끝나는 시각
     * @param current
     *            지금 이 브라우저인지
     */
    public record MemberKeepLoginDevice(long id, @Nullable String label, Instant createdAt, Instant lastUsedAt,
            Instant expiresAt, boolean current) {
    }

    /**
     * 소셜 로그인 시작 요청. 본문은 없어도 된다.
     *
     * @param keepLogin
     *            "로그인 유지"를 골랐는지. 없으면 거짓
     */
    public record MemberSocialLoginStartRequest(@Nullable Boolean keepLogin) {
    }

    /**
     * 내 정보 수정.
     *
     * @param nickname
     *            화면에 보이는 이름
     * @param locale
     *            메일의 언어. 없으면 그대로 둔다
     * @param version
     *            화면이 읽은 버전. 지금 버전과 다르거나 보내지 않으면 409다
     */
    public record MemberProfileRequest(@NotBlank @Size(max = 30) String nickname,
            @Nullable @Size(max = 35) String locale, @Nullable Long version) {
    }

    /**
     * 비밀번호 변경.
     *
     * @param currentPassword
     *            지금 비밀번호
     * @param newPassword
     *            새 비밀번호
     */
    public record MemberPasswordChangeRequest(@NotNull @Size(max = 1000) String currentPassword,
            @NotNull @Size(max = 128) String newPassword) {

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberPasswordChangeRequest[****]";
        }
    }

    /**
     * 이메일 변경 요청.
     *
     * @param currentPassword
     *            지금 비밀번호(본인 확인). 코드나 패스키로 확인했으면 없다: 그것을 받을 때 비밀번호를 확인했다
     * @param newEmail
     *            새 이메일
     * @param code
     *            2단계 로그인을 켠 회원이 지금 이메일로 받은 6자리 숫자
     * @param credential
     *            2단계 로그인을 켠 회원이 코드 대신 등록한 패스키로 확인한 응답
     */
    public record MemberEmailChangeRequest(@Nullable @Size(max = 1000) String currentPassword,
            @NotBlank @Size(max = 254) String newEmail, @Nullable @Size(max = 20) String code,
            @Nullable JsonNode credential) {

        /**
         * 비밀번호와 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberEmailChangeRequest[****]";
        }
    }

    /**
     * 탈퇴.
     *
     * @param currentPassword
     *            지금 비밀번호(본인 확인). 코드나 패스키로 확인했으면 없다: 그것을 받을 때 비밀번호를 확인했다
     * @param contentChoice
     *            게시물을 남길지 지울지. 반드시 고른다
     * @param code
     *            2단계 로그인을 켠 회원이 지금 이메일로 받은 6자리 숫자
     * @param credential
     *            2단계 로그인을 켠 회원이 코드 대신 등록한 패스키로 확인한 응답
     */
    public record MemberWithdrawRequest(@Nullable @Size(max = 1000) String currentPassword,
            @NotNull MemberContentChoice contentChoice, @Nullable @Size(max = 20) String code,
            @Nullable JsonNode credential) {

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberWithdrawRequest[****]";
        }
    }

    // ---- 회원 관리 (/api/admin/members) ----

    /**
     * 회원 목록의 한 줄. 이메일은 가려서 낸다.
     *
     * @param id
     *            회원 id
     * @param maskedEmail
     *            가린 이메일(예: {@code ho***@example.org})
     * @param nickname
     *            화면에 보이는 이름
     * @param status
     *            상태
     * @param locked
     *            로그인 실패로 잠겨 있는지
     * @param createdAt
     *            가입 신청 시각
     * @param lastLoginAt
     *            마지막 로그인
     * @param version
     *            동시 수정을 막는 값
     */
    public record MemberSummary(long id, String maskedEmail, String nickname, MemberStatus status, boolean locked,
            Instant createdAt, @Nullable Instant lastLoginAt, long version) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return MemberFeature.subjectRef(id);
        }
    }

    /**
     * 회원 상세. 이메일 원문이 들어 있어 열람이 감사 로그에 남는다.
     *
     * @param id
     *            회원 id
     * @param email
     *            이메일 원문
     * @param nickname
     *            화면에 보이는 이름
     * @param locale
     *            메일의 언어
     * @param status
     *            상태
     * @param statusChangedAt
     *            상태가 바뀐 시각
     * @param lockedUntil
     *            잠금이 풀리는 시각. 잠겨 있지 않으면 {@code null}
     * @param emailVerifiedAt
     *            이메일을 확인한 시각
     * @param createdAt
     *            가입 신청 시각
     * @param lastLoginAt
     *            마지막 로그인
     * @param policyVersion
     *            확인한 처리방침의 버전 번호
     * @param terms
     *            동의한 이용약관
     * @param dormantNoticeAt
     *            장기 미이용 파기를 알린 시각
     * @param consents
     *            선택 항목의 동의 상태
     * @param extensions
     *            사이트 부가 정보(이름 → 값, 없으면 {@code null})
     * @param unreadableExtensions
     *            저장된 값을 읽지 못한 부가 정보의 이름. {@code extensions}의 값은 {@code null}이지만 적지 않은 것이 아니다
     * @param version
     *            동시 수정을 막는 값
     * @param guardian
     *            법정대리인 동의 상태: "아동 가입" 또는 "만 14세 미만 확인됨". 둘 다 아니면 {@code null}
     * @param purgeCheck
     *            강제 탈퇴 전 확인할 것
     * @param approvalExpiresAt
     *            승인 대기일 때 처리하지 않은 신청이 자동으로 삭제되는 때(상태가 바뀐 때 + 승인 대기 보관 기간). 승인 대기가 아니면 {@code null}
     * @param guardianConsentAvailable
     *            이 사이트가 만 14세 미만의 보호자 동의를 받을 수 있는지. "만 14세 미만 확인됨" 대화상자의 문구를 가른다
     * @param guardianDeadlineMinutes
     *            "만 14세 미만 확인됨"으로 표시한 뒤 보호자 동의를 기다리는 기한(분)
     * @param suspendedAt
     *            정지한 시각. 정지 중이 아니면 {@code null}
     * @param identityCheck
     *            장애 복구 뒤 이메일 주소가 이전 값으로 돌아가 본인 확인이 필요한 정지인지
     * @param termination
     *            이용계약을 해지하기 전에 의견을 받는 기간
     * @param twoStepEnabledAt
     *            회원이 2단계 로그인을 켠 시각. 사용하지 않으면 {@code null}
     */
    public record MemberDetail(long id, String email, String nickname, String locale, MemberStatus status,
            Instant statusChangedAt, @Nullable Instant lockedUntil, Instant emailVerifiedAt,
            Instant createdAt, @Nullable Instant lastLoginAt, @Nullable String policyVersion,
            MemberTermsAgreement terms, @Nullable Instant dormantNoticeAt, List<MemberConsentState> consents,
            Map<String, @Nullable Object> extensions, List<String> unreadableExtensions, long version,
            @Nullable MemberGuardianState guardian,
            AdminPurgeCheck purgeCheck, @Nullable Instant approvalExpiresAt, boolean guardianConsentAvailable,
            long guardianDeadlineMinutes, @Nullable Instant suspendedAt, boolean identityCheck,
            MemberTerminationPeriod termination, @Nullable Instant twoStepEnabledAt)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return MemberFeature.subjectRef(id);
        }

        /**
         * 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberDetail[id=" + id + "]";
        }
    }

    /**
     * 강제 탈퇴(이용계약의 해지) 전에 정지하고 의견을 받는 기간. 날수는 서버의 시각으로 센다.
     *
     * @param periodDays
     *            의견을 받는 날수
     * @param suspendedDays
     *            정지한 뒤 지난 날수. 정지 중이 아니면 {@code null}
     * @param passed
     *            기간이 지났는지. 거짓이면 강제 탈퇴에 기다리지 않는 사유가 필요하다
     */
    public record MemberTerminationPeriod(long periodDays, @Nullable Long suspendedDays, boolean passed) {
    }

    /**
     * 회원이 동의한 이용약관.
     *
     * @param agreedVersion
     *            동의한 버전 번호
     * @param agreedAt
     *            동의한 시각
     * @param agreementRequired
     *            그 뒤에 회원에게 불리한 변경이 시행됐는데 아직 동의하지 않아 회원 기능을 쓸 수 없는지
     * @param currentVersion
     *            지금 시행 중인 버전 번호
     * @param previousAgreements
     *            지금 버전에 다시 동의하기 전에 동의했던 버전들. 뒤의 버전부터 나오고 마지막이 가입할 때의 동의다. 다시 동의한 적이 없거나 모두 취소했으면 비어 있다
     */
    public record MemberTermsAgreement(int agreedVersion, Instant agreedAt, boolean agreementRequired,
            @Nullable Integer currentVersion, List<MemberTermsRecord> previousAgreements) {
    }

    /**
     * 바뀐 이용약관에 다시 동의한 것의 취소.
     *
     * @param version
     *            화면이 읽었던 회원의 버전
     * @param agreedVersion
     *            화면이 읽었던, 지금 동의한 이용약관의 버전 번호. 그사이 회원이 더 새 버전에 동의했으면 취소하지 않는다
     * @param termsVersion
     *            취소할 재동의의 이용약관 버전 번호. 그 뒤에 한 재동의도 함께 취소한다. 가입할 때 동의한 버전은 취소할 수 없다
     * @param requestedBy
     *            취소를 요청한 사람
     * @param verification
     *            요청한 사람을 확인한 방법. 감사 로그에만 남긴다. 주민등록번호 등 신분증의 번호나 카드번호 형식이 있으면 400
     */
    public record MemberTermsCancelRequest(@NotNull Long version, @NotNull Integer agreedVersion,
            @NotNull Integer termsVersion, @NotNull MemberTermsCancelRequester requestedBy,
            @NotBlank @Size(max = 500) String verification) {
    }

    /**
     * 메일함도 패스키도 쓸 수 없어 로그인하지 못하는 회원의 2단계 로그인을 관리자가 끄는 요청.
     *
     * @param version
     *            화면이 읽었던 버전
     * @param reason
     *            끄는 사유. 감사 로그에만 남긴다. 주민등록번호 등 신분증의 번호나 카드번호 형식이 있으면 400
     * @param verification
     *            요청한 사람이 회원 본인인지 확인한 방법. 감사 로그에만 남긴다. 같은 번호 형식이 있으면 400
     */
    public record MemberTwoStepDisableRequest(@NotNull Long version, @NotBlank @Size(max = 500) String reason,
            @NotBlank @Size(max = 500) String verification) {
    }

    /**
     * 회원 수 집계. 내려받기 대신 화면의 집계로 본다.
     *
     * @param total
     *            전체 회원 수
     * @param byStatus
     *            상태별 수
     * @param signupsLast30Days
     *            최근 30일의 가입 신청 수
     * @param pendingInvites
     *            기한이 남은 초대 수
     */
    public record MemberStats(long total, Map<MemberStatus, Long> byStatus, long signupsLast30Days,
            int pendingInvites) {
    }

    /**
     * 승인·정지 해제처럼 사유가 없어도 되는 변경.
     *
     * @param version
     *            화면이 읽었던 버전
     * @param reason
     *            사유
     */
    public record MemberDecisionRequest(@NotNull Long version, @Nullable @Size(max = 500) String reason) {
    }

    /**
     * 한 주소의 메일 발송 한도 초기화.
     *
     * @param email
     *            그 주소. 회원이 아닌 가입 시도의 주소도 된다
     * @param reason
     *            사유
     */
    public record MemberMailLimitResetRequest(@NotBlank @Size(max = 254) String email,
            @NotBlank @Size(max = 500) String reason) {

        /**
         * 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberMailLimitResetRequest[****]";
        }
    }

    /**
     * 만 14세 미만 표시처럼 사유가 꼭 있어야 하는 변경.
     *
     * @param version
     *            화면이 읽었던 버전
     * @param reason
     *            사유
     */
    public record MemberReasonRequest(@NotNull Long version, @NotBlank @Size(max = 500) String reason) {
    }

    /**
     * 정지.
     *
     * @param version
     *            화면이 읽었던 버전
     * @param reason
     *            감사 로그에 남기는 사유
     * @param memberNotice
     *            회원의 이메일로 알리는 사유
     */
    public record MemberSuspendRequest(@NotNull Long version, @NotBlank @Size(max = 500) String reason,
            @NotBlank @Size(max = 500) String memberNotice) {
    }

    /**
     * 강제 탈퇴.
     *
     * @param reason
     *            감사 로그에 남기는 사유
     * @param contentChoice
     *            게시물을 남길지 지울지
     * @param memberNotice
     *            회원의 이메일로 알리는 사유
     * @param earlyReason
     *            정지하고 의견을 받는 기간이 지나기 전에 처리하는 사유. 기간이 지났으면 보내지 않는다
     */
    public record MemberForceWithdrawRequest(@NotBlank @Size(max = 500) String reason,
            @NotNull MemberContentChoice contentChoice, @NotBlank @Size(max = 500) String memberNotice,
            @Nullable @Size(max = 300) String earlyReason) {
    }

    /**
     * 초대 보내기.
     *
     * @param email
     *            초대할 주소
     * @param locale
     *            메일의 언어. 없으면 기본 언어
     */
    public record MemberInviteRequest(@NotBlank @Size(max = 254) String email,
            @Nullable @Size(max = 35) String locale) {

        /**
         * 주소가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberInviteRequest[****]";
        }
    }

    /**
     * 보낸 초대 하나.
     *
     * @param id
     *            초대의 id
     * @param maskedEmail
     *            가린 이메일
     * @param locale
     *            메일의 언어
     * @param createdAt
     *            보낸 시각
     * @param expiresAt
     *            링크의 기한
     */
    public record MemberInviteView(long id, String maskedEmail, String locale, Instant createdAt, Instant expiresAt)
            implements
                PersonalDataView {

        @Override
        public String subjectRef() {
            return "member-invite:" + id;
        }
    }

    // ---- 패스키 ----

    /**
     * 패스키 등록을 시작하는 요청.
     *
     * @param currentPassword
     *            지금 비밀번호. 코드나 패스키로 확인했으면 없다: 그것을 받을 때 비밀번호를 확인했다
     * @param code
     *            2단계 로그인을 켠 회원이 지금 이메일로 받은 6자리 숫자
     * @param credential
     *            2단계 로그인을 켠 회원이 코드 대신 이미 등록한 패스키로 확인한 응답
     */
    public record MemberPasskeyOptionsRequest(@Nullable @Size(max = 200) String currentPassword,
            @Nullable @Size(max = 20) String code, @Nullable JsonNode credential) {

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberPasskeyOptionsRequest[currentPassword=****]";
        }
    }

    /**
     * 패스키 옵션.
     *
     * @param publicKey
     *            {@code navigator.credentials.create()}·{@code get()}에 넘길 값
     */
    public record MemberPasskeyOptions(Map<String, Object> publicKey) {
    }

    /**
     * 패스키 등록 요청.
     *
     * @param credential
     *            {@code PublicKeyCredential.toJSON()}
     * @param name
     *            패스키의 이름(예: "집 노트북"). 없으면 기본 이름
     */
    public record MemberPasskeyRegisterRequest(@NotNull JsonNode credential, @Nullable @Size(max = 50) String name) {
    }

    /**
     * 패스키 로그인 요청.
     *
     * @param credential
     *            {@code PublicKeyCredential.toJSON()}
     * @param keepLogin
     *            "로그인 유지"를 골랐는지. 없으면 거짓
     */
    public record MemberPasskeyLoginRequest(@NotNull JsonNode credential, @Nullable Boolean keepLogin) {
    }

    /**
     * 등록한 패스키 하나.
     *
     * @param id
     *            패스키의 id
     * @param name
     *            이름
     * @param createdAt
     *            등록한 시각
     * @param lastUsedAt
     *            마지막으로 로그인에 쓴 시각
     * @param synced
     *            여러 기기에 동기화된 패스키인지
     */
    public record MemberPasskeyView(long id, String name, Instant createdAt, @Nullable Instant lastUsedAt,
            boolean synced) {
    }

    // ---- 본인인증 ----

    /**
     * 본인인증 결과를 보내는 요청.
     *
     * @param provider
     *            업체의 이름
     * @param response
     *            업체가 돌려준 값(이름 → 값). 화면은 풀지 않고 그대로 보낸다
     */
    public record MemberIdentityRequest(@NotBlank @Size(max = 30) String provider,
            @NotNull @Size(max = 20) Map<@Size(max = 100) String, @Size(max = 8000) String> response) {

        /**
         * 업체의 값이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberIdentityRequest[provider=" + provider + ", response=****]";
        }
    }

    /**
     * 회원의 본인인증 상태.
     *
     * @param providers
     *            이 사이트가 쓰는 본인인증 업체. 비었으면 본인인증을 쓰지 않는 사이트다
     * @param identity
     *            인증한 결과. 인증한 적이 없으면 {@code null}
     */
    public record MemberIdentityState(List<String> providers, @Nullable MemberIdentityView identity) {
    }

    /**
     * 본인인증 시작 요청.
     *
     * @param provider
     *            업체의 이름
     */
    public record MemberIdentityStartRequest(@NotBlank @Size(max = 30) String provider) {
    }

    /**
     * 시작한 본인인증. 화면은 {@code parameters}로 업체의 인증 창을 띄우고, 업체가 돌려준 값을 기한 안에 그대로 보낸다.
     *
     * @param provider
     *            업체의 이름
     * @param requestId
     *            서버가 만든 요청 번호. 이 회원의 이 세션에서 한 번만 쓸 수 있다
     * @param expiresAt
     *            결과를 받아 주는 기한
     * @param parameters
     *            업체 연동이 만든, 인증 창을 띄울 값(없으면 빈 객체)
     */
    public record MemberIdentityStart(String provider, String requestId, Instant expiresAt,
            Map<String, String> parameters) {
    }

    /**
     * 보관한 본인인증 결과. DI와 CI는 내보내지 않는다.
     *
     * @param provider
     *            인증한 업체
     * @param verifiedAt
     *            인증한 시각
     * @param adult
     *            성인으로 확인됐는지(성인 여부를 보관하지 않는 사이트에서는 늘 거짓)
     * @param adultVerifiedOn
     *            성인으로 확인한 날짜
     * @param name
     *            성명(성명을 보관하는 사이트만)
     */
    public record MemberIdentityView(String provider, Instant verifiedAt, boolean adult,
            @Nullable LocalDate adultVerifiedOn, @Nullable String name) {

        /**
         * 성명이 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberIdentityView[provider=" + provider + ", verifiedAt=" + verifiedAt + "]";
        }
    }

    // ---- 소셜 로그인 ----

    /**
     * 사용자를 보낼 제공자의 주소.
     *
     * @param authorizationUrl
     *            제공자의 인가 주소. 화면이 그대로 이동한다
     */
    public record MemberSocialStart(String authorizationUrl) {
    }

    /**
     * 소셜 계정 연결의 시작 요청.
     *
     * @param currentPassword
     *            지금 비밀번호
     */
    public record MemberSocialLinkStartRequest(@NotBlank @Size(max = 200) String currentPassword) {

        /**
         * 비밀번호가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberSocialLinkStartRequest[currentPassword=****]";
        }
    }

    /**
     * 제공자에서 돌아온 값.
     *
     * @param code
     *            인가 코드
     * @param state
     *            시작할 때 받은 주소에 실려 있던 값
     */
    public record MemberSocialCallbackRequest(@NotBlank @Size(max = 2000) String code,
            @NotBlank @Size(max = 200) String state) {

        /**
         * 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberSocialCallbackRequest[****]";
        }
    }

    /**
     * 회원의 소셜 계정 연결 상태.
     *
     * @param providers
     *            이 사이트가 쓰는 제공자. 비었으면 소셜 로그인을 쓰지 않는 사이트다
     * @param links
     *            연결한 계정
     */
    public record MemberSocialState(List<String> providers, List<MemberSocialLink> links) {
    }

    /**
     * 연결한 소셜 계정 하나.
     *
     * @param provider
     *            제공자
     * @param linkedAt
     *            연결한 시각
     */
    public record MemberSocialLink(String provider, Instant linkedAt) {
    }
}
