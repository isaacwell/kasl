package dev.isaacwell.kasl.settings;

import java.util.List;

/**
 * 받아들일 수 없는 설정 값의 이유.
 *
 * @param messageKey
 *            사용자에게 보일 이유의 메시지 키
 * @param arguments
 *            메시지의 자리 값
 */
public record SettingProblem(String messageKey, List<Object> arguments) {

    /**
     * 목록을 바뀌지 않게 복사한다.
     */
    public SettingProblem {
        arguments = List.copyOf(arguments);
    }
}
