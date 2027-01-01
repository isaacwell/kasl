package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.request;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.WithdrawalAdminController;
import dev.isaacwell.kasl.commerce.internal.refund.RefundRunner;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** 상품과 수량을 선택한 청약철회: 거절의 근거는 상품마다 확인하고(전자상거래법 제17조 제2항), 여러 신청의 합계는 주문한 수량을 넘지 않는다. */
@WithdrawalIntegrationTest
class WithdrawalItemsTest {

    /** 사용하면 청약철회가 제한되는 컵 2개 20,000원, 제한이 없는 접시 3개 15,000원, 배송비 3,000원. */
    private static final long TOTAL = 38_000;

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private OrderStore store;

    @Autowired
    private RefundRunner runner;

    @Autowired
    private RefundOperations refunds;

    @Autowired
    private Refunds directRefunds;

    @Autowired
    private FakePaymentProvider provider;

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

    private static OrderRequest.Builder mixed(long memberId) {
        return OrderRequest.builder(Buyer.member(memberId, WithdrawalTestSupport.BUYER))
                .line(OrderLine.builder(SalesKind.GOODS, "컵", 10_000, 2)
                        .withdrawal(WithdrawalTerms.conditional(WithdrawalLimit.USED, "test.commerce.limit"))
                        .build())
                .line(OrderLine.builder(SalesKind.GOODS, "접시", 5_000, 3)
                        .build())
                .charge(OrderCharge.shipping(3_000))
                .returnCost(ReturnCost.buyerPays(3_000))
                .recipient(Recipient.of("이수령", "010-0000-0001", "예시시 예시로 1"));
    }

    /** 공급까지 끝난 주문. */
    private PaymentTestSupport.Opened supplied() {
        PaymentTestSupport.Opened opened = shop.pay(mixed(CommerceFixtures.member("mixed")));
        shop.supply(opened.order());
        return opened;
    }

    private static WithdrawalRequest items(OrderView order, WithdrawalGround ground, Map<Integer, Integer> quantities) {
        WithdrawalRequest.Builder request = WithdrawalRequest.builder(order.id(), ground, WithdrawalChannel.EMAIL);
        quantities.forEach(request::item);
        return request.build();
    }

    private WithdrawalView requested(OrderView order, Map<Integer, Integer> quantities) {
        return withdrawals.request(items(order, WithdrawalGround.CHANGE_OF_MIND, quantities));
    }

    private Map<Integer, Integer> available(OrderView order) {
        return withdrawals.eligibility(order.id())
                .available();
    }

    private static void refuses(String code, Runnable work) {
        assertThatThrownBy(work::run).satisfies(thrown -> PaymentTestSupport.assertCode(thrown, code));
    }

    private static WithdrawalRejection used() {
        return WithdrawalRejection.of(WithdrawalRejectionBasis.USED, "사용한 흔적이 있음");
    }

    private static List<Integer> withdrawn(OrderView order) {
        return order.lines()
                .stream()
                .map(OrderLineView::withdrawnQuantity)
                .toList();
    }

    private OrderView found(OrderView order) {
        return shop.orders()
                .find(order.id())
                .orElseThrow();
    }

    @Nested
    @DisplayName("상품마다의 수락과 거절")
    class Outcomes {

        @Test
        @DisplayName("제한이 없는 상품은 거절할 수 없고 제한된 상품만 거절하며, 거절한 상품을 다시 신청해 수락하면 주문이 취소된다")
        void accept_mixedOrder_rejectsLimitedLineOnly() {
            // Given
            PaymentTestSupport.Opened opened = supplied();
            OrderView order = opened.order();
            WithdrawalView first = withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));

            // When
            refuses("withdrawal-refused.not-declared", () -> withdrawals.reject(first.id(), used()));
            refuses("withdrawal-refused.not-declared", () -> withdrawals.accept(first.id(), WithdrawalAcceptance.whole(
                    20_000)
                    .rejecting(2, used())));
            WithdrawalView accepted = withdrawals.accept(first.id(), WithdrawalAcceptance.whole(15_000)
                    .rejecting(1, used()));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 15000");
            List<MailMessage> sent = shop.mailsToBuyer();
            OrderView afterFirst = found(order);
            Map<Integer, Integer> left = available(order);
            WithdrawalView again = withdrawals.request(request(order, WithdrawalGround.NOT_AS_AGREED));
            withdrawals.accept(again.id(), WithdrawalAcceptance.whole(TOTAL - 15_000));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 15000", "SUCCEEDED module 23000");

            // Then
            assertThat(accepted.status()).isEqualTo(WithdrawalStatus.ACCEPTED);
            assertThat(accepted.partlyRejected()).isTrue();
            assertThat(accepted.items()).extracting(WithdrawalItemView::acceptedQuantity)
                    .containsExactly(0, 3);
            assertThat(accepted.items()
                    .getFirst()
                    .rejectionReason()).contains("사용한 흔적이 있음");
            assertThat(sent).anySatisfy(mail -> assertThat(mail.text()).contains("구매자가 신청한 상품의 일부",
                    "수락한 상품: 접시, 수량 3개", "거절한 상품: 컵, 수량 2개", "사용한 흔적이 있음", "계약은 유지됩니다", "제17조 제5항"));
            assertThat(afterFirst.status()).isEqualTo(OrderStatus.COMPLETED);
            assertThat(withdrawn(afterFirst)).containsExactly(0, 3);
            assertThat(left).isEqualTo(Map.of(1, 2));
            assertThat(again.items()).singleElement()
                    .satisfies(item -> assertThat(item.quantity()).isEqualTo(2));
            assertThat(withdrawn(found(order))).containsExactly(2, 3);
            assertThat(shop.status(order)).isEqualTo(OrderStatus.CANCELLED);
        }

        @Test
        @DisplayName("신청한 수량의 일부만 거절할 수 있고, 거절하거나 신청하지 않은 수량은 다시 신청할 수 있다")
        void accept_partOfQuantity_keepsRest() {
            // Given
            PaymentTestSupport.Opened opened = supplied();
            OrderView order = opened.order();
            WithdrawalRejection damaged = WithdrawalRejection.of(WithdrawalRejectionBasis.DAMAGED_BY_BUYER, "한 개가 깨짐");
            WithdrawalView withdrawal = requested(order, Map.of(2, 2));

            // When
            Map<Integer, Integer> whileRequested = available(order);
            refuses("withdrawal-quantity", () -> requested(order, Map.of(2, 2)));
            refuses("withdrawal-reject-quantity", () -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(
                    5_000)
                    .rejecting(2, 3, damaged)));
            refuses("withdrawal-nothing-accepted", () -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(
                    5_000)
                    .rejecting(2, damaged)));
            refuses("withdrawal-shortfall-basis", () -> withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(
                    4_999)
                    .rejecting(2, 1, damaged)));
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(5_000)
                    .rejecting(2, 1, damaged));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 5000");

            // Then
            assertThat(whileRequested).isEqualTo(Map.of(1, 2, 2, 1));
            assertThat(available(order)).isEqualTo(Map.of(1, 2, 2, 2));
            assertThat(shop.status(order)).isEqualTo(OrderStatus.COMPLETED);
            assertThat(shop.mailsToBuyer()).anySatisfy(mail -> assertThat(mail.text()).contains(
                    "수락한 상품: 접시, 수량 1개", "거절한 상품: 접시, 수량 1개", "한 개가 깨짐"));
        }

        @Test
        @DisplayName("단순 변심이면 처음 배송비를 환급액에서 제외할 수 있고, 표시·계약과 달라 수락하면 제외할 수 없다")
        void accept_initialShipping_dependsOnGround() {
            // Given
            OrderView mind = supplied().order();
            OrderView different = shop.pay(mixed(CommerceFixtures.member("different")))
                    .order();
            WithdrawalAcceptance acceptance = WithdrawalAcceptance.whole(TOTAL - 3_000)
                    .withShortfall(RefundShortfallBasis.INITIAL_SHIPPING, null);
            WithdrawalView ordinary = withdrawals.request(request(mind, WithdrawalGround.CHANGE_OF_MIND));
            WithdrawalView mismatch = withdrawals.request(request(different, WithdrawalGround.NOT_AS_AGREED));

            // When
            WithdrawalView accepted = withdrawals.accept(ordinary.id(), acceptance);
            refuses("withdrawal-initial-shipping", () -> withdrawals.accept(mismatch.id(), acceptance));

            // Then
            assertThat(accepted.acceptedRefundWon()).hasValue(TOTAL - 3_000);
            assertThat(shop.mailsToBuyer()).anySatisfy(mail -> assertThat(mail.text()).contains("약관에 따른 처음 배송비"));
        }
    }

    @Nested
    @DisplayName("처리하는 중인 신청이 여러 건인 주문")
    class Several {

        @Test
        @DisplayName("같은 상품을 동시에 신청해도 합계가 주문한 수량을 넘지 않고, 넘는 신청은 거부된다")
        void request_sameLineConcurrently_staysWithinOrdered() {
            // Given
            OrderView order = supplied().order();

            // When
            List<Object> outcomes = CommerceFixtures.race(shop.payments()
                    .transaction(), () -> store.lock(order.id()),
                    List.of(() -> requested(order, Map.of(2, 2)),
                            () -> requested(order, Map.of(2, 2)), () -> requested(order, Map.of(1, 2))));

            // Then
            assertThat(outcomes).filteredOn(WithdrawalView.class::isInstance)
                    .hasSize(2);
            assertThat(outcomes).filteredOn(ConflictException.class::isInstance)
                    .singleElement()
                    .satisfies(thrown -> PaymentTestSupport.assertCode(thrown, "withdrawal-quantity"));
            assertThat(available(order)).isEqualTo(Map.of(2, 1));
            assertThat(withdrawals.findOpen(order.id())).hasSize(2);
        }

        @Test
        @DisplayName("두 신청을 동시에 수락하면 하나만 수락되고, 나머지는 앞의 환급이 끝난 뒤 수락할 수 있으며 환급의 합계는 결제한 금액과 같다")
        void accept_bothConcurrently_refundsOneAtATime() {
            // Given: 업체가 환급했지만 응답이 유실되어 앞의 환급이 진행 중으로 남는다
            PaymentTestSupport.Opened opened = supplied();
            OrderView order = opened.order();
            WithdrawalView cups = requested(order, Map.of(1, 2));
            WithdrawalView plates = requested(order, Map.of(2, 3));
            provider.nextRefund(request -> {
                provider.doRefund(request);
                throw FakePaymentProvider.lost();
            });

            // When
            List<Object> outcomes = CommerceFixtures.race(shop.payments()
                    .transaction(), () -> store.lock(order.id()),
                    List.of(() -> withdrawals.accept(cups.id(),
                            WithdrawalAcceptance.whole(20_000)),
                            () -> withdrawals.accept(plates.id(),
                                    WithdrawalAcceptance.whole(15_000))));
            WithdrawalView waiting = withdrawals.findOpen(order.id())
                    .getFirst();
            boolean cupsWait = waiting.id() == cups.id();
            long done = cupsWait ? 15_000 : 20_000;
            shop.payments()
                    .awaitRefunds(opened, "UNKNOWN module " + done);
            String shown = shownWhenAccepted(waiting, TOTAL - done);
            clock.advance(Duration.ofMinutes(10));
            runner.runDue();
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module " + done);
            withdrawals.accept(waiting.id(), WithdrawalAcceptance.whole(TOTAL - done));
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module " + done, "SUCCEEDED module " + (TOTAL - done));

            // Then
            assertThat(outcomes).filteredOn(WithdrawalView.class::isInstance)
                    .hasSize(1);
            assertThat(outcomes).filteredOn(ConflictException.class::isInstance)
                    .singleElement()
                    .satisfies(thrown -> PaymentTestSupport.assertCode(thrown, "withdrawal-refund-pending"));
            assertThat(shown).startsWith("409 ")
                    .contains("끝나지 않은 환급이 있어", "접수된 상태로 유지됩니다");
            assertThat(provider.refundedWon(opened.reference())).isEqualTo(TOTAL);
            assertThat(shop.status(order)).isEqualTo(OrderStatus.CANCELLED);
        }

        /** 관리자가 화면에서 수락할 때 받는 응답. */
        private String shownWhenAccepted(WithdrawalView withdrawal, long refundWon) {
            AdminBrowser admin = admins.loginAsSuperAdmin()
                    .reauthenticate();
            var response = admin.postJson(WithdrawalAdminController.BASE + "/" + withdrawal.id() + "/accept",
                    "{\"refundWon\":" + refundWon + "}");
            return response.getStatus() + " " + admin.json(response);
        }

        @Test
        @DisplayName("구매자가 상품과 수량을 선택해 신청하고, 신청을 취소하거나 판매자가 거절한 수량은 다시 신청할 수 있다")
        void request_cancelledOrRejected_returnsQuantity() {
            // Given
            AdminBrowser buyer = CommerceFixtures.login(admins, mails, "chooser");
            OrderView order = shop.pay(mixed(CommerceFixtures.memberId("chooser")))
                    .order();
            shop.supply(order);
            String path = CommerceFixtures.ORDERS + "/" + order.orderNumber();
            String body = "{\"ground\":\"CHANGE_OF_MIND\",\"items\":%s}";

            // When
            int empty = buyer.postJson(path + "/withdrawals", body.formatted("[]"))
                    .getStatus();
            int unknown = buyer.postJson(path + "/withdrawals", body.formatted("[{\"lineSeq\":9,\"quantity\":1}]"))
                    .getStatus();
            int twice = buyer.postJson(path + "/withdrawals", body.formatted(
                    "[{\"lineSeq\":2,\"quantity\":1},{\"lineSeq\":2,\"quantity\":1}]"))
                    .getStatus();
            JsonNode mine = buyer.json(buyer.postJson(path + "/withdrawals", body.formatted(
                    "[{\"lineSeq\":2,\"quantity\":2}]")));
            String whileRequested = availableOnScreen(buyer, path);
            int cancelled = buyer.postJson("/api/member/commerce/withdrawals/" + mine.get("id")
                    .asLong() + "/cancel", "{}")
                    .getStatus();
            String afterCancel = availableOnScreen(buyer, path);
            WithdrawalView rejected = requested(order, Map.of(1, 1));
            withdrawals.reject(rejected.id(), used());

            // Then
            assertThat(List.of(empty, unknown, twice, cancelled)).containsExactly(400, 400, 400, 200);
            assertThat(mine.get("items")
                    .toString()).contains("\"name\":\"접시\"", "\"quantity\":2", "\"acceptedQuantity\":0");
            assertThat(mine.get("refundDueRule")
                    .asString()).isEqualTo("FROM_RETURN");
            assertThat(whileRequested).isEqualTo("[{\"lineSeq\":1,\"quantity\":2},{\"lineSeq\":2,\"quantity\":1}]");
            assertThat(afterCancel).isEqualTo("[{\"lineSeq\":1,\"quantity\":2},{\"lineSeq\":2,\"quantity\":3}]");
            assertThat(available(order)).isEqualTo(Map.of(1, 2, 2, 3));
        }

        private static String availableOnScreen(AdminBrowser buyer, String path) {
            return buyer.json(buyer.get(path))
                    .get("withdrawal")
                    .get("available")
                    .toString();
        }
    }

    @Test
    @DisplayName("물건과 용역을 함께 철회하면 관리자와 구매자에게 두 기한의 기준을 알리고, 나누어 제공하는 용역의 제한에는 제공하지 않은 부분을 안내한다")
    void request_goodsAndService_explainsBothDeadlines() {
        // Given
        OrderView order = shop.pay(OrderRequest.builder(Buyer.member(CommerceFixtures.member("both"),
                WithdrawalTestSupport.BUYER))
                .line(OrderLine.builder(SalesKind.GOODS, "컵", 10_000, 1)
                        .build())
                .line(OrderLine.builder(SalesKind.SERVICE, "강습", 20_000, 1)
                        .withdrawal(WithdrawalTerms.serviceOnceStarted("test.commerce.limit"))
                        .build())
                .returnCost(ReturnCost.sellerPays())
                .recipient(Recipient.of("이수령", "010-0000-0001", "예시시 예시로 1")))
                .order();
        shop.supply(order);
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();

        // When
        WithdrawalView withdrawal = withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));
        String address = WithdrawalAdminController.BASE + "/" + withdrawal.id();
        JsonNode before = admin.json(admin.get(address));
        int returned = admin.postJson(address + "/returned", "{\"returnedOn\":\"" + KstTime.today(clock) + "\"}")
                .getStatus();

        // Then
        assertThat(before.get("summary")
                .get("refundDueRule")
                .asString()).isEqualTo("MIXED");
        assertThat(before.get("summary")
                .get("refundDueOn")
                .asString()).isEqualTo("2026-01-05");
        assertThat(before.get("returnCost")
                .get("kind")
                .asString()).isEqualTo("SELLER");
        assertThat(before.get("items")
                .get(0)
                .get("rejectionOptions")
                .valueStream()
                .filter(option -> option.get("basis")
                        .asString()
                        .equals("SUPPLY_STARTED"))
                .map(option -> option.get("selectable")
                        .asBoolean()))
                .containsExactly(false);
        assertThat(before.get("items")
                .get(1)
                .get("rejectionOptions")
                .toString()).contains("제공을 시작하지 않은 부분은 구매자가 청약철회를 할 수 있습니다");
        assertThat(returned).isEqualTo(200);
        assertThat(shop.mailsToBuyer()
                .getLast()
                .text()).contains("물건은 돌려받은 날부터, 그 밖의 상품은 구매자가 청약철회를 한 날부터", "물건이 아닌 상품의 환급 기한: 2026. 1. 5.");
    }

    /** 물건(컵 10,000원)과 용역(강습 20,000원)을 함께 철회한 환급. 강습의 기한은 1월 5일이고 컵의 기한은 돌려받은 날부터 센다. */
    @Nested
    @DisplayName("물건과 용역을 함께 철회한 환급의 지연배상금")
    class SplitDeadlines {

        private static final long BOTH = 30_000;

        private PaymentTestSupport.Opened opened() {
            PaymentTestSupport.Opened opened = shop.pay(OrderRequest.builder(Buyer.member(CommerceFixtures.member(
                    "split"), WithdrawalTestSupport.BUYER))
                    .line(OrderLine.builder(SalesKind.GOODS, "컵", 10_000, 1)
                            .build())
                    .line(OrderLine.builder(SalesKind.SERVICE, "강습", 20_000, 1)
                            .build())
                    .returnCost(ReturnCost.buyerPays(3_000))
                    .recipient(Recipient.of("이수령", "010-0000-0001", "예시시 예시로 1")));
            shop.supply(opened.order());
            return opened;
        }

        private JsonNode detail(WithdrawalView withdrawal) {
            AdminBrowser admin = admins.loginAsSuperAdmin();
            return admin.json(admin.get(WithdrawalAdminController.BASE + "/" + withdrawal.id()));
        }

        /** 관리자의 상세 화면이 표시하는, 오늘 환급한다고 가정한 지연배상금. */
        private long expected(WithdrawalView withdrawal) {
            return detail(withdrawal).get("delayInterestWon")
                    .asLong();
        }

        private void returned(WithdrawalView withdrawal, String on) {
            assertThat(admins.loginAsSuperAdmin()
                    .postJson(WithdrawalAdminController.BASE + "/" + withdrawal.id() + "/returned", "{\"returnedOn\":\""
                            + on + "\"}")
                    .getStatus()).isEqualTo(200);
        }

        private List<Long> confirmed(PaymentTestSupport.Opened opened) {
            return refunds.ofOrder(opened.order()
                    .id())
                    .stream()
                    .filter(refund -> refund.status() == RefundStatus.SUCCEEDED)
                    .map(refund -> refund.delayInterestWon() == null ? 0L : refund.delayInterestWon())
                    .toList();
        }

        private static WithdrawalAcceptance less() {
            return WithdrawalAcceptance.whole(BOTH - 3_000)
                    .withShortfall(RefundShortfallBasis.RETURN_COST_AGREED, null);
        }

        private void rejectNext() {
            provider.nextRefund(request -> {
                throw FakePaymentProvider.rejected();
            });
        }

        @Test
        @DisplayName("물건을 돌려받지 않았으면 강습의 대금만 늦은 것으로 계산하고, 환급액을 조정해도 예상 금액과 확정 금액이 같다")
        void accept_goodsNotReturned_countsServiceOnly() {
            // Given
            PaymentTestSupport.Opened opened = opened();
            WithdrawalView withdrawal = withdrawals.request(request(opened.order(), WithdrawalGround.CHANGE_OF_MIND));
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(19)));

            // When
            long expected = expected(withdrawal);
            withdrawals.accept(withdrawal.id(), less());
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 27000");

            // Then: 20,000원 × 15% × 15일 ÷ 365일 = 123.2…원
            assertThat(expected).isEqualTo(124);
            assertThat(confirmed(opened)).containsExactly(124L);
        }

        @Test
        @DisplayName("환급이 실패한 뒤 물건을 돌려받으면 두 기한으로 다시 계산하고, 환급이 끝나면 같은 날의 예상 금액으로 확정한다")
        void recordReturned_failedRefund_confirmsExpectedAmount() {
            // Given
            PaymentTestSupport.Opened opened = opened();
            WithdrawalView withdrawal = withdrawals.request(request(opened.order(), WithdrawalGround.CHANGE_OF_MIND));
            rejectNext();
            withdrawals.accept(withdrawal.id(), less());
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 27000");
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(19)));
            long waiting = expected(withdrawal);

            // When
            returned(withdrawal, "2026-01-05");
            RefundDtos.AdminRefund row = refunds.ofOrder(opened.order()
                    .id())
                    .getFirst();
            long expected = expected(withdrawal);
            refunds.retry(row.id());
            shop.payments()
                    .awaitRefunds(opened, "SUCCEEDED module 27000");

            // Then: 물건은 1월 8일이 기한이므로 7,000원 × 15% × 12일 ÷ 365일 = 34.5…원을 더한다
            assertThat(waiting).isEqualTo(124);
            assertThat(List.of(String.valueOf(row.dueOn()), String.valueOf(row.goodsAmountWon()), String.valueOf(row
                    .goodsDueOn()))).containsExactly("2026-01-05", "7000", "2026-01-08");
            assertThat(row.delayInterestWon()).isEqualTo(expected);
            assertThat(expected).isEqualTo(124 + 35);
            assertThat(confirmed(opened)).containsExactly(expected);
        }

        @Test
        @DisplayName("나누어 환급하면 강습의 대금부터 환급한 것으로 보고, 나머지의 예상 금액과 확정 금액이 같다")
        void refund_inParts_allocatesServiceFirst() {
            // Given
            PaymentTestSupport.Opened opened = opened();
            WithdrawalView withdrawal = withdrawals.request(request(opened.order(), WithdrawalGround.CHANGE_OF_MIND));
            rejectNext();
            withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(BOTH));
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 30000");
            returned(withdrawal, "2026-01-01");
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(4)));
            returned(withdrawal, "2026-01-05");
            long failed = refunds.ofOrder(opened.order()
                    .id())
                    .getFirst()
                    .id();
            clock.set(MutableClock.INITIAL.plus(Duration.ofDays(19)));

            // When
            directRefunds.refund(RefundRequest.forOrder(opened.order()
                    .id())
                    .amountWon(5_000)
                    .reason(RefundReason.OTHER, "나누어 환급")
                    .build());
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 30000", "SUCCEEDED module 5000");
            long expected = expected(withdrawal);
            refunds.recordManualReplacement(failed, 25_000, KstTime.today(clock), "계좌 이체", null);
            shop.payments()
                    .awaitRefunds(opened, "FAILED module 30000", "SUCCEEDED module 5000", "SUCCEEDED manual 25000");

            // Then: 5,000원 × 15일 = 30.8…원. 나머지는 15,000원 × 15일 = 92.4…원과 10,000원 × 12일 = 49.3…원
            assertThat(expected).isEqualTo(93 + 50);
            assertThat(confirmed(opened)).containsExactly(31L, expected);
        }
    }
}
