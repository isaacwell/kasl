package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.security.internal.SecurityHeaderWriter;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ResponseContentSecurityPolicyTest {

    private static final String POLICY = "default-src 'none'; script-src https://pay.example.org";

    private static @Nullable String write(MockHttpServletRequest request) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        new SecurityHeaderWriter("default-src 'self'", "default-src 'self'", false, null).writeHeaders(request,
                response);
        return response.getHeader("Content-Security-Policy");
    }

    @Test
    @DisplayName("지정한 요청의 응답에만 적용하고 다른 응답은 사이트의 정책 그대로다")
    void apply_policy_affectsOnlyThatResponse() {
        // Given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/launch");

        // When
        ResponseContentSecurityPolicy.apply(request, POLICY);

        // Then
        assertThat(write(request)).isEqualTo(POLICY);
        assertThat(write(new MockHttpServletRequest("GET", "/api/launch"))).isEqualTo("default-src 'self'");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "default-src 'self'", "script-src https://pay.example.org",
            "default-src 'none';\r\nX-Injected: 1"})
    @DisplayName("모두 거부하는 지시문으로 시작하지 않거나 줄바꿈이 있는 정책은 거부한다")
    void apply_unsafePolicy_isRejected(String policy) {
        // When / Then
        assertThatThrownBy(() -> ResponseContentSecurityPolicy.apply(new MockHttpServletRequest(), policy))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
