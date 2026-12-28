package dev.isaacwell.kasl.auth.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 패스키 요청의 challenge를 서버 쪽(세션)에 보관한다.
 *
 * <p>
 * challenge는 <b>한 번만</b> 쓰인다: 응답을 확인하려고 꺼내는 순간 세션에서 지우므로, 검증이 실패해도 같은 challenge로 다시 시도할 수 없고 한 번 쓴 서명을 다시 보낼 수도 없다.
 * 세션에는 진행 중인 요청 하나만 둔다(새로 시작하면 앞의 것은 버려진다). 용도(로그인, 재인증, 등록)와 대상 계정을 함께 적어, 한 용도로 받은 challenge를 다른 용도나 다른 계정에 쓰지 못하게
 * 한다.
 */
public final class PasskeyChallenges {

    /** 옵션을 내준 뒤 응답을 기다리는 시간. 브라우저에 알려 주는 제한 시간과 같다. */
    public static final Duration TIMEOUT = Duration.ofMinutes(5);

    private static final String ATTRIBUTE = "kasl.auth.ceremony";

    private static final int CHALLENGE_BYTES = 32;

    private final Clock clock;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param clock
     *            현재 시각의 출처
     */
    public PasskeyChallenges(Clock clock) {
        this.clock = clock;
    }

    /**
     * 새 challenge를 만들어 세션에 둔다. 세션이 없으면 만든다.
     *
     * @param accountId
     *            대상 계정. 사용자 이름 없이 시작하는 로그인은 {@code null}
     */
    public byte[] start(HttpServletRequest request, Purpose purpose, @Nullable Long accountId) {
        byte[] challenge = new byte[CHALLENGE_BYTES];
        random.nextBytes(challenge);
        request.getSession()
                .setAttribute(ATTRIBUTE, new Pending(purpose, challenge, accountId, clock.instant()
                        .toEpochMilli()));
        return challenge;
    }

    /**
     * 진행 중인 요청을 꺼내고 세션에서 지운다.
     *
     * @return 그 용도로 시작한 요청. 없거나, 용도가 다르거나, 시간이 지났으면 {@code null}
     */
    public @Nullable Pending consume(HttpServletRequest request, Purpose purpose) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object stored = session.getAttribute(ATTRIBUTE);
        session.removeAttribute(ATTRIBUTE);
        if (!(stored instanceof Pending pending) || pending.purpose() != purpose) {
            return null;
        }
        Instant startedAt = Instant.ofEpochMilli(pending.startedAtMillis());
        if (startedAt.plus(TIMEOUT)
                .isBefore(clock.instant())) {
            return null;
        }
        return pending;
    }

    /**
     * challenge의 용도.
     */
    public enum Purpose {

        /** 로그인. */
        LOGIN,

        /** 재인증. */
        REAUTH,

        /** 링크(초대, 재설정)로 하는 등록. */
        SETUP,

        /** 로그인한 계정의 패스키 추가. */
        ADD,

        /** 기기 추가 링크로 하는 등록. */
        DEVICE,

        /** 복구 제한 세션에서 하는 등록. */
        RECOVERY
    }

    /**
     * 세션에 둔 진행 중인 요청.
     */
    public static final class Pending implements Serializable {

        private static final long serialVersionUID = 1L;

        private final Purpose purpose;

        private final byte[] challenge;

        private final @Nullable Long accountId;

        private final long startedAtMillis;

        Pending(Purpose purpose, byte[] challenge, @Nullable Long accountId, long startedAtMillis) {
            this.purpose = purpose;
            this.challenge = challenge.clone();
            this.accountId = accountId;
            this.startedAtMillis = startedAtMillis;
        }

        Purpose purpose() {
            return purpose;
        }

        byte[] challenge() {
            return challenge.clone();
        }

        @Nullable
        Long accountId() {
            return accountId;
        }

        long startedAtMillis() {
            return startedAtMillis;
        }

        boolean isFor(long expectedAccountId) {
            return accountId != null && accountId == expectedAccountId;
        }
    }
}
