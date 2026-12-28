package dev.isaacwell.kasl.ai;

/**
 * 도구를 쓰는 대화의 종류. 관리자 챗봇과 방문자 AI는 같은 엔진을 쓰고 도구 목록이 다르다.
 */
public enum AiToolAudience {

    /** 로그인한 관리자의 챗봇. 도구는 그 관리자의 권한으로 실행된다. */
    ADMIN,

    /** 방문자 AI. 조회({@link AiToolRisk#READ})만, 공개된 정보만 돌려주는 도구여야 한다. */
    VISITOR
}
