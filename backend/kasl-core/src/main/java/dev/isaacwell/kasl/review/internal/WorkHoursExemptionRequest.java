package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 관리자 계정 하나를 근무 시간 외 판정에서 뺀다. 교대 근무자처럼 기관 근무 시간과 다르게 일하는 계정에 쓴다. 저장한 때부터 뺀다.
 *
 * @param adminId
 *            관리자 계정 id
 * @param reason
 *            사유(500자)
 */
public record WorkHoursExemptionRequest(long adminId, @NotBlank @Size(max = 500) String reason) {
}
