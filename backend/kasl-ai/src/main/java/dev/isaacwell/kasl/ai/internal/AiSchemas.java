package dev.isaacwell.kasl.ai.internal;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * 구조화 출력을 작업이 정한 JSON 스키마로 검증한다. 공급자의 "스키마를 지킨다"는 약속에 기대지 않는다.
 */
public final class AiSchemas {

    private AiSchemas() {
    }

    /** 스키마를 읽는다. 읽을 수 없으면 예외다(작업 등록 때 불러 앱이 시작하지 않게 한다). */
    public static Schema load(String schemaJson) {
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(new ByteArrayInputStream(schemaJson.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * 출력이 스키마에 맞는지 본다.
     *
     * @return 맞지 않으면 어느 자리가 어떤 규칙에 걸렸는지(값은 넣지 않는다)
     */
    public static Optional<String> violation(Schema schema, String json) {
        List<Error> errors;
        try {
            errors = schema.validate(json, InputFormat.JSON);
        } catch (RuntimeException e) {
            return Optional.of("JSON이 아닙니다");
        }
        if (errors.isEmpty()) {
            return Optional.empty();
        }
        Error first = errors.getFirst();
        return Optional.of(first.getInstanceLocation() + " (" + first.getKeyword() + ")");
    }
}
