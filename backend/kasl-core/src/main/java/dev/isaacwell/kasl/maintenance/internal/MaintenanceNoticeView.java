package dev.isaacwell.kasl.maintenance.internal;

import org.jspecify.annotations.Nullable;

/**
 * 시스템 점검 예정 안내 API({@code GET /api/public/maintenance-notice})의 응답.
 *
 * @param notice
 *            지금 보일 안내. 안내 기간이 아니거나 적은 일정이 없으면 {@code null}
 */
public record MaintenanceNoticeView(@Nullable MaintenanceNotice notice) {
}
