package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Pattern;
import org.springframework.transaction.annotation.Transactional;

/**
 * 글의 한 자리에 이미지를 붙이고 설명을 함께 반영하는 한 곳. 대표 이미지나 인물 사진처럼 본문 밖의 이미지 자리에 쓴다(본문의 이미지는 {@link HtmlBodies#save}가 같은 규칙으로 한다).
 *
 * <pre>
 * // 글을 저장하는 트랜잭션 안에서
 * images.save(admin, Owner.of("staff", id), "photo", "photo", List.of(request.photo()));
 * </pre>
 *
 * <p>
 * 한 번의 호출이 하는 일: 새로 붙이는 파일이 이 관리자가 붙여도 되는 이미지인지 확인하고({@link FileAccess}), 연결을 목록대로 맞추고({@link StoredFiles#link}), 설명을
 * 반영하고(바뀐 것은 감사 로그에 남는다), 설명 상태를 정하지 않은 이미지가 남으면 거부한다(대체 텍스트, 장식용, 설명 요청 중 하나가 없으면 저장할 수 없다).
 */
@Transactional
public class LinkedImages {

    private static final Pattern GENERIC_ALT = Pattern.compile("(?i)(이미지|사진|그림|image|img|photo|picture|pic)");

    private static final Pattern FILE_NAME_ALT = Pattern
            .compile("(?i).*\\.(png|jpe?g|gif|webp|svg|bmp|heic|heif|avif|tiff?)");

    private static final int FOCAL_SCALE = 3;

    private static final String MEMBER_DESCRIPTION_REQUIRED = "kasl.html.error.image-description-required-member";

    private final StoredFileOperations files;

    private final FileAccess access;

    /**
     * @param files
     *            파일 연결
     * @param access
     *            파일을 붙여도 되는지의 판단
     */
    public LinkedImages(StoredFileOperations files, FileAccess access) {
        this.files = files;
        this.access = access;
    }

    /**
     * 그 자리의 이미지를 이 목록으로 맞춘다(목록의 순서대로). 빈 목록이면 그 자리를 비운다.
     *
     * @param field
     *            요청에서 이 자리의 필드 이름(오류 응답의 {@code errors[].field})
     * @see #save(AdminPrincipal, Owner, String, String, List, List)
     */
    public void save(AdminPrincipal admin, Owner owner, String role, String field,
            List<ImageDescriptionRequest> images) {
        List<String> fileIds = new ArrayList<>(new LinkedHashSet<>(images.stream()
                .map(ImageDescriptionRequest::fileId)
                .toList()));
        save(admin, owner, role, field, fileIds, images);
    }

    /**
     * 그 자리의 이미지를 {@code fileIds}로 맞추고 {@code descriptions}의 설명을 반영한다.
     *
     * @param admin
     *            저장하는 관리자
     * @param owner
     *            글
     * @param role
     *            글 안에서의 자리
     * @param field
     *            요청에서 이 자리의 필드 이름
     * @param fileIds
     *            그 자리에 둘 파일 id(순서대로)
     * @param descriptions
     *            이미지별 설명. 목록에 없는 이미지의 설명은 그대로 둔다. {@code fileIds}에 없는 파일의 항목은 버린다
     * @throws InvalidInputException
     *             붙일 수 없는 파일, 이미지가 아닌 파일, 빈 대체 텍스트, 설명이 아닌 대체 텍스트(파일 이름, "사진"), 설명 상태를 정하지 않은 이미지
     * @throws DescriptionRequiredException
     *             이미 공개된 글의 이미지를 설명 요청으로 바꾸려 할 때(409 {@code description-required}, {@code imageCount}는 그런 이미지의 수)
     */
    public void save(AdminPrincipal admin, Owner owner, String role, String field, List<String> fileIds,
            List<ImageDescriptionRequest> descriptions) {
        save(fileId -> access.findViewable(admin, fileId), false, owner, role, field, fileIds, descriptions);
    }

    /**
     * 회원이 쓴 글의 본문 밖 이미지 자리(대표 사진 등)를 이 목록으로 맞춘다. 회원 모듈이 부르고, 사이트 코드는 회원 모듈의 {@code MemberUploads.saveImages}를 쓴다. 관리자의
     * 것과 다른 점은 회원이 쓴 본문의 이미지와 같다: 새로 붙이는 파일은 {@code author}가 허락한 것만이고, "설명 요청"은 받지 않고, 대체 텍스트의 내용이 설명다운지는 막지 않는다.
     *
     * @throws InvalidInputException
     *             붙일 수 없는 파일, 이미지가 아닌 파일, 빈 대체 텍스트, 설명 상태를 정하지 않은 이미지
     */
    public void saveByMember(BodyAuthor author, Owner owner, String role, String field,
            List<ImageDescriptionRequest> images) {
        List<String> fileIds = images.stream()
                .map(ImageDescriptionRequest::fileId)
                .distinct()
                .toList();
        saveByMember(author, owner, role, field, fileIds, images);
    }

    /**
     * 회원이 쓴 본문의 이미지를 맞춘다. 관리자의 것과 다른 점: 새로 붙이는 파일은 {@code author}가 허락한 것만이고, 관리자끼리의 절차인 "설명 요청"은 받지 않고, 대체 텍스트가 있으면 그
     * 내용이 설명다운지는 막지 않는다(편집기가 안내한다).
     */
    void saveByMember(BodyAuthor author, Owner owner, String role, String field, List<String> fileIds,
            List<ImageDescriptionRequest> descriptions) {
        for (ImageDescriptionRequest image : descriptions) {
            if (image.altState() == AltState.REQUESTED) {
                throw InvalidInputException.of(field, MEMBER_DESCRIPTION_REQUIRED);
            }
        }
        save(author::findLinkable, true, owner, role, field, fileIds, descriptions);
    }

    private void save(Function<String, Optional<StoredFile>> linkable, boolean member, Owner owner, String role,
            String field, List<String> fileIds, List<ImageDescriptionRequest> descriptions) {
        Map<String, FileLink> before = linksByFileId(owner, role);
        for (String fileId : fileIds) {
            if (before.containsKey(fileId)) {
                continue;
            }
            Optional<StoredFile> file = linkable.apply(fileId);
            if (file.isEmpty() || file.get()
                    .kind() != FileKind.IMAGE) {
                throw InvalidInputException.of(field, "kasl.files.error.unknown-file");
            }
        }
        files.link(owner, role, fileIds);

        Map<String, FileLink> linked = linksByFileId(owner, role);
        Map<String, ImageDescription> changes = new LinkedHashMap<>();
        for (ImageDescriptionRequest image : descriptions) {
            FileLink link = linked.get(image.fileId());
            if (link == null) {
                continue;
            }
            ImageDescription description = description(image, link.file(), field, member);
            if (!sameDescription(link, description)) {
                changes.put(image.fileId(), description);
            }
        }
        for (Map.Entry<String, ImageDescription> change : changes.entrySet()) {
            try {
                files.describe(owner, role, change.getKey(), change.getValue(), !member);
            } catch (DescriptionRequiredException e) {
                // 화면이 한 번에 안내하도록 이 요청이 설명 요청으로 넣으려 한 이미지를 모두 센다.
                int requested = (int) changes.values()
                        .stream()
                        .filter(description -> description.altState() == AltState.REQUESTED)
                        .count();
                throw DescriptionRequiredException.requestedOnPublished(requested);
            }
        }
        for (ImageDescriptionRequest image : descriptions) {
            FileLink link = linked.get(image.fileId());
            ImageDescriptionRequest.FocalPointRequest focalPoint = image.focalPoint();
            if (link == null || focalPoint == null) {
                continue;
            }
            // 저장되는 자릿수(소수 셋째 자리)로 맞춰 비교한다. 같은 값이면 공유 이미지 사본을 다시 만들지 않는다.
            BigDecimal x = focalPoint.x()
                    .setScale(FOCAL_SCALE, RoundingMode.HALF_UP);
            BigDecimal y = focalPoint.y()
                    .setScale(FOCAL_SCALE, RoundingMode.HALF_UP);
            if (!sameFocalPoint(link, x, y)) {
                files.setFocalPoint(owner, role, image.fileId(), x, y);
            }
        }
        for (FileLink link : files.links(owner, role)) {
            if (link.file()
                    .kind() == FileKind.IMAGE && link.altState() == null) {
                throw InvalidInputException.of(field, member
                        ? MEMBER_DESCRIPTION_REQUIRED
                        : "kasl.html.error.image-description-required");
            }
        }
    }

    private static boolean sameFocalPoint(FileLink link, BigDecimal x, BigDecimal y) {
        BigDecimal currentX = link.focalX();
        BigDecimal currentY = link.focalY();
        return currentX != null && currentY != null && currentX.compareTo(x) == 0 && currentY.compareTo(y) == 0;
    }

    /**
     * 그 자리의 이미지와 설명(편집 화면에 넣을 값). 설명 상태를 정하지 않은 이미지는 없다.
     */
    @Transactional(readOnly = true)
    public List<ImageDescriptionView> forEdit(Owner owner, String role) {
        List<ImageDescriptionView> images = new ArrayList<>();
        for (FileLink link : files.links(owner, role)) {
            AltState state = link.altState();
            if (link.file()
                    .kind() != FileKind.IMAGE || state == null) {
                continue;
            }
            BigDecimal x = link.focalX();
            BigDecimal y = link.focalY();
            images.add(new ImageDescriptionView(link.file()
                    .id(), state, Objects.requireNonNullElse(link.altText(), ""),
                    Objects.requireNonNullElse(link.longDescription(), ""),
                    x == null || y == null ? null : new PublicImage.FocalPoint(x.doubleValue(), y.doubleValue())));
        }
        return images;
    }

    private Map<String, FileLink> linksByFileId(Owner owner, String role) {
        Map<String, FileLink> links = new HashMap<>();
        for (FileLink link : files.links(owner, role)) {
            links.put(link.file()
                    .id(), link);
        }
        return links;
    }

    private static ImageDescription description(ImageDescriptionRequest image, StoredFile file, String field,
            boolean member) {
        if (image.altState() != AltState.DESCRIBED) {
            return new ImageDescription(image.altState(), null, image.longDescription());
        }
        String alt = image.alt();
        String stripped = alt == null ? "" : alt.strip();
        if (stripped.isEmpty()) {
            throw InvalidInputException.of(field, "kasl.html.error.alt-required");
        }
        // 이미지라는 사실만 말하는 값과 파일 이름은 설명이 아니다.
        if (!member && (GENERIC_ALT.matcher(stripped)
                .matches()
                || FILE_NAME_ALT.matcher(stripped)
                        .matches()
                || stripped.equalsIgnoreCase(file.originalName()))) {
            throw InvalidInputException.of(field, "kasl.html.error.alt-not-descriptive");
        }
        return new ImageDescription(AltState.DESCRIBED, stripped, image.longDescription());
    }

    private static boolean sameDescription(FileLink link, ImageDescription description) {
        return link.altState() == description.altState() && Objects.equals(link.altText(), description.altText())
                && Objects.equals(link.longDescription(), description.longDescription());
    }
}
