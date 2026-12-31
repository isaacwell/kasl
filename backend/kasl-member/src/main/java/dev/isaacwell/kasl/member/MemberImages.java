package dev.isaacwell.kasl.member;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.files.AltState;
import dev.isaacwell.kasl.files.FileKind;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.StoredFiles;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 회원이 글의 본문 밖에 붙이는 이미지(대표 이미지, 사진첩의 사진 등)와 그 설명. 본문 안의 이미지는 {@link MemberBodies}가 처리한다.
 *
 * <pre>
 * // 글을 저장하는 트랜잭션 안에서, 이 회원이 이 글을 수정해도 되는지 확인한 뒤
 * images.save(member, Owner.of("album", id), "photo", "photos", request.photos());
 *
 * // 읽기
 * storedFiles.publicImages(owner, "photo"); // 공개 응답
 * storedFiles.publicImagesByFile(owner, "photo"); // 기능의 행과 이미지를 파일 id로 대응시킬 때
 * images.forEdit(owner, "photo"); // 글쓴이의 수정 화면
 * </pre>
 *
 * <p>
 * 설명은 글·자리·파일의 연결마다 저장하므로, 같은 사진도 사용하는 자리마다 설명이 다를 수 있다. 규칙은 회원의 본문과 같다: 새로 붙이는 이미지는 그 회원이 올린 것만 받고, 이미지마다 대체 텍스트를
 * 입력하거나 장식용을 선택해야 하고, 관리자끼리의 절차인 "설명 요청"은 받지 않는다. 회원의 파일 이름이 파기 뒤에도 남지 않게 감사 로그에는 기록하지 않는다.
 */
public class MemberImages {

    private final LinkedImages images;

    private final StoredFiles files;

    private final MemberUploads uploads;

    MemberImages(LinkedImages images, StoredFiles files, MemberUploads uploads) {
        this.images = images;
        this.files = files;
        this.uploads = uploads;
    }

    /**
     * 그 자리의 이미지를 이 목록으로 맞추고 설명을 저장한다(목록의 순서대로). 빈 목록이면 그 자리를 비운다. <b>이 회원이 이 글을 수정해도 되는지는 확인하지 않는다</b>: 호출하는 쪽이 먼저
     * 확인한다. 저장 횟수도 세지 않으므로 본문이 없는 기능은 컨트롤러가 {@link MemberBodies#countWrite}를 호출한다.
     *
     * <p>
     * 이미 그 자리에 있던 이미지는 다른 회원이 올린 것이어도 유지할 수 있다(여러 사람이 함께 관리하는 글). 새로 붙이는 이미지만 이 회원이 올린 것이어야 한다.
     *
     * @param member
     *            저장하는 회원
     * @param owner
     *            글
     * @param role
     *            글 안에서의 자리(예: {@code cover}, {@code photo}). 본문의 자리({@link StoredFiles#BODY_ROLE})는 받지 않는다
     * @param field
     *            요청에서 이 자리의 필드 이름(오류 응답의 {@code errors[].field})
     * @param descriptions
     *            이미지와 설명. 요청의 필드에는 {@code List<@Valid @NotNull ImageDescriptionRequest>}처럼 검증을 붙인다
     * @throws InvalidInputException
     *             이 회원이 올린 이미지가 아니거나(없는 파일과 같은 문구), 이미지가 아니거나, 대체 텍스트와 장식용 가운데 선택하지 않은 이미지가 있을 때
     */
    public void save(MemberPrincipal member, Owner owner, String role, String field,
            List<ImageDescriptionRequest> descriptions) {
        if (StoredFiles.BODY_ROLE.equals(role)) {
            // 본문의 연결은 본문 HTML과 함께 맞춰야 한다: 여기서 바꾸면 본문에 남은 이미지의 파일이 삭제된다
            throw new IllegalArgumentException("본문의 이미지는 MemberBodies.save로 저장하세요");
        }
        List<String> fileIds = List.copyOf(new LinkedHashSet<>(descriptions.stream()
                .map(ImageDescriptionRequest::fileId)
                .toList()));
        images.saveByMember(fileId -> uploads.findLinkable(member, fileId), owner, role, field, fileIds, descriptions);
    }

    /**
     * 글쓴이의 수정 화면에 넣을 이미지와 설명(순서대로). 화면의 {@code MemberImageField}에 그대로 넘긴다. 이 글을 수정할 수 있는 회원에게만 내보낸다.
     *
     * <p>
     * 설명 없이 연결해 둔 이미지({@link StoredFiles#link}만 사용한 글)는 설명이 필요한 상태({@link AltState#REQUESTED})로 돌려준다: 빼고 돌려주면 회원이 글을
     * 수정해 저장할 때 그 이미지가 알림 없이 삭제된다.
     */
    public List<ImageDescriptionView> forEdit(Owner owner, String role) {
        Map<String, ImageDescriptionView> described = new HashMap<>();
        for (ImageDescriptionView view : images.forEdit(owner, role)) {
            described.put(view.fileId(), view);
        }
        return files.links(owner, role)
                .stream()
                .filter(link -> link.file()
                        .kind() == FileKind.IMAGE)
                .map(link -> link.file()
                        .id())
                .map(id -> described.getOrDefault(id, new ImageDescriptionView(id, AltState.REQUESTED, "", "")))
                .toList();
    }
}
