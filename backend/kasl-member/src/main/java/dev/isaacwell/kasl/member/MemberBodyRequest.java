package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.files.BodyRequest;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 회원의 본문 칸({@code MemberBodyField})이 보내는 본문. 회원이 글을 쓰는 기능의 저장 요청이 이 타입의 필드를 두고 {@link MemberBodies#save}에 그대로 넘긴다.
 *
 * @param html
 *            편집기가 낸 HTML. 서버가 다시 정화한다
 * @param images
 *            본문에 든 이미지의 설명
 * @param writerId
 *            이 화면에서 글을 쓰기 시작한 회원의 id(본문 칸이 넣는다). 꼭 있어야 하고(400), 지금 로그인한 회원과 다르면 저장하지 않는다(409). 권한의 근거로 쓰지 않는다
 */
public record MemberBodyRequest(@NotNull @Size(max = 1_000_000) String html,
        @Nullable List<@Valid @NotNull ImageDescriptionRequest> images, @NotNull Long writerId) {

    public MemberBodyRequest {
        images = images == null ? List.of() : List.copyOf(images);
    }

    BodyRequest toBodyRequest() {
        return new BodyRequest(html, images);
    }
}
