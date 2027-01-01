package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.alerts;
import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.request;
import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.single;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.ContractDocuments;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.record.OrderTradeRecords;
import dev.isaacwell.kasl.commerce.testapp.TestOrderHandler;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.sales.TradeRecords;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 회원이 탈퇴한 뒤의 주문: 끝난 거래만 분리하고, 원래 테이블에는 구매자의 정보를 남기지 않는다. */
@WithdrawalIntegrationTest
class OrderTradeRecordsTest {

    private static final long AMOUNT = 10_000;

    private static final String HOLDS = "/api/admin/retention-holds";

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private RefundOperations refundOperations;

    @Autowired
    private FakePaymentProvider provider;

    @Autowired
    private Refunds refunds;

    @Autowired
    private PaymentOperations payments;

    @Autowired
    private OrderCompletion completion;

    @Autowired
    private ContractDocuments documents;

    @Autowired
    private OrderTradeRecords source;

    @Autowired
    private TradeRecords records;

    @Autowired
    private TestOrderHandler handler;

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

    private AdminBrowser member(String name) {
        return CommerceFixtures.login(admins, mails, name);
    }

    private static List<String> separated(OrderView order) {
        return CommerceFixtures.superuser()
                .sql("SELECT concat_ws(' ', kinds, name, fields::text) FROM kasl_retained.trade_record"
                        + " WHERE reference = :number ORDER BY id")
                .param("number", order.orderNumber())
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 모듈의 모든 테이블과 열에서 이 글이 있는 곳. */
    private List<String> remains(String... texts) {
        List<String> found = new ArrayList<>();
        for (String table : source.tables()) {
            for (String text : texts) {
                // nosemgrep: kasl-sql-string-concat -- 모듈이 선언한 테이블 이름이다
                found.addAll(CommerceFixtures.superuser()
                        .sql("SELECT to_jsonb(t)::text FROM " + table + " t WHERE to_jsonb(t)::text LIKE :pattern")
                        .param("pattern", "%" + text + "%")
                        .query((result, rowNumber) -> table + " " + text + ": " + result.getString(1))
                        .list());
            }
        }
        return found;
    }

    @Test
    @DisplayName("탈퇴 화면은 계약이 성립했던 주문의 수와 법에 따라 거래 기록을 보존하는 기간을 안내하고, 확인하지 않은 주문만 있으면 안내하지 않는다")
    void withdrawalNotices_confirmedOrders_explainsRetention() {
        // Given
        AdminBrowser buyer = member("leaver");
        long memberId = CommerceFixtures.memberId("leaver");
        OrderView placed = shop.orders()
                .place(CommerceFixtures.engraved(memberId)
                        .build());
        String before = notices(buyer);

        // When
        String launch = buyer.json(CommerceFixtures.confirm(buyer, placed.orderNumber()))
                .get("launchPath")
                .asString();
        shop.payments()
                .comeBack(opened(placed, launch));

        // Then
        assertThat(before).doesNotContain("거래 기록");
        assertThat(notices(buyer)).contains("주문 1건", "5년 동안", "전화나 이메일로");
    }

    private static String notices(AdminBrowser buyer) {
        return buyer.json(buyer.get("/api/member/me/withdrawal-notices"))
                .toString();
    }

    @Test
    @DisplayName("탈퇴하면 끝난 주문의 어느 열에도 구매자의 이름, 연락처, 주소, 작성한 글과 회원 번호가 남지 않고 분리한 기록에는 있다")
    void separate_everyRecordOfBuyer_leavesNoPersonalData() {
        // Given
        AdminBrowser buyer = member("leaver");
        long memberId = CommerceFixtures.memberId("leaver");
        OrderView placed = shop.orders()
                .place(CommerceFixtures.engraved(memberId)
                        .build());
        String launch = buyer.json(CommerceFixtures.confirm(buyer, placed.orderNumber()))
                .get("launchPath")
                .asString();
        shop.payments()
                .comeBack(opened(placed, launch));
        shop.supply(placed);
        long rejected = withdraw(buyer, placed, "CHANGE_OF_MIND", "색상이 마음에 들지 않아요");
        withdrawals.reject(rejected, WithdrawalRejection.of(WithdrawalRejectionBasis.MADE_TO_ORDER,
                "김구매 님이 동의한 주문 제작 상품임"));
        long accepted = withdraw(buyer, placed, "NOT_AS_AGREED", "각인이 김구메로 되어 있어요");
        withdrawals.accept(accepted, WithdrawalAcceptance.whole(12_000)
                .rejecting(1, 1, WithdrawalRejection.of(WithdrawalRejectionBasis.AS_AGREED, "김구매로 새긴 컵이 하나 있음")
                        .withOrdinaryBasis(WithdrawalRejectionBasis.MADE_TO_ORDER, "김구매 님이 동의함")));
        shop.payments()
                .awaitRefunds(opened(placed, launch), "SUCCEEDED module 12000");
        refunds.refund(RefundRequest.forOrder(placed.id())
                .amountWon(1_000)
                .reason(RefundReason.AGREEMENT, "김구매 님과 전화로 합의함")
                .build());
        shop.payments()
                .awaitRefunds(opened(placed, launch), "SUCCEEDED module 12000", "SUCCEEDED module 1000");
        String[] personal = {"김구매", "김구메", "이수령", "010-0000-000", "예시로", "buyer@example.com", "색상이 마음", "member:"};
        List<String> before = remains(personal);

        // When
        assertThat(WithdrawalTestSupport.leave(buyer)).isEqualTo(204);

        // Then
        assertThat(before).hasSizeGreaterThan(5);
        assertThat(remains(personal)).isEmpty();
        assertThat(separated(placed)).singleElement()
                .asString()
                .contains("CONTRACT", "PAYMENT_AND_SUPPLY", "김구매", "이수령", "색상이 마음에 들지 않아요", "김구매 님과 전화로 합의함",
                        "계약 내용을 적은 문서", "12,000원", "김구매로 새긴 컵이 하나 있음");
        assertThat(single("SELECT count(*)::text FROM kasl.commerce_order_member WHERE order_id = :id", placed.id()))
                .isEqualTo("0");
    }

    private static PaymentTestSupport.Opened opened(OrderView order, String launch) {
        return CommerceFixtures.superuser()
                .sql("SELECT id, attempt_ref FROM kasl.commerce_payment WHERE order_id = :id ORDER BY id DESC LIMIT 1")
                .param("id", order.id())
                .query((result, rowNumber) -> new PaymentTestSupport.Opened(order, result.getLong(1), result.getString(
                        2), launch.substring(0, launch.lastIndexOf('/'))))
                .single();
    }

    private static long withdraw(AdminBrowser buyer, OrderView order, String ground, String detail) {
        return buyer.json(buyer.postJson(CommerceFixtures.ORDERS + "/" + order.orderNumber() + "/withdrawals",
                "{\"ground\":\"" + ground + "\",\"knownOn\":null,\"detail\":\"" + detail + "\"}"))
                .get("id")
                .asLong();
    }

    @Test
    @DisplayName("계약 문서를 다시 작성한 주문은 이전 문서와 새 문서를 모두 분리하고, 원래 테이블에는 두 본문을 남기지 않는다")
    void separate_rewrittenDocument_keepsEveryDocument() {
        // Given
        AdminBrowser buyer = member("rewritten");
        OrderView order = shop
                .pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId("rewritten"), AMOUNT))
                .order();
        shop.supply(order);
        shop.enterSeller();
        documents.resend(order.id());
        shop.sendMails();
        int before = remains("예시시 예시로 1").size();

        // When
        WithdrawalTestSupport.leave(buyer);

        // Then
        assertThat(before).as("받는 사람의 주소가 있는 주문과 문서 두 건")
                .isEqualTo(3);
        assertThat(separated(order)).singleElement()
                .asString()
                .contains("판매자의 정보가 입력되지 않았습니다", "주소: 서울특별시 중구 세종대로 110", "field.contract-earlier",
                        "field.contract-earlier-delivery");
        assertThat(remains("예시시 예시로 1", "세종대로", "입력되지 않았습니다")).isEmpty();
    }

    @Test
    @DisplayName("0원 주문도 끝난 뒤에 탈퇴하면 분리된다")
    void separate_freeOrder_isSeparated() {
        // Given
        AdminBrowser buyer = member("free");
        OrderView order = shop.orders()
                .place(CommerceFixtures.service(CommerceFixtures.memberId("free"), 0)
                        .build());
        completion.completeFree(order.id(), List.of());
        shop.supply(order);

        // When
        WithdrawalTestSupport.leave(buyer);

        // Then
        assertThat(separated(order)).hasSize(1);
        assertThat(remains("buyer@example.com")).isEmpty();
    }

    @Test
    @DisplayName("탈퇴한 회원의 확인 전 주문은 무효가 되고 사이트에 알리며, 결제의 결과를 확인하는 주문은 그대로 둔다")
    void separate_pendingOrders_areVoided() {
        // Given
        AdminBrowser buyer = member("pending");
        long memberId = CommerceFixtures.memberId("pending");
        OrderView unpaid = shop.orders()
                .place(CommerceFixtures.service(memberId, AMOUNT)
                        .build());
        OrderView confirming = shop.orders()
                .place(CommerceFixtures.service(memberId, AMOUNT)
                        .build());
        CommerceFixtures.attempt(confirming, "UNKNOWN");

        // When
        WithdrawalTestSupport.leave(buyer);

        // Then
        assertThat(single("SELECT status || ' ' || void_cause FROM kasl.commerce_order WHERE id = :id", unpaid.id()))
                .isEqualTo("VOID BUYER_LEFT");
        assertThat(shop.status(confirming)).isEqualTo(OrderStatus.PENDING);
        assertThat(handler.calls()).extracting(call -> call.method() + " " + call.order()
                .id())
                .containsExactly("voided " + unpaid.id());
        assertThat(remains("\"member:" + memberId + "\"")).isEmpty();
    }

    @Test
    @DisplayName("무효로 할 때 사이트의 처리가 실패해도 탈퇴는 이루어지고 다음 작업에서 다시 무효로 한다")
    void separate_voidHandlerFails_isRetriedByJob() {
        // Given
        AdminBrowser buyer = member("retry");
        OrderView order = shop.orders()
                .place(CommerceFixtures.service(CommerceFixtures.memberId("retry"), AMOUNT)
                        .build());
        handler.failNext(1);

        // When
        int left = WithdrawalTestSupport.leave(buyer);
        OrderStatus afterLeaving = shop.status(order);
        records.purgeExpired();

        // Then
        assertThat(left).isEqualTo(204);
        assertThat(List.of(afterLeaving, shop.status(order))).containsExactly(OrderStatus.PENDING, OrderStatus.VOID);
        assertThat(remains("buyer@example.com", "member:")).isEmpty();
    }

    @Test
    @DisplayName("처리하는 중인 청약철회가 있는 주문은 탈퇴한 뒤에도 분리하지 않고, 처리와 환급이 끝나면 분리한다")
    void separate_openWithdrawal_waitsUntilClosed() {
        // Given
        AdminBrowser buyer = member("waiting");
        PaymentTestSupport.Opened opened = shop
                .pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId("waiting"),
                        AMOUNT));
        OrderView order = opened.order();
        shop.supply(order);
        WithdrawalView withdrawal = withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));

        // When
        WithdrawalTestSupport.leave(buyer);
        clock.advance(Duration.ofDays(365L * 6));
        records.purgeExpired();
        List<String> whileOpen = separated(order);
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
        shop.payments()
                .awaitRefunds(opened, "SUCCEEDED module 10000");
        records.purgeExpired();

        // Then
        assertThat(whileOpen).isEmpty();
        assertThat(separated(order)).singleElement()
                .asString()
                .contains("판매자가 수락함", "10,000원");
        assertThat(remains("이수령", "buyer@example.com")).isEmpty();
    }

    @Test
    @DisplayName("지급하지 않은 지연배상금이 있어도 탈퇴할 수 있고, 주문은 지급을 기록한 뒤에 분리하며 지급한 날과 방법은 분리한 기록에만 남긴다")
    void separate_unpaidDelayInterest_waitsUntilPaid() {
        // Given
        AdminBrowser buyer = member("delayed");
        PaymentTestSupport.Opened opened = shop.pay(CommerceFixtures.service(CommerceFixtures.memberId("delayed"),
                AMOUNT));
        OrderView order = opened.order();
        WithdrawalView withdrawal = withdrawals.request(request(order, WithdrawalGround.CHANGE_OF_MIND));
        int left = WithdrawalTestSupport.leave(buyer);
        clock.advance(Duration.ofDays(14));
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
        shop.payments()
                .awaitRefunds(opened, "SUCCEEDED module 10000");

        // When
        clock.advance(Duration.ofDays(365L * 6));
        records.purgeExpired();
        List<String> whileUnpaid = separated(order);
        refundOperations.recordDelayInterestPayment(Long.parseLong(single(
                "SELECT id::text FROM kasl.commerce_refund WHERE order_id = :id", order.id())), KstTime.today(clock),
                "김구매 명의의 계좌로 이체");
        records.purgeExpired();

        // Then
        assertThat(left).isEqualTo(204);
        assertThat(whileUnpaid).isEmpty();
        assertThat(separated(order)).singleElement()
                .asString()
                .contains("지연배상금 42원", "지연배상금을 지급한 날 " + KstTime.today(clock), "김구매 명의의 계좌로 이체");
        assertThat(remains("김구매", "buyer@example.com")).isEmpty();
        assertThat(shop.orders()
                .find(order.id())).as("보존 기간을 지연배상금을 지급한 날부터 계산한 주문")
                .isPresent();
    }

    private long agree(OrderView order, long amountWon, String reason) {
        return refunds.refund(RefundRequest.forOrder(order.id())
                .amountWon(amountWon)
                .reason(RefundReason.AGREEMENT, reason)
                .build())
                .id();
    }

    /** 공급이 끝난 주문의 합의 환급을 업체가 거절하고, 구매자가 탈퇴한 상태. */
    private PaymentTestSupport.Opened failedAgreement(String name) {
        AdminBrowser buyer = member(name);
        PaymentTestSupport.Opened opened = shop.pay(CommerceFixtures.service(CommerceFixtures.memberId(name), AMOUNT));
        shop.supply(opened.order());
        provider.nextRefund(request -> {
            throw FakePaymentProvider.rejected();
        });
        agree(opened.order(), 4_000, "김구매 님과 합의함");
        shop.payments()
                .awaitRefunds(opened, "FAILED module 4000");
        assertThat(WithdrawalTestSupport.leave(buyer)).isEqualTo(204);
        clock.advance(Duration.ofDays(1));
        records.purgeExpired();
        assertThat(separated(opened.order())).as("환급하지 못한 주문의 분리한 기록")
                .isEmpty();
        return opened;
    }

    @Test
    @DisplayName("합의한 환급이 실패로 남은 주문은 분리하지 않고, 직접 환급하거나 새로 환급하면 분리한다")
    void separate_failedRefund_waitsUntilRefunded() {
        // Given
        PaymentTestSupport.Opened manual = failedAgreement("manual");
        PaymentTestSupport.Opened again = failedAgreement("again");
        PaymentTestSupport.Opened less = failedAgreement("less");
        long failed = Long.parseLong(single("SELECT id::text FROM kasl.commerce_refund WHERE order_id = :id", manual
                .order()
                .id()));

        // When
        refundOperations.recordManualReplacement(failed, 4_000, KstTime.today(clock), "계좌 이체", null);
        agree(again.order(), 4_000, "새로 환급함");
        agree(less.order(), 1_000, "일부만 환급함");
        shop.payments()
                .awaitRefunds(manual, "FAILED module 4000", "SUCCEEDED manual 4000");
        shop.payments()
                .awaitRefunds(again, "FAILED module 4000", "SUCCEEDED module 4000");
        shop.payments()
                .awaitRefunds(less, "FAILED module 4000", "SUCCEEDED module 1000");
        records.purgeExpired();

        // Then
        assertThat(separated(manual.order())).hasSize(1);
        assertThat(separated(again.order())).hasSize(1);
        assertThat(separated(less.order())).isEmpty();
    }

    @Test
    @DisplayName("합의한 환급이 실패로 남은 주문은 환급하지 않기로 하면 분리하고, 그 이유는 분리한 기록에만 남긴다")
    void separate_dismissedRefund_isSeparated() {
        // Given
        PaymentTestSupport.Opened opened = failedAgreement("dismissed");
        long failed = Long.parseLong(single("SELECT id::text FROM kasl.commerce_refund WHERE order_id = :id", opened
                .order()
                .id()));

        // When
        refundOperations.dismiss(failed, "김구매 님이 합의를 취소함");
        records.purgeExpired();

        // Then
        assertThat(separated(opened.order())).singleElement()
                .asString()
                .contains("환급하지 않기로 한 환급 4,000원", "김구매 님이 합의를 취소함");
        assertThat(remains("김구매")).isEmpty();
    }

    @Test
    @DisplayName("실패한 환급을 업체의 관리 화면에서 환급했거나 결제한 금액을 모두 환급했으면 분리하고, 일부만 환급했으면 분리하지 않는다")
    void separate_failedRefundSettledElsewhere_isSeparated() {
        // Given
        PaymentTestSupport.Opened provided = failedAgreement("provided");
        PaymentTestSupport.Opened partly = failedAgreement("partly");
        PaymentTestSupport.Opened whole = failedAgreement("whole");

        // When
        provider.refundAtProvider(provided.reference(), 4_000);
        provider.refundAtProvider(partly.reference(), 3_000);
        clock.advance(Duration.ofMinutes(1));
        for (PaymentTestSupport.Opened opened : List.of(provided, partly)) {
            payments.recheck(opened.order()
                    .id());
        }
        shop.payments()
                .awaitRefunds(provided, "FAILED module 4000", "SUCCEEDED provider-side 4000");
        shop.payments()
                .awaitRefunds(partly, "FAILED module 4000", "SUCCEEDED provider-side 3000");
        WithdrawalView withdrawal = withdrawals.request(WithdrawalRequest.builder(whole.order()
                .id(), WithdrawalGround.NOT_AS_AGREED, WithdrawalChannel.EMAIL)
                .build());
        withdrawals.accept(withdrawal.id(), WithdrawalAcceptance.whole(AMOUNT));
        shop.payments()
                .awaitRefunds(whole, "FAILED module 4000", "SUCCEEDED module 10000");
        records.purgeExpired();

        // Then
        assertThat(separated(provided.order())).hasSize(1);
        assertThat(separated(whole.order())).hasSize(1);
        assertThat(separated(partly.order())).isEmpty();
    }

    @Test
    @DisplayName("분리한 뒤에 청약철회 없이 추가한 환급은 끝난 뒤에 따로 분리하고 이유를 원래 테이블에 남기지 않는다")
    void separateCompleted_laterRefunds_areSeparatedOnce() {
        // Given
        AdminBrowser buyer = member("refunded");
        PaymentTestSupport.Opened opened = shop.pay(CommerceFixtures.service(CommerceFixtures.memberId("refunded"),
                AMOUNT));
        OrderView order = opened.order();
        shop.supply(order);
        WithdrawalTestSupport.leave(buyer);
        clock.advance(Duration.ofDays(1));

        // When
        agree(order, 1_000, "김구매 님과 전화로 합의함");
        shop.payments()
                .awaitRefunds(opened, "SUCCEEDED module 1000");
        records.purgeExpired();
        records.purgeExpired();
        List<String> first = separated(order);
        clock.advance(Duration.ofDays(1));
        agree(order, 2_000, "김구매 님이 다시 요청함");
        shop.payments()
                .awaitRefunds(opened, "SUCCEEDED module 1000", "SUCCEEDED module 2000");
        records.purgeExpired();

        // Then
        assertThat(first).hasSize(2);
        assertThat(first.getLast()).contains("1,000원", "김구매 님과 전화로 합의함");
        assertThat(separated(order)).hasSize(3)
                .last()
                .asString()
                .contains("2,000원", "김구매 님이 다시 요청함")
                .doesNotContain("1,000원");
        assertThat(remains("김구매")).isEmpty();
    }

    @Test
    @DisplayName("분리한 뒤에 접수한 청약철회는 새로 알린 주소로 결과를 보내고, 끝나면 따로 분리해 새 주소를 남기지 않는다")
    void separateCompleted_laterWithdrawal_isSeparatedAgain() {
        // Given
        AdminBrowser buyer = member("later");
        PaymentTestSupport.Opened opened = shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId("later"),
                AMOUNT));
        OrderView order = opened.order();
        shop.supply(order);
        WithdrawalTestSupport.leave(buyer);
        clock.advance(Duration.ofDays(3));
        WithdrawalView later = withdrawals.request(WithdrawalRequest.builder(order.id(), WithdrawalGround.NOT_AS_AGREED,
                WithdrawalChannel.EMAIL)
                .detail("금이 가 있어요")
                .contact("박연락", "contact@example.com")
                .build());

        // When
        withdrawals.accept(later.id(), WithdrawalAcceptance.whole(AMOUNT));
        shop.payments()
                .awaitRefunds(opened, "SUCCEEDED module 10000");
        shop.sendMails();
        records.purgeExpired();
        records.purgeExpired();

        // Then
        assertThat(mails.to("contact@example.com")).hasSize(3);
        assertThat(mails.to(WithdrawalTestSupport.BUYER)).noneMatch(mail -> mail.subject()
                .contains("청약철회"));
        assertThat(separated(order)).hasSize(2)
                .last()
                .asString()
                .contains("CONTRACT 박연락", "금이 가 있어요", "10,000원");
        assertThat(remains("박연락", "contact@example.com", "금이 가")).isEmpty();
    }

    private void withdrawLater(OrderView order, PaymentTestSupport.Opened opened, String... refunded) {
        clock.advance(Duration.ofDays(1));
        WithdrawalView later = withdrawals.request(WithdrawalRequest.builder(order.id(), WithdrawalGround.NOT_AS_AGREED,
                WithdrawalChannel.EMAIL)
                .item(1, 1)
                .build());
        withdrawals.accept(later.id(), WithdrawalAcceptance.whole(1_000));
        shop.payments()
                .awaitRefunds(opened, refunded);
        records.purgeExpired();
    }

    @Test
    @DisplayName("주문에 등록한 법적 보류는 분리한 뒤에 접수한 청약철회의 기록에도 적용되고, 보류를 해제하면 모두 파기한다")
    void purge_heldOrder_keepsLaterRecordsUntilReleased() {
        // Given
        AdminBrowser buyer = member("held");
        PaymentTestSupport.Opened opened = shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId("held"),
                1_000, 10));
        OrderView order = opened.order();
        shop.supply(order);
        WithdrawalTestSupport.leave(buyer);
        withdrawLater(order, opened, "SUCCEEDED module 1000");
        withdrawLater(order, opened, "SUCCEEDED module 1000", "SUCCEEDED module 1000");
        int before = separated(order).size();
        clock.advance(Duration.ofDays(365L * 5 + 10));
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        long hold = admin.json(admin.postJson(HOLDS, "{\"targetType\":\"" + source.holdType()
                .type() + "\",\"targetId\":" + order.id()
                + ",\"basis\":\"OTHER\",\"reason\":\"소비자 분쟁 조정이 끝나지 않음\",\"expiresOn\":\"" + KstTime.today(clock)
                        .plusDays(30)
                + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}"))
                .get("id")
                .asLong();

        // When
        records.purgeExpired();
        int whileHeld = separated(order).size();
        boolean orderKept = shop.orders()
                .find(order.id())
                .isPresent();
        int released = admin.postJson(HOLDS + "/" + hold + "/release", "{\"reason\":\"조정이 끝남\",\"version\":0}")
                .getStatus();
        records.purgeExpired();

        // Then
        assertThat(List.of(before, whileHeld)).containsExactly(3, 3);
        assertThat(orderKept).isTrue();
        assertThat(released).isBetween(200, 204);
        assertThat(separated(order)).isEmpty();
        assertThat(shop.orders()
                .find(order.id())).isEmpty();
    }

    @Test
    @DisplayName("무효가 된 주문은 보존 기간이 지나면 삭제한다")
    void purge_voidOrder_isDeletedAfterRetention() {
        // Given
        OrderView order = shop.payments()
                .place(AMOUNT);
        shop.orders()
                .voidPending(order.id(), "구매자가 취소함");

        // When
        clock.advance(Duration.ofDays(365L * 5 + 10));
        records.purgeExpired();

        // Then
        assertThat(shop.orders()
                .find(order.id())).isEmpty();
    }

    @Test
    @DisplayName("확인한 지 90일이 지나도 공급의 완료를 기록하지 않은 주문을 관리자에게 알린다")
    void alerts_unsuppliedOrder_isShownAfterNinetyDays() {
        // Given
        shop.payments()
                .paid(AMOUNT);
        clock.advance(Duration.ofDays(90));
        String before = alerts(admins.loginAsSuperAdmin());

        // When
        clock.advance(Duration.ofDays(1));
        String after = alerts(admins.loginAsSuperAdmin());

        // Then
        assertThat(before).doesNotContain("commerce-order-unsupplied");
        assertThat(after).contains("commerce-order-unsupplied");
    }

    @Test
    @DisplayName("공개 준비 목록은 토요일을 영업일로 계산하는지 선택하게 한다")
    void launchChecklist_saturdayNotChosen_isListed() {
        // When
        AdminBrowser admin = admins.loginAsSuperAdmin();

        // Then
        assertThat(admin.json(admin.get("/api/admin/dashboard/launch-checklist"))
                .get("steps")
                .valueStream()
                .filter(step -> step.get("code")
                        .asString()
                        .equals("sales-business-days"))
                .map(Object::toString)).singleElement()
                .asString()
                .contains("환급 기한에서 토요일의 처리", "제18조 ②");
    }
}
