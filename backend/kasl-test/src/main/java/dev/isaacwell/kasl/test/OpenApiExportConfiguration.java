package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.auth.CurrentAdmin;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.inbound.InboundMessage;
import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.html.RenderedHtml;
import dev.isaacwell.kasl.web.PublicPageProvider;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverter;
import io.swagger.v3.core.converter.ModelConverterContext;
import io.swagger.v3.core.util.Json;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.servers.Server;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JavaType;

/**
 * OpenAPI 명세를 뽑는 테스트에 넣는 설정. {@link OpenApiExporter}와 함께 쓴다.
 *
 * <ul>
 * <li>서버 주소를 {@code /}로 고정한다. 그대로 두면 테스트가 뜬 주소(임의 포트)가 명세에 들어가 실행마다 달라진다.
 * <li>{@code @NullMarked} 패키지의 record에서 {@code @Nullable}이 아닌 필드를 {@code required}로 표시한다. springdoc은 JSpecify의 "기본이
 * non-null"을 {@code required}로 옮기지 않아, 그대로 두면 프론트의 타입이 모두 선택 항목이 된다.
 * <li><b>null 표기 규칙</b>({@code docs/recipes/checks.md} "API 타입"): {@code @Nullable} 필드는 타입에 {@code null}을
 * 더한다({@code "type":
 * ["string", "null"]}). 응답은 값이 없어도 항목을 생략하지 않고 {@code null}로 내므로 응답 record에서는 {@code required}이기도 하다(프론트 타입
 * {@code email: string | null}). 요청 본문(이름이 {@code Request}로 끝나는 record)에서는 보내지 않아도 된다({@code email?: string | null}).
 * <li><b>본문 출력본</b>({@code RenderedHtml})은 문자열이고 형식({@code format})이 {@code kasl-rendered-html}이다. 프론트의 타입 생성기가 이 형식을
 * 보고 문자열과 구별되는 타입으로 바꾼다.
 * <li><b>서버가 채워 넣는 인자</b>는 요청의 일부가 아니므로 명세에서 뺀다: {@code @CurrentAdmin}이 붙은 인자(로그인한 관리자)는 통째로 빼고,
 * {@code PageRequestParams}는 쿼리 {@code page}·{@code size} 둘로 풀어 적는다. 그대로 두면 springdoc이 이들을 "쿼리로 받는 객체"나 요청 본문으로 적는다.
 * <li><b>공개 주소</b>: {@code PublicPageProvider}가 맡는 주소 패턴을 확장 항목 {@code x-kasl-public-pages}에 적는다. 프론트의 타입 생성기가 옮겨 적고,
 * 사이트의 기본 테스트가 프론트의 라우트와 비교한다.
 * <li><b>멀티파트 요청</b>({@code multipart/form-data})의 {@code @RequestParam}·{@code @RequestPart} 인자는 쿼리가 아니라 요청 본문의 항목으로
 * 적는다(파일은 {@code binary}). 프론트가 생성된 타입으로 {@code FormData}를 만들 수 있다.
 * <li><b>이름이 겹치는 클래스</b>를 찾는다. 명세의 스키마 이름은 클래스의 단순 이름이라, 패키지가 다른 두 클래스의 이름이 같으면 하나만 남고 다른 API의 타입이 틀린다.
 * {@link OpenApiExporter#fetch}가 두 클래스를 알리고 실패한다.
 * <li><b>외부 서버가 호출하는 주소</b>({@code /api/inbound/})는 제외한다.
 * </ul>
 */
@TestConfiguration(proxyBeanMethods = false)
public class OpenApiExportConfiguration {

    /** 명세에서 본문 출력본을 가리는 문자열 형식. 타입 생성기({@code kasl-gen-api})가 이 형식을 타입 {@code RenderedHtml}로 바꾼다. */
    static final String RENDERED_HTML_FORMAT = "kasl-rendered-html";

    /** 이름이 겹치는 클래스의 목록을 {@link OpenApiExporter}에 전달하는 명세의 확장 항목. 겹치지 않으면 없다. */
    static final String SCHEMA_CONFLICTS = "x-kasl-schema-conflicts";

    /** 명세에서 {@code PublicPageProvider}의 주소를 적는 확장 항목. 타입 생성기({@code kasl-gen-api})가 {@code publicPages}로 옮긴다. */
    static final String PUBLIC_PAGES_EXTENSION = "x-kasl-public-pages";

    private static final String MULTIPART = "multipart/form-data";

    static {
        // springdoc의 전역 설정이라 한 번만 한다.
        SpringDocUtils.getConfig()
                .addAnnotationsToIgnore(CurrentAdmin.class)
                .addRequestWrapperToIgnore(PageRequestParams.class, InboundMessage.class);
    }

    /**
     * 쪽 나눔 인자를 쿼리 둘로 풀고, 멀티파트 요청의 항목을 요청 본문으로 옮긴다.
     */
    @Bean
    GlobalOperationCustomizer kaslRequestShapeCustomizer() {
        return (operation, handlerMethod) -> {
            boolean multipart = consumesMultipart(handlerMethod);
            for (MethodParameter parameter : handlerMethod.getMethodParameters()) {
                if (parameter.getParameterType()
                        .equals(PageRequestParams.class)) {
                    addPageParameters(operation);
                }
            }
            if (multipart) {
                moveFormFieldsToBody(operation, handlerMethod);
            }
            return operation;
        };
    }

    private static boolean consumesMultipart(HandlerMethod handlerMethod) {
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(),
                RequestMapping.class);
        if (mapping == null) {
            return false;
        }
        for (String consumes : mapping.consumes()) {
            if (consumes.startsWith(MULTIPART)) {
                return true;
            }
        }
        return false;
    }

    private static void addPageParameters(Operation operation) {
        IntegerSchema page = new IntegerSchema();
        page.setFormat("int32");
        page.setMinimum(BigDecimal.ONE);
        operation.addParametersItem(new Parameter().in("query")
                .name("page")
                .required(false)
                .schema(page));
        IntegerSchema size = new IntegerSchema();
        size.setFormat("int32");
        size.setMinimum(BigDecimal.ONE);
        size.setMaximum(BigDecimal.valueOf(PageRequestParams.MAX_SIZE));
        operation.addParametersItem(new Parameter().in("query")
                .name("size")
                .required(false)
                .schema(size));
    }

    /** 멀티파트 요청의 본문을 처리 메소드의 인자에서 다시 만든다: 파일은 binary, 그 밖의 항목은 springdoc이 쿼리로 적어 둔 스키마를 옮긴다. */
    @SuppressWarnings("rawtypes")
    private static void moveFormFieldsToBody(Operation operation, HandlerMethod handlerMethod) {
        ObjectSchema body = new ObjectSchema();
        List<Parameter> parameters = operation.getParameters() == null
                ? new ArrayList<>()
                : new ArrayList<>(operation.getParameters());
        for (MethodParameter parameter : handlerMethod.getMethodParameters()) {
            RequestParam requestParam = parameter.getParameterAnnotation(RequestParam.class);
            RequestPart requestPart = parameter.getParameterAnnotation(RequestPart.class);
            String declared;
            boolean declaredRequired;
            if (requestParam != null) {
                declared = requestParam.name();
                declaredRequired = requestParam.required();
            } else if (requestPart != null) {
                declared = requestPart.name();
                declaredRequired = requestPart.required();
            } else {
                continue;
            }
            String parameterName = parameter.getParameter()
                    .getName();
            String name = declared.isEmpty() ? parameterName : declared;
            boolean required = declaredRequired && !parameter.getParameter()
                    .getAnnotatedType()
                    .isAnnotationPresent(Nullable.class);
            Schema schema;
            if (MultipartFile.class.isAssignableFrom(parameter.getParameterType())) {
                schema = new StringSchema().format("binary");
            } else {
                schema = new StringSchema();
                for (Parameter documented : parameters) {
                    if (name.equals(documented.getName()) && documented.getSchema() != null) {
                        schema = documented.getSchema();
                    }
                }
            }
            parameters.removeIf(documented -> name.equals(documented.getName()) && "query".equals(documented.getIn()));
            body.addProperty(name, schema);
            if (required) {
                body.addRequiredItem(name);
            }
        }
        operation.setParameters(parameters.isEmpty() ? null : parameters);
        operation.setRequestBody(new RequestBody().required(true)
                .content(new Content().addMediaType(MULTIPART, new MediaType().schema(body))));
    }

    /**
     * 외부 서버가 호출하는 주소는 명세에서 제외한다: 화면이 호출하지 않으므로 프론트의 타입이 필요하지 않다.
     */
    @Bean
    OpenApiCustomizer kaslInboundPathsCustomizer() {
        return openApi -> {
            if (openApi.getPaths() != null) {
                openApi.getPaths()
                        .keySet()
                        .removeIf(path -> path.startsWith(RequestPaths.INBOUND_API + "/"));
            }
        };
    }

    /**
     * 서버 주소를 고정한다.
     */
    @Bean
    OpenApiCustomizer kaslFixedServerCustomizer() {
        return openApi -> openApi.setServers(List.of(new Server().url("/")));
    }

    /**
     * 공개 주소의 첫 HTML 제공자마다 맡은 패턴과 프론트 라우트가 꼭 있어야 하는지를 적는다. 빈의 순서가 바뀌어도 명세가 바뀌지 않게 패턴으로 정렬한다.
     */
    @Bean
    OpenApiCustomizer kaslPublicPagesCustomizer(ObjectProvider<PublicPageProvider> providers) {
        return openApi -> openApi.addExtension(PUBLIC_PAGES_EXTENSION, providers.stream()
                .map(provider -> new PublicPages(provider.patterns(), provider.routeRequired()))
                .sorted(Comparator.comparing(pages -> String.join(" ", pages.patterns())))
                .map(pages -> Map.of("patterns", pages.patterns(), "routeRequired", pages.routeRequired()))
                .toList());
    }

    private record PublicPages(List<String> patterns, boolean routeRequired) {
    }

    /**
     * 본문 출력본({@code RenderedHtml})을 형식이 {@link #RENDERED_HTML_FORMAT}인 문자열로 적는 변환기.
     */
    @Bean
    ModelConverter kaslRenderedHtmlConverter() {
        return new RenderedHtmlConverter();
    }

    /** 스키마를 부를 때마다 새로 만든다: 하나를 나눠 쓰면 {@code @Nullable} 필드 하나에 더한 {@code null}이 모든 필드에 붙는다. */
    static final class RenderedHtmlConverter implements ModelConverter {

        @Override
        @SuppressWarnings("rawtypes")
        public @Nullable Schema resolve(AnnotatedType type, ModelConverterContext context,
                Iterator<ModelConverter> chain) {
            if (Json.mapper()
                    .constructType(type.getType())
                    .hasRawClass(RenderedHtml.class)) {
                return new StringSchema().format(RENDERED_HTML_FORMAT);
            }
            return chain.hasNext()
                    ? chain.next()
                            .resolve(type, context, chain)
                    : null;
        }
    }

    /**
     * 스키마 이름마다 어느 클래스에서 만들었는지 모으는 변환기.
     */
    @Bean
    ModelConverter kaslSchemaOwnerConverter() {
        return new SchemaOwnerConverter();
    }

    /**
     * 이름이 겹치는 클래스가 있으면 명세에 표시한다. 여기서 예외를 던지면 코어의 오류 응답으로 바뀌어 클래스의 이름이 전달되지 않는다.
     */
    @Bean
    OpenApiCustomizer kaslSchemaConflictCustomizer() {
        return openApi -> {
            List<String> conflicts = SchemaOwnerConverter.takeConflicts();
            if (!conflicts.isEmpty()) {
                openApi.addExtension(SCHEMA_CONFLICTS, conflicts);
            }
        };
    }

    /**
     * 스키마 이름과 클래스의 짝을 기록한다. swagger의 변환기 목록이 JVM에 하나라, 앱 컨텍스트가 여럿이면 다른 컨텍스트의 변환기가 호출된다. 그래서 기록도 하나로 두고 명세를 만들 때마다 비운다.
     */
    static final class SchemaOwnerConverter implements ModelConverter {

        private static final Map<String, Set<String>> OWNERS = new TreeMap<>();

        @Override
        @SuppressWarnings("rawtypes")
        public @Nullable Schema resolve(AnnotatedType type, ModelConverterContext context,
                Iterator<ModelConverter> chain) {
            if (!chain.hasNext()) {
                return null;
            }
            Schema<?> schema = chain.next()
                    .resolve(type, context, chain);
            if (schema != null) {
                String reference = schema.get$ref();
                String name = reference == null
                        ? schema.getName()
                        : reference.substring(reference.lastIndexOf('/') + 1);
                Class<?> raw = Json.mapper()
                        .constructType(type.getType())
                        .getRawClass();
                // Optional<Post>처럼 감싼 타입은 안쪽 클래스의 이름으로 나오므로, 그 클래스의 이름으로 만든 스키마만 센다
                if (name != null && context.getDefinedModels()
                        .containsKey(name) && name.startsWith(raw.getSimpleName())) {
                    record(name, raw.getName());
                }
            }
            return schema;
        }

        private static void record(String name, String className) {
            synchronized (OWNERS) {
                OWNERS.computeIfAbsent(name, key -> new TreeSet<>())
                        .add(className);
            }
        }

        /** 이름이 겹친 것을 한 줄씩 돌려주고 기록을 비운다. */
        static List<String> takeConflicts() {
            synchronized (OWNERS) {
                List<String> conflicts = OWNERS.entrySet()
                        .stream()
                        .filter(owner -> owner.getValue()
                                .size() > 1)
                        .map(owner -> owner.getKey() + ": " + String.join(", ", owner.getValue()))
                        .toList();
                OWNERS.clear();
                return conflicts;
            }
        }
    }

    /**
     * non-null record 필드를 {@code required}로 표시하는 변환기.
     */
    @Bean
    ModelConverter kaslNullMarkedRequiredConverter() {
        return new NullMarkedRequiredConverter();
    }

    static final class NullMarkedRequiredConverter implements ModelConverter {

        private static final String REQUEST_SUFFIX = "Request";

        private static final String NULL_TYPE = "null";

        @Override
        @SuppressWarnings("rawtypes")
        public @Nullable Schema resolve(AnnotatedType type, ModelConverterContext context,
                Iterator<ModelConverter> chain) {
            if (!chain.hasNext()) {
                return null;
            }
            Schema<?> schema = chain.next()
                    .resolve(type, context, chain);
            JavaType javaType = Json.mapper()
                    .constructType(type.getType());
            Class<?> raw = javaType.getRawClass();
            if (schema == null || !raw.isRecord() || !isNullMarked(raw)) {
                return schema;
            }
            Schema<?> target = schema;
            String reference = schema.get$ref();
            if (reference != null) {
                target = context.getDefinedModels()
                        .get(reference.substring(reference.lastIndexOf('/') + 1));
            }
            if (target == null || target.getProperties() == null) {
                return schema;
            }
            // 요청 본문(이름이 Request로 끝나는 record)의 null일 수 있는 항목은 보내지 않아도 된다.
            boolean request = raw.getSimpleName()
                    .endsWith(REQUEST_SUFFIX);
            @SuppressWarnings("unchecked")
            Map<String, Schema> properties = target.getProperties();
            for (RecordComponent component : raw.getRecordComponents()) {
                String name = component.getName();
                Schema<?> property = properties.get(name);
                if (property == null) {
                    continue;
                }
                boolean nullable = component.getAnnotatedType()
                        .isAnnotationPresent(Nullable.class);
                if (nullable) {
                    properties.put(name, withNull(property));
                }
                boolean alreadyRequired = target.getRequired() != null && target.getRequired()
                        .contains(name);
                if (!alreadyRequired && (!nullable || !request)) {
                    target.addRequiredItem(name);
                }
            }
            return schema;
        }

        /** 그 항목의 값으로 null도 올 수 있다고 적는다(OpenAPI 3.1: {@code "type": ["string", "null"]}). */
        @SuppressWarnings({"rawtypes", "unchecked"})
        private static Schema<?> withNull(Schema<?> property) {
            Set<String> types = property.getTypes();
            if (property.get$ref() != null || types == null || types.isEmpty()) {
                // 다른 스키마를 가리키는 항목: 그 스키마이거나 null.
                if (property.getAnyOf() != null && property.getAnyOf()
                        .stream()
                        .anyMatch(NullMarkedRequiredConverter::isNull)) {
                    return property;
                }
                Schema wrapper = new Schema<>();
                wrapper.addAnyOfItem(property);
                Schema nothing = new Schema<>();
                nothing.addType(NULL_TYPE);
                wrapper.addAnyOfItem(nothing);
                return wrapper;
            }
            if (!types.contains(NULL_TYPE)) {
                property.addType(NULL_TYPE);
            }
            return property;
        }

        private static boolean isNull(Schema<?> schema) {
            return schema.getTypes() != null && schema.getTypes()
                    .contains(NULL_TYPE);
        }

        private static boolean isNullMarked(Class<?> type) {
            for (Class<?> current = type; current != null; current = current.getEnclosingClass()) {
                if (current.isAnnotationPresent(NullMarked.class)) {
                    return true;
                }
            }
            Package owner = type.getPackage();
            return owner != null && owner.isAnnotationPresent(NullMarked.class);
        }
    }
}
