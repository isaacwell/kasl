package dev.isaacwell.kasl.status.internal;

import dev.isaacwell.kasl.status.HostJobProblem;
import dev.isaacwell.kasl.status.HostJobState;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 운영자 정기 작업 하나의 지금 상태 ({@link OperatorTasks}).
 *
 * @param job
 *            작업 이름({@code server-access-review}, {@code restore-drill})
 * @param lastDoneAt
 *            마지막으로 적은 시각. 기록이 없거나 읽을 수 없으면 {@code null}
 * @param result
 *            마지막 결과({@code OK}이면 이상 없음, {@code FAILED}이면 문제 있음). 기록이 없거나 읽을 수 없으면 {@code null}
 * @param message
 *            운영자가 적은 설명(점검한 범위와 결과). 없으면 {@code null}
 * @param dueBy
 *            다음 기한. 기록이 있으면 서버가 적은 시각, 없으면 처음 없던 때부터 한 주기 뒤. 알 수 없으면 {@code null}
 * @param problem
 *            알릴 문제. 없으면 {@code null}
 */
public record OperatorTaskStatus(String job, @Nullable Instant lastDoneAt, @Nullable HostJobState result,
        @Nullable String message, @Nullable Instant dueBy, @Nullable HostJobProblem problem) {

    /** 작업 이름을 사람이 읽는 이름으로 푸는 메시지 키. */
    public String jobLabelKey() {
        return HostJobAlerts.jobLabelKey(job);
    }

    /** 문제를 사람이 읽는 글로 푸는 메시지 키. 문제가 없으면 {@code null}. */
    public @Nullable String problemLabelKey() {
        return problem == null ? null : "kasl.operator-task.problem." + problem.code();
    }
}
