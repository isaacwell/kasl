package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.compliance.internal.InternalPlanItem;
import java.util.List;

/**
 * 이행 점검의 확인할 것. 문장 하나가 내부 관리계획의 호 하나나 둘을 맡고, 호마다 정확히 한 곳에만 든다. 답은 호마다의 기록 줄로 펼쳐 저장한다.
 */
public enum PlanReviewCheck {

    /** 개인정보 보호책임자가 지금도 그 사람인지. */
    OFFICER("officer", PlanReviewGroup.PEOPLE, false, InternalPlanItem.OFFICER),

    /** 관리자 계정을 가진 사람과 역할이 지금의 일에 맞는지. */
    ACCOUNTS("accounts", PlanReviewGroup.PEOPLE, false, InternalPlanItem.ORGANIZATION, InternalPlanItem.ROLES),

    /** 그만두었거나 일이 바뀐 사람의 계정을 바로 처리했는지, 계정을 함께 사용하지 않는지. */
    RIGHTS("rights", PlanReviewGroup.PEOPLE, false, InternalPlanItem.ACCESS_RIGHTS),

    /** 지난 1년 안에 개인정보 보호 교육을 받았는지. */
    TRAINING("training", PlanReviewGroup.PEOPLE, false, InternalPlanItem.SUPERVISION_TRAINING),

    /** 관리자 화면에 접속하는 기기와 허용한 IP. */
    DEVICES("devices", PlanReviewGroup.ACCESS, true, InternalPlanItem.ACCESS_CONTROL),

    /** 접속기록 점검을 달마다 했는지. */
    LOGS("logs", PlanReviewGroup.ACCESS, false, InternalPlanItem.ACCESS_LOGS),

    /** 내려받은 파일의 암호와 백업. */
    ENCRYPTION("encryption", PlanReviewGroup.FILES, true, InternalPlanItem.ENCRYPTION),

    /** 필요한 만큼만 내려받고 인쇄하는지. */
    PRINTING("printing", PlanReviewGroup.FILES, false, InternalPlanItem.OUTPUT_COPY),

    /** 서류와 저장매체의 보관과 파기. */
    PAPER("paper", PlanReviewGroup.FILES, false, InternalPlanItem.PHYSICAL, InternalPlanItem.DESTRUCTION),

    /** 보안 프로그램과 보안 업데이트. */
    MALWARE("malware", PlanReviewGroup.SECURITY, true, InternalPlanItem.MALWARE),

    /** 취약점 점검. */
    VULNERABILITY("vulnerability", PlanReviewGroup.SECURITY, true, InternalPlanItem.VULNERABILITY),

    /** 유출이 의심될 때의 연락처와 지난 사고의 처리. */
    BREACH("breach", PlanReviewGroup.PLAN, false, InternalPlanItem.BREACH_RESPONSE),

    /** 새로 생긴 일을 계획에 반영했는지. */
    CHANGES("changes", PlanReviewGroup.PLAN, false, InternalPlanItem.RISK, InternalPlanItem.PLAN_UPKEEP),

    /** 개인정보 처리를 맡긴 업체의 교육과 점검. */
    TRUSTEES("trustees", PlanReviewGroup.PLAN, true, InternalPlanItem.TRUSTEES),

    /** 계획 18번에 따로 정한 일. */
    OTHERS("others", PlanReviewGroup.PLAN, true, InternalPlanItem.OTHERS);

    private final String key;

    private final PlanReviewGroup group;

    private final boolean planTextShown;

    // List.of로 만든 바꿀 수 없는 목록이다
    @SuppressWarnings("ImmutableEnumChecker")
    private final List<InternalPlanItem> items;

    PlanReviewCheck(String key, PlanReviewGroup group, boolean planTextShown, InternalPlanItem... items) {
        this.key = key;
        this.group = group;
        this.planTextShown = planTextShown;
        this.items = List.of(items);
    }

    /** 고정된 이름. API와 점검 기록의 {@code check_key}에 쓴다. */
    public String key() {
        return key;
    }

    /** 이 확인할 것이 든 묶음. */
    PlanReviewGroup group() {
        return group;
    }

    /** 이 확인할 것이 맡은 호(번호 순). */
    public List<InternalPlanItem> items() {
        return items;
    }

    /** 문장이 "계획 N번에 적은 대로"라고 해서 그 계획의 글을 접지 않고 바로 보이는지. */
    boolean planTextShown() {
        return planTextShown;
    }

    /** 짧은 이름의 메시지 키. */
    String titleKey() {
        return "kasl.review.plan.check." + key + ".title";
    }

    /** 문장의 메시지 키 앞부분. */
    String textKey() {
        return "kasl.review.plan.check." + key;
    }
}
