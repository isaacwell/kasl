package dev.isaacwell.kasl.policy.internal;

import org.jspecify.annotations.Nullable;

/**
 * 내부 관리계획을 생략한다고 기록하는 요청. 안전성 확보조치 기준 제4조 ① 단서의 두 조건을 모두 받는다.
 *
 * @param entity
 *            소상공인·개인·단체 가운데 어느 것인지. 꼭 고른다
 * @param underTenThousand
 *            처리하는 정보주체가 1만 명 미만인지. 참이어야 기록한다
 */
public record InternalPlanOmissionRequest(@Nullable InternalPlanOmissionGround entity, boolean underTenThousand) {
}
