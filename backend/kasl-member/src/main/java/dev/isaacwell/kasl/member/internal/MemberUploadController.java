package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.MediaUrls.SignedUrl;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.MemberUploads;
import dev.isaacwell.kasl.member.MemberUploads.DocumentLimits;
import dev.isaacwell.kasl.member.MemberUploadScope;
import dev.isaacwell.kasl.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import dev.isaacwell.kasl.core.InvalidInputException;
import java.util.Comparator;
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
 * 회원 업로드의 API: 이미지·문서 올리기와 사용량. 회원 세션이 없으면 401이다.
 *
 * <p>
 * {@code scope}는 용량을 집계할 범위({@code club:12}, {@link MemberUploadScope})다. 없으면 회원 본인이고, 그 회원이 올릴 수 없는 범위면 403이다.
 */
@RestController
public class MemberUploadController {

    /** 회원이 이미지를 올리는 주소. */
    public static final String IMAGES_PATH = "/api/member/uploads/images";

    /** 회원이 문서를 올리는 주소. */
    public static final String DOCUMENTS_PATH = "/api/member/uploads/documents";

    /** 회원의 사용량을 받는 주소. */
    public static final String USAGE_PATH = "/api/member/uploads/usage";

    private final MemberUploads uploads;

    private final StoredFileOperations files;

    private final MediaUrls mediaUrls;

    private final ClientIpResolver clientIpResolver;

    /**
     * @param uploads
     *            회원 업로드
     * @param files
     *            파일 서비스(사본)
     * @param mediaUrls
     *            주소 만들기
     * @param clientIpResolver
     *            방문자 IP 판정(IP별 횟수 제한)
     */
    public MemberUploadController(MemberUploads uploads, StoredFileOperations files, MediaUrls mediaUrls,
            ClientIpResolver clientIpResolver) {
        this.uploads = uploads;
        this.files = files;
        this.mediaUrls = mediaUrls;
        this.clientIpResolver = clientIpResolver;
    }

    /**
     * 이미지를 올린다(멀티파트: {@code file}, {@code slot}, 선택 {@code defaultAlt}, 선택 {@code scope}). 거부의 {@code code}는 관리자의 이미지
     * 올리기와 같고, 회원당 총 용량을 넘으면 413 {@code upload-quota-exceeded}, 횟수 제한을 넘었거나 같은 회원의 올리기가 처리 중이면 429
     * {@code rate-limited}다. 회원 업로드를 켜지 않은 사이트에서는 404다.
     */
    @PostMapping(path = IMAGES_PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<MemberUploadedImage> uploadImage(@CurrentMember MemberPrincipal member,
            @RequestParam("file") MultipartFile file, @RequestParam("slot") String slot,
            @RequestParam(required = false) @Nullable String defaultAlt,
            @RequestParam(required = false) @Nullable String scope, HttpServletRequest request) {
        MemberUploadScope target = scope(scope);
        StoredFile stored = uploads.uploadImage(member, clientIpResolver.resolve(request),
                FileUploads.Upload.of(file, null), slot, defaultAlt, target);
        // 미리보기는 가장 작은 사본으로(없으면 보관본). 주소는 서명된 임시 주소다.
        String previewKey = files.variants(stored.id())
                .stream()
                .filter(variant -> variant.name()
                        .chars()
                        .allMatch(Character::isDigit))
                .min(Comparator.comparingInt(FileVariant::width))
                .map(FileVariant::storageKey)
                .orElse(stored.storageKey());
        SignedUrl preview = mediaUrls.signedUrl(previewKey);
        Integer width = stored.width();
        Integer height = stored.height();
        MemberUploads.MemberUploadUsage usage = uploads.usage(member, target);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MemberUploadedImage(stored.id(), stored.originalName(), width == null ? 0 : width,
                        height == null ? 0 : height, stored.sizeBytes(), preview.url(), preview.expiresAt(),
                        usage.usedBytes(), usage.quotaBytes()));
    }

    /**
     * 문서를 올린다(멀티파트: {@code file}, 선택 {@code scope}). 거부의 {@code code}는 관리자의 첨부와 같고, 총 용량과 횟수 제한의 응답은 이미지와 같다. 회원의 문서
     * 올리기를 켜지 않은 사이트에서는 404다.
     */
    @PostMapping(path = DOCUMENTS_PATH, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<MemberUploadedDocument> uploadDocument(@CurrentMember MemberPrincipal member,
            @RequestParam("file") MultipartFile file, @RequestParam(required = false) @Nullable String scope,
            HttpServletRequest request) {
        MemberUploadScope target = scope(scope);
        StoredFile stored = uploads.uploadDocument(member, clientIpResolver.resolve(request),
                FileUploads.Upload.of(file, null), target);
        MemberUploads.MemberUploadUsage usage = uploads.usage(member, target);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MemberUploadedDocument(stored.id(), stored.originalName(), stored.contentType(),
                        stored.sizeBytes(), usage.usedBytes(), usage.quotaBytes()));
    }

    /**
     * 사용량과 한도. 화면이 올리기 전에 남은 용량, 파일 하나의 한도, 받는 문서의 형식을 알린다.
     */
    @GetMapping(USAGE_PATH)
    MemberUploadStatus usage(@CurrentMember MemberPrincipal member,
            @RequestParam(required = false) @Nullable String scope) {
        MemberUploads.MemberUploadUsage usage = uploads.usage(member, scope(scope));
        return new MemberUploadStatus(usage.enabled(), usage.usedBytes(), usage.quotaBytes(), usage.maxFileBytes(),
                usage.slots(), uploads.documentLimits()
                        .orElse(null));
    }

    private static MemberUploadScope scope(@Nullable String value) {
        return MemberUploadScope.parse(value)
                .orElseThrow(() -> InvalidInputException.of("scope", "kasl.member.error.upload-scope"));
    }

    /**
     * 회원 업로드의 사용량과 한도.
     *
     * @param enabled
     *            이 사이트가 회원 업로드를 켰는지
     * @param usedBytes
     *            지금까지 사용한 용량(보관본과 사본의 합)
     * @param quotaBytes
     *            회원 한 명 또는 요청한 범위의 한도
     * @param maxFileBytes
     *            이미지 하나의 한도
     * @param slots
     *            회원이 사용할 수 있는 이미지 슬롯
     * @param documents
     *            받는 문서의 형식과 크기. 회원의 문서 올리기를 켜지 않은 사이트는 {@code null}
     */
    public record MemberUploadStatus(boolean enabled, long usedBytes, long quotaBytes, long maxFileBytes,
            List<String> slots, @Nullable DocumentLimits documents) {
    }

    /**
     * 회원이 올린 문서.
     *
     * @param fileId
     *            파일 id. 글을 저장할 때 이 값을 보낸다
     * @param name
     *            올릴 때의 파일 이름
     * @param contentType
     *            판정한 형식
     * @param sizeBytes
     *            크기
     * @param usedBytes
     *            이 파일까지 포함한 사용량
     * @param quotaBytes
     *            한도
     */
    public record MemberUploadedDocument(String fileId, String name, String contentType, long sizeBytes, long usedBytes,
            long quotaBytes) {
    }

    /**
     * 회원이 올린 이미지.
     *
     * @param fileId
     *            파일 id. 글을 저장할 때 이 값을 보낸다
     * @param name
     *            올릴 때의 파일 이름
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
     * @param usedBytes
     *            이 파일까지 넣은 회원의 사용량
     * @param quotaBytes
     *            회원 한 명의 한도
     */
    public record MemberUploadedImage(String fileId, String name, int width, int height, long sizeBytes,
            String previewUrl, Instant previewExpiresAt, long usedBytes, long quotaBytes) {

        /**
         * 주소(서명)가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberUploadedImage[fileId=" + fileId + ", width=" + width + ", height=" + height
                    + ", previewUrl=****]";
        }
    }
}
