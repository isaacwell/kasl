package dev.isaacwell.kasl.maintenance.internal;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 공개 화면과 관리자 화면에 보이는 시스템 점검 예정 안내. 안내 기간(시작 전 {@code kasl.maintenance.notice-lead-time}부터 끝 예정 시각까지)에만 나온다.
 *
 * @param startsAt
 *            점검 시작 예정 시각
 * @param endsAt
 *            점검 끝 예정 시각
 * @param reason
 *            보는 화면의 언어로 적은 짧은 내용. 그 언어로 적지 않았으면 {@code null}이고 화면은 일시만 보인다(다른 언어의 글로 대신하지 않는다)
 */
public record MaintenanceNotice(Instant startsAt, Instant endsAt, @Nullable String reason) {
}
