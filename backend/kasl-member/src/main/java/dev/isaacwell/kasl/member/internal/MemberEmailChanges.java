package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.member.MemberFeature;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberDtos.MemberCodeExtension;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExpiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeExtensionLimitException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.CodeInvalidException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.EmailTakenException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.SecondCheckRequiredException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회원 이메일 변경: 지금 비밀번호를 다시 받고 새 주소로 6자리 인증 코드를 보낸다. 같은 화면에서 코드를 넣으면 바뀌고, 이전 주소에 알린다.
 *
 * <p>
 * 이메일은 로그인 아이디라 바뀌는 순간 그 회원의 세션을 모두 끝내고, 이전 주소로 보낸 재설정 링크를 버린다. 코드는 요청한 브라우저 세션과 그 회원에 묶인다({@link MemberEmailCodes}).
 *
 * <p>
 * 새 주소가 이미 가입된 주소면 가입과 같이 가짜 코드를 만들고 그 주소로 안내만 보낸다(응답은 같다. 까닭은 {@link MemberAccounts#requestSignupCode}). 가짜 코드를 맞혀도 그
 * 주소의 계정이 있어 {@link #confirm}이 409 {@code email-taken}으로 끝나고 이메일을 바꾸지 않는다. 요청한 뒤에 그 주소의 계정이 생긴 경우도 같은 409다.
 */
public class MemberEmailChanges {

    private final MemberAccounts accounts;

    private final MemberRepository members;

    private final MemberTokens tokens;

    private final MemberEmailCodes codes;

    private final MemberSessions sessions;

    private final MemberMails mails;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param accounts
     *            회원 본인 확인(지금 비밀번호, 메일 한도)
     * @param members
     *            회원 저장소
     * @param tokens
     *            링크 토큰(이전 주소로 보낸 재설정 링크를 버린다)
     * @param codes
     *            이메일 인증 코드
     * @param sessions
     *            회원 세션
     * @param mails
     *            메일
     * @param auditLog
     *            감사 로그
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public MemberEmailChanges(MemberAccounts accounts, MemberRepository members, MemberTokens tokens,
            MemberEmailCodes codes, MemberSessions sessions, MemberMails mails, AuditLog auditLog,
            TransactionTemplate transaction, Clock clock) {
        this.accounts = accounts;
        this.members = members;
        this.tokens = tokens;
        this.codes = codes;
        this.sessions = sessions;
        this.mails = mails;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 이메일 변경을 요청한다. 본인임을 확인하고 새 주소로 인증 코드를 보낸다. 그 주소가 이미 가입된 주소면 보내지 않는 가짜 코드를 만들고 그 주소로 안내만 보낸다(응답은 같다).
     *
     * @param identity
     *            본인임을 확인한다({@link MemberSecondChecks#confirmIdentity}). 새 주소의 모양을 본 뒤에 부른다: 잘못 적은 주소 때문에 받은 코드를 헛되이 쓰지
     *            않는다
     * @throws InvalidInputException
     *             지금 비밀번호가 틀리거나, 새 주소가 이메일 모양이 아니거나, 지금 주소와 같을 때
     * @throws MemberExceptions.SelfCheckLimitException
     *             이 세션에서 지금 비밀번호를 한도만큼 틀려 세션을 끝냈을 때
     * @throws SecondCheckRequiredException
     *             2단계 로그인을 켠 회원이 한 번 더 확인하지 않았을 때
     */
    public void request(MemberPrincipal principal, String rawNewEmail,
            Supplier<MemberSecondChecks.Confirmed> identity, HttpServletRequest request, @Nullable String ip) {
        String newEmail = MemberAccounts.normalizeEmail(rawNewEmail, "newEmail");
        if (newEmail.equals(accounts.requireActive(principal)
                .email())) {
            throw InvalidInputException.of("newEmail", "kasl.member.error.email-same");
        }
        MemberSecondChecks.Confirmed confirmed = identity.get();
        MemberRow member = confirmed.member();
        accounts.requireMailAllowed(newEmail);
        String binding = codes.binding(request);
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> {
            // 확인하는 사이에 2단계 로그인을 켰으면 한 가지만 확인한 요청으로 코드를 만들지 않는다
            if (accounts.lockedMember(member.id())
                    .filter(confirmed::enoughFor)
                    .isEmpty()) {
                throw new SecondCheckRequiredException();
            }
            Optional<MemberRow> holder = members.findByEmail(newEmail);
            // 이미 가입된 주소여도 같은 방식으로 코드 행을 만든다. 그때의 코드는 보내지 않는 가짜다
            MemberEmailCodes.Issued issued = codes.issue(binding, MemberEmailCodes.Purpose.EMAIL_CHANGE, member.id(),
                    newEmail, member.locale());
            auditLog.record(AuditEntry.builder(MemberAuditAction.EMAIL_CHANGE_REQUEST)
                    .actor(AuditActor.member(member.id(), null))
                    .target(MemberFeature.MEMBER_TYPE, member.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .build());
            if (holder.isPresent()) {
                mails.emailChangeTaken(newEmail, holder.get()
                        .locale(), ip, now, sent -> {
                            if (!sent) {
                                // 코드 메일을 못 보냈을 때처럼 버린다: 그 뒤의 응답도 같게
                                transaction.executeWithoutResult(inner -> codes.discard(issued));
                            }
                        });
                return;
            }
            mails.sendEmailChangeCode(newEmail, member.locale(), issued, ip, now, sent -> {
                if (!sent) {
                    // 보내지 못한 코드는 버린다.
                    transaction.executeWithoutResult(inner -> codes.discard(issued));
                }
            });
        });
    }

    /**
     * 메일로 받은 코드를 비교하고, 맞으면 이메일을 새 주소로 바꾼다. 그 회원의 세션을 모두 끝내고 이전 주소에 알린다. 로그인은 새 주소로 다시 한다.
     *
     * @throws CodeInvalidException
     *             코드가 틀렸을 때(남은 입력 수가 실린다)
     * @throws CodeExpiredException
     *             이 브라우저에 그 회원의 쓸 수 있는 코드가 없을 때
     * @throws EmailTakenException
     *             코드를 보낸 뒤에 그 주소의 계정이 생겼을 때
     */
    public void confirm(MemberPrincipal principal, String code, HttpServletRequest request, @Nullable String ip) {
        String binding = codes.existingBinding(request)
                .orElseThrow(CodeExpiredException::new);
        Instant now = clock.instant();
        MemberEmailCodes.Check check = transaction.execute(status -> {
            // 2단계 로그인을 켜는 일과 겹치면 하나씩 한다: 켜면 그 전에 받은 이메일 변경 코드를 지운다
            members.lock(principal.id());
            MemberEmailCodes.Check result = codes.check(binding, MemberEmailCodes.Purpose.EMAIL_CHANGE, principal.id(),
                    code);
            String newEmail = result.email();
            if (result.outcome() != MemberEmailCodes.Outcome.MATCHED || newEmail == null) {
                return result;
            }
            MemberRow member = members.findById(principal.id())
                    .filter(found -> found.status() == MemberStatus.ACTIVE)
                    .orElseThrow(CodeExpiredException::new);
            if (members.findByEmail(newEmail)
                    .isPresent()) {
                throw new EmailTakenException();
            }
            members.updateEmail(member.id(), newEmail, now);
            // 이전 주소로 보낸 재설정 링크와 이미 연 세션은 쓸 수 없게 한다.
            tokens.discard(member.id(), MemberTokens.RESET);
            // 이전 주소로 보낸 로그인 코드도 쓸 수 없게 한다
            members.deleteEmailChanges(member.id());
            sessions.endAll(member.id(), null);
            auditLog.record(AuditEntry.builder(MemberAuditAction.EMAIL_CHANGE)
                    .actor(AuditActor.member(member.id(), null))
                    .target(MemberFeature.MEMBER_TYPE, member.id())
                    .subjectRef(MemberFeature.subjectRef(member.id()))
                    .build());
            // 새 주소는 기록에 넣지 않는다(식별 값). 복원 뒤에는 이전 주소가 되살아나므로 다시 적용이 회원을 정지한다
            accounts.recordCredentialClose(member.id(), MemberAccounts.CredentialClose.EMAIL_CHANGE, Map.of());
            mails.emailChanged(member.email(), member.locale(), ip, now);
            return result;
        });
        if (check == null || check.outcome() == MemberEmailCodes.Outcome.EXPIRED
                || check.outcome() == MemberEmailCodes.Outcome.EXHAUSTED) {
            throw new CodeExpiredException();
        }
        if (check.outcome() == MemberEmailCodes.Outcome.WRONG) {
            throw new CodeInvalidException(check.attemptsLeft());
        }
    }

    /**
     * 이메일 변경 코드의 기한을 늘린다 (KWCAG 6.2.1). 같은 코드를 지금부터 10분 더 쓸 수 있다. 코드를 새로 보내지 않는다. 늘리면 감사 기록을 남긴다(코드와 주소는 남기지 않는다).
     *
     * @throws CodeExpiredException
     *             이 브라우저에 그 회원의 쓸 수 있는 코드가 없을 때
     * @throws CodeExtensionLimitException
     *             그 코드를 더 연장할 수 없을 때
     */
    public MemberCodeExtension extend(MemberPrincipal principal, HttpServletRequest request) {
        String binding = codes.existingBinding(request)
                .orElseThrow(CodeExpiredException::new);
        MemberEmailCodes.Extension extension = transaction.execute(status -> {
            MemberEmailCodes.Extension result = codes.extend(binding, MemberEmailCodes.Purpose.EMAIL_CHANGE,
                    principal.id());
            if (result.outcome() == MemberEmailCodes.ExtendOutcome.EXTENDED) {
                auditLog.record(AuditEntry.builder(MemberAuditAction.EMAIL_CHANGE_CODE_EXTEND)
                        .actor(AuditActor.member(principal.id(), null))
                        .target(MemberFeature.MEMBER_TYPE, principal.id())
                        .subjectRef(MemberFeature.subjectRef(principal.id()))
                        .build());
            }
            return result;
        });
        return MemberAccounts.extensionResult(extension, clock.instant());
    }

    /**
     * 쓸 수 없게 된 인증 코드(가입과 이메일 변경)를 지운다. 예약 작업이 부른다.
     *
     * @return 지운 행 수
     */
    public int purgeExpired() {
        return codes.purgeExpired();
    }
}
