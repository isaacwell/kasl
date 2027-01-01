package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/** 결제대행 업체를 지정하지 않고 정기 결제를 제공하지 않는 사이트: 대금이 있는 주문은 결제를 시작하지 않고, 0원 주문은 확인한다. */
@KaslIntegrationTest(classes = CommerceTestApplication.class, properties = {"kasl.commerce.payment.provider=none",
        "kasl.legal.sales.recurring=none", CommercePagesTest.MANIFEST})
class PaymentUnavailableTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private Orders orders;

    @Autowired
    private TestOrderHandler handler;

    @Autowired
    private TestOrderGuard guard;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        CommerceFixtures.cleanUp(clock, mails, handler, guard);
    }

    @Test
    @DisplayName("1원 이상의 주문은 이유를 알리고 결제 시도를 만들지 않으며, 0원 주문은 바로 확인한다")
    void confirm_withoutProvider_refusesPayableAndConfirmsFree() {
        // Given
        AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
        long member = CommerceFixtures.memberId("buyer");
        OrderView payable = orders.place(CommerceFixtures.service(member, 1)
                .build());
        OrderView free = orders.place(CommerceFixtures.service(member, 0)
                .build());

        // When
        String refused = CommerceFixtures.result(buyer, CommerceFixtures.confirm(buyer, payable.orderNumber()));
        String confirmed = CommerceFixtures.result(buyer, CommerceFixtures.confirm(buyer, free.orderNumber()));

        // Then
        assertThat(List.of(refused, confirmed)).containsExactly("409 payment-unavailable", "200");
        assertThat(CommerceFixtures.count("commerce_payment", payable.id())).isZero();
        assertThat(handler.calls()).singleElement()
                .satisfies(call -> assertThat(call.order()
                        .orderNumber()).isEqualTo(free.orderNumber()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/7", "/7/cancel", "/7/price-change"})
    @DisplayName("정기 결제를 제공하지 않는 사이트에서 정기 결제 화면의 주소는 404이고, 주문 화면의 주소는 그대로 열린다")
    void page_recurringNotOffered_isNotFound(String path) throws UnsupportedEncodingException {
        // Given
        AdminBrowser visitor = admins.newBrowser();

        // When
        MockHttpServletResponse subscription = visitor.get("/orders/subscriptions" + path);
        MockHttpServletResponse order = visitor.get("/orders/260101-AAAAAAAAAA");

        // Then
        assertThat(subscription.getStatus()).isEqualTo(404);
        assertThat(subscription.getContentAsString(StandardCharsets.UTF_8))
                .contains("noindex", "kasl-not-found")
                .doesNotContain("정기 결제");
        assertThat(order.getStatus()).isEqualTo(200);
    }
}
