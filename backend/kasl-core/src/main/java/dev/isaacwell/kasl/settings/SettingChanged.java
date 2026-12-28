package dev.isaacwell.kasl.settings;

import org.jspecify.annotations.Nullable;

/**
 * 설정 한 칸의 변경.
 *
 * @param key
 *            바뀐 키
 * @param locale
 *            언어 코드. 언어별 값을 갖지 않는 키는 {@code null}
 * @param before
 *            바뀌기 전에 저장돼 있던 값(JSON 값). 저장된 값이 없었으면 {@code null}
 * @param after
 *            새로 저장한 값(JSON 값). 기본값으로 되돌렸으면 {@code null}
 */
public record SettingChanged(SettingKey<?> key, @Nullable String locale, @Nullable Object before,
        @Nullable Object after) {
}
