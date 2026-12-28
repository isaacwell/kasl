package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.example.site.SitePublicEndpoints;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;

class PublicEndpointRegistryTest {

    private static final RateLimitPolicy LIMIT = RateLimitPolicy.of("form", 5, Duration.ofMinutes(1));

    private static PublicEndpointRegistry createRegistry() {
        return new PublicEndpointRegistry(
                List.of(() -> List
                        .of(PublicEndpoint.of(HttpMethod.POST, "/api/public/forms/{key}/submissions", LIMIT))));
    }

    @Nested
    @DisplayName("생성자 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("코어 패키지 밖의 코드(사이트)가 예외를 등록하면 시작을 거부한다")
        void constructor_siteProvider_throws() {
            // Given
            List<PublicEndpointProvider> providers = List.of(new SitePublicEndpoints());

            // When & Then
            assertThatThrownBy(() -> new PublicEndpointRegistry(providers)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("org.example.site.SitePublicEndpoints");
        }

        @Test
        @DisplayName("같은 메소드와 경로를 두 번 등록하면 시작을 거부한다")
        void constructor_duplicatedEndpoint_throws() {
            // Given
            PublicEndpointProvider provider = () -> List
                    .of(PublicEndpoint.of(HttpMethod.POST, "/api/public/forms", LIMIT));

            // When & Then
            assertThatThrownBy(() -> new PublicEndpointRegistry(List.of(provider, provider)))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("find 테스트")
    class FindTest {

        @Test
        @DisplayName("등록한 메소드와 경로 패턴에 맞는 요청을 찾는다")
        void find_matchingRequest_returnsEndpoint() {
            // Given
            MockHttpServletRequest request = new MockHttpServletRequest("POST",
                    "/api/public/forms/contact/submissions");

            // When
            Optional<PublicEndpoint> found = createRegistry().find(request);

            // Then
            assertThat(found).map(PublicEndpoint::rateLimit)
                    .contains(LIMIT);
        }

        @Test
        @DisplayName("경로가 같아도 메소드가 다르면 예외가 아니다")
        void find_differentMethod_returnsEmpty() {
            // Given
            MockHttpServletRequest request = new MockHttpServletRequest("DELETE",
                    "/api/public/forms/contact/submissions");

            // When
            Optional<PublicEndpoint> found = createRegistry().find(request);

            // Then
            assertThat(found).isEmpty();
        }
    }

    @Nested
    @DisplayName("PublicEndpoint 테스트")
    class PublicEndpointTest {

        @ParameterizedTest
        @ValueSource(strings = {"/**", "/api/**", "/api/admin/**", "/api/member/**", "api/public/x"})
        @DisplayName("영역 전체를 여는 패턴은 예외로 등록할 수 없다")
        void constructor_wholeAreaPattern_throws(String pattern) {
            // Given
            HttpMethod method = HttpMethod.POST;

            // When & Then
            assertThatThrownBy(() -> PublicEndpoint.of(method, pattern, LIMIT))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
