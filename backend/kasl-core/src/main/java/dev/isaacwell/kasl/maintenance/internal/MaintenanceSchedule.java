package dev.isaacwell.kasl.maintenance.internal;

import java.time.Instant;
import java.util.Map;

/**
 * 최고관리자가 적은 점검 일정 하나. 관리자 화면이 보는 모양이다.
 *
 * @param startsAt
 *            점검 시작 예정 시각
 * @param endsAt
 *            점검 끝 예정 시각
 * @param reasons
 *            방문자에게 보이는 짧은 내용: 언어(BCP 47) → 글. 적지 않은 언어는 없다
 * @param ended
 *            끝 예정 시각이 지났는지(공개 화면에 더는 보이지 않는다)
 * @param updatedByName
 *            마지막으로 적은 관리자
 * @param updatedAt
 *            마지막으로 적은 시각
 * @param version
 *            버전(고칠 때 함께 보낸다)
 */
public record MaintenanceSchedule(Instant startsAt, Instant endsAt, Map<String, String> reasons, boolean ended,
        String updatedByName, Instant updatedAt, long version) {
}
