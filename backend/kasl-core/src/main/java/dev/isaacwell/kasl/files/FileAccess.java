package dev.isaacwell.kasl.files;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.security.PermissionAction;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 관리자가 그 파일을 봐도 되는지 판단한다.
 *
 * <p>
 * 파일에는 메뉴가 없다. 올리는 일은 로그인한 관리자 누구나 할 수 있고, 볼 수 있는지는 파일의 지금 상태로 정한다.
 *
 * <ul>
 * <li>최고관리자: 모든 파일.
 * <li>임시 상태(연결 없음): 올린 사람만.
 * <li>글에 연결된 파일: 그 글을 다루는 메뉴({@link FileOwnerType#menu()})의 보기 권한이 있는 관리자. 여러 글이 쓰면 그 가운데 하나만 볼 수 있어도 된다.
 * </ul>
 *
 * <p>
 * 서명된 임시 주소({@link MediaUrls#signedUrl})는 주소 자체가 권한이므로 만들기 전에 꼭 여기서 확인한다. 볼 수 없는 파일은 없는 파일과 똑같이 답한다(파일 id가 맞는지 드러나지
 * 않게).
 */
public class FileAccess {

    private final StoredFileOperations files;

    private final FileOwnerTypes ownerTypes;

    /**
     * @param files
     *            파일 서비스
     * @param ownerTypes
     *            등록된 소유자 종류
     */
    public FileAccess(StoredFileOperations files, FileOwnerTypes ownerTypes) {
        this.files = files;
        this.ownerTypes = ownerTypes;
    }

    /**
     * 이 관리자가 볼 수 있는 파일이면 돌려준다. 없는 파일이거나 볼 수 없으면 빈 값이다.
     */
    public Optional<StoredFile> findViewable(AdminPrincipal admin, String fileId) {
        return files.find(fileId)
                .filter(file -> canView(admin, file));
    }

    /**
     * 이 관리자가 그 파일을 볼 수 있는지.
     */
    public boolean canView(AdminPrincipal admin, StoredFile file) {
        if (admin.superAdmin()) {
            return true;
        }
        List<FileLink> usages = files.usages(file.id());
        if (usages.isEmpty()) {
            return Objects.equals(file.uploadedBy(), admin.id());
        }
        for (FileLink usage : usages) {
            String menu = ownerTypes.find(usage.owner()
                    .type())
                    .map(FileOwnerType::menu)
                    .orElse(null);
            if (menu != null && admin.has(menu, PermissionAction.VIEW)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 이 관리자가 그 종류의 글에 붙일 파일을 올려도 되는지. 그 메뉴의 등록이나 수정 권한이 있어야 한다. 메뉴가 없는 종류는 최고관리자만 된다. 등록하지 않은 종류면 거짓이다.
     */
    public boolean canUploadTo(AdminPrincipal admin, String ownerType) {
        return ownerTypes.find(ownerType)
                .map(type -> {
                    String menu = type.menu();
                    return admin.superAdmin() || (menu != null && (admin.has(menu, PermissionAction.CREATE)
                            || admin.has(menu, PermissionAction.UPDATE)));
                })
                .orElse(false);
    }

    /**
     * 글을 저장하는 요청이 보낸 파일 id들을 이 관리자가 연결해도 되는지 확인한다. {@link StoredFiles#link}를 부르기 전에 쓴다.
     *
     * <p>
     * 남이 올린 임시 파일이나 볼 권한이 없는 글의 파일을 자기 글에 붙여 공개하는 일을 막는다. 파일 id는 추측할 수 없는 값이지만, 그 하나에만 기대지 않는다.
     *
     * @throws InvalidInputException
     *             없는 파일이거나 볼 수 없는 파일이 있을 때(둘을 구분하지 않는다)
     */
    public void requireLinkable(AdminPrincipal admin, Collection<String> fileIds) {
        for (String fileId : fileIds) {
            if (findViewable(admin, fileId).isEmpty()) {
                throw InvalidInputException.of("fileIds", "kasl.files.error.unknown-file");
            }
        }
    }
}
