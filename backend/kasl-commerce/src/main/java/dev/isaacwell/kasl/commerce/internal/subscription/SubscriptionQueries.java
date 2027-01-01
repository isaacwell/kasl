package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewReason;
import dev.isaacwell.kasl.commerce.CycleUnit;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.AdminSubscriptionSummary;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SubscriptionCycle;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.SubscriptionFilter;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import java.sql.ResultSet;
import java.sql.SQLException;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 화면에 표시하는 목록과 회차의 조회. */
class SubscriptionQueries {

    private static final String SELECT = """
            SELECT s.*, o.order_number, o.buyer_email,
                   (SELECT l.name FROM kasl.commerce_order_line l WHERE l.order_id = o.id ORDER BY l.seq LIMIT 1) AS name
              FROM kasl.commerce_subscription s JOIN kasl.commerce_order o ON o.id = s.first_order_id
            """;

    private static final String WHERE = """
             WHERE (CAST(:status AS text) IS NULL OR s.status = :status)
               AND (CAST(:pattern AS text) IS NULL OR o.order_number ILIKE :pattern ESCAPE '\\')
               AND (NOT :review OR s.restore_review IS NOT NULL)
               AND (NOT :refundCheck OR (s.refund_check_since IS NOT NULL AND s.refund_checked_at IS NULL))
               AND (NOT :requestFailed OR
            """ + NoticeStore.CONSENT_REQUEST_FAILED + ")";

    private final JdbcClient jdbcClient;

    private final PriceConsentStore consents;

    private final Clock clock;

    SubscriptionQueries(JdbcClient jdbcClient, PriceConsentStore consents, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.consents = consents;
        this.clock = clock;
    }

    PageResponse<AdminSubscriptionSummary> list(SubscriptionFilter filter, @Nullable String query,
            PageRequestParams page) {
        boolean requestFailed = filter == SubscriptionFilter.CONSENT_REQUEST_FAILED;
        boolean review = filter == SubscriptionFilter.RESTORE_REVIEW;
        boolean refundCheck = filter == SubscriptionFilter.REFUND_CHECK;
        String status = filter == SubscriptionFilter.ALL || requestFailed || review || refundCheck
                ? null
                : filter.name();
        String pattern = SearchPattern.contains(query)
                .orElse(null);
        long total = jdbcClient.sql("""
                SELECT count(*) FROM kasl.commerce_subscription s JOIN kasl.commerce_order o ON o.id = s.first_order_id
                """ + WHERE)
                .param("status", status)
                .param("requestFailed", requestFailed)
                .param("review", review)
                .param("refundCheck", refundCheck)
                .param("pattern", pattern)
                .query(Long.class)
                .single();
        List<AdminSubscriptionSummary> items = jdbcClient.sql(SELECT + WHERE
                + " ORDER BY s.id DESC LIMIT :limit OFFSET :offset")
                .param("status", status)
                .param("requestFailed", requestFailed)
                .param("review", review)
                .param("refundCheck", refundCheck)
                .param("pattern", pattern)
                .param("limit", page.size())
                .param("offset", page.offset())
                .query(SubscriptionQueries::row)
                .list();
        return PageResponse.of(withNextPayment(items), page, total);
    }

    AdminSubscriptionSummary summary(long subscriptionId) {
        return withNextPayment(jdbcClient.sql(SELECT + " WHERE s.id = :id")
                .param("id", subscriptionId)
                .query(SubscriptionQueries::row)
                .list()).getFirst();
    }

    /** 다음 회차의 날짜를 대금을 결제하는 날과 금액으로 변경한다. */
    private List<AdminSubscriptionSummary> withNextPayment(List<AdminSubscriptionSummary> rows) {
        LocalDate today = KstTime.today(clock);
        Map<Long, List<PriceConsent>> changes = consents.upcoming(rows.stream()
                .map(AdminSubscriptionSummary::id)
                .toList());
        return rows.stream()
                .map(row -> {
                    NextPayment next = NextPayment.of(row.amountWon(), row.nextChargeOn(), changes.getOrDefault(row
                            .id(), List.of()), today);
                    return new AdminSubscriptionSummary(row.id(), row.firstOrderId(), row.firstOrderNumber(), row
                            .name(), row.buyerEmailMasked(), row.status(), row.amountWon(), row.cycleUnit(),
                            row
                                    .cycleCount(),
                            row.currentCycleNo(), row.currentPeriodStart(), row
                                    .currentPeriodEnd(),
                            next == null ? null : next.on(), next == null
                                    ? null
                                    : next.amountWon(),
                            row.chargeFailures(), row.nextRetryOn(), row
                                    .endedAt(),
                            row.endReason(), row.restoreReview(), row.refundCheckNeeded());
                })
                .toList();
    }

    /** 회차. 최근 것이 먼저다. */
    List<SubscriptionCycle> cycles(long subscriptionId) {
        return jdbcClient.sql("""
                SELECT o.cycle_no, o.order_number, o.status, o.total_amount, p.approved_at
                  FROM kasl.commerce_order o
                  LEFT JOIN kasl.commerce_payment p ON p.order_id = o.id AND p.status = 'PAID'
                 WHERE o.subscription_id = :id ORDER BY o.cycle_no DESC
                """)
                .param("id", subscriptionId)
                .query((result, rowNumber) -> new SubscriptionCycle(result.getInt("cycle_no"), result.getString(
                        "order_number"), OrderStatus.valueOf(result.getString("status")),
                        result.getLong(
                                "total_amount"),
                        Rows.optionalInstant(result, "approved_at")))
                .list();
    }

    private static AdminSubscriptionSummary row(ResultSet result, int rowNumber) throws SQLException {
        return new AdminSubscriptionSummary(result.getLong("id"), result.getLong("first_order_id"), result.getString(
                "order_number"), result.getString("name"),
                DataSubjectCandidate.maskEmail(result.getString(
                        "buyer_email")),
                SubscriptionStatus.valueOf(result.getString("status")), result.getLong("amount"), CycleUnit.valueOf(
                        result.getString("cycle_unit")),
                result.getInt("cycle_count"), result.getInt("current_cycle_no"), result.getObject(
                        "current_period_start", LocalDate.class),
                result.getObject("current_period_end", LocalDate.class), Rows.optionalDate(result, "next_charge_on"),
                null,
                result.getInt("charge_failures"), Rows.optionalDate(result, "next_retry_on"), Rows.optionalInstant(
                        result, "ended_at"),
                Rows.optionalEnum(result, "end_reason", EndReason.class), Rows.optionalEnum(result, "restore_review",
                        RestoreReviewReason.class),
                result.getObject("refund_check_since") != null && result.getObject("refund_checked_at") == null);
    }
}
