package dev.isaacwell.kasl.inbound;

import dev.isaacwell.kasl.core.ModuleApi;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * 호출자와 나누어 가진 비밀 값. 교체하는 동안에는 이전 값도 함께 확인한다.
 *
 * <p>
 * 비밀 값을 사용하지 않는 방식({@link InboundScheme#lookup}, {@link InboundScheme#withoutSharedSecret})에서는 어떤 값과도 맞지 않는다.
 */
public final class InboundSecrets {

    private final @Nullable String current;

    private final @Nullable String previous;

    private boolean previousUsed;

    private InboundSecrets(@Nullable String current, @Nullable String previous) {
        this.current = current;
        this.previous = previous;
    }

    /**
     * 비밀 값을 담는다. 코어와 {@link InboundVerifier}의 단위 테스트가 사용한다.
     *
     * @param current
     *            현재 값. 없으면 {@code null}
     * @param previous
     *            교체하는 동안 함께 허용할 이전 값
     */
    public static InboundSecrets of(@Nullable String current, @Nullable String previous) {
        return new InboundSecrets(current, previous);
    }

    /**
     * 헤더로 보낸 비밀 값이 맞는지. 본문의 변조와 재전송은 확인하지 못하므로 업체가 서명을 제공하면 {@link HmacSignature}를 사용한다.
     */
    public boolean matches(@Nullable String sent) {
        byte[] bytes = (sent == null ? "" : sent).getBytes(StandardCharsets.UTF_8);
        return sent != null
                && matchesAny(secret -> MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), bytes));
    }

    /**
     * 현재 값이나 이전 값으로 확인되는지. 업체의 SDK처럼 비밀 값을 직접 받는 도구에 사용한다. 비밀 값을 저장하거나 로그에 남기지 않는다. 걸리는 시간으로 어느 값이 맞았는지 알 수 없게 두 값을 모두
     * 확인한다.
     *
     * @param check
     *            비밀 값 하나로 요청을 확인하는 코드. 비교는 {@link MessageDigest#isEqual}처럼 걸리는 시간이 일정한 방법으로 한다
     */
    public boolean matchesAny(Predicate<String> check) {
        boolean byCurrent = current != null && check.test(current);
        boolean byPrevious = previous != null && check.test(previous);
        if (!byCurrent && byPrevious) {
            previousUsed = true;
        }
        return byCurrent || byPrevious;
    }

    /** 이전 값으로만 확인된 요청인지. */
    @ModuleApi
    public boolean previousUsed() {
        return previousUsed;
    }

    /** 값은 적지 않는다. */
    @Override
    public String toString() {
        return "InboundSecrets[current=" + (current == null ? "없음" : "****") + ", previous="
                + (previous == null ? "없음" : "****") + "]";
    }
}
