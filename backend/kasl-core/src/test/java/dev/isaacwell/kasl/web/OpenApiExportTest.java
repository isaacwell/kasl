package dev.isaacwell.kasl.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.sales.SellingSite;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.OpenApiExportConfiguration;
import dev.isaacwell.kasl.test.OpenApiExporter;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Import;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코어 API의 OpenAPI 명세를 {@code build/openapi/kasl-core.json}으로 내보낸다. 프론트의 타입 생성이 이 파일을 입력으로 쓴다.
 *
 * <p>
 * 테스트용 앱의 API({@code dev.isaacwell.kasl.testapp})는 명세에서 뺀다. 출력 위치는 Gradle이 {@code kasl.openapi.output}으로 준다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {"springdoc.api-docs.enabled=true",
        "springdoc.default-produces-media-type=application/json",
        "springdoc.default-consumes-media-type=application/json",
        "springdoc.packages-to-exclude=dev.isaacwell.kasl.testapp,org.example",
        // 파는 사이트에만 있는 API도 명세에 넣는다
        SellingSite.KINDS, SellingSite.BUYERS, SellingSite.RECURRING, SellingSite.HOSTING})
@Import(OpenApiExportConfiguration.class)
class OpenApiExportTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    /** 코어의 API 처리 메소드(테스트용 앱과 springdoc의 것은 뺀다). */
    private List<HandlerMethod> coreHandlers() {
        return handlerMapping.getHandlerMethods()
                .values()
                .stream()
                .filter(handler -> handler.getBeanType()
                        .getPackageName()
                        .startsWith("dev.isaacwell.kasl.")
                        && !handler.getBeanType()
                                .getPackageName()
                                .startsWith("dev.isaacwell.kasl.testapp"))
                .toList();
    }

    /** 코어 API의 요청 본문과 응답에 쓰이는 코어의 record와 enum을 따라 들어가며 모은다. */
    private Set<Class<?>> collectApiTypes() {
        Set<Class<?>> found = new LinkedHashSet<>();
        for (HandlerMethod handler : coreHandlers()) {
            collect(handler.getMethod()
                    .getGenericReturnType(), found);
            for (MethodParameter parameter : handler.getMethodParameters()) {
                if (parameter.hasParameterAnnotation(RequestBody.class)) {
                    collect(parameter.getGenericParameterType(), found);
                }
            }
        }
        return found;
    }

    private static void collect(Type type, Set<Class<?>> found) {
        if (type instanceof ParameterizedType parameterized) {
            collect(parameterized.getRawType(), found);
            for (Type argument : parameterized.getActualTypeArguments()) {
                collect(argument, found);
            }
            return;
        }
        if (!(type instanceof Class<?> raw) || !raw.getPackageName()
                .startsWith("dev.isaacwell.kasl.") || !found.add(raw)) {
            return;
        }
        if (raw.isRecord()) {
            for (RecordComponent component : raw.getRecordComponents()) {
                collect(component.getGenericType(), found);
            }
        }
    }

    private static Path createOutputPath() {
        return Path.of(System.getProperty("kasl.openapi.output", "build/openapi/kasl-core.json"));
    }

    @Nested
    @DisplayName("fetch 테스트")
    class FetchTest {

        @Test
        @DisplayName("코어 API의 명세를 파일로 내보낸다")
        void fetch_coreApis_writesOpenApiFile() throws Exception {
            // Given
            Path output = createOutputPath();

            // When
            OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), output);

            // Then
            assertThat(Files.readString(output)).contains("\"/api/admin/accounts\"", "\"/api/admin/auth/me\"",
                    "\"/api/admin/roles/menus\"", "\"/api/admin/auth/recovery/request\"");
        }

        @Test
        @DisplayName("두 번 뽑은 명세는 바이트까지 같다")
        void fetch_twice_isByteIdentical() {
            // Given
            String first = OpenApiExporter.fetch(mockMvc);

            // When
            String second = OpenApiExporter.fetch(mockMvc);

            // Then
            assertThat(second).isEqualTo(first);
        }

        @Test
        @DisplayName("서버 주소는 실행마다 달라지지 않게 고정돼 있다")
        void fetch_servers_areFixed() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode servers = JSON.readTree(openApi)
                    .get("servers");

            // Then
            assertThat(servers.toString()).isEqualTo("[{\"url\":\"/\"}]");
        }

        @Test
        @DisplayName("응답 record의 필드는 @Nullable이어도 required다(값이 없으면 null로 내고 생략하지 않는다)")
        void fetch_responseRecordFields_areAllRequired() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode required = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas")
                    .get("AdminAccount")
                    .get("required");

            // Then
            assertThat(required.toString()).contains("\"username\"", "\"version\"", "\"email\"", "\"lockedUntil\"");
        }

        @Test
        @DisplayName("@Nullable 필드의 타입에는 null이 더해지고, 그렇지 않은 필드에는 없다")
        void fetch_nullableFields_haveNullType() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode properties = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas")
                    .get("AdminAccount")
                    .get("properties");

            // Then
            assertThat(List.of(properties.get("email")
                    .get("type")
                    .toString(),
                    properties.get("lockedUntil")
                            .get("type")
                            .toString(),
                    properties.get("username")
                            .get("type")
                            .toString()))
                    .containsExactly("[\"null\",\"string\"]", "[\"null\",\"string\"]", "\"string\"");
        }

        @Test
        @DisplayName("본문 출력본은 형식이 kasl-rendered-html인 문자열이고, 저장본은 형식이 없는 문자열이다")
        void fetch_renderedHtml_isStringWithFormat() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode schemas = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas");

            // Then
            assertThat(List.of(schemas.at("/PolicyDocumentDetail/properties/renderedHtml/format")
                    .asString(""),
                    schemas.at("/PolicyDocumentDetail/properties/renderedHtml/type")
                            .toString(),
                    schemas.at("/PolicySection/properties/regeneratedHtml/format")
                            .asString(""),
                    schemas.at("/PolicySection/properties/regeneratedHtml/type")
                            .toString(),
                    schemas.at("/PolicyDocumentDetail/properties/bodyHtml")
                            .toString()))
                    .containsExactly("kasl-rendered-html", "\"string\"", "kasl-rendered-html",
                            "[\"null\",\"string\"]", "{\"type\":\"string\"}");
        }

        @Test
        @DisplayName("요청 본문 record의 @Nullable 필드는 보내지 않아도 된다(required가 아니다)")
        void fetch_requestRecordNullableFields_areOptional() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode schema = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas")
                    .get("RoleRequest");

            // Then
            assertThat(List.of(schema.get("required")
                    .toString()
                    .contains("\"description\""),
                    schema.get("properties")
                            .get("description")
                            .get("type")
                            .toString()
                            .contains("null")))
                    .containsExactly(false, true);
        }

        @Test
        @DisplayName("실제 응답은 값이 없는 항목을 생략하지 않고 null로 낸다")
        void response_nullField_isWrittenAsNull() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(List.of(me.has("pendingEmail"), me.get("pendingEmail")
                    .isNull())).containsExactly(true, true);
        }

        @Test
        @DisplayName("현재 사용자의 역할과 역할 관리의 역할은 명세에서 다른 스키마다")
        void fetch_meRoleAndRoleView_areDifferentSchemas() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode schemas = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas");

            // Then
            assertThat(List.of(schemas.get("Me")
                    .get("properties")
                    .get("role")
                    .get("$ref")
                    .asString(),
                    String.valueOf(schemas.get("RoleView")
                            .get("properties")
                            .has("permissions"))))
                    .containsExactly("#/components/schemas/MeRole", "true");
        }

        @Test
        @DisplayName("API가 주고받는 타입 가운데 단순 이름이 같은 다른 클래스가 없다(명세에서 하나로 합쳐진다)")
        void apiTypes_simpleNames_areUnique() {
            // Given
            Map<String, Set<Class<?>>> bySimpleName = new TreeMap<>();
            for (Class<?> type : collectApiTypes()) {
                bySimpleName.computeIfAbsent(type.getSimpleName(), name -> new LinkedHashSet<>())
                        .add(type);
            }

            // When
            List<String> clashes = bySimpleName.entrySet()
                    .stream()
                    .filter(entry -> entry.getValue()
                            .size() > 1)
                    .map(entry -> entry.getKey() + " " + entry.getValue())
                    .toList();

            // Then
            assertThat(clashes).isEmpty();
        }

        @Test
        @DisplayName("요청 본문 타입의 이름은 Request로 끝난다(명세의 null 표기 규칙이 이 이름을 본다)")
        void requestBodies_names_endWithRequest() {
            // Given
            Set<String> names = new TreeSet<>();
            for (HandlerMethod handler : coreHandlers()) {
                for (MethodParameter parameter : handler.getMethodParameters()) {
                    if (parameter.hasParameterAnnotation(RequestBody.class) && parameter.getParameterType()
                            .isRecord()) {
                        names.add(parameter.getParameterType()
                                .getSimpleName());
                    }
                }
            }

            // When
            List<String> misnamed = names.stream()
                    .filter(name -> !name.endsWith("Request"))
                    .toList();

            // Then
            assertThat(misnamed).isEmpty();
        }

        @Test
        @DisplayName("이미지 올리기와 이미지 슬롯 API가 명세에 들어 있다")
        void fetch_imageApis_areIncluded() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode paths = JSON.readTree(openApi)
                    .get("paths");

            // Then
            assertThat(List.of(paths.has("/api/admin/files/images"), paths.has("/api/admin/image-slots")))
                    .containsExactly(true, true);
        }

        @Test
        @DisplayName("서버가 채워 넣는 인자(로그인한 관리자, 쪽 나눔 객체)는 명세의 스키마에 없다")
        void fetch_injectedArguments_areNotSchemas() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode schemas = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas");

            // Then
            assertThat(List.of(schemas.has("AdminPrincipal"), schemas.has("PageRequestParams"), schemas.has("Me")))
                    .containsExactly(false, false, true);
        }

        @Test
        @DisplayName("어느 API도 객체를 쿼리나 경로 인자로 받지 않는다(주입 인자가 새지 않았다)")
        void fetch_parameters_areNeverObjects() {
            // Given
            JsonNode paths = JSON.readTree(OpenApiExporter.fetch(mockMvc))
                    .get("paths");

            // When
            List<String> leaked = new ArrayList<>();
            for (Map.Entry<String, JsonNode> path : paths.properties()) {
                for (Map.Entry<String, JsonNode> operation : path.getValue()
                        .properties()) {
                    for (JsonNode parameter : operation.getValue()
                            .path("parameters")) {
                        JsonNode schema = parameter.path("schema");
                        if (schema.has("$ref") || "object".equals(schema.path("type")
                                .asString(""))) {
                            leaked.add(operation.getKey() + " " + path.getKey() + " " + parameter.path("name")
                                    .asString(""));
                        }
                    }
                }
            }

            // Then
            assertThat(leaked).isEmpty();
        }

        @Test
        @DisplayName("멀티파트 API는 항목을 쿼리가 아니라 요청 본문에 적고, 본문이 다른 스키마를 가리키지 않는다")
        void fetch_multipartOperations_describeFieldsInBody() {
            // Given
            JsonNode paths = JSON.readTree(OpenApiExporter.fetch(mockMvc))
                    .get("paths");

            // When
            List<String> problems = new ArrayList<>();
            int multipartOperations = 0;
            for (Map.Entry<String, JsonNode> path : paths.properties()) {
                for (Map.Entry<String, JsonNode> operation : path.getValue()
                        .properties()) {
                    JsonNode schema = operation.getValue()
                            .path("requestBody")
                            .path("content")
                            .path("multipart/form-data")
                            .path("schema");
                    if (schema.isMissingNode()) {
                        continue;
                    }
                    multipartOperations++;
                    String name = operation.getKey() + " " + path.getKey();
                    if (schema.has("$ref") || !schema.path("properties")
                            .toString()
                            .contains("\"format\":\"binary\"")) {
                        problems.add(name + ": 본문에 파일 항목이 없습니다");
                    }
                    for (JsonNode parameter : operation.getValue()
                            .path("parameters")) {
                        if ("query".equals(parameter.path("in")
                                .asString(""))) {
                            problems.add(name + ": 쿼리 인자 " + parameter.path("name")
                                    .asString(""));
                        }
                    }
                }
            }

            // Then
            assertThat(List.of(String.valueOf(multipartOperations >= 2), problems.toString()))
                    .containsExactly("true", "[]");
        }

        @Test
        @DisplayName("이미지 올리기의 요청 본문은 file(파일), slot, defaultAlt이고 앞의 둘이 필수다")
        void fetch_imageUpload_hasMultipartFields() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode schema = JSON.readTree(openApi)
                    .get("paths")
                    .get("/api/admin/files/images")
                    .get("post")
                    .get("requestBody")
                    .get("content")
                    .get("multipart/form-data")
                    .get("schema");

            // Then
            assertThat(List.of(schema.get("properties")
                    .get("file")
                    .get("format")
                    .asString(),
                    schema.get("properties")
                            .get("slot")
                            .get("type")
                            .asString(),
                    String.valueOf(schema.get("properties")
                            .has("defaultAlt")),
                    schema.get("required")
                            .toString()))
                    .containsExactly("binary", "string", "true", "[\"file\",\"slot\"]");
        }

        @Test
        @DisplayName("쪽 나눔을 받는 API는 쿼리 page와 size를 정수로 적는다")
        void fetch_pagedOperation_hasPageAndSizeQueries() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            List<String> parameters = new ArrayList<>();
            for (JsonNode parameter : JSON.readTree(openApi)
                    .get("paths")
                    .get("/api/admin/trash")
                    .get("get")
                    .get("parameters")) {
                parameters.add(parameter.get("name")
                        .asString() + ":"
                        + parameter.get("in")
                                .asString()
                        + ":" + parameter.get("schema")
                                .get("type")
                                .asString(""));
            }

            // Then
            assertThat(parameters).contains("page:query:integer", "size:query:integer");
        }

        @Test
        @DisplayName("로그인 기록의 실패 사유는 값 목록(enum)으로 드러난다")
        void fetch_loginRecordReason_isEnum() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode reason = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas")
                    .get("LoginRecord")
                    .get("properties")
                    .get("reason");

            // Then
            assertThat(reason.toString()).contains("\"enum\"", "\"LOCKED\"", "\"SIGNATURE\"", "\"USER_VERIFICATION\"",
                    "\"PASSKEY_SUSPENDED\"", "\"OTHER\"");
        }

        @Test
        @DisplayName("복구로 패스키를 등록한 응답에는 새 복구 코드 목록이 있다")
        void fetch_recoveryRegister_hasRecoveryCodes() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            JsonNode property = JSON.readTree(openApi)
                    .get("components")
                    .get("schemas")
                    .get("RecoveryRegisterResponse")
                    .get("properties")
                    .get("recoveryCodes");

            // Then
            assertThat(property.get("type")
                    .asString()).isEqualTo("array");
        }

        @Test
        @DisplayName("테스트용 앱의 API는 명세에 들어가지 않는다")
        void fetch_testAppApis_areExcluded() {
            // Given
            String openApi = OpenApiExporter.fetch(mockMvc);

            // When
            boolean hasTestApi = openApi.contains("/api/admin/test/");

            // Then
            assertThat(hasTestApi).isFalse();
        }
    }
}
