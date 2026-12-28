package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.LaunchStepDuty;
import dev.isaacwell.kasl.review.LaunchStepState;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 사이트 공개 준비의 응답 타입 모음.
 */
public final class LaunchViews {

    private LaunchViews() {
    }

    /**
     * 사이트 공개 준비 목록.
     *
     * @param total
     *            이 사이트의 단계 수(분모)
     * @param done
     *            끝낸 단계 수
     * @param deferred
     *            미룬 단계 수(끝내지 않은 것)
     * @param steps
     *            단계(차례대로)
     * @param next
     *            다음 할 일의 단계 이름: 차례대로 첫 "할 일이고, 미루지 않았고, 갈 화면이 있는" 단계. 없으면 {@code null}
     */
    public record LaunchChecklistView(int total, int done, int deferred, List<LaunchStepView> steps,
            @Nullable String next) {

        /**
         * 목록을 고칠 수 없게 복사한다.
         */
        public LaunchChecklistView {
            steps = List.copyOf(steps);
        }
    }

    /**
     * 단계 하나.
     *
     * @param code
     *            단계의 고정된 이름
     * @param order
     *            차례
     * @param label
     *            이름
     * @param reason
     *            왜 하는지(한두 문장)
     * @param duty
     *            구분(법정, 법정이지만 생략할 수 있는 곳 있음, 권장)
     * @param basis
     *            조문 근거. 권장이면 {@code null}
     * @param state
     *            지금 상태
     * @param stateNote
     *            상태 글(예: "작성할 자리 3곳 남음"). 없으면 {@code null}
     * @param link
     *            갈 화면을 가리키는 키. 없으면 {@code null}
     * @param linkId
     *            갈 화면의 대상 id. 없으면 {@code null}
     * @param deferrable
     *            [나중에 하기]로 미룰 수 있는지
     * @param deferred
     *            미룬 기록. 미루지 않았으면 {@code null}
     */
    public record LaunchStepView(String code, int order, String label, String reason, LaunchStepDuty duty,
            @Nullable String basis, LaunchStepState state, @Nullable String stateNote, @Nullable String link,
            @Nullable Long linkId, boolean deferrable, @Nullable LaunchStepDeferralView deferred) {
    }

    /**
     * 미룬 기록.
     *
     * @param at
     *            미룬 시각
     * @param by
     *            미룬 관리자의 그때 표시 이름
     */
    public record LaunchStepDeferralView(Instant at, String by) {
    }
}
