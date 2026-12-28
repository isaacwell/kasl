package dev.isaacwell.kasl.forms.internal;

import jakarta.validation.constraints.NotNull;

/**
 * 제출의 처리 상태 변경 요청.
 *
 * @param status
 *            바꿀 상태
 * @param version
 *            화면이 읽은 제출의 버전
 */
public record FormStatusRequest(@NotNull FormSubmissionStatus status, long version) {
}
