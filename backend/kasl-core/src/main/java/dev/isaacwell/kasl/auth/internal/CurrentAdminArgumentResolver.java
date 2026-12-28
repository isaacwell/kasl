package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.auth.AdminPrincipal;
import dev.isaacwell.kasl.auth.CurrentAdmin;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 컨트롤러의 {@code @CurrentAdmin AdminPrincipal} 인자를 채운다. 로그인한 관리자가 없으면 401이다.
 */
public final class CurrentAdminArgumentResolver implements HandlerMethodArgumentResolver {

    private final CurrentAdmins currentAdmins;

    /**
     * @param currentAdmins
     *            로그인한 관리자를 푸는 곳
     */
    public CurrentAdminArgumentResolver(CurrentAdmins currentAdmins) {
        this.currentAdmins = currentAdmins;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentAdmin.class)
                && AdminPrincipal.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        return currentAdmins.resolve(SecurityContextHolder.getContext()
                .getAuthentication(), request)
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException("로그인한 관리자가 없습니다"));
    }
}
