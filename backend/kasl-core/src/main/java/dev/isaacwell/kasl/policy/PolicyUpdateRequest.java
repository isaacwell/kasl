package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.html.HtmlSanitizer;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 초안 수정 요청.
 *
 * @param bodyHtml
 *            에디터가 보낸 본문. 저장하기 전에 정화한다. 이미지는 넣을 수 없다
 * @param lockVersion
 *            화면이 읽은 {@code lockVersion}
 */
@ModuleApi
public record PolicyUpdateRequest(@NotNull @Size(max = HtmlSanitizer.MAX_LENGTH) String bodyHtml,
        @NotNull Long lockVersion) {
}
