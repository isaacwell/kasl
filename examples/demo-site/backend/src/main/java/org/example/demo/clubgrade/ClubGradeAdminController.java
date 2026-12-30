package org.example.demo.clubgrade;

import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import org.example.demo.clubgrade.ClubGradeDtos.ClubGradeRequest;
import org.example.demo.clubgrade.ClubGradeDtos.ClubGradeView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 동호회 등급의 관리자 API. 관리자 회원 상세의 "동호회 등급" 구역이 부른다.
 *
 * <p>
 * 회원 관리({@code members})의 권한이 아니라 이 기능의 메뉴 권한을 본다. 화면이 구역을 그리지 않는 것과 별개로 서버가 거절한다.
 */
@RestController
public class ClubGradeAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/club-grades";

    private final ClubGradeService service;

    ClubGradeAdminController(ClubGradeService service) {
        this.service = service;
    }

    @GetMapping(BASE + "/{memberId}")
    @RequiresPermission(menu = ClubGradeFeature.MENU, action = PermissionAction.VIEW)
    ClubGradeView get(@PathVariable long memberId) {
        return service.get(memberId);
    }

    @PutMapping(BASE + "/{memberId}")
    @RequiresPermission(menu = ClubGradeFeature.MENU, action = PermissionAction.UPDATE)
    ClubGradeView update(@PathVariable long memberId, @Valid @RequestBody ClubGradeRequest request) {
        return service.update(memberId, request);
    }
}
