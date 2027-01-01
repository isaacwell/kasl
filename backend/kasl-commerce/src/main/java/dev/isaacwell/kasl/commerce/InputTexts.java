package dev.isaacwell.kasl.commerce;

import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/** 사이트가 만드는 값의 공통 검사. 값은 오류 메시지에 넣지 않는다(개인정보가 있을 수 있다). */
final class InputTexts {

    private static final Pattern MESSAGE_KEY = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,199}");

    private InputTexts() {
    }

    static String required(String what, String value, int max) {
        String stripped = value.strip();
        if (stripped.isEmpty() || stripped.length() > max) {
            throw new IllegalArgumentException(what + "은(는) 1자부터 " + max + "자까지 입력해야 합니다");
        }
        if (stripped.indexOf('\0') >= 0) {
            throw new IllegalArgumentException(what + "에 사용할 수 없는 문자가 있습니다");
        }
        return stripped;
    }

    static @Nullable String optional(String what, @Nullable String value, int max) {
        return value == null || value.isBlank() ? null : required(what, value, max);
    }

    static String messageKey(String what, String key) {
        if (!MESSAGE_KEY.matcher(key)
                .matches()) {
            throw new IllegalArgumentException(what + "은(는) 문구 사전의 키여야 합니다: " + key);
        }
        return key;
    }
}
