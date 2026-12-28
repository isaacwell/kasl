package dev.isaacwell.kasl.newsite;

import java.io.Serial;

/**
 * 생성을 멈추는 예외. 종료 코드를 함께 든다: {@link #USAGE}(사용법), {@link #INVALID}(값 검증), {@link #FAIL}(그 밖).
 */
public class NewSiteException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 그 밖의 실패(대상 폴더가 비어 있지 않음, 읽기·쓰기 실패 등). */
    public static final int FAIL = 1;

    /** 사용법이 틀렸다(모르는 옵션이나 이름, 빠진 값). */
    public static final int USAGE = 2;

    /** 값이 검증에 걸렸다. */
    public static final int INVALID = 4;

    private final int exitCode;

    public NewSiteException(int exitCode, String message) {
        super(message);
        this.exitCode = exitCode;
    }

    public static NewSiteException usage(String message) {
        return new NewSiteException(USAGE, message);
    }

    public static NewSiteException invalid(String message) {
        return new NewSiteException(INVALID, message);
    }

    public static NewSiteException fail(String message) {
        return new NewSiteException(FAIL, message);
    }

    public int exitCode() {
        return exitCode;
    }
}
