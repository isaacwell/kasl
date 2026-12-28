package dev.isaacwell.kasl.retention.internal;

import dev.isaacwell.kasl.privacy.PrivacyHoldLinks;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보 처리자의 기록이 자동 삭제 보류에 묻는 자리의 구현. 기록이 이어진 보류가 살아 있거나 기록 자체에 보류가 걸렸으면 파기하지 않는다.
 */
public class RetentionPrivacyHoldLinks implements PrivacyHoldLinks {

    private final RetentionHoldOperations holds;

    /**
     * @param holds
     *            자동 삭제 보류
     */
    public RetentionPrivacyHoldLinks(RetentionHoldOperations holds) {
        this.holds = holds;
    }

    @Override
    public boolean covers(String recordType, long recordId, @Nullable Long holdId) {
        if (holdId != null && holds.find(holdId)
                .map(hold -> hold.activeOn(holds.today()))
                .orElse(false)) {
            return true;
        }
        return holds.holds(recordType, recordId);
    }

    @Override
    public boolean autoDeletionPaused() {
        return holds.autoDeletionPaused();
    }

    @Override
    public @Nullable Long memberHold(long memberId) {
        return holds.activeHold(RetentionHoldOperations.MEMBER_TYPE, memberId)
                .map(RetentionHold::id)
                .orElse(null);
    }

    @Override
    public Map<Long, Long> memberHolds(Collection<Long> memberIds) {
        return holds.activeHolds(RetentionHoldOperations.MEMBER_TYPE, memberIds)
                .stream()
                .collect(Collectors.toMap(RetentionHold::targetId, RetentionHold::id, (first, later) -> first));
    }

    @Override
    public Map<Long, Long> heldMembers(Collection<Long> holdIds) {
        return holds.activeAmong(holdIds)
                .stream()
                .flatMap(id -> holds.find(id)
                        .stream())
                .filter(hold -> RetentionHoldOperations.MEMBER_TYPE.equals(hold.targetType()))
                .collect(Collectors.toMap(RetentionHold::id, RetentionHold::targetId));
    }

    @Override
    public Set<Long> active(Collection<Long> holdIds) {
        return holds.activeAmong(holdIds);
    }
}
