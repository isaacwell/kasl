package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.files.FileLink;
import dev.isaacwell.kasl.files.FileOwnerType;
import dev.isaacwell.kasl.files.FileOwnerTypes;
import dev.isaacwell.kasl.files.FileVariant;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.HtmlBodies;
import dev.isaacwell.kasl.files.ImageSlots;
import dev.isaacwell.kasl.files.MediaUrls;
import dev.isaacwell.kasl.files.MediaUrls.SignedUrl;
import dev.isaacwell.kasl.files.StoredFile;
import dev.isaacwell.kasl.html.VideoProviders;
import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.MemberUploads;
import dev.isaacwell.kasl.member.MemberUploads.MemberUploadUsage;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.function.LongPredicate;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * 회원의 글쓰기 편집기가 쓰는 API: 무엇을 넣을 수 있는지와 자기 이미지의 주소. 회원 세션이 없으면 401이다.
 */
@RestController
public class MemberEditorController {

    /** 편집기 설정의 주소. */
    public static final String SETTINGS_PATH = "/api/member/editor";

    /** 회원이 올린 이미지 하나를 편집기에 보일 주소를 받는 주소. */
    public static final String IMAGE_SOURCE_PATH = MemberUploadController.IMAGES_PATH + "/{fileId}/source";

    /** 편집기에서 이미지가 차지하는 폭(px). 이보다 넓은 사본 가운데 가장 작은 것을 준다. */
    private static final int EDITOR_IMAGE_WIDTH = 760;

    private final MemberUploads uploads;

    private final StoredFileOperations files;

    private final MediaUrls mediaUrls;

    private final VideoProviders videoProviders;

    private final FileOwnerTypes ownerTypes;

    /**
     * @param uploads
     *            회원 업로드
     * @param files
     *            파일 서비스(사본)
     * @param mediaUrls
     *            주소 만들기
     * @param videoProviders
     *            본문에 넣을 수 있는 동영상 출처
     * @param ownerTypes
     *            파일 소유자 종류(글쓴이가 지금 고칠 수 있는 글인지)
     */
    public MemberEditorController(MemberUploads uploads, StoredFileOperations files, MediaUrls mediaUrls,
            VideoProviders videoProviders, FileOwnerTypes ownerTypes) {
        this.uploads = uploads;
        this.files = files;
        this.mediaUrls = mediaUrls;
        this.videoProviders = videoProviders;
        this.ownerTypes = ownerTypes;
    }

    /**
     * 편집기에 무엇을 넣을 수 있는지. 회원 업로드를 켜지 않은 사이트에서는 {@code imagesEnabled}가 거짓이고 편집기에 이미지 버튼이 없다.
     */
    @GetMapping(SETTINGS_PATH)
    MemberEditorSettings settings(@CurrentMember MemberPrincipal member) {
        MemberUploadUsage usage = uploads.usage(member.id());
        return new MemberEditorSettings(usage.enabled() && usage.slots()
                .contains(ImageSlots.CONTENT), usage.maxFileBytes(), HtmlBodies.MEMBER_MAX_IMAGES,
                HtmlBodies.MEMBER_MAX_VIDEOS,
                videoProviders.all()
                        .stream()
                        .map(provider -> new MemberVideoProvider(provider.id(), provider.label(), provider
                                .urlPatterns()))
                        .toList());
    }

    /**
     * 자기가 올린 이미지를 편집기에 보일 서명된 임시 주소. 남의 파일, 없는 파일, 격리된 파일은 똑같이 404다. 지금 고칠 수 없는 글(신고로 가린 글 등)에만 쓰인 이미지도 404다: 가린 자료를
     * 사이트의 주소로 계속 내보내지 않는다. 아직 글에 붙이지 않은 이미지는 준다.
     */
    @GetMapping(IMAGE_SOURCE_PATH)
    MemberImageSource imageSource(@CurrentMember MemberPrincipal member, @PathVariable String fileId) {
        StoredFile file = uploads.requireOwn(member, fileId);
        List<FileLink> usages = files.usages(file.id());
        if (!usages.isEmpty() && usages.stream()
                .noneMatch(this::editable)) {
            throw new NotFoundException();
        }
        String key = files.variants(file.id())
                .stream()
                .filter(variant -> variant.name()
                        .chars()
                        .allMatch(Character::isDigit) && variant.width() >= EDITOR_IMAGE_WIDTH)
                .min(Comparator.comparingInt(FileVariant::width))
                .map(FileVariant::storageKey)
                .orElse(file.storageKey());
        SignedUrl signed = mediaUrls.signedUrl(key);
        return new MemberImageSource(signed.url(), signed.expiresAt(), file.originalName(), file.width(), file
                .height(), file.sizeBytes());
    }

    /** 글쓴이가 지금 고칠 수 있는 글에 쓰였는지. 회원 본문이 아닌 자리(프로필 등)는 편집기의 글이 아니므로 막는 근거로 삼지 않는다. */
    private boolean editable(FileLink usage) {
        Owner owner = usage.owner();
        LongPredicate editableByAuthor = ownerTypes.find(owner.type())
                .map(FileOwnerType::editableByAuthor)
                .orElse(null);
        return editableByAuthor == null || editableByAuthor.test(owner.id());
    }

    /**
     * 편집기 설정.
     *
     * @param imagesEnabled
     *            본문에 이미지를 넣을 수 있는지
     * @param maxImageBytes
     *            이미지 파일 하나의 크기 한도(바이트). 넘는 이미지는 편집기가 줄여서 올릴 수 있게 한다
     * @param maxImages
     *            본문에 넣을 수 있는 이미지 수
     * @param maxVideos
     *            본문에 넣을 수 있는 동영상 수
     * @param videoProviders
     *            본문에 넣을 수 있는 동영상 출처. 비어 있으면 동영상 버튼이 없다
     */
    public record MemberEditorSettings(boolean imagesEnabled, long maxImageBytes, int maxImages, int maxVideos,
            List<MemberVideoProvider> videoProviders) {
    }

    /**
     * 동영상 출처 하나.
     *
     * @param id
     *            저장본의 {@code data-kasl-video} 값
     * @param label
     *            화면에 보일 이름
     * @param urlPatterns
     *            동영상 주소에서 id를 뽑는 정규식(첫 번째 묶음이 id)
     */
    public record MemberVideoProvider(String id, String label, List<String> urlPatterns) {
    }

    /**
     * 편집기에 보일 이미지.
     *
     * @param url
     *            서명된 임시 주소. 저장하거나 로그에 남기지 않는다
     * @param expiresAt
     *            주소가 통하는 마지막 시각
     * @param name
     *            올릴 때의 파일 이름
     * @param width
     *            보관본의 가로(px)
     * @param height
     *            보관본의 세로(px)
     * @param sizeBytes
     *            보관본의 크기
     */
    public record MemberImageSource(String url, Instant expiresAt, String name, @Nullable Integer width,
            @Nullable Integer height, long sizeBytes) {

        /**
         * 주소(서명)가 로그에 찍히지 않게 가린다.
         */
        @Override
        public String toString() {
            return "MemberImageSource[url=****, width=" + width + ", height=" + height + "]";
        }
    }
}
