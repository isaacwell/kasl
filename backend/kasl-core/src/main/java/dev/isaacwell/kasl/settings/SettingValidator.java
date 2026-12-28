package dev.isaacwell.kasl.settings;

import org.jspecify.annotations.Nullable;

/**
 * 설정 값 검증.
 *
 * @param <T>
 *            설정 값의 타입
 */
@FunctionalInterface
public interface SettingValidator<T> {

    /**
     * 값을 검사한다.
     *
     * @return 받아들일 수 없는 값이면 이유의 메시지 키, 괜찮으면 {@code null}
     */
    @Nullable
    String validate(T value);
}
