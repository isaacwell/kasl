package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.alerts;
import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.WithdrawalOperations;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalDelivery;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 청약철회의 접수와 신청 취소: 사이트의 처리와 관계없이 남고, 사이트에는 한 번만 순서대로 전달된다. */
@WithdrawalIntegrationTest
class WithdrawalRequestTest {

    private static final String ADMIN = "/api/admin/commerce/withdrawals";

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private WithdrawalOperations screens;

    @Autowired
    private WithdrawalDelivery delivery;

    @Autowired
    private OrderStore store;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        shop.reset();
    }

    private OrderView paid() {
        return shop.payments()
                .paid(10_000)
                .order();
    }

    @Test
    @DisplayName("사이트의 처리가 실패해도 접수가 남고 구매자에게 알리며, 기한과 전달 실패를 관리자에게 알린다")
    void request_handlerFails_staysReceivedAndAlerts() {
        // Given
        OrderView order = paid();
        shop.recorder()
                .failNext(1);

        // When
        WithdrawalView received = withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));

        // Then
        assertThat(withdrawals.findOpen(order.id())).extracting(WithdrawalView::id)
                .containsExactly(received.id());
        assertThat(received.refundDueOn()).contains(LocalDate.of(2026, 1, 5));
        assertThat(shop.recorder()
                .calls()).isEmpty();
        assertThat(alerts(admins.loginAsSuperAdmin())).contains("commerce-withdrawal-due",
                "commerce-withdrawal-delivery");
        assertThat(CommerceFixtures.audits()).contains("commerce.withdrawal.request",
                "commerce.withdrawal.delivery-failed");
        assertThat(shop.mailsToBuyer()
                .getLast()
                .text()).contains("판매자가 접수했습니다", "2026. 1. 5.", "단순 변심");
    }

    @Test
    @DisplayName("주기 작업이 동시에 다시 전달해도 사이트의 처리는 한 번만 호출된다")
    void retry_concurrently_deliversOnce() {
        // Given
        OrderView order = paid();
        shop.recorder()
                .failNext(1);
        withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));
        clock.advance(Duration.ofMinutes(10));

        // When
        CommerceFixtures.race(shop.payments()
                .transaction(), () -> store.lock(order.id()), List.of(this::retry, this::retry));
        delivery.retry();

        // Then
        assertThat(shop.recorder()
                .calls()).containsExactly("requested");
    }

    private Boolean retry() {
        delivery.retry();
        return Boolean.TRUE;
    }

    @Test
    @DisplayName("접수를 전달하기 전에 처리하면 접수를 먼저 전달하고 결과를 전달한다")
    void accept_beforeDelivery_deliversRequestFirst() {
        // Given
        OrderView accepted = paid();
        OrderView rejected = shop.paidGoods(10_000)
                .order();
        shop.supply(rejected);
        shop.recorder()
                .failNext(2);
        WithdrawalView one = withdrawals.request(request(accepted, WithdrawalGround.CHANGE_OF_MIND));
        WithdrawalView other = withdrawals.request(request(rejected, WithdrawalGround.CHANGE_OF_MIND));

        // When
        withdrawals.accept(one.id(), WithdrawalAcceptance.whole(10_000));
        withdrawals.reject(other.id(), WithdrawalRejection.of(WithdrawalRejectionBasis.DAMAGED_BY_BUYER, "컵이 깨짐"));

        // Then
        assertThat(shop.recorder()
                .calls()).containsExactly("requested", "accepted", "requested", "rejected");
        // 수락한 신청의 환급은 커밋 뒤 다른 스레드가 요청하므로, 환급을 알리는 메일이 거절을 알리는 메일보다 늦게 도착할 수 있다
        assertThat(shop.mailsToBuyer()).filteredOn(mail -> mail.subject()
                .contains("거절"))
                .singleElement()
                .satisfies(mail -> assertThat(mail.text()).contains("컵이 깨짐", "1372"));
    }

    @Test
    @DisplayName("같은 주문을 동시에 신청하면 하나만 접수되고 나머지는 이미 접수된 신청을 안내받는다")
    void request_concurrently_receivesOne() {
        // Given
        OrderView order = paid();

        // When
        List<Object> outcomes = CommerceFixtures.race(shop.payments()
                .transaction(), () -> store.lock(order.id()),
                List.of(() -> withdrawals.request(request(order,
                        WithdrawalGround.CHANGE_OF_MIND)), () -> withdrawals.request(
                                request(order,
                                        WithdrawalGround.CHANGE_OF_MIND))));

        // Then
        assertThat(outcomes).filteredOn(WithdrawalView.class::isInstance)
                .hasSize(1);
        assertThat(outcomes).filteredOn(ConflictException.class::isInstance)
                .singleElement()
                .satisfies(thrown -> PaymentTestSupport.assertCode(thrown, "withdrawal-already-requested-due"));
        assertThat(CommerceFixtures.count("commerce_withdrawal", order.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("처리하는 중인 신청만 조회되고, 거절된 뒤에는 다시 신청할 수 있다")
    void findOpen_afterDecision_isEmpty() {
        // Given
        OrderView order = shop.paidGoods(10_000)
                .order();
        shop.supply(order);
        WithdrawalView first = withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));
        int before = withdrawals.findOpen(order.id())
                .size();

        // When
        withdrawals.reject(first.id(), WithdrawalRejection.of(WithdrawalRejectionBasis.DAMAGED_BY_BUYER, "컵이 깨짐"));
        int after = withdrawals.findOpen(order.id())
                .size();
        withdrawals.request(request(order, WithdrawalGround.NOT_AS_AGREED));

        // Then
        assertThat(List.of(before, after)).containsExactly(1, 0);
        assertThat(withdrawals.findOpen(order.id())).extracting(view -> (Object) view.ground())
                .containsExactly(WithdrawalGround.NOT_AS_AGREED);
    }

    @Test
    @DisplayName("되돌릴 수 있는 트랜잭션 안에서는 접수하지 않고, 확인 전의 주문과 미래의 날짜는 거부한다")
    void request_invalidState_isRejected() {
        // Given
        OrderView pending = shop.payments()
                .place(10_000);
        OrderView order = paid();

        // When & Then
        assertThatThrownBy(() -> shop.payments()
                .transaction()
                .execute(status -> withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> withdrawals.request(request(pending, WithdrawalGround.CHANGE_OF_MIND))).satisfies(
                thrown -> PaymentTestSupport.assertCode(thrown, "withdrawal-order-status"));
        assertThatThrownBy(() -> withdrawals.request(WithdrawalRequest.builder(order.id(),
                WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.POST)
                .declaredOn(KstTime.today(clock)
                        .plusDays(1))
                .build())).isInstanceOf(InvalidInputException.class);
        assertThat(CommerceFixtures.count("commerce_withdrawal", order.id())).isZero();
    }

    @Test
    @DisplayName("구매자의 신청 취소는 사이트의 처리가 실패해도 커밋되고, 접수와 취소가 순서대로 전달된다")
    void cancel_handlerFails_isCommittedAndDeliveredLater() {
        // Given
        AdminBrowser buyer = CommerceFixtures.login(admins, mails, "canceller");
        OrderView order = shop.pay(CommerceFixtures.service(CommerceFixtures.memberId("canceller"), 10_000))
                .order();
        shop.recorder()
                .failNext(3);

        // When
        MockHttpServletResponse requested = buyer.postJson(CommerceFixtures.ORDERS + "/" + order.orderNumber()
                + "/withdrawals", "{\"ground\":\"CHANGE_OF_MIND\",\"knownOn\":null,\"detail\":\"다시 생각했어요\"}");
        long id = buyer.json(requested)
                .get("id")
                .asLong();
        MockHttpServletResponse cancelled = buyer.postJson("/api/member/commerce/withdrawals/" + id + "/cancel", "{}");
        List<String> beforeRetry = shop.recorder()
                .calls();
        for (int i = 0; i < 3; i++) {
            clock.advance(Duration.ofHours(7));
            delivery.retry();
        }

        // Then
        assertThat(List.of(requested.getStatus(), cancelled.getStatus())).containsExactly(201, 200);
        assertThat(buyer.json(cancelled)
                .get("status")
                .asString()).isEqualTo("CANCELLED_BY_BUYER");
        assertThat(beforeRetry).isEmpty();
        assertThat(shop.recorder()
                .calls()).containsExactly("requested", "cancelled");
        assertThat(withdrawals.findOpen(order.id())).isEmpty();
        assertThat(shop.status(order)).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("다른 회원의 주문과 신청은 없는 것과 같고, 기간이 지난 주문은 화면에서 신청할 수 없지만 관리자는 등록할 수 있다")
    void request_othersOrderOrPassedPeriod_isRefusedOnScreen() {
        // Given
        shop.enterSeller();
        AdminBrowser buyer = CommerceFixtures.login(admins, mails, "owner");
        long owner = CommerceFixtures.memberId("owner");
        OrderView others = paid();
        WithdrawalView othersRequest = withdrawals.request(request(others, WithdrawalGround.CHANGE_OF_MIND));
        OrderView order = shop.pay(WithdrawalTestSupport.Shop.goods(owner, 10_000))
                .order();
        shop.supply(order);
        shop.sendMails();
        String path = CommerceFixtures.ORDERS + "/%s/withdrawals";
        String body = "{\"ground\":\"CHANGE_OF_MIND\",\"knownOn\":null,\"detail\":null}";

        // When
        int notOwn = buyer.postJson(path.formatted(others.orderNumber()), body)
                .getStatus();
        int cancelNotOwn = buyer.postJson("/api/member/commerce/withdrawals/" + othersRequest.id() + "/cancel", "{}")
                .getStatus();
        clock.advance(Duration.ofDays(20));
        assertThatThrownBy(() -> screens.requestByBuyer(owner, WithdrawalRequest.builder(order.id(),
                WithdrawalGround.CHANGE_OF_MIND, WithdrawalChannel.SCREEN)
                .build())).satisfies(thrown -> PaymentTestSupport.assertCode(thrown, "withdrawal-period-passed"));
        WithdrawalView registered = withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));

        // Then
        assertThat(List.of(notOwn, cancelNotOwn)).containsOnly(404);
        assertThat(registered.status()).isEqualTo(WithdrawalStatus.REQUESTED);
    }

    @Test
    @DisplayName("관리자가 화면 밖의 신청을 등록하면 사이트에 전달되고, 조회 권한만으로는 등록과 처리를 할 수 없다")
    void register_outsideScreen_isDelivered() {
        // Given
        OrderView order = paid();
        String body = "{\"orderId\":" + order.id()
                + ",\"ground\":\"NOT_AS_AGREED\",\"channel\":\"PHONE\",\"declaredOn\":\""
                + KstTime.today(clock) + "\",\"detail\":\"설명과 다르다고 전화로 알림\"}";
        AdminBrowser viewer = admins.loginWith("commerce-refunds:VIEW");
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();

        // When
        int denied = viewer.postJson(ADMIN, body)
                .getStatus();
        MockHttpServletResponse registered = admin.postJson(ADMIN, body);
        JsonNode detail = admin.json(registered);
        long id = detail.get("summary")
                .get("id")
                .asLong();
        List<Integer> deniedDecisions = List.of(viewer.reauthenticate()
                .postJson(ADMIN + "/" + id + "/accept", "{\"refundWon\":10000}")
                .getStatus(),
                viewer.postJson(ADMIN + "/" + id + "/reject",
                        "{\"rejections\":[{\"lineSeq\":1,\"basis\":\"PERIOD_PASSED\",\"reason\":\"지남\"}]}")
                        .getStatus());
        MockHttpServletResponse emptyReason = admin.postJson(ADMIN + "/" + id + "/reject",
                "{\"rejections\":[{\"lineSeq\":1,\"basis\":\"PERIOD_PASSED\",\"reason\":\" \"}]}");
        MockHttpServletResponse refused = admin.postJson(ADMIN + "/" + id + "/reject",
                "{\"rejections\":[{\"lineSeq\":1,\"basis\":\"AS_AGREED\",\"reason\":\"설명과 같음\"}]}");

        // Then
        assertThat(denied).isEqualTo(403);
        assertThat(registered.getStatus()).as(detail.toString())
                .isLessThan(300);
        assertThat(shop.recorder()
                .calls()).containsExactly("requested");
        assertThat(deniedDecisions).containsOnly(403);
        assertThat(List.of(emptyReason.getStatus(), refused.getStatus())).containsExactly(400, 409);
        assertThat(admin.json(refused)
                .toString()).contains("일반 청약철회 기간 안이므로 거절할 수 없습니다", "반환 비용의 부담만 달라집니다");
        assertThat(viewer.json(viewer.get(ADMIN))
                .get("items")).hasSize(1);
    }
}
