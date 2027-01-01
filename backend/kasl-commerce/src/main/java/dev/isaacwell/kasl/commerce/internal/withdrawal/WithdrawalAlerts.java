package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.ReviewAlert;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/**
 * 관리자가 처리해야 하는 청약철회와 공급의 기록을 알린다. 환급 기한은 수락과 관계없이 진행되므로(전자상거래법 제18조 제2항) 수락하지 않은 신청도 기한을 기준으로 알린다.
 */
public class WithdrawalAlerts {

    /** 확인하고 이만큼 지난 주문에 공급의 완료가 없으면 알린다. 법정 값이 아니라 기록을 빠뜨린 주문을 찾기 위한 값이다. */
    static final int UNSUPPLIED_DAYS = 90;

    private final WithdrawalStore store;

    private final RefundDeadlines deadlines;

    private final Clock clock;

    /**
     * @param store
     *            청약철회
     * @param deadlines
     *            환급 기한
     * @param clock
     *            시각
     */
    public WithdrawalAlerts(WithdrawalStore store, RefundDeadlines deadlines, Clock clock) {
        this.store = store;
        this.deadlines = deadlines;
        this.clock = clock;
    }

    /** 지금의 알림. */
    public List<ReviewAlert> current() {
        List<ReviewAlert> alerts = new ArrayList<>();
        LocalDate today = KstTime.today(clock);
        List<WithdrawalStore.OpenCount> open = store.countOpen();
        due(alerts, open, "passed", count -> left(count, today) < 0);
        due(alerts, open, "today", count -> left(count, today) == 0);
        due(alerts, open, "tomorrow", count -> left(count, today) == 1);
        due(alerts, open, "waiting", count -> count.requested() && left(count, today) > 1);
        int failed = store.countDeliveryFailed();
        if (failed > 0) {
            alerts.add(ReviewAlert.counted(WithdrawalAlertType.DELIVERY, "failed", failed));
        }
        Instant before = KstTime.startOfDay(today.minusDays(UNSUPPLIED_DAYS));
        int unsupplied = store.countUnsupplied(before);
        if (unsupplied > 0) {
            alerts.add(ReviewAlert.counted(WithdrawalAlertType.UNSUPPLIED, "unrecorded", unsupplied));
        }
        return alerts;
    }

    private int left(WithdrawalStore.OpenCount count, LocalDate today) {
        LocalDate dueOn = count.dueOn();
        return dueOn == null
                ? Integer.MAX_VALUE
                : deadlines.daysLeft(today, dueOn)
                        .orElse(Integer.MAX_VALUE);
    }

    private static void due(List<ReviewAlert> alerts, List<WithdrawalStore.OpenCount> open, String reason,
            Predicate<WithdrawalStore.OpenCount> condition) {
        List<WithdrawalStore.OpenCount> found = open.stream()
                .filter(condition)
                .toList();
        int count = found.stream()
                .mapToInt(WithdrawalStore.OpenCount::count)
                .sum();
        if (count == 0) {
            return;
        }
        LocalDate dueOn = found.stream()
                .map(WithdrawalStore.OpenCount::dueOn)
                .filter(day -> day != null)
                .min(Comparator.naturalOrder())
                .orElse(null);
        alerts.add(new ReviewAlert(WithdrawalAlertType.DUE, reason, count, dueOn, List.of(count)));
    }
}
