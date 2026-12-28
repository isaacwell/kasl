package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.PlanActionKind;
import dev.isaacwell.kasl.review.PlanFollowUpState;
import dev.isaacwell.kasl.review.PlanItemStatus;
import dev.isaacwell.kasl.review.ReviewViews.PlanActionView;
import dev.isaacwell.kasl.review.ReviewViews.PlanFollowUp;
import dev.isaacwell.kasl.review.ReviewViews.PlanFollowUpCounts;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository.PlanItemRow;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 이행 점검 미흡 항목의 조치 상태 계산. 상태는 저장하지 않는다: 조치 기록, 오늘 날짜, 그 항목이 가장 최근 점검의 것인지로 정한다. 화면·알림·내보내기가 같은 계산을 쓴다.
 */
public final class PlanFollowUps {

    private PlanFollowUps() {
    }

    /**
     * 미흡 항목마다 조치 상태를 계산한다. 미흡이 아닌 항목은 결과에 없다.
     *
     * @param items
     *            항목
     * @param actions
     *            항목 id마다 적은 순서의 조치 기록
     * @param latestReviewId
     *            가장 최근 점검의 id. 다른 점검의 항목은 완료가 아니면 "다음 점검에서 다시 판단함"이다
     * @param today
     *            오늘(한국 날짜)
     */
    static Map<Long, PlanFollowUp> of(List<PlanItemRow> items, Map<Long, List<PlanActionView>> actions,
            long latestReviewId, LocalDate today) {
        Map<Long, PlanFollowUp> result = new HashMap<>();
        for (PlanItemRow item : items) {
            if (item.status() == PlanItemStatus.INSUFFICIENT) {
                result.put(item.id(), of(item, actions.getOrDefault(item.id(), List.of()),
                        item.reviewId() == latestReviewId, today));
            }
        }
        return result;
    }

    private static PlanFollowUp of(PlanItemRow item, List<PlanActionView> records, boolean latest, LocalDate today) {
        LocalDate originalDueOn = Objects.requireNonNull(item.actionDueOn(), "미흡 항목에는 기한이 있어야 합니다");
        LocalDate dueOn = originalDueOn;
        PlanActionView lastDoneOrReopened = null;
        for (PlanActionView record : records) {
            LocalDate newDueOn = record.newDueOn();
            if (record.kind() == PlanActionKind.DUE_CHANGED) {
                if (newDueOn != null) {
                    dueOn = newDueOn;
                }
            } else {
                lastDoneOrReopened = record;
            }
        }
        if (lastDoneOrReopened != null && lastDoneOrReopened.kind() == PlanActionKind.DONE) {
            return new PlanFollowUp(PlanFollowUpState.DONE, dueOn, originalDueOn, lastDoneOrReopened.doneOn(), null,
                    latest, records);
        }
        if (!latest) {
            return new PlanFollowUp(PlanFollowUpState.CARRIED, dueOn, originalDueOn, null, null, false, records);
        }
        if (dueOn.isBefore(today)) {
            return new PlanFollowUp(PlanFollowUpState.OVERDUE, dueOn, originalDueOn, null,
                    ChronoUnit.DAYS.between(dueOn, today), true, records);
        }
        return new PlanFollowUp(PlanFollowUpState.IN_PROGRESS, dueOn, originalDueOn, null, null, true, records);
    }

    /**
     * 확인할 것마다 하나씩: 확인할 것 하나가 호 둘을 맡으면 앞의 줄만 남긴다. 두 줄의 답과 조치가 같아 개수와 목록은 이것으로 센다.
     */
    static List<PlanItemRow> onePerCheck(List<PlanItemRow> items) {
        Map<String, PlanItemRow> first = new LinkedHashMap<>();
        for (PlanItemRow item : items) {
            first.putIfAbsent(item.reviewId() + ":" + item.checkKey(), item);
        }
        return List.copyOf(first.values());
    }

    /** 조치 상태별로 센다. */
    static PlanFollowUpCounts count(Collection<PlanFollowUp> followUps) {
        int done = 0;
        int inProgress = 0;
        int overdue = 0;
        int carried = 0;
        for (PlanFollowUp followUp : followUps) {
            switch (followUp.state()) {
                case DONE -> done++;
                case IN_PROGRESS -> inProgress++;
                case OVERDUE -> overdue++;
                case CARRIED -> carried++;
            }
        }
        return new PlanFollowUpCounts(done, inProgress, overdue, carried);
    }
}
