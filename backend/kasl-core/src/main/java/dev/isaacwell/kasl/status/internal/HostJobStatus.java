package dev.isaacwell.kasl.status.internal;

import dev.isaacwell.kasl.status.HostJobState;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 서버 작업 하나의 결과 ({@code status/<작업>.json}).
 *
 * @param job
 *            작업 이름(파일 이름에서 {@code .json}을 뗀 값)
 * @param state
 *            상태
 * @param startedAt
 *            시작 시각. 읽을 수 없으면 {@code null}
 * @param finishedAt
 *            끝난 시각. 실행 중이거나 읽을 수 없으면 {@code null}
 * @param message
 *            짧은 설명. 읽을 수 없는 파일이면 그 이유(개발자용)
 * @param nextExpectedBy
 *            다음 결과가 나와야 하는 시각. 없으면 {@code null}
 * @param details
 *            작업별 상세. 없으면 빈 맵
 */
public record HostJobStatus(String job, HostJobState state, @Nullable Instant startedAt, @Nullable Instant finishedAt,
        @Nullable String message, @Nullable Instant nextExpectedBy, Map<String, Object> details) {

    /**
     * 맵을 바뀌지 않게 복사한다.
     */
    public HostJobStatus {
        details = Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }

    /**
     * 읽을 수 없는 파일의 결과.
     *
     * @param job
     *            작업 이름
     * @param reason
     *            읽지 못한 이유
     */
    public static HostJobStatus unreadable(String job, String reason) {
        return new HostJobStatus(job, HostJobState.UNREADABLE, null, null, reason, null, Map.of());
    }

    /**
     * 지연됐는지: 다음 결과가 나와야 하는 시각이 지났다.
     *
     * <p>
     * 앱은 작업별 주기를 알지 않는다. "26시간 넘게 성공하지 않음" 같은 기준은 작업이 {@code next_expected_by}로 스스로 알린다. 실패한 작업도 이 시각이 지나기 전에는 지연이
     * 아니다(실패는 {@link #state()}로 따로 알린다). 읽을 수 없는 파일은 이 시각을 알 수 없으므로 지연으로 보지 않는다.
     *
     * @param now
     *            지금 시각
     */
    public boolean isOverdue(Instant now) {
        return nextExpectedBy != null && now.isAfter(nextExpectedBy);
    }

    /**
     * 알릴 일이 있는지: 실패, 거부, 읽을 수 없음, 지연 가운데 하나.
     *
     * @param now
     *            지금 시각
     */
    public boolean needsAttention(Instant now) {
        return state == HostJobState.FAILED || state == HostJobState.REJECTED || state == HostJobState.UNREADABLE
                || isOverdue(now);
    }
}
