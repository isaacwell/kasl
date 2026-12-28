package dev.isaacwell.kasl.forms.internal;

import jakarta.validation.constraints.NotNull;

/**
 * 답변 등록·수정 요청.
 *
 * @param body
 *            답변 본문(글자만, 앞뒤 빈칸은 걷는다). {@link FormReplies#MAX_REPLY_LENGTH}자까지
 * @param version
 *            화면이 읽은 제출의 버전
 * @param notifyAgain
 *            고칠 때 문의자에게 다시 알릴지. 처음 답변하면 이 값과 관계없이 늘 알린다
 */
public record FormReplyRequest(@NotNull String body, long version, boolean notifyAgain) {
}
