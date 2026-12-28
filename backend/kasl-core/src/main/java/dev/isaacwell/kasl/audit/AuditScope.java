package dev.isaacwell.kasl.audit;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * 어떤 일을 하는 동안 그 안에서 남는 감사 기록 모두에 붙는 경로와 상세. AI 도우미가 사람 대신 서비스를 부를 때 쓴다: 서비스가 남기는 기록에 {@code channel = AI_ASSISTANT}와 대화
 * 식별자를 붙이되, 행위자는 그대로 로그인한 관리자다.
 *
 * <p>
 * 기록 쪽에서 {@link AuditEntry#channel()}을 직접 정한 항목이 먼저이고, 상세는 항목의 값이 이 범위의 값보다 앞선다. 같은 스레드 안에서만 유효하다.
 */
@ModuleApi
public final class AuditScope {

    private static final ThreadLocal<@Nullable Scope> CURRENT = new ThreadLocal<>();

    private AuditScope() {
    }

    /**
     * 범위의 값.
     *
     * @param channel
     *            경로
     * @param detail
     *            모든 기록에 더할 상세
     */
    public record Scope(AuditChannel channel, Map<String, @Nullable Object> detail) {

        public Scope {
            detail = Collections.unmodifiableMap(new LinkedHashMap<>(detail));
        }
    }

    /** 지금 스레드의 범위. 없으면 {@code null}. */
    public static @Nullable Scope current() {
        return CURRENT.get();
    }

    /**
     * 범위 안에서 실행한다. 끝나면(예외여도) 이전 범위로 돌아간다.
     */
    public static <T> T with(AuditChannel channel, Map<String, @Nullable Object> detail, Supplier<T> action) {
        Scope previous = CURRENT.get();
        CURRENT.set(new Scope(channel, detail));
        try {
            return action.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }
}
