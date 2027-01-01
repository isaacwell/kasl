package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.alerts;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.ContractDocuments;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.ContractDocumentView;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** 계약 내용을 적은 문서(전자상거래법 제13조 제2항): 주문이 확인되면 작성해 보내고, 발송 결과로 청약철회 기간의 시작을 정한다. */
@WithdrawalIntegrationTest
class ContractDocumentTest {

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private ContractDocuments documents;

    @Autowired
    private Withdrawals withdrawals;

    @Autowired
    private OrderCompletion completion;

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

    private ContractDocumentView document(OrderView order) {
        return documents.find(order.id())
                .orElseThrow();
    }

    @Test
    @DisplayName("문서에는 법이 정한 항목과 입력한 판매자 정보, 주문할 때 표시한 상품의 정보와 제한이 있고, 메일과 내용이 같다")
    void confirmed_goodsOrder_writesEveryItem() {
        // Given
        shop.enterSeller();

        // When
        OrderView order = shop.pay(CommerceFixtures.engraved(CommerceFixtures.member("buyer")))
                .order();

        // Then
        String text = document(order).text();
        assertThat(text).contains("1. 판매자", "2. 상품과 상품 정보", "3. 가격과 지급 방법", "4. 공급 방법과 공급 시기", "5. 청약철회와 계약 해제",
                "6. 교환, 반품", "7. 전송과 설치", "8. 소비자 피해의 보상", "9. 거래에 관한 약관", "10. 구매안전서비스", "11. 미성년자의 계약");
        assertThat(text).contains("대표자: 김하늘", "주소: 서울특별시 중구 세종대로 110", "전화번호: 02-0000-0000",
                "사업자등록번호: 123-45-67891", "제2026-서울중구-0000호 서울특별시 중구청", "제공자 하늘페이");
        assertThat(text).contains("구매자: 김구매", "이수령, 예시시 예시로 1", "이름을 새긴 컵 (파란색)", "단가 12,000원, 수량 2개, 금액 24,000원",
                "재질: 도자기", "첫 구매 할인: -1,000원", "총금액: 26,000원", "주문을 확인한 날부터 3일 안에 발송합니다.", "이름을 새긴 상품은 다시 판매할 수 없어",
                "[청약철회 서식]", "주문 번호: " + order.orderNumber(), "연 15%");
        assertThat(shop.mailsToBuyer()).singleElement()
                .satisfies(mail -> {
                    assertThat(mail.subject()).contains(order.orderNumber());
                    assertThat(mail.text()).contains("대표자: 김하늘", "이름을 새긴 컵 (파란색)", "연 15%");
                });
    }

    @Test
    @DisplayName("이름과 전화번호가 없는 0원 주문도 전자우편주소로 문서를 작성해 보내고, 문구에 채우지 않은 자리가 없다")
    void confirmed_freeOrderWithoutName_isSent() {
        // Given
        OrderView order = shop.payments()
                .place(0);

        // When
        completion.completeFree(order.id(), List.of());

        // Then
        assertThat(document(order).text()).contains("구매자: buyer@example.com", "구매자가 지급할 금액이 없습니다",
                "판매자의 정보가 입력되지 않았습니다")
                .doesNotContain("null", "{0}", "{1}");
        assertThat(shop.mailsToBuyer()).hasSize(1);
        assertThat(document(order).sentAt()).isNotNull();
    }

    @Test
    @DisplayName("문서를 보내지 못하면 청약철회 기간이 시작하지 않고 관리자에게 알리며, 다시 보내면 보낸 날부터 기간이 시작한다")
    void applyDeliveries_failedMail_delaysPeriodUntilResent() {
        // Given
        shop.enterSeller();
        mails.failing(true);
        OrderView order = shop.paidGoods(10_000)
                .order();
        shop.supply(order);
        shop.sendMails();
        clock.advance(Duration.ofHours(25));

        // When
        shop.sendMails();
        ContractDocumentView failed = document(order);
        WithdrawalEligibility before = withdrawals.eligibility(order.id());
        String alerts = alerts(admins.loginAsSuperAdmin());
        clock.advance(Duration.ofDays(20));
        mails.failing(false);
        documents.resend(order.id());
        shop.sendMails();
        WithdrawalEligibility after = withdrawals.eligibility(order.id());

        // Then
        assertThat(failed.sentAt()).isNull();
        assertThat(failed.deliveryFailedAt()).isNotNull();
        assertThat(alerts).contains("commerce-contract-undelivered");
        assertThat(before.open()).isTrue();
        assertThat(before.until()).isEmpty();
        // 1월 22일에 다시 보냈고 7일 뒤는 1월 29일이다
        assertThat(after.until()).contains(LocalDate.of(2026, 1, 29));
        assertThat(CommerceFixtures.audits()).contains("commerce.contract.resend");
        assertThat(shop.mailsToBuyer()
                .getLast()
                .subject()).contains("다시");
    }

    @Test
    @DisplayName("반환 비용은 금액이나 산정하는 방법으로 표시하고, 판매자가 부담하면 추가로 부담하는 비용이 없다고 표시한다")
    void confirmed_returnCost_isWritten() {
        // Given
        Map<ReturnCost, String> expected = Map.of(ReturnCost.buyerPays(4_500), "반환할 때의 비용 4,500원입니다",
                ReturnCost.buyerPaysBy("무게 1kg마다 2,000원"), "다음 방법으로 산정합니다: 무게 1kg마다 2,000원",
                ReturnCost.sellerPays(), "반환할 때의 비용도 판매자가 부담하므로");

        // When & Then
        expected.forEach((cost, text) -> {
            OrderView order = shop
                    .pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.member("cost" + System.nanoTime()),
                            10_000)
                            .returnCost(cost))
                    .order();
            assertThat(document(order).text()).contains(text);
            assertThat(order.returnCost()).contains(cost);
        });
    }

    @Test
    @DisplayName("영어로 주문한 구매자에게는 영어로 작성한다")
    void confirmed_englishOrder_isWrittenInEnglish() {
        // When
        OrderView order = shop.pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.member("english"), 10_000)
                .locale(java.util.Locale.ENGLISH))
                .order();

        CommerceFixtures.superuser()
                .sql("UPDATE kasl.member SET locale = 'ko'")
                .update();

        // Then
        assertThat(document(order).text()).contains("Contract terms", "5. Withdrawal", "KRW 10,000", "KRW 3,000",
                "[Withdrawal form]");
        assertThat(document(order).locale()).as("구매자의 언어가 달라진 뒤의 문서의 언어")
                .isEqualTo("en");
    }
}
