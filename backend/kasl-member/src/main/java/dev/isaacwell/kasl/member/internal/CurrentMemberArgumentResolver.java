package dev.isaacwell.kasl.member.internal;

import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TermsAgreementRequiredException;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 컨트롤러의 {@code @CurrentMember MemberPrincipal} 인자를 채운다. {@code /api/member/**}에서 로그인한 회원이 없으면 401이고, 그 밖의 주소에서는
 * {@code null}을 준다(공개 API가 로그인 여부에 따라 달리 답할 때).
 *
 * <p>
 * 바뀐 이용약관에 아직 동의하지 않은 회원은 {@link CurrentMember#whileTermsUnagreed()}가 참인 인자에만 준다. 그 밖에는 {@code /api/member/**}에서 403
 * {@code terms-agreement-required}이고 다른 주소에서는 로그인하지 않은 것과 같다.
 */
public final class CurrentMemberArgumentResolver implements HandlerMethodArgumentResolver {

    private static final String MEMBER_API = "/api/member/";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentMember.class)
                && MemberPrincipal.class.equals(parameter.getParameterType());
    }

    @Override
    public @Nullable Object resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        if (request == null) {
            return null;
        }
        MemberPrincipal principal = MemberSessions.current(request);
        if (principal != null) {
            return principal;
        }
        MemberPrincipal unagreed = MemberSessions.unagreed(request);
        if (unagreed != null && openWhileUnagreed(parameter)) {
            return unagreed;
        }
        if (RequestPaths.of(request)
                .startsWith(MEMBER_API)) {
            if (unagreed != null) {
                throw new TermsAgreementRequiredException();
            }
            throw new AuthenticationCredentialsNotFoundException("로그인한 회원이 없습니다");
        }
        return null;
    }

    /** 바뀐 이용약관에 아직 동의하지 않은 회원에게도 여는 인자인지. */
    static boolean openWhileUnagreed(MethodParameter parameter) {
        CurrentMember annotation = parameter.getParameterAnnotation(CurrentMember.class);
        return annotation != null && annotation.whileTermsUnagreed();
    }
}
