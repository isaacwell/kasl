package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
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
 * 회원 모듈을 켠 앱의 OpenAPI 명세를 {@code build/openapi/kasl-member.json}으로 내보내고, 회원 API가 명세의 약속(없는 값은 {@code null}, 요청의 선택 항목은
 * 생략 가능)을 지키는지 본다. 프론트의 타입 생성({@code gen-api.js})이 이 파일을 읽는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = {"springdoc.api-docs.enabled=true",
        "springdoc.default-produces-media-type=application/json",
        "springdoc.default-consumes-media-type=application/json"})
@Import(OpenApiExportConfiguration.class)
class MemberOpenApiExportTest {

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
        @DisplayName("회원 API의 명세를 파일로 내보낸다")
        void fetch_memberApis_writesOpenApiFile() throws Exception {
            // Given
            Path output = Path.of("build/openapi/kasl-member.json");

            // When
            OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), output);

            // Then
            assertThat(Files.readString(output)).contains("\"/api/member/auth/signup\"", "\"/api/member/me\"",
                    "\"/api/admin/members\"", "\"/api/admin/privacy-incidents/{id}/member-notices\"");
        }

        @Test
        @DisplayName("응답의 값이 없을 수 있는 항목도 required다(생략하지 않고 null로 낸다)")
        void fetch_memberResponse_nullableFieldsAreRequired() {
            // Given
            JsonNode schemas = fetchSchemas();

            // When
            String required = schemas.get("MemberMe")
                    .get("required")
                    .toString();

            // Then
            assertThat(required).contains("\"lastLoginAt\"", "\"email\"", "\"session\"");
        }

        @Test
        @DisplayName("요청의 선택 항목은 required가 아니다")
        void fetch_memberRequest_optionalFieldsAreNotRequired() {
            // Given
            JsonNode schemas = fetchSchemas();

            // When
            String required = schemas.get("MemberSignupRequest")
                    .get("required")
                    .toString();

            // Then
            assertThat(required).contains("\"password\"", "\"ageOver14\"", "\"termsVersion\"")
                    .doesNotContain("\"locale\"", "\"consents\"");
        }
    }
}
