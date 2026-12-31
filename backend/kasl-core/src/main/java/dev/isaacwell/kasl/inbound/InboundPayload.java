package dev.isaacwell.kasl.inbound;

import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.TextInputs;
import jakarta.validation.Validator;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 본문과 그것을 읽는 방법. 읽지 못하면 받은 값이 들어 있지 않은 예외를 던진다: Jackson의 예외 메시지에는 받은 값이 들어 있어 그대로 두면 로그에 남는다.
 */
final class InboundPayload {

    private final byte[] body;

    private final JsonMapper json;

    private final @Nullable Validator validator;

    InboundPayload(byte[] body, JsonMapper json, @Nullable Validator validator) {
        this.body = body.clone();
        this.json = json;
        this.validator = validator;
    }

    byte[] bytes() {
        return body.clone();
    }

    String text() {
        return new String(body, StandardCharsets.UTF_8);
    }

    <T> T json(Class<T> type) {
        T value;
        try {
            // 업체가 항목을 추가해도 계속 받는다
            value = json.readerFor(type)
                    .without(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(body);
        } catch (RuntimeException e) {
            throw invalid();
        }
        if (value == null || (validator != null && !validator.validate(value)
                .isEmpty())) {
            throw invalid();
        }
        return value;
    }

    @Nullable
    String formValue(String name) {
        String found = null;
        for (String pair : text().split("&", -1)) {
            int equals = pair.indexOf('=');
            if (!name.equals(decode(equals < 0 ? pair : pair.substring(0, equals)))) {
                continue;
            }
            if (found != null) {
                return null;
            }
            found = equals < 0 ? "" : decode(pair.substring(equals + 1));
            if (TextInputs.containsNul(found)) {
                throw invalid();
            }
        }
        return found;
    }

    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw invalid();
        }
    }

    private static InvalidInputException invalid() {
        return new InvalidInputException(List.of());
    }
}
