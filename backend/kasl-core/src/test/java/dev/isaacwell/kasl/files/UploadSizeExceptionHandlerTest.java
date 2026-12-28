package dev.isaacwell.kasl.files;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.internal.UploadSizeExceptionHandler;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 멀티파트 한도를 넘은 요청의 오류 응답. 한도는 서블릿 컨테이너가 본문을 읽으며 검사하므로(MockMvc는 본문을 읽지 않는다) 처리기를 직접 부른다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class UploadSizeExceptionHandlerTest {

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    @Autowired
    private UploadSizeExceptionHandler handler;

    private JsonNode handle(String path) throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.handle(new MaxUploadSizeExceededException(26L * 1024 * 1024), request, response);
        return JSON.readTree("{\"status\":" + response.getStatus() + ",\"body\":"
                + response.getContentAsString(StandardCharsets.UTF_8) + "}");
    }

    @Nested
    @DisplayName("handle 테스트")
    class HandleTest {

        @Test
        @DisplayName("문서 올리기에서 멀티파트 한도를 넘으면 413 tooLarge로 답한다")
        void handle_documentUpload_returnsTooLarge() throws IOException {
            // Given
            String path = "/api/admin/files/documents";

            // When
            JsonNode result = handle(path);

            // Then
            assertThat(List.of(result.get("status")
                    .asString(),
                    result.get("body")
                            .get("code")
                            .asString()))
                    .containsExactly("413", "tooLarge");
        }

        @Test
        @DisplayName("이미지 올리기에서 멀티파트 한도를 넘으면 413 overLimit으로 답한다")
        void handle_imageUpload_returnsOverLimit() throws IOException {
            // Given
            String path = "/api/admin/files/images";

            // When
            JsonNode result = handle(path);

            // Then
            assertThat(List.of(result.get("status")
                    .asString(),
                    result.get("body")
                            .get("code")
                            .asString()))
                    .containsExactly("413", "overLimit");
        }

        @Test
        @DisplayName("안내 문구는 올리기 거부의 문구다")
        void handle_documentUpload_usesUploadMessage() throws IOException {
            // Given
            String path = "/api/admin/files/documents";

            // When
            JsonNode result = handle(path);

            // Then
            assertThat(result.get("body")
                    .get("detail")
                    .asString()).isEqualTo("파일이 너무 큽니다. 용량을 줄여 다시 업로드해 주세요.");
        }
    }
}
