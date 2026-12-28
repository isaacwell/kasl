package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.PlanActionKind;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 이행 점검의 미흡 항목에 덧붙이는 조치 기록. 종류에 맞지 않는 칸의 값은 버린다.
 *
 * @param kind
 *            종류
 * @param doneOn
 *            완료일(조치 완료만. 비우면 오늘. 점검일이거나 그 뒤이고 오늘이거나 그 전)
 * @param doneBy
 *            조치한 사람이나 부서(조치 완료만, 선택, 100자)
 * @param note
 *            한 일(조치 완료) 또는 사유(기한 변경, 완료 취소). 필수, 2000자
 * @param evidence
 *            증빙이 있는 곳(조치 완료만, 선택, 1000자). 파일은 받지 않는다
 * @param newDueOn
 *            새 기한(기한 변경만. 오늘이거나 그 뒤이고 점검일부터 1년 안이며 지금 기한과 달라야 한다)
 */
public record PlanActionRequest(@Nullable PlanActionKind kind, @Nullable LocalDate doneOn, @Nullable String doneBy,
        @Nullable String note, @Nullable String evidence, @Nullable LocalDate newDueOn) {
}
