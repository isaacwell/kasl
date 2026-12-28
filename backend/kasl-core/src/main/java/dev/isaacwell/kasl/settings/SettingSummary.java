package dev.isaacwell.kasl.settings;

import java.util.Arrays;
import java.util.List;

/**
 * 읽기 전용 키의 값을 사이트 설정 화면에 한 줄로 보이는 글. 값을 그대로 보이면 읽기 어려운 키(JSON 등)가 {@link SettingKey.Builder#summary}로 붙인다. 예: "단어 쌍 3개,
 * 번역하지 않을 말 2개".
 *
 * @param messageKey
 *            글의 메시지 키
 * @param arguments
 *            메시지의 인자
 */
public record SettingSummary(String messageKey, List<Object> arguments) {

    /**
     * 목록을 고칠 수 없게 복사한다.
     */
    public SettingSummary {
        arguments = List.copyOf(arguments);
    }

    /**
     * 만든다.
     */
    public static SettingSummary of(String messageKey, Object... arguments) {
        return new SettingSummary(messageKey, Arrays.asList(arguments));
    }
}
