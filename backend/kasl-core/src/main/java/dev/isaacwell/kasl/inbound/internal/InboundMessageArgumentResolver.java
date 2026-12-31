package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.inbound.InboundMessage;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 처리 메소드의 {@link InboundMessage} 인자에 확인이 끝난 메시지를 넘긴다. 확인을 거치지 않은 요청이면 거부한다.
 */
public final class InboundMessageArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == InboundMessage.class;
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer container,
            NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) {
        HttpServletRequest request = webRequest.getNativeRequest(HttpServletRequest.class);
        InboundAdmission admission = request == null ? null : InboundAdmission.of(request);
        if (admission == null) {
            throw new AccessDeniedException("외부 서버의 요청으로 확인한 호출이 아닙니다");
        }
        return admission.message();
    }
}
