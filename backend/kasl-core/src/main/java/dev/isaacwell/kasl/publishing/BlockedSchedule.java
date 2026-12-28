package dev.isaacwell.kasl.publishing;

import java.time.Instant;

/**
 * 예약 시각이 됐지만 공개하지 못한 글. 대시보드가 알린다.
 *
 * @param type
 *            콘텐츠 종류
 * @param id
 *            글의 id
 * @param failedAt
 *            처음 공개하지 못한 시각
 * @param imageCount
 *            설명이 필요한 이미지 수
 */
public record BlockedSchedule(String type, long id, Instant failedAt, int imageCount) {
}
