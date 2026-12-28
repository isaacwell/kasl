package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * AI 모듈의 감사 기록 종류. 호출마다 요청자, 작업, 공급자·모델, 토큰 수, 예상 비용, 프롬프트 버전, 본문의 해시를 남긴다.
 */
public enum AiAuditAction implements AuditActionType {

    /** 작업 실행(성공, 거절, 형식 오류, 호출 실패 모두. {@code detail.status}로 가른다). */
    TASK_RUN("ai.task.run"),

    /** 개인정보 패턴 때문에 보내지 않았다. */
    TASK_BLOCKED("ai.task.blocked"),

    /** 관리자 챗봇의 도구 사용: 조회 실행, 변경 제안, 관리자의 확인·거절과 그 실행 결과. {@code detail.status}로 가른다. */
    ASSISTANT_TOOL("ai.assistant.tool");

    private final String code;

    AiAuditAction(String code) {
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
        return AuditCategory.SYSTEM;
    }
}
