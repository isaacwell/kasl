package org.example.demo.exampleordered;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.Reorder;
import dev.isaacwell.kasl.files.StoredFiles;
import dev.isaacwell.kasl.files.ImageDescriptionRequest;
import dev.isaacwell.kasl.files.ImageDescriptionView;
import dev.isaacwell.kasl.files.LinkedImages;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.files.OwnerVisibility;
import dev.isaacwell.kasl.files.PublicImage;
import dev.isaacwell.kasl.trash.Trash;
import java.util.List;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedAdminItem;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedRequest;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedView;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 견본 정렬 항목의 업무 규칙. 공개용 메소드와 관리용 메소드를 함께 둔다.
 *
 * <p>
 * 공개 상태가 없는 기능이라 항목은 휴지통에 없는 동안 공개다. 그래서 만들 때 파일의 공개 범위를 공개로 알리고, 이미지에는 설명이 있어야 저장된다(설명 요청 상태로는 둘 수 없다).
 */
@Service
public class ExampleOrderedService {

    private final ExampleOrderedRepository repository;

    private final Trash trash;

    private final StoredFiles files;

    private final LinkedImages images;

    private final AuditLog auditLog;

    ExampleOrderedService(ExampleOrderedRepository repository, Trash trash, StoredFiles files, LinkedImages images,
            AuditLog auditLog) {
        this.repository = repository;
        this.trash = trash;
        this.files = files;
        this.images = images;
        this.auditLog = auditLog;
    }

    // ---- 공개용 ----

    /**
     * 공개 목록: 관리자가 정한 순서대로 전부(개수가 적어 페이지를 나누지 않는다).
     */
    @Transactional(readOnly = true)
    public List<ExampleOrderedView> findAllPublic() {
        return repository.findAllByOrderBySortOrderAscIdAsc()
                .stream()
                .map(this::publicView)
                .toList();
    }

    // ---- 관리용 ----

    @Transactional(readOnly = true)
    public List<ExampleOrderedAdminItem> findAll() {
        return repository.findAllByOrderBySortOrderAscIdAsc()
                .stream()
                .map(this::adminItem)
                .toList();
    }

    @Transactional(readOnly = true)
    public ExampleOrderedAdminItem get(long id) {
        return adminItem(require(id));
    }

    /**
     * 등록. 새 항목은 목록의 맨 끝에 둔다.
     */
    @Transactional
    public ExampleOrderedAdminItem create(AdminPrincipal admin, ExampleOrderedRequest request) {
        int last = repository.findAllByOrderBySortOrderAscIdAsc()
                .stream()
                .mapToInt(ExampleOrdered::getSortOrder)
                .max()
                .orElse(-1);
        ExampleOrdered item = repository.save(new ExampleOrdered(request.name(), request.description(), last + 1));
        Owner owner = owner(idOf(item));
        // 공개 상태가 없는 기능이라 항목이 있으면 공개다. 이미지를 붙이기 전에 알려야 설명 요청 상태의 이미지가 거부된다.
        files.setOwnerVisibility(owner, OwnerVisibility.PUBLIC);
        saveImage(admin, owner, request.image());
        auditLog.record(AuditEntry.builder(ExampleOrderedAction.CREATE)
                .target(ExampleOrderedFeature.TYPE, item.getId(), item.getName())
                .build());
        repository.flush();
        return adminItem(item);
    }

    /**
     * 수정.
     *
     * @throws ConflictException
     *             화면이 읽은 뒤에 다른 사람이 먼저 고쳤을 때
     */
    @Transactional
    public ExampleOrderedAdminItem update(AdminPrincipal admin, long id, ExampleOrderedRequest request) {
        ExampleOrdered item = require(id);
        item.beginEdit(request.version());
        item.change(request.name(), request.description());
        saveImage(admin, owner(id), request.image());
        auditLog.record(AuditEntry.builder(ExampleOrderedAction.UPDATE)
                .target(ExampleOrderedFeature.TYPE, id, item.getName())
                .build());
        repository.flush();
        return adminItem(item);
    }

    /**
     * 순서 바꾸기. 목록이 지금의 항목과 맞지 않으면(그사이 누가 더하거나 지웠으면) 거부된다.
     */
    @Transactional
    public List<ExampleOrderedAdminItem> reorder(List<Long> ids) {
        Reorder.apply(repository.findAll(), ids);
        auditLog.record(AuditEntry.builder(ExampleOrderedAction.REORDER)
                .target(ExampleOrderedFeature.TYPE, null)
                .detail("ids", ids)
                .build());
        repository.flush();
        return findAll();
    }

    /**
     * 삭제: 휴지통으로 옮긴다.
     */
    @Transactional
    public void delete(long id) {
        trash.moveToTrash(require(id));
    }

    private void saveImage(AdminPrincipal admin, Owner owner, @Nullable ImageDescriptionRequest image) {
        images.save(admin, owner, ExampleOrderedFeature.IMAGE_ROLE, "image",
                image == null ? List.of() : List.of(image));
    }

    private ExampleOrderedView publicView(ExampleOrdered item) {
        long id = idOf(item);
        List<PublicImage> linked = files.publicImages(owner(id), ExampleOrderedFeature.IMAGE_ROLE);
        return new ExampleOrderedView(id, item.getName(), item.getDescription(),
                linked.isEmpty() ? null : linked.get(0));
    }

    private ExampleOrderedAdminItem adminItem(ExampleOrdered item) {
        long id = idOf(item);
        List<ImageDescriptionView> linked = images.forEdit(owner(id), ExampleOrderedFeature.IMAGE_ROLE);
        return new ExampleOrderedAdminItem(id, item.getName(), item.getDescription(),
                linked.isEmpty() ? null : linked.get(0), item.getSortOrder(), item.getVersion());
    }

    private ExampleOrdered require(long id) {
        return repository.findById(id)
                .orElseThrow(NotFoundException::new);
    }

    private static long idOf(ExampleOrdered item) {
        Long id = item.getId();
        if (id == null) {
            throw new IllegalStateException("아직 저장하지 않은 항목입니다");
        }
        return id;
    }

    private static Owner owner(long id) {
        return Owner.of(ExampleOrderedFeature.TYPE, id);
    }
}
