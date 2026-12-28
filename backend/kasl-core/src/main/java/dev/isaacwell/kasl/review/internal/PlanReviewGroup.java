package dev.isaacwell.kasl.review.internal;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 이행 점검이 함께 묻는 묶음. 묶음마다 이 사이트의 지금 값을 보이고 확인할 것({@link PlanReviewCheck})이 모두 사실인지 한 번에 묻는다.
 */
public enum PlanReviewGroup {

    /** 사람과 권한. */
    PEOPLE("people"),

    /** 관리자 화면 접속과 접속기록. */
    ACCESS("access"),

    /** 내려받은 파일, 백업, 종이 문서. */
    FILES("files"),

    /** 서버와 PC의 보안. */
    SECURITY("security"),

    /** 사고 대응, 개인정보 처리를 맡긴 업체, 계획의 관리. */
    PLAN("plan");

    private final String key;

    PlanReviewGroup(String key) {
        this.key = key;
    }

    /** 고정된 이름. API와 점검 기록의 {@code group_key}에 쓴다. */
    public String key() {
        return key;
    }

    /** 묶음 이름의 메시지 키. */
    String titleKey() {
        return "kasl.review.plan.group." + key + ".title";
    }

    /** 이 묶음의 확인할 것(화면 차례). */
    public List<PlanReviewCheck> checks() {
        return Arrays.stream(PlanReviewCheck.values())
                .filter(check -> check.group() == this)
                .toList();
    }

    /** 키로 찾는다. */
    static Optional<PlanReviewGroup> byKey(String key) {
        return Arrays.stream(values())
                .filter(group -> group.key.equals(key))
                .findFirst();
    }
}
