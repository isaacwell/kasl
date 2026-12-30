package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.PublicWriteData;
import dev.isaacwell.kasl.security.internal.PublicWriteEndpoints.Declared;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;
import org.jspecify.annotations.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.core.ReactiveAdapterRegistry;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.context.request.async.WebAsyncTask;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * {@link PublicWrite} 처리기가 지킬 규칙. 어긋난 처리기가 있으면 앱이 시작하지 않는다.
 *
 * <p>
 * 인자와 값의 형식은 금지 목록이 아니라 <b>받을 수 있는 것의 목록</b>으로 본다. 이 검사가 모르는 형식은 받을 수 없는 것이다: 요청 객체·헤더·쿠키로 방문자의 IP나 회원을 알아내 저장하는 길과,
 * 길이나 형식을 정하지 않은 값을 받는 길이 새 형식으로 생기지 않게 한다.
 */
public final class PublicWriteRules {

    private static final java.util.regex.Pattern KIND = java.util.regex.Pattern.compile("[a-z0-9][a-z0-9-]{0,39}");

    /** 개인정보를 받지 않는 처리가 받는 글자의 최대 길이. */
    private static final int CODE_MAX_LENGTH = 64;

    /** 개인정보를 담는 칸의 이름에 흔히 들어가는 말. */
    private static final List<String> PERSONAL_NAMES = List.of("email", "phone", "name", "address", "birth");

    /** 무늬가 자유 글자를 받는지 보는 값. 코드나 선택지의 무늬에는 맞지 않는다. */
    private static final List<String> FREE_TEXT_SAMPLES = List.of("홍길동", "hong@example.com");

    /** 두 종류 모두 받는 값. */
    private static final Set<Class<?>> CODE_TYPES = Set.of(boolean.class, Boolean.class, byte.class, Byte.class,
            short.class, Short.class, int.class, Integer.class, long.class, Long.class, UUID.class, LocalDate.class);

    /** 저장하지 않는 처리만 더 받는 값. */
    private static final Set<Class<?>> VALUE_TYPES = Set.of(float.class, Float.class, double.class, Double.class,
            BigDecimal.class, BigInteger.class, Instant.class, LocalDateTime.class, LocalTime.class,
            OffsetDateTime.class, ZonedDateTime.class, Year.class, YearMonth.class);

    private static final Set<Class<?>> COLLECTIONS = Set.of(List.class, Set.class, Collection.class);

    private static final List<Class<?>> DEFERRED = List.of(Callable.class, Future.class, CompletionStage.class,
            DeferredResult.class, WebAsyncTask.class, StreamingResponseBody.class, ResponseBodyEmitter.class);

    private PublicWriteRules() {
    }

    /**
     * 규칙을 어긴 처리기를 설명하는 문장들.
     *
     * @param handlers
     *            앱의 처리기 목록
     * @param coreHandler
     *            코어와 선택 모듈의 처리기인지
     */
    public static List<String> findViolations(Map<RequestMappingInfo, HandlerMethod> handlers,
            java.util.function.Predicate<HandlerMethod> coreHandler) {
        List<String> violations = new ArrayList<>();
        Map<String, String> kinds = new HashMap<>();
        Map<String, String> patterns = new HashMap<>();
        handlers.forEach((mapping, handler) -> {
            PublicWrite write = declarationOf(handler);
            if (write == null) {
                if (coreHandler.test(handler) && mapping.getPatternValues()
                        .stream()
                        .anyMatch(PublicWriteRules::isUnderPrefix)) {
                    violations.add(describe(handler) + ": 코어와 모듈은 " + PublicWriteEndpoints.PREFIX
                            + "/ 아래에 API를 두지 않습니다(사이트의 자리입니다)");
                }
                return;
            }
            Report report = new Report(describe(handler), violations);
            checkMapping(mapping, report);
            checkLimits(write, report);
            String sameKind = kinds.putIfAbsent(write.kind(), describe(handler));
            if (sameKind != null) {
                report.add("kind '" + write.kind() + "'을(를) " + sameKind + "도 사용합니다. 처리마다 다르게 지정하세요");
            }
            for (String pattern : mapping.getPatternValues()) {
                String samePattern = patterns.putIfAbsent(pattern, describe(handler));
                if (samePattern != null) {
                    report.add("주소 " + pattern + "을(를) " + samePattern + "도 사용합니다. 주소마다 처리기를 하나만 두세요");
                }
            }
            checkParameters(handler, write.data(), report);
            checkMethod(handler.getMethod(), report);
        });
        return violations;
    }

    /** 규칙 검사를 통과한 처리기에서 연 주소를 모은다. */
    static List<Declared> declarations(Map<RequestMappingInfo, HandlerMethod> handlers) {
        List<Declared> declared = new ArrayList<>();
        handlers.forEach((mapping, handler) -> {
            PublicWrite write = declarationOf(handler);
            if (write != null) {
                for (String pattern : mapping.getPatternValues()) {
                    declared.add(new Declared(pattern, write));
                }
            }
        });
        return declared;
    }

    /** 처리기의 선언. 없으면 {@code null}. */
    public static @Nullable PublicWrite declarationOf(HandlerMethod handler) {
        return AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), PublicWrite.class);
    }

    /** 처리기가 끝난 뒤에 실행되는 코드가 든 결과인지. */
    static boolean isDeferred(@Nullable Object result) {
        return result != null && isDeferredType(result.getClass());
    }

    private static boolean isDeferredType(Class<?> type) {
        return DEFERRED.stream()
                .anyMatch(deferred -> deferred.isAssignableFrom(type))
                || ReactiveAdapterRegistry.getSharedInstance()
                        .getAdapter(type) != null;
    }

    private static boolean isUnderPrefix(String pattern) {
        return pattern.equals(PublicWriteEndpoints.PREFIX) || pattern.startsWith(PublicWriteEndpoints.PREFIX + "/");
    }

    private static void checkMapping(RequestMappingInfo mapping, Report report) {
        Set<String> patterns = mapping.getPatternValues();
        boolean onlyPost = mapping.getMethodsCondition()
                .getMethods()
                .equals(Set.of(RequestMethod.POST));
        if (patterns.size() != 1 || !onlyPost) {
            report.add("@PublicWrite는 주소가 하나인 @PostMapping에만 붙입니다");
        }
        for (String pattern : patterns) {
            if (!pattern.startsWith(PublicWriteEndpoints.PREFIX + "/")) {
                report.add("비회원 쓰기 API의 주소는 " + PublicWriteEndpoints.PREFIX + "/로 시작해야 합니다: " + pattern);
            }
            if (pattern.contains("**") || pattern.contains("{*")) {
                report.add("아래의 모든 주소를 여는 패턴(**, {*이름})은 사용할 수 없습니다: " + pattern);
            }
        }
    }

    private static void checkLimits(PublicWrite write, Report report) {
        if (!KIND.matcher(write.kind())
                .matches()) {
            report.add("kind는 소문자, 숫자, -로 40자까지 지정합니다: '" + write.kind() + "'");
        }
        int minutes = write.windowMinutes();
        if (minutes < 1 || minutes > SecurityBaseline.PUBLIC_WRITE_MAX_WINDOW_MINUTES) {
            report.add("windowMinutes는 1부터 " + SecurityBaseline.PUBLIC_WRITE_MAX_WINDOW_MINUTES + "까지입니다: " + minutes);
        } else if (write.limit() < 1
                || write.limit() > (long) minutes * SecurityBaseline.PUBLIC_WRITE_MAX_PER_MINUTE) {
            report.add("limit는 1 이상이고 분당 " + SecurityBaseline.PUBLIC_WRITE_MAX_PER_MINUTE + "회를 넘을 수 없습니다: "
                    + minutes + "분에 " + write.limit() + "회");
        }
        if (write.dailyLimit() < write.limit() || write.dailyLimit() > SecurityBaseline.PUBLIC_WRITE_MAX_DAILY) {
            report.add("dailyLimit는 limit 이상 " + SecurityBaseline.PUBLIC_WRITE_MAX_DAILY + " 이하입니다: "
                    + write.dailyLimit());
        }
        if (write.maxBodyKb() < 1 || write.maxBodyKb() > SecurityBaseline.PUBLIC_WRITE_MAX_BODY_KB) {
            report.add("maxBodyKb는 1부터 " + SecurityBaseline.PUBLIC_WRITE_MAX_BODY_KB + "까지입니다: " + write.maxBodyKb());
        }
    }

    /** 감쌀 수 있는 메소드이고, 끝난 결과를 돌려주는지. */
    private static void checkMethod(Method method, Report report) {
        int modifiers = method.getModifiers();
        if (Modifier.isPrivate(modifiers) || Modifier.isFinal(modifiers) || Modifier.isStatic(modifiers)) {
            report.add("처리기 메소드에 private, final, static을 붙이지 않습니다(코어가 처리를 감쌀 수 없습니다)");
        }
        ResolvableType returned = ResolvableType.forMethodReturnType(method);
        ResolvableType body = HttpEntity.class.isAssignableFrom(returned.toClass())
                ? returned.as(HttpEntity.class)
                        .getGeneric()
                : returned;
        if (isDeferredType(returned.toClass()) || isDeferredType(body.toClass())) {
            report.add("처리를 마친 결과를 돌려주세요. 나중에 실행되는 결과(" + body.toClass()
                    .getSimpleName() + ")는 사용할 수 없습니다");
        }
    }

    private static void checkParameters(HandlerMethod handler, PublicWriteData data, Report report) {
        int bodies = 0;
        for (MethodParameter parameter : handler.getMethodParameters()) {
            AnnotatedType type = parameter.getExecutable()
                    .getAnnotatedParameterTypes()[parameter.getParameterIndex()];
            String name = parameterName(parameter);
            if (parameter.hasParameterAnnotation(RequestBody.class)) {
                bodies++;
                checkBody(name, parameter, type, data, report);
            } else if (parameter.hasParameterAnnotation(PathVariable.class)
                    || parameter.hasParameterAnnotation(RequestParam.class)) {
                // 주소는 접속 기록에 남는다: 저장하지 않는 처리도 자유로운 글을 주소로 받지 않는다
                checkCode(name, type, report);
                checkName(name, report);
            } else if (parameter.getParameterType() != Locale.class) {
                report.add("인자 " + name + "(" + parameter.getParameterType()
                        .getSimpleName() + ")은(는) 받을 수 없습니다. @RequestBody, @PathVariable, @RequestParam, Locale만 받습니다"
                        + "(요청 객체, 방문자 IP, 로그인한 회원, 세션, 첨부 파일은 받지 않습니다)");
            }
        }
        if (bodies != 1) {
            report.add("@Valid @RequestBody 인자가 하나 있어야 합니다");
        }
    }

    private static void checkBody(String name, MethodParameter parameter, AnnotatedType type, PublicWriteData data,
            Report report) {
        if (!parameter.hasParameterAnnotation(Valid.class)) {
            report.add("본문 " + name + "에 @Valid를 붙이세요. 없으면 길이와 형식을 검사하지 않습니다");
        }
        if (!(type.getType() instanceof Class<?> record) || !record.isRecord()) {
            report.add("본문 " + name + "의 형식은 타입 매개변수가 없는 record여야 합니다: " + type.getType()
                    .getTypeName());
            return;
        }
        checkRecord("", record, data, report, new HashSet<>());
    }

    private static void checkRecord(String path, Class<?> record, PublicWriteData data, Report report,
            Set<Class<?>> visiting) {
        if (!visiting.add(record)) {
            // 자기를 다시 담는 record: 칸은 이미 보고 있다
            return;
        }
        for (RecordComponent component : record.getRecordComponents()) {
            String name = path + component.getName();
            AnnotatedType type = component.getAnnotatedType();
            if (data != PublicWriteData.NOT_STORED) {
                checkName(component.getName(), report);
                if (type.getType() instanceof Class<?> nested && nested.isRecord()) {
                    checkNested(name, type, false, nested, data, report, visiting);
                } else {
                    checkCode(name, type, report);
                }
            } else {
                checkValue(name, type, false, report, visiting);
            }
        }
        visiting.remove(record);
    }

    private static void checkNested(String name, AnnotatedType type, boolean cascaded, Class<?> record,
            PublicWriteData data, Report report, Set<Class<?>> visiting) {
        if (!cascaded && !type.isAnnotationPresent(Valid.class)) {
            report.add("필드 " + name + "에 @Valid를 붙이세요. 없으면 그 안에 있는 필드의 길이와 형식을 검사하지 않습니다");
        }
        checkRecord(name + ".", record, data, report, visiting);
    }

    /** 저장하지 않는 처리가 받는 값. 자유로운 글은 길이만 정하면 된다. */
    private static void checkValue(String name, AnnotatedType type, boolean cascaded, Report report,
            Set<Class<?>> visiting) {
        Type raw = type.getType();
        if (raw instanceof ParameterizedType parameterized
                && type instanceof AnnotatedParameterizedType annotated
                && parameterized.getRawType() instanceof Class<?> container
                && (COLLECTIONS.contains(container) || container == Map.class)) {
            boolean cascadedElements = type.isAnnotationPresent(Valid.class);
            for (AnnotatedType element : annotated.getAnnotatedActualTypeArguments()) {
                checkValue(name + "[]", element, cascadedElements, report, visiting);
            }
            return;
        }
        if (raw == String.class) {
            if (maxLength(type) == Integer.MAX_VALUE) {
                report.add("글자 " + name + "에 @Size(max = …)를 붙이세요(목록과 맵은 List<@Size(max = …) String>처럼 원소마다)");
            }
            return;
        }
        if (raw instanceof Class<?> plain) {
            if (plain.isRecord()) {
                checkNested(name, type, cascaded, plain, PublicWriteData.NOT_STORED, report, visiting);
                return;
            }
            if (plain.isEnum() || CODE_TYPES.contains(plain) || VALUE_TYPES.contains(plain)) {
                return;
            }
        }
        report.add("필드 " + name + "의 형식은 받을 수 없습니다: " + raw.getTypeName()
                + ". 글자, 수, 불리언, 날짜와 시각, UUID, enum, record와 이것들의 List·Set·Map만 받습니다");
    }

    /** 개인정보가 들어갈 수 없는 값: 정해진 선택지이거나 무늬가 있는 짧은 글자. */
    private static void checkCode(String name, AnnotatedType type, Report report) {
        if (type.getType() == String.class) {
            List<Pattern> patterns = defaults(type, Pattern.class, Pattern::groups);
            boolean email = type.isAnnotationPresent(Email.class);
            if (email || patterns.isEmpty() || maxLength(type) > CODE_MAX_LENGTH) {
                report.add("글자 " + name + "은(는) @Pattern과 @Size(max = " + CODE_MAX_LENGTH
                        + " 이하)가 함께 있어야 하고 이메일은 받을 수 없습니다. 자유로운 글이나 개인정보를 받으려면 공개 폼(PublicForm)을 사용하세요");
            } else if (FREE_TEXT_SAMPLES.stream()
                    .anyMatch(sample -> patterns.stream()
                            .allMatch(pattern -> matches(pattern, sample)))) {
                report.add("글자 " + name + "의 @Pattern이 이름이나 이메일도 받습니다. 받을 코드의 형식만 지정하세요");
            }
            return;
        }
        if (type.getType() instanceof Class<?> plain && (plain.isEnum() || CODE_TYPES.contains(plain))) {
            return;
        }
        report.add("값 " + name + "의 형식은 받을 수 없습니다: " + type.getType()
                .getTypeName() + ". enum, 정수, 불리언, UUID, LocalDate, 무늬와 길이를 정한 글자만 받습니다");
    }

    private static boolean matches(Pattern pattern, String sample) {
        int flags = Arrays.stream(pattern.flags())
                .mapToInt(Pattern.Flag::getValue)
                .reduce(0, (left, right) -> left | right);
        return java.util.regex.Pattern.compile(pattern.regexp(), flags)
                .matcher(sample)
                .matches();
    }

    private static void checkName(String name, Report report) {
        String lower = name.toLowerCase(Locale.ROOT);
        // "hotel"처럼 다른 말의 일부인 tel은 보지 않는다
        boolean phone = lower.startsWith("tel") || name.contains("Tel");
        if (phone || PERSONAL_NAMES.stream()
                .anyMatch(lower::contains)) {
            report.add("필드 " + name + "은(는) 개인정보를 받는 이름입니다. 개인정보는 공개 폼(PublicForm)으로 받고, 아니면 이름을 변경하세요");
        }
    }

    private static int maxLength(AnnotatedType type) {
        return defaults(type, Size.class, Size::groups).stream()
                .mapToInt(Size::max)
                .min()
                .orElse(Integer.MAX_VALUE);
    }

    /** 기본 검증에 걸리는 제약만. 그룹을 정한 제약은 {@code @Valid}만으로는 검사하지 않는다. */
    private static <A extends Annotation> List<A> defaults(AnnotatedType type, Class<A> annotation,
            java.util.function.Function<A, Class<?>[]> groups) {
        return Arrays.stream(type.getAnnotationsByType(annotation))
                .filter(found -> groups.apply(found).length == 0)
                .toList();
    }

    private static String parameterName(MethodParameter parameter) {
        return parameter.getExecutable()
                .getParameters()[parameter.getParameterIndex()].getName();
    }

    private static String describe(HandlerMethod handler) {
        return handler.getBeanType()
                .getSimpleName() + "#"
                + handler.getMethod()
                        .getName();
    }

    private record Report(String handler, List<String> violations) {

        void add(String problem) {
            violations.add(handler + ": " + problem);
        }
    }
}
