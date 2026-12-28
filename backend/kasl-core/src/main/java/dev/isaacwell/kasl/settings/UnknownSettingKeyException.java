package dev.isaacwell.kasl.settings;

/**
 * 등록하지 않은 설정 키를 읽거나 저장하려 할 때 던진다.
 */
public class UnknownSettingKeyException extends RuntimeException {

    /**
     * @param name
     *            키 이름
     */
    public UnknownSettingKeyException(String name) {
        super("등록하지 않은 설정 키입니다. SettingDefinitions 빈으로 등록하세요: " + name);
    }
}
