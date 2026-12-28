package dev.isaacwell.kasl.core.internal;

import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코어가 파일과 DB에 쓰는 JSON(감사 로그의 {@code detail}, 내보내기 파일, 다시 적용 기록, 설정 값)의 변환.
 *
 * <p>
 * 사이트가 바꿀 수 있는 웹 응답용 변환기 빈을 쓰지 않고 고정된 변환기를 따로 둔다. 이 형식들은 저장된 뒤 오래 읽히므로 사이트 설정에 따라 달라지면 안 되기 때문이다. 값은 JSON에 그대로 대응하는
 * Java 값(문자열, 숫자, 불리언, {@code List}, {@code Map}, {@code null})만 쓴다. 키 순서는 넣은 순서를 따른다.
 */
public final class Json {

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .build();

    private Json() {
    }

    /**
     * 값을 한 줄짜리 JSON 글자로 바꾼다.
     *
     * @throws IllegalArgumentException
     *             JSON으로 바꿀 수 없는 값일 때
     */
    public static String write(@Nullable Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("JSON으로 바꿀 수 없는 값입니다", e);
        }
    }

    /**
     * JSON 글자를 Java 값으로 읽는다. 객체는 {@code Map<String, Object>}, 배열은 {@code List<Object>}가 된다.
     *
     * @throws IllegalArgumentException
     *             JSON이 아닐 때. 메시지에 원문을 넣지 않는다(개인정보가 섞여 있을 수 있다)
     */
    public static @Nullable Object read(String json) {
        try {
            return MAPPER.readValue(json, Object.class);
        } catch (JacksonException e) {
            throw new IllegalArgumentException("JSON을 읽을 수 없습니다");
        }
    }

    /**
     * JSON 객체를 읽는다.
     *
     * @throws IllegalArgumentException
     *             JSON 객체가 아닐 때
     */
    public static Map<String, Object> readObject(String json) {
        Object value = read(json);
        if (!(value instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("JSON 객체가 아닙니다");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) map;
        return result;
    }
}
