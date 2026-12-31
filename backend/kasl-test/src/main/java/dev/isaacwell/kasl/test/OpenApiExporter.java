package dev.isaacwell.kasl.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 테스트에서 띄운 앱의 OpenAPI 명세({@code openapi.json})를 뽑는다 ({@code docs/recipes/checks.md} "API 타입").
 *
 * <p>
 * springdoc은 {@code kasl-test}의 의존성으로만 들어오므로 운영 jar에는 없다. 명세 주소는 통합 테스트에서 기본으로 꺼져 있고, 명세를 뽑는 테스트만 아래처럼 켠다. 프론트는 이 파일로
 * {@code openapi-typescript}를 돌려 타입을 만든다.
 *
 * <pre>
 * &#64;KaslIntegrationTest(properties = {"springdoc.api-docs.enabled=true",
 *         "springdoc.default-produces-media-type=application/json",
 *         "springdoc.default-consumes-media-type=application/json"})
 * &#64;Import(OpenApiExportConfiguration.class)
 * class OpenApiExportTest {
 *
 *     &#64;Autowired
 *     MockMvc mockMvc;
 *
 *     &#64;Test
 *     void export() {
 *         OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), Path.of("build/openapi/site.json"));
 *     }
 * }
 * </pre>
 *
 * <p>
 * 결과는 실행마다 바이트가 같다: 객체의 키를 정렬하고, {@code required}와 {@code type} 목록을 정렬하고, 서버 주소는 {@link OpenApiExportConfiguration}이
 * 고정한다. 그래서 저장소에 넣은 파일과 비교해 "명세가 바뀌었는데 타입을 다시 만들지 않았다"를 잡을 수 있다.
 */
public final class OpenApiExporter {

    /** springdoc이 명세를 내주는 주소. */
    public static final String API_DOCS_PATH = "/v3/api-docs";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private OpenApiExporter() {
    }

    /**
     * 앱의 명세를 읽어 정렬한 JSON 글자로 돌려준다.
     *
     * @throws IllegalStateException
     *             명세 주소가 꺼져 있거나 읽지 못했을 때, 단순 이름이 같은 클래스가 둘 이상 있을 때
     */
    public static String fetch(MockMvc mockMvc) {
        MockHttpServletResponse response;
        String body;
        try {
            response = mockMvc.perform(MockMvcRequestBuilders.get(API_DOCS_PATH))
                    .andReturn()
                    .getResponse();
            body = response.getContentAsString(StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("OpenAPI 명세를 읽지 못했습니다", e);
        }
        if (response.getStatus() != 200) {
            throw new IllegalStateException("OpenAPI 명세 주소가 " + response.getStatus()
                    + "로 답했습니다. 테스트에 springdoc.api-docs.enabled=true를 줬는지 확인하세요");
        }
        requireDistinctNames(JSON.readTree(body)
                .path(OpenApiExportConfiguration.SCHEMA_CONFLICTS));
        return normalize(body);
    }

    private static void requireDistinctNames(JsonNode conflicts) {
        if (conflicts.isEmpty()) {
            return;
        }
        String lines = conflicts.valueStream()
                .map(conflict -> "\n- " + conflict.asString())
                .collect(Collectors.joining());
        throw new IllegalStateException("API의 요청·응답에 단순 이름이 같은 클래스가 있어 명세를 만들지 않았습니다. 명세에는 하나만 남아 "
                + "다른 API의 프론트 타입이 틀리게 됩니다. 사이트 쪽 클래스의 이름을 변경하세요(예: Item → NoticeItem)" + lines);
    }

    /**
     * 명세의 키를 정렬해 실행마다 같은 글자로 만든다. 끝에 줄바꿈 하나를 붙인다.
     */
    public static String normalize(String openApiJson) {
        JsonNode sorted = sort(JSON.readTree(openApiJson), "");
        return JSON.writerWithDefaultPrettyPrinter()
                .writeValueAsString(sorted) + "\n";
    }

    /**
     * 명세를 파일로 쓴다. 폴더가 없으면 만든다.
     *
     * @return 쓴 파일
     */
    public static Path write(String openApiJson, Path output) {
        try {
            Path parent = output.toAbsolutePath()
                    .getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(output, openApiJson, StandardCharsets.UTF_8);
            return output;
        } catch (IOException e) {
            throw new UncheckedIOException("OpenAPI 명세를 쓰지 못했습니다: " + output, e);
        }
    }

    private static JsonNode sort(JsonNode node, String name) {
        if (node instanceof ObjectNode object) {
            Map<String, JsonNode> ordered = new TreeMap<>();
            for (Map.Entry<String, JsonNode> property : object.properties()) {
                ordered.put(property.getKey(), sort(property.getValue(), property.getKey()));
            }
            ObjectNode result = JSON.createObjectNode();
            for (Map.Entry<String, JsonNode> property : ordered.entrySet()) {
                result.set(property.getKey(), property.getValue());
            }
            return result;
        }
        if (node instanceof ArrayNode array) {
            List<JsonNode> items = new ArrayList<>();
            for (JsonNode item : array) {
                items.add(sort(item, ""));
            }
            // required와, null을 더한 type 목록(["string", "null"])은 순서가 뜻을 갖지 않는다. 실행마다 같게 정렬한다.
            if ((name.equals("required") || name.equals("type")) && items.stream()
                    .allMatch(JsonNode::isString)) {
                List<String> names = new ArrayList<>();
                for (JsonNode item : items) {
                    names.add(item.asString());
                }
                Collections.sort(names);
                ArrayNode result = JSON.createArrayNode();
                for (String required : names) {
                    result.add(required);
                }
                return result;
            }
            ArrayNode result = JSON.createArrayNode();
            for (JsonNode item : items) {
                result.add(item);
            }
            return result;
        }
        return node;
    }
}
