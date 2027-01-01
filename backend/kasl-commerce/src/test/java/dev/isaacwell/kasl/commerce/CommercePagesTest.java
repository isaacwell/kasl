package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** 정기 결제를 제공하는 사이트의 구매자 화면의 첫 HTML. 제공하지 않는 사이트는 {@link PaymentUnavailableTest}가 확인한다. */
@KaslIntegrationTest(classes = CommerceTestApplication.class, properties = CommercePagesTest.MANIFEST)
class CommercePagesTest {

    /** 주문과 정기 결제 화면의 라우트가 모두 있는 프론트의 빌드 결과. 라우트는 사이트의 설정과 관계없이 같다. */
    static final String MANIFEST = "kasl.frontend.manifest=classpath:fixtures/kasl-manifest.json";

    @Autowired
    private AdminTestClient admins;

    @ParameterizedTest
    @ValueSource(strings = {"/orders", "/orders/subscriptions", "/orders/subscriptions/7",
            "/orders/subscriptions/7/cancel", "/orders/subscriptions/7/price-change"})
    @DisplayName("구매자 화면은 로그인하지 않아도 내용이 없고 색인하지 않는 HTML로 열린다")
    void page_recurringOffered_isOpen(String path) throws UnsupportedEncodingException {
        // When
        MockHttpServletResponse response = admins.newBrowser()
                .get(path);

        // Then
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("noindex")
                .doesNotContain("data-kasl-ssr", "kasl-not-found");
    }
}
