package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * IP 접근 제어의 감사 로그 작업 종류. "관리자 접속은 국내 IP만"의 변경은 설정 저장소가 {@code setting.change}로 남긴다.
 */
public enum AccessAuditAction implements AuditActionType {

    /** IP 규칙 추가. */
    RULE_ADD("access.rule.add"),

    /** IP 규칙 삭제(차단 해제 포함). */
    RULE_REMOVE("access.rule.remove"),

    /** 만료된 IP 규칙을 예약 작업이 지움. 코드가 {@code purge}로 끝나 점검 기록의 파기 기록에도 들어간다. */
    RULE_PURGE("access.rule.purge"),

    /** 서버 명령으로 IP 규칙을 모두 비움. */
    RULES_CLEAR("access.rules.clear"),

    /** IP 접근 제어로 막힌 접속. 같은 IP는 시간당 한 건으로 묶어 남긴다. */
    BLOCKED("access.blocked"),

    /** 국내 IP 목록의 문제(갱신 거부, 60일 넘은 실패, 목록 없음)를 운영 알림 메일로 알림. */
    KR_LIST_ALERT("access.kr-list.alert"),

    /** 관리자 화면의 전용 허용이 곧 모두 만료된다고 운영 알림 메일로 알림. */
    ALLOW_ONLY_ALERT("access.allow-only.alert"),

    /** 관리자 화면의 마지막 전용 허용이 만료되어 다른 IP에도 열림. 운영 알림 메일도 함께 보낸다. */
    ALLOW_ONLY_ENDED("access.allow-only.ended");

    private final String code;

    AccessAuditAction(String code) {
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
        return AuditCategory.SECURITY;
    }

    /**
     * 차단한 접속은 누구인지 모르는 채로 막은 것이라 접속지가 기록의 내용이다.
     */
    @Override
    public boolean keepsClientInfoOfNonAdmins() {
        return this == BLOCKED;
    }
}
