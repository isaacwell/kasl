package dev.isaacwell.kasl.commerce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.SubscriptionAdminController;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.DateAdvanceRequest;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

/** 개발 환경에서 정기 결제의 날짜를 앞당기는 처리. 2026년 1월 1일에 시작하면 다음 결제일은 31일 뒤인 2월 1일이다. */
@PaymentIntegrationTest
class SubscriptionDateAdvanceTest {

    private static final long RAISED = 12_900;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private AdminTestClient admins;

    private RecurringSupport recurring;

    @BeforeEach
    void resetSharedTestState() {
        recurring = new RecurringSupport(context);
    }

    private void advance(long id, int days) {
        recurring.operations.advanceDates(id, new DateAdvanceRequest(days));
    }

    /** 첫 기간의 시작일, 지금 기간, 다음 결제일, 다시 결제할 날. */
    private static String dates(long id) {
        return CommerceFixtures.superuser()
                .sql("SELECT concat_ws(' ', anchor_on, current_period_start, current_period_end, next_charge_on,"
                        + " 'retry=' || next_retry_on) FROM kasl.commerce_subscription WHERE id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    /** 금액 변경의 적용 예정일과 옮기기 전의 적용 예정일. */
    private static String changeDates(long id) {
        return CommerceFixtures.superuser()
                .sql("SELECT string_agg(concat_ws(' ', applies_cycle_no, applies_on, 'from=' || postponed_from), ', '"
                        + " ORDER BY applies_cycle_no) FROM kasl.commerce_price_change_consent WHERE subscription_id = :id")
                .param("id", id)
                .query(String.class)
                .single();
    }

    @Test
    @DisplayName("기간과 결제일, 응답하지 않은 금액 변경의 적용일이 함께 앞당겨져 시작한 날에 동의를 요청하고 응답할 수 있다")
    void advanceDates_pendingIncrease_movesEveryDateTogether() {
        // Given
        long id = recurring.subscribe();
        recurring.announce(id, RAISED, "2026-02-01", NoConsentAction.KEEP_PRICE);
        assertThatThrownBy(() -> recurring.agree(id)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                "price-change-early"));

        // When
        advance(id, 5);
        recurring.operations.sendNoticesNow(id);

        // Then
        assertThat(dates(id)).isEqualTo("2025-12-27 2025-12-27 2026-01-26 2026-01-27");
        assertThat(changeDates(id)).isEqualTo("2 2026-01-27");
        assertThat(recurring.notices(id)).containsExactly("CONSENT_REQUEST 2 1");
        assertThat(recurring.deliveredSubjects()).anyMatch(subject -> subject.contains("동의"));
        recurring.agree(id);
        recurring.operations.chargeNow(id);
        assertThat(recurring.cycles(id)).containsExactly("1 CONFIRMED 9900 PAID", "2 CONFIRMED 12900 PAID");
        assertThat(dates(id)).isEqualTo("2025-12-27 2026-01-27 2026-02-26 2026-02-27");
    }

    @Test
    @DisplayName("구매자가 거절한 변경도 적용일을 함께 앞당기고, 응답의 기록은 유지하며 다음 회차는 지금 금액으로 결제한다")
    void advanceDates_declinedIncrease_keepsAnswer() {
        // Given
        long id = recurring.subscribe();
        recurring.announce(id, RAISED, "2026-02-01", NoConsentAction.KEEP_PRICE);
        advance(id, 1);
        recurring.decline(id);

        // When
        advance(id, 4);
        recurring.operations.chargeNow(id);

        // Then
        assertThat(changeDates(id)).isEqualTo("2 2026-01-27");
        assertThat(RecurringSupport.consents(id)).isEqualTo("2 9900>12900 DECLINED");
        assertThat(recurring.cycles(id)).containsExactly("1 CONFIRMED 9900 PAID", "2 CONFIRMED 9900 PAID");
    }

    @Test
    @DisplayName("결제일이 오늘이 되는 일수까지 앞당길 수 있고, 오늘보다 앞이 되면 가능한 일수를 알리며 아무것도 변경하지 않는다")
    void advanceDates_pastChargeDate_isRejected() {
        // Given
        long id = recurring.subscribe();
        String before = dates(id);

        // When & Then
        assertThatThrownBy(() -> advance(id, 32)).isInstanceOfSatisfying(ConflictException.class, thrown -> {
            PaymentTestSupport.assertCode(thrown, "date-advance-past");
            assertThat(thrown.messageArguments()).containsExactly(31);
        });
        assertThat(dates(id)).isEqualTo(before);
        advance(id, 31);
        assertThat(recurring.view(id)
                .nextChargeOn()).contains(LocalDate.of(2026, 1, 1));
        assertThatThrownBy(() -> advance(id, 1)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                "date-advance-none"));
    }

    @Test
    @DisplayName("뒤의 회차로 옮긴 인상이면 처음의 적용 예정일도 회차에 맞춰 앞당긴다")
    void advanceDates_postponedIncrease_movesOriginalDate() {
        // Given: 결제일까지 7일이 남지 않아 3회차로 옮긴다
        long id = recurring.subscribe();
        recurring.moveTo("2026-01-28");
        recurring.announce(id, RAISED, "2026-02-01", NoConsentAction.KEEP_PRICE);
        CommerceFixtures.superuser()
                .sql("UPDATE kasl.commerce_price_change_consent SET applies_cycle_no = 3, applies_on = '2026-03-01',"
                        + " postponed_from = '2026-02-01' WHERE subscription_id = :id")
                .param("id", id)
                .update();

        // When
        advance(id, 3);

        // Then: 12월 29일에 시작하면 2월에는 29일이 없어 3회차의 결제일이 2월 28일이다
        assertThat(dates(id)).isEqualTo("2025-12-29 2025-12-29 2026-01-28 2026-01-29");
        assertThat(changeDates(id)).isEqualTo("3 2026-02-28 from=2026-01-29");
    }

    @Test
    @DisplayName("해지를 예약한 정기 결제는 종료 예정일이 오늘이 될 때까지 앞당길 수 있고, 다음 결제일은 만들지 않는다")
    void advanceDates_cancelScheduled_movesPeriodOnly() {
        // Given
        long id = recurring.subscribe();
        recurring.subscriptions.cancel(id, CancellationRequest.byBuyer(CancellationChoice.PERIOD_END));

        // When
        advance(id, 30);

        // Then
        assertThat(dates(id)).isEqualTo("2025-12-02 2025-12-02 2026-01-01");
        assertThatThrownBy(() -> advance(id, 1)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                "date-advance-none"));
    }

    @Test
    @DisplayName("구매자가 동의한 금액 변경이 남아 있으면 동의 기록의 적용일을 변경할 수 없으므로 거부한다")
    void advanceDates_consentedIncrease_isRejected() {
        // Given
        long id = recurring.subscribe();
        recurring.announce(id, RAISED, "2026-02-01", NoConsentAction.KEEP_PRICE);
        advance(id, 5);
        recurring.agree(id);
        String before = dates(id);

        // When & Then
        assertThatThrownBy(() -> advance(id, 1)).satisfies(thrown -> PaymentTestSupport.assertCode(thrown,
                "date-advance-consented"));
        assertThat(dates(id)).isEqualTo(before);
    }

    @Test
    @DisplayName("연간 정기 결제의 종료일 통지도 시작한 날에 확인할 수 있다")
    void advanceDates_yearly_endDateNoticeBecomesDue() {
        // Given
        long id = recurring.subscribe(recurring.place(RecurringTerms.builder(CycleUnit.YEAR, 1, 9_900)
                .build()));
        recurring.jobs.runNotices();
        assertThat(recurring.notices(id)).isEmpty();

        // When
        advance(id, 335);
        recurring.jobs.runNotices();

        // Then
        assertThat(dates(id)).isEqualTo("2025-01-31 2025-01-31 2026-01-30 2026-01-31");
        assertThat(recurring.notices(id)).contains("END_DATE 1 1");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"0", "-1", "3651"})
    @DisplayName("관리자의 수정 권한이 있어야 앞당길 수 있고, 범위를 벗어난 일수는 거부한다")
    void advanceApi_permissionAndRange_areChecked(int days) {
        // Given
        long id = recurring.subscribe();
        String path = SubscriptionAdminController.BASE + "/" + id + "/advance-dates";
        AdminBrowser viewer = admins.loginWith(permission(PermissionAction.VIEW));
        AdminBrowser editor = admins.loginWith(permission(PermissionAction.VIEW), permission(PermissionAction.UPDATE));

        // When & Then
        assertThat(viewer.postJson(path, "{\"days\": 5}")
                .getStatus()).isEqualTo(403);
        assertThat(editor.postJson(path, "{\"days\": " + days + "}")
                .getStatus()).isEqualTo(400);
        assertThat(editor.postJson(path, "{\"days\": 5}")
                .getStatus()).isEqualTo(200);
        assertThat(CommerceFixtures.superuser()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'commerce.subscription.date-advance'")
                .query(Long.class)
                .single()).isEqualTo(1);
    }

    @Test
    @DisplayName("운영 환경처럼 확인용 처리를 허용하지 않으면 404로 거부하고 날짜를 변경하지 않는다")
    void advanceApi_withoutDevelopmentActions_isNotFound() {
        // Given
        long id = recurring.subscribe();
        String before = dates(id);
        AdminBrowser admin = admins.loginWith(permission(PermissionAction.VIEW), permission(PermissionAction.UPDATE));

        // When: 운영 환경인지의 판단은 DevelopmentActionsTest가 확인한다
        ReflectionTestUtils.setField(recurring.operations, "developmentActions", false);
        int status;
        try {
            status = admin.postJson(SubscriptionAdminController.BASE + "/" + id + "/advance-dates", "{\"days\": 5}")
                    .getStatus();
        } finally {
            ReflectionTestUtils.setField(recurring.operations, "developmentActions", true);
        }

        // Then
        assertThat(status).isEqualTo(404);
        assertThat(dates(id)).isEqualTo(before);
    }

    private static String permission(PermissionAction action) {
        return CommerceFeature.SUBSCRIPTIONS_MENU + ":" + action.name();
    }
}
