package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.security.internal.PermissionInterceptor;
import dev.isaacwell.kasl.inbound.internal.InboundEndpoints;
import dev.isaacwell.kasl.security.internal.PublicWriteEndpoints;
import dev.isaacwell.kasl.security.internal.ReauthRequiredException;
import dev.isaacwell.kasl.security.internal.SecurityStartupValidator;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.example.site.SiteOutsideApiControllers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class AdminApiDeclarationsTest {

    private static final PublicEndpointRegistry EMPTY_REGISTRY = new PublicEndpointRegistry(List.of());

    /** 등록된 관리자 메뉴: 공지(수정)와 게시판(조회). */
    private static final Map<String, Set<PermissionAction>> MENUS = Map.of("notice", Set.of(PermissionAction.UPDATE),
            "board", Set.of(PermissionAction.VIEW));

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private static RequestMappingHandlerMapping createMapping(Class<?>... controllers) {
        StaticWebApplicationContext context = new StaticWebApplicationContext();
        for (Class<?> controller : controllers) {
            context.registerSingleton(controller.getSimpleName(), controller);
        }
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setApplicationContext(context);
        mapping.afterPropertiesSet();
        return mapping;
    }

    private static HandlerMethod createHandler(Object controller, String method) throws NoSuchMethodException {
        return new HandlerMethod(controller, controller.getClass()
                .getDeclaredMethod(method));
    }

    private static AdminPermissionEvaluator createEvaluator(boolean permission, boolean reauthenticated) {
        return new AdminPermissionEvaluator() {

            @Override
            public boolean hasPermission(Authentication authentication, String menu, PermissionAction action) {
                return permission && menu.equals("notice") && action == PermissionAction.UPDATE;
            }

            @Override
            public boolean isSuperAdmin(Authentication authentication) {
                return false;
            }

            @Override
            public boolean isAdmin(Authentication authentication) {
                return true;
            }

            @Override
            public boolean isRecentlyReauthenticated(Authentication authentication, HttpServletRequest request) {
                return reauthenticated;
            }
        };
    }

    @RestController
    static class UndeclaredAdminController {

        @GetMapping("/api/admin/reports")
        String reports() {
            return "";
        }
    }

    @RestController
    @SuperAdminOnly
    static class DeclaredAdminController {

        @GetMapping("/api/admin/accounts")
        String accounts() {
            return "";
        }

        @PostMapping("/api/admin/notices")
        @RequiresPermission(menu = "notice", action = PermissionAction.UPDATE)
        @RequiresReauth
        String update() {
            return "";
        }

        @GetMapping("/api/admin/me")
        @AuthenticatedOnly
        String me() {
            return "";
        }
    }

    @RestController
    static class DoubleDeclaredController {

        @GetMapping("/api/admin/double")
        @SuperAdminOnly
        @AuthenticatedOnly
        String both() {
            return "";
        }
    }

    @RestController
    static class LoginController {

        @PostMapping("/api/admin/auth/login")
        String login() {
            return "";
        }
    }

    @RestController
    static class PublicWriteController {

        @PostMapping("/api/public/contact")
        String contact() {
            return "";
        }
    }

    @RestController
    static class AnyMethodPublicController {

        @RequestMapping("/api/public/anything")
        String anything() {
            return "";
        }
    }

    @RestController
    static class OutsideAreaController {

        @GetMapping("/api/internal/stats")
        String stats() {
            return "";
        }
    }

    @RestController
    static class UnknownMenuController {

        @GetMapping("/api/admin/notices")
        @RequiresPermission(menu = "notise", action = PermissionAction.UPDATE)
        String notices() {
            return "";
        }
    }

    @RestController
    static class UnusedActionController {

        @PostMapping("/api/admin/boards")
        @RequiresPermission(menu = "board", action = PermissionAction.DELETE)
        String delete() {
            return "";
        }
    }

    @RestController
    static class PageController {

        @GetMapping("/notices")
        String page() {
            return "";
        }
    }

    @Nested
    @DisplayName("findViolations 테스트")
    class FindViolationsTest {

        @Test
        @DisplayName("권한 선언이 없는 관리자 API는 검사에 걸린다")
        void findViolations_adminHandlerWithoutDeclaration_reports() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(UndeclaredAdminController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).singleElement()
                    .asString()
                    .contains("/api/admin/reports")
                    .contains("UndeclaredAdminController#reports");
        }

        @Test
        @DisplayName("메소드나 클래스에 선언이 하나씩 있는 관리자 API는 통과한다")
        void findViolations_declaredHandlers_passes() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(DeclaredAdminController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("한 메소드에 권한 선언이 둘이면 걸린다")
        void findViolations_twoDeclarations_reports() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(DoubleDeclaredController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).hasSize(1);
        }

        @Test
        @DisplayName("예외 목록에 등록한 로그인 API는 선언이 없어도 통과한다")
        void findViolations_registeredLoginEndpoint_passes() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(LoginController.class);
            PublicEndpointRegistry registry = new PublicEndpointRegistry(
                    List.of(() -> List.of(PublicEndpoint.of(HttpMethod.POST, "/api/admin/auth/login",
                            RateLimitPolicy.of("login", 10, Duration.ofMinutes(1))))));

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, registry, MENUS);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("예외 목록에 없는 /api/public의 쓰기 핸들러는 걸린다")
        void findViolations_unregisteredPublicWrite_reports() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(PublicWriteController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).singleElement()
                    .asString()
                    .contains("/api/public/contact");
        }

        @Test
        @DisplayName("메소드를 정하지 않은 /api/public 핸들러는 걸린다(모든 메소드를 받게 된다)")
        void findViolations_publicHandlerWithoutMethod_reports() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(AnyMethodPublicController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).hasSize(1);
        }

        @Test
        @DisplayName("세 영역 밖의 /api 핸들러는 걸린다")
        void findViolations_handlerOutsideAreas_reports() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(OutsideAreaController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).singleElement()
                    .asString()
                    .contains("/api/internal/stats");
        }

        @Test
        @DisplayName("등록된 관리자 메뉴에 없는 메뉴 키를 선언한 관리자 API는 가까운 키와 함께 걸린다")
        void findViolations_unknownMenuKey_reportsWithNearestKey() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(UnknownMenuController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).singleElement()
                    .asString()
                    .contains("UnknownMenuController#notices", "'notise'", "가까운 등록된 키: notice");
        }

        @Test
        @DisplayName("메뉴가 쓰지 않는 동작을 선언한 관리자 API는 걸린다")
        void findViolations_actionNotUsedByMenu_reports() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(UnusedActionController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).singleElement()
                    .asString()
                    .contains("UnusedActionController#delete", "DELETE");
        }

        @Test
        @DisplayName("다른 등록에 따라 지금 내놓지 않는 메뉴의 키(withheldMenuKeys)는 걸리지 않는다")
        void findViolations_withheldMenuKey_passes() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(UnknownMenuController.class);
            Map<String, Set<PermissionAction>> menus = new AdminMenus(List.of(), Set.of("notise")).actionsByKey();

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, menus);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("관리자 인증이 없는 구성(메뉴 목록 없음)에서는 메뉴 키를 비교하지 않는다")
        void findViolations_withoutMenus_skipsMenuCheck() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(UnknownMenuController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, null);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("사이트가 /api 밖에 둔 쓰기 핸들러와 메소드를 정하지 않은 핸들러는 걸린다")
        void findViolations_siteWriteOutsideApi_reports() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(SiteOutsideApiControllers.Write.class,
                    SiteOutsideApiControllers.AnyMethod.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).satisfiesExactly(violation -> assertThat(violation).contains("/callback"),
                    violation -> assertThat(violation).contains("/export", "@GetMapping"));
        }

        @Test
        @DisplayName("사이트가 /api 밖에 둔 읽기 핸들러는 통과한다")
        void findViolations_siteReadOutsideApi_passes() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(SiteOutsideApiControllers.Read.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("API가 아닌 화면 핸들러는 검사 대상이 아니다")
        void findViolations_pageHandler_passes() {
            // Given
            RequestMappingHandlerMapping mapping = createMapping(PageController.class);

            // When
            List<String> violations = AdminApiDeclarations.findViolations(mapping, EMPTY_REGISTRY, MENUS);

            // Then
            assertThat(violations).isEmpty();
        }
    }

    @Nested
    @DisplayName("afterSingletonsInstantiated 테스트")
    class AfterSingletonsInstantiatedTest {

        private static SecurityStartupValidator createValidator(DefaultListableBeanFactory beanFactory) {
            return new SecurityStartupValidator(beanFactory.getBeanProvider(SecurityFilterChain.class),
                    beanFactory.getBeanProvider(WebSecurityCustomizer.class),
                    beanFactory.getBeanProvider(RequestMappingHandlerMapping.class), EMPTY_REGISTRY,
                    new PublicWriteEndpoints(new PublicEndpointRegistry(List.of())),
                    new InboundEndpoints(EMPTY_REGISTRY, Map.of(), false, beanFactory), () -> MENUS);
        }

        private static SecurityFilterChain createChain() {
            return new DefaultSecurityFilterChain(request -> true);
        }

        @Test
        @DisplayName("권한 선언이 없는 관리자 API가 있으면 앱이 시작하지 않는다")
        void afterSingletonsInstantiated_undeclaredAdminApi_throws() {
            // Given
            DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
            beanFactory.registerSingleton("chain", createChain());
            beanFactory.registerSingleton("mapping", createMapping(UndeclaredAdminController.class));

            // When & Then
            assertThatThrownBy(() -> createValidator(beanFactory).afterSingletonsInstantiated())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("/api/admin/reports");
        }

        @Test
        @DisplayName("등록된 메뉴에 없는 메뉴 키를 선언한 관리자 API가 있으면 앱이 시작하지 않는다")
        void afterSingletonsInstantiated_unknownMenuKey_throws() {
            // Given
            DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
            beanFactory.registerSingleton("chain", createChain());
            beanFactory.registerSingleton("mapping", createMapping(UnknownMenuController.class));

            // When & Then
            assertThatThrownBy(() -> createValidator(beanFactory).afterSingletonsInstantiated())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("'notise'");
        }

        @Test
        @DisplayName("사이트가 자기 SecurityFilterChain을 더 두면 앱이 시작하지 않는다")
        void afterSingletonsInstantiated_secondFilterChain_throws() {
            // Given
            DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
            beanFactory.registerSingleton("chain", createChain());
            beanFactory.registerSingleton("siteChain", createChain());

            // When & Then
            assertThatThrownBy(() -> createValidator(beanFactory).afterSingletonsInstantiated())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("SecurityFilterChain");
        }

        @Test
        @DisplayName("보안 검사에서 경로를 빼는 WebSecurityCustomizer가 있으면 앱이 시작하지 않는다")
        void afterSingletonsInstantiated_webSecurityCustomizer_throws() {
            // Given
            DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
            beanFactory.registerSingleton("chain", createChain());
            WebSecurityCustomizer customizer = web -> {
            };
            beanFactory.registerSingleton("customizer", customizer);

            // When & Then
            assertThatThrownBy(() -> createValidator(beanFactory).afterSingletonsInstantiated())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("WebSecurityCustomizer");
        }
    }

    @Nested
    @DisplayName("preHandle 테스트")
    class PreHandleTest {

        @Test
        @DisplayName("판정 구현이 없을 때의 기본값은 로그인한 관리자도 모두 거부한다")
        void preHandle_defaultEvaluator_deniesAuthenticatedAdmin() throws Exception {
            // Given
            SecurityContextHolder.getContext()
                    .setAuthentication(new TestingAuthenticationToken("admin1", "", "ROLE_ADMIN"));
            PermissionInterceptor interceptor = new PermissionInterceptor(AdminPermissionEvaluator.denyAll());
            HandlerMethod handler = createHandler(new DeclaredAdminController(), "me");

            // When & Then
            assertThatThrownBy(() -> interceptor.preHandle(new MockHttpServletRequest(),
                    new MockHttpServletResponse(), handler)).isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("메뉴 권한이 있고 재인증도 했으면 통과한다")
        void preHandle_permissionAndReauth_passes() throws Exception {
            // Given
            SecurityContextHolder.getContext()
                    .setAuthentication(new TestingAuthenticationToken("admin1", "", "ROLE_ADMIN"));
            PermissionInterceptor interceptor = new PermissionInterceptor(createEvaluator(true, true));
            HandlerMethod handler = createHandler(new DeclaredAdminController(), "update");

            // When
            boolean proceed = interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(),
                    handler);

            // Then
            assertThat(proceed).isTrue();
        }

        @Test
        @DisplayName("메뉴 권한이 없으면 403이다")
        void preHandle_withoutPermission_throwsForbidden() throws Exception {
            // Given
            SecurityContextHolder.getContext()
                    .setAuthentication(new TestingAuthenticationToken("admin1", "", "ROLE_ADMIN"));
            PermissionInterceptor interceptor = new PermissionInterceptor(createEvaluator(false, true));
            HandlerMethod handler = createHandler(new DeclaredAdminController(), "update");

            // When & Then
            assertThatThrownBy(() -> interceptor.preHandle(new MockHttpServletRequest(),
                    new MockHttpServletResponse(), handler)).isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("권한은 있지만 재인증하지 않았으면 재인증을 요구한다")
        void preHandle_withoutReauth_throwsReauthRequired() throws Exception {
            // Given
            SecurityContextHolder.getContext()
                    .setAuthentication(new TestingAuthenticationToken("admin1", "", "ROLE_ADMIN"));
            PermissionInterceptor interceptor = new PermissionInterceptor(createEvaluator(true, false));
            HandlerMethod handler = createHandler(new DeclaredAdminController(), "update");

            // When & Then
            assertThatThrownBy(() -> interceptor.preHandle(new MockHttpServletRequest(),
                    new MockHttpServletResponse(), handler)).isInstanceOf(ReauthRequiredException.class);
        }
    }
}
