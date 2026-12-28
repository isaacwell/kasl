package dev.isaacwell.kasl.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * 옛 주소 리다이렉트 규칙을 더하는 요청.
 *
 * @param oldPath
 *            옛 경로. {@code /}로 시작하는 사이트 안의 경로. 언어 접두어와 쿼리는 넣지 않는다
 * @param newPath
 *            새 경로. {@code /}로 시작하는 사이트 안의 경로
 * @param prefix
 *            접두 규칙으로 넣을지. 비우면 똑같은 주소만 보내는 규칙이다
 * @param note
 *            메모
 */
public record RedirectRequest(@NotBlank @Size(max = Redirects.MAX_PATH_LENGTH * 3) String oldPath,
        @NotBlank @Size(max = Redirects.MAX_PATH_LENGTH * 3) String newPath, @Nullable Boolean prefix,
        @Nullable @Size(max = Redirects.MAX_NOTE_LENGTH) String note) {
}
