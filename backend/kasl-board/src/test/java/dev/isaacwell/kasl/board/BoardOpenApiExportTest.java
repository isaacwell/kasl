package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.board.testapp.BoardTestApplication;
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
 * 기본 게시판을 켠 앱의 OpenAPI 명세를 {@code build/openapi/kasl-board.json}으로 내보내고, 게시판 API가 명세의 약속(없는 값은 {@code null}, 요청의 선택 항목은
 * 생략 가능)을 지키는지 본다. 프론트의 타입 생성({@code ./kasl-repo build})이 이 파일을 입력으로 쓴다.
 */
@KaslIntegrationTest(classes = BoardTestApplication.class, properties = {"springdoc.api-docs.enabled=true",
        "springdoc.default-produces-media-type=application/json",
        "springdoc.default-consumes-media-type=application/json"})
@Import(OpenApiExportConfiguration.class)
class BoardOpenApiExportTest {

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
        @DisplayName("게시판 API의 명세를 파일로 내보낸다")
        void fetch_boardApis_writesOpenApiFile() throws Exception {
            // Given
            Path output = Path.of("build/openapi/kasl-board.json");

            // When
            OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), output);

            // Then
            assertThat(Files.readString(output)).contains("\"/api/admin/boards\"", "\"/api/admin/board-posts\"",
                    "\"/api/public/board-posts\"", "\"/api/public/boards/{slug}\"");
        }

        @Test
        @DisplayName("응답의 값이 없을 수 있는 항목도 required다(생략하지 않고 null로 낸다)")
        void fetch_boardResponse_nullableFieldsAreRequired() {
            // Given
            JsonNode schemas = fetchSchemas();

            // When
            String required = schemas.get("BoardPostDetail")
                    .get("required")
                    .toString();

            // Then
            assertThat(required).contains("\"category\"", "\"publishedAt\"", "\"aiAssist\"");
        }

        @Test
        @DisplayName("요청의 선택 항목은 required가 아니다")
        void fetch_boardRequest_optionalFieldsAreNotRequired() {
            // Given
            JsonNode schemas = fetchSchemas();

            // When
            String required = schemas.get("BoardPostRequest")
                    .get("required")
                    .toString();

            // Then
            assertThat(required).contains("\"boardId\"", "\"title\"")
                    .doesNotContain("\"categoryId\"", "\"aiAssist\"", "\"version\"");
        }
    }
}
