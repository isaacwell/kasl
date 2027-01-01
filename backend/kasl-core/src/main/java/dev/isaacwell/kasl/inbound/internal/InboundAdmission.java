package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.inbound.InboundMessage;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;

/**
 * 확인을 통과한 요청 하나의 표시와 처리 결과. {@link InboundCallFilter}가 요청 속성으로 넘기고 {@link InboundCallAdvice}가 한 번만 사용한다. 이것이 없는 호출은 확인을
 * 거치지 않은 것이다.
 */
final class InboundAdmission {

    private static final String ATTRIBUTE = InboundAdmission.class.getName();

    private final InboundMessage message;

    private boolean claimed;

    private @Nullable Outcome outcome;

    InboundAdmission(InboundMessage message) {
        this.message = message;
    }

    void attachTo(HttpServletRequest request) {
        request.setAttribute(ATTRIBUTE, this);
    }

    static @Nullable InboundAdmission of(HttpServletRequest request) {
        return request.getAttribute(ATTRIBUTE) instanceof InboundAdmission admission ? admission : null;
    }

    InboundMessage message() {
        return message;
    }

    /** 이 요청으로 그 호출자의 처리 메소드를 실행해도 되는지. 한 번만 참이다. */
    boolean claim(String caller, @Nullable Object argument) {
        if (claimed || argument != message || !message.caller()
                .equals(caller)) {
            return false;
        }
        claimed = true;
        return true;
    }

    /** 처리한 결과. 처리하지 못했으면 {@code null}. */
    @Nullable
    Outcome outcome() {
        return outcome;
    }

    void finish(Outcome result) {
        outcome = result;
    }

    /** 처리한 결과. */
    enum Outcome {

        /** 처리했다. */
        PROCESSED,

        /** 이미 처리한 이벤트라 실행하지 않았다. */
        DUPLICATE,

        /** 이벤트 번호는 같은데 내용이 달라 실행하지 않았다. */
        CONFLICT
    }
}
