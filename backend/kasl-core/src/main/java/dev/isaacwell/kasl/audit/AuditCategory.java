package dev.isaacwell.kasl.audit;

/**
 * 작업 종류의 분류. 조회 화면의 필터와 접속기록 점검의 분류에 쓴다.
 *
 * <p>
 * 분류는 코어가 정한다. 사이트의 작업 종류는 이 가운데 하나를 고른다.
 */
public enum AuditCategory {

    /** 로그인, 로그아웃, 인증 실패, 재인증. */
    AUTHENTICATION("kasl.audit.category.authentication"),

    /** 계정과 권한의 부여·변경·말소. 3년 보관 근거가 되는 기록이다. */
    ACCOUNT("kasl.audit.category.account"),

    /** 개인정보의 조회·열람·내려받기·파기. */
    PERSONAL_DATA("kasl.audit.category.personal-data"),

    /** 글, 파일 같은 콘텐츠의 등록·수정·삭제·공개 상태 변경. */
    CONTENT("kasl.audit.category.content"),

    /** 설정 변경. */
    SETTING("kasl.audit.category.setting"),

    /** 접근 차단, 권한 거부 같은 보안 사건. */
    SECURITY("kasl.audit.category.security"),

    /** 서버 명령, 예약 작업, 감사 로그 자체의 관리(파기). */
    SYSTEM("kasl.audit.category.system");

    private final String messageKey;

    AuditCategory(String messageKey) {
        this.messageKey = messageKey;
    }

    /**
     * 표시 이름의 메시지 키.
     */
    public String messageKey() {
        return messageKey;
    }
}
