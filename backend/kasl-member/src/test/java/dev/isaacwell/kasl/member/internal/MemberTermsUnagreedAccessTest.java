package dev.isaacwell.kasl.member.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.member.CurrentMember;
import dev.isaacwell.kasl.member.MemberPrincipal;
import dev.isaacwell.kasl.member.internal.MemberExceptions.TermsAgreementRequiredException;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.method.HandlerMethod;

/**
 * 바뀐 이용약관에 아직 동의하지 않은 회원을 컨트롤러에 넘기는 규칙: 표시({@code whileTermsUnagreed})를 붙인 인자만 받는다.
 */
class MemberTermsUnagreedAccessTest {

    private static final MemberPrincipal MEMBER = new MemberPrincipal(7, "회원", Locale.KOREAN, 1, Instant.EPOCH,
            Instant.EPOCH, false);

    /** 컨트롤러 흉내. */
    static final class Handlers {

        void open(@CurrentMember(whileTermsUnagreed = true) MemberPrincipal member) {
        }

        void closed(@CurrentMember MemberPrincipal member) {
        }

        void withoutMember(String type) {
        }
    }

    private static Method method(String name) {
        for (Method method : Handlers.class.getDeclaredMethods()) {
            if (method.getName()
                    .equals(name)) {
                return method;
            }
        }
        throw new IllegalArgumentException(name);
    }

    private static MockHttpServletRequest createUnagreedRequest(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setAttribute(MemberSessions.UNAGREED_ATTRIBUTE, MEMBER);
        return request;
    }

    @Nested
    @DisplayName("resolveArgument 테스트")
    class ResolveArgumentTest {

        private static @Nullable Object resolve(String method, String path) {
            return new CurrentMemberArgumentResolver().resolveArgument(new MethodParameter(method(method), 0), null,
                    new ServletWebRequest(createUnagreedRequest(path)), null);
        }

        @Test
        @DisplayName("표시를 붙인 인자에는 동의하지 않은 회원을 준다")
        void resolveArgument_markedParameter_returnsMember() {
            // When
            Object resolved = resolve("open", "/api/member/site-posts/1");

            // Then
            assertThat(resolved).isEqualTo(MEMBER);
        }

        @Test
        @DisplayName("회원 영역에서 표시가 없는 인자는 403 terms-agreement-required다")
        void resolveArgument_unmarkedInMemberApi_isRejected() {
            // When & Then
            assertThatThrownBy(() -> resolve("closed", "/api/member/site-posts"))
                    .isInstanceOf(TermsAgreementRequiredException.class);
        }

        @Test
        @DisplayName("공개 API에서 표시가 없는 인자는 로그인하지 않은 것과 같다")
        void resolveArgument_unmarkedInPublicApi_isNull() {
            // When
            Object resolved = resolve("closed", "/api/public/site-posts");

            // Then
            assertThat(resolved).isNull();
        }
    }

    @Nested
    @DisplayName("preHandle 테스트")
    class PreHandleTest {

        private static boolean handle(MockHttpServletRequest request, String method) {
            return new MemberTermsInterceptor().preHandle(request, new MockHttpServletResponse(), new HandlerMethod(
                    new Handlers(), method(method)));
        }

        @ParameterizedTest
        @ValueSource(strings = {"closed", "withoutMember"})
        @DisplayName("표시를 붙이지 않은 메소드는 회원 인자를 받지 않는 것까지 막는다")
        void preHandle_unmarkedMethod_isRejected(String method) {
            // Given
            MockHttpServletRequest request = createUnagreedRequest("/api/member/site-posts");

            // When & Then
            assertThatThrownBy(() -> handle(request, method)).isInstanceOf(TermsAgreementRequiredException.class);
        }

        @Test
        @DisplayName("표시를 붙인 메소드는 연다")
        void preHandle_markedMethod_isOpen() {
            // When
            boolean open = handle(createUnagreedRequest("/api/member/site-posts"), "open");

            // Then
            assertThat(open).isTrue();
        }

        @Test
        @DisplayName("다시 동의할 것이 없는 회원과 로그인하지 않은 요청은 그대로 지나간다")
        void preHandle_agreedRequest_isOpen() {
            // When
            boolean open = handle(new MockHttpServletRequest("GET", "/api/member/site-posts"), "closed");

            // Then
            assertThat(open).isTrue();
        }
    }
}
