package org.example.demo.examplepost;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.publishing.PublishStatusRequest;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostAdminDetail;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostAdminItem;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostDetail;
import org.example.demo.examplepost.ExamplePostDtos.ExamplePostRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 견본 게시물의 관리자 API. API마다 메뉴와 동작을 선언한다(선언이 없으면 앱이 시작하지 않는다).
 */
@RestController
public class ExamplePostAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/example-posts";

    private static final String MENU = ExamplePostFeature.TYPE;

    private final ExamplePostService service;

    ExamplePostAdminController(ExamplePostService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    PageResponse<ExamplePostAdminItem> list(
            @RequestParam(name = KaslLocales.LOCALE_PARAMETER, required = false) @Nullable String locale,
            @RequestParam(name = SearchPattern.PARAMETER, required = false) @Nullable String q,
            PageRequestParams page) {
        return service.find(locale, q, page);
    }

    @GetMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    ExamplePostAdminDetail get(@PathVariable long id) {
        return service.get(id);
    }

    /** 미리보기: 공개 상세와 같은 모양. 공개 주소에는 미리보기 경로가 없다. */
    @GetMapping(BASE + "/{id}/preview")
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    ExamplePostDetail preview(@PathVariable long id) {
        return service.preview(id);
    }

    @PostMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.CREATE)
    ResponseEntity<ExamplePostAdminDetail> create(@CurrentAdmin AdminPrincipal admin,
            @Valid @RequestBody ExamplePostRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(admin, request));
    }

    @PutMapping(BASE + "/{id}")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExamplePostAdminDetail update(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody ExamplePostRequest request) {
        return service.update(admin, id, request);
    }

    /** 공개 상태 변경: 공개, 예약(시각 필요), 숨김, 임시. */
    @PostMapping(BASE + "/{id}/status")
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExamplePostAdminDetail changeStatus(@PathVariable long id, @Valid @RequestBody PublishStatusRequest request) {
        return service.changeStatus(id, request);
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
