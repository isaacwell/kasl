package dev.isaacwell.kasl.devtools.core;

/**
 * 종료 코드. {@code check all}의 요약과 문서가 이 값에 기댄다.
 */
public final class Exit {

    /** 통과. */
    public static final int OK = 0;

    /** 실패. */
    public static final int FAIL = 1;

    /** 사용법이 틀렸다(모르는 옵션, 빠진 값, 실행한 단계가 없음). */
    public static final int USAGE = 2;

    /** 환경이 검사를 받쳐 주지 못해 확인하지 못했다(예: 컨테이너 런타임 오류). 뜻은 명령마다 클래스 설명에 적는다. */
    public static final int ENVIRONMENT = 4;

    /** 단계 전체를 건너뛰었다. 이유는 {@code SKIPPED:} 줄로 낸다({@link Skips}). */
    public static final int SKIPPED = 77;

    /** 시간 제한을 넘겼다. coreutils {@code timeout}과 같은 값이다. */
    public static final int TIMEOUT = 124;

    private Exit() {
    }

    /** 신호로 끝났을 때의 종료 코드(128 + 신호 번호). bash와 JVM이 같은 규칙을 쓴다. */
    public static int signal(int signalNumber) {
        return 128 + signalNumber;
    }
}
