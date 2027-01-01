package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.ContractDocuments;
import dev.isaacwell.kasl.commerce.internal.OrderNotices;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderTerms;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 계약 문서에 기재하는 이용약관(전자상거래법 제13조 제2항 제9호): 약관이 변경된 뒤에도 구매자가 주문할 때의 내용을 확인할 수 있어야 한다. 테스트의 첫 날짜는 2026년 1월 1일이다.
 */
@WithdrawalIntegrationTest
class OrderTermsTest {

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private ContractDocuments documents;

    @Autowired
    private OrderStore store;

    @Autowired
    private OrderNotices notices;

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

    private String terms(OrderView order) {
        return documents.find(order.id())
                .orElseThrow()
                .text()
                .lines()
                .filter(line -> line.contains("이용약관"))
                .findFirst()
                .orElseThrow();
    }

    /** 주문 확인 화면의 링크가 여는 버전과 표시하는 문구. */
    private static String shownTerms(JsonNode page) {
        return page.get("termsVersion") + " " + page.get("notices")
                .valueStream()
                .filter(notice -> OrderNotices.TERMS_OF_USE.equals(notice.get("item")
                        .asString()))
                .map(notice -> notice.get("text")
                        .asString())
                .collect(Collectors.joining());
    }

    private OrderView paid() {
        return shop.paidGoods(10_000)
                .order();
    }

    @Test
    @DisplayName("문서에 주문할 때의 약관의 시행일과 버전, 그 버전의 주소를 기재하고, 약관이 변경된 뒤에도 그 주소에서 같은 내용을 공개한다")
    void confirmed_termsChangedLater_keepsVersionOfOrder() {
        // Given
        admins.enforceRequiredDocuments();
        OrderView first = paid();
        String before = terms(first);
        clock.advance(Duration.ofDays(3));

        // When
        admins.enforceDocument(PolicyKind.TERMS);
        OrderView second = paid();
        shop.enterSeller();
        documents.resend(first.id());

        // Then
        AdminBrowser visitor = admins.newBrowser();
        JsonNode shown = visitor.json(visitor.get("/api/public/terms/versions/1"));
        assertThat(before).contains("2026. 1. 1.에 시행한", "(버전 1)")
                .endsWith("/terms/1");
        assertThat(terms(first)).as("판매자의 정보를 추가해 다시 작성한 문서의 약관")
                .isEqualTo(before);
        assertThat(terms(second)).contains("2026. 1. 4.에 시행한", "(버전 2)")
                .endsWith("/terms/2");
        assertThat(shown.get("status")
                .asString()).isEqualTo("ARCHIVED");
        assertThat(shown.get("version")
                .asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("주문을 만든 뒤 구매자가 확인하기 전에 약관이 변경되면 구매자가 확인할 때 시행 중인 버전을 적용한다")
    void confirm_termsChangedBefore_appliesVersionInForce() {
        // Given
        AdminBrowser buyer = CommerceFixtures.login(admins, mails, "terms");
        OrderView order = shop.orders()
                .place(CommerceFixtures.service(CommerceFixtures.memberId("terms"), 0)
                        .build());
        admins.enforceDocument(PolicyKind.TERMS);

        // When
        int status = CommerceFixtures.confirm(buyer, order.orderNumber())
                .getStatus();

        // Then
        assertThat(status).isEqualTo(200);
        assertThat(terms(order)).contains("(버전 2)")
                .endsWith("/terms/2");
    }

    @Test
    @DisplayName("주문 확인 화면에 적용될 약관의 버전과 시행일을 표시하고, 화면을 연 뒤 약관이 변경되면 변경된 약관을 표시해 다시 확인받는다")
    void confirm_termsChangedAfterPageOpened_asksAgain() {
        // Given
        AdminBrowser buyer = CommerceFixtures.login(admins, mails, "terms");
        OrderView order = shop.orders()
                .place(CommerceFixtures.service(CommerceFixtures.memberId("terms"), 0)
                        .build());
        JsonNode opened = CommerceFixtures.confirmation(buyer, order.orderNumber());
        admins.enforceDocument(PolicyKind.TERMS);

        // When
        String stale = CommerceFixtures.result(buyer, buyer.postJson(CommerceFixtures.ORDERS + "/" + order
                .orderNumber() + "/confirm", CommerceFixtures.confirmed(opened)));
        JsonNode reopened = CommerceFixtures.confirmation(buyer, order.orderNumber());
        int again = CommerceFixtures.confirm(buyer, order.orderNumber())
                .getStatus();

        // Then
        assertThat(shownTerms(opened)).isEqualTo("1 이 주문에는 판매자가 2026. 1. 1.에 시행한 이용약관(버전 1)이 적용됩니다.");
        assertThat(stale).isEqualTo("409 notices-changed");
        assertThat(shownTerms(reopened)).isEqualTo("2 이 주문에는 판매자가 2026. 1. 1.에 시행한 이용약관(버전 2)이 적용됩니다.");
        assertThat(again).isEqualTo(200);
        assertThat(terms(order)).contains("(버전 2)");
    }

    @Test
    @DisplayName("확인 요청을 처리하는 중에 약관이 변경되면 구매자가 확인한 버전을 적용한다")
    void recordConfirmations_termsChangedMeanwhile_keepsConfirmedVersion() {
        // Given
        admins.enforceRequiredDocuments();
        OrderView order = shop.orders()
                .place(CommerceFixtures.service(CommerceFixtures.member("terms"), 1_000)
                        .build());
        List<OrderNotices.Notice> confirmed = notices.ofConfirmation(store.require(order.id()), Locale.KOREAN);
        admins.enforceDocument(PolicyKind.TERMS);

        // When
        store.recordConfirmations(order.id(), confirmed, clock.instant());

        // Then
        assertThat(store.require(order.id())
                .termsOrNull()).extracting(OrderTerms::version)
                .isEqualTo(1);
    }

    @Test
    @DisplayName("시행 중인 이용약관이 없는 개발 환경에서도 주문할 수 있고, 문서에 약관이 없었다고 기재한다")
    void confirmed_noTerms_isWritten() {
        assertThat(List.of(terms(paid()))).containsExactly("주문할 때 시행 중인 사이트의 이용약관이 없었습니다.");
    }
}
