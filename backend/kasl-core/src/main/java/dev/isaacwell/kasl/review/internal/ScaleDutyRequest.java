package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.ScaleDuty;
import dev.isaacwell.kasl.review.ScaleDutyStatus;
import org.jspecify.annotations.Nullable;

/**
 * 규모에 따른 의무 하나를 이행했는지의 답.
 *
 * @param duty
 *            의무. 꼭 있다
 * @param status
 *            답. 꼭 있다
 */
public record ScaleDutyRequest(@Nullable ScaleDuty duty, @Nullable ScaleDutyStatus status) {
}
