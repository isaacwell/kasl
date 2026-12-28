package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.OpenApiExportConfiguration;
import dev.isaacwell.kasl.test.OpenApiExporter;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * AI 모듈을 켠 앱의 OpenAPI 명세를 {@code build/openapi/kasl-ai.json}으로 내보내고, AI API가 명세의 약속을 지키는지 본다.
 */
@KaslIntegrationTest(classes = AiTestApplication.class, properties = {"springdoc.api-docs.enabled=true",
        "springdoc.default-produces-media-type=application/json",
        "springdoc.default-consumes-media-type=application/json"})
@Import(OpenApiExportConfiguration.class)
class AiOpenApiExportTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private MockMvc mockMvc;

    private JsonNode fetchSchemas() {
        return JSON.readTree(OpenApiExporter.fetch(mockMvc))
                .get("components")
                .get("schemas");
    }

    @Nested
    @DisplayName("fetch 테스트")
    class FetchTest {

        @Test
        @DisplayName("AI API의 명세를 파일로 내보낸다")
        void fetch_aiApis_writesOpenApiFile() throws Exception {
            // Given
            Path output = Path.of("build/openapi/kasl-ai.json");

            // When
            OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), output);

            // Then
            assertThat(Files.readString(output)).contains("\"/api/admin/ai/status\"",
                    "\"/api/admin/ai/tasks/{key}/run\"", "\"/api/admin/ai/alt-text\"", "\"/api/admin/ai/usage\"");
        }

        @Test
        @DisplayName("응답의 값이 없을 수 있는 항목도 required다(생략하지 않고 null로 낸다)")
        void fetch_aiResponse_nullableFieldsAreRequired() {
            // Given
            JsonNode schemas = fetchSchemas();

            // When
            String required = schemas.get("AiTaskRunView")
                    .get("required")
                    .toString();

            // Then
            assertThat(required).contains("\"text\"", "\"data\"", "\"aiGenerated\"");
        }

        @Test
        @DisplayName("요청의 선택 항목은 required가 아니다")
        void fetch_aiRequest_optionalFieldsAreNotRequired() {
            // Given
            JsonNode schemas = fetchSchemas();

            // When
            String required = schemas.get("AiAltTextRequest")
                    .get("required")
                    .toString();

            // Then
            assertThat(required).contains("\"fileId\"")
                    .doesNotContain("\"context\"", "\"personalDataConfirmed\"");
        }
    }
}
