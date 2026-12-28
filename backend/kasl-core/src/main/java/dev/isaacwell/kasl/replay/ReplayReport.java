package dev.isaacwell.kasl.replay;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 다시 적용 실행의 결과.
 *
 * @param dryRun
 *            미리 보기였는지
 * @param outcomes
 *            기록마다의 결과(적용한 순서)
 * @param unreadableLines
 *            읽지 못한 줄({@code 파일:줄 번호}). 쓰는 도중 앱이 죽어 끊긴 줄이 여기에 들어간다. 그 트랜잭션은 커밋되지 않았으므로 적용할 것이 없다
 * @param finishers
 *            마무리 작업마다의 결과
 * @param unreadableEntries
 *            읽지 못해 운영자가 확인해야 하는 것: 이름이 규칙에 맞지 않는 파일과 하위 폴더, 열 수 없는 파일, 파일 가운데의 깨진 줄({@code 파일:줄 번호}). 하나라도 있으면 미리 보기도
 *            0이 아닌 코드로 끝난다
 * @param filesInRange
 *            시작 시각의 날짜부터의 기록 파일 수. 0이면 그 기간의 기록 파일이 폴더에 없다(내려받지 않았거나 다른 폴더다)
 * @param completedBefore
 *            이 DB에서 앞서 다시 적용을 끝낸 시각. 없으면 {@code null}
 * @param appStartedAt
 *            이 DB로 앱이 일반(웹) 모드로 가동을 시작한 가장 최근 시각. 없으면 {@code null}
 */
public record ReplayReport(boolean dryRun, List<Outcome> outcomes, List<String> unreadableLines,
        List<FinisherOutcome> finishers, List<String> unreadableEntries, int filesInRange,
        @Nullable Instant completedBefore, @Nullable Instant appStartedAt) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public ReplayReport {
        outcomes = List.copyOf(outcomes);
        unreadableLines = List.copyOf(unreadableLines);
        finishers = List.copyOf(finishers);
        unreadableEntries = List.copyOf(unreadableEntries);
    }

    /**
     * 읽지 못한 파일이 없는 결과(마무리 작업과 테스트가 쓴다).
     */
    public ReplayReport(boolean dryRun, List<Outcome> outcomes, List<String> unreadableLines,
            List<FinisherOutcome> finishers) {
        this(dryRun, outcomes, unreadableLines, finishers, List.of(), 1, null, null);
    }

    /**
     * 주어진 결과의 기록 수.
     */
    public long count(ReplayStatus status) {
        return outcomes.stream()
                .filter(outcome -> outcome.status() == status)
                .count();
    }

    /**
     * 운영자가 확인해야 할 것이 없는지: 실패한 기록, 처리기 없는 기록, 읽지 못한 파일·폴더·줄, 실패한 마무리 작업이 없다.
     */
    public boolean clean() {
        return count(ReplayStatus.FAILED) == 0 && count(ReplayStatus.NO_HANDLER) == 0 && inputReadable()
                && finishers.stream()
                        .allMatch(FinisherOutcome::succeeded);
    }

    /**
     * 이 실행을 "다시 적용을 끝냄"으로 적어도 되는지: 깨끗하게 끝났고, 그 기간의 기록 파일이 폴더에 하나라도 있었다.
     *
     * <p>
     * 파일이 하나도 없는 실행은 아무것도 적용하지 않았다. 기록을 내려받지 않았거나 다른 폴더를 가리킨 것일 수 있는데, 이것을 끝냄으로 적으면 기록을 제대로 받은 다음 실행에서 모두 "앞서 끝낸 기록"으로
     * 건너뛰게 된다.
     */
    public boolean completable() {
        return clean() && filesInRange > 0;
    }

    /**
     * 기록 폴더를 빠짐없이 읽었는지. 거짓이면 적용할 기록이 빠졌을 수 있다.
     */
    public boolean inputReadable() {
        return unreadableEntries.isEmpty();
    }

    /**
     * 기록 하나의 결과.
     *
     * @param record
     *            기록
     * @param status
     *            결과
     * @param note
     *            짧은 설명
     */
    public record Outcome(ReplayRecord record, ReplayStatus status, @Nullable String note) {
    }

    /**
     * 마무리 작업 하나의 결과.
     *
     * @param name
     *            이름
     * @param succeeded
     *            성공했는지
     */
    public record FinisherOutcome(String name, boolean succeeded) {
    }
}
