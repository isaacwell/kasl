package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.ContractDocuments;
import dev.isaacwell.kasl.commerce.internal.OrderNotices;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminSubscriptionSummary;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.MySubscriptionSummary;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminTestClient;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** 구매자가 확인하는 정기 결제의 조건: 대금이 실제로 결제되는 날과 금액만 결제일로 표시한다. 테스트의 첫 날짜는 2026년 1월 1일이다. */
@PaymentIntegrationTest
class RecurringTermsNoticeTest {

    @Autowired
    private ApplicationContext context;

    private RecurringSupport recurring;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
    }

    private OrderView order(long firstWon, int introCycles) {
        RecurringTerms.Builder terms = RecurringSupport.monthly();
        return recurring.place(CommerceFixtures.member("m" + System.nanoTime()), firstWon, (introCycles == 0
                ? terms
                : terms.introCycles(introCycles)).build());
    }

    private String notice(OrderView order, Locale locale) {
        return context.getBean(OrderNotices.class)
                .of(recurring.payments.store()
                        .require(order.id()), locale)
                .stream()
                .filter(notice -> notice.item()
                        .equals(OrderNotices.RECURRING_TERMS))
                .map(OrderNotices.Notice::text)
                .findFirst()
                .orElseThrow();
    }

    @ParameterizedTest(name = "처음 금액 {0}원, {1}회차")
    @DisplayName("고지에는 대금이 결제되는 날과 그 금액만 결제일로 표시하고, 할인·무료가 있으면 정상 금액이 시작되는 날도 표시한다")
    @CsvSource(delimiter = '|', textBlock = """
            9900 | 0 | 1개월마다 9,900원이 등록한 결제 수단으로 자동 결제되며, 다음 결제일은 2026. 2. 1.입니다.
            0    | 1 | 처음 1회차는 무료라 결제되는 대금이 없습니다. 처음 결제하는 날은 2026. 2. 1.이고, 그날부터 정상 금액 9,900원이
            0    | 3 | 처음 3회차는 무료라 결제되는 대금이 없습니다. 처음 결제하는 날은 2026. 4. 1.이고, 그날부터 정상 금액 9,900원이
            4900 | 1 | 처음 1회차는 할인 금액 4,900원입니다. 다음 결제일은 2026. 2. 1.이고, 그날부터 정상 금액 9,900원이
            4900 | 3 | 다음 결제일은 2026. 2. 1.이고 할인 금액 4,900원이 결제됩니다. 2026. 4. 1.부터는 정상 금액 9,900원이
            9900 | 3 | 1개월마다 9,900원이 등록한 결제 수단으로 자동 결제되며, 다음 결제일은 2026. 2. 1.입니다.
            """)
    void of_eachIntro_showsOnlyDatesThatCharge(long firstWon, int introCycles, String expected) {
        assertThat(notice(order(firstWon, introCycles), Locale.KOREAN)).contains(expected);
    }

    @ParameterizedTest(name = "처음 금액 {0}원, {1}회차")
    @DisplayName("영어 고지도 같은 날짜와 금액을 표시한다")
    @CsvSource(delimiter = '|', textBlock = """
            0    | 3 | The first payment date is Apr 1, 2026. From that date, the regular price of KRW 9,900
            4900 | 1 | The next payment date is Feb 1, 2026. From that date, the regular price of KRW 9,900
            4900 | 3 | The next payment date is Feb 1, 2026, when KRW 4,900 is charged. From Apr 1, 2026, the regular price
            """)
    void of_english_showsSameDates(long firstWon, int introCycles, String expected) {
        assertThat(notice(order(firstWon, introCycles), Locale.ENGLISH)).contains(expected);
    }

    @Test
    @DisplayName("무료가 3회차이면 화면의 필드, 계약 내용을 적은 문서, 동의를 받는 금액 변경이 모두 4회차의 날짜를 정상 금액의 첫 결제일로 사용한다")
    void subscribe_threeFreeCycles_usesSameRegularChargeDate() {
        // Given
        OrderView order = order(0, 3);
        LocalDate field = recurring.operations.regularChargeIfStartedToday(RecurringSupport.monthly()
                .introCycles(3)
                .build());

        // When
        long id = recurring.subscribe(order);

        // Then
        assertThat(field).isEqualTo("2026-04-01");
        assertThat(context.getBean(ContractDocuments.class)
                .find(order.id())
                .orElseThrow()
                .text()).contains("처음 결제하는 날은 2026. 4. 1.이고")
                .doesNotContain("2026. 2. 1.");
        assertThat(recurring.operations.get(id)
                .priceConsents()).singleElement()
                .satisfies(change -> assertThat(change.appliesOn()).isEqualTo(field));
    }

    @Test
    @DisplayName("회차 주문에는 그 사이에 이용약관이 변경되었어도 첫 주문의 버전을 적용한다")
    void cycleOrder_termsChanged_keepsVersionOfFirstOrder() {
        // Given
        AdminTestClient admins = context.getBean(AdminTestClient.class);
        admins.enforceRequiredDocuments();
        long subscription = recurring.subscribe();
        recurring.deliver();
        admins.enforceDocument(PolicyKind.TERMS);

        // When
        recurring.chargeOn("2026-02-01");

        // Then
        assertThat(CommerceFixtures.superuser()
                .sql("SELECT d.body_text FROM kasl.commerce_contract_document d JOIN kasl.commerce_order o"
                        + " ON o.id = d.order_id WHERE o.subscription_id = :id ORDER BY o.cycle_no")
                .param("id", subscription)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list()).hasSize(2)
                .allSatisfy(text -> assertThat(text).contains("이용약관(버전 1)", "/terms/1\n"));
    }

    @Test
    @DisplayName("회차 주문의 계약 문서에도 판매자의 주소가 없으면, 다시 보낼 때 그 회차의 내용을 유지한 새 문서를 작성한다")
    void resend_cycleOrder_rewritesDocumentOfCycle() {
        // Given
        long subscription = recurring.subscribe();
        recurring.deliver();
        recurring.chargeOn("2026-02-01");
        long cycleOrder = CommerceFixtures.superuser()
                .sql("SELECT id FROM kasl.commerce_order WHERE subscription_id = :id AND cycle_no = 2")
                .param("id", subscription)
                .query(Long.class)
                .single();
        ContractDocuments documents = context.getBean(ContractDocuments.class);
        String before = documents.find(cycleOrder)
                .orElseThrow()
                .text();

        // When
        try {
            WithdrawalTestSupport.Shop.enterSeller(context.getBean(AdminTestClient.class));
            documents.resend(cycleOrder);
        } finally {
            WithdrawalTestSupport.Shop.clearSeller(context.getBean(Settings.class));
        }

        // Then
        assertThat(before).contains("정기 결제", "판매자의 정보가 입력되지 않았습니다");
        assertThat(documents.find(cycleOrder)).hasValueSatisfying(document -> {
            assertThat(document.rewritten()).isTrue();
            assertThat(document.text()).contains("주소: 서울특별시 중구 세종대로 110");
            assertThat(document.text()
                    .lines()).containsAll(ContractDocumentRewriteTest.withoutSeller(before));
        });
    }

    @Test
    @DisplayName("처음 회차의 할인·무료가 없으면 정상 금액을 처음 결제하는 날이 없다")
    void regularChargeIfStartedToday_noIntro_isNull() {
        assertThat(recurring.operations.regularChargeIfStartedToday(RecurringSupport.monthly()
                .build())).isNull();
    }

    @Test
    @DisplayName("무료 기간에는 결제 예정을 알리지 않고, 구매자와 관리자의 화면이 정상 금액을 처음 결제하는 날과 금액을 다음 결제일로 표시한다")
    void freeCycles_sendNoPreChargeAndShowFirstPayment() {
        // Given
        long id = recurring.subscribe(order(0, 3));
        recurring.deliver();

        // When
        recurring.chargeOn("2026-02-01");
        List<String> subjects = recurring.deliveredSubjects();
        MySubscriptionSummary buyer = recurring.operations.mine(recurring.memberOf(id))
                .getFirst();
        AdminSubscriptionSummary admin = recurring.operations.get(id)
                .summary();

        // Then
        assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
        assertThat(subjects).noneMatch(
                subject -> subject.contains("결제 예정 안내:") || subject.contains("결제 완료 안내:"));
        assertThat(buyer.nextChargeOn()).isEqualTo("2026-04-01");
        assertThat(buyer.nextChargeWon()).isEqualTo(9_900);
        assertThat(admin.nextChargeOn()).isEqualTo(buyer.nextChargeOn());
        assertThat(admin.nextChargeWon()).isEqualTo(buyer.nextChargeWon());
    }

    @Test
    @DisplayName("다음 기간도 무료이면 종료일 통지가 결제된다고 알리지 않고 처음 결제하는 날을 알리며, 해지 예약을 취소할 때도 그날을 알린다")
    void freeYears_endDateAndUndoTellFirstPayment() {
        // Given
        OrderView order = recurring.place(CommerceFixtures.member("m" + System.nanoTime()), 0, RecurringTerms.builder(
                CycleUnit.YEAR, 1, RecurringSupport.PRICE)
                .introCycles(2)
                .build());
        long id = recurring.subscribe(order);
        recurring.deliver();

        // When
        recurring.subscriptions.cancel(id, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));
        recurring.operations.undoCancel(recurring.memberOf(id), id, Locale.KOREAN);
        MailMessage undone = recurring.deliver()
                .getLast();
        recurring.moveTo("2026-12-01");
        recurring.jobs.runNotices();
        List<MailMessage> endDate = recurring.deliver();

        // Then
        assertThat(undone.text()).contains("다음 결제일: 2028. 1. 1.");
        assertThat(endDate).singleElement()
                .satisfies(mail -> assertThat(mail.text())
                        .contains("이용 기간의 종료일: 2026. 12. 31.", "다음 기간의 시작일: 2027. 1. 1.",
                                "다음 결제일: 2028. 1. 1.", "다음 결제 금액: 9,900원")
                        .doesNotContain("대금이 결제됩니다"));
    }
}
