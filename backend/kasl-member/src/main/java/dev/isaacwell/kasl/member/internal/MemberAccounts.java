package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.ApiException;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.EmailAddresses;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeExtension;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberInviteAcceptRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberInviteInfo;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberMe;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberPolicyState;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberResetCheck;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSessionState;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupCodeVerified;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupOptions;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberSignupRequest;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsState;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTermsUpcoming;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepState;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExpiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExtensionLimitException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeInvalidException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.EmailTakenException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.GuardianConsentRequiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.LoginFailedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.MailThrottledException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.MemberNotActiveException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SecondCheckRequiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SelfCheckLimitException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SignupClosedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TermsChangedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TwoStepLockedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TwoStepRequiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.Under14Exception;
import dev.isaacwell.kasl.member.internal.MemberExceptions.VerificationRequiredException;
import dev.isaacwell.kasl.member.internal.MemberGuardianDtos.MemberGuardianState;
import dev.isaacwell.kasl.member.internal.MemberGuardians.GuardianProof;
import dev.isaacwell.kasl.policy.PolicyDocument;
import dev.isaacwell.kasl.policy.TermsRequiredException;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.web.ReservedNames;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 회원 본인이 하는 일: 가입(인증 코드), 로그인, 재설정, 내 정보, 동의, 탈퇴.
 *
 * <p>
 * <b>계정 존재 숨김</b>: 가입 코드 요청·재설정 요청은 그 주소의 계정이 있든 없든 같은 응답이고, 사실은 그 주소로 가는 메일로만 알린다. 로그인 실패는 사유와 관계없이 같은 응답이며, 계정이 없을 때도
 * 비밀번호 해시 한 번만큼의 시간을 쓴다. 감사 로그에는 이메일을 남기지 않는다.
 */
public class MemberAccounts {

    /** 다시 적용 기록의 종류: 동의 철회. */
    public static final String REPLAY_CONSENT_WITHDRAW = "member.consent.withdraw";

    /**
     * 다시 적용 기록의 종류: 회원 로그인 수단의 닫는 변경. 값의 {@code method}는 {@link CredentialClose}의 이름이다. 복원하면 바꾸기 전의 비밀번호와 이메일, 지운 패스키,
     * 해제한 소셜 연결이 되살아나므로, 다시 적용이 그것을 도로 쓸 수 없게 한다({@link CredentialClose}).
     */
    public static final String REPLAY_CREDENTIAL_CLOSE = "member.credential.close";

    /**
     * 로그인 수단의 닫는 변경과, 복원 뒤 다시 적용이 하는 일.
     */
    public enum CredentialClose {

        /** 비밀번호를 바꿨다. 다시 적용: 되살아난 이전 비밀번호를 못 쓰게 하고 세션을 끝낸다. 회원은 메일로 재설정한다. */
        PASSWORD_CHANGE,

        /** 메일 링크로 비밀번호를 재설정했다(계정 되찾기). 다시 적용: 이전 비밀번호를 못 쓰게 하고 소셜 연결과 패스키를 모두 해제한다. */
        PASSWORD_RESET,

        /** 패스키를 지웠다. 다시 적용: 그 패스키를 다시 지운다. */
        PASSKEY_DELETE,

        /** 소셜 계정의 연결을 해제했다. 다시 적용: 그 제공자의 연결을 다시 해제한다. */
        SOCIAL_UNLINK,

        /**
         * 이메일(로그인 아이디)을 바꿨다. 새 주소는 정보주체를 식별하는 값이라 기록에 없어 되돌릴 수 없다. 다시 적용: 되살아난 이전 주소로 로그인하거나 재설정하지 못하게 회원을 정지한다(더 닫힌
         * 쪽). 관리자가 본인을 확인한 뒤 푼다.
         */
        EMAIL_CHANGE,

        /**
         * 로그인 유지 하나를 끊었다(기기 끊기, 로그아웃, 새로 로그인, 훔친 토큰, 본인 확인 한도 초과). 값은 {@code keepLoginId}(DB의 id). 다시 적용: 그 로그인 유지를 다시
         * 지운다.
         */
        KEEP_LOGIN_END,

        /** 그 회원의 로그인 유지를 모두 끊었다("모두 끊기"). 다시 적용: 그 회원의 로그인 유지를 모두 지운다. */
        KEEP_LOGIN_END_ALL,

        /**
         * 2단계 로그인을 켰다. 다시 적용: 꺼진 채 되살아난 회원의 2단계 로그인을 다시 켜고 세션과 로그인 유지를 끝낸다. 끈 것은 다시 적용하지 않는다(복원 뒤 켜진 쪽이 더 닫힌 쪽이다).
         */
        TWO_STEP_ENABLE
    }

    /**
     * 다시 적용한 결과.
     */
    public enum CredentialReplayOutcome {

        /** 기록대로 닫았다. */
        APPLIED,

        /** 기록대로는 되돌릴 수 없어 회원을 정지했다. */
        SUSPENDED,

        /** 닫을 것이 없다(없는 회원, 이미 그 상태). */
        NOTHING,

        /** 기록의 값을 읽을 수 없다. */
        UNREADABLE
    }

    /** 재설정 링크의 유효 시간. */
    static final Duration RESET_VALIDITY = Duration.ofMinutes(30);

    /**
     * 한 주소로 보내는 메일의 한도: 받는 사람의 메일함을 채우는 데 쓰이지 않게 한다. 키는 정규화한 주소의 키 있는 해시다({@link MemberMailLimitKeys}). 방문자가 일으키는 메일(가입
     * 코드, 이미 가입 안내, 재설정 링크, 이메일 변경 코드와 그 안내)이 함께 센다. 2단계 로그인의 코드는 {@link #TWO_STEP_MAIL_POLICY}로 따로 센다.
     */
    static final RateLimitPolicy MAIL_POLICY = RateLimitPolicy.of("member-mail", 5, Duration.ofHours(1));

    /** 한 주소로 보내는 메일의 하루 한도. */
    static final RateLimitPolicy MAIL_DAILY_POLICY = RateLimitPolicy.of("member-mail-day", 30, Duration.ofDays(1));

    /**
     * 한 주소로 보내는 2단계 로그인 코드(로그인, 켜기와 끄기)의 한도. 다른 메일과 따로 센다: 로그인하지 않은 사람도 남의 주소로 재설정 메일을 요청할 수 있어, 함께 세면 그 회원이 로그인 코드를 받지
     * 못하게 만들 수 있다. 이 코드는 비밀번호나 연결한 소셜 계정을 먼저 확인한 사람에게만 나가므로 한도가 더 크다.
     */
    static final RateLimitPolicy TWO_STEP_MAIL_POLICY = RateLimitPolicy.of("member-two-step-mail", 10, Duration
            .ofHours(1));

    /** 한 주소로 보내는 2단계 로그인 코드의 하루 한도. */
    static final RateLimitPolicy TWO_STEP_MAIL_DAILY_POLICY = RateLimitPolicy.of("member-two-step-mail-day", 50,
            Duration.ofDays(1));

    /** 한 주소로 보내는 메일의 한도 전부. 관리자가 초기화하면 모두 처음부터 센다. */
    static final List<RateLimitPolicy> MAIL_POLICIES = List.of(MAIL_POLICY, MAIL_DAILY_POLICY, TWO_STEP_MAIL_POLICY,
            TWO_STEP_MAIL_DAILY_POLICY);

    /** 패스키 로그인의 이름(감사 로그의 {@code detail.method}). 기기를 가졌는지와 기기의 잠금 해제를 함께 확인하므로 2단계 로그인을 켠 회원에게도 더 묻지 않는다. */
    static final String METHOD_PASSKEY = "passkey";

    /** 비밀번호 로그인의 이름. */
    static final String METHOD_PASSWORD = "password";

    /** 소셜 로그인의 이름 앞부분. 뒤에 제공자의 이름이 붙는다. */
    static final String METHOD_SOCIAL_PREFIX = "social-";

    private static final int EMAIL_MAX = 254;

    private static final int NICKNAME_MAX = 30;

    /** 비교하는 키가 같은 닉네임을 둘 두지 않는 DB의 고유 조건. */
    private static final String NICKNAME_CONSTRAINT = "member_nickname_key_ux";

    private final MemberRepository members;

    private final MemberTokens tokens;

    private final MemberEmailCodes codes;

    private final MemberSessions sessions;

    private final MemberKeepLogins keepLogins;

    private final PasswordHasher hasher;

    private final PasswordPolicy passwordPolicy;

    private final MemberMails mails;

    private final MemberConsents consents;

    private final MemberExtensions extensions;

    private final MemberWithdrawals withdrawals;

    private final MemberWithdrawalNotices withdrawalNotices;

    private final MemberLoginIps loginIps;

    private final MemberPolicyVersions policyVersions;

    private final MemberTermsAgreements termsAgreements;

    private final MemberGuardians guardians;

    private final MemberSuspendedAccess suspendedAccess;

    private final MemberTwoStepAccess twoStepAccess;

    private final AuditLog auditLog;

    private final ReplayLog replayLog;

    private final RateLimiter rateLimiter;

    private final MemberMailLimitKeys mailLimitKeys;

    private final MemberProperties properties;

    private final KaslLocales locales;

    private final ReservedNames reservedNames;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param members
     *            회원 저장소
     * @param tokens
     *            링크 토큰
     * @param codes
     *            이메일 인증 코드
     * @param sessions
     *            회원 세션
     * @param keepLogins
     *            로그인 유지
     * @param hasher
     *            비밀번호 해시
     * @param passwordPolicy
     *            비밀번호 작성 규칙
     * @param mails
     *            메일
     * @param consents
     *            동의 기록
     * @param extensions
     *            사이트 부가 정보
     * @param withdrawals
     *            파기
     * @param withdrawalNotices
     *            탈퇴 화면에 표시하는 기능의 안내
     * @param loginIps
     *            로그인한 적이 있는 IP(새 기기 로그인 알림)
     * @param policyVersions
     *            처리방침의 버전 번호
     * @param termsAgreements
     *            동의한 이용약관의 버전
     * @param guardians
     *            만 14세 미만의 그 자리 보호자 동의
     * @param suspendedAccess
     *            정지된 회원의 탈퇴·삭제를 여는 표
     * @param twoStepAccess
     *            2단계 로그인의 두 번째 확인을 기다리는 표
     * @param auditLog
     *            감사 로그
     * @param replayLog
     *            다시 적용 기록
     * @param rateLimiter
     *            횟수 제한기
     * @param mailLimitKeys
     *            주소마다의 메일 한도의 키
     * @param properties
     *            설정
     * @param locales
     *            켠 언어
     * @param reservedNames
     *            닉네임으로 쓸 수 없는 낱말
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberAccounts(MemberRepository members, MemberTokens tokens, MemberEmailCodes codes,
            MemberSessions sessions, MemberKeepLogins keepLogins,
            PasswordHasher hasher, PasswordPolicy passwordPolicy, MemberMails mails, MemberConsents consents,
            MemberExtensions extensions, MemberWithdrawals withdrawals,
            MemberWithdrawalNotices withdrawalNotices, MemberLoginIps loginIps,
            MemberPolicyVersions policyVersions, MemberTermsAgreements termsAgreements, MemberGuardians guardians,
            MemberSuspendedAccess suspendedAccess, MemberTwoStepAccess twoStepAccess, AuditLog auditLog,
            ReplayLog replayLog, RateLimiter rateLimiter, MemberMailLimitKeys mailLimitKeys,
            MemberProperties properties, KaslLocales locales, ReservedNames reservedNames,
            TransactionTemplate transaction, Clock clock) {
        this.guardians = guardians;
        this.suspendedAccess = suspendedAccess;
        this.twoStepAccess = twoStepAccess;
        this.members = members;
        this.tokens = tokens;
        this.codes = codes;
        this.sessions = sessions;
        this.keepLogins = keepLogins;
        this.hasher = hasher;
        this.passwordPolicy = passwordPolicy;
        this.mails = mails;
        this.consents = consents;
        this.extensions = extensions;
        this.withdrawals = withdrawals;
        this.withdrawalNotices = withdrawalNotices;
        this.loginIps = loginIps;
        this.policyVersions = policyVersions;
        this.termsAgreements = termsAgreements;
        this.auditLog = auditLog;
        this.replayLog = replayLog;
        this.rateLimiter = rateLimiter;
        this.mailLimitKeys = mailLimitKeys;
        this.properties = properties;
        this.locales = locales;
        this.reservedNames = reservedNames;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 이메일을 다듬는다: 받는 사람 하나의 주소({@link EmailAddresses})인지 보고 앞뒤 공백을 떼고 소문자로 바꾼다.
     *
     * @throws InvalidInputException
     *             이메일 모양이 아닐 때
     */
    static String normalizeEmail(String email) {
        return normalizeEmail(email, "email");
    }

    /**
     * 이메일을 다듬는다. 오류에 실을 요청 항목의 이름을 받는다.
     *
     * @throws InvalidInputException
     *             이메일 모양이 아닐 때
     */
    static String normalizeEmail(String email, String field) {
        // 표시 이름·주석·쉼표로 꾸민 값은 받지 않는다: 메일 라이브러리가 풀어 다른 주소로 보내 주소마다의 한도와 고유성을 우회한다
        return EmailAddresses.normalize(email)
                .orElseThrow(() -> InvalidInputException.of(field, "kasl.member.error.email-invalid"))
                .toLowerCase(Locale.ROOT);
    }

    /**
     * 닉네임을 다듬고 쓸 수 있는지, 다른 회원이 사용하고 있지 않은지 본다. {@code memberId}는 닉네임을 바꾸는 본인이고 가입이면 {@code null}이다. 이미 쓰고 있는 닉네임을 그대로
     * 보낸 것은 {@link #updateProfile}이 먼저 거른다.
     */
    private String newNickname(String nickname, @Nullable Long memberId) {
        String normalized = normalizeNickname(nickname);
        String reservedWord = reservedNames.reservedWord(normalized);
        if (reservedWord != null) {
            throw InvalidInputException.of("nickname", "kasl.member.error.nickname-reserved", reservedWord);
        }
        if (members.nicknameTaken(normalized, memberId)) {
            throw nicknameTaken();
        }
        return normalized;
    }

    private static InvalidInputException nicknameTaken() {
        return InvalidInputException.of("nickname", "kasl.member.error.nickname-taken");
    }

    /** 미리 본 뒤에 다른 회원이 같은 닉네임을 먼저 저장해 고유 조건에 걸린 것인지. */
    private static boolean isNicknameDuplicate(DuplicateKeyException e) {
        return String.valueOf(e.getMessage())
                .contains(NICKNAME_CONSTRAINT);
    }

    private static String normalizeNickname(String nickname) {
        String normalized = nickname.strip();
        boolean control = normalized.chars()
                .anyMatch(Character::isISOControl);
        if (normalized.length() > NICKNAME_MAX || control || NicknameKeys.of(normalized)
                .isEmpty()) {
            throw InvalidInputException.of("nickname", "kasl.member.error.nickname-invalid", NICKNAME_MAX);
        }
        return normalized;
    }

    private static AuditActor actor(long memberId) {
        return AuditActor.member(memberId, null);
    }

    // ---- 가입 ----

    /**
     * 가입·로그인 화면이 알아야 할 것. 로그인 유지 기간은 일 단위, 로그인 잠금 시간은 분 단위로 내린다(설정은 1~30일이고 시작할 때 본다). 로그인 유지를 끈 사이트도 기간은 그대로 싣는다(화면은
     * 켜짐 여부만 본다).
     */
    public MemberSignupOptions signupOptions(Locale locale) {
        PolicyDocument terms = termsAgreements.current()
                .orElse(null);
        return new MemberSignupOptions(properties.signupMode(), properties.under14(), passwordPolicy.minLength(),
                PasswordPolicy.MAX_LENGTH, consents.options(locale), extensions.options(locale), policyVersions
                        .current(),
                policyVersions.pending(), terms == null ? null : terms.version(), terms == null
                        ? null
                        : terms
                                .effectiveFrom(),
                terms == null,
                (int) properties.keepLogin()
                        .validity()
                        .toDays(),
                keepLogins.enabled(), (int) properties.loginLockDuration()
                        .toMinutes(),
                guardians.available(), MemberGuardians.STATEMENT_VERSION, guardians.providers());
    }

    /**
     * 가입의 첫 단계: 이메일을 받아 그 주소로 6자리 인증 코드를 보낸다. 가입 방식이 {@code open}·{@code approval}일 때만 된다.
     *
     * <p>
     * 코드는 이 브라우저의 세션에 묶이고 10분 동안 쓸 수 있다. 같은 세션에서 다시 요청하면 앞 코드는 쓸 수 없다. 주소마다 한 시간 5통·하루 30통이다(안내 메일도 센다). 신청자가 쓴 글은 메일에
     * 넣지 않는다(남의 메일함으로 문구를 보내지 못하게).
     *
     * <p>
     * <b>이미 가입된 주소면</b> 코드를 보내지 않고 그 주소로 이미 가입됐다는 안내만 보낸다. 화면의 응답은 같고(계정 존재 숨김), 두 메일 모두 요청 처리 밖에서 바로 보내 응답 시간도 비슷하다.
     * 이때도 같은 방식으로 코드 행을 만들되 그 코드는 어디에도 보내지 않는다(가짜 코드). 그래서 틀린 코드의 확인({@code code-invalid}와 남은 입력 수)과 연장이 가입되지 않은 주소와
     * 똑같이 답한다. 맞힐 확률은 진짜 코드와 같고, 맞혀도 {@link #verifySignupCode}가 {@code email-taken}으로 끝나 계정을 만들지 않는다.
     */
    public void requestSignupCode(String rawEmail, @Nullable String rawLocale, Locale requestLocale,
            HttpServletRequest request, @Nullable String ip) {
        SignupMode mode = properties.signupMode();
        if (mode != SignupMode.OPEN && mode != SignupMode.APPROVAL) {
            throw new SignupClosedException();
        }
        // 처리방침과 이용약관을 시행하기 전에는 가입의 첫 단계(이메일)부터 받지 않는다
        policyVersions.require();
        termsAgreements.requireCurrent();
        String email = normalizeEmail(rawEmail);
        String locale = resolveLocale(rawLocale, requestLocale);
        requireMailAllowed(email);
        String binding = codes.binding(request);
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            Optional<MemberRow> existing = members.findByEmail(email);
            // 이미 가입된 주소면 보내지 않는 가짜 코드가 된다: 틀린 코드의 확인과 연장이 가입되지 않은 주소와 같게 답한다
            MemberEmailCodes.Issued issued = codes.issue(binding, MemberEmailCodes.Purpose.SIGNUP, null, email,
                    locale);
            if (existing.isPresent()) {
                mails.alreadyRegistered(email, existing.get()
                        .locale(), ip, now, sent -> {
                            if (!sent) {
                                // 코드 메일을 못 보냈을 때처럼 버린다: 그 뒤의 응답도 같게
                                transaction.executeWithoutResult(inner -> codes.discard(issued));
                            }
                        });
                return;
            }
            mails.sendSignupCode(email, locale, issued, ip, now, sent -> {
                if (!sent) {
                    // 보내지 못한 코드는 버린다. 받지 못한 사람은 다시 요청한다.
                    transaction.executeWithoutResult(inner -> codes.discard(issued));
                }
            });
        });
    }

    /**
     * 가입의 둘째 단계: 메일로 받은 코드를 비교한다. 맞으면 이 브라우저에서 30분 안에 가입을 마칠 수 있다.
     *
     * @return 확인한 주소. 화면이 정보 입력 단계에 보여 준다
     * @throws CodeInvalidException
     *             코드가 틀렸을 때(남은 입력 수가 실린다)
     * @throws CodeExpiredException
     *             이 브라우저에 쓸 수 있는 코드가 없을 때
     * @throws EmailTakenException
     *             코드를 보낸 뒤에 그 주소로 가입한 계정이 생겼을 때(주인임이 확인됐으므로 알린다)
     */
    public MemberSignupCodeVerified verifySignupCode(String code, HttpServletRequest request) {
        String binding = codes.existingBinding(request)
                .orElseThrow(CodeExpiredException::new);
        MemberEmailCodes.Check check = transaction.execute(status -> codes.check(binding,
                MemberEmailCodes.Purpose.SIGNUP, null, code));
        if (check == null || check.outcome() == MemberEmailCodes.Outcome.EXPIRED || check.email() == null) {
            if (check != null && check.outcome() == MemberEmailCodes.Outcome.WRONG) {
                throw new CodeInvalidException(check.attemptsLeft());
            }
            throw new CodeExpiredException();
        }
        if (members.findByEmail(check.email())
                .isPresent()) {
            throw new EmailTakenException();
        }
        Instant now = clock.instant();
        MemberEmailCodes.Extension clockNow = codes.verifiedSignupClock(binding)
                .orElseThrow(CodeExpiredException::new);
        Instant expiresAt = Objects.requireNonNull(clockNow.expiresAt());
        return new MemberSignupCodeVerified(check.email(), expiresAt, Duration.between(now, expiresAt)
                .toSeconds(), clockNow.extensionsLeft());
    }

    /**
     * 가입의 확인된 상태(코드를 맞힌 뒤 가입을 마쳐야 하는 기한)를 지금부터 30분으로 늘린다 (KWCAG 6.2.1). 10번까지, 맞힌 때부터 300분까지다. 이 브라우저에 만 14세 미만 가입의 보호자
     * 동의가 있으면 그 기한도 같은 때까지 늘린다(동의가 이미 지났으면 되살리지 않는다). 감사 기록은 남기지 않는다(아직 회원이 없다). 코드의 연장과 같은 횟수 제한이 걸린다.
     *
     * @throws VerificationRequiredException
     *             이 브라우저에서 확인을 마치지 않았거나 그 기한이 지났을 때
     * @throws CodeExtensionLimitException
     *             더 늘릴 수 없을 때
     */
    public MemberCodeExtension extendVerifiedSignup(HttpServletRequest request) {
        String binding = codes.existingBinding(request)
                .orElseThrow(VerificationRequiredException::new);
        MemberEmailCodes.Extension extension = transaction.execute(status -> codes.extendVerifiedSignup(binding));
        if (extension == null || extension.outcome() == MemberEmailCodes.ExtendOutcome.EXPIRED) {
            throw new VerificationRequiredException();
        }
        Instant expiresAt = extension.expiresAt();
        if (extension.outcome() == MemberEmailCodes.ExtendOutcome.LIMIT || expiresAt == null) {
            throw new CodeExtensionLimitException();
        }
        guardians.extendSignupConsent(request, expiresAt);
        return new MemberCodeExtension(expiresAt, Duration.between(clock.instant(), expiresAt)
                .toSeconds(), extension.extensionsLeft());
    }

    /**
     * 가입 코드의 기한을 늘린다 (KWCAG 6.2.1). 같은 코드를 지금부터 10분 더 쓸 수 있다. 코드를 새로 보내지 않는다. 감사 기록은 남기지 않는다: 코드 요청과 확인처럼 아직 회원이 없다. 이
     * 브라우저의 연장 횟수 제한({@link MemberEmailCodes#EXTEND_POLICY})과 IP별 제한(예외 목록)이 걸린다.
     *
     * @throws CodeExpiredException
     *             이 브라우저에 쓸 수 있는 코드가 없을 때
     * @throws CodeExtensionLimitException
     *             그 코드를 더 연장할 수 없을 때
     */
    public MemberCodeExtension extendSignupCode(HttpServletRequest request) {
        String binding = codes.existingBinding(request)
                .orElseThrow(CodeExpiredException::new);
        MemberEmailCodes.Extension extension = transaction.execute(status -> codes.extend(binding,
                MemberEmailCodes.Purpose.SIGNUP, null));
        return extensionResult(extension, clock.instant());
    }

    /**
     * 연장한 결과를 응답으로 옮긴다. 늘리지 못했으면 그 까닭의 예외를 던진다.
     */
    static MemberCodeExtension extensionResult(MemberEmailCodes.@Nullable Extension extension, Instant now) {
        if (extension == null || extension.outcome() == MemberEmailCodes.ExtendOutcome.EXPIRED) {
            throw new CodeExpiredException();
        }
        Instant expiresAt = extension.expiresAt();
        if (extension.outcome() == MemberEmailCodes.ExtendOutcome.LIMIT || expiresAt == null) {
            throw new CodeExtensionLimitException();
        }
        return new MemberCodeExtension(expiresAt, Duration.between(now, expiresAt)
                .toSeconds(), extension.extensionsLeft());
    }

    /**
     * 가입의 마지막 단계: 이 브라우저에서 코드로 확인한 주소로 계정을 만든다. {@code open}이면 바로 활성, {@code approval}이면 승인 대기다. 로그인은 따로 한다.
     *
     * <p>
     * 계정은 메일함의 주인임을 확인한 뒤에야 생긴다: 이메일을 확인하지 않은 계정은 없다.
     *
     * @return 만든 계정의 상태
     * @throws VerificationRequiredException
     *             이 브라우저에서 확인을 마치지 않았거나 그 뒤 30분이 지났을 때
     * @throws EmailTakenException
     *             그사이 그 주소로 가입한 계정이 생겼을 때
     * @throws TermsChangedException
     *             화면을 연 뒤에 이용약관의 새 버전이 시행됐을 때
     */
    public MemberStatus signUp(MemberSignupRequest request, Locale requestLocale, HttpServletRequest httpRequest) {
        SignupMode mode = properties.signupMode();
        if (mode != SignupMode.OPEN && mode != SignupMode.APPROVAL) {
            throw new SignupClosedException();
        }
        policyVersions.require();
        termsAgreements.require(request.termsVersion());
        boolean child = requireAge(request.ageOver14(), true);
        // 만 14세 미만이면 보호자가 이 브라우저에서 먼저 동의했어야 한다: 동의 전에는 아동의 정보를 저장하지 않는다
        GuardianProof guardian = child
                ? guardians.signupConsent(httpRequest)
                        .orElseThrow(() -> new GuardianConsentRequiredException(
                                "kasl.member.error.guardian-consent-required"))
                : null;
        String binding = codes.existingBinding(httpRequest)
                .orElseThrow(VerificationRequiredException::new);
        String email = codes.verifiedSignupEmail(binding)
                .orElseThrow(VerificationRequiredException::new);
        String nickname = newNickname(request.nickname(), null);
        requirePassword(request.password(), email, "password");
        List<String> agreed = consents.requireKnown(request.consents());
        consents.requireMembershipConsent(agreed);
        Map<String, Record> extra = extensions.parse(request.extensions(), agreed::contains, true);
        String hash = hasher.hash(request.password());
        Instant now = clock.instant();
        MemberStatus next = mode == SignupMode.APPROVAL ? MemberStatus.APPROVAL_PENDING : MemberStatus.ACTIVE;
        try {
            transaction.executeWithoutResult(status -> {
                MemberEmailCodes.Verified verified = codes.takeVerifiedSignup(binding)
                        .orElseThrow(VerificationRequiredException::new);
                if (members.findByEmail(verified.email())
                        .isPresent()) {
                    throw new EmailTakenException();
                }
                String locale = resolveLocale(request.locale(), mails.locale(verified.locale()));
                String policyVersion = policyVersions.require();
                int termsVersion = termsAgreements.require(request.termsVersion());
                long memberId = members.insert(verified.email(), nickname, locale, next, hash, policyVersion,
                        termsVersion, now, now);
                for (String key : agreed) {
                    consents.agree(memberId, key, guardian);
                }
                extensions.store(memberId, extra);
                auditLog.record(AuditEntry.builder(MemberAuditAction.SIGNUP)
                        .actor(actor(memberId))
                        .target(MemberFeature.MEMBER_TYPE, memberId)
                        .subjectRef(MemberFeature.subjectRef(memberId))
                        .detail("mode", mode.name())
                        .detail("under14", guardian != null)
                        .detail("status", next.name())
                        .detail("verifiedBy", "code")
                        .detail("policyVersion", policyVersion)
                        .detail("termsVersion", termsVersion)
                        .detail("consents", agreed)
                        .build());
                if (guardian != null) {
                    guardians.recordSignup(memberId, guardian, now);
                }
            });
        } catch (DuplicateKeyException e) {
            if (isNicknameDuplicate(e)) {
                throw nicknameTaken();
            }
            // 같은 주소를 확인한 두 브라우저가 동시에 마쳤다. 먼저 커밋한 쪽이 주인이다.
            throw new EmailTakenException();
        }
        if (guardian != null) {
            // 한 번의 보호자 동의로 계정 하나만 만든다
            guardians.clearSignupConsent(httpRequest);
        }
        return next;
    }

    /**
     * 초대 링크의 내용을 본다.
     *
     * @throws NotFoundException
     *             쓸 수 없는 링크일 때
     */
    public MemberInviteInfo inviteInfo(String token) {
        MemberTokens.Invite invite = tokens.findInvite(token)
                .orElseThrow(NotFoundException::new);
        return new MemberInviteInfo(invite.email(), invite.expiresAt());
    }

    /**
     * 초대 링크로 가입한다. 링크가 그 주소로 갔으므로 이메일 확인을 겸하고 바로 활성이 된다.
     *
     * @throws NotFoundException
     *             쓸 수 없는 링크일 때
     * @throws TermsChangedException
     *             화면을 연 뒤에 이용약관의 새 버전이 시행됐을 때
     */
    public void acceptInvite(MemberInviteAcceptRequest request) {
        if (properties.signupMode() != SignupMode.INVITE) {
            // 가입 방식을 바꾼 뒤에는 앞서 보낸 초대도 받지 않는다.
            throw new SignupClosedException();
        }
        policyVersions.require();
        termsAgreements.require(request.termsVersion());
        requireAge(request.ageOver14(), false);
        MemberTokens.Invite invite = tokens.findInvite(request.token())
                .orElseThrow(NotFoundException::new);
        String nickname = newNickname(request.nickname(), null);
        String locale = resolveLocale(request.locale(), mails.locale(invite.locale()));
        requirePassword(request.password(), invite.email(), "password");
        List<String> agreed = consents.requireKnown(request.consents());
        consents.requireMembershipConsent(agreed);
        Map<String, Record> extra = extensions.parse(request.extensions(), agreed::contains, true);
        String hash = hasher.hash(request.password());
        Instant now = clock.instant();
        Boolean created;
        try {
            created = transaction.execute(status -> {
                // 같은 링크로 두 번 가입하지 못하게 초대를 먼저 지운다.
                if (!tokens.deleteInvite(invite.id()) || members.findByEmail(invite.email())
                        .isPresent()) {
                    return Boolean.FALSE;
                }
                String policyVersion = policyVersions.require();
                int termsVersion = termsAgreements.require(request.termsVersion());
                long memberId = members.insert(invite.email(), nickname, locale, MemberStatus.ACTIVE, hash,
                        policyVersion,
                        termsVersion, now, now);
                for (String key : agreed) {
                    consents.agree(memberId, key);
                }
                extensions.store(memberId, extra);
                auditLog.record(AuditEntry.builder(MemberAuditAction.SIGNUP)
                        .actor(actor(memberId))
                        .target(MemberFeature.MEMBER_TYPE, memberId)
                        .subjectRef(MemberFeature.subjectRef(memberId))
                        .detail("mode", SignupMode.INVITE.name())
                        .detail("policyVersion", policyVersion)
                        .detail("termsVersion", termsVersion)
                        .detail("consents", agreed)
                        .build());
                return Boolean.TRUE;
            });
        } catch (DuplicateKeyException e) {
            if (isNicknameDuplicate(e)) {
                throw nicknameTaken();
            }
            throw e;
        }
        if (!Boolean.TRUE.equals(created)) {
            throw new NotFoundException();
        }
    }

    // ---- 로그인 ----

    /**
     * 이메일과 비밀번호로 로그인한다. 성공하면 새 회원 세션을 만들고 쿠키를 내려 준다.
     *
     * @param keepLogin
     *            "로그인 유지"를 골랐는지
     * @throws LoginFailedException
     *             로그인하지 못했을 때(사유를 가르지 않는다)
     * @throws MemberNotActiveException
     *             비밀번호는 맞지만 활성 상태가 아닐 때
     * @throws TwoStepRequiredException
     *             비밀번호는 맞고, 2단계 로그인을 켠 회원이라 한 번 더 확인해야 할 때. 세션은 열지 않는다
     */
    public MemberMe login(String rawEmail, String password, boolean keepLogin, HttpServletRequest request,
            HttpServletResponse response, @Nullable String ip) {
        String email = rawEmail.strip()
                .toLowerCase(Locale.ROOT);
        Instant now = clock.instant();
        // 이 브라우저에서 기다리던 두 번째 확인은 새 로그인을 시작하면 끝난다
        twoStepAccess.clear(request);
        Optional<MemberRow> found = email.length() > EMAIL_MAX ? Optional.empty() : members.findByEmail(email);
        if (found.isEmpty() || password.length() > PasswordPolicy.MAX_LENGTH) {
            hasher.burn(password.length() > PasswordPolicy.MAX_LENGTH ? "" : password);
            recordFailure(null, "unknown-account");
            throw new LoginFailedException();
        }
        MemberRow member = found.get();
        if (member.lockedAt(now) || member.passwordHash() == null) {
            // 잠긴 계정으로의 시도는 실패 횟수에 넣지 않고 기록만 남긴다(잠금을 계속 늘리는 데 쓰이지 않게).
            hasher.burn(password);
            recordFailure(member.id(), member.lockedAt(now) ? "locked" : "no-password");
            throw new LoginFailedException();
        }
        Instant lockUntil = now.plus(properties.loginLockDuration());
        // 해시를 비교하기 전에 시도를 예약한다: 동시에 몰린 요청도 잠금 한 번에 한도만큼만 비교한다.
        OptionalInt attempt = transaction.execute(status -> members.reserveAttempt(member.id(), properties
                .loginFailureLimit(), now, lockUntil));
        if (attempt == null || attempt.isEmpty()) {
            // 앞서 읽은 뒤 다른 시도가 잠갔다
            hasher.burn(password);
            recordFailure(member.id(), "locked");
            throw new LoginFailedException();
        }
        if (!hasher.matches(password, member.passwordHash())) {
            boolean locked = attempt.getAsInt() >= properties.loginFailureLimit();
            // 이 잠금은 주소만 알면 남이 걸 수 있다: 그 회원의 세션과 로그인 유지는 끊지 않는다
            transaction.executeWithoutResult(status -> {
                auditLog.record(failure(member.id(), "bad-password"));
                if (locked) {
                    auditLog.record(AuditEntry.builder(MemberAuditAction.LOCK)
                            .actor(actor(member.id()))
                            .target(MemberFeature.MEMBER_TYPE, member.id())
                            .subjectRef(MemberFeature.subjectRef(member.id()))
                            .build());
                    mails.locked(member.email(), member.locale(), lockUntil, ip);
                }
            });
            throw new LoginFailedException();
        }
        Predicate<@Nullable String> stillValid = stored -> Objects.equals(stored, member.passwordHash())
                || hasher.matches(password, stored);
        String rehashed = hasher.needsRehash(member.passwordHash()) ? hasher.hash(password) : null;
        if (needsSecondStep(member)) {
            throw startTwoStepWithPassword(member, rehashed, stillValid, keepLogin, request);
        }
        Confirmed confirmed = new Confirmed(METHOD_PASSWORD, null, stillValid);
        if (member.status() != MemberStatus.ACTIVE) {
            transaction.executeWithoutResult(status -> members.clearFailures(member.id()));
            throw notActive(member, confirmed, request);
        }
        return startSession(member, confirmed, rehashed, keepLogin, request, response, ip, now);
    }

    /**
     * 로그인에서 본인임을 확인한 것.
     *
     * @param method
     *            첫 확인의 이름({@link #METHOD_PASSWORD}, {@link #METHOD_PASSKEY}, {@link #METHOD_SOCIAL_PREFIX}…)
     * @param secondStep
     *            두 번째 확인의 이름. 하지 않았으면 {@code null}
     * @param stillValid
     *            지금의 비밀번호 해시를 받아, 확인한 것이 아직 맞는지 답한다. 회원의 행을 잠근 트랜잭션 안에서 부른다
     */
    private record Confirmed(String method, @Nullable String secondStep, Predicate<@Nullable String> stillValid) {

        /** 2단계 로그인을 켠 회원의 세션을 열기에 모자라지 않은지. 두 번째 확인을 했거나 패스키로 로그인했으면 모자라지 않다. */
        boolean enoughFor(boolean twoStep) {
            return !twoStep || secondStep != null || METHOD_PASSKEY.equals(method);
        }
    }

    /**
     * 두 번째 확인을 물을 회원인지. 복원 뒤 이메일 주소가 이전 값으로 돌아가 정지된 회원에게는 묻지 않는다: 그 주소가 본인의 것이 아닐 수 있어 코드를 보내면 안 되고, 어차피 아무것도 열리지 않는다.
     */
    private static boolean needsSecondStep(MemberRow member) {
        return member.twoStep() && !member.identityCheck();
    }

    /**
     * 비밀번호를 확인한 회원의 두 번째 확인을 시작한다. 두 번째 확인을 마칠 때 비밀번호가 없으므로 지금의 해시를 표에 적어 두고, 다시 해시해야 하면 여기서 한다.
     */
    private ApiException startTwoStepWithPassword(MemberRow member, @Nullable String rehashed,
            Predicate<@Nullable String> stillValid, boolean keepLogin, HttpServletRequest request) {
        String confirmedHash = Objects.requireNonNull(member.passwordHash());
        Optional<MemberRow> current = transaction.execute(status -> {
            members.clearFailures(member.id());
            if (rehashed != null) {
                members.rehash(member.id(), confirmedHash, rehashed);
            }
            return members.findById(member.id());
        });
        String currentHash = current == null
                ? null
                : current.map(MemberRow::passwordHash)
                        .orElse(null);
        if (current == null || currentHash == null || !(currentHash.equals(rehashed) || stillValid.test(
                currentHash))) {
            // 비교하는 사이에 비밀번호가 바뀌었다
            recordFailure(member.id(), "changed-meanwhile");
            return new LoginFailedException();
        }
        return startTwoStep(current.get(), METHOD_PASSWORD, MemberTokens.hash(currentHash), keepLogin, request);
    }

    /**
     * 첫 확인을 마친 2단계 로그인 회원에게 세션 대신 두 번째 확인을 기다리는 표를 둔다({@link MemberTwoStepAccess}). 로그인이 아니므로 마지막 로그인 시각과 새 기기 알림은 남기지
     * 않는다. 코드는 화면이 따로 요청할 때 보낸다. 앞서 인증 코드를 한도만큼 틀려 두 번째 확인이 잠겨 있으면 표를 주지 않고 잠겼다고 알린다.
     */
    private ApiException startTwoStep(MemberRow member, String method, String proof, boolean keepLogin,
            HttpServletRequest request) {
        Instant now = clock.instant();
        Instant lockedUntil = member.twoStepLockedUntil();
        if (lockedUntil != null && lockedUntil.isAfter(now)) {
            recordFailure(member.id(), "locked");
            return MemberTwoStepAccess.locked(lockedUntil, now);
        }
        transaction.executeWithoutResult(status -> auditLog.record(AuditEntry.builder(MemberAuditAction.TWO_STEP_START)
                .actor(actor(member.id()))
                .target(MemberFeature.MEMBER_TYPE, member.id())
                .subjectRef(MemberFeature.subjectRef(member.id()))
                .detail("method", method)
                .build()));
        // 이 브라우저에서 앞서 다른 회원이 받은 표를 남기지 않는다
        suspendedAccess.clear(request);
        guardians.clearRestore(request);
        twoStepAccess.allow(member.id(), method, proof, keepLogin, request);
        return new TwoStepRequiredException(twoStepMethods(member.id()), MemberTwoStepAccess.VALIDITY.toSeconds());
    }

    /** 이 회원이 두 번째 확인에 쓸 수 있는 방법. 이메일 코드는 늘 있다: 패스키를 모두 지워도 로그인할 수 있어야 한다. */
    List<String> twoStepMethods(long memberId) {
        return members.hasPasskey(memberId)
                ? List.of(METHOD_PASSKEY, MemberTwoSteps.EMAIL_CODE)
                : List.of(MemberTwoSteps.EMAIL_CODE);
    }

    /**
     * 두 번째 확인을 마친 회원을 로그인시킨다. 활성 상태가 아닌 계정은 다른 로그인과 같은 규칙으로 막는다.
     *
     * @param firstStep
     *            첫 확인의 이름
     * @param secondStep
     *            두 번째 확인의 이름
     * @param stillValid
     *            지금의 비밀번호 해시를 받아, 두 확인이 아직 맞는지 답한다. 회원의 행을 잠근 트랜잭션 안에서 부른다
     * @throws LoginFailedException
     *             없는 회원이거나 그사이 확인한 것이 바뀌었을 때
     * @throws MemberNotActiveException
     *             활성 상태가 아닐 때
     */
    MemberMe finishTwoStep(long memberId, String firstStep, String secondStep,
            Predicate<@Nullable String> stillValid, boolean keepLogin, HttpServletRequest request,
            HttpServletResponse response, @Nullable String ip) {
        MemberRow member = members.findById(memberId)
                .orElseThrow(LoginFailedException::new);
        Confirmed confirmed = new Confirmed(firstStep, secondStep, stillValid);
        if (member.status() == MemberStatus.ACTIVE) {
            return startSession(member, confirmed, null, keepLogin, request, response, ip, clock.instant());
        }
        // 첫 확인이 한참 전일 수 있다: 활성이 아닌 계정에 표를 주기 전에도 다시 본다
        if (!Boolean.TRUE.equals(transaction.execute(status -> stillValid.test(member.passwordHash())))) {
            recordFailure(memberId, "changed-meanwhile");
            throw new LoginFailedException();
        }
        twoStepAccess.clear(request);
        throw notActive(member, confirmed, request);
    }

    /**
     * 비밀번호 말고 다른 수단(패스키, 소셜 계정)으로 본인임이 확인된 회원을 로그인시킨다. 활성 상태가 아닌 계정은 비밀번호 로그인과 같은 규칙으로 막는다.
     *
     * <p>
     * 비밀번호를 거듭 틀려 걸린 잠금은 보지 않는다. 그 잠금은 주소만 알면 남이 걸 수 있어, 여기서도 막으면 누구나 회원의 로그인을 계속 막을 수 있다. 안전성 확보조치 기준 제5조 ⑥이 요구하는 접근
     * 제한은 실패한 수단인 비밀번호 로그인을 막는 것으로 지킨다. 본인이 다른 수단으로 확인됐으므로 로그인하면 잠금과 실패 횟수를 지운다.
     *
     * <p>
     * 2단계 로그인을 켠 회원이 소셜 계정으로 왔으면 비밀번호 로그인처럼 한 번 더 확인하게 한다: 제공자 쪽 계정이 얼마나 지켜지는지 알 수 없다. 패스키는 더 묻지 않는다. 비밀번호를 거듭 틀려 걸린
     * 잠금은 여기서도 보지 않고, 인증 코드를 한도만큼 틀려 걸린 두 번째 확인의 잠금만 본다.
     *
     * @param method
     *            로그인 수단의 이름(감사 로그의 {@code detail.method})
     * @param proof
     *            두 번째 확인을 마칠 때 이 수단이 그대로인지 비교할 값(소셜 계정 번호의 해시). 패스키면 {@code null}
     * @param stillLinked
     *            본인임을 확인한 수단이 아직 이 회원의 것인지. 회원의 행을 잠근 트랜잭션 안에서 부른다
     * @param keepLogin
     *            "로그인 유지"를 골랐는지
     * @throws LoginFailedException
     *             없는 회원이거나 그사이 수단이 해제됐을 때
     * @throws MemberNotActiveException
     *             활성 상태가 아닐 때
     * @throws TwoStepRequiredException
     *             한 번 더 확인해야 할 때
     * @throws TwoStepLockedException
     *             한 번 더 확인해야 하는데 두 번째 확인이 잠겨 있을 때
     */
    MemberMe loginVerified(long memberId, String method, @Nullable String proof, BooleanSupplier stillLinked,
            boolean keepLogin, HttpServletRequest request, HttpServletResponse response, @Nullable String ip) {
        Instant now = clock.instant();
        twoStepAccess.clear(request);
        MemberRow member = members.findById(memberId)
                .orElseThrow(LoginFailedException::new);
        if (proof != null && needsSecondStep(member)) {
            throw startTwoStep(member, method, proof, keepLogin, request);
        }
        Confirmed confirmed = new Confirmed(method, null, stored -> stillLinked.getAsBoolean());
        if (member.status() != MemberStatus.ACTIVE) {
            throw notActive(member, confirmed, request);
        }
        return startSession(member, confirmed, null, keepLogin, request, response, ip, now);
    }

    /**
     * 본인임은 확인됐지만 활성 상태가 아닌 회원의 로그인 실패를 남기고 예외를 만든다. "만 14세 미만 확인됨" 계정이면 세션 대신 이 브라우저에 보호자 동의 화면만 쓸 수 있는 되살리기 티켓을
     * 두고({@link MemberGuardians#allowRestore}), 화면이 동의 화면을 고를 수 있게 기한과 동의를 받을 수 있는지를 싣는다. 이용이 정지된 회원이면 탈퇴와 자기 글 삭제만 할 수
     * 있는 표를 둔다({@link MemberSuspendedAccess}).
     *
     * @param confirmed
     *            본인임을 확인한 것
     */
    private MemberNotActiveException notActive(MemberRow member, Confirmed confirmed, HttpServletRequest request) {
        recordFailure(member.id(), "status-" + member.status()
                .name()
                .toLowerCase(Locale.ROOT));
        // 이 브라우저에서 앞서 다른 정지 회원이 받은 표를 남기지 않는다
        suspendedAccess.clear(request);
        if (member.status() == MemberStatus.SUSPENDED) {
            return new MemberNotActiveException(member.status(), openSuspended(member, confirmed, request));
        }
        if (member.status() != MemberStatus.GUARDIAN_REQUIRED) {
            return new MemberNotActiveException(member.status());
        }
        boolean available = guardians.available();
        if (available) {
            guardians.allowRestore(member.id(), request);
        }
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("guardianConsentAvailable", available);
        guardians.state(member.id())
                .map(MemberGuardianState::expiresAt)
                .ifPresent(deadline -> extra.put("guardianDeadline", deadline.toString()));
        return new MemberNotActiveException(member.status(), extra);
    }

    /**
     * 정지된 회원에게 탈퇴와 자기 글 삭제를 연다. 회원의 행을 잠그고 지금도 정지 상태인지, 확인한 수단이 아직 맞는지 다시 본다({@link #startSession}과 같다). 복원 뒤 이메일 주소가
     * 이전 값으로 돌아가 걸린 정지에는 열지 않는다: 로그인에 성공했어도 본인인지 알 수 없다.
     *
     * @return 응답에 더 실을 값
     */
    private Map<String, Object> openSuspended(MemberRow member, Confirmed confirmed, HttpServletRequest request) {
        if (member.identityCheck()) {
            return Map.of(MemberNotActiveException.IDENTITY_CHECK, true);
        }
        Boolean opened = transaction.execute(status -> members.lockSuspended(member.id())
                .filter(locked -> confirmed.enoughFor(locked.twoStep()) && confirmed.stillValid()
                        .test(locked.passwordHash()))
                .isPresent());
        if (!Boolean.TRUE.equals(opened)) {
            return Map.of();
        }
        suspendedAccess.allow(member.id(), request);
        return Map.of(MemberNotActiveException.SELF_SERVICE, true);
    }

    /** 다른 수단의 로그인 실패를 비밀번호 로그인과 같은 기록으로 남긴다. */
    void recordLoginFailure(@Nullable Long memberId, String reason) {
        recordFailure(memberId, reason);
    }

    /**
     * 본인임을 확인한 회원의 세션을 연다.
     *
     * <p>
     * 확인한 뒤 세션을 열기 전에 비밀번호가 바뀌거나 그 로그인 수단이 해제될 수 있다. 그 일은 열려 있던 세션을 모두 끊지만 아직 열지 않은 세션은 끊지 못하므로, 회원의 행을 잠그고 확인한 것이 지금도
     * 맞는지 다시 본다. 그사이 2단계 로그인을 켰는데 한 가지만 확인한 로그인도 같은 까닭으로 막는다.
     *
     * @param confirmed
     *            본인임을 확인한 것
     */
    private MemberMe startSession(MemberRow member, Confirmed confirmed, @Nullable String rehashed,
            boolean requested, HttpServletRequest request, HttpServletResponse response, @Nullable String ip,
            Instant now) {
        // 로그인 유지를 끈 사이트는 요청의 keepLogin을 오류 없이 무시한다: 끄기 전에 받은 화면이 보내도 로그인은 된다
        boolean keepLogin = requested && keepLogins.enabled();
        Long started = transaction.execute(status -> {
            Optional<MemberRepository.LockedPassword> current = members.lockActive(member.id());
            if (current.isEmpty() || !confirmed.enoughFor(current.get()
                    .twoStep())
                    || !confirmed.stillValid()
                            .test(current.get()
                                    .hash())) {
                return null;
            }
            members.recordLogin(member.id(), now);
            String confirmedHash = member.passwordHash();
            if (rehashed != null && confirmedHash != null) {
                members.rehash(member.id(), confirmedHash, rehashed);
            }
            // 이 브라우저에 남은 로그인 유지(앞서 로그인한 다른 회원의 것일 수도 있다)는 끊는다: 이번 로그인이 고른 것만 남는다.
            endKeepLoginHere(request, response, null, !keepLogin);
            long sessionId = sessions.start(member.id(), request, response);
            if (keepLogin) {
                keepLogins.issue(member.id(), sessionId, request.getHeader("User-Agent"), response);
            }
            recordLogin(member, confirmed.method(), confirmed.secondStep(), keepLogin, ip, now);
            return sessionId;
        });
        if (started == null) {
            recordFailure(member.id(), "changed-meanwhile");
            throw new LoginFailedException();
        }
        suspendedAccess.clear(request);
        twoStepAccess.clear(request);
        MemberRow fresh = members.findById(member.id())
                .orElseThrow(LoginFailedException::new);
        return toMe(fresh, sessions.started(fresh.id(), fresh.nickname(), fresh.locale(), started, keepLogin));
    }

    /** 로그인을 기록하고, 처음 보는 IP면 본인에게 바로 알린다. 가입 뒤의 첫 로그인은 알리지 않는다. */
    private void recordLogin(MemberRow member, String method, @Nullable String secondStep, boolean keepLogin,
            @Nullable String ip, Instant now) {
        boolean newIp = loginIps.record(member.id(), ip);
        AuditEntry.Builder entry = AuditEntry.builder(MemberAuditAction.LOGIN)
                .actor(actor(member.id()))
                .target(MemberFeature.MEMBER_TYPE, member.id())
                .subjectRef(MemberFeature.subjectRef(member.id()))
                .detail("newIp", newIp)
                .detail("method", method)
                .detail("keepLogin", keepLogin);
        if (secondStep != null) {
            entry.detail("secondStep", secondStep);
        }
        auditLog.record(entry.build());
        if (newIp) {
            mails.newLogin(member.email(), member.locale(), ip, now);
        }
    }

    /**
     * 세션이 없는 요청에 온 로그인 유지 쿠키로 새 세션을 연다. 토큰은 쓸 때마다 바뀐다. 이미 바뀐 토큰이 다시 오면 훔친 것으로 보고 그 로그인 유지와 그것으로 연 세션을 끊고 본인에게 알린다. 회원
     * 세션 필터가 부른다.
     *
     * @return 연 세션의 회원. 쓸 수 없는 쿠키면 비어 있다(쿠키는 지운다)
     */
    public Optional<MemberPrincipal> resumeKeepLogin(HttpServletRequest request, HttpServletResponse response,
            @Nullable String ip) {
        Instant now = clock.instant();
        Optional<MemberPrincipal> resumed = transaction.execute(status -> {
            MemberKeepLogins.Use use = keepLogins.use(request, response);
            return switch (use.outcome()) {
                case NONE -> Optional.<MemberPrincipal>empty();
                case CONCURRENT -> {
                    Long sessionId = use.sessionId();
                    yield sessionId == null
                            ? Optional.<MemberPrincipal>empty()
                            : sessions.resolveById(sessionId, use.memberId());
                }
                case REUSED -> {
                    auditLog.record(AuditEntry.builder(MemberAuditAction.KEEP_LOGIN_REUSE)
                            .actor(AuditActor.system())
                            .target(MemberFeature.MEMBER_TYPE, use.memberId())
                            .subjectRef(MemberFeature.subjectRef(use.memberId()))
                            .detail("keepLoginId", use.id())
                            .build());
                    recordCredentialClose(use.memberId(), CredentialClose.KEEP_LOGIN_END, Map.of("keepLoginId", use
                            .id()));
                    notifyLoginMethodChanged(use.memberId(), "keep-login-reused", null, ip);
                    yield Optional.<MemberPrincipal>empty();
                }
                case ROTATED -> resume(use, request, response, ip, now);
            };
        });
        return resumed == null ? Optional.empty() : resumed;
    }

    /**
     * 바꾼 토큰으로 새 세션을 연다. 그사이 활성이 아니게 된 회원이면 로그인 유지를 끊는다. 로그인 화면의 잠금은 보지 않는다: 주소만 알면 남이 걸 수 있는 잠금이고 비밀번호 맞히기를 막는 장치라 켜 둔
     * 기기를 끊지 않는다. 로그인한 세션에서 지금 비밀번호를 한도만큼 틀리면 그 세션에 묶인 로그인 유지를 그때 끊으므로 여기까지 오지 않는다.
     */
    private Optional<MemberPrincipal> resume(MemberKeepLogins.Use use, HttpServletRequest request,
            HttpServletResponse response, @Nullable String ip, Instant now) {
        Optional<MemberRow> found = members.findById(use.memberId())
                .filter(member -> member.status() == MemberStatus.ACTIVE);
        if (found.isEmpty()) {
            keepLogins.revoke(use.memberId(), use.id(), null);
            keepLogins.clearCookie(response);
            return Optional.empty();
        }
        MemberRow member = found.get();
        long sessionId = sessions.start(member.id(), request, response);
        keepLogins.link(use.id(), sessionId);
        members.recordResume(member.id(), now);
        // 2단계 로그인을 켠 회원에게도 더 묻지 않는다: 로그인 유지는 두 번째 확인까지 마친 로그인에서만 생기고, 켤 때 그 전의 것을 모두 끊는다
        recordLogin(member, "keep-login", null, true, ip, now);
        return Optional.of(sessions.started(member.id(), member.nickname(), member.locale(), sessionId, true));
    }

    /**
     * 로그아웃한다. 로그인하지 않은 브라우저가 불러도 된다. 이 브라우저의 로그인 유지도 끊는다.
     */
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        MemberPrincipal principal = MemberSessions.current(request);
        suspendedAccess.clear(request);
        twoStepAccess.clear(request);
        transaction.executeWithoutResult(status -> {
            sessions.end(request, response);
            endKeepLoginHere(request, response, null, true);
            if (principal != null) {
                auditLog.record(AuditEntry.builder(MemberAuditAction.LOGOUT)
                        .actor(actor(principal.id()))
                        .target(MemberFeature.MEMBER_TYPE, principal.id())
                        .subjectRef(MemberFeature.subjectRef(principal.id()))
                        .build());
            }
        });
    }

    /**
     * 이 브라우저의 로그인 유지를 끊는다. 부른 쪽의 트랜잭션 안에서 부른다.
     *
     * @param keepSessionId
     *            끝내지 않을 세션. 없으면 {@code null}
     * @param clearCookie
     *            쿠키가 있으면 지울지(같은 응답에서 새 쿠키를 내려 줄 때는 거짓)
     */
    private void endKeepLoginHere(HttpServletRequest request, HttpServletResponse response,
            @Nullable Long keepSessionId, boolean clearCookie) {
        if (!keepLogins.present(request)) {
            return;
        }
        keepLogins.here(request)
                .ifPresent(here -> {
                    if (keepLogins.revoke(here.memberId(), here.id(), keepSessionId)) {
                        recordKeepLoginEnd(here.memberId(), here.id(), "this-device");
                    }
                });
        if (clearCookie) {
            keepLogins.clearCookie(response);
        }
    }

    private void recordKeepLoginEnd(long memberId, long keepLoginId, String scope) {
        auditLog.record(AuditEntry.builder(MemberAuditAction.KEEP_LOGIN_END)
                .actor(actor(memberId))
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId))
                .detail("scope", scope)
                .detail("keepLoginId", keepLoginId)
                .build());
        recordCredentialClose(memberId, CredentialClose.KEEP_LOGIN_END, Map.of("keepLoginId", keepLoginId));
    }

    // ---- 로그인 유지의 기기 목록 ----

    /** 로그인 유지를 끈 사이트에는 기기 목록이 없다: 목록·끊기 API는 404다. 남은 행은 정리 작업이 지운다. */
    private void requireKeepLoginEnabled() {
        if (!keepLogins.enabled()) {
            throw new NotFoundException();
        }
    }

    /**
     * 로그인 유지를 켠 기기의 목록(최근에 쓴 순서). 이 브라우저의 것에 표시가 붙는다.
     */
    public List<MemberDtos.MemberKeepLoginDevice> keepLoginDevices(MemberPrincipal principal,
            HttpServletRequest request) {
        requireKeepLoginEnabled();
        Long here = keepLogins.here(request)
                .filter(found -> found.memberId() == principal.id())
                .map(MemberKeepLogins.Here::id)
                .orElse(null);
        return keepLogins.list(principal.id())
                .stream()
                .map(device -> new MemberDtos.MemberKeepLoginDevice(device.id(), device.label(), device.createdAt(),
                        device.lastUsedAt(), device.expiresAt(), here != null && here == device.id()))
                .toList();
    }

    /**
     * 기기 하나의 로그인 유지를 끊는다. 그 기기의 세션도 끝난다. 이 브라우저의 것이면 지금 세션은 남기고 쿠키를 지운다.
     *
     * @throws NotFoundException
     *             그 회원의 기기가 아닐 때
     */
    public void endKeepLogin(MemberPrincipal principal, long id, HttpServletRequest request,
            HttpServletResponse response) {
        requireKeepLoginEnabled();
        boolean here = keepLogins.here(request)
                .filter(found -> found.memberId() == principal.id() && found.id() == id)
                .isPresent();
        transaction.executeWithoutResult(status -> {
            if (!keepLogins.revoke(principal.id(), id, principal.sessionId())) {
                throw new NotFoundException();
            }
            recordKeepLoginEnd(principal.id(), id, here ? "this-device" : "device");
        });
        if (here) {
            keepLogins.clearCookie(response);
        }
    }

    /**
     * 모든 기기의 로그인 유지를 끊는다("모두 끊기"). 그 기기들의 세션도 끝난다. 지금 세션은 남긴다.
     *
     * @return 끊은 기기 수
     */
    public int endAllKeepLogins(MemberPrincipal principal, HttpServletResponse response) {
        requireKeepLoginEnabled();
        Integer ended = transaction.execute(status -> {
            int count = keepLogins.revokeAll(principal.id(), principal.sessionId());
            if (count > 0) {
                auditLog.record(AuditEntry.builder(MemberAuditAction.KEEP_LOGIN_END)
                        .actor(actor(principal.id()))
                        .target(MemberFeature.MEMBER_TYPE, principal.id())
                        .subjectRef(MemberFeature.subjectRef(principal.id()))
                        .detail("scope", "all")
                        .detail("count", count)
                        .build());
                recordCredentialClose(principal.id(), CredentialClose.KEEP_LOGIN_END_ALL, Map.of());
            }
            return count;
        });
        keepLogins.clearCookie(response);
        return ended == null ? 0 : ended;
    }

    // ---- 재설정 ----

    /**
     * 재설정 링크를 그 주소로 보낸다. 활성 회원일 때만 보내고, 응답은 늘 같다.
     *
     * <p>
     * 주소의 모양과 메일 한도는 요청 안에서 보고(가입 여부와 관계없이 같다), 회원을 찾고 링크를 발급하는 일은 요청 처리 밖에서 한다: 링크를 발급할 때만 DB에 쓰므로 요청 안에서 하면 응답 시간으로
     * 가입 여부가 드러난다 (계정 존재 숨김).
     */
    public void requestPasswordReset(String rawEmail, @Nullable String ip) {
        String email = normalizeEmail(rawEmail);
        requireMailAllowed(email);
        Instant now = clock.instant();
        mails.outsideRequest("member.reset", () -> issuePasswordReset(email, ip, now));
    }

    private void issuePasswordReset(String email, @Nullable String ip, Instant now) {
        transaction.executeWithoutResult(status -> {
            Optional<MemberRow> found = members.findByEmail(email);
            if (found.isEmpty() || found.get()
                    .status() != MemberStatus.ACTIVE) {
                return;
            }
            MemberRow member = found.get();
            MemberTokens.Issued issued = tokens.issue(member.id(), MemberTokens.RESET, RESET_VALIDITY);
            auditLog.record(AuditEntry.builder(MemberAuditAction.PASSWORD_RESET_REQUEST)
                    .actor(AuditActor.system())
                    .target(MemberFeature.MEMBER_TYPE, member.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .build());
            mails.sendReset(email, member.locale(), issued, ip, now, sent -> discardUnsent(sent, issued));
        });
    }

    /**
     * 재설정 링크를 쓸 수 있는지 본다 (KWCAG 6.2.1): 화면이 새 비밀번호를 받기 전에 부른다. 토큰을 쓰지 않는다. 쓸 수 있는 조건은 {@link #resetPassword}와 같다(쓰지 않은
     * 토큰, 기한 안, 활성 회원). 토큰은 메일을 받은 사람만 알므로 계정이 있는지 드러나지 않는다.
     *
     * @throws NotFoundException
     *             쓸 수 없는 링크일 때(까닭을 나누지 않는다)
     */
    public MemberResetCheck checkPasswordReset(String token) {
        return tokens.peek(token, MemberTokens.RESET)
                .filter(peeked -> members.findById(peeked.memberId())
                        .map(member -> member.status() == MemberStatus.ACTIVE)
                        .orElse(false))
                .map(peeked -> new MemberResetCheck(peeked.expiresAt()))
                .orElseThrow(NotFoundException::new);
    }

    /**
     * 재설정 링크로 새 비밀번호를 정한다. 그 회원의 세션을 모두 끝내고 잠금을 푼다.
     *
     * <p>
     * 로그인 없이 메일 링크로 하는 재설정은 <b>계정을 되찾는 절차</b>다: 비밀번호를 얻었던 사람이 붙여 둔 것이 남지 않게, 연결된 소셜 계정과 패스키를 모두 해제하고 확인을 기다리는 이메일 변경을
     * 버린다. 해제한 사실은 안내 메일에 적는다. 로그인한 상태의 {@link #changePassword}는 로그인 수단을 해제하지 않는다. 2단계 로그인은 켜진 채로 두고 안내 메일에 적는다.
     *
     * @throws NotFoundException
     *             쓸 수 없는 링크일 때
     */
    public void resetPassword(String token, String password, @Nullable String ip) {
        if (password.length() > PasswordPolicy.MAX_LENGTH) {
            throw InvalidInputException.of("password", "kasl.member.password.too-long", PasswordPolicy.MAX_LENGTH);
        }
        Instant now = clock.instant();
        Boolean done = transaction.execute(status -> {
            Optional<Long> memberId = tokens.consume(token, MemberTokens.RESET);
            Optional<MemberRow> found = memberId.flatMap(members::findById);
            if (found.isEmpty() || found.get()
                    .status() != MemberStatus.ACTIVE) {
                return Boolean.FALSE;
            }
            MemberRow member = found.get();
            // 규칙을 어긴 비밀번호면 토큰을 쓴 것까지 되돌린다(같은 링크로 다시 시도할 수 있게).
            requirePassword(password, member.email(), "password");
            members.updatePassword(member.id(), hasher.hash(password), now);
            sessions.endAll(member.id(), null);
            MemberRepository.RemovedLoginMethods removed = members.clearLoginMethods(member.id());
            int emailChanges = members.deleteEmailChanges(member.id());
            auditLog.record(AuditEntry.builder(MemberAuditAction.PASSWORD_RESET)
                    .actor(actor(member.id()))
                    .target(MemberFeature.MEMBER_TYPE, member.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .detail("removedSocialLinks", removed.socialLinks())
                    .detail("removedPasskeys", removed.passkeys())
                    .detail("discardedEmailChanges", emailChanges)
                    .detail("twoStep", member.twoStep())
                    .build());
            recordCredentialClose(member.id(), CredentialClose.PASSWORD_RESET, Map.of());
            mails.passwordReset(member.email(), member.locale(), ip, now, removed.any(), member.twoStep());
            return Boolean.TRUE;
        });
        if (!Boolean.TRUE.equals(done)) {
            throw new NotFoundException();
        }
    }

    // ---- 내 정보 ----

    /**
     * 지금 로그인한 회원의 정보.
     */
    public MemberMe me(MemberPrincipal principal) {
        return toMe(require(principal), principal);
    }

    /**
     * 닉네임과 언어를 바꾼다.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 탭이나 기기에서 먼저 바꿨거나 버전을 보내지 않았을 때
     */
    public MemberMe updateProfile(MemberPrincipal principal, String rawNickname, @Nullable String rawLocale,
            @Nullable Long version) {
        MemberRow member = require(principal);
        // 쓰던 닉네임은 다시 보지 않는다: 사이트 이름이 나중에 같아져도 언어 같은 다른 칸을 바꿀 수 있어야 한다
        String nickname = rawNickname.strip()
                .equals(member.nickname()) ? member.nickname() : newNickname(rawNickname, member.id());
        String locale = rawLocale == null ? member.locale() : resolveLocale(rawLocale, locales.defaultLocale());
        Instant now = clock.instant();
        try {
            transaction.executeWithoutResult(status -> {
                if (version == null || !members.updateProfile(member.id(), nickname, locale, version, now)) {
                    throw new ConflictException();
                }
                auditLog.record(AuditEntry.builder(MemberAuditAction.PROFILE_UPDATE)
                        .actor(actor(member.id()))
                        .target(MemberFeature.MEMBER_TYPE, member.id())
                        .subjectRef(MemberFeature.subjectRef(member.id()))
                        .detail("fields", List.of("nickname", "locale"))
                        .build());
            });
        } catch (DuplicateKeyException e) {
            if (isNicknameDuplicate(e)) {
                throw nicknameTaken();
            }
            throw e;
        }
        return toMe(require(principal), principal);
    }

    /**
     * 비밀번호를 바꾼다. 이 브라우저 말고 다른 세션은 모두 끝내고 모든 기기의 로그인 유지를 끊으며, 확인을 기다리는 이메일 변경을 버린다. 연결한 소셜 계정과 패스키는 그대로 둔다.
     *
     * @throws InvalidInputException
     *             지금 비밀번호가 틀리거나, 새 비밀번호가 지금과 같거나 규칙을 어길 때
     * @throws SelfCheckLimitException
     *             이 세션에서 지금 비밀번호를 한도만큼 틀려 세션을 끝냈을 때
     */
    public void changePassword(MemberPrincipal principal, String currentPassword, String newPassword,
            @Nullable String ip) {
        MemberRow member = require(principal);
        requireCurrentPassword(member, principal, currentPassword, ip);
        if (newPassword.equals(currentPassword)) {
            // 바뀌지 않는데 바꿨다고 답하고 알림 메일을 보내면, 새어 나간 비밀번호를 그대로 두고 안심하게 된다
            throw InvalidInputException.of("newPassword", "kasl.member.error.password-same");
        }
        requirePassword(newPassword, member.email(), "newPassword");
        String hash = hasher.hash(newPassword);
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            members.updatePassword(member.id(), hash, now);
            sessions.endAll(member.id(), principal.sessionId());
            members.deleteEmailChanges(member.id());
            auditLog.record(AuditEntry.builder(MemberAuditAction.PASSWORD_CHANGE)
                    .actor(actor(member.id()))
                    .target(MemberFeature.MEMBER_TYPE, member.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .build());
            recordCredentialClose(member.id(), CredentialClose.PASSWORD_CHANGE, Map.of());
            mails.passwordChanged(member.email(), member.locale(), ip, now);
        });
    }

    /**
     * 선택 항목에 동의한다.
     */
    public MemberMe agreeConsent(MemberPrincipal principal, String item) {
        if (guardians.needsGuardian(principal.id())) {
            // 만 14세가 되기 전의 아동 회원: 보호자가 그 자리에서 본인인증으로 함께 동의한다
            throw new GuardianConsentRequiredException("kasl.member.error.guardian-consent-required-item");
        }
        transaction.executeWithoutResult(status -> {
            consents.agree(principal.id(), item);
            auditLog.record(AuditEntry.builder(MemberAuditAction.CONSENT_AGREE)
                    .actor(actor(principal.id()))
                    .target(MemberFeature.MEMBER_TYPE, principal.id())
                    .subjectRef(MemberFeature.subjectRef(principal.id()))
                    .detail("item", item)
                    .build());
        });
        return me(principal);
    }

    /**
     * 선택 항목의 동의를 철회한다. 언제든 할 수 있다.
     */
    public MemberMe withdrawConsent(MemberPrincipal principal, String item) {
        if (consents.withdrawalRequiresLeaving(item)) {
            // 회원이라는 사실 자체가 민감정보인 사이트: 동의를 거두면 회원으로 남을 근거가 없어 탈퇴로 안내한다
            throw new ConflictException("kasl.member.error.sensitive-membership-withdraw");
        }
        transaction.executeWithoutResult(status -> {
            // 회원 행을 먼저 잠그고 버전을 올린다. 다른 탭의 저장이 앞서면 그 값까지 아래에서 비우고, 뒤면 버전이 달라 거부된다. 비울 값이 아직 없어도 올린다:
            // 동의하던 때에 연 탭이 철회한 뒤에 민감정보를 처음 저장할 수 있다
            members.raiseVersion(principal.id(), clock.instant());
            if (!consents.withdraw(principal.id(), item)) {
                // 동의한 적이 없어 바뀐 것이 없다: 올린 버전도 되돌린다
                status.setRollbackOnly();
                return;
            }
            // 민감정보 동의를 철회하면 그 부가 정보의 민감정보 칸을 바로 비운다.
            extensions.clearSensitive(principal.id(), item);
            auditLog.record(AuditEntry.builder(MemberAuditAction.CONSENT_WITHDRAW)
                    .actor(actor(principal.id()))
                    .target(MemberFeature.MEMBER_TYPE, principal.id())
                    .subjectRef(MemberFeature.subjectRef(principal.id()))
                    .detail("item", item)
                    .build());
            // 복원 뒤에 철회가 되살아나지 않게 다시 적용 기록에 남긴다.
            replayLog.record(REPLAY_CONSENT_WITHDRAW, ReplayTarget.of(MemberFeature.MEMBER_TYPE, principal.id()),
                    Map.of("item", item));
        });
        return me(principal);
    }

    /**
     * 사이트 부가 정보 하나를 고친다. 민감정보 칸에 값을 넣으려면 그 동의 항목에 먼저 동의해야 한다.
     *
     * @throws NotFoundException
     *             그런 이름의 부가 정보가 없을 때
     * @throws InvalidInputException
     *             값이 검증을 통과하지 못하거나 동의 없는 민감정보일 때
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 탭이나 기기에서 먼저 바꿨거나 버전을 보내지 않았을 때, 저장된 값을 읽지 못해 덮어쓸 수 없을 때
     */
    public MemberMe updateExtension(MemberPrincipal principal, String key, JsonNode body, @Nullable Long version) {
        MemberRow member = require(principal);
        // 잘못된 입력은 회원 행을 잠그기 전에 거부한다
        extensions.parseOne(key, body, item -> consents.agreedToCurrent(member.id(), item));
        transaction.executeWithoutResult(status -> {
            if (version == null || !members.advanceVersion(member.id(), version, clock.instant())) {
                throw new ConflictException();
            }
            // 동의는 회원 행을 잠근 지금 다시 확인한다: 위에서 확인한 뒤에 철회했으면 민감정보를 저장하지 않는다
            Record value = extensions.parseOne(key, body, item -> consents.agreedToCurrent(member.id(), item));
            extensions.requireReadable(member.id(), key);
            extensions.store(member.id(), Map.of(key, value));
            auditLog.record(AuditEntry.builder(MemberAuditAction.PROFILE_UPDATE)
                    .actor(actor(member.id()))
                    .target(MemberFeature.MEMBER_TYPE, member.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .detail("fields", List.of("extensions." + key))
                    .build());
        });
        return me(principal);
    }

    /**
     * 지금 시행 중인 처리방침을 확인했다고 적는다. 시행 중인 처리방침이 없으면 확인할 것이 없으므로 전에 확인한 버전을 그대로 두고 감사 기록도 남기지 않는다.
     */
    public MemberMe acknowledgePolicy(MemberPrincipal principal) {
        String current = policyVersions.current();
        if (current == null) {
            return me(principal);
        }
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            members.setPolicyVersion(principal.id(), current, now);
            auditLog.record(AuditEntry.builder(MemberAuditAction.POLICY_ACKNOWLEDGE)
                    .actor(actor(principal.id()))
                    .target(MemberFeature.MEMBER_TYPE, principal.id())
                    .subjectRef(MemberFeature.subjectRef(principal.id()))
                    .detail("policyVersion", current)
                    .build());
        });
        return me(principal);
    }

    /**
     * 바뀐 이용약관에 다시 동의한다. 화면이 보여 준 버전이 지금 시행 중인 버전일 때만 적는다.
     *
     * @param version
     *            화면이 보여 주고 동의받은 버전 번호
     * @throws TermsRequiredException
     *             시행 중인 이용약관이 없을 때
     * @throws TermsChangedException
     *             화면을 연 뒤에 새 버전이 시행됐을 때
     */
    public MemberMe agreeTerms(MemberPrincipal principal, int version) {
        MemberRow member = require(principal);
        transaction.executeWithoutResult(status -> {
            int agreed = termsAgreements.require(version);
            // 시각은 잠근 뒤에 잰다: 겹친 취소가 먼저 끝났으면 이 동의가 그 뒤의 것이어야 복원 뒤 다시 적용이 취소하지 않는다
            members.lock(member.id());
            Instant now = clock.instant();
            if (members.agreeTerms(member.id(), agreed, now)) {
                auditLog.record(AuditEntry.builder(MemberAuditAction.TERMS_AGREE)
                        .actor(actor(member.id()))
                        .target(MemberFeature.MEMBER_TYPE, member.id())
                        .subjectRef(MemberFeature.subjectRef(member.id()))
                        .detail("termsVersion", agreed)
                        .build());
            }
        });
        return me(principal);
    }

    /**
     * 탈퇴한다. 계정과 딸린 정보를 바로 파기하고 쿠키를 지운다.
     *
     * @param confirmed
     *            본인임을 확인한 것({@link MemberSecondChecks#confirmIdentity})
     * @throws SecondCheckRequiredException
     *             비밀번호만 확인한 사이에 2단계 로그인을 켰을 때
     */
    public void withdraw(MemberSecondChecks.Confirmed confirmed, MemberContentChoice choice,
            HttpServletRequest request, HttpServletResponse response) {
        MemberRow member = confirmed.member();
        transaction.executeWithoutResult(status -> {
            if (lockedMember(member.id()).filter(confirmed::enoughFor)
                    .isEmpty()) {
                throw new SecondCheckRequiredException();
            }
            auditLog.record(withdrawal(member.id(), choice).build());
            withdrawals.destroy(member.id(), choice);
            sessions.end(request, response);
        });
    }

    /**
     * 이용이 정지된 회원이 탈퇴한다. 본인 탈퇴({@link #withdraw})와 같은 파기 경로라 신고 처리 중인 글의 보관, 자동 삭제 보류, 복원 뒤 다시 적용이 같다. 본인 확인은 표를 준 로그인이
     * 했다.
     *
     * @throws ConflictException
     *             그 사이 정지가 풀렸을 때
     */
    public void withdrawSuspended(long memberId, MemberContentChoice choice, HttpServletRequest request) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            MemberRow member = members.lockSuspended(memberId)
                    .orElseThrow(ConflictException::new);
            auditLog.record(withdrawal(memberId, choice)
                    .detail("whileSuspended", true)
                    .detail("suspendedDays", MemberTerminations.suspendedDays(member, now))
                    .build());
            withdrawals.destroy(memberId, choice);
        });
        suspendedAccess.clear(request);
    }

    /** 본인 탈퇴의 감사 기록. 선택과 관계없이 남는 것이 있으면 기능의 이름과 건수를 함께 남긴다: 선택 값만으로는 무엇이 남았는지 알 수 없다. */
    private AuditEntry.Builder withdrawal(long memberId, MemberContentChoice choice) {
        AuditEntry.Builder entry = AuditEntry.builder(MemberAuditAction.WITHDRAW)
                .actor(actor(memberId))
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId))
                .detail("contentChoice", choice.name());
        Map<String, Long> kept = withdrawalNotices.kept(memberId);
        return kept.isEmpty() ? entry : entry.detail("keptRegardless", kept);
    }

    // ---- 다시 적용 ----

    /**
     * 다시 적용: 동의 철회.
     *
     * @return 철회한 동의나 비운 민감정보 칸이 있었으면 참
     */
    public boolean withdrawConsentForReplay(long memberId, String item) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            members.raiseVersion(memberId, clock.instant());
            boolean withdrawn = consents.withdraw(memberId, item);
            // 동의가 이미 철회돼 있어도 민감정보 칸이 남아 있으면 비운다(여러 번 실행해도 결과가 같다).
            boolean cleared = extensions.clearSensitive(memberId, item);
            return withdrawn || cleared;
        }));
    }

    /**
     * 로그인 수단의 닫는 변경을 다시 적용 기록에 남긴다. 변경과 같은 트랜잭션 안에서 부른다.
     *
     * <p>
     * 기록에는 회원의 id와 무엇을 닫았는지만 넣는다. 이메일, 닉네임, 소셜 계정의 식별자, 패스키의 이름은 넣지 않는다(기록에 정보주체를 식별하는 값을 두지 않는다).
     *
     * @param detail
     *            다시 적용에 필요한 값: 패스키 삭제의 {@code passkeyId}와 로그인 유지 하나를 끊은 것의 {@code keepLoginId}(DB의 id), 소셜 해제의
     *            {@code provider}(제공자 이름). 없으면 빈 맵
     */
    void recordCredentialClose(long memberId, CredentialClose method, Map<String, Object> detail) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", method.name());
        payload.putAll(detail);
        replayLog.record(REPLAY_CREDENTIAL_CLOSE, ReplayTarget.of(MemberFeature.MEMBER_TYPE, memberId), payload);
    }

    /**
     * 다시 적용: 로그인 수단의 닫는 변경. 여러 번 실행해도 결과가 같다.
     *
     * @param payload
     *            기록의 값({@code method}와 그에 딸린 값)
     * @param at
     *            기록한 시각
     */
    public CredentialReplayOutcome closeCredentialForReplay(long memberId, Map<String, ?> payload, Instant at) {
        CredentialClose method;
        try {
            method = CredentialClose.valueOf(String.valueOf(payload.get("method")));
        } catch (IllegalArgumentException e) {
            return CredentialReplayOutcome.UNREADABLE;
        }
        Instant now = clock.instant();
        CredentialReplayOutcome outcome = transaction.execute(status -> {
            Optional<MemberRow> found = members.findById(memberId);
            if (found.isEmpty()) {
                return CredentialReplayOutcome.NOTHING;
            }
            MemberRow member = found.get();
            return switch (method) {
                case PASSWORD_CHANGE -> closePassword(member, false, now);
                case PASSWORD_RESET -> closePassword(member, true, now);
                case PASSKEY_DELETE -> payload.get("passkeyId") instanceof Number passkeyId
                        ? closed(members.deletePasskey(memberId, passkeyId.longValue()), memberId)
                        : CredentialReplayOutcome.UNREADABLE;
                case SOCIAL_UNLINK -> payload.get("provider") instanceof String provider
                        ? closed(members.deleteSocialLink(memberId, provider), memberId)
                        : CredentialReplayOutcome.UNREADABLE;
                case EMAIL_CHANGE -> {
                    members.changeStatus(memberId, MemberStatus.ACTIVE, MemberStatus.SUSPENDED, null, now);
                    // 백업에 이미 정지로 남아 있던 회원에게도 표시한다: 되살아난 옛 주소로 탈퇴·삭제를 열지 않는다
                    if (!members.markIdentityCheck(memberId)) {
                        yield CredentialReplayOutcome.NOTHING;
                    }
                    closeSessions(memberId);
                    yield CredentialReplayOutcome.SUSPENDED;
                }
                case KEEP_LOGIN_END -> payload.get("keepLoginId") instanceof Number keepLoginId
                        ? (keepLogins.revoke(memberId, keepLoginId.longValue(), null)
                                ? CredentialReplayOutcome.APPLIED
                                : CredentialReplayOutcome.NOTHING)
                        : CredentialReplayOutcome.UNREADABLE;
                case KEEP_LOGIN_END_ALL -> keepLogins.revokeAll(memberId, null) > 0
                        ? CredentialReplayOutcome.APPLIED
                        : CredentialReplayOutcome.NOTHING;
                case TWO_STEP_ENABLE -> {
                    boolean enabled = members.setTwoStep(memberId, at, now);
                    // 백업에 이미 켜져 있던 회원(껐다가 백업 뒤에 다시 켠 경우)도 켜기 전의 로그인 유지는 끊는다
                    boolean ended = keepLogins.revokeAll(memberId, null) > 0;
                    closeSessions(memberId);
                    yield enabled || ended ? CredentialReplayOutcome.APPLIED : CredentialReplayOutcome.NOTHING;
                }
            };
        });
        return outcome == null ? CredentialReplayOutcome.NOTHING : outcome;
    }

    private CredentialReplayOutcome closePassword(MemberRow member, boolean clearLoginMethods, Instant now) {
        boolean changed = member.passwordHash() != null;
        if (changed) {
            members.clearPassword(member.id(), now);
            // 앱이 일반 모드로 돌기 시작하면 재설정 링크가 든 안내를 보낸다. 다시 적용은 서버 명령으로 돌고 그때는 사이트가 아직 닫혀 있다.
            members.addResetNotice(member.id(), now);
        }
        if (clearLoginMethods) {
            changed = members.clearLoginMethods(member.id())
                    .any() || changed;
        }
        if (!changed) {
            return CredentialReplayOutcome.NOTHING;
        }
        closeSessions(member.id());
        return CredentialReplayOutcome.APPLIED;
    }

    private CredentialReplayOutcome closed(boolean deleted, long memberId) {
        if (!deleted) {
            return CredentialReplayOutcome.NOTHING;
        }
        closeSessions(memberId);
        return CredentialReplayOutcome.APPLIED;
    }

    /** 닫은 로그인 수단으로 열었을 수 있는 세션, 이미 보낸 재설정 링크와 인증 코드를 모두 버린다. */
    private void closeSessions(long memberId) {
        sessions.endAll(memberId, null);
        tokens.discard(memberId, MemberTokens.RESET);
        members.deleteEmailChanges(memberId);
    }

    /**
     * 복원 뒤 다시 적용이 되살아난 비밀번호를 지운 회원에게 재설정 링크가 든 안내를 보낸다. 예약 작업이 앱의 일반 모드에서 부른다.
     *
     * <p>
     * 링크는 보통의 재설정 링크와 같다(30분, 한 번, 그 회원의 앞 링크는 무효). 주소마다의 메일 한도도 같이 센다: 한도에 걸리면 이번 안내는 보내지 않는다(회원은 로그인 화면의 "비밀번호를
     * 잊었습니다"로 직접 받는다). 그사이 비밀번호를 다시 정했거나 활성이 아니면 보내지 않는다. 한 회원에 한 번만 보낸다.
     *
     * @return 보낸 안내의 수
     */
    public int sendResetNotices() {
        int sent = 0;
        for (long memberId : members.resetNoticeIds(100)) {
            Boolean done = transaction.execute(status -> {
                if (!members.takeResetNotice(memberId)) {
                    return Boolean.FALSE;
                }
                Optional<MemberRow> found = members.findById(memberId)
                        .filter(member -> member.status() == MemberStatus.ACTIVE && member.passwordHash() == null);
                if (found.isEmpty()) {
                    return Boolean.FALSE;
                }
                MemberRow member = found.get();
                try {
                    requireMailAllowed(member.email());
                } catch (MailThrottledException e) {
                    return Boolean.FALSE;
                }
                MemberTokens.Issued issued = tokens.issue(member.id(), MemberTokens.RESET, RESET_VALIDITY);
                auditLog.record(AuditEntry.builder(MemberAuditAction.PASSWORD_RESET_REQUEST)
                        .actor(AuditActor.system())
                        .target(MemberFeature.MEMBER_TYPE, member.id())
                        .subjectRef(MemberFeature.subjectRef(member.id()))
                        .detail("reason", "replay-notice")
                        .build());
                mails.sendReplayReset(member.email(), member.locale(), issued, sentOk -> discardUnsent(sentOk, issued));
                return Boolean.TRUE;
            });
            if (Boolean.TRUE.equals(done)) {
                sent++;
            }
        }
        return sent;
    }

    // ---- 모듈 안의 다른 서비스가 쓰는 본인 확인 ----

    /**
     * 로그인한 회원을 읽고 지금 비밀번호를 확인한다. 틀리면 이 세션의 본인 확인 시도로 센다(로그인 잠금과 따로).
     *
     * @param ip
     *            요청의 IP(한도에 닿아 세션을 끝냈다는 알림에 적는다). 모르면 {@code null}
     * @throws InvalidInputException
     *             비밀번호가 틀릴 때({@code currentPassword})
     * @throws SelfCheckLimitException
     *             한도만큼 틀려 이 세션을 끝냈을 때
     */
    MemberRow requireWithPassword(MemberPrincipal principal, String password, @Nullable String ip) {
        MemberRow member = require(principal);
        requireCurrentPassword(member, principal, password, ip);
        return member;
    }

    /**
     * 로그인 수단이 바뀌었다고 본인에게 알린다. 부른 쪽의 트랜잭션 안에서 쓴다: 변경과 알림이 함께 남는다.
     *
     * @param name
     *            문구의 이름({@link MemberMails#loginMethodChanged})
     * @param subject
     *            무엇이 바뀌었는지(소셜 제공자의 이름). 없으면 {@code null}
     */
    void notifyLoginMethodChanged(long memberId, String name, @Nullable String subject, @Nullable String ip) {
        members.findById(memberId)
                .ifPresent(member -> mails.loginMethodChanged(member.email(), member.locale(), name, subject, ip, clock
                        .instant()));
    }

    // ---- 내부 ----

    /**
     * 활성 회원의 행을 잠그고 지금 값을 읽는다. 부른 쪽의 트랜잭션 안에서 쓴다: 2단계 로그인을 켜는 일과 겹치면 그 커밋을 기다렸다가 바뀐 값을 읽는다.
     */
    Optional<MemberRow> lockedMember(long memberId) {
        members.lock(memberId);
        return members.findById(memberId)
                .filter(member -> member.status() == MemberStatus.ACTIVE);
    }

    /** 로그인한 회원의 지금 행. 활성이 아니면 {@link ForbiddenException}. */
    MemberRow requireActive(MemberPrincipal principal) {
        return require(principal);
    }

    private MemberRow require(MemberPrincipal principal) {
        return members.findById(principal.id())
                .filter(member -> member.status() == MemberStatus.ACTIVE)
                .orElseThrow(ForbiddenException::new);
    }

    private MemberMe toMe(MemberRow member, MemberPrincipal session) {
        Locale locale = mails.locale(member.locale());
        String current = policyVersions.current();
        MemberExtensions.Stored extra = extensions.read(member.id());
        return new MemberMe(member.id(), member.email(), member.nickname(), member.locale(), member.status(),
                member.createdAt(), member.lastLoginAt(), consents.states(member.id(), locale), extra.values(),
                extra.unreadable(),
                new MemberPolicyState(member.policyVersion(), current, policyVersions
                        .reconsentRequired(member.policyVersion())),
                termsState(member),
                sessionState(session), guardians.child(member.id())
                        .orElse(null),
                new MemberTwoStepState(member.twoStep(), member.twoStepEnabledAt()), member.version());
    }

    private MemberTermsState termsState(MemberRow member) {
        Optional<PolicyDocument> current = termsAgreements.current();
        return new MemberTermsState(current.map(PolicyDocument::version)
                .orElse(null),
                current.map(PolicyDocument::effectiveFrom)
                        .orElse(null),
                member.termsVersion(), member.termsAgreedAt(), termsAgreements.agreementRequired(member
                        .termsVersion()),
                termsAgreements.upcomingAdverse()
                        .map(upcoming -> new MemberTermsUpcoming(upcoming.version(), Objects.requireNonNull(upcoming
                                .effectiveFrom())))
                        .orElse(null),
                members.pastTerms(member.id()));
    }

    /**
     * 세션의 시각 값.
     */
    MemberSessionState sessionState(MemberPrincipal session) {
        return new MemberSessionState(clock.instant(), session.idleExpiresAt(), session.maxExpiresAt(), session
                .keepLogin());
    }

    /**
     * 만 14세 미만인지 보고 받을 수 없으면 막는다. 생년월일은 받지 않고 "만 14세 이상인지"만 묻는다. 막으면 아무것도 저장하지 않는다.
     *
     * @param guardianAllowed
     *            이 가입 경로가 법정대리인 동의를 받을 수 있는지(초대 가입은 받지 않는다)
     * @return 만 14세 미만이고 법정대리인 동의로 가입하면 참
     */
    private boolean requireAge(Boolean ageOver14, boolean guardianAllowed) {
        if (Boolean.TRUE.equals(ageOver14)) {
            return false;
        }
        if (properties.under14() == Under14Policy.BLOCK) {
            throw new Under14Exception();
        }
        if (!guardianAllowed) {
            throw new Under14Exception("kasl.member.error.under-14-invite");
        }
        guardians.requireAvailable();
        return true;
    }

    private void requirePassword(String password, String email, String field) {
        Optional<PasswordPolicy.Violation> violation = passwordPolicy.check(password, email);
        if (violation.isPresent()) {
            throw InvalidInputException.of(field, violation.get()
                    .messageKey(),
                    violation.get()
                            .argument());
        }
    }

    /**
     * 로그인한 세션에서의 본인 확인: 지금 비밀번호를 비교한다. <b>로그인 잠금과 따로 센다</b>: 로그인 잠금(주소만 알면 남이 로그인 화면에서 걸 수 있다)을 보지 않고, 여기서 틀린 것도 로그인 실패
     * 횟수에 넣지 않는다. 세는 단위는 이 세션이다: 해시를 비교하기 전에 세션 행의 시도 하나를 예약하고({@link MemberSessions#reserveSelfCheck}, 같은 세션의 동시 요청도
     * 한도만큼만 비교한다), 맞히면 지우고, 한도 번째 시도가 틀리면 이 세션(과 거기에 묶인 로그인 유지)을 끝낸다. 세션을 훔친 사람이 비밀번호를 맞혀 볼 수 있는 횟수는 세션마다
     * {@value MemberSessions#SELF_CHECK_LIMIT}번이고, 새 세션을 열려면 로그인(그쪽의 잠금)을 거쳐야 한다.
     *
     * @throws InvalidInputException
     *             비밀번호가 틀릴 때({@code currentPassword})
     * @throws SelfCheckLimitException
     *             한도만큼 틀려 이 세션을 끝냈을 때
     */
    private void requireCurrentPassword(MemberRow member, MemberPrincipal principal, String password,
            @Nullable String ip) {
        long sessionId = principal.sessionId();
        OptionalInt attempt = transaction.execute(status -> sessions.reserveSelfCheck(sessionId, member.id()));
        if (attempt == null || attempt.isEmpty()) {
            // 한도를 다 쓴 세션(동시에 온 요청이 먼저 예약했다)이거나 그사이 끝난 세션: 비교하지 않고 세션을 끝낸다
            transaction.executeWithoutResult(status -> {
                auditLog.record(failure(member.id(), "self-check-limit"));
                endSelfCheckSession(member, sessionId, ip);
            });
            throw new SelfCheckLimitException();
        }
        if (password.length() <= PasswordPolicy.MAX_LENGTH && hasher.matches(password, member.passwordHash())) {
            transaction.executeWithoutResult(status -> sessions.clearSelfChecks(sessionId));
            return;
        }
        boolean exhausted = attempt.getAsInt() >= MemberSessions.SELF_CHECK_LIMIT;
        transaction.executeWithoutResult(status -> {
            auditLog.record(failure(member.id(), "bad-current-password"));
            if (exhausted) {
                endSelfCheckSession(member, sessionId, ip);
            }
        });
        if (exhausted) {
            throw new SelfCheckLimitException();
        }
        throw InvalidInputException.of("currentPassword", "kasl.member.error.current-password");
    }

    /**
     * 본인 확인 한도에 닿은 세션을 끝낸다. 부른 쪽의 트랜잭션 안에서 부른다. 세션을 실제로 끝낸 요청만 기록하고 본인에게 알린다(동시에 온 요청이 여러 번 알리지 않게). 그 세션에 묶인 로그인 유지도
     * 끊는다(다시 적용 기록에 남긴다). 다른 기기의 세션과 로그인 유지, 로그인 잠금은 건드리지 않는다.
     */
    private void endSelfCheckSession(MemberRow member, long sessionId, @Nullable String ip) {
        for (long keepLoginId : keepLogins.revokeOfSession(member.id(), sessionId)) {
            recordKeepLoginEnd(member.id(), keepLoginId, "self-check-limit");
        }
        if (!sessions.endOne(sessionId, member.id())) {
            return;
        }
        auditLog.record(AuditEntry.builder(MemberAuditAction.SELF_CHECK_LIMIT)
                .actor(actor(member.id()))
                .target(MemberFeature.MEMBER_TYPE, member.id())
                .subjectRef(MemberFeature.subjectRef(member.id()))
                .detail("limit", MemberSessions.SELF_CHECK_LIMIT)
                .build());
        mails.loginMethodChanged(member.email(), member.locale(), "self-check-limit", null, ip, clock.instant());
    }

    private String resolveLocale(@Nullable String requested, Locale fallback) {
        if (requested == null || requested.isBlank()) {
            return fallback.toLanguageTag();
        }
        return locales.find(requested)
                .orElseThrow(() -> InvalidInputException.of("locale", "kasl.member.error.locale-invalid"))
                .toLanguageTag();
    }

    void requireMailAllowed(String email) {
        requireMailAllowed(email, MAIL_POLICY, MAIL_DAILY_POLICY);
    }

    /** 2단계 로그인 코드를 그 주소로 더 보낼 수 있는지 보고 센다. 다른 메일의 한도와 서로 영향을 주지 않는다. */
    void requireTwoStepMailAllowed(String email) {
        requireMailAllowed(email, TWO_STEP_MAIL_POLICY, TWO_STEP_MAIL_DAILY_POLICY);
    }

    private void requireMailAllowed(String email, RateLimitPolicy hourlyPolicy, RateLimitPolicy dailyPolicy) {
        String key = mailLimitKey(email);
        // 하루 한도는 먼저 보기만 하고, 한 시간 한도를 통과한 요청만 센다: 한 시간 한도에 걸린 요청이 하루 한도를 쓰지 않게 한다
        boolean daily = rateLimiter.peek(dailyPolicy, key)
                .allowed();
        if (!daily || !rateLimiter.hit(hourlyPolicy, key)
                .allowed()
                || !rateLimiter.hit(dailyPolicy, key)
                        .allowed()) {
            throw new MailThrottledException();
        }
    }

    /** 주소마다의 메일 한도의 키: 주소가 아니라 정규화한 주소의 키 있는 해시다(횟수 제한 표와 감사 로그에 주소가 남지 않게). */
    String mailLimitKey(String email) {
        return mailLimitKeys.of(email);
    }

    private void discardUnsent(boolean sent, MemberTokens.Issued issued) {
        if (!sent) {
            // 보내지 못한 링크의 토큰은 버린다. 받지 못한 사람은 다시 요청한다.
            transaction.executeWithoutResult(status -> tokens.discard(issued));
        }
    }

    private void recordFailure(@Nullable Long memberId, String reason) {
        transaction.executeWithoutResult(status -> auditLog.record(failure(memberId, reason)));
    }

    private static AuditEntry failure(@Nullable Long memberId, String reason) {
        AuditEntry.Builder builder = AuditEntry.builder(MemberAuditAction.LOGIN_FAILURE)
                .detail("reason", reason);
        if (memberId != null) {
            builder.actor(actor(memberId))
                    .target(MemberFeature.MEMBER_TYPE, memberId)
                    .subjectRef(MemberFeature.subjectRef(memberId));
        }
        return builder.build();
    }
}
