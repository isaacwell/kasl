package dev.isaacwell.kasl.settings;

import java.util.List;

/**
 * 설정 값의 형식: Java 값과 저장되는 JSON 값 사이의 변환.
 *
 * <p>
 * JSON 쪽은 JSON에 그대로 대응하는 Java 값(문자열, 숫자, 불리언, {@code List}, {@code Map})으로 주고받는다. 흔한 형식은 {@link SettingTypes}에 있다.
 *
 * @param <T>
 *            설정 값의 Java 타입
 */
public interface SettingType<T> {

    /** 입력 칸을 그릴 수 없는 형식의 이름. 이 형식의 키는 고치는 화면({@link SettingKey.Builder#screen})을 적거나 내부용이어야 한다. */
    String JSON_FORMAT = "json";

    /**
     * 저장할 JSON 값으로 바꾼다.
     */
    Object toJson(T value);

    /**
     * 저장된 JSON 값을 읽는다.
     *
     * @throws IllegalArgumentException
     *             이 형식으로 읽을 수 없는 값일 때
     */
    T fromJson(Object json);

    /**
     * 형식의 고정된 이름. 설정 화면이 입력 칸을 고르는 데 쓴다: {@code string}, {@code boolean}, {@code integer}, {@code duration},
     * {@code period}, {@code enum}, {@code list}. 따로 정하지 않은 형식은 {@code json}이다.
     */
    default String format() {
        return JSON_FORMAT;
    }

    /**
     * 고를 수 있는 값(enum 형식). 그 밖의 형식은 빈 목록.
     */
    default List<String> options() {
        return List.of();
    }
}
