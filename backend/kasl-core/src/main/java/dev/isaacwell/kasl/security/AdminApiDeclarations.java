package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.inbound.internal.InboundCallRules;
import dev.isaacwell.kasl.security.internal.PublicWriteRules;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpMethod;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * API 핸들러가 경로 규칙과 권한 선언 규칙을 지키는지 검사한다.
 *
 * <ul>
 * <li>모든 {@code /api/admin/**} 핸들러에는 {@link RequiresPermission}, {@link SuperAdminOnly}, {@link AuthenticatedOnly} 중
 * 정확히 하나가 있어야 한다. 예외 목록({@link PublicEndpointRegistry})에 등록한 API(로그인 등)만 선언 없이 둔다.
 * <li>{@link RequiresPermission}의 메뉴 키와 동작은 등록된 관리자 메뉴에 있어야 한다.
 * <li>{@code /api/public/**}의 핸들러는 GET만 받는다. 쓰기는 코어·모듈이 예외 목록에 등록한 것과, 사이트가 {@code /api/public/site/} 아래에서
 * {@link PublicWrite}로 연 것만 된다. {@link PublicWrite}의 한도와 받는 값의 형식도 여기서 검사한다.
 * <li>사이트의 핸들러는 {@code /api} 밖에서 GET만 받는다. 그 밖의 메소드는 필터가 405로 막는다.
 * <li>{@code /api/inbound/**}의 핸들러는 외부 서버가 호출하는 주소({@code @InboundCall})만 둔다. 사이트와 모듈의 규칙이 같다.
 * <li>네 영역({@code public}, {@code admin}, {@code member}, {@code inbound}) 밖의 {@code /api/**} 핸들러는 둘 수 없다(어차피 404로
 * 막힌다).
 * </ul>
 *
 * <p>
 * 코어는 시작할 때 이 검사를 돌려 어긋난 핸들러가 있으면 시작하지 않는다. 새 API에 권한 선언을 빠뜨린 채 배포되는 일을 막는다. {@code kasl-test}의 도우미가 같은 검사를 테스트에서 부른다.
 */
@ModuleApi
public final class AdminApiDeclarations {

    private static final String API = "/api";

    private static final String PUBLIC_API = "/api/public";

    private static final String ADMIN_API = "/api/admin";

    private static final String MEMBER_API = "/api/member";

    private static final Set<RequestMethod> READ_METHODS = EnumSet.of(RequestMethod.GET, RequestMethod.HEAD);

    private AdminApiDeclarations() {
    }

    /**
     * 핸들러의 권한 선언. 메소드에 붙인 선언이 클래스에 붙인 선언보다 우선한다.
     *
     * @return 선언이 없으면 빈 값
     * @throws IllegalStateException
     *             한 곳에 선언이 둘 이상일 때
     */
    public static Optional<Declaration> resolve(HandlerMethod handler) {
        List<Declaration> onMethod = declarationsOn(handler.getMethod());
        List<Declaration> found = onMethod.isEmpty() ? declarationsOn(handler.getBeanType()) : onMethod;
        if (found.size() > 1) {
            throw new IllegalStateException("권한 선언은 하나만 붙이세요: " + describe(handler));
        }
        if (found.isEmpty()) {
            return Optional.empty();
        }
        boolean reauth = AnnotatedElementUtils.hasAnnotation(handler.getMethod(), RequiresReauth.class)
                || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), RequiresReauth.class);
        Declaration declaration = found.getFirst();
        return Optional
                .of(new Declaration(declaration.kind(), declaration.menu(), declaration.action(), reauth));
    }

    /**
     * 규칙을 어긴 핸들러를 찾는다.
     *
     * <p>
     * {@link RequiresPermission}의 메뉴 키와 동작은 등록된 관리자 메뉴({@code AdminMenu})에 있어야 한다. 없는 메뉴 키나 메뉴가 쓰지 않는 동작은 어느 역할에도 줄 수
     * 없어, 그 API를 최고관리자만 부를 수 있게 된 채 아무 데서도 드러나지 않는다(오타, 메뉴 빈을 빠뜨림).
     *
     * @param mapping
     *            앱의 핸들러 목록
     * @param registry
     *            경로 규칙의 예외 목록
     * @param menus
     *            등록된 관리자 메뉴의 키와 그 메뉴가 쓰는 동작({@code AdminMenus.actionsByKey()}). 관리자 인증이 없는 구성(메뉴 목록이 없다)에서만
     *            {@code null}이고, 그때는 메뉴 키를 비교하지 않는다
     * @return 위반을 설명하는 문장들. 없으면 빈 목록
     */
    public static List<String> findViolations(RequestMappingHandlerMapping mapping, PublicEndpointRegistry registry,
            @Nullable Map<String, Set<PermissionAction>> menus) {
        List<String> violations = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : mapping.getHandlerMethods()
                .entrySet()) {
            HandlerMethod handler = entry.getValue();
            Set<RequestMethod> methods = entry.getKey()
                    .getMethodsCondition()
                    .getMethods();
            for (String pattern : entry.getKey()
                    .getPatternValues()) {
                check(pattern, methods, handler, registry, menus, violations);
            }
        }
        violations.addAll(PublicWriteRules.findViolations(mapping.getHandlerMethods(),
                AdminApiDeclarations::isCoreHandler));
        violations.addAll(InboundCallRules.findViolations(mapping.getHandlerMethods()));
        return violations.stream()
                .sorted()
                .toList();
    }

    private static void check(String pattern, Set<RequestMethod> methods, HandlerMethod handler,
            PublicEndpointRegistry registry, @Nullable Map<String, Set<PermissionAction>> menus,
            List<String> violations) {
        if (!isUnder(pattern, API)) {
            // Spring의 오류 처리기(/error)처럼 메소드를 정하지 않은 남의 핸들러는 사이트가 고칠 수 없다. 필터가 똑같이 막는다
            if (isSiteHandler(handler) && !readsOnly(methods)) {
                violations.add(pattern + " " + describe(handler) + ": /api 밖의 주소는 GET만 받습니다(다른 메소드는 405로 차단됩니다). "
                        + "조회라면 @GetMapping으로 변경하고, 쓰기라면 관리자는 /api/admin, 회원은 /api/member로 옮기세요. 비회원이 개인정보를 보내는 쓰기는 공개 폼(PublicForm)으로, 그 밖의 쓰기는 "
                        + "/api/public/site/ 아래의 @PublicWrite로 만듭니다");
            }
            return;
        }
        if (isUnder(pattern, ADMIN_API)) {
            checkAdmin(pattern, methods, handler, registry, violations);
            if (menus != null) {
                checkMenu(pattern, handler, menus, violations);
            }
        } else if (isUnder(pattern, PUBLIC_API)) {
            if (!readsOnly(methods)) {
                // @PublicWrite가 붙은 핸들러의 자리와 메소드는 PublicWriteRules가 본다
                if (PublicWriteRules.declarationOf(handler) == null && !isRegistered(pattern, methods, registry)) {
                    violations.add(pattern + " " + describe(handler)
                            + ": /api/public은 GET만 받습니다. 조회라면 메소드를 GET으로 정하세요. "
                            + (isSiteHandler(handler)
                                    ? "비회원이 개인정보를 보내는 쓰기는 공개 폼(PublicForm)으로 만들고, 그 밖의 쓰기는 /api/public/site/ 아래로 이동하고 @PublicWrite를 붙이세요"
                                    : "쓰기 API라면 코어·모듈의 예외 목록(PublicEndpointProvider)에 등록하세요"));
                }
            }
        } else if (!isUnder(pattern, MEMBER_API) && !isUnder(pattern, RequestPaths.INBOUND_API)) {
            // /api/inbound의 처리기는 InboundCallRules가 확인한다
            violations.add(pattern + " " + describe(handler)
                    + ": /api/public, /api/admin, /api/member, /api/inbound 밖의 /api 주소는 404로 차단됩니다");
        }
    }

    private static void checkAdmin(String pattern, Set<RequestMethod> methods, HandlerMethod handler,
            PublicEndpointRegistry registry, List<String> violations) {
        Optional<Declaration> declaration;
        try {
            declaration = resolve(handler);
        } catch (IllegalStateException e) {
            violations.add(pattern + " " + e.getMessage());
            return;
        }
        boolean registered = isRegistered(pattern, methods, registry);
        if (registered && declaration.isPresent()) {
            violations.add(pattern + " " + describe(handler) + ": 로그인 없이 호출하는 예외 목록의 API에는 권한 선언을 붙일 수 없습니다");
        } else if (!registered && declaration.isEmpty()) {
            violations.add(pattern + " " + describe(handler)
                    + ": 관리자 API에는 @RequiresPermission, @SuperAdminOnly, @AuthenticatedOnly 중 하나가 있어야 합니다");
        }
    }

    /** 권한 선언의 메뉴 키와 동작이 등록된 메뉴에 있는지. */
    private static void checkMenu(String pattern, HandlerMethod handler, Map<String, Set<PermissionAction>> menus,
            List<String> violations) {
        Optional<Declaration> declaration;
        try {
            declaration = resolve(handler);
        } catch (IllegalStateException e) {
            // 선언이 둘인 것은 checkAdmin이 이미 적었다
            return;
        }
        if (declaration.isEmpty() || declaration.get()
                .kind() != Kind.PERMISSION) {
            return;
        }
        AdminMenuKeys.problem("@RequiresPermission", String.valueOf(declaration.get()
                .menu()), declaration.get()
                        .action(),
                menus)
                .ifPresent(problem -> violations.add(pattern + " " + describe(handler) + ": " + problem));
    }

    /** 핸들러가 받는 모든 메소드가 같은 패턴으로 예외 목록에 있는지. */
    private static boolean isRegistered(String pattern, Set<RequestMethod> methods, PublicEndpointRegistry registry) {
        if (methods.isEmpty()) {
            return false;
        }
        for (RequestMethod method : methods) {
            HttpMethod httpMethod = method.asHttpMethod();
            boolean found = registry.endpoints()
                    .stream()
                    .anyMatch(endpoint -> endpoint.method()
                            .equals(httpMethod)
                            && endpoint.pattern()
                                    .equals(pattern));
            if (!found) {
                return false;
            }
        }
        return true;
    }

    private static boolean readsOnly(Set<RequestMethod> methods) {
        return !methods.isEmpty() && READ_METHODS.containsAll(methods);
    }

    /** 코어·선택 모듈과 Spring이 아닌 코드의 핸들러인지. */
    private static boolean isSiteHandler(HandlerMethod handler) {
        return !isCoreHandler(handler) && !handler.getBeanType()
                .getName()
                .startsWith("org.springframework.");
    }

    private static boolean isCoreHandler(HandlerMethod handler) {
        return handler.getBeanType()
                .getName()
                .startsWith(PublicEndpointRegistry.ALLOWED_PACKAGE + ".");
    }

    private static boolean isUnder(String pattern, String prefix) {
        return pattern.equals(prefix) || pattern.startsWith(prefix + "/");
    }

    private static List<Declaration> declarationsOn(AnnotatedElement element) {
        List<Declaration> found = new ArrayList<>();
        RequiresPermission permission = AnnotatedElementUtils.findMergedAnnotation(element, RequiresPermission.class);
        if (permission != null) {
            found.add(new Declaration(Kind.PERMISSION, permission.menu(), permission.action(), false));
        }
        if (has(element, SuperAdminOnly.class)) {
            found.add(new Declaration(Kind.SUPER_ADMIN, null, null, false));
        }
        if (has(element, AuthenticatedOnly.class)) {
            found.add(new Declaration(Kind.AUTHENTICATED, null, null, false));
        }
        return found;
    }

    private static boolean has(AnnotatedElement element, Class<? extends Annotation> annotation) {
        return AnnotatedElementUtils.hasAnnotation(element, annotation);
    }

    private static String describe(HandlerMethod handler) {
        return handler.getBeanType()
                .getSimpleName() + "#"
                + handler.getMethod()
                        .getName();
    }

    /**
     * 권한 선언의 종류.
     */
    public enum Kind {

        /** {@link RequiresPermission}. */
        PERMISSION,

        /** {@link SuperAdminOnly}. */
        SUPER_ADMIN,

        /** {@link AuthenticatedOnly}. */
        AUTHENTICATED
    }

    /**
     * 핸들러 하나의 권한 선언.
     *
     * @param kind
     *            종류
     * @param menu
     *            메뉴 키. {@link Kind#PERMISSION}일 때만 있다
     * @param action
     *            동작. {@link Kind#PERMISSION}일 때만 있다
     * @param reauth
     *            재인증이 필요한지 ({@link RequiresReauth})
     */
    public record Declaration(Kind kind, @Nullable String menu, @Nullable PermissionAction action, boolean reauth) {
    }
}
