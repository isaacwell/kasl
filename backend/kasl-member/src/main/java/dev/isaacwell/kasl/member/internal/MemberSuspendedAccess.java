package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.internal.MemberExceptions.SuspendedLoginAgainException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 이용이 정지된 회원이 로그인 화면에서 본인 확인을 한 뒤 탈퇴와 자기 글 삭제만 할 수 있게 하는 표.
 *
 * <p>
 * 정지된 회원에게는 회원 세션을 열지 않는다. 대신 본인 확인을 마친 브라우저의 HTTP 세션에 표를 둔다. 표는 {@link MemberAuthController#SUSPENDED_PREFIX} 아래의 주소만
 * 읽으므로 다른 회원 주소에서는 로그인하지 않은 것과 같다. 쓸 때마다 그 회원이 지금도 정지 상태인지 DB에서 다시 본다.
 */
public class MemberSuspendedAccess {

    /** 표를 쓸 수 있는 시간. */
    public static final Duration VALIDITY = Duration.ofMinutes(15);

    private static final String SESSION_ATTRIBUTE = "kasl.member.suspended.access";

    private static final String REQUEST_ATTRIBUTE = MemberSuspendedAccess.class.getName() + ".confirmed";

    private final MemberRepository members;

    private final Clock clock;

    /**
     * @param members
     *            회원 저장소
     * @param clock
     *            현재 시각의 출처
     */
    public MemberSuspendedAccess(MemberRepository members, Clock clock) {
        this.members = members;
        this.clock = clock;
    }

    /**
     * 이 브라우저에 표를 둔다. 로그인 수단의 검증이 끝난 정지 회원에게만 부른다. 본인 확인 전부터 있던 세션 id는 쓸 수 없게 바꾼다(세션 고정 방지).
     */
    void allow(long memberId, HttpServletRequest request) {
        request.getSession();
        request.changeSessionId();
        request.getSession()
                .setAttribute(SESSION_ATTRIBUTE, new LeaveTicket(memberId, clock.instant()
                        .toEpochMilli()));
    }

    /**
     * 표의 회원. 감사 기록의 행위자로 쓰게 요청에도 적어 둔다.
     *
     * @throws SuspendedLoginAgainException
     *             표가 없거나 시간이 지났거나, 정지가 풀렸거나 표를 받은 뒤 새로 정지됐거나, 본인 확인이 필요한 정지일 때(표를 지운다)
     */
    long require(HttpServletRequest request) {
        LeaveTicket ticket = ticket(request).orElseThrow(SuspendedLoginAgainException::new);
        Instant issuedAt = Instant.ofEpochMilli(ticket.issuedAtMillis);
        boolean usable = issuedAt.plus(VALIDITY)
                .isAfter(clock.instant())
                && members.findById(ticket.memberId)
                        .filter(member -> suspendedBefore(member, issuedAt))
                        .isPresent();
        if (!usable) {
            clear(request);
            throw new SuspendedLoginAgainException();
        }
        request.setAttribute(REQUEST_ATTRIBUTE, ticket.memberId);
        return ticket.memberId;
    }

    /**
     * 이 요청에서 표를 확인한 회원. 없으면 {@code null}.
     */
    public static @Nullable Long confirmed(HttpServletRequest request) {
        return request.getAttribute(REQUEST_ATTRIBUTE) instanceof Long memberId ? memberId : null;
    }

    /**
     * 표를 지운다: 탈퇴, 로그아웃, 이 브라우저의 다른 로그인.
     */
    void clear(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.removeAttribute(SESSION_ATTRIBUTE);
        }
    }

    /** 정지가 표보다 먼저인지도 본다: 풀렸다가 다시 정지된 회원은 다시 로그인해야 한다. 표의 시각은 밀리초까지라 같은 밀리초는 먼저로 본다. */
    private static boolean suspendedBefore(MemberRow member, Instant issuedAt) {
        Instant suspendedAt = member.suspendedAt();
        return suspendedAt != null && !member.identityCheck() && suspendedAt.toEpochMilli() <= issuedAt.toEpochMilli();
    }

    private static Optional<LeaveTicket> ticket(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object stored = session == null ? null : session.getAttribute(SESSION_ATTRIBUTE);
        return stored instanceof LeaveTicket ticket ? Optional.of(ticket) : Optional.empty();
    }

    /** 본인 확인을 마친 정지 회원. HTTP 세션에 저장된다. */
    static final class LeaveTicket implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long memberId;

        private final long issuedAtMillis;

        LeaveTicket(long memberId, long issuedAtMillis) {
            this.memberId = memberId;
            this.issuedAtMillis = issuedAtMillis;
        }
    }
}
