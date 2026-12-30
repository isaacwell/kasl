package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import dev.isaacwell.kasl.security.internal.SessionCsrfTokenRepository;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Objects;
import org.example.site.SiteRawWrites;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * {@code /api} 밖의 쓰기: 사이트가 라우터 함수로 둔 주소(시작 검사는 {@code @RequestMapping}만 본다)도 필터가 닫는지.
 */
@KaslIntegrationTest(classes = TestApplication.class)
@Import(SiteRawWrites.class)
class OutsideApiWriteTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SiteRawWrites writes;

    @BeforeEach
    void cleanUp() {
        writes.reset();
    }

    /** CSRF까지 갖춘 요청을 보낸다: 막는 것이 CSRF 검사가 아님을 보인다. */
    private MockHttpServletResponse sendWithToken(MockHttpServletRequestBuilder request) throws Exception {
        MockHttpServletResponse issued = mockMvc.perform(get("/api/public/csrf-token"))
                .andReturn()
                .getResponse();
        Cookie session = Objects.requireNonNull(issued.getCookie("KASL-SESSION"));
        Cookie csrf = Objects.requireNonNull(issued.getCookie(SessionCsrfTokenRepository.PLAIN_COOKIE_NAME));
        return mockMvc.perform(request.cookie(session, csrf)
                .header(SessionCsrfTokenRepository.HEADER_NAME, csrf.getValue()))
                .andReturn()
                .getResponse();
    }

    @Test
    @DisplayName("/api 밖의 POST는 처리기가 있고 CSRF 토큰이 맞아도 405이고 처리기에 닿지 않는다")
    void post_outsideApi_isMethodNotAllowed() throws Exception {
        // Given & When
        MockHttpServletResponse response = sendWithToken(post(SiteRawWrites.PATH));

        // Then
        assertThat(List.of(response.getStatus(), String.valueOf(response.getHeader("Allow")), writes.count()))
                .containsExactly(405, "GET, HEAD", 0);
    }

    @Test
    @DisplayName("PUT, PATCH, DELETE도 405다")
    void otherWrites_outsideApi_areMethodNotAllowed() throws Exception {
        // Given & When
        List<Integer> statuses = List.of(sendWithToken(put(SiteRawWrites.PATH)).getStatus(),
                sendWithToken(patch(SiteRawWrites.PATH)).getStatus(),
                sendWithToken(delete(SiteRawWrites.PATH)).getStatus());

        // Then
        assertThat(statuses).containsOnly(405);
        assertThat(writes.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/API/public/csrf-token", "/health", "/error", "/no-such-page", "/raw-write/"})
    @DisplayName("대소문자를 바꾼 API 주소, 상태 확인·오류 처리 주소, 없는 주소에 보낸 POST도 405다")
    void post_variousPaths_isMethodNotAllowed(String path) throws Exception {
        // Given & When
        MockHttpServletResponse response = sendWithToken(post(path));

        // Then
        assertThat(response.getStatus()).isEqualTo(405);
    }

    @Test
    @DisplayName("읽기(GET, HEAD)와 OPTIONS는 그대로 지난다")
    void reads_outsideApi_pass() throws Exception {
        // Given & When
        List<Integer> statuses = List.of(mockMvc.perform(get(SiteRawWrites.PATH))
                .andReturn()
                .getResponse()
                .getStatus(),
                mockMvc.perform(head("/health"))
                        .andReturn()
                        .getResponse()
                        .getStatus(),
                mockMvc.perform(options("/health"))
                        .andReturn()
                        .getResponse()
                        .getStatus());

        // Then
        assertThat(statuses).containsOnly(200);
    }
}
