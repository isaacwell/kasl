package dev.isaacwell.kasl.status.internal;

import dev.isaacwell.kasl.status.HostJobProblem;

/**
 * 지금 알릴 서버 작업의 문제 하나 ({@link HostJobAlerts#issues()}).
 *
 * @param job
 *            작업 이름(예: {@code backup})
 * @param problem
 *            문제 종류
 */
public record HostJobIssue(String job, HostJobProblem problem) {

    /** 작업 이름을 사람이 읽는 이름으로 푸는 메시지 키. */
    public String jobLabelKey() {
        return HostJobAlerts.jobLabelKey(job);
    }

    /** 문제 종류를 사람이 읽는 글로 푸는 메시지 키. */
    public String problemLabelKey() {
        return "kasl.host-job.problem." + problem.code();
    }
}
