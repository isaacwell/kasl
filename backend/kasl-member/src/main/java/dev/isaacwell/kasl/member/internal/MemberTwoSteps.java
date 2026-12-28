package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeExtension;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberMe;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepCode;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberTwoStepStatus;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExpiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExtensionLimitException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeInvalidException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.LoginFailedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TwoStepExpiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TwoStepLockedException;
import dev.isaacwell.kasl.member.internal.MemberTwoStepAccess.TwoStepTicket;
import dev.isaacwell.kasl.member.internal.MemberTwoStepAccess.Waiting;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 회원의 2단계 로그인: 두 번째 확인(등록한 패스키나 지금 이메일로 받은 6자리 인증 코드)과, 회원이 스스로 켜고 끄는 일.
 *
 * <ul>
 * <li><b>첫 확인</b>은 {@link MemberAccounts#login}과 소셜 로그인이 하고, 세션 대신 표({@link MemberTwoStepAccess})를 둔다. 여기서는 그 표가 있는
 * 브라우저만 받는다.
 * <li><b>인증 코드</b>는 화면이 요청할 때만 보낸다. 회원마다 사용할 수 있는 코드가 하나라 브라우저를 여러 개 열어도 맞혀 볼 수 있는 횟수가 늘지 않는다. 코드 하나를 한도만큼 틀리면 두 번째 확인과
 * 비밀번호 로그인을 잠그고 본인에게 알린다. 두 번째 확인은 이 잠금만 본다: 로그인 화면에서 비밀번호를 틀려 걸린 잠금은 주소만 알면 남이 걸 수 있다.
 * <li><b>잠그는 순서</b>는 늘 회원 행 다음에 코드 행이다. 비밀번호 재설정·변경, 정지도 같은 순서라 서로 기다리다 막히지 않는다.
 * <li><b>켜고 끄기</b>는 지금 비밀번호와 {@link MemberSecondChecks}를 함께 확인한다.
 * </ul>
 */
public class MemberTwoSteps {

    /** 이메일 인증 코드로 하는 두 번째 확인의 이름. */
    static final String EMAIL_CODE = "email-code";

    private final MemberAccounts accounts;

    private final MemberRepository members;

    private final MemberEmailCodes codes;

    private final MemberTwoStepAccess access;

    private final MemberPasskeys passkeys;

    private final MemberSecondChecks secondChecks;

    private final MemberSessions sessions;

    private final MemberKeepLogins keepLogins;

    private final MemberMails mails;

    private final AuditLog auditLog;

    private final MemberProperties properties;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param accounts
     *            회원 서비스(세션 시작, 지금 비밀번호 확인, 메일 한도)
     * @param members
     *            회원 저장소
     * @param codes
     *            이메일 인증 코드
     * @param access
     *            두 번째 확인을 기다리는 표
     * @param passkeys
     *            패스키
     * @param secondChecks
     *            켜고 끄기 전의 확인, 코드의 연장과 기록
     * @param sessions
     *            회원 세션
     * @param keepLogins
     *            로그인 유지
     * @param mails
     *            메일
     * @param auditLog
     *            감사 로그
     * @param properties
     *            설정(로그인 잠금)
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberTwoSteps(MemberAccounts accounts, MemberRepository members, MemberEmailCodes codes,
            MemberTwoStepAccess access, MemberPasskeys passkeys, MemberSecondChecks secondChecks,
            MemberSessions sessions, MemberKeepLogins keepLogins, MemberMails mails, AuditLog auditLog,
            MemberProperties properties, TransactionTemplate transaction,
            Clock clock) {
        this.accounts = accounts;
        this.members = members;
        this.codes = codes;
        this.access = access;
        this.passkeys = passkeys;
        this.secondChecks = secondChecks;
        this.sessions = sessions;
        this.keepLogins = keepLogins;
        this.mails = mails;
        this.auditLog = auditLog;
        this.properties = properties;
        this.transaction = transaction;
        this.clock = clock;
    }

    // ---- 로그인의 두 번째 확인 ----

    /**
     * 이 브라우저가 두 번째 확인을 기다리는 중이면 그 상태. 새로 고친 화면이 코드를 다시 보내지 않고 이어 간다.
     */
    public Optional<MemberTwoStepStatus> status(HttpServletRequest request) {
        Instant now = clock.instant();
        return access.peek(request)
                .map(waiting -> {
                    MemberRow member = waiting.member();
                    MemberTwoStepCode code = codes.existingBinding(request)
                            .flatMap(binding -> codes.codeClock(binding, MemberEmailCodes.Purpose.LOGIN, member.id(),
                                    member.email()))
                            .map(clockNow -> code(member, clockNow, now))
                            .orElse(null);
                    return new MemberTwoStepStatus(waiting.ticket()
                            .firstStep()
                            .startsWith(MemberAccounts.METHOD_SOCIAL_PREFIX)
                                    ? "social"
                                    : MemberAccounts.METHOD_PASSWORD,
                            accounts.twoStepMethods(member.id()), Duration.between(now, waiting.ticket()
                                    .expiresAt())
                                    .toSeconds(),
                            code);
                });
    }

    private static MemberTwoStepCode code(MemberRow member, MemberEmailCodes.Extension clockNow, Instant now) {
        MemberCodeExtension extension = MemberAccounts.extensionResult(clockNow, now);
        return new MemberTwoStepCode(MemberAdminService.mask(member.email()), extension.expiresInSeconds(), extension
                .extensionsLeft());
    }

    /**
     * 회원의 지금 이메일로 로그인 코드를 보낸다. 그 회원의 앞 코드는 다른 브라우저의 것까지 쓸 수 없게 된다.
     *
     * @return 가린 주소와 코드의 기한. 소셜 계정만 확인한 사람에게 주소 전체를 알려 주지 않는다
     * @throws MemberExceptions.MailThrottledException
     *             그 주소로 가는 2단계 로그인 코드의 한도를 넘었을 때. 표는 남는다
     */
    public MemberTwoStepCode sendCode(HttpServletRequest request, @Nullable String ip) {
        MemberRow member = access.require(request)
                .member();
        accounts.requireTwoStepMailAllowed(member.email());
        String binding = codes.binding(request);
        Instant now = clock.instant();
        MemberEmailCodes.Issued issued = transaction.execute(status -> {
            // 두 브라우저가 동시에 요청해도 코드가 하나만 남게 회원 행을 잠근다
            members.lock(member.id());
            if (members.findById(member.id())
                    .filter(current -> current.email()
                            .equals(member.email()) && !current.twoStepLockedAt(now))
                    .isEmpty()) {
                throw new TwoStepExpiredException();
            }
            codes.discardOf(member.id(), MemberEmailCodes.Purpose.LOGIN);
            MemberEmailCodes.Issued created = codes.issue(binding, MemberEmailCodes.Purpose.LOGIN, member.id(), member
                    .email(), member.locale());
            secondChecks.recordCodeSend(member.id(), "login");
            mails.sendLoginCode(member.email(), member.locale(), created, ip, now,
                    sent -> secondChecks.discardUnsent(sent, created));
            return created;
        });
        if (issued == null) {
            throw new TwoStepExpiredException();
        }
        return new MemberTwoStepCode(MemberAdminService.mask(member.email()), Duration.between(now, issued.expiresAt())
                .toSeconds(), MemberEmailCodes.MAX_EXTENSIONS);
    }

    /**
     * 로그인 코드의 기한을 늘린다 (KWCAG 6.2.1). 같은 코드다.
     *
     * @throws CodeExpiredException
     *             이 브라우저에 쓸 수 있는 코드가 없을 때
     * @throws CodeExtensionLimitException
     *             그 코드를 더 연장할 수 없을 때
     */
    public MemberCodeExtension extendCode(HttpServletRequest request) {
        return secondChecks.extend(access.require(request)
                .member()
                .id(), MemberEmailCodes.Purpose.LOGIN, request);
    }

    /**
     * 메일로 받은 코드로 두 번째 확인을 하고 로그인한다.
     *
     * @throws CodeInvalidException
     *             코드가 틀렸을 때(남은 입력 수가 실린다)
     * @throws CodeExpiredException
     *             이 브라우저에 쓸 수 있는 코드가 없을 때
     * @throws TwoStepLockedException
     *             그 코드를 한도만큼 틀려 두 번째 확인을 잠갔을 때
     * @throws TwoStepExpiredException
     *             그사이 비밀번호, 이메일이나 연결한 소셜 계정이 바뀌었을 때
     * @throws MemberExceptions.MemberNotActiveException
     *             활성 상태가 아닐 때
     */
    public MemberMe verifyCode(String code, HttpServletRequest request, HttpServletResponse response,
            @Nullable String ip) {
        Waiting waiting = access.require(request);
        long memberId = waiting.member()
                .id();
        String binding = codes.existingBinding(request)
                .orElseThrow(CodeExpiredException::new);
        // 틀린 횟수와 잠금은 이 트랜잭션에서 커밋하고, 실패는 그 뒤에 예외로 알린다(예외가 되돌리지 않게)
        CodeCheck check = transaction.execute(status -> checkLoginCode(memberId, binding, code, ip));
        if (check == null) {
            throw new CodeExpiredException();
        }
        Instant lockedUntil = check.lockedUntil();
        if (lockedUntil != null) {
            access.clear(request);
            throw MemberTwoStepAccess.locked(lockedUntil, clock.instant());
        }
        String email = check.email();
        if (check.attemptsLeft() > 0) {
            throw new CodeInvalidException(check.attemptsLeft());
        }
        if (email == null) {
            throw new CodeExpiredException();
        }
        return finish(waiting.ticket(), EMAIL_CODE, () -> members.findById(memberId)
                .filter(current -> current.email()
                        .equals(email) && !current.twoStepLockedAt(clock.instant()))
                .isPresent(), request, response, ip);
    }

    /**
     * 로그인 코드를 비교한 결과.
     *
     * @param email
     *            맞혔을 때 코드를 보낸 주소
     * @param attemptsLeft
     *            틀렸을 때 남은 입력 수. 그 밖에는 0
     * @param lockedUntil
     *            두 번째 확인이 잠겼으면 풀리는 시각
     */
    private record CodeCheck(@Nullable String email, int attemptsLeft, @Nullable Instant lockedUntil) {

        static final CodeCheck EXPIRED = new CodeCheck(null, 0, null);
    }

    private CodeCheck checkLoginCode(long memberId, String binding, String code, @Nullable String ip) {
        members.lock(memberId);
        Optional<MemberRow> found = members.findById(memberId);
        if (found.isEmpty()) {
            return CodeCheck.EXPIRED;
        }
        MemberRow member = found.get();
        // 회원 행을 기다리는 동안 시간이 흘렀으므로 잠근 뒤에 잰다
        Instant now = clock.instant();
        if (member.twoStepLockedAt(now)) {
            return new CodeCheck(null, 0, member.twoStepLockedUntil());
        }
        MemberEmailCodes.Check result = codes.check(binding, MemberEmailCodes.Purpose.LOGIN, memberId, code);
        return switch (result.outcome()) {
            // 그사이 이메일이 바뀌었으면 이전 주소로 보낸 코드는 쓸 수 없다
            case MATCHED -> member.email()
                    .equals(result.email()) ? new CodeCheck(result.email(), 0, null) : CodeCheck.EXPIRED;
            case WRONG -> {
                accounts.recordLoginFailure(memberId, "two-step-bad-code");
                yield new CodeCheck(null, result.attemptsLeft(), null);
            }
            case EXPIRED -> {
                accounts.recordLoginFailure(memberId, "two-step-expired");
                yield CodeCheck.EXPIRED;
            }
            case EXHAUSTED -> {
                accounts.recordLoginFailure(memberId, "two-step-bad-code");
                yield new CodeCheck(null, 0, lock(member, now, ip));
            }
        };
    }

    /** 코드를 한도만큼 틀렸다: 두 번째 확인과 비밀번호 로그인을 잠그고 본인에게 알린다. 열려 있는 세션, 로그인 유지, 패스키 로그인은 그대로다. */
    private Instant lock(MemberRow member, Instant now, @Nullable String ip) {
        Instant until = now.plus(properties.loginLockDuration());
        members.lockTwoStep(member.id(), properties.loginFailureLimit(), until);
        codes.discardOf(member.id(), MemberEmailCodes.Purpose.LOGIN);
        auditLog.record(entry(MemberAuditAction.LOCK, member.id()).detail("reason", "two-step")
                .build());
        mails.twoStepLocked(member.email(), member.locale(), until, ip, now);
        return until;
    }

    /**
     * 패스키로 하는 두 번째 확인의 옵션. 이 회원의 패스키만 쓸 수 있다.
     *
     * @throws NotFoundException
     *             등록한 패스키가 없을 때
     */
    public Map<String, Object> passkeyOptions(HttpServletRequest request) {
        return passkeys.checkOptions(access.require(request)
                .member()
                .id(), MemberPasskeys.PURPOSE_TWO_STEP, request);
    }

    /**
     * 패스키로 두 번째 확인을 하고 로그인한다. 실패해도 표는 남아 다시 하거나 이메일 코드로 확인할 수 있다.
     *
     * @throws LoginFailedException
     *             패스키를 확인하지 못했을 때(사유를 구분하지 않는다)
     */
    public MemberMe verifyPasskey(JsonNode credential, HttpServletRequest request, HttpServletResponse response,
            @Nullable String ip) {
        Waiting waiting = access.require(request);
        long passkeyId = passkeys.verifyAgain(waiting.member()
                .id(), MemberPasskeys.PURPOSE_TWO_STEP, credential, request, ip);
        return finish(waiting.ticket(), MemberAccounts.METHOD_PASSKEY, () -> passkeys.stillRegistered(passkeyId),
                request, response, ip);
    }

    /**
     * 두 확인을 마친 회원을 로그인시킨다. 회원의 행을 잠그고 첫 확인과 두 번째 확인이 지금도 맞는지 다시 본다: 기다리는 동안 본인이 비밀번호를 바꾸거나 소셜 계정의 연결을 해제했으면 열지 않는다.
     */
    private MemberMe finish(TwoStepTicket ticket, String secondStep, BooleanSupplier secondStillValid,
            HttpServletRequest request, HttpServletResponse response, @Nullable String ip) {
        Predicate<@Nullable String> stillValid = stored -> firstStepUnchanged(ticket, stored) && secondStillValid
                .getAsBoolean();
        try {
            return accounts.finishTwoStep(ticket.memberId(), ticket.firstStep(), secondStep, stillValid, ticket
                    .keepLogin(), request, response, ip);
        } catch (LoginFailedException e) {
            access.clear(request);
            throw new TwoStepExpiredException();
        }
    }

    private boolean firstStepUnchanged(TwoStepTicket ticket, @Nullable String passwordHash) {
        String firstStep = ticket.firstStep();
        String current = firstStep.startsWith(MemberAccounts.METHOD_SOCIAL_PREFIX)
                ? members.socialAccount(ticket.memberId(), firstStep.substring(MemberAccounts.METHOD_SOCIAL_PREFIX
                        .length()))
                        .orElse(null)
                : passwordHash;
        return current != null && MemberTokens.hash(current)
                .equals(ticket.proof());
    }

    // ---- 켜고 끄기 ----

    /**
     * 한 번 더 확인한 것이 맞으면 2단계 로그인을 켜거나 끄고 본인에게 알린다. 켜면 이 세션을 뺀 모든 세션과 이 기기를 포함한 모든 로그인 유지를 끊는다: 비밀번호만으로 열어 둔 기기가 남으면 켠 뜻이
     * 없다. 이미 그 상태면 아무것도 바꾸지 않는다.
     *
     * @param proof
     *            켤 때는 그 요청으로 받은 코드, 끌 때는 그 요청으로 받은 코드나 등록한 패스키의 서명
     * @throws CodeInvalidException
     *             코드가 틀렸을 때(남은 입력 수가 실린다)
     * @throws CodeExpiredException
     *             이 브라우저에 그 회원의 쓸 수 있는 코드가 없을 때. 켜는 코드로 끄거나 끄는 코드로 켜려 한 때도 같다
     */
    public MemberMe confirmSetting(MemberPrincipal principal, MemberSecondChecks.Proof proof, boolean enabled,
            HttpServletRequest request, HttpServletResponse response, @Nullable String ip) {
        boolean changed = secondChecks.confirm(principal.id(), enabled
                ? MemberSecondChecks.Action.TWO_STEP_ENABLE
                : MemberSecondChecks.Action.TWO_STEP_DISABLE, proof, request, ip,
                member -> change(member, enabled,
                        principal.sessionId(), ip));
        if (!enabled || !changed) {
            return accounts.me(principal);
        }
        if (keepLogins.present(request)) {
            keepLogins.clearCookie(response);
        }
        return accounts.me(new MemberPrincipal(principal.id(), principal.nickname(), principal.locale(), principal
                .sessionId(), principal.idleExpiresAt(), principal.maxExpiresAt(), false));
    }

    /** 바꿨으면 참, 이미 그 상태면 거짓. */
    private boolean change(MemberRow member, boolean enabled, long sessionId, @Nullable String ip) {
        Instant now = clock.instant();
        if (!members.setTwoStep(member.id(), enabled ? now : null, now)) {
            return false;
        }
        if (enabled) {
            // 비밀번호만 확인하고 시작한 이메일 변경은 이어 가지 못하게 한다
            codes.discardOf(member.id(), MemberEmailCodes.Purpose.EMAIL_CHANGE);
            int ended = sessions.endAll(member.id(), sessionId);
            auditLog.record(entry(MemberAuditAction.TWO_STEP_ENABLE, member.id()).detail("endedSessions", ended)
                    .build());
            // 복원으로 꺼진 상태가 되살아나지 않게 한다
            accounts.recordCredentialClose(member.id(), MemberAccounts.CredentialClose.TWO_STEP_ENABLE, Map.of());
        } else {
            auditLog.record(entry(MemberAuditAction.TWO_STEP_DISABLE, member.id()).detail("by", "member")
                    .build());
        }
        if (enabled) {
            // 패스키 로그인은 한 번 더 확인하지 않는다. 비밀번호를 알아낸 사람이 켜기 전에 등록해 둔 패스키가 있으면 본인이 알아채게 한다
            mails.twoStepEnabled(member.email(), member.locale(), passkeys.registeredAt(member.id()), ip, now);
        } else {
            mails.loginMethodChanged(member.email(), member.locale(), "two-step-disabled", null, ip, now);
        }
        return true;
    }

    // ---- 내부 ----

    private static AuditEntry.Builder entry(MemberAuditAction action, long memberId) {
        return AuditEntry.builder(action)
                .actor(AuditActor.member(memberId, null))
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId));
    }
}
