package dev.isaacwell.kasl.accessibility.internal;

import org.jspecify.annotations.Nullable;

/**
 * 인증마크 공개 API({@code GET /api/public/accessibility-mark})의 응답.
 *
 * @param mark
 *            지금 보일 마크. 적은 것이 없거나 유효기간 밖이면 {@code null}
 */
public record AccessibilityMarkView(@Nullable AccessibilityMarkNotice mark) {
}
