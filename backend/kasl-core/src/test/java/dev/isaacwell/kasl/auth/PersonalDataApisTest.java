package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.PersonalDataView;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 사이트의 기능이 회원 상세의 구역에 쓰는 조회 API도 "개인정보 처리" 메뉴의 시작 검사가 보는지.
 */
class PersonalDataApisTest {

    private static final AdminMenu PLAIN = AdminMenu.site("grade", "site.grade.menu", AdminMenuGroup.ENGAGEMENT,
            PermissionAction.VIEW, PermissionAction.UPDATE);

    record Grade(String grade) {
    }

    record MemberGrade(long memberId, String grade) implements PersonalDataView {

        @Override
        public String subjectRef() {
            return "member:" + memberId;
        }
    }

    @RestController
    static class WithoutSubjectController {

        @GetMapping("/api/admin/grades/{memberId}")
        @RequiresPermission(menu = "grade", action = PermissionAction.VIEW)
        Grade get(@PathVariable long memberId) {
            return new Grade("regular");
        }
    }

    @RestController
    static class WithSubjectController {

        @GetMapping("/api/admin/grades/{memberId}")
        @RequiresPermission(menu = "grade", action = PermissionAction.VIEW)
        MemberGrade get(@PathVariable long memberId) {
            return new MemberGrade(memberId, "regular");
        }
    }

    private static List<String> violations(Class<?> controller, AdminMenu menu) {
        StaticWebApplicationContext context = new StaticWebApplicationContext();
        context.registerSingleton(controller.getSimpleName(), controller);
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setApplicationContext(context);
        mapping.afterPropertiesSet();
        return PersonalDataApis.findViolations(mapping, new AdminMenus(List.of(menu)));
    }

    @Nested
    @DisplayName("findViolations 테스트")
    class FindViolationsTest {

        @Test
        @DisplayName("사이트의 메뉴가 개인정보를 다루는 메뉴이면 누구의 정보인지 알리지 않는 조회 응답을 찾는다")
        void findViolations_siteMenuWithPersonalData_reportsResponseWithoutSubject() {
            // When
            List<String> found = violations(WithoutSubjectController.class, PLAIN.withPersonalData());

            // Then
            assertThat(found).singleElement()
                    .asString()
                    .contains("WithoutSubjectController#get", "PersonalDataView");
        }

        @Test
        @DisplayName("조회 응답이 PersonalDataView이면 통과한다")
        void findViolations_responseWithSubject_passes() {
            assertThat(violations(WithSubjectController.class, PLAIN.withPersonalData())).isEmpty();
        }

        @Test
        @DisplayName("개인정보를 다루는 메뉴로 등록하지 않은 메뉴의 API는 보지 않는다(회원 상세는 그런 메뉴의 구역을 그리지 않는다)")
        void findViolations_menuWithoutPersonalData_isNotChecked() {
            assertThat(violations(WithoutSubjectController.class, PLAIN)).isEmpty();
        }
    }
}
