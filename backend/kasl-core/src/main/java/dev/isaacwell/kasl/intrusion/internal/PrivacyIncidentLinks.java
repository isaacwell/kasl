package dev.isaacwell.kasl.intrusion.internal;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 이미 있는 유출 사고를 침해사고 기록에 연결하는 일. 개인정보 기록 영역의 내부를 이 영역이 사용하지 않게 그쪽이 구현한다.
 */
public interface PrivacyIncidentLinks {

    /**
     * 유출 사고를 침해사고 기록에 연결한다. 침해사고 기록을 잠근 트랜잭션 안에서 부른다. 감사 로그 {@code privacy.incident.intrusion-link}.
     *
     * @param privacyIncidentId
     *            유출 사고
     * @param version
     *            화면이 읽은 유출 사고의 버전
     * @param intrusionIncidentId
     *            열려 있는 침해사고 기록
     * @param updatedByName
     *            기록한 관리자
     * @param now
     *            지금
     * @return 유출 사고에 적혀 있던 침해사고 신고
     * @throws NotFoundException
     *             없는 유출 사고(404)
     * @throws ConflictException
     *             종결했거나, 이미 연결했거나, 외부의 불법 접근이 아니거나, 버전이 맞지 않을 때(409)
     */
    ClearedReport link(long privacyIncidentId, long version, long intrusionIncidentId, String updatedByName,
            Instant now);

    /**
     * 유출 사고에 적혀 있던 침해사고 신고.
     *
     * @param status
     *            신고
     * @param reportedAt
     *            신고한 때
     * @param note
     *            메모
     * @param lateReason
     *            유출 사고의 기한을 넘긴 이유(유출 사고에도 그대로 남는다)
     */
    record ClearedReport(@Nullable IntrusionReportStatus status, @Nullable Instant reportedAt,
            @Nullable String note, @Nullable String lateReason) {

        /** 신고했거나 하지 않아도 되는 이유를 입력한 기록이 있는지. 비었거나 "아직 안 함"이면 옮길 것이 없다. */
        public boolean settled() {
            return status != null && status != IntrusionReportStatus.PENDING;
        }
    }
}
