package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import dev.isaacwell.kasl.publishing.internal.PublicExposure;
import java.util.concurrent.atomic.AtomicBoolean;
import tools.jackson.databind.JsonNode;

/**
 * 주문의 확인을 끝내는 경로: 동시에 호출해도 사이트의 처리는 한 번이고, 실패하면 결제의 사실을 남긴 채 다시 처리한다. 관리자의 화면도 여기서 확인한다.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class OrderCompletionTest {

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

    @Autowired
    private OrderCompletion completion;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private OrderStore store;

    private OrderView place(long priceWon) {
        return orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), priceWon)
                .build());
    }

    private OrderStatus statusOf(OrderView order) {
        return orders.find(order.id())
                .orElseThrow()
                .status();
    }

    @Nested
    @DisplayName("completeFree 테스트")
    class CompleteFreeTest {

        @Test
        @DisplayName("0원 주문을 동시에 두 번 확정하면 사이트의 처리는 한 번만 커밋된다")
        void completeFree_concurrently_callsHandlerOnce() {
            // Given
            OrderView order = place(0);

            // When
            List<Object> outcomes = CommerceFixtures.race(new TransactionTemplate(transactionManager),
                    () -> store.lock(order.id()), List.of(
                            () -> completion.completeFree(order.id(), List.of()), () -> completion.completeFree(order
                                    .id(), List.of())));

            // Then
            assertThat(outcomes).containsExactlyInAnyOrder(OrderCompletion.Result.CONFIRMED,
                    OrderCompletion.Result.ALREADY_CONFIRMED);
            assertThat(handler.calls()).hasSize(1);
        }

        @Test
        @DisplayName("결제할 금액이 있는 주문과 무효인 주문은 결제 없이 확정하지 않는다")
        void completeFree_payableOrVoid_isNotConfirmable() {
            // Given
            OrderView payable = place(1_000);
            OrderView ended = orders.place(CommerceFixtures.service(CommerceFixtures.memberId("buyer"), 0)
                    .build());
            orders.voidPending(ended.id(), "취소");

            // When & Then
            assertThat(completion.completeFree(payable.id(), List.of())).isEqualTo(
                    OrderCompletion.Result.NOT_CONFIRMABLE);
            assertThat(completion.completeFree(ended.id(), List.of())).isEqualTo(
                    OrderCompletion.Result.NOT_CONFIRMABLE);
        }
    }

    @Nested
    @DisplayName("completePaid 테스트")
    class CompletePaidTest {

        @Test
        @DisplayName("사이트의 처리가 실패하면 결제는 남고 주문은 확인 전이며, 주기 작업이 다시 처리한다")
        void completePaid_handlerFails_isRetriedByJob() {
            // Given
            OrderView order = place(1_000);
            CommerceFixtures.pay(order);
            handler.failNext(1);

            // When
            OrderCompletion.Result first = completion.completePaid(order.id());
            OrderStatus afterFailure = statusOf(order);
            completion.retryPaidOrders();
            OrderStatus beforeInterval = statusOf(order);
            clock.advance(Duration.ofMinutes(5));
            completion.retryPaidOrders();

            // Then
            assertThat(first).isEqualTo(OrderCompletion.Result.FAILED);
            assertThat(List.of(afterFailure, beforeInterval)).containsOnly(OrderStatus.PENDING);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
            assertThat(orders.find(order.id())
                    .orElseThrow()
                    .paidWon()).isEqualTo(1_000);
            assertThat(CommerceFixtures.audits()).contains("commerce.order.followup-failed");
        }

        @Test
        @DisplayName("환급이 진행 중이거나 결제가 없는 주문은 확인하지 않는다")
        void completePaid_withoutSettledPayment_isNotConfirmable() {
            // Given
            OrderView unpaid = place(1_000);
            OrderView refunding = orders.place(CommerceFixtures.service(CommerceFixtures.memberId("buyer"), 1_000)
                    .build());
            long payment = CommerceFixtures.pay(refunding);
            CommerceFixtures.refund(payment, "REQUESTED", 1_000);

            // When & Then
            assertThat(List.of(completion.completePaid(unpaid.id()), completion.completePaid(refunding.id())))
                    .containsOnly(OrderCompletion.Result.NOT_CONFIRMABLE);
        }

        @Test
        @DisplayName("누구에게나 나가는 응답을 만드는 요청에서 호출해도 사이트의 처리는 그 범위 밖에서 실행되고, 트랜잭션 안의 호출은 거부한다")
        void completePaid_publicRequest_runsOutsideExposure() {
            // Given
            OrderView order = place(1_000);
            CommerceFixtures.pay(order);
            AtomicBoolean exposed = new AtomicBoolean(true);
            handler.during(() -> exposed.set(PublicExposure.active()));

            // When
            assertThatThrownBy(() -> new TransactionTemplate(transactionManager).execute(status -> completion
                    .completePaid(order.id()))).isInstanceOf(IllegalStateException.class);
            PublicExposure.enter();
            try {
                completion.completePaid(order.id());
            } finally {
                PublicExposure.exit();
            }

            // Then
            assertThat(exposed).isFalse();
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        }
    }

    @Nested
    @DisplayName("관리자의 주문 API 테스트")
    class AdminTest {

        @Test
        @DisplayName("처리하지 못한 주문을 목록에서 찾아 다시 처리하고 공급을 기록하면 주문이 끝난다")
        void retryAndSupply_failedOrder_completesOrder() {
            // Given
            OrderView order = place(1_000);
            CommerceFixtures.pay(order);
            handler.failNext(1);
            completion.completePaid(order.id());
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String path = CommerceFixtures.ADMIN_ORDERS + "/" + order.id();

            // When
            JsonNode listed = admin.json(admin.get(CommerceFixtures.ADMIN_ORDERS + "?filter=FOLLOWUP"));
            MockHttpServletResponse alerts = admin.get("/api/admin/dashboard/review-alerts");
            JsonNode before = admin.json(admin.get(path));
            MockHttpServletResponse retried = admin.post(path + "/retry");
            MockHttpServletResponse future = admin.postJson(path + "/supply",
                    "{\"lineSeq\":null,\"at\":\"2999-01-01T00:00:00Z\",\"completed\":true}");
            MockHttpServletResponse supplied = admin.postJson(path + "/supply", "{\"lineSeq\":null,\"at\":\"" + clock
                    .instant() + "\",\"completed\":true}");

            // Then
            assertThat(listed.get("items")
                    .get(0)
                    .get("orderNumber")
                    .asString()).isEqualTo(order.orderNumber());
            assertThat(alerts.getContentAsByteArray()).asString(StandardCharsets.UTF_8)
                    .contains("commerce-order-followup");
            assertThat(before.get("followupFailure")
                    .get("error")
                    .asString()).isEqualTo("IllegalStateException: 사이트의 처리 실패: 구매자 ***");
            assertThat(before.get("actions")
                    .get("retry")
                    .asBoolean()).isTrue();
            assertThat(admin.json(retried)
                    .get("status")
                    .asString()).isEqualTo("CONFIRMED");
            assertThat(future.getStatus()).isEqualTo(400);
            assertThat(admin.json(supplied)
                    .get("status")
                    .asString()).isEqualTo("COMPLETED");
        }

        @Test
        @DisplayName("주문을 조회하는 권한만 있으면 공급을 기록할 수 없고, 목록의 구매자 주소는 일부를 가린다")
        void supply_viewerOnly_isForbidden() {
            // Given
            OrderView order = place(0);
            completion.completeFree(order.id(), List.of());
            AdminBrowser viewer = admins.loginWith("commerce-orders:VIEW");

            // When
            MockHttpServletResponse list = viewer.get(CommerceFixtures.ADMIN_ORDERS);
            MockHttpServletResponse supply = viewer.postJson(CommerceFixtures.ADMIN_ORDERS + "/" + order.id()
                    + "/supply", "{\"lineSeq\":null,\"at\":\"" + clock.instant() + "\",\"completed\":true}");

            // Then
            assertThat(viewer.json(list)
                    .toString()).contains(order.orderNumber())
                    .doesNotContain("buyer@example.com");
            assertThat(supply.getStatus()).isEqualTo(403);
        }
    }
}
