package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 개인정보 처리자의 기록이 자동 삭제 보류에 묻는 자리. 보류 영역이 구현한다: privacy는 보류에 기대지 않는다(영역 순환을 만들지 않는다). 보류 영역이 없는 구성에서는 {@link #NONE}을 쓴다.
 */
@ModuleApi
public interface PrivacyHoldLinks {

    /** 보류가 없는 구성. */
    PrivacyHoldLinks NONE = new PrivacyHoldLinks() {

        @Override
        public boolean covers(String recordType, long recordId, @Nullable Long holdId) {
            return false;
        }

        @Override
        public boolean autoDeletionPaused() {
            return false;
        }

        @Override
        public @Nullable Long memberHold(long memberId) {
            return null;
        }

        @Override
        public Map<Long, Long> memberHolds(Collection<Long> memberIds) {
            return Map.of();
        }

        @Override
        public Map<Long, Long> heldMembers(Collection<Long> holdIds) {
            return Map.of();
        }

        @Override
        public Set<Long> active(Collection<Long> holdIds) {
            return Set.of();
        }
    };

    /**
     * 이 기록을 지금 살아 있는 보류가 덮는지: 기록이 이어진 보류({@code holdId})가 끝나지 않았거나, 이 기록 자체에 보류가 걸렸다. 덮으면 자동 파기와 관리자 파기가 건너뛴다.
     *
     * @param recordType
     *            기록 종류({@link PrivacyFeature#REQUEST_TYPE} 등)
     * @param recordId
     *            기록의 id
     * @param holdId
     *            기록이 이어진 보류. 없으면 {@code null}
     */
    boolean covers(String recordType, long recordId, @Nullable Long holdId);

    /**
     * 백업에서 복원한 뒤 사라진 보류를 다시 등록할 때까지 자동 파기를 쉬어야 하는지. 자동 파기가 지우기 전에 묻는다.
     */
    boolean autoDeletionPaused();

    /**
     * 그 회원에게 걸린 살아 있는 보류 가운데 가장 먼저 등록한 것의 id. 회원의 요구를 접수할 때 보류에 잇는다. 없으면 {@code null}.
     */
    @Nullable
    Long memberHold(long memberId);

    /**
     * 여러 회원의 {@link #memberHold(long)}. 살아 있는 보류가 있는 회원만 담는다(회원 id → 보류 id). 요구의 목록이 최고관리자 전용인지 한 번에 정할 때 쓴다.
     */
    Map<Long, Long> memberHolds(Collection<Long> memberIds);

    /** 그 보류들 가운데 회원에게 걸려 지금 살아 있는 것(보류 id → 회원 id). 보류 뒤에 이어진 요구를 보류 화면에 보일 때 쓴다. */
    Map<Long, Long> heldMembers(Collection<Long> holdIds);

    /** 그 보류들 가운데 지금 살아 있는 것. */
    Set<Long> active(Collection<Long> holdIds);
}
