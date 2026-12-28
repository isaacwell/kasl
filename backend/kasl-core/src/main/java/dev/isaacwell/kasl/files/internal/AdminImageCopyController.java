package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.ImageDescription;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.MediaUrls.SignedUrl;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 다른 글에서 복사한 이미지의 서버 사본 ({@link ImageCopies}). 본문 에디터가 붙여넣기에서 이 글에서 확인되지 않은 이미지를 만나면 부른다.
 *
 * <p>
 * 이미지 올리기와 같이 특정 메뉴의 것이 아니므로 권한 선언은 {@code @AuthenticatedOnly}다. 볼 수 있는지와 그 밖의 조건은 서비스가 원본마다 본다. 복사할 수 없는 항목은 사유를 가리지
 * 않고 {@code copy: null} 하나로 답하고 이름·크기·설명을 싣지 않는다(파일 id가 맞는지 드러나지 않게).
 */
@RestController
public class AdminImageCopyController {

    /** 사본을 만드는 주소. */
    public static final String COPIES_PATH = "/api/admin/files/images/copies";

    /** 미리보기로 내줄 사본의 폭. 올리기와 같다. */
    private static final int PREVIEW_WIDTH = 480;

    private final ImageCopies copies;

    private final StoredFileOperations files;

    private final MediaUrls mediaUrls;

    /**
     * @param copies
     *            사본 만들기
     * @param files
     *            파일 서비스
     * @param mediaUrls
     *            주소 만들기
     */
    public AdminImageCopyController(ImageCopies copies, StoredFileOperations files, MediaUrls mediaUrls) {
        this.copies = copies;
        this.files = files;
        this.mediaUrls = mediaUrls;
    }

    /**
     * 이미지들의 사본을 만든다. 만든 사본은 요청한 관리자가 올린 임시 파일이고 글에 붙이지 않으면 24시간 뒤에 지워진다. 관리자별 횟수 제한을 넘으면 429 {@code rate-limited}이고 아무
     * 사본도 만들지 않는다.
     */
    @PostMapping(COPIES_PATH)
    @AuthenticatedOnly
    ImageCopiesView copy(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody ImageCopyRequest request) {
        List<ImageCopies.Request> items = request.items()
                .stream()
                .map(item -> new ImageCopies.Request(item.fileId(), item.alt(), item.longDescription()))
                .toList();
        List<CopyResultView> results = new ArrayList<>();
        for (ImageCopies.Result result : copies.copy(admin, items)) {
            ImageCopies.CopiedImage copy = result.copy();
            results.add(new CopyResultView(result.sourceFileId(), copy == null ? null : view(copy)));
        }
        return new ImageCopiesView(results);
    }

    private CopiedImageView view(ImageCopies.CopiedImage copy) {
        StoredFile file = copy.file();
        SignedUrl preview = mediaUrls
                .signedUrl(StoredImages.previewKey(file, files.variants(file.id()), PREVIEW_WIDTH));
        ImageDescription description = copy.description();
        return new CopiedImageView(file.id(), file.originalName(), Objects.requireNonNullElse(file.width(), 0),
                Objects.requireNonNullElse(file.height(), 0), file.sizeBytes(), preview.url(), preview.expiresAt(),
                description == null ? null : description.altState(),
                description == null ? "" : Objects.requireNonNullElse(description.altText(), ""),
                description == null ? "" : Objects.requireNonNullElse(description.longDescription(), ""));
    }

    /**
     * 사본 요청.
     *
     * @param items
     *            복사할 이미지(한 번의 붙여넣기, {@link ImageCopies#MAX_PER_REQUEST}개까지)
     */
    public record ImageCopyRequest(@NotEmpty @Size(max = ImageCopies.MAX_PER_REQUEST) List<@Valid Item> items) {
    }

    /**
     * 복사할 이미지 하나.
     *
     * @param fileId
     *            원본 파일 id(화면이 media 주소나 {@code data-kasl-file}에서 읽은 힌트)
     * @param alt
     *            복사해 온 내용에 있던 대체 텍스트
     * @param longDescription
     *            복사해 온 내용에 있던 이미지 내용을 옮긴 글
     */
    public record Item(@NotBlank @Size(max = 64) String fileId,
            @Size(max = ImageDescriptionRequest.MAX_ALT) @Nullable String alt,
            @Size(max = ImageDescriptionRequest.MAX_LONG_DESCRIPTION) @Nullable String longDescription) {
    }

    /**
     * 사본 응답.
     *
     * @param items
     *            요청한 순서대로의 결과
     */
    public record ImageCopiesView(List<CopyResultView> items) {
    }

    /**
     * 항목 하나의 결과.
     *
     * @param sourceFileId
     *            요청한 원본 파일 id
     * @param copy
     *            만든 사본. 복사할 수 없으면 {@code null}(사유를 가리지 않는다)
     */
    public record CopyResultView(String sourceFileId, @Nullable CopiedImageView copy) {
    }

    /**
     * 만든 사본. 올리기 응답({@code UploadedImage})의 값에 미리 채울 설명을 더했다.
     *
     * @param fileId
     *            새 파일 id. 화면은 이 값만 본문에 넣는다
     * @param name
     *            원래 파일 이름
     * @param width
     *            보관본의 가로(px)
     * @param height
     *            보관본의 세로(px)
     * @param sizeBytes
     *            보관본의 크기
     * @param previewUrl
     *            미리보기용 서명된 임시 주소. 저장하거나 로그에 남기지 않는다
     * @param previewExpiresAt
     *            미리보기 주소가 통하는 마지막 시각
     * @param altState
     *            미리 채울 설명 상태. 정하지 못했으면 {@code null}(작성자가 고른다)
     * @param alt
     *            미리 채울 대체 텍스트({@code DESCRIBED}일 때만, 아니면 빈 문자열)
     * @param longDescription
     *            미리 채울 이미지 내용을 옮긴 글. 없으면 빈 문자열
     */
    public record CopiedImageView(String fileId, String name, int width, int height, long sizeBytes,
            String previewUrl, Instant previewExpiresAt, @Nullable AltState altState, String alt,
            String longDescription) {

        /**
         * 주소(서명)가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "CopiedImageView[fileId=" + fileId + ", previewUrl=****]";
        }
    }
}
