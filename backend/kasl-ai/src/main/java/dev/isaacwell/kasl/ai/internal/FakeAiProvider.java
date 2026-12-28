package dev.isaacwell.kasl.ai.internal;

import dev.isaacwell.kasl.ai.AiMessage;
import dev.isaacwell.kasl.ai.AiProvider;
import dev.isaacwell.kasl.ai.AiProviderRequest;
import dev.isaacwell.kasl.ai.AiProviderResponse;
import dev.isaacwell.kasl.ai.AiStopReason;
import dev.isaacwell.kasl.ai.AiToolCall;
import dev.isaacwell.kasl.ai.AiToolResult;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 가짜 공급자({@code kasl.ai.provider: fake}). 바깥으로 아무것도 보내지 않고 정해진 답을 낸다: 개발 PC와 데모 사이트에서 화면과 흐름을 확인하는 데 쓴다. <b>개발
 * 환경에서만</b> 쓸 수 있다(운영 환경에서 고르면 앱이 시작하지 않는다).
 *
 * <p>
 * 구조화 출력은 스키마를 따라 채운다(글은 정해진 문장, 목록은 한 항목, 불리언은 거짓). 글로 답하는 요청에는 태그 없는 정해진 문장을 낸다. 토큰 수는 글자 수로 어림한다.
 *
 * <p>
 * <b>도구 호출의 각본</b>(대화 엔진을 화면에서 확인할 때): 마지막 사용자 메시지에 {@code /tool <도구 이름> <JSON 인자>}가 있고 그 도구가 요청에 실려 있으면 그 도구를 부르겠다고
 * 답한다({@code TOOL_USE}). 도구 결과를 돌려받은 차례에는 결과를 덧붙인 글로 답한다. 각본이 없으면 정해진 글만 답한다. 실제 서버 E2E가 확인 카드와 공개 검색 도구를 이 각본으로 본다.
 */
public final class FakeAiProvider implements AiProvider {

    /** 설정에 적는 이름. */
    public static final String KEY = "fake";

    /** 가짜 답의 글. 실제 AI의 답이 아님을 글에서 알 수 있게 한다. */
    public static final String TEXT = "가짜 AI 서비스의 응답입니다. 실제 AI를 부르지 않았습니다.";

    /** 도구 결과를 돌려받은 차례의 답에서 결과 앞에 붙는 글. */
    public static final String TOOL_RESULT_PREFIX = "도구 결과: ";

    private static final Pattern TOOL_SCRIPT = Pattern.compile("/tool ([a-z][a-z0-9_]{0,63}) (\\{.*\\})");

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final TypeReference<LinkedHashMap<String, Object>> OBJECT = new TypeReference<>() {
    };

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public AiProviderResponse generate(AiProviderRequest request) {
        String schema = request.outputSchema();
        AiMessage last = request.messages()
                .getLast();
        AiToolCall scripted = scriptedCall(request, last);
        if (scripted != null) {
            return new AiProviderResponse("", AiStopReason.TOOL_USE, last.text()
                    .length() / 2 + 1, 10, List.of(scripted));
        }
        String text;
        if (schema != null) {
            text = JSON.writeValueAsString(sample(JSON.readValue(schema, OBJECT)));
        } else if (!last.toolResults()
                .isEmpty()) {
            text = TEXT + " " + TOOL_RESULT_PREFIX + last.toolResults()
                    .stream()
                    .map(AiToolResult::content)
                    .collect(Collectors.joining("\n"));
        } else {
            // 꾸밈 없는 글로 답한다. HTML로 답하는 작업(다듬기·초안)에도 HTML 조각으로 통하는 글이고, 대화의 답은 화면이 글자 그대로
            // 보이므로 태그를 씌우면 "<p>"가 글자로 보인다
            text = TEXT;
        }
        long inputChars = request.system() == null
                ? 0
                : request.system()
                        .length();
        inputChars += request.messages()
                .stream()
                .mapToLong(message -> message.text()
                        .length())
                .sum();
        return new AiProviderResponse(text, AiStopReason.COMPLETE, inputChars / 2 + 1, text.length() / 2 + 1);
    }

    /** 마지막 사용자 메시지의 각본({@code /tool 이름 {인자}})이 가리키는 도구 호출. 각본이 없거나 그 도구가 요청에 없으면 {@code null}. */
    private static @Nullable AiToolCall scriptedCall(AiProviderRequest request, AiMessage last) {
        if (last.role() != AiMessage.Role.USER || !last.toolResults()
                .isEmpty()) {
            return null;
        }
        Matcher matcher = TOOL_SCRIPT.matcher(last.text());
        if (!matcher.find()) {
            return null;
        }
        String name = matcher.group(1);
        boolean offered = request.tools()
                .stream()
                .anyMatch(tool -> tool.name()
                        .equals(name));
        if (!offered) {
            return null;
        }
        return new AiToolCall("fake-call-" + request.messages()
                .size(), name, matcher.group(2));
    }

    private static @Nullable Object sample(Map<?, ?> schema) {
        if (schema.get("enum") instanceof List<?> options && !options.isEmpty()) {
            return options.getFirst();
        }
        Object type = schema.get("type");
        if ("object".equals(type)) {
            Map<String, @Nullable Object> result = new LinkedHashMap<>();
            if (schema.get("properties") instanceof Map<?, ?> properties) {
                for (Map.Entry<?, ?> property : properties.entrySet()) {
                    if (property.getValue() instanceof Map<?, ?> child) {
                        result.put(String.valueOf(property.getKey()), sample(child));
                    }
                }
            }
            return result;
        }
        if ("array".equals(type)) {
            List<@Nullable Object> items = new ArrayList<>();
            if (schema.get("items") instanceof Map<?, ?> item) {
                items.add(sample(item));
            }
            return items;
        }
        if ("boolean".equals(type)) {
            return false;
        }
        if ("integer".equals(type) || "number".equals(type)) {
            return 0;
        }
        return TEXT;
    }
}
