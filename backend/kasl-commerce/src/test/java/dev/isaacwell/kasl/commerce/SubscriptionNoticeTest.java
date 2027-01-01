package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** 구매자에게 보내는 통지의 시점과 중복 방지. */
@PaymentIntegrationTest
class SubscriptionNoticeTest {

    @Autowired
    private ApplicationContext context;

    private RecurringSupport recurring;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
    }

    private List<String> noticesOn(String date) {
        recurring.moveTo(date);
        recurring.deliver();
        recurring.jobs.runNotices();
        recurring.jobs.runNotices();
        return recurring.deliveredSubjects();
    }

    private long yearly() {
        return recurring.subscribe(recurring.place(RecurringTerms.builder(CycleUnit.YEAR, 1, RecurringSupport.PRICE)
                .build()));
    }

    @Test
    @DisplayName("월간 정기 결제는 결제 7일 전에 결제일과 금액, 해지하는 방법을 한 번만 알리고, 종료일은 따로 알리지 않는다")
    void runNotices_monthly_sendsPreChargeOnceSevenDaysBefore() {
        // Given
        long id = recurring.subscribe();

        // When
        List<String> early = noticesOn("2026-01-24");
        recurring.moveTo("2026-01-25");
        recurring.jobs.runNotices();
        recurring.jobs.runNotices();
        List<MailMessage> due = recurring.deliver();
        List<String> later = noticesOn("2026-01-31");

        // Then
        assertThat(early).isEmpty();
        assertThat(due).singleElement()
                .satisfies(mail -> {
                    assertThat(RecurringSupport.subject(mail)).isEqualTo("결제 예정 안내: 이용권");
                    assertThat(mail.text()).contains("2026. 2. 1.", "9,900원", "예시카드 0199", "/subscriptions/" + id
                            + "/cancel")
                            .doesNotContain("token");
                });
        assertThat(later).isEmpty();
        assertThat(recurring.notices(id)).containsExactly("PRE_CHARGE 2 1");
    }

    @Test
    @DisplayName("두 작업이 동시에 실행되어도 같은 통지를 한 번만 보낸다")
    void runNotices_twoJobs_sendsOnce() throws Exception {
        // Given
        long id = recurring.subscribe();
        recurring.moveTo("2026-01-25");
        recurring.deliver();
        Callable<Boolean> job = () -> {
            recurring.jobs.runNotices();
            return true;
        };

        // When
        try (var executor = Executors.newFixedThreadPool(2)) {
            for (var result : executor.invokeAll(List.of(job, job))) {
                result.get();
            }
        }

        // Then
        assertThat(recurring.deliveredSubjects()).containsExactly("결제 예정 안내: 이용권");
        assertThat(recurring.notices(id)).containsExactly("PRE_CHARGE 2 1");
    }

    @Test
    @DisplayName("주기가 2개월을 넘으면 기간이 끝나기 30일 전에 종료일을 알리고, 해지를 예약했으면 알리지 않는다")
    void runNotices_yearly_sendsEndDateThirtyDaysBefore() {
        // Given
        long id = yearly();
        long scheduled = yearly();
        recurring.subscriptions.cancel(scheduled, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));

        // When: 기간은 2026년 12월 31일에 끝난다
        List<String> early = noticesOn("2026-11-30");
        List<String> due = noticesOn("2026-12-01");

        // Then
        assertThat(early).isEmpty();
        assertThat(due).containsExactly("이용 기간 종료일 안내: 이용권");
        assertThat(recurring.notices(id)).containsExactly("END_DATE 1 1");
        assertThat(recurring.notices(scheduled)).isEmpty();
    }

    @Test
    @DisplayName("종료일 통지를 발송하지 못하면 법정 기한인 20일 전까지 다시 보내고, 그 뒤에는 담당자에게 알린다")
    void runNotices_endDateDeliveryFails_resendsUntilTwentyDaysBefore() {
        // Given
        long id = yearly();
        recurring.deliver();

        // When
        recurring.moveTo("2026-12-01");
        recurring.jobs.runNotices();
        CommerceFixtures.failMails();
        recurring.jobs.runFollowup();
        recurring.moveTo("2026-12-11");
        recurring.jobs.runNotices();
        List<String> resent = recurring.notices(id);
        CommerceFixtures.failMails();
        recurring.jobs.runFollowup();
        recurring.moveTo("2026-12-12");
        recurring.jobs.runNotices();

        // Then
        assertThat(resent).containsExactly("END_DATE 1 1", "END_DATE 1 2");
        assertThat(recurring.notices(id)).as("20일 전보다 늦으면 다시 보내지 않음")
                .isEqualTo(resent);
        assertThat(context.getBeansOfType(ReviewAlertProvider.class)
                .values()
                .stream()
                .flatMap(provider -> provider.reviewAlerts()
                        .stream())
                .map(ReviewAlert::reason)).contains("end-date-failed");
    }

    @Test
    @DisplayName("인상의 동의는 적용 30일 전에 요청하고, 응답하지 않으면 7일 전에 한 번 더 요청하며, 응답하면 더 보내지 않는다")
    void runNotices_priceChange_requestsConsentTwice() {
        // Given
        long silent = recurring.subscribe();
        long agreed = recurring.subscribe();
        recurring.subscriptions.announcePriceChange(PriceChange.forSubscriptions(List.of(silent, agreed), 12_900,
                LocalDate.of(2026, 3, 1), NoConsentAction.END, "제공 비용 상승"));
        recurring.chargeOn("2026-02-01");
        String request = "금액 변경 동의 요청: 이용권";

        // When
        List<String> first = recurring.notices(silent);
        recurring.operations.consent(recurring.memberOf(agreed), agreed, recurring.operations.priceChange(recurring
                .memberOf(agreed), agreed, Locale.KOREAN)
                .textHash(), Locale.KOREAN);
        List<String> onRequest = noticesOn("2026-02-02");
        List<String> between = noticesOn("2026-02-21");
        List<String> again = noticesOn("2026-02-22");
        List<String> after = noticesOn("2026-02-25");

        // Then
        assertThat(first).containsExactly("PRE_CHARGE 2 1");
        assertThat(onRequest).containsExactly(request);
        assertThat(between).isEmpty();
        assertThat(again).as("이용 중인 두 구매자의 결제 예정 안내와 응답하지 않은 구매자의 동의 요청")
                .containsExactlyInAnyOrder("결제 예정 안내: 이용권", "결제 예정 안내: 이용권", request);
        assertThat(after).isEmpty();
    }
}
