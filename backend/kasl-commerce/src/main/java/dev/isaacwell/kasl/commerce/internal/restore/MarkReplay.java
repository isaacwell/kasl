package dev.isaacwell.kasl.commerce.internal.restore;

import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayResult;

/** 복원한 것을 감지하는 표시의 처리기. 적용할 것이 없지만, 처리기가 없는 기록은 다시 적용이 끝나지 않은 것으로 보고된다. */
public final class MarkReplay implements ReplayHandler {

    @Override
    public String kind() {
        return CommerceReplay.MARK;
    }

    @Override
    public ReplayResult apply(ReplayRecord record) {
        return ReplayResult.skipped("복원을 감지하는 표시입니다");
    }
}
