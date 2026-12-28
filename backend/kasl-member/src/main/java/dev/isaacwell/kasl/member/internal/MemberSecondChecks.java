package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeExtension;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExpiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExtensionLimitException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeInvalidException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.LoginFailedException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SecondCheckRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * 로그인한 회원이 로그인 수단을 바꾸거나 탈퇴하기 전에 지금 비밀번호에 더해 한 번 더 하는 확인: 지금 이메일로 받은 6자리 인증 코드나 등록한 패스키의 서명.
 *
 * <ul>
 * <li><b>누구에게</b>: 2단계 로그인을 켜고 끄는 회원과, 2단계 로그인을 켠 채 패스키를 등록하거나 이메일을 변경하거나 탈퇴하는 회원. 로그인된 기기와 비밀번호를 함께 얻은 사람이 자기 패스키나 자기
 * 주소를 붙여 두 번째 확인을 비켜 가거나, 되돌릴 수 없는 탈퇴로 계정과 글을 지우지 못하게 한다. 켜지 않은 회원의 패스키 등록과 이메일 변경, 탈퇴는 지금 비밀번호만 확인한다.
 * <li><b>켜기</b>는 코드만 받는다: 그 메일함으로 코드를 실제로 받을 수 있는지 확인하는 일이기도 하다.
 * <li><b>무엇을 하는지에 묶인다</b>: 코드와 패스키 옵션은 요청한 일({@link Action})에만 쓸 수 있고 메일에도 그 일을 적는다. 켜는 코드로 끄거나, 패스키를 등록하는 코드로 이메일을 바꾸지
 * 못한다.
 * <li>메일함도 패스키도 없는 회원은 관리자가 본인을 확인하고 2단계 로그인을 끈 뒤에 바꾸거나 탈퇴한다. 화면이 그 길을 안내한다.
 * </ul>
 */
public class MemberSecondChecks {

    /** 한 번 더 확인하고 하려는 일. */
    public enum Action {

        /** 2단계 로그인 켜기. */
        TWO_STEP_ENABLE("two-step-enable", MemberEmailCodes.Purpose.TWO_STEP_ENABLE),

        /** 2단계 로그인 끄기. */
        TWO_STEP_DISABLE("two-step-disable", MemberEmailCodes.Purpose.TWO_STEP_DISABLE),

        /** 패스키 등록. */
        PASSKEY_REGISTER("passkey-register", MemberEmailCodes.Purpose.PASSKEY_REGISTER),

        /** 이메일 변경. */
        EMAIL_CHANGE("email-change", MemberEmailCodes.Purpose.EMAIL_CHANGE_CONFIRM),

        /** 탈퇴. */
        WITHDRAW("withdraw", MemberEmailCodes.Purpose.WITHDRAW);

        private final String key;

        private final MemberEmailCodes.Purpose codePurpose;

        Action(String key, MemberEmailCodes.Purpose codePurpose) {
            this.key = key;
            this.codePurpose = codePurpose;
        }

        /** 문구의 키와 감사 기록에 쓰는 이름. */
        String key() {
            return key;
        }
    }

    /**
     * 한 번 더 확인한 것. 둘 다 없으면 확인하지 않은 것이다.
     *
     * @param code
     *            지금 이메일로 받은 6자리 인증 코드
     * @param credential
     *            등록한 패스키의 서명({@code PublicKeyCredential.toJSON()}). 있으면 코드보다 먼저 본다
     */
    public record Proof(@Nullable String code, @Nullable JsonNode credential) {

        boolean present() {
            return (code != null && !code.isBlank()) || (credential != null && !credential.isNull());
        }

        /**
         * 코드가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "Proof[****]";
        }
    }

    /**
     * 본인임을 확인했다는 표. {@link #confirmIdentity}만 만든다: 확인을 빠뜨린 코드가 패스키를 등록하거나 이메일을 변경하지 못하게 한다.
     */
    public static final class Confirmed {

        private final MemberRow member;

        private final boolean twice;

        private Confirmed(MemberRow member, boolean twice) {
            this.member = member;
            this.twice = twice;
        }

        /** 확인할 때의 회원 행. */
        MemberRow member() {
            return member;
        }

        /** 한 번 더 확인했는지. 거짓이면 지금 비밀번호만 확인한 것이라 2단계 로그인을 켠 회원의 로그인 수단은 바꾸지 못한다. */
        boolean twice() {
            return twice;
        }

        /** 이 확인으로 그 회원의 로그인 수단을 바꾸거나 탈퇴할 수 있는지. 그 일을 하는 트랜잭션에서 회원 행을 잠그고 부른다: 확인한 뒤에 2단계 로그인을 켰을 수 있다. */
        boolean enoughFor(MemberRow current) {
            return twice || !current.twoStep();
        }
    }

    private final MemberAccounts accounts;

    private final MemberEmailCodes codes;

    private final MemberPasskeys passkeys;

    private final MemberMails mails;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param accounts
     *            회원 서비스(지금 비밀번호 확인, 메일 한도)
     * @param codes
     *            이메일 인증 코드
     * @param passkeys
     *            패스키
     * @param mails
     *            메일
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberSecondChecks(MemberAccounts accounts, MemberEmailCodes codes, MemberPasskeys passkeys,
            MemberMails mails, AuditLog auditLog, TransactionTemplate transaction, Clock clock) {
        this.accounts = accounts;
        this.codes = codes;
        this.passkeys = passkeys;
        this.mails = mails;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 지금 비밀번호를 확인하고 지금 이메일로 코드를 보낸다.
     *
     * @throws InvalidInputException
     *             지금 비밀번호가 틀릴 때({@code currentPassword})
     * @throws MemberExceptions.SelfCheckLimitException
     *             이 세션에서 지금 비밀번호를 한도만큼 틀려 세션을 끝냈을 때
     * @throws MemberExceptions.MailThrottledException
     *             그 주소로 가는 2단계 로그인 코드의 한도를 넘었을 때
     */
    public void sendCode(MemberPrincipal principal, String currentPassword, Action action, HttpServletRequest request,
            @Nullable String ip) {
        MemberRow member = accounts.requireWithPassword(principal, currentPassword, ip);
        accounts.requireTwoStepMailAllowed(member.email());
        String binding = codes.binding(request);
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            MemberEmailCodes.Issued issued = codes.issue(binding, action.codePurpose, member.id(), member.email(),
                    member.locale());
            recordCodeSend(member.id(), action.key());
            mails.sendSettingCode(member.email(), member.locale(), action, issued, ip, now, sent -> discardUnsent(sent,
                    issued));
        });
    }

    /**
     * 받은 코드의 기한을 늘린다 (KWCAG 6.2.1). 같은 코드다.
     *
     * @throws CodeExpiredException
     *             이 브라우저에 그 회원의 쓸 수 있는 코드가 없을 때
     * @throws CodeExtensionLimitException
     *             그 코드를 더 연장할 수 없을 때
     */
    public MemberCodeExtension extendCode(MemberPrincipal principal, Action action, HttpServletRequest request) {
        return extend(principal.id(), action.codePurpose, request);
    }

    /**
     * 지금 비밀번호를 확인하고 등록한 패스키로 확인하는 옵션을 준다.
     *
     * @throws NotFoundException
     *             등록한 패스키가 없거나, 패스키로 확인할 수 없는 일(2단계 로그인 켜기)일 때
     */
    public Map<String, Object> passkeyOptions(MemberPrincipal principal, String currentPassword, Action action,
            HttpServletRequest request, @Nullable String ip) {
        MemberRow member = accounts.requireWithPassword(principal, currentPassword, ip);
        if (action == Action.TWO_STEP_ENABLE) {
            throw new NotFoundException();
        }
        return passkeys.checkOptions(member.id(), passkeyPurpose(action), request);
    }

    /**
     * 패스키 등록의 옵션. 본인임을 확인하고 준다({@link #confirmIdentity}).
     *
     * @param currentPassword
     *            지금 비밀번호. 한 번 더 확인한 것을 보내면 없어도 된다
     * @throws InvalidInputException
     *             지금 비밀번호가 틀릴 때({@code currentPassword})나 패스키로 확인하지 못했을 때({@code credential})
     * @throws dev.isaacwell.kasl.core.ConflictException
     *             이미 한도만큼 등록했을 때
     * @throws SecondCheckRequiredException
     *             한 번 더 확인해야 하는데 확인한 것이 오지 않았을 때
     */
    public Map<String, Object> passkeyRegistrationOptions(MemberPrincipal principal, @Nullable String currentPassword,
            Proof proof, HttpServletRequest request, @Nullable String ip) {
        // 등록할 수 없는 회원이 받은 코드를 헛되이 쓰지 않는다
        passkeys.requireRoom(principal.id());
        return passkeys.registrationOptions(confirmIdentity(principal, currentPassword, Action.PASSKEY_REGISTER, proof,
                request, ip), request);
    }

    /**
     * 패스키 등록, 이메일 변경, 탈퇴 앞에서 본인임을 확인한다.
     *
     * <ul>
     * <li>코드나 패스키의 서명이 오면 그것을 확인한다. 둘 다 이 브라우저에서 지금 비밀번호를 확인한 뒤에만 받을 수 있으므로({@link #sendCode}, {@link #passkeyOptions})
     * 비밀번호를 다시 묻지 않는다. 화면이 비밀번호를 들고 기다리지 않게 하기 위해서다.
     * <li>오지 않으면 지금 비밀번호를 확인한다. 2단계 로그인을 켠 회원이면 비밀번호만으로는 모자란다.
     * </ul>
     *
     * @throws InvalidInputException
     *             지금 비밀번호가 틀릴 때({@code currentPassword})나 패스키로 확인하지 못했을 때({@code credential})
     * @throws SecondCheckRequiredException
     *             2단계 로그인을 켠 회원이 비밀번호만 보냈을 때
     */
    Confirmed confirmIdentity(MemberPrincipal principal, @Nullable String currentPassword, Action action, Proof proof,
            HttpServletRequest request, @Nullable String ip) {
        if (proof.present()) {
            confirm(principal.id(), action, proof, request, ip, member -> true);
            return new Confirmed(accounts.requireActive(principal), true);
        }
        MemberRow member = accounts.requireWithPassword(principal, currentPassword == null ? "" : currentPassword, ip);
        if (member.twoStep()) {
            throw new SecondCheckRequiredException();
        }
        return new Confirmed(member, false);
    }

    /**
     * 한 번 더 확인하고, 맞으면 회원의 행을 잠근 같은 트랜잭션에서 바꾼다.
     *
     * @param change
     *            지금의 회원 행을 받아 바꾸고 결과를 답한다
     * @return {@code change}의 답
     * @throws SecondCheckRequiredException
     *             확인한 것이 오지 않았을 때
     * @throws CodeInvalidException
     *             코드가 틀렸을 때(남은 입력 수가 실린다)
     * @throws CodeExpiredException
     *             이 브라우저에 이 일에 쓸 수 있는 코드가 없을 때
     * @throws InvalidInputException
     *             패스키로 확인하지 못했을 때({@code credential})
     */
    boolean confirm(long memberId, Action action, Proof proof, HttpServletRequest request, @Nullable String ip,
            Predicate<MemberRow> change) {
        JsonNode credential = proof.credential();
        String code = proof.code();
        if (credential != null && !credential.isNull() && action != Action.TWO_STEP_ENABLE) {
            return confirmPasskey(memberId, action, credential, request, ip, change);
        }
        if (code == null || code.isBlank()) {
            throw new SecondCheckRequiredException();
        }
        return confirmCode(memberId, action, code, request, change);
    }

    private boolean confirmPasskey(long memberId, Action action, JsonNode credential, HttpServletRequest request,
            @Nullable String ip, Predicate<MemberRow> change) {
        long passkeyId;
        try {
            passkeyId = passkeys.verifyAgain(memberId, passkeyPurpose(action), credential, request, ip);
        } catch (LoginFailedException e) {
            // 이미 로그인한 회원이다: 로그인 실패(401)로 답하면 화면이 로그아웃된 것으로 본다
            throw passkeyRejected();
        }
        Boolean changed = transaction.execute(status -> {
            Optional<MemberRow> member = accounts.lockedMember(memberId);
            if (member.isEmpty() || !passkeys.stillRegistered(passkeyId)) {
                throw passkeyRejected();
            }
            return change.test(member.get());
        });
        return Boolean.TRUE.equals(changed);
    }

    private boolean confirmCode(long memberId, Action action, String code, HttpServletRequest request,
            Predicate<MemberRow> change) {
        String binding = codes.existingBinding(request)
                .orElseThrow(CodeExpiredException::new);
        // 틀린 횟수는 이 트랜잭션에서 커밋하고, 실패는 그 뒤에 예외로 알린다(예외가 되돌리지 않게)
        CodeResult result = transaction.execute(status -> {
            Optional<MemberRow> member = accounts.lockedMember(memberId);
            if (member.isEmpty()) {
                return CodeResult.EXPIRED;
            }
            MemberEmailCodes.Check check = codes.check(binding, action.codePurpose, memberId, code);
            if (check.outcome() != MemberEmailCodes.Outcome.MATCHED) {
                return new CodeResult(check, false);
            }
            if (!member.get()
                    .email()
                    .equals(check.email())) {
                // 그사이 이메일이 바뀌었다: 이전 주소로 보낸 코드로는 바꾸지 않는다
                return CodeResult.EXPIRED;
            }
            return new CodeResult(check, change.test(member.get()));
        });
        if (result == null) {
            throw new CodeExpiredException();
        }
        if (result.check()
                .outcome() == MemberEmailCodes.Outcome.WRONG) {
            throw new CodeInvalidException(result.check()
                    .attemptsLeft());
        }
        if (result.check()
                .outcome() != MemberEmailCodes.Outcome.MATCHED) {
            throw new CodeExpiredException();
        }
        return result.changed();
    }

    /**
     * 코드를 비교한 결과.
     *
     * @param check
     *            비교한 결과
     * @param changed
     *            맞혔을 때 바꾸는 일의 답
     */
    private record CodeResult(MemberEmailCodes.Check check, boolean changed) {

        static final CodeResult EXPIRED = new CodeResult(MemberEmailCodes.Check.of(MemberEmailCodes.Outcome.EXPIRED),
                false);
    }

    /** 코드의 기한을 늘린다. 로그인의 두 번째 확인도 쓴다. */
    MemberCodeExtension extend(long memberId, MemberEmailCodes.Purpose purpose, HttpServletRequest request) {
        String binding = codes.existingBinding(request)
                .orElseThrow(CodeExpiredException::new);
        MemberEmailCodes.Extension extension = transaction.execute(status -> codes.extend(binding, purpose, memberId));
        return MemberAccounts.extensionResult(extension, clock.instant());
    }

    /** 코드를 보냈다고 기록한다. 코드와 주소는 남기지 않는다. */
    void recordCodeSend(long memberId, String purpose) {
        auditLog.record(AuditEntry.builder(MemberAuditAction.TWO_STEP_CODE_SEND)
                .actor(AuditActor.member(memberId, null))
                .target(MemberFeature.MEMBER_TYPE, memberId)
                .subjectRef(MemberFeature.subjectRef(memberId))
                .detail("purpose", purpose)
                .build());
    }

    /** 보내지 못한 코드는 버린다. 받지 못한 사람은 다시 요청한다. */
    void discardUnsent(boolean sent, MemberEmailCodes.Issued issued) {
        if (!sent) {
            transaction.executeWithoutResult(status -> codes.discard(issued));
        }
    }

    private static String passkeyPurpose(Action action) {
        return "check:" + action.key();
    }

    private static InvalidInputException passkeyRejected() {
        return InvalidInputException.of("credential", "kasl.member.error.passkey-check-rejected");
    }
}
