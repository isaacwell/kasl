package dev.isaacwell.kasl.access.internal;

/**
 * 국내 IP 목록 파일을 쓰지 못하는 이유.
 */
public enum KrIpListProblem {

    /** 파일 경로({@code kasl.access.kr-ip-ranges-file})를 설정하지 않았다(개발 환경). */
    NOT_CONFIGURED,

    /** 파일이 없다(서버의 갱신 작업이 아직 한 번도 성공하지 못했다). */
    MISSING,

    /** 파일에 IPv4 대역이 하나도 없다. */
    EMPTY,

    /** 대역으로 읽을 수 없는 줄이 있다. */
    INVALID,

    /** 파일이 너무 크다. */
    TOO_LARGE,

    /** 파일을 읽을 수 없다(권한, 입출력 오류). */
    UNREADABLE
}
