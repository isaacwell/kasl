package dev.isaacwell.kasl.review.internal;

/**
 * 이 사이트에서 개인정보취급자 교육이 법정 의무인지. 보호법 제28조의 개인정보취급자는 개인정보처리자의 지휘·감독을 받아 개인정보를 처리하는 사람이라, 직원 없이 대표자 혼자 운영하면 교육할 사람이 없다.
 */
public enum PrivacyTrainingDuty {

    /** 법정 의무: 계정이 여럿이거나, 직원이나 함께 운영하는 사람이 있다고 답했다. */
    REQUIRED,

    /** 알 수 없다: 계정이 하나이고 혼자 운영하는지 답하지 않았거나, 혼자 운영한다고 답했는데 계정이 여럿이다. 화면이 두 경우를 함께 알린다. */
    DEPENDS,

    /** 권장: 계정이 하나이고 대표자 혼자 운영한다고 답했다. */
    RECOMMENDED;

    /**
     * 판정한다.
     *
     * @param accounts
     *            정지되지 않은 관리자 계정의 수
     * @param operation
     *            내부 관리계획 도우미의 답(누가 운영하는지)
     */
    static PrivacyTrainingDuty of(int accounts, Operation operation) {
        return switch (operation) {
            case TEAM -> REQUIRED;
            case ALONE -> accounts > 1 ? DEPENDS : RECOMMENDED;
            case UNANSWERED -> accounts > 1 ? REQUIRED : DEPENDS;
        };
    }

    /** 누가 사이트를 운영하는지에 대한 답. */
    public enum Operation {

        /** 직원 없이 대표자 혼자. */
        ALONE,

        /** 직원이나 함께 운영하는 사람이 있다. */
        TEAM,

        /** 아직 답하지 않았다. */
        UNANSWERED
    }
}
