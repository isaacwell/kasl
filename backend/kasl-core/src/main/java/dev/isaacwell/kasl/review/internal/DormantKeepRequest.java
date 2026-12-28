package dev.isaacwell.kasl.review.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 장기 미사용 계정을 유지하는 요청.
 *
 * @param reason
 *            유지하는 사유(예: "육아 휴직 중, 3월 복귀")
 */
public record DormantKeepRequest(@NotBlank @Size(max = 500) String reason) {
}
