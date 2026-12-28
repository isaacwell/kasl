package dev.isaacwell.kasl.settings;

/**
 * 화면이 읽은 뒤에 다른 사람이 같은 설정을 바꿨을 때 던진다(동시 수정).
 */
public class SettingConflictException extends RuntimeException {

    /**
     * @param keyName
     *            설정 키 이름
     * @param expected
     *            화면이 읽었던 버전
     * @param actual
     *            지금 버전
     */
    public SettingConflictException(String keyName, long expected, long actual) {
        super("설정이 그 사이에 바뀌었습니다: " + keyName + " (읽은 버전 " + expected + ", 지금 " + actual + ")");
    }
}
