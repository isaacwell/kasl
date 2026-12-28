package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;

/**
 * 교육 일정의 변경 요청.
 *
 * @param interval
 *            정기 교육 주기
 * @param firstTraining
 *            새 관리자의 첫 교육 시기
 * @param methods
 *            교육 방법. 하나 이상
 */
public record PrivacyTrainingScheduleRequest(@NotNull PrivacyTrainingInterval interval,
        @NotNull PrivacyTrainingStart firstTraining, @NotEmpty Set<@NotNull PrivacyTrainingMethod> methods) {
}
