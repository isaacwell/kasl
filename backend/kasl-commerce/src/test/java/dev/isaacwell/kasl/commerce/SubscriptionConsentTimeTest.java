package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminSubscriptionSummary;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SubscriptionFilter;
import dev.isaacwell.kasl.commerce.internal.subscription.SubscriptionReviewAlertType;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** 금액 변경의 동의를 요청한 뒤 구매자가 응답할 시간: 요청을 발송한 날부터 7일이 지나기 전에는 응답하지 않은 것으로 처리하지 않는다. */
@PaymentIntegrationTest
class SubscriptionConsentTimeTest {

    @Autowired
    private ApplicationContext context;

    private RecurringSupport recurring;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
    }

    @Nested
    @DisplayName("예고한 인상 테스트")
    class AnnouncedTest {

        @ParameterizedTest(name = "{0}")
        @EnumSource(NoConsentAction.class)
        @DisplayName("결제일까지 동의를 요청하지 못했으면 종료하지 않고 그 회차를 종전 금액으로 결제하며, 인상은 다음 회차로 옮겨 새로 동의를 요청한다")
        void runCharges_neverRequested_postponesIncrease(NoConsentAction action) {
            // Given
            long id = recurring.subscribe();
            recurring.announce(id, 12_900, "2026-02-01", action);

            // When: 통지 작업이 실행되지 않은 채 결제일이 된다
            recurring.runChargesOn("2026-02-01");
            recurring.runChargesOn("2026-02-02");
            String postponed = RecurringSupport.consents(id);
            recurring.notifyBefore("2026-03-01");
            recurring.agree(id);
            recurring.runChargesOn("2026-03-01");

            // Then
            assertThat(postponed).isEqualTo("3 9900>12900 PENDING");
            assertThat(recurring.operations.get(id)
                    .priceConsents()).singleElement()
                    .satisfies(change -> {
                        assertThat(change.postponedFrom()).isEqualTo("2026-02-01");
                        assertThat(change.appliesOn()).isEqualTo("2026-03-01");
                    });
            assertThat(recurring.cycles(id)).containsExactly("1 COMPLETED 9900 PAID", "2 COMPLETED 9900 PAID",
                    "3 CONFIRMED 12900 PAID");
            assertThat(recurring.notices(id)).contains("CONSENT_REQUEST 3 1");
        }

        @Test
        @DisplayName("동의 요청이 결제일 6일 전에 발송되었으면 결제 전 알림에 종전 금액을 표시하고 종전 금액으로 결제한다")
        void runNotices_sentSixDaysBefore_tellsAndChargesOldPrice() {
            // Given
            long id = recurring.subscribe();
            recurring.announce(id, 12_900, "2026-02-01", NoConsentAction.END);
            recurring.deliver();

            // When: 7일 전에 만든 요청의 발송이 하루 늦어진다
            recurring.moveTo("2026-01-25");
            recurring.jobs.runNotices();
            recurring.moveTo("2026-01-26");
            recurring.deliver();
            recurring.jobs.runNotices();
            List<MailMessage> told = recurring.deliver();
            recurring.runChargesOn("2026-02-01");

            // Then
            assertThat(told).filteredOn(mail -> RecurringSupport.subject(mail)
                    .startsWith("결제 예정 안내:"))
                    .singleElement()
                    .satisfies(mail -> assertThat(mail.text()).contains("9,900원")
                            .doesNotContain("12,900원"));
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 9900 PAID");
            assertThat(RecurringSupport.consents(id)).isEqualTo("3 9900>12900 PENDING");
        }

        @Test
        @DisplayName("응답할 시간이 모자라 다음 회차로 옮긴 인상은 화면의 응답 기한도 다음 회차의 날짜이고, 새로 보낸 동의 요청의 날짜와 같다")
        void priceChange_postponed_respondByMatchesNewRequest() {
            // Given: 2월 1일의 인상을 요청하지 못한 채 결제일이 된다
            long id = recurring.subscribe();
            recurring.announce(id, 12_900, "2026-02-01", NoConsentAction.END);
            LocalDate planned = recurring.respondBy(id);
            recurring.runChargesOn("2026-02-01");
            recurring.runChargesOn("2026-02-02");
            recurring.deliver();

            // When
            recurring.moveTo("2026-02-22");
            recurring.jobs.runNotices();
            List<MailMessage> request = recurring.deliver();

            // Then
            assertThat(planned).isEqualTo("2026-01-31");
            assertThat(recurring.respondBy(id)).isEqualTo("2026-02-28");
            assertThat(request).filteredOn(mail -> RecurringSupport.subject(mail)
                    .startsWith("금액 변경 동의 요청:"))
                    .singleElement()
                    .satisfies(mail -> assertThat(mail.text()).contains("2026. 2. 28.까지 동의하지 않으면"));
        }

        @Test
        @DisplayName("결제일까지 7일이 남지 않았을 때 예고한 인상은 처음부터 다음 회차에 적용한다")
        void announce_lessThanSevenDaysBefore_appliesToNextCycle() {
            // Given
            long id = recurring.subscribe();
            recurring.moveTo("2026-01-26");

            // When
            recurring.announce(id, 12_900, "2026-02-01", NoConsentAction.END);

            // Then
            assertThat(RecurringSupport.consents(id)).isEqualTo("3 9900>12900 PENDING");
        }
    }

    @Nested
    @DisplayName("약정한 할인·무료 기간의 종료 테스트")
    class IntroEndTest {

        /** 한 회차가 무료이고 2월 1일부터 정상 금액인 정기 결제. 동의 요청은 결제일에 처음 만들어진다. */
        private long requestedOnDueDate(NoConsentAction action) {
            long id = recurring.subscribe(recurring.place(CommerceFixtures.member("m" + System.nanoTime()), 0,
                    RecurringSupport.monthly()
                            .introCycles(1)
                            .whenIntroEndsWithoutConsent(action)
                            .build()));
            recurring.runChargesOn("2026-02-01");
            return id;
        }

        @Test
        @DisplayName("동의 요청을 결제일에 발송했으면 7일이 될 때까지 결제하지도 종료하지도 않고, 응답이 없으면 7일이 되는 날 종료한다")
        void runCharges_sentOnDueDate_waitsSevenDays() {
            // Given
            long id = requestedOnDueDate(NoConsentAction.END);
            List<MailMessage> request = recurring.deliver();

            // When
            recurring.runChargesOn("2026-02-07");
            String waiting = recurring.state(id);
            LocalDate respondBy = recurring.respondBy(id);
            recurring.runChargesOn("2026-02-08");

            // Then
            assertThat(request).filteredOn(mail -> RecurringSupport.subject(mail)
                    .startsWith("금액 변경 동의 요청:"))
                    .singleElement()
                    .satisfies(mail -> assertThat(mail.text()).contains("2026. 2. 7.까지 동의하지 않으면"));
            assertThat(respondBy).isEqualTo("2026-02-07");
            assertThat(waiting).isEqualTo("ACTIVE 1 2026-01-31 next=2026-02-01");
            assertThat(recurring.state(id)).isEqualTo("ENDED NO_CONSENT 1 2026-01-31");
            assertThat(recurring.provider.calls("charge")).isZero();
        }

        @Test
        @DisplayName("기다리는 동안 동의하면 바로 결제하고, 이용 기간과 다음 결제일은 원래의 날짜 그대로다")
        void consent_whileWaiting_chargesAtOnceAndKeepsAnchor() {
            // Given
            long id = requestedOnDueDate(NoConsentAction.END);
            recurring.deliver();
            recurring.moveTo("2026-02-04");

            // When
            recurring.agree(id);

            // Then
            recurring.awaitState(id, "ACTIVE 2 ");
            assertThat(recurring.state(id)).isEqualTo("ACTIVE 2 2026-02-28 next=2026-03-01");
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 9900 PAID");
        }

        @Test
        @DisplayName("기다리는 동안 동의하지 않는다고 응답하면 7일을 기다리지 않고 바로 종료한다")
        void decline_whileWaiting_endsAtOnce() {
            // Given
            long id = requestedOnDueDate(NoConsentAction.END);
            recurring.deliver();
            recurring.moveTo("2026-02-04");

            // When
            recurring.decline(id);

            // Then
            recurring.awaitState(id, "ENDED NO_CONSENT");
            assertThat(recurring.provider.calls("charge")).isZero();
        }

        @Test
        @DisplayName("동의 요청을 발송하지 못했으면 7일이 시작되지 않아 종료하지 않고, 하루에 한 번 다시 보내며 담당자에게 알린다")
        void runCharges_requestNotDelivered_keepsWaitingAndAlerts() {
            // Given
            long id = requestedOnDueDate(NoConsentAction.END);
            CommerceFixtures.failMails();
            recurring.jobs.runFollowup();

            // When
            recurring.runChargesOn("2026-02-01");
            List<String> sameDay = recurring.notices(id);
            recurring.runChargesOn("2026-02-20");
            List<String> alerts = alerts();

            // Then
            assertThat(sameDay).containsExactly("CONSENT_REQUEST 2 1");
            assertThat(recurring.notices(id)).containsExactly("CONSENT_REQUEST 2 1", "CONSENT_REQUEST 2 2");
            assertThat(recurring.state(id)).startsWith("ACTIVE 1 ");
            assertThat(alerts).containsExactly("commerce-subscription-consent-request failed 1");
        }

        @Test
        @DisplayName("동의 요청을 발송하지 못한 정기 결제만 관리자의 목록에 모으고, 뒤에 발송하면 목록과 할 일과 상세에서 모두 사라진다")
        void list_consentRequestFailed_matchesAlertUntilDelivered() {
            // Given
            recurring.subscribe();
            long id = requestedOnDueDate(NoConsentAction.END);
            CommerceFixtures.failMails();
            recurring.jobs.runFollowup();
            List<Long> failed = failedList();
            Instant failedAt = requestFailedAt(id);
            List<String> alerts = alerts();

            // When
            recurring.moveTo("2026-02-02");
            recurring.jobs.runNotices();
            recurring.deliver();
            recurring.jobs.runFollowup();

            // Then
            assertThat(failed).containsExactly(id);
            assertThat(failedAt).isNotNull();
            assertThat(alerts).containsExactly("commerce-subscription-consent-request failed 1");
            assertThat(failedList()).isEmpty();
            assertThat(requestFailedAt(id)).isNull();
            assertThat(alerts()).isEmpty();
        }

        @Test
        @DisplayName("동의하지 않는다고 응답한 뒤에도 기한까지는 다시 응답할 수 있으므로 응답 기한을 알려 주고, 동의한 뒤에는 알려 주지 않는다")
        void priceChange_answered_respondByOnlyUntilConsent() {
            // Given
            long id = recurring.subscribe(recurring.place(CommerceFixtures.member("m" + System.nanoTime()), 0,
                    RecurringSupport.monthly()
                            .introCycles(1)
                            .build()));
            recurring.notifyBefore("2026-02-01");

            // When
            recurring.decline(id);
            LocalDate declined = recurring.respondBy(id);
            recurring.agree(id);

            // Then
            assertThat(declined).isEqualTo("2026-01-31");
            assertThat(recurring.respondBy(id)).isNull();
        }

        private List<Long> failedList() {
            return recurring.operations.list(SubscriptionFilter.CONSENT_REQUEST_FAILED, null, PageRequestParams.first())
                    .items()
                    .stream()
                    .map(AdminSubscriptionSummary::id)
                    .toList();
        }

        private @Nullable Instant requestFailedAt(long id) {
            return recurring.operations.get(id)
                    .priceConsents()
                    .getFirst()
                    .requestFailedAt();
        }

        private List<String> alerts() {
            return context.getBeansOfType(ReviewAlertProvider.class)
                    .values()
                    .stream()
                    .flatMap(provider -> provider.reviewAlerts()
                            .stream())
                    .filter(alert -> alert.type() instanceof SubscriptionReviewAlertType)
                    .map(alert -> alert.type()
                            .code() + " " + alert.reason() + " " + alert.count())
                    .toList();
        }

        @Test
        @DisplayName("동의하지 않으면 무료를 유지하기로 약정했어도, 결제 7일 안에 동의한 구매자에게는 정상 금액의 결제를 미리 알린다")
        void consent_afterFreePreCharge_tellsBeforeCharging() {
            // Given
            long id = recurring.subscribe(recurring.place(CommerceFixtures.member("m" + System.nanoTime()), 0,
                    RecurringSupport.monthly()
                            .introCycles(1)
                            .whenIntroEndsWithoutConsent(NoConsentAction.KEEP_PRICE)
                            .build()));
            recurring.moveTo("2026-01-10");
            recurring.jobs.runNotices();
            recurring.deliver();
            recurring.notifyBefore("2026-02-01");
            List<String> beforeConsent = recurring.deliveredSubjects();

            // When
            recurring.moveTo("2026-01-29");
            recurring.agree(id);
            recurring.jobs.runNotices();
            List<String> afterConsent = recurring.deliveredSubjects();
            recurring.runChargesOn("2026-02-01");

            // Then
            assertThat(beforeConsent).doesNotContain("결제 예정 안내: 이용권");
            assertThat(afterConsent).containsExactly("결제 예정 안내: 이용권");
            assertThat(recurring.cycles(id)).endsWith("2 CONFIRMED 9900 PAID");
        }
    }
}
