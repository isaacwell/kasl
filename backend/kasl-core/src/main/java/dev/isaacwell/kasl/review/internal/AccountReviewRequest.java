package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.AccountDecision;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 정기 권한 점검 저장 요청. 중지되지 않은 모든 계정에 결정이 하나씩 있어야 한다.
 *
 * @param opinion
 *            의견(선택)
 * @param decisions
 *            계정별 결정
 */
public record AccountReviewRequest(@Size(max = 2000) @Nullable String opinion,
        @NotEmpty @Size(max = 1000) List<@Valid @NotNull AccountDecisionRequest> decisions) {

    /**
     * 계정 하나의 결정.
     *
     * @param accountId
     *            계정 id
     * @param decision
     *            결정
     * @param roleId
     *            바꿀 역할. 역할 변경일 때만 쓴다
     * @param reason
     *            사유. 유지에도 꼭 있어야 한다
     */
    public record AccountDecisionRequest(@NotNull Long accountId, @NotNull AccountDecision decision,
            @Nullable Long roleId, @NotBlank @Size(max = 500) String reason) {
    }
}
