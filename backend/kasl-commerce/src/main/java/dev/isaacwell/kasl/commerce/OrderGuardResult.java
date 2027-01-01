package dev.isaacwell.kasl.commerce;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * {@link OrderGuard}의 답.
 */
public final class OrderGuardResult {

    private static final OrderGuardResult PROCEED = new OrderGuardResult(null, List.of());

    private final @Nullable String messageKey;

    private final List<Object> arguments;

    private OrderGuardResult(@Nullable String messageKey, List<Object> arguments) {
        this.messageKey = messageKey;
        this.arguments = arguments;
    }

    /** 진행한다. */
    public static OrderGuardResult proceed() {
        return PROCEED;
    }

    /**
     * 거부한다. 이유는 구매자에게 일반 텍스트로 표시된다. 개인정보를 넣지 않는다.
     *
     * @param messageKey
     *            사이트의 문구 사전에 있는 이유의 키
     * @param arguments
     *            문구에 넣을 값
     */
    public static OrderGuardResult refuse(String messageKey, Object... arguments) {
        return new OrderGuardResult(InputTexts.messageKey("거부하는 이유", messageKey), List.of(arguments));
    }

    /** 거부했는지. */
    public boolean refused() {
        return messageKey != null;
    }

    /** 거부한 이유의 문구 키. 진행하면 {@code null}. */
    public @Nullable String messageKey() {
        return messageKey;
    }

    /** 문구에 넣을 값. */
    public List<Object> arguments() {
        return arguments;
    }
}
