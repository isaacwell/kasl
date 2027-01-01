package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.TradeRecordContractTest;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/** 주문의 거래 기록이 분리와 파기의 계약을 지키는지. */
@WithdrawalIntegrationTest
class OrderTradeRecordContractTest extends TradeRecordContractTest {

    @Autowired
    private WithdrawalTestSupport.Shop shop;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    private final Map<Long, AdminBrowser> members = new HashMap<>();

    @BeforeEach
    void resetShop() {
        shop.reset();
        members.clear();
    }

    @Override
    protected String sourceKey() {
        return "commerce-order";
    }

    @Override
    protected long createMember() {
        String name = "trade" + members.size();
        AdminBrowser browser = CommerceFixtures.login(admins, mails, name);
        long id = CommerceFixtures.memberId(name);
        members.put(id, browser);
        return id;
    }

    @Override
    protected long createTrade(long memberId, String buyerName) {
        return shop.pay(OrderRequest.builder(Buyer.member(memberId, WithdrawalTestSupport.BUYER)
                .withName(buyerName))
                .line(OrderLine.builder(SalesKind.GOODS, "컵", 10_000, 1)
                        .build())
                .returnCost(ReturnCost.sellerPays())
                .recipient(Recipient.of(buyerName, "010-0000-0001", "예시시 예시로 1")))
                .order()
                .id();
    }

    @Override
    protected void completeTrade(long id) {
        shop.supply(shop.orders()
                .find(id)
                .orElseThrow());
    }

    @Override
    protected void withdraw(long memberId) {
        assertThat(WithdrawalTestSupport.leave(Objects.requireNonNull(members.get(memberId), "로그인한 회원"))).as("탈퇴 응답")
                .isEqualTo(204);
    }
}
