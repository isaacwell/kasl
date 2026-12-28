package dev.isaacwell.kasl.review.internal;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 이행 점검 저장 요청의 확인할 것 하나.
 *
 * @param key
 *            확인할 것의 키
 * @param notTrue
 *            사실이 아니거나 확인하지 못했는지. 묶음의 답이 {@link PlanGroupAnswer#SOME_NOT}일 때만 읽는다
 * @param memo
 *            사실이 아니면 무엇이 다른지, 지난 점검에서 고치기로 한 것이 사실이 되었으면 어떻게 고쳤는지(1000자)
 * @param action
 *            어떻게 고칠지(1000자). 사실이 아닐 때만 받는다
 * @param actionDueOn
 *            언제까지 고칠지. 사실이 아닐 때만 받는다(점검일부터 1년 안)
 */
public record PlanCheckRequest(@Nullable String key, boolean notTrue, @Nullable String memo, @Nullable String action,
        @Nullable LocalDate actionDueOn) {
}
