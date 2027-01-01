package dev.isaacwell.kasl.files.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.ImageIngest;
import dev.isaacwell.kasl.files.ImageSlot;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.MediaUrls.SignedUrl;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.internal.ImageSlotState.ChangedSlot;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 이미지의 관리자 API: 이미지 올리기와 이미지 슬롯 정의.
 *
 * <p>
 * 문서와 마찬가지로 이미지는 특정 메뉴의 것이 아니므로 권한 선언은 {@code @AuthenticatedOnly}다. 올린 이미지는 임시 상태이고 올린 사람만 볼 수 있다. 슬롯 정의는 설정 파일의 값이고
 * 관리자가 바꿀 수 없다.
 */
@RestController
public class AdminImageController {

    /** 이미지를 올리는 주소. */
    public static final String IMAGES_PATH = "/api/admin/files/images";

    /** 이미지 슬롯 정의를 받는 주소. */
    public static final String SLOTS_PATH = "/api/admin/image-slots";

    /** 올린 직후의 미리보기로 내줄 사본의 폭. 이 폭 이상인 가장 작은 사본을 고른다. */
    private static final int PREVIEW_WIDTH = 480;

    private static final int MAX_ALT_LENGTH = 500;

    private final FileUploads uploads;

    private final StoredFileOperations files;

    private final MediaUrls mediaUrls;

    private final ImageSlots slots;

    private final ImageIngest ingest;

    private final ImageLimits limits;

    private final ImageSlotState slotState;

    private final long imageMaxBytes;

    /**
     * @param uploads
     *            올리기
     * @param files
     *            파일 서비스
     * @param mediaUrls
     *            주소 만들기
     * @param slots
     *            이미지 슬롯
     * @param ingest
     *            이미지 처리 단계(이미지를 받는지 알려 준다)
     * @param limits
     *            형식별 원본 한도
     * @param slotState
     *            슬롯 설정이 달라졌다는 알림
     * @param imageMaxBytes
     *            이미지 원본의 용량 한도
     */
    public AdminImageController(FileUploads uploads, StoredFileOperations files, MediaUrls mediaUrls, ImageSlots slots,
            ImageIngest ingest, ImageLimits limits, ImageSlotState slotState, long imageMaxBytes) {
        this.uploads = uploads;
        this.files = files;
        this.mediaUrls = mediaUrls;
        this.slots = slots;
        this.ingest = ingest;
        this.limits = limits;
        this.slotState = slotState;
        this.imageMaxBytes = imageMaxBytes;
    }

    /**
     * 이미지를 올린다(멀티파트: {@code file}, {@code slot}, 선택 {@code defaultAlt}). 악성프로그램 검사와 원본 한도 검사를 통과하면 imaging이 보관본과 사본을
     * 만든다. 올린 이미지는 임시 상태이고 글에 붙이지 않으면 24시간 뒤에 지워진다.
     *
     * <p>
     * 거부의 {@code code}: {@code unsupported}(JPEG·PNG가 아님, imaging 설정 없음), {@code overLimit}(용량·화소 한도),
     * {@code interlaced}, {@code tooTall}, {@code blocked}, {@code unscannable}, {@code scanUnavailable},
     * {@code failed}(imaging 실패·바쁨).
     */
    @PostMapping(path = IMAGES_PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuthenticatedOnly
    ResponseEntity<UploadedImage> uploadImage(@CurrentAdmin AdminPrincipal admin,
            @RequestParam("file") MultipartFile file, @RequestParam("slot") String slot,
            @RequestParam(required = false) @Nullable String defaultAlt) {
        ImageSlot imageSlot = slots.find(slot)
                .orElseThrow(() -> InvalidInputException.of("slot", "kasl.files.upload.error.unknown-slot"));
        if (defaultAlt != null && defaultAlt.strip()
                .length() > MAX_ALT_LENGTH) {
            throw InvalidInputException.of("defaultAlt", "kasl.files.upload.error.default-alt-too-long");
        }
        StoredFile stored = uploads.uploadImage(FileUploads.Upload.of(file, admin.id()), imageSlot.name(),
                defaultAlt);
        Integer archiveWidth = stored.width();
        Integer archiveHeight = stored.height();
        int width = archiveWidth == null ? 0 : archiveWidth;
        int height = archiveHeight == null ? 0 : archiveHeight;
        SignedUrl preview = mediaUrls
                .signedUrl(StoredImages.previewKey(stored, files.variants(stored.id()), PREVIEW_WIDTH));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new UploadedImage(stored.id(), stored.originalName(), width, height, stored.sizeBytes(),
                        preview.url(), preview.expiresAt(), smallerThanRecommended(imageSlot, width, height)));
    }

    /**
     * 올린 이미지의 가로가 권장 폭(보관 최대 폭)보다 작은지. 화면이 안내하는 "권장 크기"와 같은 기준이다. 세로 상한에 맞춰 줄이느라 좁아진 보관본은 원본이 작은 것이 아니므로 뺀다.
     */
    private static boolean smallerThanRecommended(ImageSlot slot, int width, int height) {
        return width < slot.storeWidth() && height < slot.storeHeight();
    }

    /**
     * 이미지 슬롯의 정의와 화면 안내에 쓸 값(권장 크기, 원본 한도). 관리자 화면의 올리기 부품이 쓴다. 공개 화면은 빌드 때 만든 설정 파일의 값을 쓴다.
     */
    @GetMapping(SLOTS_PATH)
    @AuthenticatedOnly
    ImageSlotsView slots() {
        List<SlotView> views = slots.all()
                .stream()
                .map(slot -> new SlotView(slot.name(), slot.displayWidth(), slot.storeWidth(), slot.storeHeight(),
                        slot.maxHeight(), slot.rule()
                                .name(),
                        slot.aspect(), slot.aspectMin(), slot.aspectMax(), slot.format()
                                .extension(),
                        slot.variantWidths(), slot.storeWidth()))
                .toList();
        return new ImageSlotsView(ingest.accepts(),
                new LimitsView(imageMaxBytes, limits.jpegPixels(), limits.progressiveJpegPixels(), limits.pngPixels()),
                views, slotState.changed());
    }

    /**
     * 올린 이미지. 프론트 업로드 부품의 {@code UploadedImage}와 같은 모양이다.
     *
     * @param fileId
     *            파일 id
     * @param name
     *            올릴 때의 파일 이름
     * @param width
     *            보관본의 가로(px)
     * @param height
     *            보관본의 세로(px)
     * @param sizeBytes
     *            보관본의 크기
     * @param previewUrl
     *            미리보기용 서명된 임시 주소(작은 사본). 저장하거나 로그에 남기지 않는다
     * @param previewExpiresAt
     *            미리보기 주소가 통하는 마지막 시각
     * @param small
     *            보관본이 권장 폭(보관 최대 폭)보다 좁고 세로도 보관 최대 세로보다 짧은지. 화면이 "흐리게 표시될 수 있습니다"로 알린다(거부하지 않는다)
     */
    public record UploadedImage(String fileId, String name, int width, int height, long sizeBytes, String previewUrl,
            Instant previewExpiresAt, boolean small) {

        /**
         * 주소(서명)가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "UploadedImage[fileId=" + fileId + ", width=" + width + ", height=" + height + ", previewUrl=****]";
        }
    }

    /**
     * 이미지 슬롯 정의의 응답.
     *
     * @param available
     *            이 서버가 이미지를 받는지. imaging 설정이 없는 개발 환경에서는 {@code false}다
     * @param limits
     *            원본 한도
     * @param slots
     *            켜진 슬롯
     * @param changedSlots
     *            설정이 달라진 뒤 사본을 아직 다시 만들지 않은 슬롯. 대시보드가 알린다
     */
    public record ImageSlotsView(boolean available, LimitsView limits, List<SlotView> slots,
            List<ChangedSlot> changedSlots) {
    }

    /**
     * 원본 한도. 화면의 사전 검사가 쓴다. 최종 판단은 서버가 한다.
     *
     * @param maxBytes
     *            용량 한도
     * @param jpegPixels
     *            일반 JPEG의 화소 한도
     * @param progressiveJpegPixels
     *            점진적 JPEG의 화소 한도
     * @param pngPixels
     *            PNG의 화소 한도
     */
    public record LimitsView(long maxBytes, long jpegPixels, long progressiveJpegPixels, long pngPixels) {
    }

    /**
     * 이미지 슬롯 하나.
     *
     * @param name
     *            슬롯 이름
     * @param displayWidth
     *            최대 표시 폭(px)
     * @param storeWidth
     *            보관 최대 폭(px). 넘는 폭은 서버가 줄인다
     * @param storeHeight
     *            보관 최대 세로(px)
     * @param maxHeight
     *            세로 상한(px). 보관 폭으로 줄인 뒤의 세로가 이보다 길면 거부한다. 세로 상한 규칙이 아니면 {@code null}
     * @param rule
     *            세로 규칙: {@code ASPECT}, {@code FIT}, {@code MAX_HEIGHT}
     * @param aspect
     *            고정 비율({@code 3:4}). 있으면 화면이 기준점을 고르게 한다
     * @param aspectMin
     *            비율 범위의 한쪽 끝({@code 16:9})
     * @param aspectMax
     *            비율 범위의 다른 쪽 끝({@code 3:1})
     * @param format
     *            저장 형식({@code jpg}, {@code png})
     * @param variants
     *            사본 폭
     * @param recommendedWidth
     *            권장 폭(px). "가로 1520px 이상"으로 안내하고, 이보다 좁으면 흐리게 보일 수 있다고 알린다. 보관 최대 폭과 같다: 화소가 촘촘한 화면까지 선명하도록 최대 표시 폭의 두
     *            배이고, 보관 폭의 상한이나 상자의 가로가 더 작으면 그 값이다
     */
    public record SlotView(String name, int displayWidth, int storeWidth, int storeHeight, @Nullable Integer maxHeight,
            String rule, @Nullable String aspect, @Nullable String aspectMin, @Nullable String aspectMax,
            String format, List<Integer> variants, int recommendedWidth) {
    }
}
