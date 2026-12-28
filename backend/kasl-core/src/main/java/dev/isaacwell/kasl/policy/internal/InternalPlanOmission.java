package dev.isaacwell.kasl.policy.internal;

import java.time.Instant;

/**
 * 내부 관리계획을 안전성 확보조치 기준 제4조 ① 단서로 생략한다는 기록. 사이트에 하나뿐이다. 대시보드의 사이트 공개 준비와 점검 알림, 초안 작성 도우미의 단서 안내가 모두 이 값을
 * 읽는다({@link InternalPlanOmissions}).
 *
 * <p>
 * 생략해도 안전조치(제5조~제13조)와 개인정보취급자 교육(보호법 제28조 ②)의 의무는 그대로다.
 *
 * @param entity
 *            고른 구분(소상공인·개인·단체)
 * @param recordedAt
 *            고른 시각
 * @param recordedByName
 *            고른 관리자의 그때 표시 이름
 */
public record InternalPlanOmission(InternalPlanOmissionGround entity, Instant recordedAt, String recordedByName) {
}
