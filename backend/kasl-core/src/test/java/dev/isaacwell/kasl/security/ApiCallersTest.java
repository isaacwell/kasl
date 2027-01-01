package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslProperties.ApiCaller;
import dev.isaacwell.kasl.security.internal.ApiCallers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;

class ApiCallersTest {

    private static final String SECRET = "caller-test-secret-0123456789-abcdef";

    private static final String OTHER = "caller-test-other-0123456789-abcdef";

    private static final Duration MINUTE = Duration.ofMinutes(1);

    private static ApiCaller createCaller(@Nullable String secret, @Nullable String previous,
            @Nullable Integer limit) {
        return new ApiCaller(secret, previous, limit, MINUTE, null, MINUTE);
    }

    private static ApiCallers createCallers(Map<String, ApiCaller> settings) {
        return new ApiCallers(settings, 30, new MutableClock());
    }

    private static MockHttpServletRequest createRequest(String method, String... secrets) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/api/public/test/ping");
        for (String secret : secrets) {
            request.addHeader(ApiCallers.HEADER, secret);
        }
        return request;
    }

    @Nested
    @DisplayName("시작 검사 테스트")
    class StartTest {

        @ParameterizedTest
        @ValueSource(strings = {"", "short-secret", "0123456789012345678901234567890",
                "비밀값비밀값비밀값비밀값비밀값비밀값비밀값비밀값비밀값비밀값비밀",
                "secret with spaces 0123456789 0123456789"})
        @DisplayName("비어 있거나 32자보다 짧거나 헤더로 보낼 수 없는 비밀 값은 거부하고, 오류 문장에 값을 넣지 않는다")
        void constructor_unusableSecret_isRejectedWithoutValue(String secret) {
            // Given
            Map<String, ApiCaller> settings = Map.of("partner", createCaller(secret, null, 10));

            // When & Then
            assertThatThrownBy(() -> createCallers(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.security.rate-limit.callers.partner.secret")
                    .satisfies(e -> assertThat(secret.isEmpty() || !e.toString()
                            .contains(secret)).isTrue());
        }

        @Test
        @DisplayName("다른 호출자와 같은 비밀 값은 거부하고, 두 설정의 이름만 알린다")
        void constructor_sameSecretInTwoCallers_isRejected() {
            // Given
            Map<String, ApiCaller> settings = new LinkedHashMap<>();
            settings.put("first", createCaller(SECRET, null, 10));
            settings.put("second", createCaller(OTHER, SECRET, 10));

            // When & Then
            assertThatThrownBy(() -> createCallers(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("callers.second.previous-secret")
                    .hasMessageContaining("callers.first.secret")
                    .hasMessageNotContaining(SECRET);
        }

        @Test
        @DisplayName("이전 값과 새 값이 같으면 교체하지 않은 것이라 거부한다")
        void constructor_sameCurrentAndPrevious_isRejected() {
            // Given
            Map<String, ApiCaller> settings = Map.of("partner", createCaller(SECRET, SECRET, 10));

            // When & Then
            assertThatThrownBy(() -> createCallers(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("같은 값");
        }

        @ParameterizedTest
        @CsvSource({",", "0", "-1", "6001"})
        @DisplayName("한도가 없거나 1~6000 밖이면 거부한다: 한도 없는 호출자는 만들 수 없다")
        void constructor_missingOrExcessiveLimit_isRejected(@Nullable Integer limit) {
            // Given
            Map<String, ApiCaller> settings = Map.of("partner", createCaller(SECRET, null, limit));

            // When & Then
            assertThatThrownBy(() -> createCallers(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("callers.partner.limit");
        }

        @ParameterizedTest
        @ValueSource(strings = {"PT59S", "PT25H"})
        @DisplayName("창이 1분보다 짧거나 하루보다 길면 거부한다: 짧은 창으로 상한을 늘리지 못한다")
        void constructor_windowOutOfRange_isRejected(Duration window) {
            // Given
            Map<String, ApiCaller> settings = Map.of("partner",
                    new ApiCaller(SECRET, null, 10, window, null, MINUTE));

            // When & Then
            assertThatThrownBy(() -> createCallers(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("callers.partner.window");
        }

        @ParameterizedTest
        @ValueSource(strings = {"Partner", "partner-site", "a.b", "abcdefghijabcdefghijabcdefghijk"})
        @DisplayName("이름은 소문자와 숫자 30자 이하만 받는다")
        void constructor_invalidName_isRejected(String name) {
            // Given
            Map<String, ApiCaller> settings = Map.of(name, createCaller(SECRET, null, 10));

            // When & Then
            assertThatThrownBy(() -> createCallers(settings)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("호출자 이름");
        }
    }

    @Nested
    @DisplayName("find 테스트")
    @ExtendWith(OutputCaptureExtension.class)
    class FindTest {

        @Test
        @DisplayName("교체하는 동안에는 새 값과 이전 값을 모두 같은 호출자로 본다")
        void find_currentOrPreviousSecret_returnsSameCaller() {
            // Given
            ApiCallers callers = createCallers(Map.of("partner", createCaller(SECRET, OTHER, 10)));

            // When
            ApiCallers.Caller current = callers.find(createRequest("GET", SECRET));
            ApiCallers.Caller previous = callers.find(createRequest("GET", OTHER));

            // Then
            assertThat(current).isNotNull()
                    .isEqualTo(previous)
                    .extracting(ApiCallers.Caller::name)
                    .isEqualTo("partner");
        }

        @Test
        @DisplayName("검색 한도를 적지 않은 호출자는 방문자와 같은 검색 한도를 받는다")
        void find_noSearchLimit_usesVisitorSearchLimit() {
            // Given
            ApiCallers callers = createCallers(Map.of("partner", createCaller(SECRET, null, 1000)));

            // When
            ApiCallers.Caller caller = callers.find(createRequest("GET", SECRET));

            // Then
            assertThat(caller).isNotNull()
                    .extracting(found -> found.publicApi()
                            .limit(),
                            found -> found.search()
                                    .limit())
                    .containsExactly(1000, 30);
        }

        @Test
        @DisplayName("헤더가 없거나, 둘 이상이거나, 값이 다르거나, GET이 아니면 호출자가 아니다")
        void find_unidentifiedRequest_returnsNull() {
            // Given
            ApiCallers callers = createCallers(Map.of("partner", createCaller(SECRET, null, 10)));

            // When & Then
            assertThat(callers.find(createRequest("GET"))).isNull();
            assertThat(callers.find(createRequest("GET", SECRET, SECRET))).isNull();
            assertThat(callers.find(createRequest("GET", OTHER))).isNull();
            assertThat(callers.find(createRequest("GET", ""))).isNull();
            assertThat(callers.find(createRequest("HEAD", SECRET))).isNull();
            assertThat(callers.find(createRequest("POST", SECRET))).isNull();
        }

        @Test
        @DisplayName("비밀 값이 없는 호출자(개발 환경)는 등록하지 않는다")
        void find_callerWithoutSecret_returnsNull() {
            // Given
            ApiCallers callers = createCallers(Map.of("partner", createCaller(null, null, 10)));

            // When & Then
            assertThat(callers.find(createRequest("GET", SECRET))).isNull();
        }

        @Test
        @DisplayName("값이 어긋난 것은 한 시간에 한 번만 로그로 알리고 보낸 값은 남기지 않는다")
        void find_mismatch_logsOncePerHourWithoutValue(CapturedOutput output) {
            // Given
            MutableClock clock = new MutableClock();
            ApiCallers callers = new ApiCallers(Map.of("partner", createCaller(SECRET, null, 10)), 30, clock);

            // When
            callers.find(createRequest("GET", OTHER));
            callers.find(createRequest("GET", OTHER));
            clock.advance(Duration.ofHours(1));
            callers.find(createRequest("GET", OTHER));

            // Then
            assertThat(output.getOut()
                    .lines()
                    .filter(line -> line.contains(ApiCallers.HEADER))).hasSize(2);
            assertThat(output.getAll()).doesNotContain(OTHER, SECRET);
        }

        @Test
        @DisplayName("이전 값을 사용한 호출은 이름만 로그로 알린다: 이전 값을 삭제해도 되는지 확인하는 근거다")
        void find_previousSecret_logsCallerName(CapturedOutput output) {
            // Given
            ApiCallers callers = createCallers(Map.of("partner", createCaller(SECRET, OTHER, 10)));

            // When
            callers.find(createRequest("GET", OTHER));

            // Then
            assertThat(output.getAll()).contains("callers.partner")
                    .contains("이전 비밀 값")
                    .doesNotContain(OTHER);
        }
    }

    @Nested
    @DisplayName("toString 테스트")
    class ToStringTest {

        @Test
        @DisplayName("설정의 toString에 비밀 값이 나오지 않는다")
        void toString_configuredSecrets_areMasked() {
            // Given
            ApiCaller caller = createCaller(SECRET, OTHER, 10);

            // When
            String text = caller.toString();

            // Then
            assertThat(text).contains("limit=10")
                    .doesNotContain(SECRET, OTHER);
        }
    }
}
