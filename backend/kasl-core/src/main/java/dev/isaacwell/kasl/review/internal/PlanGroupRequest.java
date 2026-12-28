package dev.isaacwell.kasl.review.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 이행 점검 저장 요청의 묶음 하나.
 *
 * @param key
 *            묶음의 키
 * @param answer
 *            답. 꼭 있다
 * @param checks
 *            더 적을 것이 있는 확인할 것: 사실이 아닌 것(모두), 지난 점검에서 고치기로 했는데 이번에 사실이라고 답한 것
 */
public record PlanGroupRequest(@Nullable String key, @Nullable PlanGroupAnswer answer,
        @Nullable List<PlanCheckRequest> checks) {
}
