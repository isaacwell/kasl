package dev.isaacwell.kasl.popupzone.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.popupzone.PopupZone;
import dev.isaacwell.kasl.popupzone.PopupZoneItemRequest;
import dev.isaacwell.kasl.popupzone.PopupZoneItemView;
import dev.isaacwell.kasl.popupzone.PopupZonePlacement;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 팝업존 관리의 API. 정렬 목록형 기능의 표준 모양이다({@code docs/recipes/ordered.md}): 목록, 등록, 수정, 순서 바꾸기, 삭제(휴지통).
 */
@RestController
public class PopupZoneAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/popup-zone-items";

    private static final String MENU = PopupZone.TYPE;

    private final PopupZone popupZone;

    /**
     * @param popupZone
     *            팝업존 서비스
     */
    public PopupZoneAdminController(PopupZone popupZone) {
        this.popupZone = popupZone;
    }

    /** 공지 전부(예정, 게시 중, 종료), 순서대로. */
    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    List<PopupZoneItemView> list() {
        return popupZone.findAll();
    }

    /** 공지에 고를 수 있는 위치: 사이트 화면이 팝업존을 그리는 곳만. */
    @GetMapping(BASE + "/placements")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    List<PopupZonePlacement> placements() {
        return popupZone.placements();
    }

    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    PopupZoneItemView get(@PathVariable long id) {
        return popupZone.get(id);
    }

    @PostMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.CREATE)
    ResponseEntity<PopupZoneItemView> create(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody PopupZoneItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(popupZone.create(admin, request));
    }

    @PutMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    PopupZoneItemView update(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody PopupZoneItemRequest request) {
        return popupZone.update(admin, id, request);
    }

    /** 순서 바꾸기. 지금 있는 공지를 빠짐없이 한 번씩 담아 보낸다. */
    @PutMapping(BASE + "/order")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    List<PopupZoneItemView> reorder(@Valid @RequestBody PopupZoneOrderRequest request) {
        return popupZone.reorder(request.ids());
    }

    /** 삭제: 휴지통으로 옮긴다. */
    @DeleteMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.DELETE)
    ResponseEntity<Void> delete(@PathVariable long id) {
        popupZone.delete(id);
        return ResponseEntity.noContent()
                .build();
    }
}
