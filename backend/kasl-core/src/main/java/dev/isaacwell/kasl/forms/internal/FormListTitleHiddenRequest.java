package dev.isaacwell.kasl.forms.internal;

/**
 * 접수 목록에서 제목(목록에 보이는 한 줄 글 항목)을 가리거나 다시 보이는 요청.
 *
 * @param hidden
 *            가리면 {@code true}, 다시 보이면 {@code false}
 */
public record FormListTitleHiddenRequest(boolean hidden) {
}
