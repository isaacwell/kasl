package dev.isaacwell.kasl.core.internal;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * 컨트롤러 메소드의 {@link PageRequestParams} 인자를 쿼리 {@code page}, {@code size}로 채운다. 값이 없으면 첫 쪽과 기본 크기, 숫자가 아니면 400이다.
 */
public class PageRequestParamsArgumentResolver implements HandlerMethodArgumentResolver {

    /** 쪽 번호의 쿼리 이름. */
    public static final String PAGE_PARAMETER = "page";

    /** 쪽 크기의 쿼리 이름. */
    public static final String SIZE_PARAMETER = "size";

    /** 숫자가 아닌 값의 메시지 키. */
    public static final String TYPE_MISMATCH_KEY = "kasl.validation.type-mismatch";

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return PageRequestParams.class.equals(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(MethodParameter parameter, @Nullable ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, @Nullable WebDataBinderFactory binderFactory) {
        return new PageRequestParams(parse(webRequest, PAGE_PARAMETER, 1),
                parse(webRequest, SIZE_PARAMETER, PageRequestParams.DEFAULT_SIZE));
    }

    private static int parse(NativeWebRequest request, String name, int defaultValue) {
        String value = request.getParameter(name);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException e) {
            // 범위를 넘는 큰 숫자도 여기로 온다. 예외에 값을 넣지 않는다.
            throw InvalidInputException.of(name, TYPE_MISMATCH_KEY);
        }
    }
}
