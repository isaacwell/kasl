package dev.isaacwell.kasl.forms.internal;

import jakarta.validation.constraints.NotNull;

/**
 * 비회원이 메일의 링크로 자기 문의를 여는 요청. 토큰은 주소가 아니라 본문으로 보낸다(서버 로그와 Referer에 남지 않게).
 *
 * @param token
 *            링크의 {@code #} 뒤에 있던 토큰
 */
public record FormReplyLinkRequest(@NotNull String token) {
}
