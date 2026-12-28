package dev.isaacwell.kasl.review.internal;

/**
 * 그 해의 공휴일(선거일·임시공휴일 포함)을 확인했다는 기록.
 *
 * @param year
 *            확인한 해
 */
public record HolidayCheckRequest(int year) {
}
