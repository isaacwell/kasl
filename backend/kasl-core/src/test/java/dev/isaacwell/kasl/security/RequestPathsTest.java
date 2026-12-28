package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * 요청 경로를 MVC·Security와 같은 모양으로 읽는지.
 */
class RequestPathsTest {

    private static MockHttpServletRequest createRequest(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        return request;
    }

    @Nested
    @DisplayName("of 테스트")
    class OfTest {

        @ParameterizedTest
        @CsvSource({"/api/admin/accounts,/api/admin/accounts", "/%61pi/admin/accounts,/api/admin/accounts",
                "/api/%61dmin/accounts,/api/admin/accounts", "/%61%70%69/%61%64%6D%69%6E,/api/admin",
                "/api/admin;x=y/accounts,/api/admin/accounts", "/api;jsessionid=1/admin,/api/admin",
                "/api/admin/,/api/admin/", "/%41pi/admin,/Api/admin", "/notices/%ED%95%9C%EA%B8%80,/notices/한글"})
        @DisplayName("세그먼트마다 퍼센트 인코딩을 풀고 경로 매개변수를 뗀 경로를 돌려준다")
        void of_encodedOrParameterizedPath_returnsMatchedForm(String uri, String expected) {
            // Given
            MockHttpServletRequest request = createRequest(uri);

            // When
            String path = RequestPaths.of(request);

            // Then
            assertThat(path).isEqualTo(expected);
        }

        @Test
        @DisplayName("컨텍스트 경로는 뺀다")
        void of_withContextPath_stripsIt() {
            // Given
            MockHttpServletRequest request = createRequest("/site/%61pi/admin");
            request.setContextPath("/site");

            // When
            String path = RequestPaths.of(request);

            // Then
            assertThat(path).isEqualTo("/api/admin");
        }

        @Test
        @DisplayName("빈 경로는 /로 돌려준다")
        void of_emptyPath_returnsRoot() {
            // Given
            MockHttpServletRequest request = createRequest("");

            // When
            String path = RequestPaths.of(request);

            // Then
            assertThat(path).isEqualTo("/");
        }

        @Test
        @DisplayName("풀 수 없는 인코딩은 글자 그대로 둔다(MVC도 어느 매핑에도 맞추지 못한다)")
        void of_malformedEncoding_returnsRaw() {
            // Given
            MockHttpServletRequest request = createRequest("/api/%zz/x");

            // When
            String path = RequestPaths.of(request);

            // Then
            assertThat(path).isEqualTo("/api/%zz/x");
        }

        @Test
        @DisplayName("전달(forward)로 요청 URI가 바뀌면 바뀐 주소로 다시 읽는다")
        void of_requestUriChanged_resolvesAgain() {
            // Given
            MockHttpServletRequest request = createRequest("/%61pi/admin");
            RequestPaths.of(request);
            request.setRequestURI("/error");

            // When
            String path = RequestPaths.of(request);

            // Then
            assertThat(path).isEqualTo("/error");
        }
    }

    @Nested
    @DisplayName("raw 테스트")
    class RawTest {

        @Test
        @DisplayName("풀기 전의 경로를 글자 그대로 돌려준다")
        void raw_encodedPath_returnsAsSent() {
            // Given
            MockHttpServletRequest request = createRequest("/notices/%ED%95%9C");

            // When
            String path = RequestPaths.raw(request);

            // Then
            assertThat(path).isEqualTo("/notices/%ED%95%9C");
        }
    }

    @Nested
    @DisplayName("isUnder 테스트")
    class IsUnderTest {

        @ParameterizedTest
        @CsvSource({"/api/admin,true", "/api/admin/x,true", "/%61pi/%61dmin/x,true", "/api/administrator,false",
                "/api/public/x,false", "/API/admin,false"})
        @DisplayName("영역 자체와 그 아래만 그 영역이다(이름이 같은 글자로 시작하는 다른 경로는 아니다)")
        void isUnder_request_matchesAreaOnly(String uri, boolean expected) {
            // Given
            MockHttpServletRequest request = createRequest(uri);

            // When
            boolean under = RequestPaths.isUnder(request, RequestPaths.ADMIN_API);

            // Then
            assertThat(under).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("hasEncodedPlainCharacter 테스트")
    class HasEncodedPlainCharacterTest {

        @ParameterizedTest
        @ValueSource(strings = {"/%61pi/admin", "/api/%41dmin", "/api/x%30", "/api/a%2Db", "/api/a%2eb", "/api/a%5Fb",
                "/api/a%7eb"})
        @DisplayName("영문, 숫자, - . _ ~ 가 인코딩돼 있으면 참이다")
        void hasEncodedPlainCharacter_encodedUnreserved_true(String uri) {
            // Given
            MockHttpServletRequest request = createRequest(uri);

            // When
            boolean encoded = RequestPaths.hasEncodedPlainCharacter(request);

            // Then
            assertThat(encoded).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/admin", "/api/public/%ED%95%9C%EA%B8%80", "/api/public/a%20b", "/api/x%2Fy",
                "/api/x%", "/api/x%4", "/api/x%zz"})
        @DisplayName("인코딩이 없거나, 인코딩해야 하는 글자(한글, 빈칸, 예약 문자)만 인코딩돼 있으면 거짓이다")
        void hasEncodedPlainCharacter_noneOrNecessaryEncoding_false(String uri) {
            // Given
            MockHttpServletRequest request = createRequest(uri);

            // When
            boolean encoded = RequestPaths.hasEncodedPlainCharacter(request);

            // Then
            assertThat(encoded).isFalse();
        }
    }
}
