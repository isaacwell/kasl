package dev.isaacwell.kasl.moderation;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 게시자 본인에게 표시해도 되는 조치 하나({@link ReportLookup#authorMeasures}). 신고한 사람, 신고 사유와 내용, 처리 메모는 항목이 없으므로 화면이나 응답에 그대로 실어도 된다.
 *
 * <p>
 * 이 값을 저장해 두었다가 표시하지 않는다: 관리자가 나중에 불법촬영물등으로 표시하면 표시해도 되는 범위가 줄어든다. 화면을 만들 때마다 조회한다.
 *
 * @param state
 *            조치의 상태
 * @param startedAt
 *            숨김 처리한 시각. 숨김 처리 없이 삭제했으면 삭제한 시각이다. 0.1.x에서 끝난 조치 가운데 시각이 남아 있지 않은 것은 {@code null}
 * @param until
 *            임시조치가 끝나는 시각. 임시조치 중이 아니거나 {@code factOnly}이면 {@code null}
 * @param endedAt
 *            해제하거나 삭제한 시각. 진행 중이면 {@code null}
 * @param factOnly
 *            참이면 숨김 처리되었거나 삭제되었다는 사실만 표시한다. 기한, 근거, 신고가 있었다는 것은 표시하지 않는다
 * @param notified
 *            거짓이면 게시자에게 개별 통지를 하지 않기로 한 조치다. 화면에는 표시해도 되지만 사이트가 이 조치로 메일이나 알림을 보내지 않는다
 * @param objection
 *            의견 제출의 상태. 의견을 받지 않는 조치이면 {@code null}
 * @param legalBasis
 *            법적 요청에 따른 조치이면 그 근거의 이름({@link ReportLookup#legalBlockBasis}와 같은 값). 아니면 {@code null}
 */
public record AuthorMeasure(MeasureState state, @Nullable Instant startedAt, @Nullable Instant until,
        @Nullable Instant endedAt, boolean factOnly, boolean notified, @Nullable ObjectionStatus objection,
        @Nullable String legalBasis) {
}
