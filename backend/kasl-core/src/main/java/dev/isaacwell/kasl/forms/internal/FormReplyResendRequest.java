package dev.isaacwell.kasl.forms.internal;

import jakarta.validation.constraints.NotNull;

/**
 * 답변을 보는 링크를 다시 받는 요청. 응답은 주소에 문의가 있든 없든 같다.
 *
 * @param email
 *            문의할 때 적은 이메일 주소
 */
public record FormReplyResendRequest(@NotNull String email) {
}
