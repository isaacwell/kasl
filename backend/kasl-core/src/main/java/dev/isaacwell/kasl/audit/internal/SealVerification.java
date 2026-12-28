package dev.isaacwell.kasl.audit.internal;

/**
 * 봉인 검증 결과({@code kasl_audit.verify_seal}이 돌려주는 값).
 */
public enum SealVerification {

    /** 행 수와 봉인 값이 봉인할 때와 같다. */
    OK,

    /** 다르다. 봉인 뒤에 행이 고쳐지거나 지워지거나 끼워 넣어졌다. */
    MISMATCH,

    /** 보관 기간이 지나 파기한 봉인이라 검증할 행이 없다. */
    PURGED,

    /** 그런 순번의 봉인이 없다. */
    NOT_FOUND
}
