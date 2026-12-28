package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 시행 중인 처리방침이 다루지 않으면 개인정보를 받지 않는 기능. 선언한 순서가 화면과 알림에 보이는 순서다.
 */
@ModuleApi
public enum PrivacyPolicyGap {

    /** 비회원 댓글: 닉네임, 비밀번호, 접속 정보, 통지용 이메일을 받는다. */
    GUEST_COMMENTS,

    /** 방문자 AI: 방문자의 질문을 외부 AI 서비스로 보낸다. */
    VISITOR_AI
}
