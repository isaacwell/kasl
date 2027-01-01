package org.example.demo.shop;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.OrderGuardStage;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.commerce.WithdrawalAcceptance;
import dev.isaacwell.kasl.commerce.Withdrawals;
import dev.isaacwell.kasl.member.MemberPurgeInspector;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.locks.LockSupport;
import org.example.demo.DemoApplication;
import org.example.demo.DemoMembers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/** 상점 견본: 상품마다 주문을 만들고, 모의 결제로 결제하고, 이용 권한을 받는 과정. 회원과 관리자는 실제 API로 로그인한다. */
@KaslIntegrationTest(classes = DemoApplication.class, properties = "spring.profiles.active=" + ShopFeature.SELLING)
class ShopTest {

    private static final String ORDERS = ShopMemberController.BASE + "/orders";

    private static final String QUOTES = ShopMemberController.BASE + "/quotes";

    private static final String ENTITLEMENTS = ShopMemberController.BASE + "/entitlements";

    private static final String COMMERCE = "/api/member/commerce/orders/";

    private static final String RECIPIENT = "\"recipient\":{\"name\":\"홍길동\",\"phone\":\"010-0000-0000\",\"address\":\"데모시 중앙로 1\"}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Orders orders;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private ShopOrderTrials trials;

    @BeforeEach
    void resetSharedTestState() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
        trials.takeFailure();
        for (OrderGuardStage stage : OrderGuardStage.values()) {
            trials.takeRefusal(stage);
        }
        admins.enforceRequiredDocuments();
        LogLeakMarkers.register("010-0000-0000", "데모시 중앙로 1");
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private AdminBrowser member() {
        return DemoMembers.create(admins, mails, "shop");
    }

    private AdminBrowser admin() {
        return admins.loginWith("shop-quote:VIEW", "shop-quote:UPDATE", "shop-trial:VIEW", "shop-trial:UPDATE");
    }

    /** 주문하고 만들어진 주문을 돌려준다. */
    private OrderView order(AdminBrowser member, String body) {
        MockHttpServletResponse response = member.postJson(ORDERS, body);
        assertThat(response.getStatus()).as("주문의 응답")
                .isEqualTo(201);
        String path = member.json(response)
                .get("confirmationPath")
                .asString();
        String number = path.replaceAll(".*/orders/([^/]+)/confirm", "$1");
        return orders.findByNumber(number)
                .orElseThrow();
    }

    /** 주문 확인 화면의 문구에 모두 동의하고 확인한다. */
    private static MockHttpServletResponse confirm(AdminBrowser member, String orderNumber) {
        JsonNode page = member.json(member.get(COMMERCE + orderNumber + "/confirmation"));
        List<String> confirmed = new ArrayList<>();
        for (JsonNode notice : page.get("notices")) {
            confirmed.add("{\"item\":" + notice.get("item") + ",\"lineSeq\":" + notice.get("lineSeq") + ",\"textHash\":"
                    + notice.get("textHash") + "}");
        }
        return member.postJson(COMMERCE + orderNumber + "/confirm", "{\"confirmed\":[" + String.join(",", confirmed)
                + "]}");
    }

    private static String location(MockHttpServletResponse response) {
        URI location = URI.create(Objects.requireNonNull(response.getHeader("Location")));
        return location.getRawPath() + (location.getRawQuery() == null ? "" : "?" + location.getRawQuery());
    }

    /** 주문을 확인하고 모의 결제창에서 승인한 뒤 돌아온다. */
    private static void pay(AdminBrowser member, String orderNumber) {
        pay(member, orderNumber, "approve");
    }

    /** 모의 결제창이나 결제 수단 등록 창에서 결과를 선택하고 돌아온다. */
    private static void pay(AdminBrowser member, String orderNumber, String scenario) {
        String launch = member.json(confirm(member, orderNumber))
                .get("launchPath")
                .asString();
        String window = location(member.get(launch));
        MockHttpServletResponse chosen = member.performWithoutCsrf(MockMvcRequestBuilders.post(window)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("scenario", scenario)
                .param("installments", "0")
                .param("delay", "0")
                .param("nextRefund", "NORMAL"));
        member.performWithoutCsrf(MockMvcRequestBuilders.get(URI.create(location(chosen))));
    }

    private String status(OrderView order) {
        return orders.find(order.id())
                .orElseThrow()
                .status()
                .name();
    }

    /** 환급은 수락한 요청 밖에서 처리한다. 끝나기 전에 다음 테스트가 DB를 비우면 잠금이 충돌한다. */
    private static void awaitRefund(long orderId) {
        Instant limit = Instant.now()
                .plusSeconds(20);
        while (superuser().sql("""
                SELECT count(*) FROM kasl.commerce_refund
                 WHERE order_id = :order AND status = 'SUCCEEDED' AND applied_at IS NOT NULL
                """)
                .param("order", orderId)
                .query(Long.class)
                .single() == 0) {
            assertThat(Instant.now()).as("환급이 끝나기를 기다린 시각")
                    .isBefore(limit);
            LockSupport.parkNanos(20_000_000);
        }
    }

    @Nested
    @DisplayName("상품 테스트")
    class ProductTest {

        @Test
        @DisplayName("상품을 모두 진열하고, 정기 결제 상품에는 결제하는 주기가 있다")
        void list_products_haveCycleWhenRecurring() {
            // When
            AdminBrowser visitor = admins.newBrowser();
            JsonNode products = visitor.json(visitor.get(ShopPublicController.BASE));

            // Then
            assertThat(products).extracting(product -> product.get("id")
                    .asString())
                    .containsExactly("mug", "engraved-mug", "ebook", "free-guide", "custom-work", "monthly-pass",
                            "yearly-pass");
            assertThat(products).filteredOn(product -> !product.get("cycle")
                    .isNull())
                    .extracting(product -> product.get("cycle")
                            .asString())
                    .containsExactly("MONTH", "YEAR");
        }

        @ParameterizedTest
        @EnumSource
        @DisplayName("진열한 상품은 한국어와 영어로 상세를 보여 주고, 문구 키가 그대로 표시되지 않는다")
        void get_product_hasTextsInBothLanguages(ShopProduct product) {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            List<String> details = List.of("ko", "en")
                    .stream()
                    .map(language -> visitor.json(visitor.perform(MockMvcRequestBuilders.get(ShopPublicController.BASE
                            + "/" + product.id())
                            .param("locale", language)))
                            .toString())
                    .toList();

            // Then
            assertThat(details).allSatisfy(detail -> assertThat(detail).doesNotContain("site.shop."));
            assertThat(details.get(0)).isNotEqualTo(details.get(1));
        }
    }

    @Nested
    @DisplayName("주문 테스트")
    class OrderTest {

        @Test
        @DisplayName("머그컵은 상품의 금액과 배송비로 주문이 만들어지고, 모의 결제에서 승인하면 확정된다")
        void order_mug_isConfirmedAfterPayment() {
            // Given
            AdminBrowser member = member();

            // When
            OrderView order = order(member, "{\"product\":\"mug\",\"quantity\":2," + RECIPIENT + "}");
            pay(member, order.orderNumber());

            // Then
            assertThat(order.totalWon()).isEqualTo(27_000);
            assertThat(order.returnCost()).hasValueSatisfying(cost -> assertThat(cost.kind()).isEqualTo(
                    ReturnCost.Kind.BUYER_AMOUNT));
            assertThat(status(order)).isEqualTo("CONFIRMED");
            assertThat(member.json(member.get(ENTITLEMENTS))).isEmpty();
        }

        @Test
        @DisplayName("머그컵과 전자책을 한 주문에 담으면 상품마다 수량과 청약철회 조건을 기록하고, 이용 권한은 전자책에만 부여한다")
        void order_mugWithEbook_hasTwoLines() {
            // Given
            AdminBrowser member = member();

            // When
            OrderView order = order(member,
                    "{\"product\":\"mug\",\"quantity\":2,\"companions\":[\"ebook\"]," + RECIPIENT
                            + "}");
            pay(member, order.orderNumber());

            // Then
            assertThat(order.totalWon()).isEqualTo(36_000);
            assertThat(order.lines()).extracting(line -> line.siteItemReference()
                    .orElseThrow() + " " + line.quantity())
                    .containsExactly("mug 2", "ebook 1");
            assertThat(member.json(member.get(ENTITLEMENTS))).hasSize(1);
        }

        @ParameterizedTest
        @CsvSource(delimiter = '|', value = {
                "{\"product\":\"mug\",\"quantity\":1}|400",
                "{\"product\":\"ebook\",\"quantity\":1,\"priceWon\":1}|400",
                "{\"product\":\"mug\",\"quantity\":11,\"recipient\":{\"name\":\"a\",\"phone\":\"1\",\"address\":\"b\"}}|400",
                "{\"product\":\"engraved-mug\",\"quantity\":1,\"recipient\":{\"name\":\"a\",\"phone\":\"1\",\"address\":\"b\"}}|400",
                "{\"product\":\"ebook\",\"quantity\":2}|400",
                "{\"product\":\"ebook\",\"quantity\":1,\"companions\":[\"mug\"]}|400",
                "{\"product\":\"custom-work\",\"quantity\":1}|409",
                "{\"product\":\"none\",\"quantity\":1}|404"})
        @DisplayName("받는 사람이나 새길 이름이 없거나, 수량이 많거나, 금액을 보내거나, 함께 주문할 수 없는 상품을 추가했거나, 바로 주문할 수 없는 상품이면 주문을 만들지 않는다")
        void order_invalid_isRejected(String body, int expected) {
            // Given
            AdminBrowser member = member();

            // When
            int status = member.postJson(ORDERS, body)
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(expected);
            assertThat(superuser().sql("SELECT count(*) FROM kasl.commerce_order")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("로그인하지 않은 방문자는 주문할 수 없다")
        void order_visitor_isUnauthorized() {
            // When
            int status = admins.newBrowser()
                    .postJson(ORDERS, "{\"product\":\"free-guide\",\"quantity\":1}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(401);
        }

        @Test
        @DisplayName("이름을 새긴 머그컵은 청약철회의 제한에 별도로 동의받고, 새길 이름을 주문의 옵션에 기록한다")
        void order_engravedMug_asksForSeparateConsent() {
            // Given
            AdminBrowser member = member();

            // When
            OrderView order = order(member, "{\"product\":\"engraved-mug\",\"quantity\":1,\"engraving\":\" 데모 \","
                    + RECIPIENT + "}");
            JsonNode page = member.json(member.get(COMMERCE + order.orderNumber() + "/confirmation"));

            // Then
            assertThat(order.lines()
                    .getFirst()
                    .option()).contains("새길 이름: 데모");
            assertThat(page.get("notices")
                    .toString()).contains("마음이 바뀌어도 청약철회를 할 수 없습니다");
        }

        @Test
        @DisplayName("무료 자료는 결제 없이 확인만으로 확정되고, 이용 권한을 받아 열람하면 공급이 끝난 것으로 기록한다")
        void order_freeGuide_isReadWithoutPayment() {
            // Given
            AdminBrowser member = member();
            OrderView order = order(member, "{\"product\":\"free-guide\",\"quantity\":1}");

            // When
            JsonNode confirmed = member.json(confirm(member, order.orderNumber()));
            JsonNode owned = member.json(member.get(ENTITLEMENTS));
            MockHttpServletResponse opened = member.postJson(ENTITLEMENTS + "/" + owned.get(0)
                    .get("id")
                    .asLong() + "/open", "{}");

            // Then
            assertThat(confirmed.get("launchPath")
                    .isNull()).isTrue();
            assertThat(opened.getStatus()).isEqualTo(200);
            assertThat(status(order)).isEqualTo("COMPLETED");
        }

        @Test
        @DisplayName("월간 이용권은 정기 결제의 주문으로 만들어진다")
        void order_monthlyPass_isRecurring() {
            // Given
            AdminBrowser member = member();

            // When
            OrderView order = order(member, "{\"product\":\"monthly-pass\",\"quantity\":1}");

            // Then
            assertThat(order.recurring()).isPresent();
            assertThat(order.totalWon()).isEqualTo(9_900);
        }
    }

    @Nested
    @DisplayName("이용 권한 테스트")
    class EntitlementTest {

        @Test
        @DisplayName("월간 이용권은 다음 회차를 결제해도 내 콘텐츠에 마지막 회차의 것 하나만 표시한다")
        void list_passAfterNextCycle_showsLatestOnly() {
            // Given
            AdminBrowser member = member();
            OrderView order = order(member, "{\"product\":\"monthly-pass\",\"quantity\":1}");
            pay(member, order.orderNumber(), "enroll");
            long first = member.json(member.get(ENTITLEMENTS))
                    .get(0)
                    .get("id")
                    .asLong();
            long subscription = orders.find(order.id())
                    .flatMap(OrderView::subscriptionId)
                    .orElseThrow();

            // When
            int charged = admins.loginWith("commerce-subscriptions:VIEW", "commerce-subscriptions:UPDATE")
                    .postJson("/api/admin/commerce/subscriptions/" + subscription + "/charge-now", "{}")
                    .getStatus();
            JsonNode mine = member.json(member.get(ENTITLEMENTS));

            // Then
            assertThat(charged).isEqualTo(200);
            assertThat(mine).hasSize(1);
            assertThat(mine.get(0)
                    .get("id")
                    .asLong()).isGreaterThan(first);
        }

        @Test
        @DisplayName("전자책은 열람하기 전에 청약철회를 신청하면 처리하는 동안 열람할 수 없고, 다른 회원의 이용 권한은 열람할 수 없다")
        void open_ebookWithWithdrawal_isRejected() {
            // Given
            AdminBrowser member = member();
            OrderView order = order(member, "{\"product\":\"ebook\",\"quantity\":1}");
            pay(member, order.orderNumber());
            long id = member.json(member.get(ENTITLEMENTS))
                    .get(0)
                    .get("id")
                    .asLong();
            AdminBrowser other = DemoMembers.create(admins, mails, "other");

            // When
            int requested = member.postJson(COMMERCE + order.orderNumber() + "/withdrawals",
                    "{\"ground\":\"CHANGE_OF_MIND\"}")
                    .getStatus();
            int own = member.postJson(ENTITLEMENTS + "/" + id + "/open", "{}")
                    .getStatus();
            int others = other.postJson(ENTITLEMENTS + "/" + id + "/open", "{}")
                    .getStatus();

            // Then
            assertThat(List.of(requested, own, others)).containsExactly(201, 409, 404);
        }

        @ParameterizedTest
        @CsvSource({"1, 2, 24000, 200, 1", "2, 1, 9000, 409, 0"})
        @DisplayName("머그컵(1)과 전자책(2) 가운데 하나만 청약철회하면 그 상품만 제공을 중단하고, 나머지 상품은 신청을 처리하는 동안에도 수락한 뒤에도 제공한다")
        void withdraw_oneOfTwoProducts_keepsTheOther(int lineSeq, int quantity, long refundWon, int openWhileRequested,
                int remaining) {
            // Given
            AdminBrowser member = member();
            OrderView order = order(member,
                    "{\"product\":\"mug\",\"quantity\":2,\"companions\":[\"ebook\"]," + RECIPIENT
                            + "}");
            pay(member, order.orderNumber());
            long id = member.json(member.get(ENTITLEMENTS))
                    .get(0)
                    .get("id")
                    .asLong();

            // When
            member.postJson(COMMERCE + order.orderNumber() + "/withdrawals",
                    "{\"ground\":\"CHANGE_OF_MIND\",\"items\":[{\"lineSeq\":" + lineSeq + ",\"quantity\":" + quantity
                            + "}]}");
            int opened = member.postJson(ENTITLEMENTS + "/" + id + "/open", "{}")
                    .getStatus();
            withdrawals.accept(withdrawals.findOpen(order.id())
                    .getFirst()
                    .id(), WithdrawalAcceptance.whole(refundWon));
            awaitRefund(order.id());

            // Then
            assertThat(opened).isEqualTo(openWhileRequested);
            assertThat(member.json(member.get(ENTITLEMENTS))).hasSize(remaining);
        }

        @Test
        @DisplayName("회원이 탈퇴하면 견적 요청과 이용 권한을 함께 삭제한다")
        void withdraw_removesShopRows() {
            // Given
            AdminBrowser member = member();
            confirm(member, order(member, "{\"product\":\"free-guide\",\"quantity\":1}").orderNumber());
            member.postJson(QUOTES, "{\"work\":\"BANNER\",\"quantity\":1}");
            long id = superuser().sql("SELECT id FROM kasl.member")
                    .query(Long.class)
                    .single();

            // When
            int status = member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":\"" + DemoMembers.PASSWORD
                    + "\",\"contentChoice\":\"DELETE\"}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(204);
            assertThat(new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource()).remainingRows(id)).isEmpty();
        }
    }

    @Nested
    @DisplayName("맞춤 견적 테스트")
    class QuoteTest {

        private long request(AdminBrowser member) {
            assertThat(member.postJson(QUOTES, "{\"work\":\"BOOKLET\",\"quantity\":3}")
                    .getStatus()).isEqualTo(204);
            return superuser().sql("SELECT id FROM site.shop_quote")
                    .query(Long.class)
                    .single();
        }

        private static String price(long id) {
            return ShopQuoteAdminController.BASE + "/" + id + "/price";
        }

        @Test
        @DisplayName("관리자가 확정한 금액을 구매자가 확인하기 전에 변경하면 이유를 남기고 새 주문으로 대체한다")
        void price_changedBeforeConfirmation_replacesOrder() {
            // Given
            AdminBrowser member = member();
            long id = request(member);
            AdminBrowser admin = admin();

            // When
            admin.putJson(price(id), "{\"totalWon\":50000}");
            int withoutReason = admin.putJson(price(id), "{\"totalWon\":40000}")
                    .getStatus();
            JsonNode quote = admin.json(admin.putJson(price(id), "{\"totalWon\":40000,\"reason\":\"수량을 다시 확인함\"}"));

            // Then
            assertThat(withoutReason).isEqualTo(400);
            assertThat(quote.get("orders")).extracting(order -> order.get("status")
                    .asString() + " "
                    + order.get("totalWon")
                            .asLong())
                    .containsExactly("PENDING 40000", "VOID 50000");
        }

        @Test
        @DisplayName("구매자가 결제한 뒤에는 금액을 변경할 수 없다")
        void price_afterPayment_isRejected() {
            // Given
            AdminBrowser member = member();
            long id = request(member);
            AdminBrowser admin = admin();
            JsonNode quote = admin.json(admin.putJson(price(id), "{\"totalWon\":50000}"));
            pay(member, quote.get("orders")
                    .get(0)
                    .get("orderNumber")
                    .asString());

            // When
            int status = admin.putJson(price(id), "{\"totalWon\":40000,\"reason\":\"변경\"}")
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(409);
        }

        @Test
        @DisplayName("확정한 금액의 결제 기한이 지나면 같은 요청에 다시 금액을 확정할 수 있다")
        void price_afterExpiry_placesNewOrder() {
            // Given
            AdminBrowser member = member();
            long id = request(member);
            admin().putJson(price(id), "{\"totalWon\":50000}");
            long order = superuser().sql("SELECT id FROM kasl.commerce_order")
                    .query(Long.class)
                    .single();
            orders.voidPending(order, "결제 기한 경과");
            clock.advance(Duration.ofMinutes(1));

            // When
            AdminBrowser admin = admin();
            JsonNode quote = admin.json(admin.putJson(price(id), "{\"totalWon\":60000}"));

            // Then
            assertThat(quote.get("orders")).hasSize(2);
        }
    }

    @Nested
    @DisplayName("주문 처리 예약 테스트")
    class TrialTest {

        /** 예약을 저장한다. 저장하지 못하면 이어지는 확인이 의미가 없으므로 여기서 실패한다. */
        private void reserve(AdminBrowser admin, String trial) {
            assertThat(admin.putJson(ShopTrialAdminController.BASE, trial)
                    .getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("다음 한 번의 거부를 예약하면 그 주문만 이유를 알리고 거부하고, 다시 확인하면 진행한다")
        void refuse_nextConfirmation_onlyOnce() {
            // Given
            AdminBrowser member = member();
            OrderView order = order(member, "{\"product\":\"free-guide\",\"quantity\":1}");
            reserve(admin(), "{\"failNextConfirmation\":false,\"refuseNextAt\":\"CONFIRM\"}");

            // When
            MockHttpServletResponse refused = confirm(member, order.orderNumber());
            MockHttpServletResponse accepted = confirm(member, order.orderNumber());

            // Then
            assertThat(refused.getStatus()).isEqualTo(409);
            assertThat(member.json(refused)
                    .toString()).contains("site-refused", "지금은 이 주문을 진행할 수 없습니다");
            assertThat(accepted.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("다음 한 번의 실패를 예약하면 결제한 사실은 남고 주문과 이용 권한은 확정되지 않는다")
        void fail_nextConfirmation_keepsPaymentOnly() {
            // Given
            AdminBrowser member = member();
            OrderView order = order(member, "{\"product\":\"ebook\",\"quantity\":1}");
            AdminBrowser admin = admin();
            reserve(admin, "{\"failNextConfirmation\":true,\"refuseNextAt\":null}");

            // When
            pay(member, order.orderNumber());

            // Then
            OrderView after = orders.find(order.id())
                    .orElseThrow();
            assertThat(after.status()
                    .name()).isEqualTo("PENDING");
            assertThat(after.paidWon()).isEqualTo(9_000);
            assertThat(member.json(member.get(ENTITLEMENTS))).isEmpty();
            assertThat(admin.json(admin.get(ShopTrialAdminController.BASE))
                    .get("failNextConfirmation")
                    .asBoolean()).isFalse();
        }
    }
}
