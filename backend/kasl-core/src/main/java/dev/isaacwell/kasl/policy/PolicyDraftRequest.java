package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * 초안 만들기 요청. 개인정보처리자의 이름은 문서마다 받지 않고 {@link PolicyContacts}가 정한다.
 *
 * @param kind
 *            문서의 종류
 * @param source
 *            본문을 무엇으로 시작할지. 적지 않으면 {@link PolicyDraftSource#PREVIOUS}다
 */
@ModuleApi
public record PolicyDraftRequest(@NotNull PolicyKind kind, @Nullable PolicyDraftSource source) {
}
