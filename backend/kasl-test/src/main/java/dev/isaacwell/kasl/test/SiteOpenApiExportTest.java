package dev.isaacwell.kasl.test;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 사이트 앱의 OpenAPI 명세(코어 API와 사이트 API)를 파일로 내보낸다. 프론트의 타입 생성이 이 파일을 입력으로 쓴다.
 *
 * <p>
 * 사이트는 이 클래스를 상속한 테스트 하나를 둔다. 클래스 이름은 {@code OpenApiExportTest}로 끝나야 한다(Gradle 플러그인이 만드는 계약 테스트와 같은 관례). 보통의
 * {@code test}가 돌며 명세를 쓰고, 플러그인의 {@code frontendGenApi}가 그 파일로 프론트의 API 타입을 다시 만든다. 출력 위치는 플러그인이 시스템 속성
 * {@value #OUTPUT_PROPERTY}로 준다(기본 {@code build/openapi/site.json}).
 *
 * <pre>
 * &#64;KaslIntegrationTest(classes = SiteApplication.class)
 * class SiteOpenApiExportTest extends dev.isaacwell.kasl.test.SiteOpenApiExportTest {
 * }
 * </pre>
 */
@TestPropertySource(properties = {"springdoc.api-docs.enabled=true",
        "springdoc.default-produces-media-type=application/json",
        "springdoc.default-consumes-media-type=application/json"})
@Import(OpenApiExportConfiguration.class)
public abstract class SiteOpenApiExportTest {

    /** 명세를 쓸 파일의 경로를 주는 시스템 속성. */
    public static final String OUTPUT_PROPERTY = "kasl.openapi.output";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("사이트 앱의 API 명세를 파일로 내보낸다")
    void fetch_siteApis_writesOpenApiFile() throws Exception {
        // Given
        Path output = Path.of(System.getProperty(OUTPUT_PROPERTY, "build/openapi/site.json"));

        // When
        OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), output);

        // Then
        assertThat(Files.readString(output)).contains("\"openapi\"", "\"/api/admin/auth/me\"");
    }
}
