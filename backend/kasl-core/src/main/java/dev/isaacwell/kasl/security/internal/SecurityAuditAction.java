package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditCategory;

/**
 * 웹 보안 기반의 감사 로그 작업 종류.
 */
public enum SecurityAuditAction implements AuditActionType {

    /**
     * 인코딩할 까닭이 없는 글자(영문·숫자·{@code - . _ ~})를 퍼센트 인코딩한 API 경로를 400으로 거부했다. 원래 경로(풀기 전, 쿼리 없음)를 남긴다. 같은 IP는 시간당 한 건으로
     * 묶는다.
     */
    ENCODED_PATH_REJECTED("security.encoded-path.reject"),

    /** 예전 마스터 키로 잠근 값을 지금 키로 다시 잠갔다. {@code detail}에 지문과 자료의 종류별 건수가 있다. 행마다 남기지 않는다(사람의 열람이 아니다). */
    MASTER_KEY_REKEY("security.master-key.rekey"),

    /** 잃어버렸다고 적은 마스터 키의 값이 남은 채 앱이 시작했다. {@code detail}에 지문과 자료의 종류별 건수가 있다. */
    MASTER_KEY_LOST("security.master-key.lost"),

    /** 예전 마스터 키를 지워도 된다고 운영 알림 메일로 알렸다. {@code detail}에 지문이 있다. */
    MASTER_KEY_REMOVABLE_ALERT("security.master-key.removable-alert"),

    /** 예전 마스터 키가 있는데도 열리지 않는 값이 있다고 운영 알림 메일로 알렸다. {@code detail}에 지문과 자료의 종류별 건수가 있다. */
    MASTER_KEY_UNOPENABLE_ALERT("security.master-key.unopenable-alert");

    private final String code;

    SecurityAuditAction(String code) {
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
     * 공격으로 의심되는 요청은 접속지를 봐야 차단할 수 있다.
     */
    @Override
    public boolean keepsClientInfoOfNonAdmins() {
        return this == ENCODED_PATH_REJECTED;
    }
}
