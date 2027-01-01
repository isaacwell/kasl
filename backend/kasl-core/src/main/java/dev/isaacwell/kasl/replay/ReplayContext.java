package dev.isaacwell.kasl.replay;

import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 지금 다시 적용하는 기록. 처리기가 호출한 다른 모듈의 처리가, 평소의 변경인지 복원 뒤의 다시 적용인지 구분해야 할 때 확인한다: 예를 들어 회원의 파기를 다시 적용할 때는 그때 이미 처리한 환급이나 통지를
 * 다시 하지 않아야 한다.
 */
public final class ReplayContext {

    private static final ThreadLocal<@Nullable ReplayRecord> CURRENT = new ThreadLocal<>();

    private ReplayContext() {
    }

    /** 이 스레드에서 다시 적용하고 있는 기록. 다시 적용하는 중이 아니면 비어 있다. */
    public static Optional<ReplayRecord> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    static <T> T during(ReplayRecord record, Supplier<T> work) {
        CURRENT.set(record);
        try {
            return work.get();
        } finally {
            CURRENT.remove();
        }
    }
}
