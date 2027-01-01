package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestWebControllers;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

@KaslIntegrationTest(classes = TestApplication.class)
class ErrorResponseTest {

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    private MockHttpServletResponse performGet(String path) throws Exception {
        return mockMvc.perform(get(path))
                .andReturn()
                .getResponse();
    }

    /** CSRF 토큰을 받아 테스트용 폼 API에 본문을 보낸다. */
    private MockHttpServletResponse performSubmit(String json) throws Exception {
        MockHttpServletResponse tokenResponse = performGet("/api/public/csrf-token");
        Cookie[] cookies = tokenResponse.getCookies();
        Cookie csrf = tokenResponse.getCookie("XSRF-TOKEN");
        if (csrf == null) {
            throw new IllegalStateException("CSRF 쿠키가 없습니다");
        }
        return mockMvc.perform(post("/api/public/test/forms").cookie(cookies)
                .header("X-XSRF-TOKEN", csrf.getValue())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
                .andReturn()
                .getResponse();
    }

    private static Map<String, Object> readBody(MockHttpServletResponse response) throws Exception {
        return Json.readObject(response.getContentAsString(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("오류 응답 모양 테스트")
    class ShapeTest {

        @Test
        @DisplayName("오류 응답은 프론트와 약속한 problem+json 모양이다: type, title, status, detail(사용자용 글), instance, code")
        void problem_notFound_hasAgreedShape() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/missing");

            // Then
            assertThat(response.getContentAsString(StandardCharsets.UTF_8))
                    .isEqualTo("{\"type\":\"about:blank\",\"title\":\"Not Found\",\"status\":404,"
                            + "\"detail\":\"찾을 수 없습니다.\",\"instance\":\"/api/public/test/missing\","
                            + "\"code\":\"not-found\"}");
        }

        @Test
        @DisplayName("오류 응답의 내용 형식은 application/problem+json이다")
        void problem_notFound_hasProblemContentType() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/missing");

            // Then
            assertThat(response.getContentType()).isEqualTo("application/problem+json;charset=UTF-8");
        }

        @Test
        @DisplayName("핸들러가 없는 공개 API 주소는 problem+json 404다")
        void problem_noHandler_returnsNotFoundProblem() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/no-such-thing");

            // Then
            assertThat(readBody(response)).containsEntry("status", 404)
                    .containsEntry("code", "not-found");
        }

        @Test
        @DisplayName("API가 아닌 없는 주소의 404는 JSON이 아니라 HTML이다(화면과 API를 구분한다)")
        void problem_unknownPage_returnsHtml() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/no-such-page");

            // Then
            assertThat(response.getStatus() + " " + response.getContentType()).isEqualTo("404 text/html;charset=UTF-8");
        }

        @Test
        @DisplayName("오류 응답은 캐시하지 않는다")
        void problem_anyError_isNotCached() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/missing");

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        }
    }

    @Nested
    @DisplayName("입력 검증 오류 테스트")
    class ValidationTest {

        @Test
        @DisplayName("검증 오류는 400이고 errors에 필드 이름과 사용자에게 보일 글이 들어간다")
        void validation_invalidBody_returnsFieldErrors() throws Exception {
            // Given
            String json = "{\"title\":\"\",\"code\":\"too-long-code\"}";

            // When
            MockHttpServletResponse response = performSubmit(json);

            // Then
            @SuppressWarnings("unchecked")
            List<Map<String, String>> errors = (List<Map<String, String>>) readBody(response).get("errors");
            assertThat(errors).extracting(error -> error.get("field"))
                    .containsExactlyInAnyOrder("title", "code");
        }

        @Test
        @DisplayName("검증 오류의 message는 메시지 키가 아니라 풀어낸 한국어 글이다")
        void validation_invalidBody_resolvesMessages() throws Exception {
            // Given
            String json = "{\"title\":\"\"}";

            // When
            MockHttpServletResponse response = performSubmit(json);

            // Then
            @SuppressWarnings("unchecked")
            List<Map<String, String>> errors = (List<Map<String, String>>) readBody(response).get("errors");
            assertThat(errors).singleElement()
                    .extracting(error -> error.get("message"))
                    .isEqualTo("입력해 주세요.");
        }

        private String messageOf(String field, String json) throws Exception {
            @SuppressWarnings("unchecked")
            List<Map<String, String>> errors = (List<Map<String, String>>) readBody(performSubmit(json))
                    .getOrDefault("errors", List.of());
            return errors.stream()
                    .filter(error -> field.equals(error.get("field")))
                    .map(error -> error.get("message"))
                    .findFirst()
                    .orElse("");
        }

        @Test
        @DisplayName("글자 수를 넘으면 몇 자까지인지 알린다(최소가 없으면 '0자 이상'을 적지 않는다)")
        void validation_tooLong_tellsLimit() throws Exception {
            // Given & When
            String message = messageOf("code", "{\"title\":\"안내\",\"code\":\"too-long-code\"}");

            // Then
            assertThat(message).isEqualTo("5자까지 입력할 수 있습니다.");
        }

        @Test
        @DisplayName("최소와 최대가 함께 있으면 둘 다 알리고, 여러 개를 고르는 값은 개수로 알린다")
        void validation_rangeAndItems_tellBothLimits() throws Exception {
            // Given & When
            String range = messageOf("nickname", "{\"title\":\"안내\",\"nickname\":\"a\"}");
            String items = messageOf("tags", "{\"title\":\"안내\",\"tags\":[\"a\",\"b\",\"c\"]}");

            // Then
            assertThat(List.of(range, items)).containsExactly("2자 이상 10자 이하로 입력해 주세요.",
                    "2개까지 추가할 수 있습니다.");
        }

        @Test
        @DisplayName("이메일과 그 밖의 검증도 정규식이나 개발자 말 없이 알린다")
        void validation_emailAndPattern_usePlainWords() throws Exception {
            // Given & When
            String email = messageOf("email", "{\"title\":\"안내\",\"email\":\"x\"}");
            String pattern = messageOf("slug", "{\"title\":\"안내\",\"slug\":\"A B\"}");

            // Then
            assertThat(List.of(email, pattern)).containsExactly("이메일 주소를 확인해 주세요. 예: name@example.org",
                    "값을 확인해 주세요.");
        }

        @Test
        @DisplayName("코드가 직접 정한 문구는 그대로 쓴다")
        void validation_customMessage_isKept() throws Exception {
            // Given & When
            String message = messageOf("agreed", "{\"title\":\"안내\",\"agreed\":false}");

            // Then
            assertThat(message).isEqualTo("약관에 동의해 주세요.");
        }

        @Test
        @DisplayName("요청 매개변수의 검증도 같은 문구를 쓴다")
        void validation_requestParameter_usesSameWords() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/limited?word=too-long-word");

            // Then
            assertThat(readBody(response)).containsEntry("errors",
                    List.of(Map.of("field", "word", "message", "5자까지 입력할 수 있습니다.")));
        }

        @Test
        @DisplayName("검증 오류 응답의 상태는 400, code는 validation이다")
        void validation_invalidBody_hasValidationCode() throws Exception {
            // Given
            String json = "{\"title\":\"\"}";

            // When
            MockHttpServletResponse response = performSubmit(json);

            // Then
            assertThat(readBody(response)).containsEntry("status", 400)
                    .containsEntry("code", "validation");
        }

        @Test
        @DisplayName("올바른 본문은 통과한다")
        void validation_validBody_passes() throws Exception {
            // Given
            String json = "{\"title\":\"안내\",\"code\":\"a1\"}";

            // When
            MockHttpServletResponse response = performSubmit(json);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("본문에 모르는 속성이 있으면 조용히 버리지 않고 400으로 답한다")
        void validation_unknownProperty_returnsBadRequest() throws Exception {
            // Given
            String json = "{\"title\":\"안내\",\"isAdmin\":true}";

            // When
            MockHttpServletResponse response = performSubmit(json);

            // Then
            assertThat(readBody(response)).containsEntry("status", 400)
                    .containsEntry("code", "bad-request");
        }

        @Test
        @DisplayName("업무 규칙 검증 예외(InvalidInputException)도 같은 errors 모양으로 나간다")
        void validation_invalidInputException_returnsFieldErrors() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/business-rule");

            // Then
            assertThat(readBody(response)).containsEntry("status", 400)
                    .containsEntry("errors", List.of(Map.of("field", "endsAt", "message", "요청을 처리할 수 없습니다.")));
        }

        @Test
        @DisplayName("쪽 번호가 숫자가 아니면 400이다")
        void validation_nonNumericPage_returnsBadRequest() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/notes?page=abc");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("번호가 올 주소 자리에 글자가 오면 500이 아니라 없는 주소와 같은 404다")
        void validation_textInNumberPath_returnsNotFound() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/privacy-policy/versions/request");

            // Then
            assertThat(readBody(response)).containsEntry("status", 404)
                    .containsEntry("code", "not-found");
        }

        @Test
        @DisplayName("날짜가 올 쿼리 값의 형식이 다르면 400이다")
        void validation_textInDateQuery_returnsBadRequest() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/day?on=2026-13-45");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("값의 형식이 아니라 변환하던 코드가 실패했으면 404로 묻지 않고 추적 id가 있는 500이다")
        void validation_converterFailure_returnsInternalWithTraceId() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/lookup/broken");

            // Then
            assertThat(readBody(response)).containsEntry("status", 500)
                    .containsKey("traceId");
        }

        @Test
        @DisplayName("숫자가 올 쿼리 값에 글자가 오면 500이 아니라 400이다")
        void validation_textInNumberQuery_returnsBadRequest() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/number?count=abc");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("충돌과 내부 오류 테스트")
    class ConflictAndInternalTest {

        @Test
        @DisplayName("동시 수정 충돌은 409이고 '다른 곳에서 먼저 수정했습니다'로 알린다")
        void conflict_conflictException_returns409WithMessage() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/conflict");

            // Then
            assertThat(readBody(response)).containsEntry("status", 409)
                    .containsEntry("detail", "다른 곳에서 먼저 수정했습니다.");
        }

        @Test
        @DisplayName("낙관적 잠금 실패(BaseEntity의 버전이 다름)도 409 conflict다")
        void conflict_optimisticLockingFailure_returns409() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/stale");

            // Then
            assertThat(readBody(response)).containsEntry("status", 409)
                    .containsEntry("code", "conflict");
        }

        @Test
        @DisplayName("내부 오류 응답에는 예외의 내용이 새지 않는다")
        void internal_unexpectedException_hidesDetail() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/boom");

            // Then
            assertThat(response.getContentAsString(StandardCharsets.UTF_8))
                    .doesNotContain(TestWebControllers.INTERNAL_MARK)
                    .doesNotContain("IllegalStateException")
                    .doesNotContain("jdbc");
        }

        @Test
        @DisplayName("내부 오류 응답은 500이고 로그에서 찾을 추적 id만 준다")
        void internal_unexpectedException_returnsTraceId() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/boom");

            // Then
            assertThat(readBody(response)).containsEntry("status", 500)
                    .containsEntry("code", "internal")
                    .containsKey("traceId");
        }
    }

    @Nested
    @DisplayName("공통 응답 규칙 테스트")
    class CommonRulesTest {

        @Test
        @DisplayName("시각은 숫자가 아니라 ISO-8601 글자(UTC)로 나간다")
        void json_instant_isIso8601() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/ping");

            // Then
            assertThat(readBody(response)).containsEntry("at", "2026-11-27T06:00:00Z");
        }

        @Test
        @DisplayName("쪽 크기를 상한보다 크게 요청해도 상한(100)으로 맞춘다")
        void page_sizeOverLimit_isClamped() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/notes?page=3&size=100000");

            // Then
            assertThat(readBody(response)).containsEntry("items", List.of("page=3", "size=100"))
                    .containsEntry("totalItems", 250)
                    .containsEntry("totalPages", 3);
        }

        @Test
        @DisplayName("쪽 번호와 크기를 주지 않으면 첫 쪽, 기본 크기(20)다")
        void page_noParameters_usesDefaults() throws Exception {
            // Given & When
            MockHttpServletResponse response = performGet("/api/public/test/notes");

            // Then
            assertThat(readBody(response)).containsEntry("page", 1)
                    .containsEntry("size", 20);
        }
    }
}
