package dev.isaacwell.kasl.ai;

/**
 * 대화 엔진의 프로필. 같은 엔진에 설정·도구·한도가 따로다.
 */
public enum AiProfile {

    /** 관리자 챗봇. */
    ADMIN_ASSISTANT("admin-assistant"),

    /** 방문자 AI. */
    VISITOR_ASSISTANT("visitor-assistant");

    private final String key;

    AiProfile(String key) {
        this.key = key;
    }

    /** 사용량·감사 기록의 작업 이름. */
    public String key() {
        return key;
    }
}
