package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.RequestPaths;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;

/**
 * {@link InboundCall} 처리기가 지킬 규칙. 어긋난 처리기가 있으면 앱이 시작하지 않는다. 사이트와 선택 모듈에 똑같이 적용한다.
 */
public final class InboundCallRules {

    private static final Pattern CALLER = Pattern.compile("[a-z0-9]{1,30}");

    private static final Pattern PATH = Pattern.compile(RequestPaths.INBOUND_API + "(/[a-z0-9-]+)+");

    private InboundCallRules() {
    }

    /**
     * 규칙을 어긴 처리기를 설명하는 문장들.
     *
     * @param handlers
     *            앱의 처리기 목록
     */
    public static List<String> findViolations(Map<RequestMappingInfo, HandlerMethod> handlers) {
        List<String> violations = new ArrayList<>();
        Map<String, String> callers = new HashMap<>();
        handlers.forEach((mapping, handler) -> {
            InboundCall call = declarationOf(handler);
            String name = describe(handler);
            if (call == null) {
                if (mapping.getPatternValues()
                        .stream()
                        .anyMatch(InboundCallRules::isUnderPrefix)) {
                    violations.add(name + ": " + RequestPaths.INBOUND_API
                            + "/ 아래에는 외부 서버가 호출하는 주소만 둡니다. @InboundCall을 붙이거나 다른 주소로 옮기세요");
                }
                return;
            }
            List<String> problems = new ArrayList<>();
            checkMapping(mapping, problems);
            checkLimits(call, problems);
            checkMethod(handler, problems);
            String sameCaller = callers.putIfAbsent(call.caller(), name);
            if (sameCaller != null) {
                problems.add("caller '" + call.caller() + "'을(를) " + sameCaller
                        + "도 사용합니다. 주소마다 다르게 지정하세요. 한 업체의 통지가 여러 종류면 주소 하나로 받아 본문으로 구분하세요");
            }
            problems.forEach(problem -> violations.add(name + ": " + problem));
        });
        return violations;
    }

    /** 처리기의 선언. 없으면 {@code null}. */
    public static @Nullable InboundCall declarationOf(HandlerMethod handler) {
        return AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), InboundCall.class);
    }

    private static boolean isUnderPrefix(String pattern) {
        return pattern.equals(RequestPaths.INBOUND_API) || pattern.startsWith(RequestPaths.INBOUND_API + "/");
    }

    private static void checkMapping(RequestMappingInfo mapping, List<String> problems) {
        Set<String> patterns = mapping.getPatternValues();
        boolean onlyPost = mapping.getMethodsCondition()
                .getMethods()
                .equals(Set.of(RequestMethod.POST));
        if (patterns.size() != 1 || !onlyPost) {
            problems.add("@InboundCall은 주소가 하나인 @PostMapping에만 붙입니다");
        }
        for (String pattern : patterns) {
            if (!PATH.matcher(pattern)
                    .matches()) {
                problems.add("외부 서버가 호출하는 주소는 " + RequestPaths.INBOUND_API
                        + "/ 아래에 두고 소문자, 숫자, -로만 지정합니다(경로 변수와 패턴은 사용할 수 없습니다): " + pattern);
            }
        }
        if (!mapping.getParamsCondition()
                .isEmpty()
                || !mapping.getHeadersCondition()
                        .isEmpty()
                || !mapping.getConsumesCondition()
                        .isEmpty()
                || !mapping.getProducesCondition()
                        .isEmpty()) {
            problems.add("@PostMapping에 params, headers, consumes, produces를 지정하지 않습니다. 형식은 InboundVerifier에서 확인하세요");
        }
    }

    private static void checkLimits(InboundCall call, List<String> problems) {
        if (!CALLER.matcher(call.caller())
                .matches()) {
            problems.add("caller는 소문자와 숫자로 30자까지 지정합니다: '" + call.caller() + "'");
        }
        checkRange("limit", call.limit(), SecurityBaseline.INBOUND_MAX_LIMIT, problems);
        checkRange("windowMinutes", call.windowMinutes(), SecurityBaseline.INBOUND_MAX_WINDOW_MINUTES, problems);
        checkRange("maxBodyKb", call.maxBodyKb(), SecurityBaseline.INBOUND_MAX_BODY_KB, problems);
    }

    private static void checkRange(String name, int value, int max, List<String> problems) {
        if (value < 1 || value > max) {
            problems.add(name + "은(는) 1부터 " + max + "까지입니다: " + value);
        }
    }

    private static void checkMethod(HandlerMethod handler, List<String> problems) {
        Method method = handler.getMethod();
        int modifiers = method.getModifiers();
        if (Modifier.isPrivate(modifiers) || Modifier.isFinal(modifiers) || Modifier.isStatic(modifiers)) {
            problems.add("처리 메소드에 private, final, static을 붙이지 않습니다(코어가 처리를 감쌀 수 없습니다)");
        }
        MethodParameter[] parameters = handler.getMethodParameters();
        if (parameters.length != 1 || parameters[0].getParameterType() != InboundMessage.class) {
            problems.add("처리 메소드는 InboundMessage 하나만 받습니다(요청 객체, 헤더, 쿠키, 로그인 정보는 받지 않습니다)");
        }
        if (method.getReturnType() != void.class) {
            problems.add("처리 메소드는 값을 돌려주지 않습니다(void). 업체가 정해진 응답을 요구하면 InboundScheme.successBody로 지정하세요");
        }
        if (!has(handler, ResponseBody.class)) {
            problems.add("@RestController 클래스에 두세요");
        }
        if (has(handler, Transactional.class) || has(handler, jakarta.transaction.Transactional.class)) {
            problems.add("@Transactional을 붙이지 않습니다. 코어가 이벤트의 기록과 함께 한 트랜잭션에서 실행합니다");
        }
        if (AnnotatedElementUtils.hasAnnotation(method, PublicWrite.class)) {
            problems.add("@PublicWrite와 함께 붙이지 않습니다");
        }
    }

    private static boolean has(HandlerMethod handler, Class<? extends Annotation> annotation) {
        return AnnotatedElementUtils.hasAnnotation(handler.getMethod(), annotation)
                || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), annotation);
    }

    private static String describe(HandlerMethod handler) {
        return handler.getBeanType()
                .getSimpleName() + "#"
                + handler.getMethod()
                        .getName();
    }
}
