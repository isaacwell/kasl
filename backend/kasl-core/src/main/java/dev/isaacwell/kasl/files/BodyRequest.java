package dev.isaacwell.kasl.files;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 에디터가 보내는 본문: 저장본 HTML과 이미지별 설명 목록. 기능의 저장 요청이 이 타입의 필드를 두고 {@link HtmlBodies#save}에 넘긴다.
 *
 * @param html
 *            에디터가 낸 HTML. 서버가 다시 정화한다
 * @param images
 *            본문에 든 이미지의 설명. 같은 파일을 두 번 넣어도 항목은 하나다. 보내지 않은 이미지의 설명은 그대로 둔다
 */
public record BodyRequest(@NotNull @Size(max = 1_000_000) String html,
        @Nullable List<@Valid @NotNull ImageDescriptionRequest> images) {

    public BodyRequest {
        images = images == null ? List.of() : List.copyOf(images);
    }

    /**
     * 이미지 설명 없이 HTML만.
     */
    public static BodyRequest of(String html) {
        return new BodyRequest(html, List.of());
    }
}
