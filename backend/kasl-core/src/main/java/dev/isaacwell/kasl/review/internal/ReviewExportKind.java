package dev.isaacwell.kasl.review.internal;

/**
 * 내려받을 점검 기록의 종류. 종류마다 CSV 파일 하나가 된다.
 */
public enum ReviewExportKind {

    /** 접속기록 점검. */
    ACCESS_REVIEW("access-review"),

    /** 정기 권한 점검(계정별 결정). */
    ACCOUNT_REVIEW("account-review"),

    /** 내부 관리계획 이행 점검. */
    PLAN_REVIEW("plan-review"),

    /** 개인정보취급자 교육 기록. */
    PRIVACY_TRAINING("privacy-training"),

    /** 개인정보 이용·제공 내역 통지 기록과 알릴 의무가 있는지의 답(파일 둘). */
    USAGE_NOTICE("usage-notice"),

    /** 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)의 이행 기록. */
    SCALE_DUTY("scale-duty"),

    /** 장기 미사용 계정의 유지 사유. */
    DORMANT_KEEP("dormant-account-keep"),

    /** 악성프로그램 검사 요약. */
    MALWARE_SCAN("malware-scan"),

    /**
     * 파기 기록: 자동 삭제가 남긴 감사 기록을 날짜·항목·근거별 건수로 묶는다. 개인정보는 담지 않는다.
     */
    DESTRUCTION_REGISTER("destruction-register"),

    /**
     * 감사 기록의 확인 결과: 감사 로그에 적은 확인 결과, 사유 확인(소명) 요청과 소명. 접속지와 정보주체는 담지 않는다.
     */
    AUDIT_CHECK("audit-check");

    private final String fileName;

    ReviewExportKind(String fileName) {
        this.fileName = fileName;
    }

    /**
     * zip 안의 파일 이름({@code .csv} 포함).
     */
    public String fileName() {
        return fileName + ".csv";
    }

    /**
     * 표시 이름과 열 제목의 메시지 키 앞부분.
     */
    public String messageKey() {
        return "kasl.review.export." + fileName;
    }
}
