package dev.isaacwell.kasl.policy.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 처리방침·내부 관리계획·아동용 개인정보 안내의 감사 로그 작업 종류.
 */
public enum PolicyAuditAction implements AuditActionType {

    /** 초안 생성. */
    DRAFT_CREATE("policy.draft.create"),

    /** 초안 수정. */
    DRAFT_UPDATE("policy.draft.update"),

    /** 초안의 항목 하나를 지금의 사실과 초안 작성 도우미의 답으로 다시 만듦. */
    DRAFT_SECTION_REGENERATE("policy.draft.section-regenerate"),

    /** 설정이 바뀌어 지금의 템플릿에서 없어진 항목을 초안에서 지움. */
    DRAFT_SECTION_REMOVE("policy.draft.section-remove"),

    /** 초안 삭제. */
    DRAFT_DELETE("policy.draft.delete"),

    /** 시행 예약(시행일이 뒤인 시행). */
    SCHEDULE("policy.schedule"),

    /** 시행 예약 취소. */
    SCHEDULE_CANCEL("policy.schedule.cancel"),

    /** 시행(바로 시행했거나, 시행일이 되어 예약 작업이 시행). */
    ENFORCE("policy.enforce"),

    /** 승인 기록(승인자, 승인일, 결재 문서 번호). */
    APPROVAL("policy.approval"),

    /**
     * 내부 관리계획을 안전성 확보조치 기준 제4조 ① 단서로 생략한다고 기록함. {@code detail}에 고른 구분(소상공인·개인·단체)과 1만 명 미만 확인이 있다.
     */
    INTERNAL_PLAN_OMIT("policy.internal-plan.omit"),

    /** 내부 관리계획의 생략 기록을 취소함. {@code detail}에 취소한 기록의 구분이 있다. */
    INTERNAL_PLAN_OMIT_CANCEL("policy.internal-plan.omit-cancel"),

    /** 처리방침이 바뀐 뒤 아동용 개인정보 안내가 맞는지 확인함. */
    CHILD_PRIVACY_CHECK("policy.child-privacy.check"),

    /** 초안 작성 도우미의 답으로 초안의 본문 전체를 바꿈. */
    DRAFT_COMPOSE("policy.draft.compose"),

    /** 처리자 이름을 바꿈: 옛 이름, 새 이름, 상호만 바뀐 것인지 영업양도·합병인지. */
    PROCESSOR_NAME_CHANGE("policy.processor-name.change");

    private final String code;

    PolicyAuditAction(String code) {
        this.code = code;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return "kasl.audit.action." + code;
    }

    @Override
    public AuditCategory category() {
        return AuditCategory.SETTING;
    }
}
