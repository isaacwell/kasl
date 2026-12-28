package dev.isaacwell.kasl.ai;

import dev.isaacwell.kasl.core.ModuleApi;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * 공급자 API 키 셋(관리자·회원·방문자). 값은 비밀이라 문자열 표현에 나오지 않는다.
 */
@ModuleApi
public final class AiApiKeys {

    private final Map<AiKeyScope, String> keys;

    private AiApiKeys(Map<AiKeyScope, String> keys) {
        this.keys = Map.copyOf(keys);
    }

    /**
     * 키를 모은다. 빈 값은 없는 것으로 본다.
     *
     * @param keys
     *            쓰임별 키
     */
    public static AiApiKeys of(Map<AiKeyScope, String> keys) {
        Map<AiKeyScope, String> present = new EnumMap<>(AiKeyScope.class);
        keys.forEach((scope, key) -> {
            if (key != null && !key.isBlank()) {
                present.put(scope, key.strip());
            }
        });
        return new AiApiKeys(present);
    }

    /** 키가 없다(개발용 공급자). */
    public static AiApiKeys none() {
        return new AiApiKeys(Map.of());
    }

    /** 그 쓰임의 키. */
    public Optional<String> find(AiKeyScope scope) {
        return Optional.ofNullable(keys.get(scope));
    }

    /**
     * 그 쓰임의 키. 없으면 예외다.
     *
     * @throws IllegalStateException
     *             그 쓰임의 키를 등록하지 않았을 때(값은 메시지에 넣지 않는다)
     */
    public String require(AiKeyScope scope) {
        String key = keys.get(scope);
        if (key == null) {
            throw new IllegalStateException("AI 공급자의 " + scope.suffix() + " 키가 없습니다");
        }
        return key;
    }

    @Override
    public String toString() {
        return "AiApiKeys" + keys.keySet();
    }
}
