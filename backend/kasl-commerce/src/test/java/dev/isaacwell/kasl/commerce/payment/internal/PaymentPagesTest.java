package dev.isaacwell.kasl.commerce.payment.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.isaacwell.kasl.commerce.payment.PaymentBridge;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;

/** 결제창과 등록 창이 함께 사용하는 연결 페이지: 돌아갈 주소는 이 사이트의 경로만 허용하고, 업체의 스크립트에는 이 사이트의 출처를 허용하지 않는다. */
class PaymentPagesTest {

    private static final PaymentBridge BRIDGE = PaymentBridge.builder()
            .script(URI.create("https://pay.example.com/v1/window.js"))
            .localScript("payment-test/bridge.js")
            .build();

    private final PaymentPages pages = new PaymentPages("https://www.example.com", messages(), new KaslLocales("ko",
            List.of("ko", "en")));

    private static StaticMessageSource messages() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        return messages;
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "orders", "//evil.example.com", "https://evil.example.com", "/\\evil.example.com",
            "\\\\evil.example.com", "/\t/evil.example.com", "/orders\r\nSet-Cookie: a=b", "javascript:alert(1)"})
    @DisplayName("이 사이트의 경로가 아닌 값은 전체 주소와 연결 페이지의 돌아갈 주소로 사용할 수 없다")
    void absoluteAndBridge_notSitePath_areRefused(String path) {
        // Given
        MockHttpServletRequest request = new MockHttpServletRequest();

        // When & Then
        assertThatIllegalArgumentException().isThrownBy(() -> pages.absolute(path));
        assertThatIllegalArgumentException().isThrownBy(() -> pages.bridge(request, Locale.KOREAN, path, "fake", BRIDGE,
                PaymentLaunch.bridge(Map.of())));
    }

    @Test
    @DisplayName("지정한 경로로 돌아가는 링크를 연결 페이지에 표시하고, CSP에는 이 사이트의 연결 스크립트와 아이콘의 주소만 허용한다")
    void bridge_sitePath_linksBackAndAllowsOnlyBridgeScript() {
        // When
        String body = pages.bridge(new MockHttpServletRequest(), Locale.ENGLISH, "/orders/subscriptions/7", "fake",
                BRIDGE, PaymentLaunch.bridge(Map.of("title", "\"><script>")))
                .getBody();
        String policy = PaymentPages.policy(BRIDGE, "https://www.example.com/api/public/commerce/payment-scripts/fake",
                "https://www.example.com/favicon.svg");

        // Then
        assertThat(pages.absolute("/orders/subscriptions/7")).hasToString(
                "https://www.example.com/orders/subscriptions/7");
        assertThat(body).contains("<html lang=\"en\">", "<a href=\"/orders/subscriptions/7\">",
                "<link rel=\"icon\" href=\"/favicon.svg\"",
                "data-title=\"&quot;&gt;&lt;script&gt;\"");
        assertThat(policy).contains("default-src 'none'", "script-src https://pay.example.com",
                "img-src https://www.example.com/favicon.svg;", "connect-src 'none'", "frame-ancestors 'none'")
                .doesNotContain("'self'", "'unsafe-inline'");
    }
}
