package dev.isaacwell.kasl.audit;

/**
 * 감사 기록 하나를 확인한 판단. 안전성 확보조치 기준 제8조 ②의 점검에서 이상해 보이는 기록을 당사자에게 확인한 결과다.
 */
public enum AuditCheckVerdict {

    /** 정당한 업무: 업무에 필요해 한 일이다. */
    LEGITIMATE,

    /** 실수로 열람: 업무와 관계없지만 실수였다. */
    MISTAKE,

    /** 부당한 열람: 업무와 관계없이 일부러 했다. */
    IMPROPER,

    /** 확인 중: 아직 판단하지 않았다(사유 확인(소명)을 요청했거나 더 알아보는 중). */
    INVESTIGATING
}
