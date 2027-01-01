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
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import java.util.function.Consumer;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/**
 * 구매자의 주문 조회와 확인: 다른 회원의 주문, 확인할 문구, 0원 주문의 확정, 결제 전 사이트의 확인.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class OrderCheckoutTest {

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
    private JdbcClient jdbcClient;

    private OrderView placed(String buyer, long priceWon) {
        return orders.place(CommerceFixtures.service(CommerceFixtures.memberId(buyer), priceWon)
                .build());
    }

    private OrderStatus statusOf(OrderView order) {
        return orders.find(order.id())
                .orElseThrow()
                .status();
    }

    /** 확인 기록, 결제 시도의 수. */
    private static List<Long> recorded(OrderView order) {
        return List.of(CommerceFixtures.count("commerce_order_confirmation", order.id()), CommerceFixtures.count(
                "commerce_payment", order.id()));
    }

    @Nested
    @DisplayName("구매자의 주문 API 테스트")
    class BuyerAccessTest {

        @Test
        @DisplayName("로그인하지 않으면 401이고, 다른 회원의 주문은 없는 주문과 같은 404다")
        void orderApis_otherMember_areNotFound() {
            // Given
            CommerceFixtures.login(admins, mails, "owner");
            AdminBrowser other = CommerceFixtures.login(admins, mails, "other");
            OrderView order = placed("owner", 0);
            String path = CommerceFixtures.ORDERS + "/" + order.orderNumber();
            String body = "{\"confirmed\":[{\"item\":\"order-contents\",\"lineSeq\":null,\"textHash\":\"x\"}]}";

            // When & Then
            assertThat(admins.newBrowser()
                    .get(path)
                    .getStatus()).isEqualTo(401);
            assertThat(List.of(other.get(path)
                    .getStatus(),
                    other.get(path + "/confirmation")
                            .getStatus(),
                    other.get(path + "/payment")
                            .getStatus(),
                    other.get(path + "/contract")
                            .getStatus(),
                    other.postJson(path + "/confirm", body)
                            .getStatus(),
                    other.postJson(path + "/withdrawals", "{\"ground\":\"CHANGE_OF_MIND\"}")
                            .getStatus(),
                    other.get(CommerceFixtures.ORDERS + "/NONE-0")
                            .getStatus()))
                    .containsOnly(404);
            assertThat(other.json(other.get(CommerceFixtures.ORDERS))
                    .get("items")).isEmpty();
            assertThat(statusOf(order)).isEqualTo(OrderStatus.PENDING);
        }

        @Test
        @DisplayName("구매자를 변경해 대체하면 이전 구매자는 새 주문을 조회할 수 없고 새 구매자만 확인할 수 있다")
        void confirm_replacedWithAnotherBuyer_onlyNewBuyerConfirms() {
            // Given
            AdminBrowser before = CommerceFixtures.login(admins, mails, "before");
            AdminBrowser after = CommerceFixtures.login(admins, mails, "after");
            OrderView previous = placed("before", 0);
            OrderView replacement = orders.replace(previous.id(), CommerceFixtures.service(CommerceFixtures.memberId(
                    "after"), 0)
                    .build(), "결제할 사람 변경");
            String path = CommerceFixtures.ORDERS + "/" + replacement.orderNumber();

            // When
            MockHttpServletResponse oldBuyer = before.get(path);
            MockHttpServletResponse oldOrder = before.get(CommerceFixtures.ORDERS + "/" + previous.orderNumber()
                    + "/confirmation");
            MockHttpServletResponse newBuyer = CommerceFixtures.confirm(after, replacement.orderNumber());

            // Then
            assertThat(oldBuyer.getStatus()).isEqualTo(404);
            assertThat(CommerceFixtures.result(before, oldOrder)).isEqualTo("409 order-changed");
            assertThat(before.json(oldOrder)
                    .has("replacedBy")).as("다른 회원의 주문 번호를 알리지 않음")
                    .isFalse();
            assertThat(newBuyer.getStatus()).isEqualTo(200);
            assertThat(statusOf(replacement)).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("구매자의 화면에는 사이트가 관리에 사용하는 참조값과 대상이 없다")
        void get_ownOrder_hidesSiteReferences() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = orders.place(CommerceFixtures.engraved(CommerceFixtures.memberId("buyer"))
                    .siteReference("internal-draft-9")
                    .subject(OrderSubject.of("job", "secret-job-3"))
                    .build());

            // When
            MockHttpServletResponse response = buyer.get(CommerceFixtures.ORDERS + "/" + order.orderNumber());

            // Then
            JsonNode detail = buyer.json(response);
            assertThat(detail.toString()).doesNotContain("internal-draft-9", "secret-job-3", "cup-1");
            assertThat(detail.get("totalWon")
                    .asLong()).isEqualTo(26_000);
            assertThat(detail.get("recipient")
                    .get("address")
                    .asString()).isEqualTo("예시시 예시로 1");
            assertThat(response.getHeader("Cache-Control")).contains("no-store");
        }
    }

    @Nested
    @DisplayName("confirm 테스트")
    class ConfirmTest {

        @Test
        @DisplayName("구매자가 확인하지 않은 항목이 있거나 화면이 표시한 문구가 지금의 문구와 다르면 거부한다")
        void confirm_missingOrChangedNotice_isRejected() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = orders.place(CommerceFixtures.engraved(CommerceFixtures.memberId("buyer"))
                    .build());
            JsonNode page = CommerceFixtures.confirmation(buyer, order.orderNumber());
            String all = CommerceFixtures.confirmed(page);
            String withoutLimit = all.replaceFirst(",\\{\"item\":\"made-to-order\"[^}]*}", "");
            String changed = all.replaceFirst("\"textHash\":\"[0-9a-f]{4}", "\"textHash\":\"zzzz");
            String path = CommerceFixtures.ORDERS + "/" + order.orderNumber() + "/confirm";

            // When
            MockHttpServletResponse missing = buyer.postJson(path, withoutLimit);
            MockHttpServletResponse stale = buyer.postJson(path, changed);

            // Then
            assertThat(withoutLimit).as("확인하지 않은 항목이 있는 요청")
                    .isNotEqualTo(all);
            assertThat(missing.getStatus()).isEqualTo(400);
            assertThat(buyer.json(missing)
                    .toString()).contains("confirmed.made-to-order.1");
            assertThat(CommerceFixtures.result(buyer, stale)).isEqualTo("409 notices-changed");
            assertThat(recorded(order)).containsExactly(0L, 0L);
        }

        @Test
        @DisplayName("결제할 금액이 있는 주문을 확인하면 확인한 문구의 기록과 결제 시도를 남기고 이동할 주소를 돌려준다")
        void confirm_payableOrder_recordsNoticesAndStartsPayment() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = orders.place(CommerceFixtures.engraved(CommerceFixtures.memberId("buyer"))
                    .build());

            // When
            MockHttpServletResponse response = CommerceFixtures.confirm(buyer, order.orderNumber());

            // Then
            assertThat(buyer.json(response)
                    .toString()).matches("\\{\"confirmed\":false,\"launchPath\":"
                            + "\"/api/public/commerce/payments/[A-Za-z0-9_-]{43}/launch\"}");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT item || ' ' || message_key FROM kasl.commerce_order_confirmation ORDER BY id")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list()).containsExactly("order-contents kasl.commerce.notice.order-contents",
                            "minor-notice kasl.commerce.notice.minor",
                            "withdrawal-period kasl.commerce.notice.withdrawal-period",
                            "made-to-order test.commerce.limit",
                            "terms-of-use kasl.commerce.notice.terms-of-use");
            assertThat(CommerceFixtures.count("commerce_payment", order.id())).isEqualTo(1);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.PENDING);
        }

        @Test
        @DisplayName("사이트의 처리가 실패한 0원 주문은 확인 전으로 남고 확인 기록도 남지 않으며, 다시 누르면 확정된다")
        void confirm_freeOrderHandlerFails_staysPending() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = placed("buyer", 0);
            handler.failNext(1);

            // When
            MockHttpServletResponse failed = CommerceFixtures.confirm(buyer, order.orderNumber());
            OrderStatus afterFailure = statusOf(order);
            List<Long> afterFailureRecords = recorded(order);
            MockHttpServletResponse retried = CommerceFixtures.confirm(buyer, order.orderNumber());

            // Then
            assertThat(failed.getStatus()).isEqualTo(409);
            assertThat(afterFailure).isEqualTo(OrderStatus.PENDING);
            assertThat(afterFailureRecords).containsExactly(0L, 0L);
            assertThat(retried.getStatus()).isEqualTo(200);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
            assertThat(handler.calls()).hasSize(1);
        }

        @Test
        @DisplayName("결제를 짧은 시간에 여섯 번 시작하면 제한한다")
        void confirm_sixTimesInAMinute_isLimited() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = placed("buyer", 1_000);
            for (int i = 0; i < 5; i++) {
                assertThat(CommerceFixtures.confirm(buyer, order.orderNumber())
                        .getStatus()).isEqualTo(200);
            }

            // When
            MockHttpServletResponse sixth = CommerceFixtures.confirm(buyer, order.orderNumber());

            // Then
            assertThat(sixth.getStatus()).isEqualTo(429);
        }
    }

    @Nested
    @DisplayName("결제 전 사이트의 확인 테스트")
    class GuardTest {

        @Test
        @DisplayName("사이트가 거부하면 이유를 알리고 확인 기록과 결제 시도를 만들지 않는다. 0원 주문도 같다")
        void confirm_guardRefuses_returnsReasonWithoutRecords() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            guard.behave(context -> OrderGuardResult.refuse("test.commerce.refused", 7));

            for (long price : new long[]{0, 1_000}) {
                OrderView order = placed("buyer", price);

                // When
                MockHttpServletResponse response = CommerceFixtures.confirm(buyer, order.orderNumber());

                // Then
                assertThat(CommerceFixtures.result(buyer, response)).isEqualTo("409 site-refused");
                assertThat(buyer.json(response)
                        .toString()).contains("버전 7이 변경되어 결제할 수 없습니다.");
                assertThat(recorded(order)).containsExactly(0L, 0L);
                assertThat(statusOf(order)).isEqualTo(OrderStatus.PENDING);
            }
            assertThat(CommerceFixtures.audits()).as("거부는 실패가 아님")
                    .doesNotContain("commerce.order.guard-failed");
        }

        @Test
        @DisplayName("사이트의 확인을 통과하면 0원 주문은 바로 확정된다")
        void confirm_guardProceeds_confirmsFreeOrder() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = placed("buyer", 0);
            List<OrderGuardStage> stages = new CopyOnWriteArrayList<>();
            guard.behave(context -> {
                stages.add(context.stage());
                return OrderGuardResult.proceed();
            });

            // When
            MockHttpServletResponse response = CommerceFixtures.confirm(buyer, order.orderNumber());

            // Then
            assertThat(buyer.json(response)
                    .get("confirmed")
                    .asBoolean()).isTrue();
            assertThat(stages).containsExactly(OrderGuardStage.CONFIRM);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("사이트의 확인이 예외, 제한 시간 초과, 쓰기 시도, 주문의 변경으로 끝나면 결제하지 않고 같은 주문은 하루에 한 번만 알린다")
        void confirm_guardFails_isRefusedAndReportedOnce() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "buyer");
            OrderView order = placed("buyer", 0);
            OrderRequest replacement = CommerceFixtures.service(CommerceFixtures.memberId("buyer"), 0)
                    .build();
            List<Consumer<OrderGuardContext>> failures = List.of(context -> {
                throw new IllegalStateException("사이트의 오류 buyer@example.com");
            }, context -> jdbcClient.sql("SELECT pg_sleep(20)")
                    .query((result, rowNumber) -> 0)
                    .list(),
                    context -> jdbcClient.sql("UPDATE kasl.commerce_order SET site_reference = 'x'")
                            .update(),
                    context -> orders.replace(context.order()
                            .id(), replacement, "확인 중 대체"));

            // When & Then
            for (Consumer<OrderGuardContext> failure : failures) {
                guard.behave(context -> {
                    failure.accept(context);
                    return OrderGuardResult.proceed();
                });
                assertThat(CommerceFixtures.result(buyer, CommerceFixtures.confirm(buyer, order.orderNumber())))
                        .isEqualTo("409 site-refused");
            }
            assertThat(recorded(order)).containsExactly(0L, 0L);
            assertThat(statusOf(order)).isEqualTo(OrderStatus.PENDING);
            assertThat(CommerceFixtures.audits()).filteredOn(action -> action.equals("commerce.order.guard-failed"))
                    .hasSize(1);
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT guard_error FROM kasl.commerce_order WHERE id = :id")
                    .param("id", order.id())
                    .query(String.class)
                    .single()).isEqualTo("IllegalStateException: 사이트의 오류 ***");
            guard.reset();
            assertThat(CommerceFixtures.confirm(buyer, order.orderNumber())
                    .getStatus()).isEqualTo(200);
        }
    }
}
