package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorProvider;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.internal.AuditContext;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.security.internal.IpRange;
import dev.isaacwell.kasl.security.internal.KnownBots;
import dev.isaacwell.kasl.security.internal.RequestAuditContextProvider;
import dev.isaacwell.kasl.security.internal.RequiredSecrets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class RequiredSecretsTest {

    private static final List<RequiredSecret> REQUIRED = List.of(
            new RequiredSecret("spring.datasource.password", "앱 DB 비밀번호"),
            new RequiredSecret("kasl.mail.ses.secret-key", "메일 발송 키"));

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("운영 환경에서 등록된 비밀 값이 없으면 시작을 거부하고 빠진 설정 이름을 알린다")
        void verify_productionMissingSecret_throws() {
            // Given
            MockEnvironment environment = new MockEnvironment().withProperty("spring.datasource.password", "pw");

            // When & Then
            assertThatThrownBy(() -> RequiredSecrets.verify(environment, KaslEnvironment.PRODUCTION, REQUIRED))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.mail.ses.secret-key");
        }

        @Test
        @DisplayName("오류 문장에 다른 비밀 값의 내용은 들어가지 않는다")
        void verify_productionMissingSecret_doesNotLeakValues() {
            // Given
            MockEnvironment environment = new MockEnvironment().withProperty("spring.datasource.password",
                    "TOP-SECRET-VALUE");

            // When & Then
            assertThatThrownBy(() -> RequiredSecrets.verify(environment, KaslEnvironment.PRODUCTION, REQUIRED))
                    .hasMessageNotContaining("TOP-SECRET-VALUE");
        }

        @Test
        @DisplayName("값이 비어 있어도 없는 것으로 본다")
        void findMissing_blankValue_isMissing() {
            // Given
            MockEnvironment environment = new MockEnvironment().withProperty("spring.datasource.password", " ")
                    .withProperty("kasl.mail.ses.secret-key", "key");

            // When
            List<RequiredSecret> missing = RequiredSecrets.findMissing(environment, REQUIRED);

            // Then
            assertThat(missing).extracting(RequiredSecret::property)
                    .containsExactly("spring.datasource.password");
        }

        @Test
        @DisplayName("개발 환경에서는 비밀 값이 없어도 시작한다")
        void verify_developmentMissingSecret_passes() {
            // Given
            MockEnvironment environment = new MockEnvironment();

            // When
            RequiredSecrets.verify(environment, KaslEnvironment.DEVELOPMENT, REQUIRED);

            // Then
            assertThat(RequiredSecrets.findMissing(environment, REQUIRED)).hasSize(2);
        }
    }

    @Nested
    @DisplayName("KnownBots 테스트")
    class KnownBotsTest {

        @ParameterizedTest
        @ValueSource(strings = {"Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)",
                "Mozilla/5.0 (compatible; Yeti/1.1; +https://naver.me/spd)",
                "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)", "curl/8.5.0",
                "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; GPTBot/1.2)",
                "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko); compatible; ChatGPT-User/1.0",
                "Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; Claude-User/1.0)",
                "meta-webindexer/1.1", "meta-externalfetcher/1.1", "Amzn-User/0.1", "MistralAI-User/1.0"})
        @DisplayName("알려진 봇의 User-Agent는 봇으로 본다")
        void isBot_knownBot_isTrue(String userAgent) {
            // Given & When
            boolean bot = KnownBots.isBot(userAgent);

            // Then
            assertThat(bot).isTrue();
        }

        @Test
        @DisplayName("일반 브라우저는 봇이 아니다")
        void isBot_browser_isFalse() {
            // Given
            String userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/142.0.0.0 Safari/537.36";

            // When
            boolean bot = KnownBots.isBot(userAgent);

            // Then
            assertThat(bot).isFalse();
        }

        @Test
        @DisplayName("User-Agent가 없는 요청은 봇으로 본다")
        void isBot_missingUserAgent_isTrue() {
            // Given & When
            boolean bot = KnownBots.isBot(null);

            // Then
            assertThat(bot).isTrue();
        }
    }

    @Nested
    @DisplayName("RequestAuditContextProvider 테스트")
    class RequestAuditContextProviderTest {

        private static RequestAuditContextProvider createProvider(DefaultListableBeanFactory beanFactory) {
            return new RequestAuditContextProvider(new ClientIpResolver(List.of(IpRange.parse("10.89.0.2"))),
                    beanFactory.getBeanProvider(AuditActorProvider.class));
        }

        private static MockHttpServletRequest createProxiedRequest() {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/admin/notices");
            request.setRemoteAddr("10.89.0.2");
            request.addHeader("CF-Connecting-IP", "203.0.113.7");
            request.addHeader("User-Agent", "TestBrowser/1.0");
            return request;
        }

        @Test
        @DisplayName("웹 요청 안에서는 판정한 방문자 IP, User-Agent, UI 경로가 감사 정보에 채워진다")
        void current_insideRequest_fillsRequestInfo() {
            // Given
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(createProxiedRequest()));
            RequestAuditContextProvider provider = createProvider(new DefaultListableBeanFactory());

            // When
            AuditContext context = provider.current();

            // Then
            assertThat(context).extracting(AuditContext::ip, AuditContext::userAgent, AuditContext::channel)
                    .containsExactly("203.0.113.7", "TestBrowser/1.0", AuditChannel.UI);
        }

        @Test
        @DisplayName("인증 영역이 등록한 행위자가 감사 정보에 들어간다")
        void current_actorProviderRegistered_usesActor() {
            // Given
            RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(createProxiedRequest()));
            DefaultListableBeanFactory beanFactory = new DefaultListableBeanFactory();
            AuditActorProvider actorProvider = () -> AuditActor.admin(7, "admin1");
            beanFactory.registerSingleton("actorProvider", actorProvider);

            // When
            AuditContext context = createProvider(beanFactory).current();

            // Then
            assertThat(context.actor()).isEqualTo(AuditActor.admin(7, "admin1"));
        }

        @Test
        @DisplayName("요청 밖(예약 작업, 서버 명령)에서는 시스템 정보다")
        void current_outsideRequest_isSystem() {
            // Given
            RequestAuditContextProvider provider = createProvider(new DefaultListableBeanFactory());

            // When
            AuditContext context = provider.current();

            // Then
            assertThat(context).isEqualTo(AuditContext.system());
        }
    }
}
