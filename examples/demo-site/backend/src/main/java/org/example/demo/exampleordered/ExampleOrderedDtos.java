package org.example.demo.exampleordered;

import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.PublicImage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * 견본 정렬 항목의 요청과 응답.
 */
public final class ExampleOrderedDtos {

    private ExampleOrderedDtos() {
    }

    /**
     * 등록·수정 요청.
     *
     * @param image
     *            항목의 이미지와 설명. 없으면 이미지를 뗀다
     * @param version
     *            수정할 때 화면이 읽은 항목의 버전. 등록할 때는 보지 않는다
     */
    public record ExampleOrderedRequest(@NotBlank @Size(max = 100) String name,
            @NotNull @Size(max = 1000) String description, @Nullable @Valid ImageDescriptionRequest image,
            @Nullable Long version) {
    }

    /**
     * 순서 바꾸기 요청.
     *
     * @param ids
     *            새 순서의 id 목록. 지금 있는 항목을 빠짐없이 한 번씩 담는다
     */
    public record ExampleOrderedOrderRequest(@NotEmpty List<@NotNull Long> ids) {
    }

    /**
     * 관리자 화면의 항목.
     *
     * @param image
     *            편집 화면에 넣을 이미지와 설명. 없으면 {@code null}
     */
    public record ExampleOrderedAdminItem(long id, String name, String description,
            @Nullable ImageDescriptionView image, int sortOrder, long version) {
    }

    /**
     * 공개 화면의 항목.
     *
     * @param image
     *            프론트의 {@code <Image file={…}>}에 그대로 넘기는 값. 없으면 {@code null}
     */
    public record ExampleOrderedView(long id, String name, String description, @Nullable PublicImage image) {
    }
}
