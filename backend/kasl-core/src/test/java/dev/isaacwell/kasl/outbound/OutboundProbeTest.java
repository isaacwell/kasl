package dev.isaacwell.kasl.outbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.outbound.internal.ConnectToSocketFactory;
import dev.isaacwell.kasl.outbound.internal.OutboundProbe;
import dev.isaacwell.kasl.outbound.internal.OutboundReviewAlertType;
import dev.isaacwell.kasl.review.ReviewAlert;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

/**
 * 앱 시작 때 바깥 목적지에 이어 보는 점검. 바깥으로 나가지 않게 이 JVM의 루프백 포트와 풀리지 않는 이름({@code .invalid})만 쓴다.
 */
class OutboundProbeTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private static OutboundProbe createProbe(@Nullable ConnectToSocketFactory connectTo, OutboundTarget... targets) {
        return new OutboundProbe(List.of(() -> List.of(targets)), connectTo, TIMEOUT);
    }

    /**
     * 접속이 늘 거부되는 포트를 잡은 소켓. 열었다 닫은 포트는 함께 도는 다른 프로세스가 가져가 접속이 될 수 있으므로, bind만 하고 listen하지 않은 채 테스트가 끝날 때까지 잡아 둔다.
     */
    private static Socket refusingSocket() throws IOException {
        Socket socket = new Socket();
        socket.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
        return socket;
    }

    @Nested
    @DisplayName("probe 테스트")
    class ProbeTest {

        @Test
        @DisplayName("열린 포트에 닿으면 문제가 없다")
        void probe_reachable_noFailures() throws IOException {
            try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                // Given
                OutboundProbe probe = createProbe(null,
                        new OutboundTarget("label.mail", "127.0.0.1", server.getLocalPort()));

                // When
                List<OutboundProbe.Failure> failures = probe.probe();

                // Then
                assertThat(failures).isEmpty();
            }
        }

        @Test
        @DisplayName("이름을 풀지 못하면 name, 닫힌 포트면 connect로 남긴다")
        void probe_unreachable_recordsProblem() throws IOException {
            // Given
            try (Socket refusing = refusingSocket()) {
                OutboundProbe probe = createProbe(null, new OutboundTarget("label.ai", "api.kasl-check.invalid", 443),
                        new OutboundTarget("label.mail", "127.0.0.1", refusing.getLocalPort()));

                // When
                List<OutboundProbe.Failure> failures = probe.probe();

                // Then
                assertThat(failures).extracting(OutboundProbe.Failure::problem)
                        .containsExactly("name", "connect");
            }
        }

        @Test
        @DisplayName("connect-to가 있으면 앱의 연결과 같은 주소(바꾼 주소)로 이어 본다")
        void probe_connectTo_usesRedirect() throws IOException {
            try (ServerSocket gate = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
                // Given
                ConnectToSocketFactory connectTo = new ConnectToSocketFactory(
                        "smtp.kasl-check.invalid:587:127.0.0.1:" + gate.getLocalPort());
                OutboundProbe probe = createProbe(connectTo,
                        new OutboundTarget("label.mail", "smtp.kasl-check.invalid", 587));

                // When
                List<OutboundProbe.Failure> failures = probe.probe();

                // Then
                assertThat(failures).isEmpty();
            }
        }
    }

    @Nested
    @DisplayName("retryFailures 테스트")
    class RetryFailuresTest {

        @Test
        @DisplayName("닿지 않던 목적지가 열리면 알림에서 빠지고, 아직 닫힌 목적지는 남는다")
        void retryFailures_reopened_clearsOnlyReachable() throws IOException {
            // Given
            int reopened;
            OutboundProbe probe;
            try (Socket refusing = refusingSocket()) {
                reopened = refusing.getLocalPort();
                probe = createProbe(null, new OutboundTarget("label.mail", "127.0.0.1", reopened),
                        new OutboundTarget("label.ai", "api.kasl-check.invalid", 443));
                probe.probe();
            }

            try (ServerSocket server = new ServerSocket(reopened, 1, InetAddress.getLoopbackAddress())) {
                assertThat(server.isBound()).isTrue();

                // When
                List<OutboundProbe.Failure> failures = probe.retryFailures();

                // Then
                assertThat(failures).extracting(failure -> failure.target()
                        .address())
                        .containsExactly("api.kasl-check.invalid:443");
            }
        }
    }

    @Nested
    @DisplayName("verify 테스트")
    class VerifyTest {

        @Test
        @DisplayName("이름의 문구가 모두 있으면 통과한다")
        void verify_labelPresent_passes() {
            // Given
            StaticMessageSource messages = new StaticMessageSource();
            messages.addMessage("label.mail", KaslLocales.ADMIN_LOCALE, "이메일 서버");
            OutboundProbe probe = createProbe(null, new OutboundTarget("label.mail", "smtp.kasl-check.invalid", 587));

            // When, Then
            assertThatCode(() -> probe.verify(messages)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("이름의 문구가 없으면 거부하고 주소와 메시지 키를 알린다")
        void verify_labelMissing_throws() {
            // Given
            OutboundProbe probe = createProbe(null, new OutboundTarget("site.sms.outbound", "api.sms.example", 443));

            // When, Then
            assertThatThrownBy(() -> probe.verify(new StaticMessageSource())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("api.sms.example:443")
                    .hasMessageContaining("site.sms.outbound");
        }

        @Test
        @DisplayName("주소를 읽지 못하면 거부한다")
        void verify_invalidAddress_throws() {
            // Given
            OutboundProbe probe = new OutboundProbe(List.of(() -> List.of(OutboundTarget.of("site.sms.outbound", URI
                    .create("api.sms.example")))), null, TIMEOUT);

            // When, Then
            assertThatThrownBy(() -> probe.verify(new StaticMessageSource())).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("OutboundTargetProvider")
                    .hasMessageContaining("api.sms.example");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("이어 보기 전이거나 모두 닿으면 알림이 없다")
        void reviewAlerts_noFailures_isEmpty() {
            // Given
            OutboundProbe probe = createProbe(null);

            // When
            List<ReviewAlert> alerts = probe.reviewAlerts(new StaticMessageSource());

            // Then
            assertThat(alerts).isEmpty();
        }

        @Test
        @DisplayName("이름의 문구가 없어도 예외 없이 메시지 키로 알림을 만든다")
        void reviewAlerts_labelMissing_usesKey() throws IOException {
            // Given
            StaticMessageSource messages = new StaticMessageSource();
            messages.addMessage(OutboundProbe.ITEM_KEY, KaslLocales.ADMIN_LOCALE, "{0} {1}({2})");
            messages.addMessage(OutboundProbe.PROBLEM_KEY + "connect", KaslLocales.ADMIN_LOCALE, "연결 거부");
            OutboundProbe probe;
            try (Socket refusing = refusingSocket()) {
                probe = createProbe(null, new OutboundTarget("site.sms.outbound", "127.0.0.1",
                        refusing.getLocalPort()));
                probe.probe();
            }

            // When
            List<ReviewAlert> alerts = probe.reviewAlerts(messages);

            // Then
            assertThat(alerts).singleElement()
                    .satisfies(alert -> assertThat(alert.messageArguments().get(1)
                            .toString()).startsWith("site.sms.outbound 127.0.0.1:"));
        }

        @Test
        @DisplayName("닿지 않은 목적지를 쓰임·주소·까닭으로 한 알림에 적는다")
        void reviewAlerts_failures_oneAlertWithItems() throws IOException {
            // Given
            StaticMessageSource messages = new StaticMessageSource();
            messages.addMessage(OutboundProbe.ITEM_KEY, KaslLocales.ADMIN_LOCALE, "{0} {1}({2})");
            messages.addMessage(OutboundProbe.PROBLEM_KEY + "connect", KaslLocales.ADMIN_LOCALE, "연결 거부");
            messages.addMessage("label.mail", KaslLocales.ADMIN_LOCALE, "이메일 서버");
            OutboundProbe probe;
            try (Socket refusing = refusingSocket()) {
                probe = createProbe(null, new OutboundTarget("label.mail", "127.0.0.1", refusing.getLocalPort()));
                probe.probe();
            }

            // When
            List<ReviewAlert> alerts = probe.reviewAlerts(messages);

            // Then
            assertThat(alerts).singleElement()
                    .satisfies(alert -> {
                        assertThat(alert.type()).isEqualTo(OutboundReviewAlertType.UNREACHABLE);
                        assertThat(alert.count()).isEqualTo(1);
                        assertThat(alert.messageArguments().get(1)
                                .toString()).startsWith("이메일 서버 127.0.0.1:")
                                .endsWith("(연결 거부)");
                    });
        }
    }

    @Nested
    @DisplayName("OutboundTarget.of 테스트")
    class TargetOfTest {

        @Test
        @DisplayName("포트가 없는 https 주소는 443이다")
        void of_httpsWithoutPort_is443() {
            // When
            OutboundTarget target = OutboundTarget.of("label.ai", URI.create("https://API.anthropic.com/v1"));

            // Then
            assertThat(target.address()).isEqualTo("api.anthropic.com:443");
        }
    }
}
