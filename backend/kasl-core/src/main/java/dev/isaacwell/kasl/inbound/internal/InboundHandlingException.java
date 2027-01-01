package dev.isaacwell.kasl.inbound.internal;

import java.sql.SQLException;
import org.jspecify.annotations.Nullable;

/**
 * 외부 서버의 이벤트를 처리하다 발생한 예외에서 메시지를 제외한 것. DB의 오류나 JSON 변환의 오류 메시지에는 받은 값이 들어 있을 수 있어, 원래 예외를 그대로 넘기면 본문의 값이 로그에 남는다. 원인을
 * 찾을 수 있게 예외의 종류, 발생한 위치, SQL 상태 코드는 남긴다.
 */
final class InboundHandlingException extends RuntimeException {

    private static final int MAX_DEPTH = 10;

    private InboundHandlingException(String message, @Nullable Throwable cause) {
        super(message, cause);
    }

    static InboundHandlingException of(Throwable original) {
        return copy(original, 0);
    }

    private static InboundHandlingException copy(Throwable original, int depth) {
        Throwable cause = original.getCause();
        String state = original instanceof SQLException sql ? ", SQL 상태 " + sql.getSQLState() : "";
        InboundHandlingException copy = new InboundHandlingException(
                "외부 서버의 이벤트를 처리하지 못했습니다(받은 값이 있을 수 있어 원래 메시지는 제외했습니다): " + original.getClass()
                        .getName() + state,
                cause == null || depth >= MAX_DEPTH ? null : copy(cause, depth + 1));
        copy.setStackTrace(original.getStackTrace());
        return copy;
    }
}
