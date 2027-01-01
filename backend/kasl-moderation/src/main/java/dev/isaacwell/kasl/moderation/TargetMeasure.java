package dev.isaacwell.kasl.moderation;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 사이트의 <b>관리자 화면</b>에 표시할 조치 하나({@link ReportLookup#measures}). 사유와 신고 번호가 들어 있으므로 게시자나 방문자의 화면에 전달하지 않는다. 게시자의 화면은
 * {@link AuthorMeasure}를 사용한다.
 *
 * @param reportId
 *            신고의 번호. 관리자 화면의 신고 상세 주소는 {@code /reports/{번호}}다
 * @param ground
 *            조치의 출처
 * @param reason
 *            접수할 때 선택한 사유
 * @param illegalFilming
 *            불법촬영물등에 대한 조치인지(관리자가 처리하면서 표시한 신고 포함)
 * @param state
 *            조치의 상태
 * @param startedAt
 *            차단한 시각. 차단하지 않고 삭제했으면 삭제한 시각이다. 0.1.x에서 끝난 조치 가운데 시각이 남아 있지 않은 것은 {@code null}
 * @param until
 *            임시조치가 끝나는 시각. 임시조치 중이 아니면 {@code null}
 * @param endedAt
 *            해제하거나 삭제한 시각. 진행 중이면 {@code null}
 * @param disclosure
 *            게시자에게 알려도 되는 범위
 */
public record TargetMeasure(long reportId, MeasureGround ground, ReportReason reason, boolean illegalFilming,
        MeasureState state, @Nullable Instant startedAt, @Nullable Instant until, @Nullable Instant endedAt,
        AuthorDisclosure disclosure) {
}
