package dev.isaacwell.kasl.core.internal;

import dev.isaacwell.kasl.core.TextInputs;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.jdk.StringDeserializer;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

/**
 * JSON의 글자 값에 U+0000이 있으면 읽기를 실패시킨다(400). 그 글자는 PostgreSQL에 넣을 수 없어 그대로 두면 DB 오류(500)가 나고, 방문자가 보낸 값이 DB 오류
 * 로그(DETAIL·CONTEXT 줄)에 실린다. 레코드의 글자 칸뿐 아니라 {@code Object}·{@code Map}으로 읽는 값(공개 양식의 값, 회원 부가 정보)도 이 읽기를 지난다. 그 밖의 읽기
 * 규칙은 Jackson의 기본과 같다.
 */
public final class NulRejectingStringDeserializer extends StdScalarDeserializer<String> {

    /** 하나만 둔다. */
    public static final NulRejectingStringDeserializer INSTANCE = new NulRejectingStringDeserializer();

    private NulRejectingStringDeserializer() {
        super(String.class);
    }

    @Override
    public @Nullable String deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
        String value = StringDeserializer.instance.deserialize(parser, context);
        if (value != null && TextInputs.containsNul(value)) {
            return (String) context.handleWeirdStringValue(String.class, value, "U+0000은 받지 않습니다");
        }
        return value;
    }
}
