package dev.isaacwell.kasl.commerce;

import static dev.isaacwell.kasl.commerce.WithdrawalTestSupport.alerts;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.internal.ContractDocuments;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.ContractDocumentView;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 판매자의 주소가 없는 계약 문서의 재작성. 주소가 없는 문서를 받으면 청약철회 기간이 시작하지 않으므로(전자상거래법 제17조 제1항 제2호), 다시 보낼 때 현재의 사업자 정보를 추가한 새 문서를 작성한다.
 * 테스트의 첫 날짜는 2026년 1월 1일이다.
 */
@WithdrawalIntegrationTest
class ContractDocumentRewriteTest {

    private static final String ADDRESS = "주소: 서울특별시 중구 세종대로 110";

    private static final String RESEND = "/api/admin/commerce/orders/%d/contract/resend";

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private ContractDocuments documents;

    @Autowired
    private Withdrawals withdrawals;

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

    /** 판매자의 정보가 없어서 기재된 줄을 제외한 본문의 줄. */
    static List<String> withoutSeller(String text) {
        return text.lines()
                .filter(line -> !line.startsWith("판매자의 정보가 입력되지") && !line.startsWith("받는 사람(판매자):")
                        && !line.startsWith("판매자가 등록한 구매안전서비스가 없습니다"))
                .toList();
    }

    private ContractDocumentView document(OrderView order) {
        return documents.find(order.id())
                .orElseThrow();
    }

    /** 저장된 모든 문서. 작성한 순서다. */
    private static List<String> stored(OrderView order) {
        return CommerceFixtures.superuser()
                .sql("SELECT concat_ws(' ', seller_address_included, body_hash, created_at, sent_at, body_text)"
                        + " FROM kasl.commerce_contract_document WHERE order_id = :id ORDER BY id")
                .param("id", order.id())
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    @Test
    @DisplayName("사업자 정보를 입력하고 다시 보내면 판매자의 정보만 추가한 새 문서를 보내고, 이전 문서는 그대로 보존한다")
    void resend_documentWithoutAddress_sendsNewDocumentAndKeepsEarlier() {
        // Given
        OrderView order = shop.pay(CommerceFixtures.engraved(CommerceFixtures.member("buyer")))
                .order();
        shop.sendMails();
        ContractDocumentView earlier = document(order);
        List<String> storedEarlier = stored(order);
        clock.advance(Duration.ofDays(4));
        shop.enterSeller();

        // When
        documents.resend(order.id());

        // Then
        MailMessage mail = shop.mailsToBuyer()
                .getLast();
        ContractDocumentView rewritten = document(order);
        assertThat(earlier.rewritten()).isFalse();
        assertThat(rewritten.rewritten()).isTrue();
        assertThat(rewritten.createdAt()).isEqualTo(clock.instant());
        assertThat(rewritten.text()).contains(ADDRESS, "받는 사람(판매자): 김하늘", "전화번호 02-0000-0000", "제공자 하늘페이",
                "이 문서를 다시 작성한 때: 2026. 1. 5.")
                .doesNotContain("판매자의 정보가 입력되지 않았습니다");
        assertThat(rewritten.text()
                .lines()).as("주문이 확인된 때에 작성한 내용")
                .containsAll(withoutSeller(earlier.text()));
        assertThat(mail.subject()).contains("판매자의 정보를 추가하여", "다시 보내 드립니다", order.orderNumber());
        assertThat(mail.text()).contains(ADDRESS, "2026. 1. 5.", "청약철회 기간은 이 문서를 받은 날을 기준으로");
        assertThat(stored(order)).hasSize(2)
                .startsWith(storedEarlier.getFirst());
        assertThat(CommerceFixtures.audits()).contains("commerce.contract.rewrite")
                .doesNotContain("commerce.contract.resend");
    }

    @Test
    @DisplayName("주소가 있는 문서를 다시 보내면 사업자 정보가 달라졌어도 같은 본문을 보낸다")
    void resend_documentWithAddress_sendsSameText() {
        // Given
        OrderView order = shop.paidGoods(10_000)
                .order();
        shop.enterSeller();
        documents.resend(order.id());
        shop.sendMails();
        List<String> before = stored(order);
        WithdrawalTestSupport.Shop.clearSeller(shop.settings());

        // When
        documents.resend(order.id());

        // Then
        assertThat(stored(order)).isEqualTo(before);
        assertThat(shop.mailsToBuyer()
                .getLast()
                .text()).contains(ADDRESS, "판매자의 정보를 추가하여 2026. 1. 1.");
    }

    @Test
    @DisplayName("현재의 사업자 정보에도 주소가 없으면 보내지 않고, 주소를 입력할 화면을 알린다")
    void resend_sellerStillMissing_isRefused() {
        // Given
        OrderView order = shop.paidGoods(10_000)
                .order();
        AdminBrowser manager = admins.loginWith("commerce-orders:VIEW", "commerce-orders:UPDATE");
        int sent = shop.mailsToBuyer()
                .size();
        List<String> before = stored(order);

        // When
        var response = manager.postJson(RESEND.formatted(order.id()), "{}");

        // Then
        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(manager.json(response)
                .toString()).contains("판매자의 주소가 없어", "사업자 정보", "제17조 제1항 제2호");
        assertThatThrownBy(() -> documents.resend(order.id())).isInstanceOf(ConflictException.class);
        assertThat(shop.mailsToBuyer()).hasSize(sent);
        assertThat(stored(order)).isEqualTo(before);
        assertThat(CommerceFixtures.audits()).doesNotContain("commerce.contract.re");
    }

    @Test
    @DisplayName("상품을 먼저 받았으면 청약철회 기간은 주소가 있는 문서를 받은 날부터 시작하고, 그 문서를 보내기 전에는 시작하지 않는다")
    void period_goodsReceivedFirst_startsOnNewDocument() {
        // Given
        OrderView order = shop.paidGoods(10_000)
                .order();
        shop.sendMails();
        shop.supply(order);
        clock.advance(Duration.ofDays(11));
        WithdrawalEligibility before = withdrawals.eligibility(order.id());
        shop.enterSeller();

        // When
        documents.resend(order.id());
        WithdrawalEligibility queued = withdrawals.eligibility(order.id());
        shop.sendMails();

        // Then
        assertThat(before.until()).isEmpty();
        assertThat(before.open()).isTrue();
        assertThat(queued.until()).isEmpty();
        // 1월 12일에 새 문서를 받았고 7일 뒤는 1월 19일이다
        assertThat(withdrawals.eligibility(order.id())
                .until()).contains(LocalDate.of(2026, 1, 19));
    }

    @Test
    @DisplayName("주소가 있는 문서보다 상품을 늦게 받았으면 상품을 받은 날부터 기간을 계산한다")
    void period_goodsReceivedLater_startsOnReceipt() {
        // Given
        OrderView order = shop.paidGoods(10_000)
                .order();
        shop.enterSeller();
        documents.resend(order.id());
        shop.sendMails();
        clock.advance(Duration.ofDays(12));

        // When
        shop.supply(order);

        // Then: 1월 13일에 받았고 7일 뒤는 1월 20일이다
        assertThat(withdrawals.eligibility(order.id())
                .until()).contains(LocalDate.of(2026, 1, 20));
    }

    @Test
    @DisplayName("보내지 못한 이전 문서는 새 문서를 작성하면 관리자에게 알리지 않고, 새 문서를 보내지 못하면 알린다")
    void alerts_followLatestDocument() {
        // Given
        mails.failing(true);
        OrderView order = shop.paidGoods(10_000)
                .order();
        shop.sendMails();
        clock.advance(Duration.ofHours(25));
        shop.sendMails();
        String earlierFailed = alerts(admins.loginAsSuperAdmin());
        shop.enterSeller();

        // When
        documents.resend(order.id());
        String rewritten = alerts(admins.loginAsSuperAdmin());
        shop.sendMails();
        clock.advance(Duration.ofHours(25));
        shop.sendMails();
        String rewrittenFailed = alerts(admins.loginAsSuperAdmin());
        mails.failing(false);

        // Then
        assertThat(earlierFailed).contains("commerce-contract-undelivered");
        assertThat(rewritten).doesNotContain("commerce-contract-undelivered");
        assertThat(rewrittenFailed).contains("commerce-contract-undelivered");
        assertThat(document(order).deliveryFailedAt()).isNotNull();
    }

    @Test
    @DisplayName("동시에 여러 번 요청해도 새 문서는 하나만 작성하고, 나머지 요청은 그 문서를 다시 보낸다")
    void resend_concurrently_writesOneDocument() {
        // Given
        OrderView order = shop.paidGoods(10_000)
                .order();
        shop.enterSeller();
        int sent = shop.mailsToBuyer()
                .size();
        Callable<?> resend = () -> {
            documents.resend(order.id());
            return "성공";
        };

        // When
        List<Object> outcomes = CommerceFixtures.race(shop.payments()
                .transaction(), () -> store.lock(order.id()), Collections.nCopies(3, resend));

        // Then
        assertThat(outcomes).containsOnly("성공");
        assertThat(stored(order)).hasSize(2);
        assertThat(shop.mailsToBuyer()
                .stream()
                .skip(sent)).hasSize(3)
                .allSatisfy(mail -> assertThat(mail.text()).contains(ADDRESS));
        assertThat(CommerceFixtures.superuser()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'commerce.contract.rewrite'")
                .query(Integer.class)
                .single()).isEqualTo(1);
    }

    @Test
    @DisplayName("주문의 수정 권한이 있는 관리자만 다시 보낼 수 있고, 관리자에게는 두 문서를, 구매자에게는 새 문서를 표시한다")
    void resend_overHttp_requiresUpdatePermission() {
        // Given
        AdminBrowser buyer = CommerceFixtures.login(admins, mails, "reader");
        OrderView order = shop
                .pay(WithdrawalTestSupport.Shop.goods(CommerceFixtures.memberId("reader"), 10_000))
                .order();
        shop.enterSeller();
        AdminBrowser viewer = admins.loginWith("commerce-orders:VIEW");
        AdminBrowser manager = admins.loginWith("commerce-orders:VIEW", "commerce-orders:UPDATE");

        // When
        int refused = viewer.postJson(RESEND.formatted(order.id()), "{}")
                .getStatus();
        int documentsAfterRefusal = stored(order).size();
        JsonNode detail = manager.json(manager.postJson(RESEND.formatted(order.id()), "{}"));
        JsonNode shown = buyer.json(buyer.get(CommerceFixtures.ORDERS + "/" + order.orderNumber() + "/contract"));

        // Then
        assertThat(refused).isEqualTo(403);
        assertThat(documentsAfterRefusal).isEqualTo(1);
        assertThat(detail.get("contract")
                .get("sellerAddressIncluded")
                .asBoolean()).isTrue();
        assertThat(detail.get("earlierContracts")).singleElement()
                .satisfies(earlier -> assertThat(earlier.get("sellerAddressIncluded")
                        .asBoolean()).isFalse());
        assertThat(shown.get("rewritten")
                .asBoolean()).isTrue();
        assertThat(shown.get("text")
                .asString()).contains(ADDRESS);
    }
}
