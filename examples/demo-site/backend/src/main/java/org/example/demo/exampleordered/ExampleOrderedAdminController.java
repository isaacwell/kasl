package org.example.demo.exampleordered;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import java.util.List;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedAdminItem;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedOrderRequest;
import org.example.demo.exampleordered.ExampleOrderedDtos.ExampleOrderedRequest;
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
 * 견본 정렬 항목의 관리자 API.
 */
@RestController
public class ExampleOrderedAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/example-ordered-items";

    private static final String MENU = ExampleOrderedFeature.TYPE;

    private final ExampleOrderedService service;

    ExampleOrderedAdminController(ExampleOrderedService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    List<ExampleOrderedAdminItem> list() {
        return service.findAll();
    }

    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    ExampleOrderedAdminItem get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.CREATE)
    ResponseEntity<ExampleOrderedAdminItem> create(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ExampleOrderedRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(admin, request));
    }

    @PutMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExampleOrderedAdminItem update(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ExampleOrderedRequest request) {
        return service.update(admin, id, request);
    }

    /** 순서 바꾸기: 새 순서의 id 목록을 통째로 보낸다. */
    @PutMapping(BASE + "/order")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    List<ExampleOrderedAdminItem> reorder(@Valid @RequestBody ExampleOrderedOrderRequest request) {
        return service.reorder(request.ids());
    }

    /** 삭제: 휴지통으로 옮긴다. */
    @DeleteMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.DELETE)
    ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent()
                .build();
    }
}
