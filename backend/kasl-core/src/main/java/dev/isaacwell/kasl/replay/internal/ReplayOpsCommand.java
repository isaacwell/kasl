package dev.isaacwell.kasl.replay.internal;

import dev.isaacwell.kasl.ops.OpsCommand;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsInvocation;
import dev.isaacwell.kasl.ops.OpsOption;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayReport.FinisherOutcome;
import dev.isaacwell.kasl.replay.ReplayReport.Outcome;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayStatus;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * {@code replay --since=<시각> [--dry-run] [--exclude=<기록 표시나 종류>] [--reapply] [--after-app-start]}: 복원 뒤 점검 모드에서 기록을 다시
 * 적용한다 ({@code docs/manual/operator/05-server-commands.md} "replay: 복원 뒤 다시 적용").
 *
 * <p>
 * 기록마다 한 줄과 끝에 요약을 표준 출력에 쓴다. 실패한 기록, 처리기 없는 기록, 읽지 못한 파일·폴더·줄(미리 보기 포함), 실패한 마무리 작업이 있으면 0이 아닌 코드로 끝나 복원 스크립트가 점검 모드를
 * 끄지 않게 한다. 미리 보기도 상태를 바꾸는 명령으로 다뤄 사유를 받는다(같은 명령의 규칙을 인자에 따라 바꾸지 않는다).
 */
public class ReplayOpsCommand implements OpsCommand {

    /** 명령 이름. */
    public static final String NAME = "replay";

    private static final String SINCE = "since";

    private static final String DRY_RUN = "dry-run";

    private static final String EXCLUDE = "exclude";

    private static final String REAPPLY = "reapply";

    private static final String AFTER_APP_START = "after-app-start";

    private final ReplayRunner runner;

    private final @Nullable Path maintenanceMarker;

    private final List<ReplayReview> reviews;

    /**
     * @param runner
     *            다시 적용 실행기
     * @param maintenanceMarker
     *            점검 모드 표시 파일({@code kasl.maintenance.marker}). {@code null}이 아니면 실제로 적용하기 전에 이 파일이 있는지 확인한다. 실행 스크립트의
     *            인자 해석과 앱의 해석이 어긋나도 점검 모드 밖에서 적용되지 않게 하는 두 번째 확인이다
     * @param reviews
     *            끝에 알릴 것을 덧붙이는 자리
     */
    public ReplayOpsCommand(ReplayRunner runner, @Nullable Path maintenanceMarker, List<ReplayReview> reviews) {
        this.reviews = List.copyOf(reviews);
        this.runner = runner;
        this.maintenanceMarker = maintenanceMarker;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String descriptionKey() {
        return "kasl.ops.replay.description";
    }

    @Override
    public boolean mutating() {
        return true;
    }

    @Override
    public List<OpsOption> options() {
        return List.of(OpsOption.required(SINCE, "kasl.ops.replay.option.since"),
                OpsOption.flag(DRY_RUN, "kasl.ops.replay.option.dry-run"),
                OpsOption.optional(EXCLUDE, "kasl.ops.replay.option.exclude"),
                OpsOption.flag(REAPPLY, "kasl.ops.replay.option.reapply"), OpsOption.flag(AFTER_APP_START,
                        "kasl.ops.replay.option.after-app-start"));
    }

    @Override
    public int run(OpsInvocation invocation) {
        String sinceText = invocation.option(SINCE);
        Instant since;
        try {
            since = OffsetDateTime.parse(sinceText == null ? "" : sinceText)
                    .toInstant();
        } catch (DateTimeParseException e) {
            invocation.println("kasl.ops.replay.bad-since", String.valueOf(sinceText));
            return OpsExitCode.USAGE;
        }
        boolean dryRun = invocation.flag(DRY_RUN);
        Path marker = maintenanceMarker;
        if (!dryRun && marker != null && !Files.exists(marker, LinkOption.NOFOLLOW_LINKS)) {
            invocation.println("kasl.ops.replay.maintenance-required");
            return OpsExitCode.USAGE;
        }
        ReplayOptions options = new ReplayOptions(since, dryRun, new HashSet<>(invocation.optionValues(EXCLUDE)),
                invocation.flag(REAPPLY), invocation.flag(AFTER_APP_START));
        ReplayReport report = runner.run(options);

        for (Outcome outcome : report.outcomes()) {
            String note = outcome.note() == null ? "" : "  " + outcome.note();
            invocation.out()
                    .println(outcome.record()
                            .at() + "  "
                            + outcome.record()
                                    .id()
                            + "  " + outcome.record()
                                    .kind()
                            + "  " + outcome.record()
                                    .target()
                                    .type()
                            + "/" + outcome.record()
                                    .target()
                                    .id()
                            + "  " + invocation.message("kasl.ops.replay.status." + outcome.status()
                                    .name())
                            + note);
        }
        for (String line : report.unreadableLines()) {
            invocation.println("kasl.ops.replay.unreadable", line);
        }
        for (String entry : report.unreadableEntries()) {
            invocation.println("kasl.ops.replay.unreadable-entry", entry);
        }
        if (report.filesInRange() == 0) {
            invocation.println("kasl.ops.replay.no-files", since.toString());
        }
        Instant completedBefore = report.completedBefore();
        if (completedBefore != null && report.count(ReplayStatus.STALE) > 0) {
            invocation.println("kasl.ops.replay.stale", completedBefore.toString());
        }
        Instant appStartedAt = report.appStartedAt();
        if (appStartedAt != null && report.count(ReplayStatus.APP_STARTED) > 0) {
            invocation.println("kasl.ops.replay.app-started", appStartedAt.toString());
        }
        for (FinisherOutcome finisher : report.finishers()) {
            invocation.println(
                    finisher.succeeded() ? "kasl.ops.replay.finisher-ok" : "kasl.ops.replay.finisher-failed",
                    finisher.name());
        }
        if (!report.dryRun() && report.finishers()
                .isEmpty()) {
            invocation.println("kasl.ops.replay.no-finishers");
        }
        invocation.println(report.dryRun() ? "kasl.ops.replay.summary-dry-run" : "kasl.ops.replay.summary",
                count(report, ReplayStatus.APPLIED), count(report, ReplayStatus.APPLIED_CLOSED),
                count(report, ReplayStatus.SKIPPED), count(report, ReplayStatus.FAILED),
                count(report, ReplayStatus.NO_HANDLER), count(report, ReplayStatus.EXCLUDED),
                Integer.toString(report.unreadableLines()
                        .size()),
                count(report, ReplayStatus.PLANNED), Integer.toString(report.unreadableEntries()
                        .size()),
                Long.toString(report.count(ReplayStatus.STALE) + report.count(ReplayStatus.APP_STARTED)));
        for (ReplayReview review : reviews) {
            review.review(report, invocation);
        }
        if (!report.inputReadable()) {
            // 미리 보기여도 0으로 끝내지 않는다: 읽지 못한 파일에 적용할 기록이 있을 수 있다
            return OpsExitCode.FAILED;
        }
        if (report.dryRun() || report.clean()) {
            return OpsExitCode.OK;
        }
        return OpsExitCode.FAILED;
    }

    private static String count(ReplayReport report, ReplayStatus status) {
        return Long.toString(report.count(status));
    }
}
