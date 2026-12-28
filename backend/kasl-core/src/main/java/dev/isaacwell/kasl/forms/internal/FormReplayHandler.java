package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;

/**
 * 복원 뒤 다시 적용: 폼 제출의 파기. 복원된 DB에는 백업 뒤에 파기한 제출이 되살아나 있다. 기록대로 다시 지운다. 여러 번 실행해도 결과가 같다.
 */
public class FormReplayHandler implements ReplayHandler {

    private final FormSubmissionService submissions;

    /**
     * @param submissions
     *            제출 서비스
     */
    public FormReplayHandler(FormSubmissionService submissions) {
        this.submissions = submissions;
    }

    @Override
    public String kind() {
        return FormSubmissionService.REPLAY_PURGE;
    }

    @Override
    public ReplayResult apply(ReplayRecord record) {
        long id;
        try {
            id = Long.parseLong(record.target()
                    .id());
        } catch (NumberFormatException e) {
            return ReplayResult.skipped("제출의 id가 숫자가 아닙니다");
        }
        return submissions.purgeForReplay(id) ? ReplayResult.applied() : ReplayResult.skipped("이미 없는 제출입니다");
    }
}
