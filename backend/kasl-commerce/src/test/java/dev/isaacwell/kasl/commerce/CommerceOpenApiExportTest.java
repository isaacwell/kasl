package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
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
 * 주문·결제 API의 OpenAPI 명세를 {@code build/openapi/kasl-commerce.json}으로 내보내고 약속(없는 값은 {@code null}, 요청의 선택 항목은 생략 가능)을 지키는지
 * 확인한다. 프론트의 타입 생성이 이 파일을 입력으로 사용한다.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class, properties = {"springdoc.api-docs.enabled=true",
        "springdoc.default-produces-media-type=application/json",
        "springdoc.default-consumes-media-type=application/json"})
@Import(OpenApiExportConfiguration.class)
class CommerceOpenApiExportTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private MockMvc mockMvc;

    @Nested
    @DisplayName("fetch 테스트")
    class FetchTest {

        @Test
        @DisplayName("구매자와 관리자의 주문·결제 API를 파일로 내보낸다")
        void fetch_commerceApis_writesOpenApiFile() throws Exception {
            // Given
            Path output = Path.of("build/openapi/kasl-commerce.json");

            // When
            OpenApiExporter.write(OpenApiExporter.fetch(mockMvc), output);

            // Then
            assertThat(Files.readString(output)).contains("\"/api/member/commerce/orders/{orderNumber}/confirm\"",
                    "\"/api/member/commerce/withdrawals/{id}/cancel\"",
                    "\"/api/member/commerce/subscriptions/{id}/cancellation\"",
                    "\"/api/admin/commerce/orders/{id}/supply\"", "\"/api/admin/commerce/withdrawals/{id}/accept\"",
                    "\"/api/admin/commerce/refunds/manual\"", "\"/api/admin/commerce/subscriptions/price-changes\"",
                    "\"/api/admin/commerce/subscriptions/price-changes/preview\"");
        }

        @Test
        @DisplayName("응답의 값이 없을 수 있는 항목도 required이고 요청의 선택 항목은 required가 아니다")
        void fetch_commerceSchemas_followNullContract() {
            // Given
            JsonNode schemas = JSON.readTree(OpenApiExporter.fetch(mockMvc))
                    .get("components")
                    .get("schemas");

            // When
            String view = schemas.get("MyOrderDetail")
                    .get("required")
                    .toString();
            String request = schemas.get("WithdrawalAcceptRequest")
                    .get("required")
                    .toString();

            // Then
            assertThat(view).contains("\"payableUntil\"", "\"replacedBy\"", "\"withdrawal\"");
            assertThat(request).contains("\"refundWon\"")
                    .doesNotContain("\"shortfallBasis\"");
        }
    }
}
