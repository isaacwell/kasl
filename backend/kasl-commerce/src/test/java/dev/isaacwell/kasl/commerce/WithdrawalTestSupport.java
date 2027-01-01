package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.document.ContractDocumentService;
import dev.isaacwell.kasl.commerce.internal.withdrawal.SubscriptionLink;
import dev.isaacwell.kasl.legal.SalesKind;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.sales.internal.BusinessInfo;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** 청약철회 테스트의 도우미: 사이트의 처리를 기록하고, 결제까지 마친 주문을 만든다. */
@TestConfiguration(proxyBeanMethods = false)
class WithdrawalTestSupport {

    static final String BUYER = "buyer@example.com";

    private static final String SELLER = "/api/admin/business-info";

    @Bean
    Recorder withdrawalRecorder() {
        return new Recorder();
    }

    @Bean
    @Primary
    Link testSubscriptionLink() {
        return new Link();
    }

    @Bean
    Shop shop(PaymentTestSupport.Payments payments, Orders orders, MutableClock clock, Recorder recorder, Link link,
            Settings settings, ContractDocumentService documents, MailOutbox outbox, CapturedMails mails) {
        return new Shop(payments, orders, clock, recorder, link, settings, documents, outbox, mails);
    }

    /** 사이트의 처리. 끝까지 실행된 호출을 순서대로 기록한다. */
    static final class Recorder implements OrderTransactionHandler {

        private final List<String> calls = new CopyOnWriteArrayList<>();

        private final AtomicInteger failures = new AtomicInteger();

        @Override
        public void withdrawalRequested(WithdrawalView withdrawal) {
            record("requested", withdrawal);
        }

        @Override
        public void withdrawalAccepted(WithdrawalView withdrawal) {
            record("accepted", withdrawal);
        }

        @Override
        public void withdrawalRejected(WithdrawalView withdrawal) {
            record("rejected", withdrawal);
        }

        @Override
        public void withdrawalCancelled(WithdrawalView withdrawal) {
            record("cancelled", withdrawal);
        }

        private void record(String name, WithdrawalView withdrawal) {
            if (failures.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
                throw new IllegalStateException("사이트의 처리 실패: " + withdrawal.id());
            }
            calls.add(name);
        }

        void failNext(int times) {
            failures.set(times);
        }

        List<String> calls() {
            return List.copyOf(calls);
        }
    }

    /** 정기 결제의 종료를 대신해 호출만 기록한다. */
    static final class Link implements SubscriptionLink {

        private final List<String> calls = new CopyOnWriteArrayList<>();

        @Override
        public void lockForOrder(long orderId) {
            calls.add("lock");
        }

        @Override
        public void withdrawn(StoredOrder order, String actor) {
            calls.add("withdrawn " + order.status());
        }

        List<String> calls() {
            return List.copyOf(calls);
        }
    }

    /** 결제까지 마친 주문과 응답을 만든다. */
    record Shop(PaymentTestSupport.Payments payments, Orders orders, MutableClock clock, Recorder recorder,
            Link link, Settings settings, ContractDocumentService documents, MailOutbox outbox, CapturedMails mails) {

        void reset() {
            clearSeller(settings);
            payments.reset();
            recorder.calls.clear();
            recorder.failNext(0);
            link.calls.clear();
        }

        static void clearSeller(Settings settings) {
            for (SettingKey<?> key : BusinessInfo.settingKeys()) {
                settings.reset(key, null, SettingChange.withoutReason());
            }
            // 다른 테스트가 테이블을 먼저 비워 저장된 값이 없으면 reset이 캐시를 비우지 않아 앞 테스트의 값이 남는다
            settings.invalidate();
        }

        /** 판매자의 정보를 입력한다. 계약 문서에 판매자의 주소가 있어야 청약철회 기간이 시작한다. */
        void enterSeller() {
            enterSeller(payments.admins());
        }

        static void enterSeller(AdminTestClient admins) {
            AdminBrowser admin = admins.loginAsSuperAdmin();
            String version = admin.json(admin.get(SELLER))
                    .get("version")
                    .asString();
            assertThat(admin.putJson(SELLER, """
                    {"representative": "김하늘", "address": "서울특별시 중구 세종대로 110", "complaintAddress": "",
                     "phone": "02-0000-0000", "email": "help@example.org", "registrationNumber": "123-45-67891",
                     "mailOrderReport": "REPORTED", "mailOrderNumber": "제2026-서울중구-0000호",
                     "mailOrderAgency": "서울특별시 중구청", "hostingProvider": "예시호스팅", "purchaseSafety": "DEPOSIT",
                     "purchaseSafetyProvider": "하늘페이", "purchaseSafetyRegistration": "02-004-00000",
                     "purchaseSafetyUrl": "https://example.org/escrow", "version": "%s"}
                    """.formatted(version))
                    .getStatus()).as("판매자 정보의 저장")
                    .isLessThan(300);
        }

        /** 제한이 없는 물건의 주문. */
        static OrderRequest.Builder goods(long memberId, long priceWon) {
            return goods(memberId, priceWon, 1);
        }

        /** 제한이 없는 물건을 여러 개 주문한다. 반환 비용은 구매자가 3,000원을 부담한다. */
        static OrderRequest.Builder goods(long memberId, long priceWon, int quantity) {
            return OrderRequest.builder(Buyer.member(memberId, BUYER))
                    .line(OrderLine.builder(SalesKind.GOODS, "컵", priceWon, quantity)
                            .build())
                    .returnCost(ReturnCost.buyerPays(3_000))
                    .recipient(Recipient.of("이수령", "010-0000-0001", "예시시 예시로 1"));
        }

        PaymentTestSupport.Opened pay(OrderRequest.Builder request) {
            PaymentTestSupport.Opened opened = payments.open(orders.place(request.build()));
            payments.comeBack(opened);
            return opened;
        }

        /** 결제까지 마친 물건의 주문. */
        PaymentTestSupport.Opened paidGoods(long priceWon) {
            return pay(goods(CommerceFixtures.member("m" + System.nanoTime()), priceWon));
        }

        /** 지금 발송하고 받은 것으로 기록한다. */
        void supply(OrderView order) {
            orders.reportSupply(SupplyReport.completed(order.id(), clock.instant()));
        }

        /** 발송함의 메일을 모두 보내고 결과를 계약 문서에 반영한다. */
        void sendMails() {
            outbox.deliverPending();
            documents.applyDeliveries();
        }

        /** 구매자에게 보낸 메일. */
        List<MailMessage> mailsToBuyer() {
            sendMails();
            return mails.to(BUYER);
        }

        OrderStatus status(OrderView order) {
            return orders.find(order.id())
                    .orElseThrow()
                    .status();
        }
    }

    /** 회원이 탈퇴한다. {@link CommerceFixtures#login}이 가입할 때 사용한 비밀번호로 확인한다. */
    static int leave(AdminBrowser member) {
        return member.postJson("/api/member/me/withdrawal", "{\"currentPassword\":\"quiet river 9 lamps\""
                + ",\"contentChoice\":\"DELETE\"}")
                .getStatus();
    }

    static WithdrawalRequest request(OrderView order, WithdrawalGround ground) {
        return WithdrawalRequest.builder(order.id(), ground, WithdrawalChannel.EMAIL)
                .build();
    }

    /** 점검 알림의 종류와 이유. */
    static String alerts(AdminBrowser admin) {
        return admin.json(admin.get("/api/admin/dashboard/review-alerts"))
                .valueStream()
                .map(Object::toString)
                .collect(Collectors.joining("\n"));
    }

    static String single(String sql, long id) {
        return CommerceFixtures.superuser()
                .sql(sql)
                .param("id", id)
                .query(String.class)
                .single();
    }
}
