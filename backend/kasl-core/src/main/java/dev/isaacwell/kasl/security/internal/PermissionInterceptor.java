package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.security.AdminApiDeclarations.Declaration;
import dev.isaacwell.kasl.security.AdminApiDeclarations;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import dev.isaacwell.kasl.security.PermissionAction;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 관리자 API의 권한 선언을 검사한다.
 *
 * <p>
 * 핸들러에 붙은 선언({@code @RequiresPermission}, {@code @SuperAdminOnly}, {@code @AuthenticatedOnly},
 * {@code @RequiresReauth})을 읽어 {@link AdminPermissionEvaluator}에 묻고, 거부되면 403으로 답한다. 판정 자체는 인증 영역이 한다. 선언이 없는 핸들러는 예외
 * 목록의 API뿐이고(시작할 때 검사한다), 그대로 통과시킨다.
 */
public final class PermissionInterceptor implements HandlerInterceptor {

    private final AdminPermissionEvaluator evaluator;

    private final AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();

    /**
     * @param evaluator
     *            권한 판정
     */
    public PermissionInterceptor(AdminPermissionEvaluator evaluator) {
        this.evaluator = evaluator;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        Optional<Declaration> resolved = AdminApiDeclarations.resolve(handlerMethod);
        if (resolved.isEmpty()) {
            return true;
        }
        Declaration declaration = resolved.get();
        Authentication authentication = SecurityContextHolder.getContext()
                .getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || trustResolver.isAnonymous(authentication)) {
            throw new AuthenticationCredentialsNotFoundException("권한 선언이 있는 API를 로그인 없이 호출했습니다");
        }
        if (!isGranted(declaration, authentication)) {
            throw new ForbiddenException();
        }
        if (declaration.reauth() && !evaluator.isRecentlyReauthenticated(authentication, request)) {
            throw new ReauthRequiredException();
        }
        return true;
    }

    private boolean isGranted(Declaration declaration, Authentication authentication) {
        return switch (declaration.kind()) {
            case PERMISSION -> {
                String menu = declaration.menu();
                PermissionAction action = declaration.action();
                yield menu != null && action != null && evaluator.hasPermission(authentication, menu, action);
            }
            case SUPER_ADMIN -> evaluator.isSuperAdmin(authentication);
            case AUTHENTICATED -> evaluator.isAdmin(authentication);
        };
    }
}
