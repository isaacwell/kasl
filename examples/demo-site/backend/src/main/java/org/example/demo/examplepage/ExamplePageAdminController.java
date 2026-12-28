package org.example.demo.examplepage;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import org.example.demo.examplepage.ExamplePageDtos.ExamplePageAdminView;
import org.example.demo.examplepage.ExamplePageDtos.ExamplePageRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 견본 페이지의 관리자 API. 레코드가 하나라 주소에 id가 없다. 고칠 언어판은 쿼리 {@code locale}(조회)과 요청의 {@code locale}(저장)로 고른다.
 */
@RestController
public class ExamplePageAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/example-page";

    private static final String MENU = ExamplePageFeature.TYPE;

    private final ExamplePageService service;

    ExamplePageAdminController(ExamplePageService service) {
        this.service = service;
    }

    @GetMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
    ExamplePageAdminView get(
            @RequestParam(name = KaslLocales.LOCALE_PARAMETER, required = false) @Nullable String locale) {
        return service.get(locale);
    }

    @PutMapping(BASE)
    @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
    ExamplePageAdminView save(@CurrentAdmin AdminPrincipal admin, @Valid @RequestBody ExamplePageRequest request) {
        return service.save(admin, request);
    }
}
