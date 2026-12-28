package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.internal.MemberExceptions.TwoStepExpiredException;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TwoStepLockedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 2단계 로그인을 켠 회원이 비밀번호나 소셜 계정을 확인한 뒤 두 번째 확인을 기다리는 표.
 *
 * <p>
 * 두 번째 확인 전에는 로그인한 것이 아니다. 회원 세션({@link MemberSessions})을 만들지 않고 이 브라우저의 HTTP 세션에 표만 둔다. 표는
 * {@link MemberAuthController#TWO_STEP_PATH} 아래의 주소만 읽으므로 다른 회원 주소에서는 로그인하지 않은 것과 같다. 쓸 때마다 회원의 상태를 DB에서 다시 본다.
 */
public class MemberTwoStepAccess {

    /** 첫 확인을 마친 때부터 두 번째 확인을 마쳐야 하는 시간. 인증 코드 하나를 연장으로 쓸 수 있는 가장 긴 시간과 같아 코드보다 먼저 끝나지 않는다. */
    public static final Duration VALIDITY = MemberEmailCodes.MAX_LIFETIME;

    private static final String SESSION_ATTRIBUTE = "kasl.member.two-step";

    private static final String REQUEST_ATTRIBUTE = MemberTwoStepAccess.class.getName() + ".confirmed";

    private final MemberRepository members;

    private final Clock clock;

    /**
     * @param members
     *            회원 저장소
     * @param clock
     *            현재 시각의 출처
     */
    public MemberTwoStepAccess(MemberRepository members, Clock clock) {
        this.members = members;
        this.clock = clock;
    }

    /**
     * 표와 그 회원.
     *
     * @param ticket
     *            표
     * @param member
     *            지금의 회원 행
     */
    record Waiting(TwoStepTicket ticket, MemberRow member) {
    }

    /**
     * 이 브라우저에 표를 둔다. 첫 확인이 끝난 회원에게만 부른다. 확인 전부터 있던 세션 id는 쓸 수 없게 바꾼다(세션 고정 방지).
     *
     * @param firstStep
     *            첫 확인의 이름
     * @param proof
     *            세션을 열 때 첫 확인이 그대로인지 비교할 값: 비밀번호 해시의 해시나 소셜 계정 번호의 해시
     * @param keepLogin
     *            "로그인 유지"를 골랐는지
     */
    void allow(long memberId, String firstStep, String proof, boolean keepLogin, HttpServletRequest request) {
        request.getSession();
        request.changeSessionId();
        request.getSession()
                .setAttribute(SESSION_ATTRIBUTE, new TwoStepTicket(memberId, firstStep, proof, keepLogin, clock
                        .instant()
                        .toEpochMilli()));
    }

    /**
     * 두 번째 확인을 이어 갈 수 있는 표와 회원. 감사 기록의 행위자로 쓰게 회원을 요청에도 적어 둔다.
     *
     * @throws TwoStepExpiredException
     *             표가 없거나 시간이 지났거나 그 회원에게 코드를 보낼 수 없게 됐을 때(표를 지운다)
     * @throws TwoStepLockedException
     *             그사이 다른 브라우저에서 인증 코드를 한도만큼 틀려 두 번째 확인이 잠겼을 때(표를 지운다)
     */
    Waiting require(HttpServletRequest request) {
        TwoStepTicket ticket = ticket(request).orElseThrow(TwoStepExpiredException::new);
        Instant now = clock.instant();
        Optional<MemberRow> found = usable(ticket, now);
        if (found.isEmpty()) {
            clear(request);
            throw new TwoStepExpiredException();
        }
        MemberRow member = found.get();
        Instant lockedUntil = member.twoStepLockedUntil();
        if (lockedUntil != null && lockedUntil.isAfter(now)) {
            clear(request);
            throw locked(lockedUntil, now);
        }
        request.setAttribute(REQUEST_ATTRIBUTE, member.id());
        return new Waiting(ticket, member);
    }

    /**
     * 이어 갈 수 있는 표가 있으면 준다. 새로 연 로그인 화면이 양식과 두 번째 확인 가운데 무엇을 그릴지 고르는 데 쓴다. 표를 지우지 않는다.
     */
    Optional<Waiting> peek(HttpServletRequest request) {
        Instant now = clock.instant();
        return ticket(request).flatMap(ticket -> usable(ticket, now).filter(member -> !member.twoStepLockedAt(now))
                .map(member -> new Waiting(ticket, member)));
    }

    /**
     * 두 번째 확인이 잠겼다는 응답.
     */
    static TwoStepLockedException locked(Instant until, Instant now) {
        return new TwoStepLockedException(Math.ceilDiv(Math.max(1, Duration.between(now, until)
                .toSeconds()), 60L));
    }

    /**
     * 이 요청에서 표를 확인한 회원. 없으면 {@code null}.
     */
    public static @Nullable Long confirmed(HttpServletRequest request) {
        return request.getAttribute(REQUEST_ATTRIBUTE) instanceof Long memberId ? memberId : null;
    }

    /**
     * 표를 지운다: 세션을 열었을 때, 로그아웃, 이 브라우저의 다른 로그인, 인증 코드를 한도만큼 틀렸을 때.
     */
    void clear(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(SESSION_ATTRIBUTE);
        }
    }

    private Optional<MemberRow> usable(TwoStepTicket ticket, Instant now) {
        if (!ticket.expiresAt()
                .isAfter(now)) {
            return Optional.empty();
        }
        // 복원 뒤 이메일 주소가 이전 값으로 돌아간 회원에게는 코드를 보내지 않는다: 그 주소가 본인의 것이 아닐 수 있다
        return members.findById(ticket.memberId())
                .filter(member -> !member.identityCheck());
    }

    private static Optional<TwoStepTicket> ticket(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SESSION_ATTRIBUTE);
        return stored instanceof TwoStepTicket ticket ? Optional.of(ticket) : Optional.empty();
    }

    /** 첫 확인을 마친 회원. HTTP 세션에 저장된다. */
    static final class TwoStepTicket implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long memberId;

        private final String firstStep;

        private final String proof;

        private final boolean keepLogin;

        private final long issuedAtMillis;

        TwoStepTicket(long memberId, String firstStep, String proof, boolean keepLogin, long issuedAtMillis) {
            this.memberId = memberId;
            this.firstStep = firstStep;
            this.proof = proof;
            this.keepLogin = keepLogin;
            this.issuedAtMillis = issuedAtMillis;
        }

        long memberId() {
            return memberId;
        }

        String firstStep() {
            return firstStep;
        }

        String proof() {
            return proof;
        }

        boolean keepLogin() {
            return keepLogin;
        }

        Instant expiresAt() {
            return Instant.ofEpochMilli(issuedAtMillis)
                    .plus(VALIDITY);
        }
    }
}
