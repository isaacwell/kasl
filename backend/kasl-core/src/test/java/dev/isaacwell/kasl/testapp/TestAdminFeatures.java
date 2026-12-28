package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.audit.NotPersonalData;
import dev.isaacwell.kasl.audit.PersonalDataExport;
import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.MediaType;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.security.AuthenticatedOnly;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import dev.isaacwell.kasl.security.RequiresReauth;
import dev.isaacwell.kasl.security.SuperAdminOnly;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 테스트용 사이트의 관리자 메뉴와, 권한 선언의 종류마다 하나씩 둔 관리자 API.
 */
@Configuration(proxyBeanMethods = false)
public class TestAdminFeatures {

    /** 콘텐츠 메뉴. {@code TestWebControllers}의 API도 이 메뉴를 쓴다. */
    public static final String MENU = "test";

    /** 개인정보를 처리하는 콘텐츠 메뉴. 기본 역할 "콘텐츠 담당자"에 들어가면 안 된다. */
    public static final String PERSONAL_MENU = "test-archive";

    /** 운영 메뉴. */
    public static final String OPERATION_MENU = "test-member";

    @Bean
    AdminMenu testMenu() {
        return AdminMenu.site(MENU, "test.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
                PermissionAction.CREATE, PermissionAction.UPDATE, PermissionAction.DELETE, PermissionAction.EXPORT);
    }

    @Bean
    AdminMenu testArchiveMenu() {
        return AdminMenu
                .site(PERSONAL_MENU, "test.archive.menu", AdminMenuGroup.CONTENT, PermissionAction.VIEW,
                        PermissionAction.UPDATE)
                .withPersonalData();
    }

    @Bean
    AdminMenu testMemberMenu() {
        return AdminMenu
                .site(OPERATION_MENU, "test.member.menu", AdminMenuGroup.ENGAGEMENT, PermissionAction.VIEW,
                        PermissionAction.EXPORT)
                .withPersonalData()
                .withOrder(10);
    }

    /**
     * 권한 선언의 종류마다 하나씩 둔 관리자 API.
     */
    @RestController
    public static class PermissionApi {

        @GetMapping("/api/admin/test/items")
        @RequiresPermission(menu = MENU, action = PermissionAction.VIEW)
        Map<String, String> list() {
            return Map.of("listed", "true");
        }

        @PutMapping("/api/admin/test/items/{id}")
        @RequiresPermission(menu = MENU, action = PermissionAction.UPDATE)
        Map<String, String> update(@PathVariable long id) {
            return Map.of("updated", Long.toString(id));
        }

        @PostMapping("/api/admin/test/items/{id}/export")
        @RequiresPermission(menu = MENU, action = PermissionAction.EXPORT)
        @RequiresReauth
        Map<String, String> export(@PathVariable long id) {
            return Map.of("exported", Long.toString(id));
        }

        @PostMapping("/api/admin/test/super")
        @SuperAdminOnly
        Map<String, String> superOnly() {
            return Map.of("super", "true");
        }

        @GetMapping("/api/admin/test/whoami")
        @AuthenticatedOnly
        AdminPrincipal whoAmI(@CurrentAdmin AdminPrincipal admin) {
            return admin;
        }
    }

    /**
     * 개인정보 처리 메뉴의 조회·내려받기 API. 코어가 열람 기록을 자동으로 남기는지 테스트한다.
     */
    @RestController
    public static class PersonalDataApi {

        /** 테스트용 사람 목록의 주소. */
        public static final String PEOPLE = "/api/admin/test/people";

        @GetMapping(PEOPLE)
        @RequiresPermission(menu = OPERATION_MENU, action = PermissionAction.VIEW)
        PageResponse<TestPerson> list(PageRequestParams page) {
            return PageResponse.of(List.of(new TestPerson(1, "가상 인물 1"), new TestPerson(2, "가상 인물 2")), page, 2);
        }

        @GetMapping(PEOPLE + "/{id}")
        @RequiresPermission(menu = OPERATION_MENU, action = PermissionAction.VIEW)
        TestPerson get(@PathVariable long id) {
            if (id > 100) {
                throw new NotFoundException();
            }
            return new TestPerson(id, "가상 인물 " + id);
        }

        @GetMapping(PEOPLE + "/count")
        @RequiresPermission(menu = OPERATION_MENU, action = PermissionAction.VIEW)
        @NotPersonalData("건수만 준다")
        Map<String, Long> count() {
            return Map.of("count", 2L);
        }

        @GetMapping(PEOPLE + "/export")
        @RequiresPermission(menu = OPERATION_MENU, action = PermissionAction.EXPORT)
        PersonalDataExport export() {
            return new PersonalDataExport("people.csv", MediaType.parseMediaType("text/csv"),
                    "id,name\n1,가상 인물 1\n".getBytes(StandardCharsets.UTF_8), List.of("test-person:1"));
        }
    }

    /**
     * 테스트용 개인정보 응답.
     *
     * @param id
     *            id
     * @param name
     *            이름(가상 값)
     */
    public record TestPerson(long id, String name) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return "test-person:" + id;
        }
    }
}
