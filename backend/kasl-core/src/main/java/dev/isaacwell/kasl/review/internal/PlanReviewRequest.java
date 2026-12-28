package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 내부 관리계획 이행 점검 저장 요청.
 *
 * @param reviewedOn
 *            점검일(한국 시간). 없으면 오늘. 오늘보다 뒤일 수 없다
 * @param checklistRevision
 *            화면이 받은 항목 목록의 버전({@link dev.isaacwell.kasl.compliance.ComplianceDefaults#INTERNAL_PLAN_ITEMS_REVISION}).
 *            서버의 버전과 다르면 409
 * @param checkedText
 *            화면이 받은 문장들의 표시({@code form().checklist().checkedText()}). 그 사이에 문장이 달라졌으면 409
 * @param groups
 *            묶음마다의 답. 모든 묶음이 하나씩 꼭 있다
 * @param summary
 *            종합 의견(선택, 2000자): 점검에 참여한 사람, 점검 방법, 대표자 보고 여부처럼 묶음에 담기지 않는 것
 */
public record PlanReviewRequest(@Nullable LocalDate reviewedOn, @Nullable String checklistRevision,
        @Nullable String checkedText, @Nullable List<PlanGroupRequest> groups,
        @Size(max = 2000) @Nullable String summary) {

}
