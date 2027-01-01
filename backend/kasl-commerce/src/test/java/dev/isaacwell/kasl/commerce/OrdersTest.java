package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.commerce.testapp.TestOrderGuard;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 사이트가 사용하는 {@link Orders}: 주문의 생성, 대체, 무효, 공급의 기록과 같은 대상에 대한 동시 요청.
 */
@KaslIntegrationTest(classes = CommerceTestApplication.class)
class OrdersTest {

    private static final OrderSubject SUBJECT = OrderSubject.of("job", "job-1");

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

    private static String conflictKey(Object outcome) {
        assertThat(outcome).isInstanceOf(ConflictException.class);
        return ((ConflictException) outcome).messageKey();
    }

    private static String conflictKey(Callable<?> work) {
        try {
            return "성공: " + work.call();
        } catch (ConflictException e) {
            return e.messageKey();
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Nested
    @DisplayName("place 테스트")
    class PlaceTest {

        @Test
        @DisplayName("확인 전 주문은 사이트가 넘긴 상품, 비용, 조건, 대상과 기한을 모두 돌려준다")
        void place_everyValue_returnedByFind() {
            // Given
            long member = CommerceFixtures.member("buyer");
            Instant until = clock.instant()
                    .plus(Duration.ofDays(3));

            // When
            OrderView placed = orders.place(CommerceFixtures.engraved(member)
                    .subject(SUBJECT)
                    .siteReference("draft-7")
                    .payableUntil(until)
                    .build());

            // Then
            OrderView found = orders.findActive(SUBJECT)
                    .orElseThrow();
            assertThat(found.id()).isEqualTo(placed.id());
            assertThat(orders.findByNumber(placed.orderNumber())).map(OrderView::id)
                    .contains(placed.id());
            assertThat(found.status()).isEqualTo(OrderStatus.PENDING);
            assertThat(List.of(found.totalWon(), found.paidWon(), found.refundedWon())).containsExactly(26_000L, 0L,
                    0L);
            assertThat(found.payableUntil()).contains(until);
            assertThat(found.placedAt()).isEqualTo(clock.instant());
            assertThat(found.subject()).contains(SUBJECT);
            assertThat(found.siteReference()).contains("draft-7");
            assertThat(found.memberId()).contains(member);
            assertThat(found.confirmationPath()).isEqualTo("/orders/" + placed.orderNumber() + "/confirm");
            assertThat(found.charges()).extracting(OrderChargeView::kind, OrderChargeView::labelKey,
                    OrderChargeView::amountWon)
                    .containsExactly(tuple(OrderChargeKind.SHIPPING,
                            "kasl.commerce.charge.shipping", 3_000L),
                            tuple(
                                    OrderChargeKind.DISCOUNT, "test.commerce.discount", 1_000L));
            OrderLineView line = found.lines()
                    .getFirst();
            assertThat(List.of(line.seq(), line.kind(), line.name(), line.unitPriceWon(), line.quantity(), line
                    .amountWon(), line.withdrawalDays())).containsExactly(1, SalesKind.GOODS, "이름을 새긴 컵", 12_000L, 2,
                            24_000L, 10);
            assertThat(line.option()).contains("파란색");
            assertThat(line.siteItemReference()).contains("cup-1");
            assertThat(line.supplyTerms()).contains("주문을 확인한 날부터 3일 안에 발송합니다.");
            assertThat(line.info()).extracting(OrderLineInfo::labelKey, OrderLineInfo::value)
                    .containsExactly(tuple("test.commerce.info", "도자기"));
            assertThat(line.withdrawalTerms()
                    .rule()).isEqualTo(WithdrawalTerms.Rule.MADE_TO_ORDER);
            assertThat(line.withdrawalTerms()
                    .noticeKey()).isEqualTo("test.commerce.limit");
            assertThat(line.withdrawalTerms()
                    .harmReasonKey()).isEqualTo("test.commerce.harm");
        }

        @Test
        @DisplayName("이름과 전화번호가 없는 구매자도 주문할 수 있고 전자우편주소만 저장한다")
        void place_buyerWithoutNameAndPhone_storesEmailOnly() {
            // Given
            long member = CommerceFixtures.member("buyer");

            // When
            OrderView order = orders.place(CommerceFixtures.service(member, 1_000)
                    .build());

            // Then
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT concat_ws('|', buyer_email, buyer_name, buyer_phone) FROM kasl.commerce_order WHERE id = :id")
                    .param("id", order.id())
                    .query(String.class)
                    .single()).isEqualTo("buyer@example.com");
        }

        @Test
        @DisplayName("없는 회원, 문구 사전에 없는 키, 지난 결제 기한은 거부하고 주문을 만들지 않는다")
        void place_invalidRequest_isRejected() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderRequest unknownMember = CommerceFixtures.service(member + 100, 1_000)
                    .build();
            OrderRequest unknownKey = CommerceFixtures.service(member, 1_000)
                    .charge(OrderCharge.extra("test.commerce.missing", 100))
                    .build();
            OrderRequest expired = CommerceFixtures.service(member, 1_000)
                    .payableUntil(clock.instant())
                    .build();

            // When & Then
            for (OrderRequest request : List.of(unknownMember, unknownKey, expired)) {
                assertThatThrownBy(() -> orders.place(request)).isInstanceOf(IllegalArgumentException.class);
            }
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.commerce_order")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("청약철회를 할 수 있는 물건이 있으면 반환 비용을 지정해야 하고, 주문 제작 상품이나 용역만 있으면 지정하지 않아도 된다")
        void build_goodsWithoutReturnCost_isRejected() {
            // Given
            OrderRequest.Builder cup = OrderRequest.builder(Buyer.member(1, "buyer@example.com"))
                    .line(OrderLine.builder(SalesKind.GOODS, "컵", 1_000, 1)
                            .build())
                    .recipient(Recipient.of("이수령", "010-0000-0001", "예시시 예시로 1"));

            // When & Then
            assertThatThrownBy(cup::build).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("ReturnCost");
            assertThat(cup.returnCost(ReturnCost.sellerPays())
                    .build()
                    .returnCost()).isEqualTo(ReturnCost.sellerPays());
            assertThat(CommerceFixtures.engraved(1)
                    .build()
                    .returnCost()).isNull();
            assertThat(CommerceFixtures.service(1, 1_000)
                    .build()
                    .returnCost()).isNull();
        }

        @Test
        @DisplayName("같은 대상에 동시에 주문하면 하나만 만들어지고 나머지는 이유와 함께 거부된다")
        void place_sameSubjectConcurrently_createsOne() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderRequest request = CommerceFixtures.service(member, 1_000)
                    .subject(SUBJECT)
                    .build();

            // When
            List<Object> outcomes = CommerceFixtures.race(new TransactionTemplate(transactionManager), () -> orders
                    .place(request), List.of(() -> orders.place(request)));

            // Then
            assertThat(conflictKey(outcomes.getFirst())).isEqualTo("kasl.commerce.error.subject-active");
            assertThat(orders.history(SUBJECT)).hasSize(1);
        }

        @Test
        @DisplayName("무효이거나 취소된 주문의 대상에는 다시 주문할 수 있고, 확인되거나 끝난 주문의 대상에는 주문할 수 없다")
        void place_subjectOfFinishedOrder_dependsOnStatus() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderRequest request = CommerceFixtures.service(member, 0)
                    .subject(SUBJECT)
                    .build();

            // When & Then
            OrderView first = orders.place(request);
            orders.voidPending(first.id(), "주문을 다시 작성함");
            OrderView second = orders.place(request);
            completion.completeFree(second.id(), List.of());
            assertThat(conflictKey(() -> orders.place(request))).as("CONFIRMED")
                    .isEqualTo("kasl.commerce.error.subject-active");
            orders.reportSupply(SupplyReport.completed(second.id(), clock.instant()));
            assertThat(orders.find(second.id())).map(OrderView::status)
                    .contains(OrderStatus.COMPLETED);
            assertThat(conflictKey(() -> orders.place(request))).as("COMPLETED")
                    .isEqualTo("kasl.commerce.error.subject-active");
            CommerceFixtures.superuser()
                    .sql("UPDATE kasl.commerce_order SET status = 'CANCELLED' WHERE id = :id")
                    .param("id", second.id())
                    .update();
            assertThat(orders.place(request)
                    .status()).as("CANCELLED")
                    .isEqualTo(OrderStatus.PENDING);
        }
    }

    @Nested
    @DisplayName("replace 테스트")
    class ReplaceTest {

        @Test
        @DisplayName("대체하면 이전 주문은 무효가 되어 구매자 정보가 삭제되고, 사이트는 새 주문의 번호와 함께 무효를 통지받는다")
        void replace_pendingOrder_voidsPreviousWithReplacedBy() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderView previous = orders.place(CommerceFixtures.engraved(member)
                    .subject(SUBJECT)
                    .build());

            // When
            OrderView replacement = orders.replace(previous.id(), CommerceFixtures.service(member, 5_000)
                    .build(), "수량 변경");

            // Then
            assertThat(handler.calls()).singleElement()
                    .satisfies(call -> {
                        assertThat(call.method()).isEqualTo("voided");
                        assertThat(call.order()
                                .id()).isEqualTo(previous.id());
                        assertThat(call.order()
                                .replacedBy()).contains(replacement.id());
                        assertThat(call.order()
                                .voidCause()).contains(VoidCause.REPLACED);
                    });
            assertThat(replacement.replaces()).contains(previous.id());
            assertThat(replacement.subject()).as("대상을 지정하지 않으면 이어받음")
                    .contains(SUBJECT);
            assertThat(orders.find(previous.id())
                    .orElseThrow()
                    .voidReason()).contains("수량 변경");
            assertThat(CommerceFixtures.superuser()
                    .sql("""
                            SELECT num_nonnulls(buyer_name, buyer_email, buyer_phone, recipient_name, recipient_phone,
                                                recipient_address)
                              FROM kasl.commerce_order WHERE id = :id
                            """)
                    .param("id", previous.id())
                    .query(Integer.class)
                    .single()).as("남은 구매자와 받는 사람의 정보")
                    .isZero();
            assertThat(CommerceFixtures.audits()).containsExactly("commerce.order.place", "commerce.order.replace");
        }

        @Test
        @DisplayName("사이트의 처리가 실패하면 대체 전체가 되돌아가 이전 주문이 그대로 유효하다")
        void replace_handlerFails_keepsPreviousOrder() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderRequest request = CommerceFixtures.service(member, 5_000)
                    .subject(SUBJECT)
                    .build();
            OrderView previous = orders.place(request);
            handler.failNext(1);

            // When & Then
            assertThatThrownBy(() -> orders.replace(previous.id(), request, "수량 변경")).isInstanceOf(
                    IllegalStateException.class);
            assertThat(orders.history(SUBJECT)).singleElement()
                    .satisfies(order -> assertThat(order.status()).isEqualTo(OrderStatus.PENDING));
        }

        @Test
        @DisplayName("같은 주문을 동시에 대체하면 하나만 대체하고 나머지는 거부된다")
        void replace_sameOrderConcurrently_replacesOnce() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderRequest request = CommerceFixtures.service(member, 5_000)
                    .build();
            OrderView previous = orders.place(request);

            // When
            List<Object> outcomes = CommerceFixtures.race(new TransactionTemplate(transactionManager), () -> orders
                    .replace(previous.id(), request, "첫 번째 변경"), List.of(
                            () -> orders.replace(previous.id(),
                                    request, "두 번째 변경")));

            // Then
            assertThat(conflictKey(outcomes.getFirst())).isEqualTo("kasl.commerce.error.order-already-void");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.commerce_order WHERE replaces_order_id = :id")
                    .param("id", previous.id())
                    .query(Long.class)
                    .single()).isEqualTo(1);
        }

        @Test
        @DisplayName("결과를 확인하는 중이거나 결제된 주문은 대체하거나 무효로 할 수 없고, 결제창만 연 주문은 시도를 만료시키고 대체한다")
        void replace_orderWithAttempt_dependsOnAttemptStatus() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderRequest request = CommerceFixtures.service(member, 5_000)
                    .build();
            OrderView checking = orders.place(request);
            CommerceFixtures.attempt(checking, "UNKNOWN");
            OrderView paid = orders.place(request);
            CommerceFixtures.pay(paid);
            OrderView opened = orders.place(request);
            long attempt = CommerceFixtures.attempt(opened, "READY");

            // When & Then
            assertThat(conflictKey(() -> orders.replace(checking.id(), request, "변경"))).isEqualTo(
                    "kasl.commerce.error.payment-checking-change");
            assertThatThrownBy(() -> orders.voidPending(checking.id(), "변경")).isInstanceOf(ConflictException.class);
            assertThat(conflictKey(() -> orders.replace(paid.id(), request, "변경"))).isEqualTo(
                    "kasl.commerce.error.paid-change");
            orders.replace(opened.id(), request, "변경");
            assertThat(CommerceFixtures.superuser()
                    .sql("SELECT status FROM kasl.commerce_payment WHERE id = :id")
                    .param("id", attempt)
                    .query(String.class)
                    .single()).isEqualTo("EXPIRED");
        }

        @Test
        @DisplayName("대상이 있는 주문을 다른 대상의 주문으로 대체할 수 없다")
        void replace_differentSubject_isRejected() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderView previous = orders.place(CommerceFixtures.service(member, 5_000)
                    .subject(SUBJECT)
                    .build());
            OrderRequest other = CommerceFixtures.service(member, 5_000)
                    .subject(OrderSubject.of("job", "job-2"))
                    .build();

            // When & Then
            assertThatThrownBy(() -> orders.replace(previous.id(), other, "변경")).isInstanceOf(
                    IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("reportSupply 테스트")
    class ReportSupplyTest {

        @Test
        @DisplayName("상품을 모두 공급하면 가장 늦은 공급 시각에 주문이 끝나고, 처음 기록한 시각은 다시 보고해도 유지된다")
        void reportSupply_everyLine_completesAtLastSupply() {
            // Given
            long member = CommerceFixtures.member("buyer");
            OrderView order = orders.place(CommerceFixtures.service(member, 0)
                    .line(OrderLine.builder(SalesKind.DIGITAL, "전자책", 0, 1)
                            .build())
                    .build());
            completion.completeFree(order.id(), List.of());
            Instant first = clock.instant();
            clock.advance(Duration.ofDays(1));
            Instant last = clock.instant();

            // When
            orders.reportSupply(SupplyReport.completed(order.id(), last)
                    .line(1));
            OrderStatus afterFirstLine = orders.find(order.id())
                    .orElseThrow()
                    .status();
            orders.reportSupply(SupplyReport.completed(order.id(), first)
                    .line(2));
            clock.advance(Duration.ofDays(1));
            orders.reportSupply(SupplyReport.completed(order.id(), clock.instant()));

            // Then
            assertThat(afterFirstLine).isEqualTo(OrderStatus.CONFIRMED);
            OrderView completed = orders.find(order.id())
                    .orElseThrow();
            assertThat(completed.status()).isEqualTo(OrderStatus.COMPLETED);
            assertThat(completed.completedAt()).contains(last);
            assertThat(completed.lines()).extracting(line -> line.suppliedAt()
                    .orElseThrow())
                    .containsExactly(last, first);
        }

        @Test
        @DisplayName("확인 전 주문의 공급과 지금보다 뒤의 시각은 거부한다")
        void reportSupply_pendingOrFuture_isRejected() {
            // Given
            OrderView order = orders.place(CommerceFixtures.service(CommerceFixtures.member("buyer"), 0)
                    .build());

            // When & Then
            assertThatThrownBy(() -> orders.reportSupply(SupplyReport.started(order.id(), clock.instant())))
                    .isInstanceOf(ConflictException.class);
            assertThatThrownBy(() -> orders.reportSupply(SupplyReport.started(order.id(), clock.instant()
                    .plusSeconds(1)))).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("기한이 지난 주문 테스트")
    class ExpireTest {

        @Test
        @DisplayName("결제 기한이 지난 주문만 무효로 하고, 기한이 없거나 결과를 확인하는 중인 주문은 그대로 둔다")
        void expireOverdueOrders_mixedOrders_voidsOverdueOnly() {
            // Given
            long member = CommerceFixtures.member("buyer");
            Instant until = clock.instant()
                    .plus(Duration.ofHours(1));
            OrderView overdue = orders.place(CommerceFixtures.service(member, 1_000)
                    .payableUntil(until)
                    .build());
            OrderView checking = orders.place(CommerceFixtures.service(member, 1_000)
                    .payableUntil(until)
                    .build());
            CommerceFixtures.attempt(checking, "CONFIRMING");
            OrderView withoutDeadline = orders.place(CommerceFixtures.service(member, 1_000)
                    .build());
            clock.advance(Duration.ofDays(400));

            // When
            completion.expireOverdueOrders();

            // Then
            assertThat(handler.calls()).singleElement()
                    .satisfies(call -> {
                        assertThat(call.order()
                                .id()).isEqualTo(overdue.id());
                        assertThat(call.order()
                                .voidCause()).contains(VoidCause.EXPIRED);
                    });
            assertThat(List.of(checking.id(), withoutDeadline.id())).allSatisfy(id -> assertThat(orders.find(id)
                    .orElseThrow()
                    .status()).isEqualTo(OrderStatus.PENDING));
        }
    }
}
