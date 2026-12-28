package dev.isaacwell.kasl.status;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

@KaslIntegrationTest(classes = TestApplication.class)
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Nested
    @DisplayName("health 테스트")
    class HealthTest {

        @Test
        @DisplayName("앱과 DB가 답하면 200이다")
        void health_databaseUp_returnsOk() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("응답에는 상태 한 항목뿐이다(버전, 호스트 이름, 구성 요소 같은 내부 정보가 없다)")
        void health_response_containsOnlyStatus() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).isEqualTo("{\"status\":\"ok\"}");
        }

        @Test
        @DisplayName("응답은 캐시하지 않는다")
        void health_response_isNotCached() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        }

        @Test
        @DisplayName("상태 확인은 세션이나 쿠키를 만들지 않는다")
        void health_response_setsNoCookie() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeaders("Set-Cookie")).isEmpty();
        }

        @Test
        @DisplayName("Actuator 주소는 열려 있지 않다")
        void actuator_notExposed_returnsNotFound() throws Exception {
            // Given & When
            MockHttpServletResponse response = mockMvc.perform(get("/actuator/health"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
