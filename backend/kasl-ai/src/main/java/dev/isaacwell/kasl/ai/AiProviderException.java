package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.time.Duration;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 공급자 호출이 실패했다. 메시지에 보낸 본문, 응답 본문, API 키를 넣지 않는다(로그에 남을 수 있다). 공급자 모듈은 SDK의 예외를 그대로 내보내지 않고 이 예외로 바꾼다: SDK 예외의 메시지에는 오류
 * 응답의 본문이 들어 있을 수 있다.
 */
@ModuleApi
public class AiProviderException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final Kind kind;

    private final boolean retryable;

    private final @Nullable Duration retryAfter;

    /**
     * 다시 보내지 않는 실패.
     *
     * @param kind
     *            실패의 종류
     * @param message
     *            개발자용 설명(상태 코드 정도만)
     */
    public AiProviderException(Kind kind, String message) {
        this(kind, message, false, null);
    }

    /**
     * 만든다.
     *
     * @param retryable
     *            다시 보내도 되는 실패(연결하지 못함, 408·409·5xx, {@code retry-after}가 있는 429). 시간 초과는 공급자가 이미 처리했을 수 있어 다시 보내지 않는다
     * @param retryAfter
     *            공급자가 알린 기다릴 시간
     */
    public AiProviderException(Kind kind, String message, boolean retryable, @Nullable Duration retryAfter) {
        super(message);
        this.kind = kind;
        this.retryable = retryable && kind == Kind.UNAVAILABLE;
        this.retryAfter = retryAfter;
    }

    /** 실패의 종류. */
    public Kind kind() {
        return kind;
    }

    /** 다시 보내도 되는지. */
    public boolean retryable() {
        return retryable;
    }

    /** 공급자가 알린 기다릴 시간. */
    public Optional<Duration> retryAfter() {
        return Optional.ofNullable(retryAfter);
    }

    /** 실패의 종류. 게이트웨이가 사용자에게 어떻게 알리고 기록할지 정하는 데 쓴다. */
    public enum Kind {
        /** 공급자가 요청을 받지 않았다(4xx: 잘못된 요청, 인증, 권한). */
        REJECTED,
        /** 공급자에 닿지 못했거나 공급자의 장애(연결 실패, 429, 5xx)가 재시도 뒤에도 이어졌다. */
        UNAVAILABLE,
        /** 시간 제한을 넘겼다. 공급자가 처리했을 수 있어 다시 보내지 않는다. */
        TIMEOUT,
        /** 응답을 읽을 수 없다(모양이 다르다). */
        MALFORMED,
        /**
         * 그 키의 사용 한도나 과금 문제로 공급자가 거절했다(402, 지출 한도의 429 등. 공급자 모듈이 SDK의 오류 종류로 판정한다). 그 키를 쓰는 쪽만 멈추고 점검 알림으로 알린다.
         */
        QUOTA
    }
}
