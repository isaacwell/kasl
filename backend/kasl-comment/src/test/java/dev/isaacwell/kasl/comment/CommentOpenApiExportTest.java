package dev.isaacwell.kasl.comment;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.comment.testapp.CommentTestApplication;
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
 * 댓글 모듈을 켠 앱의 OpenAPI 명세를 {@code build/openapi/kasl-comment.json}으로 내보내고 약속(없는 값은 {@code null}, 요청의 선택 항목은 생략 가능)을 지키는지
 * 본다. 프론트의 타입 생성(`./kasl-repo build`)이 이 파일을 입력으로 쓴다.
 */
@KaslIntegrationTest(classes = CommentTestApplication.class, properties = {"springdoc.api-docs.enabled=true",
        "springdoc.default-produces-media-type=application/json",
        "springdoc.default-consumes-media-type=application/json"})
@Import(OpenApiExportConfiguration.class)
class CommentOpenApiExportTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private MockMvc mockMvc;

    @Nested
    @DisplayName("fetch 테스트")
    class FetchTest {

        @Test
        @DisplayName("댓글 API의 명세를 파일로 내보낸다")
        void fetch_commentApis_writesOpenApiFile() throws Exception {
            // Given
            Path output = Path.of("build/openapi/kasl-comment.json");

            // When
            OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), output);

            // Then
            assertThat(Files.readString(output)).contains("\"/api/public/comments\"", "\"/api/member/comments\"",
                    "\"/api/admin/comments\"", "\"/api/admin/comment-settings\"");
        }

        @Test
        @DisplayName("응답의 값이 없을 수 있는 항목도 required이고 요청의 선택 항목은 required가 아니다")
        void fetch_commentSchemas_followNullContract() {
            // Given
            JsonNode schemas = JSON.readTree(OpenApiExporter.fetch(mockMvc))
                    .get("components")
                    .get("schemas");

            // When
            String view = schemas.get("CommentView")
                    .get("required")
                    .toString();
            String request = schemas.get("GuestCreateRequest")
                    .get("required")
                    .toString();

            // Then
            assertThat(view).contains("\"parentId\"", "\"body\"", "\"mine\"");
            assertThat(request).contains("\"nickname\"", "\"password\"")
                    .doesNotContain("\"email\"", "\"parentId\"", "\"website\"");
        }
    }
}
