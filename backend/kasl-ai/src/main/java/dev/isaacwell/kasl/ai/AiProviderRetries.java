package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.function.Supplier;
import javax.net.ssl.SSLHandshakeException;

/**
 * 공급자 호출의 재시도. 공급자 모듈은 SDK의 재시도를 끄고(SDK는 시간 초과도 다시 보낸다) 이 규칙으로 다시 보낸다.
 *
 * <ul>
 * <li>다시 보내는 것: 연결하지 못함, 408·409·5xx, {@code retry-after}가 있는 429 ({@link AiProviderException#retryable()}).
 * <li><b>시간 초과와, 보낸 뒤에 연결이 끊긴 것은 다시 보내지 않는다</b>({@link #neverSent}): 공급자가 이미 처리해 과금했을 수 있다.
 * <li>기다리는 시간은 공급자가 알린 값(20초까지)이나 1초, 2초, 4초…다. 공급자가 20초보다 오래 기다리라고 하면 다시 보내지 않는다.
 * </ul>
 */
@ModuleApi
public final class AiProviderRetries {

    /** 공급자가 알린 기다릴 시간의 상한. 넘으면 다시 보내지 않는다. */
    public static final Duration MAX_RETRY_AFTER = Duration.ofSeconds(20);

    private AiProviderRetries() {
    }

    /**
     * 호출을 규칙대로 되풀이한다.
     *
     * @param maxRetries
     *            재시도 횟수
     * @param call
     *            호출 한 번. 실패는 {@link AiProviderException}으로 던진다
     */
    public static <T> T run(int maxRetries, Supplier<T> call) {
        return run(maxRetries, call, duration -> Thread.sleep(duration.toMillis()));
    }

    /**
     * 호출을 규칙대로 되풀이한다(기다리는 방법을 바꿔 테스트한다).
     */
    public static <T> T run(int maxRetries, Supplier<T> call, Sleeper sleeper) {
        int attempt = 0;
        while (true) {
            try {
                return call.get();
            } catch (AiProviderException e) {
                boolean tooLong = e.retryAfter()
                        .map(wait -> wait.compareTo(MAX_RETRY_AFTER) > 0)
                        .orElse(false);
                if (!e.retryable() || tooLong || attempt >= maxRetries) {
                    throw e;
                }
                Duration wait = e.retryAfter()
                        .orElse(Duration.ofSeconds(1L << Math.min(attempt, 4)));
                try {
                    sleeper.sleep(wait);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread()
                            .interrupt();
                    throw new AiProviderException(AiProviderException.Kind.UNAVAILABLE, "기다리는 중에 중단됐습니다");
                }
                attempt++;
            }
        }
    }

    /**
     * 요청을 보내기 전에 실패했는지: 주소를 찾지 못했거나, 연결이나 TLS 인증을 맺지 못했다. 이때만 공급자가 처리하지 않은 것이 분명해 다시 보내도 된다. 보낸 뒤에 끊긴 연결은
     * {@code false}다.
     *
     * @param error
     *            SDK가 던진 입출력 예외
     */
    public static boolean neverSent(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConnectException || cause instanceof NoRouteToHostException
                    || cause instanceof UnknownHostException || cause instanceof SSLHandshakeException) {
                return true;
            }
        }
        return false;
    }

    /** 재시도 사이에 기다리는 방법. */
    @FunctionalInterface
    public interface Sleeper {

        /** 그만큼 기다린다. */
        void sleep(Duration duration) throws InterruptedException;
    }
}
