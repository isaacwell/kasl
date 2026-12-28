package dev.isaacwell.kasl.devtools.core;

import java.io.Serial;

/**
 * 명령을 멈추고 종료 코드로 끝내는 예외.
 *
 * <p>
 * 디스패처가 받아 알림을 표준 오류에 한 줄로 찍고 {@link #exitCode()}로 끝낸다. 알림이 비어 있으면 아무것도 찍지 않는다(하위 명령이 이미 오류를 찍었을 때).
 */
public class DevToolException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final int exitCode;

    public DevToolException(int exitCode, String message) {
        super(message);
        this.exitCode = exitCode;
    }

    /** 알림을 찍고 1로 끝난다. */
    public static DevToolException fail(String message) {
        return new DevToolException(Exit.FAIL, message);
    }

    /** 사용법이 틀렸다: 알림을 찍고 2로 끝난다. */
    public static DevToolException usage(String message) {
        return new DevToolException(Exit.USAGE, message);
    }

    public int exitCode() {
        return exitCode;
    }
}
