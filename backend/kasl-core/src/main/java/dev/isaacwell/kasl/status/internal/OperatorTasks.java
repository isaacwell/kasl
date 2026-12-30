package dev.isaacwell.kasl.status.internal;

import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.status.HostJobProblem;
import dev.isaacwell.kasl.status.HostJobState;
import java.time.Clock;
import java.time.Instant;
import java.time.Period;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 운영자가 손으로 하는 정기 작업(매월 서버 접속기록 점검, 매년 복원 연습)의 마지막 실시와 밀림 ({@code docs/manual/operator/11-appendix.md} "운영 주기표").
 *
 * <p>
 * 두 작업은 서버 밖이나 사람의 손에서 일어나므로 서버 도구가 돌리지 않는다. 운영자가 끝낸 뒤 서버에서 {@code kasl-status record}로 결과를 적으면 다른 서버 작업처럼
 * {@code status/<작업>.json}이 생기고, 앱은 그 파일을 읽어 최고관리자 대시보드에 마지막 실시일과 다음 기한을 보이고 밀리면 점검 알림을 띄운다. 운영 알림 메일은 보내지 않는다 (몇 주씩
 * 밀리는 일이라 24시간마다 다시 보내는 메일은 맞지 않다).
 *
 * <ul>
 * <li>밀림: 결과 파일의 {@code next_expected_by}(서버가 적은 다음 기한)가 지났다. 앱은 주기를 따로 세지 않는다({@link HostJobStatus#isOverdue}).
 * <li>문제 있음: 마지막 결과가 {@code failed}(점검에서 이상을 찾았거나 복원 연습이 실패했다).
 * <li>기록 없음: 결과 파일이 처음 없던 때({@code kasl.host_job_missing}, 서버 작업의 "결과 없음"과 같은 자리)부터 작업의 주기가 지나도록 없다. 처음 연 사이트가 바로 알림을
 * 받지 않게 한 주기를 기다린다.
 * <li>자체 구성으로 바꾼 역할: 복원 연습은 {@code backup} 역할에 딸린다. 그 역할이 자체 구성이면 파일이 없는 것이 정상이라 보이지도 알리지도 않는다(자체 도구가 쓰면 같은 규칙). 서버
 * 접속기록 점검은 역할 스위치가 없어 늘 본다(서버 접속기록 내보내기와 같다).
 * </ul>
 *
 * <p>
 * 결과 파일 폴더({@code kasl.status.dir})를 설정하지 않은 개발 환경에서는 아무것도 보이지 않는다.
 */
public class OperatorTasks {

    /** 매월 서버 접속기록 점검(R-SAFE 제8조 ②). 끝난 달의 기록을 다음 달 안에 점검한다. */
    public static final String SERVER_ACCESS_REVIEW = "server-access-review";

    /** 매년 복원 연습·재해 훈련(R-SAFE 제11조). */
    public static final String RESTORE_DRILL = "restore-drill";

    private static final List<Task> TASKS = List.of(new Task(SERVER_ACCESS_REVIEW, null,
            ComplianceDefaults.ACCESS_REVIEW_INTERVAL),
            new Task(RESTORE_DRILL, "backup",
                    ComplianceDefaults.RESTORE_DRILL_INTERVAL));

    private final HostJobStatusReader statusReader;

    private final boolean statusConfigured;

    private final Set<String> externalRoles;

    private final HostJobMissingStore missingStore;

    private final Clock clock;

    /**
     * @param statusReader
     *            서버 작업 결과
     * @param statusConfigured
     *            결과 파일 폴더({@code kasl.status.dir})를 설정했는지
     * @param externalRoles
     *            자체 구성으로 바꾼 역할({@code kasl.status.external-roles})
     * @param jdbcClient
     *            결과 없음의 기준 시각을 두는 DB
     * @param clock
     *            현재 시각의 출처
     */
    public OperatorTasks(HostJobStatusReader statusReader, boolean statusConfigured, List<String> externalRoles,
            JdbcClient jdbcClient, Clock clock) {
        this.statusReader = statusReader;
        this.statusConfigured = statusConfigured;
        this.externalRoles = Set.copyOf(externalRoles);
        this.missingStore = new HostJobMissingStore(jdbcClient);
        this.clock = clock;
    }

    /**
     * 결과 없음의 기준 시각을 적고 지운다. 예약 작업만 부른다(조회는 읽기만 한다).
     */
    public void recordMissing() {
        if (!statusConfigured) {
            return;
        }
        Instant now = clock.instant();
        for (Task task : TASKS) {
            if (statusReader.read(task.job())
                    .isPresent() || external(task)) {
                missingStore.clear(task.job());
            } else {
                missingStore.markMissing(task.job(), now);
            }
        }
    }

    /**
     * 대시보드에 보일 작업마다의 지금 상태. 결과 파일 폴더가 없으면 빈 목록이고, 자체 구성으로 바꾼 역할의 작업은 파일이 없으면 빠진다.
     */
    public List<OperatorTaskStatus> current() {
        if (!statusConfigured) {
            return List.of();
        }
        Instant now = clock.instant();
        List<OperatorTaskStatus> statuses = new ArrayList<>();
        for (Task task : TASKS) {
            Optional<HostJobStatus> found = statusReader.read(task.job());
            if (found.isEmpty()) {
                if (external(task)) {
                    continue;
                }
                // 처음 없던 때부터 센다. 예약 작업이 아직 적지 않았으면 지금부터 센다
                Instant dueBy = firstDue(task, missingStore.since(task.job())
                        .orElse(now));
                statuses.add(new OperatorTaskStatus(task.job(), null, null, null, dueBy, now.isAfter(dueBy)
                        ? HostJobProblem.MISSING
                        : null));
                continue;
            }
            HostJobStatus status = found.get();
            HostJobProblem problem = null;
            if (status.state() == HostJobState.UNREADABLE) {
                problem = HostJobProblem.UNREADABLE;
            } else if (status.state() == HostJobState.FAILED || status.state() == HostJobState.REJECTED) {
                problem = HostJobProblem.FAILED;
            } else if (status.isOverdue(now)) {
                problem = HostJobProblem.OVERDUE;
            }
            boolean readable = status.state() != HostJobState.UNREADABLE;
            statuses.add(new OperatorTaskStatus(task.job(), status.finishedAt(), readable ? status.state() : null,
                    readable ? status.message() : null, status.nextExpectedBy(), problem));
        }
        return List.copyOf(statuses);
    }

    /**
     * 지금 알릴 것(밀림, 문제 있음, 기록 없음, 읽을 수 없음).
     */
    public List<OperatorTaskStatus> issues() {
        return current().stream()
                .filter(status -> status.problem() != null)
                .toList();
    }

    /**
     * 결과가 없는 작업의 첫 기한. 서버 접속기록 점검은 처음 없던 달의 기록을 다음 달 말까지 점검하고(서버 도구가 결과를 적을 때의 다음 기한과 같은 셈), 나머지는 한 주기 뒤다.
     */
    private static Instant firstDue(Task task, Instant since) {
        ZonedDateTime from = ZonedDateTime.ofInstant(since, KstTime.ZONE);
        if (SERVER_ACCESS_REVIEW.equals(task.job())) {
            return KstTime.startOfDay(YearMonth.from(from)
                    .plusMonths(2)
                    .atDay(1));
        }
        return from.plus(task.interval())
                .toInstant();
    }

    private boolean external(Task task) {
        return task.role() != null && externalRoles.contains(task.role());
    }

    private record Task(String job, @Nullable String role, Period interval) {
    }
}
